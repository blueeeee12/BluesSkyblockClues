// Puzzle solvers. Water Board, Boulder, Ice Fill, Creeper Beams, Blaze, Three Weirdos, Quiz and Teleport Maze are
// adapted from Odin (https://github.com/odtheking/Odin), and their solution files in assets/bluesskyblockclues/puzzles
// come from Odin too. That part is under this licence:
/*BSD 3-Clause License

Copyright (c) 2025, odtheking

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

1. Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.

2. Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

3. Neither the name of the copyright holder nor the names of its
   contributors may be used to endorse or promote products derived from
   this software without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.*/
// Tic Tac Toe and Ice Path (the silverfish) are adapted from Skyblocker (https://github.com/SkyblockerMod/Skyblocker,
// LGPL-3.0).
package bluesskyblockclues.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class Puzzles {
    private static final JsonObject WATER = load("water-solutions.json").getAsJsonObject();
    private static final JsonObject BOULDER = load("boulder-solutions.json").getAsJsonObject();
    private static final JsonArray BEAMS = load("creeper-beams-solutions.json").getAsJsonArray();
    private static final JsonObject QUIZ = load("quiz-answers.json").getAsJsonObject();
    private static final JsonObject ICE = load("ice-fill-floors.json").getAsJsonObject();

    private static Object room;
    private static long tick;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(Puzzles::onTick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> resetAll());
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String text = ChatFormatting.stripFormatting(message.getString());
            // The quiz works from chat alone, so it answers even when the room wasn't recognised
            if (on(Settings.get().puzzleQuiz) && DungeonDoors.inDungeon()) quizMessage(text);
            if (SecretRoutes.puzzle().isEmpty()) return;
            if (on(Settings.get().puzzleWeirdos)) weirdosMessage(text);
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClientSide() && !SecretRoutes.puzzle().isEmpty()) clicked(hit.getBlockPos());
            return InteractionResult.PASS;
        });
    }

    static boolean on(boolean setting) {
        return Settings.get().puzzles && setting;
    }

    private static JsonElement load(String name) {
        try (var stream = Puzzles.class.getResourceAsStream("/assets/bluesskyblockclues/puzzles/" + name)) {
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (Exception e) {
            System.out.println("[BluesSkyblockClues] Couldn't read puzzle data " + name + ": " + e);
            return name.startsWith("creeper") ? new JsonArray() : new JsonObject();
        }
    }

    private static void resetAll() {
        room = null;
        waterReset();
        boulder.clear();
        icePoints.clear();
        beams.clear();
        blazes.clear();
        weirdoRight = null;
        weirdoWrong.clear();
        quizReset();
        mazeReset();
        tttMove = null;
        silverPath.clear();
        silverPos = null;
    }

    private static void onTick(Minecraft client) {
        tick++;
        if (client.player == null || client.level == null || !Settings.get().puzzles) return;
        Object now = SecretRoutes.roomNow();
        String name = SecretRoutes.puzzle();
        if (now != room) {
            room = now;
            entered(name);
        }
        if (name.isEmpty()) return;
        Settings s = Settings.get();
        switch (name) {
            case "Water Board" -> { if (s.puzzleWater) waterScan(); }
            case "Creeper Beams" -> { if (s.puzzleBeams && tick % 10 == 0) beamsScan(); }
            case "Higher Blaze", "Lower Blaze" -> { if (s.puzzleBlaze) blazeScan(client); }
            case "Teleport Maze" -> { if (s.puzzleTpMaze) mazeTick(client); }
            case "Tic Tac Toe" -> { if (s.puzzleTicTacToe && tick % 4 == 0) tttTick(client); }
            case "Ice" -> {
                if (s.puzzleIcePath) silverTick(client);
                // The floors may not have loaded when you walked in, so keep looking until all three are found
                if (s.puzzleIceFill && iceFloors < 3 && tick % 10 == 0) iceScan(s.puzzleIceFillHard);
            }
            default -> {}
        }
    }

    private static void entered(String name) {
        iceFloors = 0;
        Settings s = Settings.get();
        boulder.clear();
        icePoints.clear();
        beams.clear();
        silverPath.clear();
        silverPos = null;
        tttMove = null;
        blazes.clear();
        descending = name.equals("Lower Blaze");
        if (name.isEmpty()) return;
        try {
            if (name.equals("Boulder") && s.puzzleBoulder) boulderScan();
            if (name.equals("Ice") && s.puzzleIceFill) iceScan(s.puzzleIceFillHard);
            if (name.equals("Creeper Beams") && s.puzzleBeams) beamsScan();
            if (name.equals("Quiz")) {
                quizSpots[0] = SecretRoutes.real(20, 70, 6);
                quizSpots[1] = SecretRoutes.real(15, 70, 9);
                quizSpots[2] = SecretRoutes.real(10, 70, 6);
            }
            if (name.equals("Teleport Maze")) {
                pads.clear();
                for (int[] p : PADS) pads.add(SecretRoutes.real(p[0], p[1], p[2]));
            }
        } catch (Exception e) {
            System.out.println("[BluesSkyblockClues] Puzzle solver failed in " + name + ": " + e);
        }
    }

    private static void clicked(BlockPos pos) {
        String name = SecretRoutes.puzzle();
        if (name.equals("Water Board") && on(Settings.get().puzzleWater)) waterClick(pos);
        if (name.equals("Boulder")) boulder.removeIf(box -> box.click.equals(pos));
    }

    private static boolean air(BlockPos pos) {
        return Minecraft.getInstance().level.getBlockState(pos).isAir();
    }

    private static Block block(BlockPos pos) {
        return Minecraft.getInstance().level.getBlockState(pos).getBlock();
    }

    private static int color(String id) {
        return Colors.argb(id);
    }

    private static void label(String text, Vec3 at, int color) {
        Gizmos.billboardText(text, at, TextGizmo.Style.forColorAndCentered(color).withScale(TextGizmo.Style.DEFAULT_SCALE * 1.6f))
                .setAlwaysOnTop();
    }

    private static void line(Vec3 from, Vec3 to, int color, boolean throughWalls) {
        var gizmo = Gizmos.line(from, to, color, 3.0f);
        if (throughWalls) gizmo.setAlwaysOnTop();
    }

    private static Vec3 camera() {
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        var look = camera.forwardVector();
        return camera.position().add(look.x(), look.y(), look.z());
    }

    // ---- Water Board ----

    private enum Lever {
        COAL(20, 61, 10), GOLD(20, 61, 15), QUARTZ(20, 61, 20), DIAMOND(10, 61, 20), EMERALD(10, 61, 15),
        CLAY(10, 61, 10), WATER(15, 60, 5);
        final int x, y, z;
        int used;
        Lever(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
        BlockPos pos() { return SecretRoutes.real(x, y, z); }
    }

    private static final int[][] WOOL = {{15, 56, 19}, {15, 56, 18}, {15, 56, 17}, {15, 56, 16}, {15, 56, 15}};
    private static final Map<Lever, double[]> water = new HashMap<>();
    private static int waterPattern = -1;
    private static long waterOpened = -1;

    private static void waterReset() {
        for (Lever lever : Lever.values()) lever.used = 0;
        waterPattern = -1;
        water.clear();
        waterOpened = -1;
    }

    private static void waterScan() {
        if (waterPattern != -1) return;
        StringBuilder slots = new StringBuilder();
        for (int i = 0; i < WOOL.length; i++) {
            if (!air(SecretRoutes.real(WOOL[i][0], WOOL[i][1], WOOL[i][2]))) slots.append(i);
        }
        if (slots.length() != 3) return;
        if (block(SecretRoutes.real(14, 77, 27)) == Blocks.TERRACOTTA) waterPattern = 0;
        else if (block(SecretRoutes.real(16, 78, 27)) == Blocks.EMERALD_BLOCK) waterPattern = 1;
        else if (block(SecretRoutes.real(14, 78, 27)) == Blocks.DIAMOND_BLOCK) waterPattern = 2;
        else if (block(SecretRoutes.real(14, 78, 27)) == Blocks.QUARTZ_BLOCK) waterPattern = 3;
        else return;
        water.clear();
        JsonObject set = WATER.getAsJsonObject(String.valueOf(Settings.get().puzzleWaterFast));
        if (set == null || !set.has(String.valueOf(waterPattern))) return;
        JsonObject pattern = set.getAsJsonObject(String.valueOf(waterPattern));
        if (!pattern.has(slots.toString())) return;
        for (var entry : pattern.getAsJsonObject(slots.toString()).entrySet()) {
            Lever lever = switch (entry.getKey()) {
                case "diamond_block" -> Lever.DIAMOND;
                case "emerald_block" -> Lever.EMERALD;
                case "hardened_clay" -> Lever.CLAY;
                case "quartz_block" -> Lever.QUARTZ;
                case "gold_block" -> Lever.GOLD;
                case "coal_block" -> Lever.COAL;
                case "water" -> Lever.WATER;
                default -> null;
            };
            if (lever == null) continue;
            JsonArray times = entry.getValue().getAsJsonArray();
            double[] list = new double[times.size()];
            for (int i = 0; i < list.length; i++) list[i] = times.get(i).getAsDouble();
            water.put(lever, list);
        }
    }

    private static void waterClick(BlockPos pos) {
        if (water.isEmpty()) return;
        for (Lever lever : Lever.values()) {
            if (!lever.pos().equals(pos)) continue;
            if (lever == Lever.WATER && waterOpened == -1) waterOpened = tick;
            lever.used++;
        }
    }

    private static void drawWater() {
        if (water.isEmpty()) return;
        record Click(Lever lever, double time) {}
        List<Click> order = new ArrayList<>();
        water.forEach((lever, times) -> {
            for (int i = lever.used; i < times.length; i++) order.add(new Click(lever, times[i]));
        });
        order.sort((a, b) -> {
            boolean az = a.time == 0, bz = b.time == 0;
            if (az != bz) return az ? -1 : 1;
            if (az) return Integer.compare(a.lever.ordinal(), b.lever.ordinal());
            return Double.compare(a.time, b.time);
        });
        if (!order.isEmpty()) {
            Vec3 first = Vec3.atCenterOf(order.get(0).lever.pos());
            line(camera(), first, color("puzzle"), true);
            if (order.size() > 1 && order.get(1).lever != order.get(0).lever) {
                line(first, Vec3.atCenterOf(order.get(1).lever.pos()), color("puzzleNext"), true);
            }
        }
        water.forEach((lever, times) -> {
            for (int i = lever.used; i < times.length; i++) {
                int ticks = (int) (times[i] * 20);
                String text;
                if (waterOpened == -1) text = ticks == 0 ? "CLICK ME!" : String.format("%.1fs", times[i]);
                else {
                    long left = waterOpened + ticks - tick;
                    text = left > 0 ? String.format("%.1fs", left / 20f) : "CLICK ME!";
                }
                label(text, Vec3.atCenterOf(lever.pos()).add(0, i * 0.5 + 1.0, 0),
                        text.startsWith("CLICK") ? color("puzzle") : color("puzzleNext"));
            }
        });
    }

    // ---- Boulder ----

    private record Push(BlockPos box, BlockPos click) {}
    private static final List<Push> boulder = new ArrayList<>();

    private static void boulderScan() {
        StringBuilder key = new StringBuilder();
        for (int z = 24; z >= 9; z -= 3) {
            for (int x = 24; x >= 6; x -= 3) key.append(air(SecretRoutes.real(x, 66, z)) ? '0' : '1');
        }
        if (!BOULDER.has(key.toString())) return;
        for (JsonElement e : BOULDER.getAsJsonArray(key.toString())) {
            JsonArray a = e.getAsJsonArray();
            boulder.add(new Push(SecretRoutes.real(a.get(0).getAsInt(), 65, a.get(1).getAsInt()),
                    SecretRoutes.real(a.get(2).getAsInt(), 65, a.get(3).getAsInt())));
        }
    }

    // ---- Ice Fill ----

    private static final List<Vec3> icePoints = new ArrayList<>();

    private static BlockPos icePos(JsonElement e) {
        JsonObject o = e.getAsJsonObject();
        return SecretRoutes.real(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
    }

    private static int iceFloors;

    private static void iceScan(boolean hard) {
        icePoints.clear();
        iceFloors = 0;
        JsonArray ids = ICE.getAsJsonArray("identifier");
        JsonArray patterns = ICE.getAsJsonArray(hard ? "hard" : "easy");
        for (int floor = 0; floor < 3 && floor < ids.size(); floor++) {
            JsonArray floorIds = ids.get(floor).getAsJsonArray();
            for (int p = 0; p < floorIds.size(); p++) {
                JsonArray pair = floorIds.get(p).getAsJsonArray();
                if (air(icePos(pair.get(0))) && !air(icePos(pair.get(1)))) {
                    for (JsonElement point : patterns.get(floor).getAsJsonArray().get(p).getAsJsonArray()) {
                        icePoints.add(Vec3.atBottomCenterOf(icePos(point)).add(0, 0.1, 0));
                    }
                    iceFloors++;
                    break;
                }
            }
        }
    }

    // ---- Creeper Beams ----

    private static final int[] BEAM_COLORS = {0xAA0000, 0x55FF55, 0xFF55FF, 0x00AAAA, 0xFFFF55, 0xFFAA00, 0xFFFFFF, 0xAA00AA,
            0x5555FF, 0x55FFFF, 0x00AA00};
    private record Beam(BlockPos a, BlockPos b, int color) {}
    private static final List<Beam> beams = new ArrayList<>();

    private static void beamsScan() {
        beams.clear();
        for (int i = 0; i < BEAMS.size(); i++) {
            JsonArray l = BEAMS.get(i).getAsJsonArray();
            BlockPos a = SecretRoutes.real(l.get(0).getAsInt(), l.get(1).getAsInt(), l.get(2).getAsInt());
            BlockPos b = SecretRoutes.real(l.get(3).getAsInt(), l.get(4).getAsInt(), l.get(5).getAsInt());
            if (block(a) == Blocks.SEA_LANTERN && block(b) == Blocks.SEA_LANTERN) {
                beams.add(new Beam(a, b, 0xC0000000 | BEAM_COLORS[i % BEAM_COLORS.length]));
            }
        }
    }

    // ---- Higher or Lower (Blaze) ----

    private static final Pattern BLAZE = Pattern.compile("Blaze [\\d,]+/([\\d,]+)❤");
    private static final TreeMap<Integer, ArmorStand> blazes = new TreeMap<>();
    private static boolean descending;

    private static void blazeScan(Minecraft client) {
        blazes.clear();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || stand.getCustomName() == null) continue;
            Matcher m = BLAZE.matcher(ChatFormatting.stripFormatting(stand.getCustomName().getString()));
            if (!m.find()) continue;
            // Only blazes that are still alive under their name
            boolean alive = false;
            for (Entity near : client.level.getEntities(stand, stand.getBoundingBox().inflate(1, 3, 1))) {
                if (near instanceof Blaze blaze && !blaze.isDeadOrDying()) alive = true;
            }
            if (alive) blazes.put(Integer.parseInt(m.group(1).replace(",", "")), stand);
        }
    }

    private static void drawBlazes() {
        if (blazes.isEmpty()) return;
        List<ArmorStand> order = new ArrayList<>(descending ? blazes.descendingMap().values() : blazes.values());
        String[] ids = {"puzzle", "puzzleNext", "puzzleWrong"};
        ArmorStand previous = null;
        for (int i = 0; i < order.size(); i++) {
            ArmorStand stand = order.get(i);
            int c = i < 3 ? color(ids[i]) : 0x50FFFFFF;
            AABB box = stand.getBoundingBox().inflate(0.5, 1.0, 0.5).move(0, -1.0, 0);
            Draw.box(box, c, true);
            if (previous != null && i <= 2) line(previous.getBoundingBox().getCenter(), box.getCenter(), c, true);
            previous = stand;
        }
    }

    // ---- Three Weirdos ----

    private static final Pattern NPC = Pattern.compile("^\\[NPC] (.+): (.+)$");
    private static final List<Pattern> RIGHT = List.of(
            Pattern.compile("The reward is not in my chest!"),
            Pattern.compile("At least one of them is lying, and the reward is not in .+'s chest.?"),
            Pattern.compile("My chest doesn't have the reward. We are all telling the truth.?"),
            Pattern.compile("My chest has the reward and I'm telling the truth!"),
            Pattern.compile("The reward isn't in any of our chests.?"),
            Pattern.compile("Both of them are telling the truth. Also, .+ has the reward in their chest.?"));
    private static final List<Pattern> WRONG = List.of(
            Pattern.compile("One of us is telling the truth!"),
            Pattern.compile("They are both telling the truth. The reward isn't in .+'s chest."),
            Pattern.compile("We are all telling the truth!"),
            Pattern.compile(".+ is telling the truth and the reward is in his chest."),
            Pattern.compile("My chest doesn't have the reward. At least one of the others is telling the truth!"),
            Pattern.compile("One of the others is lying."),
            Pattern.compile("They are both telling the truth, the reward is in .+'s chest."),
            Pattern.compile("They are both lying, the reward is in my chest!"),
            Pattern.compile("The reward is in my chest."),
            Pattern.compile("The reward is not in my chest. They are both lying."),
            Pattern.compile(".+ is telling the truth."),
            Pattern.compile("My chest has the reward."));
    private static BlockPos weirdoRight;
    private static final Set<BlockPos> weirdoWrong = new HashSet<>();

    private static boolean any(List<Pattern> list, String text) {
        for (Pattern p : list) if (p.matcher(text).matches()) return true;
        return false;
    }

    private static void weirdosMessage(String text) {
        if (!SecretRoutes.puzzle().equals("Three Weirdos")) return;
        Matcher m = NPC.matcher(text);
        if (!m.matches()) return;
        String npc = m.group(1), said = m.group(2);
        boolean right = any(RIGHT, said);
        if (!right && !any(WRONG, said)) return;
        Minecraft client = Minecraft.getInstance();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand) || entity.getCustomName() == null) continue;
            if (!npc.equals(ChatFormatting.stripFormatting(entity.getCustomName().getString()))) continue;
            BlockPos rel = SecretRoutes.relative(new BlockPos((int) entity.getX() - 1, 69, (int) entity.getZ() - 1));
            BlockPos chest = SecretRoutes.real(rel.getX() + 1, rel.getY(), rel.getZ());
            if (right) weirdoRight = chest;
            else weirdoWrong.add(chest);
            return;
        }
    }

    // ---- Quiz ----

    private static final BlockPos[] quizSpots = new BlockPos[3];
    private static final boolean[] quizRight = new boolean[3];
    private static List<String> quizAnswers;

    private static void quizReset() {
        java.util.Arrays.fill(quizRight, false);
        quizAnswers = null;
    }

    private static void quizMessage(String text) {
        if (text.startsWith("[STATUE] Oruo the Omniscient: ") && text.endsWith("correctly!")) {
            if (text.contains("answered the final question")) {
                quizReset();
                return;
            }
            if (text.contains("answered Question #")) java.util.Arrays.fill(quizRight, false);
        }
        String trimmed = text.strip();
        if (quizAnswers != null && !trimmed.isEmpty()) {
            int option = switch (trimmed.charAt(0)) {
                case 'ⓐ' -> 0;
                case 'ⓑ' -> 1;
                case 'ⓒ' -> 2;
                default -> -1;
            };
            if (option >= 0) {
                for (String answer : quizAnswers) {
                    if (trimmed.endsWith(answer) && !quizRight[option]) {
                        quizRight[option] = true;
                        var player = Minecraft.getInstance().player;
                        if (player != null) player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                "[BluesSkyblockClues] Quiz answer: " + trimmed).withStyle(ChatFormatting.GREEN));
                    }
                }
            }
        }
        if (trimmed.equals("What SkyBlock year is it?")) {
            quizAnswers = List.of("Year " + ((System.currentTimeMillis() / 1000 - 1560276000) / 446400 + 1));
            return;
        }
        for (var entry : QUIZ.entrySet()) {
            if (!text.contains(entry.getKey())) continue;
            List<String> answers = new ArrayList<>();
            for (JsonElement e : entry.getValue().getAsJsonArray()) answers.add(e.getAsString());
            quizAnswers = answers;
            return;
        }
    }

    // ---- Teleport Maze ----

    private static final int[][] PADS = {
            {4, 69, 12}, {4, 69, 6}, {10, 69, 12}, {10, 69, 6}, {4, 69, 20}, {4, 69, 14}, {10, 69, 20}, {10, 69, 14},
            {4, 69, 28}, {4, 69, 22}, {10, 69, 28}, {10, 69, 22}, {12, 69, 28}, {12, 69, 22}, {18, 69, 28}, {18, 69, 22},
            {20, 69, 28}, {20, 69, 22}, {26, 69, 28}, {26, 69, 22}, {26, 69, 20}, {26, 69, 14}, {20, 69, 20}, {20, 69, 14},
            {26, 69, 12}, {26, 69, 6}, {20, 69, 12}, {20, 69, 6}, {15, 69, 14}, {15, 69, 12}};
    private static final List<BlockPos> pads = new ArrayList<>();
    private static List<BlockPos> correct = new ArrayList<>();
    private static final Set<BlockPos> visited = new HashSet<>();
    private static BlockPos best;
    private static Vec3 lastPos;

    private static void mazeReset() {
        correct = new ArrayList<>();
        visited.clear();
        best = null;
        lastPos = null;
    }

    // A teleport shows up as a big jump between two ticks, landing on a pad
    private static void mazeTick(Minecraft client) {
        Vec3 pos = client.player.position();
        Vec3 before = lastPos;
        lastPos = pos;
        if (before == null || pos.distanceTo(before) < 3 || Math.abs(pos.y - 69.5) > 0.6 || pads.isEmpty()) return;
        float yaw = client.player.getYRot(), pitch = client.player.getXRot();
        AABB here = AABB.unitCubeFromLowerCorner(pos).inflate(1.0, 0.0, 1.0);
        for (BlockPos pad : pads) if (here.intersects(new AABB(pad))) visited.add(pad);
        if (correct.isEmpty()) correct = new ArrayList<>(pads);
        AABB player = client.player.getBoundingBox();
        correct.removeIf(pad -> visited.contains(pad)
                || !lookingAt(new AABB(pad.getX(), pad.getY(), pad.getZ(), pad.getX() + 1, pad.getY() + 4, pad.getZ() + 1)
                        .inflate(0.75, 0, 0.75), pos, yaw, pitch)
                || new AABB(pad).inflate(0.5, 0, 0.5).intersects(player));
        BlockPos current = null;
        for (BlockPos pad : pads) if (here.intersects(new AABB(pad))) { current = pad; break; }
        if (current == null) return;
        int index = pads.indexOf(current);
        if (index >= 28) { best = null; return; }
        int start = index / 4 * 4;
        BlockPos choice = null;
        float bestAngle = Float.MAX_VALUE;
        for (int i = start; i < start + 4 && i < pads.size(); i++) {
            BlockPos pad = pads.get(i);
            if (pad.equals(current) || visited.contains(pad)) continue;
            if (correct.contains(pad)) { choice = pad; break; }
            Vec3 c = Vec3.atCenterOf(pad);
            float angle = (float) (Math.atan2(c.z - pos.z, c.x - pos.x) * 180 / Math.PI) - 90f;
            float diff = Math.abs(Mth.wrapDegrees(angle) - Mth.wrapDegrees(yaw));
            if (diff < bestAngle) { bestAngle = diff; choice = pad; }
        }
        best = choice;
    }

    private static boolean lookingAt(AABB box, Vec3 pos, float yaw, float pitch) {
        Vec3 start = pos.add(0, Minecraft.getInstance().player.getEyeHeight(), 0);
        float f = -Mth.cos(-pitch * 0.017453292f);
        Vec3 look = new Vec3(Mth.sin(-yaw * 0.017453292f - (float) Math.PI) * f, Mth.sin(-pitch * 0.017453292f),
                Mth.cos(-yaw * 0.017453292f - (float) Math.PI) * f);
        Vec3 goal = start.add(look.scale(32));
        return inZ(atX(start, goal, box.minX), box) || inZ(atX(start, goal, box.maxX), box)
                || inX(atZ(start, goal, box.minZ), box) || inX(atZ(start, goal, box.maxZ), box);
    }

    private static Vec3 atX(Vec3 a, Vec3 b, double x) {
        double d = b.x - a.x;
        if (d * d < 1e-8) return null;
        double t = (x - a.x) / d;
        return t >= 0 && t <= 1 ? a.add(b.subtract(a).scale(t)) : null;
    }

    private static Vec3 atZ(Vec3 a, Vec3 b, double z) {
        double d = b.z - a.z;
        if (d * d < 1e-8) return null;
        double t = (z - a.z) / d;
        return t >= 0 && t <= 1 ? a.add(b.subtract(a).scale(t)) : null;
    }

    private static boolean inX(Vec3 v, AABB box) {
        return v != null && v.x >= box.minX && v.x <= box.maxX;
    }

    private static boolean inZ(Vec3 v, AABB box) {
        return v != null && v.z >= box.minZ && v.z <= box.maxZ;
    }

    // ---- Tic Tac Toe ----

    private static BlockPos tttMove;

    private static void tttTick(Minecraft client) {
        tttMove = null;
        AABB around = client.player.getBoundingBox().inflate(21);
        List<ItemFrame> frames = client.level.getEntitiesOfClass(ItemFrame.class, around, ItemFrame::hasFramedMap);
        // An odd number of marks means it's your turn
        if (frames.size() == 9 || (frames.size() & 1) == 0) return;
        char[][] board = new char[3][3];
        for (ItemFrame frame : frames) {
            MapItemSavedData map = client.level.getMapData(frame.getFramedMapId(frame.getItem()));
            if (map == null) continue;
            BlockPos rel = SecretRoutes.relative(frame.blockPosition());
            int row = switch (rel.getY()) { case 72 -> 0; case 71 -> 1; case 70 -> 2; default -> -1; };
            int col = switch (rel.getZ()) { case 17 -> 0; case 16 -> 1; case 15 -> 2; default -> -1; };
            if (row < 0 || col < 0) continue;
            int middle = map.colors[8256] & 0xFF;
            if (middle == 114) board[row][col] = 'X';
            else if (middle == 33) board[row][col] = 'O';
        }
        int[] move = bestMove(board);
        if (move != null) tttMove = SecretRoutes.real(8, 72 - move[0], 17 - move[1]);
    }

    static int[] bestMove(char[][] board) {
        int[] best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                if (board[r][c] != '\0') continue;
                board[r][c] = 'O';
                int score = alphabeta(board, Integer.MIN_VALUE, Integer.MAX_VALUE, 0, false);
                board[r][c] = '\0';
                if (score > bestScore) { bestScore = score; best = new int[] {r, c}; }
            }
        }
        return best;
    }

    private static int score(char[][] b) {
        for (int i = 0; i < 3; i++) {
            if (b[i][0] == b[i][1] && b[i][0] == b[i][2] && b[i][0] != '\0') return b[i][0] == 'O' ? 10 : -10;
            if (b[0][i] == b[1][i] && b[0][i] == b[2][i] && b[0][i] != '\0') return b[0][i] == 'O' ? 10 : -10;
        }
        if (b[0][0] == b[1][1] && b[0][0] == b[2][2] && b[0][0] != '\0') return b[0][0] == 'O' ? 10 : -10;
        if (b[0][2] == b[1][1] && b[0][2] == b[2][0] && b[0][2] != '\0') return b[0][2] == 'O' ? 10 : -10;
        return 0;
    }

    private static int alphabeta(char[][] b, int alpha, int beta, int depth, boolean max) {
        int score = score(b);
        if (score != 0) return score;
        boolean free = false;
        for (char[] row : b) for (char c : row) if (c == '\0') free = true;
        if (!free) return 0;
        int best = max ? Integer.MIN_VALUE : Integer.MAX_VALUE;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                if (b[r][c] != '\0') continue;
                b[r][c] = max ? 'O' : 'X';
                int v = alphabeta(b, alpha, beta, depth + 1, !max);
                b[r][c] = '\0';
                if (max) { best = Math.max(best, v); alpha = Math.max(alpha, best); }
                else { best = Math.min(best, v); beta = Math.min(beta, best); }
                if (beta <= alpha) return max ? best - depth : best + depth;
            }
        }
        return max ? best - depth : best + depth;
    }

    // ---- Ice Path (silverfish) ----

    private static final boolean[][] silverBoard = new boolean[17][17];
    private static int[] silverPos;
    private static final List<int[]> silverPath = new ArrayList<>();

    private static void silverTick(Minecraft client) {
        boolean changed = false;
        for (int row = 0; row < 17; row++) {
            for (int col = 0; col < 17; col++) {
                boolean solid = !air(SecretRoutes.real(23 - col, 67, 24 - row));
                if (silverBoard[row][col] != solid) { silverBoard[row][col] = solid; changed = true; }
            }
        }
        Vec3 middle = Vec3.atCenterOf(SecretRoutes.real(15, 66, 16));
        List<Silverfish> fish = client.level.getEntitiesOfClass(Silverfish.class, AABB.ofSize(middle, 16, 16, 16), f -> true);
        if (fish.isEmpty()) return;
        BlockPos rel = SecretRoutes.relative(fish.getFirst().blockPosition());
        int[] pos = {24 - rel.getZ(), 23 - rel.getX()};
        if (pos[0] < 0 || pos[0] >= 17 || pos[1] < 0 || pos[1] >= 17) return;
        boolean moved = silverPos == null || silverPos[0] != pos[0] || silverPos[1] != pos[1];
        if (moved) silverPos = pos;
        if (moved || changed) silverSolve();
    }

    private static void silverSolve() {
        Set<Long> seen = new HashSet<>();
        ArrayDeque<List<int[]>> queue = new ArrayDeque<>();
        queue.add(List.of(silverPos));
        seen.add(key(silverPos));
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            List<int[]> path = queue.poll();
            int[] p = path.getLast();
            if (p[0] == 0 && p[1] >= 7 && p[1] <= 9) {
                silverPath.clear();
                silverPath.addAll(path);
                return;
            }
            for (int[] d : dirs) {
                int x = p[0], y = p[1];
                while (x >= 0 && x < 17 && y >= 0 && y < 17 && !silverBoard[x][y]) { x += d[0]; y += d[1]; }
                int[] stop = {x - d[0], y - d[1]};
                if (seen.add(key(stop))) {
                    List<int[]> next = new ArrayList<>(path);
                    next.add(stop);
                    queue.add(next);
                }
            }
        }
    }

    private static long key(int[] p) {
        return (long) p[0] << 32 | (p[1] & 0xFFFFFFFFL);
    }

    // ---- Drawing ----

    private static void draw() {
        Settings s = Settings.get();
        String name = SecretRoutes.puzzle();
        if (!s.puzzles || name.isEmpty() || Minecraft.getInstance().level == null) return;
        try {
            switch (name) {
                case "Water Board" -> { if (s.puzzleWater) drawWater(); }
                case "Boulder" -> {
                    if (!s.puzzleBoulder) return;
                    for (int i = 0; i < boulder.size() && (s.puzzleBoulderAll || i == 0); i++) {
                        Draw.box(new AABB(boulder.get(i).box), color("puzzle"), true);
                    }
                }
                case "Ice" -> {
                    if (s.puzzleIceFill) for (int i = 1; i < icePoints.size(); i++) line(icePoints.get(i - 1), icePoints.get(i), color("puzzle"), true);
                    if (s.puzzleIcePath) {
                        for (int i = 1; i < silverPath.size(); i++) {
                            int[] a = silverPath.get(i - 1), b = silverPath.get(i);
                            line(Vec3.atCenterOf(SecretRoutes.real(23 - a[1], 67, 24 - a[0])),
                                    Vec3.atCenterOf(SecretRoutes.real(23 - b[1], 67, 24 - b[0])), color("puzzleWrong"), true);
                        }
                    }
                }
                case "Creeper Beams" -> {
                    if (!s.puzzleBeams) return;
                    for (Beam beam : beams) {
                        Draw.box(new AABB(beam.a), beam.color, false);
                        Draw.box(new AABB(beam.b), beam.color, false);
                        line(Vec3.atCenterOf(beam.a), Vec3.atCenterOf(beam.b), beam.color, false);
                    }
                }
                case "Higher Blaze", "Lower Blaze" -> { if (s.puzzleBlaze) drawBlazes(); }
                case "Three Weirdos" -> {
                    if (!s.puzzleWeirdos) return;
                    if (weirdoRight != null) Draw.box(new AABB(weirdoRight), color("puzzle"), true);
                    for (BlockPos wrong : weirdoWrong) Draw.box(new AABB(wrong), color("puzzleWrong"), true);
                }
                case "Quiz" -> {
                    if (!s.puzzleQuiz || quizAnswers == null) return;
                    for (int i = 0; i < 3; i++) {
                        if (quizRight[i] && quizSpots[i] != null) Draw.box(new AABB(quizSpots[i].below()), color("puzzle"), true);
                    }
                }
                case "Teleport Maze" -> {
                    if (!s.puzzleTpMaze) return;
                    for (BlockPos pad : pads) {
                        int c = correct.contains(pad) ? (correct.size() == 1 ? color("puzzle") : color("puzzleNext"))
                                : visited.contains(pad) ? color("puzzleWrong") : 0x60FFFFFF;
                        Draw.box(new AABB(pad), c, correct.contains(pad));
                    }
                    if (best != null) line(camera(), Vec3.atCenterOf(best).add(0, 0.3, 0), color("puzzle"), true);
                }
                case "Tic Tac Toe" -> {
                    if (s.puzzleTicTacToe && tttMove != null) Draw.box(new AABB(tttMove), color("puzzle"), true);
                }
                default -> {}
            }
        } catch (Exception e) {
            // A room that isn't the puzzle we think it is shouldn't break drawing
        }
    }

    // ---- For testing ----

    static void enterForTest() {
        room = null;
    }

    static int boulderCount() { return boulder.size(); }
    static int iceCount() { return icePoints.size(); }
    static int beamCount() { return beams.size(); }
    static int waterPattern() { return waterPattern; }
    static boolean quizKnows() { return quizAnswers != null; }
    static boolean[] quizRight() { return quizRight; }
    static void quizForTest(String text) { quizMessage(text); }
}
