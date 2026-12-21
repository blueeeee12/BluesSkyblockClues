// Room detection adapted from Secret Routes (https://github.com/yourboykyle/SecretRoutes), which is based on Odin.
// That part is under this licence:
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
// The routes themselves are downloaded from Secret Routes when the game starts and aren't part of this mod.
package bluesskyblockclues.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Works out which dungeon room you're in from the blocks in the middle of it, then shows the Secret Routes route
public class SecretRoutes {
    public static final String[] FILES = {"routes.json", "pearlroutes.json", "fowroutes.json", "3ppopkaroutes.json"};
    public static final String[] FILE_NAMES = {"Normal", "Ender pearls", "FoW", "3ppopka"};
    private static final String BASE = "https://raw.githubusercontent.com/yourboykyle/SecretRoutes/main/";
    private static final String ROOMS = "src/main/resources/assets/secretroutesmod/rooms.json";
    // Every secret in every room, from Dungeon Rooms Mod by Quantizr (GPL-3.0), as kept in Secret Routes
    private static final String SPOTS = "src/main/resources/assets/secretroutesmod/secretlocations.json";
    private static final long REFRESH = 24L * 60 * 60 * 1000;
    private static final int START = -185;
    private static final Pattern SECRETS = Pattern.compile("(\\d+)/(\\d+) Secrets");

    // The blue terracotta in one corner of each room says which way the room is turned
    enum Turn {
        NORTH(15, 15), SOUTH(-15, -15), WEST(15, -15), EAST(-15, 15);
        final int x, z;
        Turn(int x, int z) { this.x = x; this.z = z; }
    }

    record RoomInfo(String name, String type, List<Integer> cores, String shape, Integer secrets) {}

    // One secret from the full list, in the list's own numbers
    record Spot(String kind, int x, int y, int z) {}

    static final class Room {
        final RoomInfo info;
        final Set<Long> parts;
        BlockPos clay;
        Turn turn;
        int step;
        boolean done;
        List<Spot> spots;
        final Set<BlockPos> clicked = new HashSet<>();
        Room(RoomInfo info, Set<Long> parts) { this.info = info; this.parts = parts; }
    }

    private static final Map<Integer, RoomInfo> byCore = new HashMap<>();
    private static volatile Map<String, JsonArray> routes = Map.of();
    private static volatile Map<String, List<Spot>> allSpots = Map.of();
    private static String loadedFile = "";
    private static volatile String status = "Not loaded yet";
    private static volatile boolean busy;
    private static final List<Room> seen = new ArrayList<>();
    private static Room current;
    private static long lastScan;
    private static long lastAdvance;
    private static int secretsFound = -1;
    private static int ticks;
    private static boolean testing;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(SecretRoutes::tick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay || current == null) return;
            Matcher m = SECRETS.matcher(ChatFormatting.stripFormatting(message.getString()));
            if (!m.find()) return;
            int found = Integer.parseInt(m.group(1));
            int total = Integer.parseInt(m.group(2));
            // Right after walking in, the action bar can still be counting the room you left
            if (System.currentTimeMillis() - enteredAt < 1500) return;
            // And it has to be this room's count, when the room's number of secrets is known
            Integer expected = current.info.secrets();
            if (expected != null && expected > 0 && total != expected) return;
            if (secretsFound >= 0 && found > secretsFound) collected(false);
            secretsFound = found;
            current.done = total > 0 && found >= total;
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (world.isClientSide() && current != null) clicked(hit.getBlockPos());
            return InteractionResult.PASS;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "secrets"), (graphics, delta) -> {
            if (!Settings.get().secretRoutes || !Settings.get().secretsHud || Hud.editing() || current == null) return;
            Hud.draw(graphics, "secrets", hudLines());
        });
    }

    private static void reset() {
        seen.clear();
        current = null;
        secretsFound = -1;
    }

    static String status() {
        return status;
    }

    static int roomCount() {
        return byCore.isEmpty() ? 0 : new HashSet<>(byCore.values()).size();
    }

    static int routeCount() {
        return routes.size();
    }

    // ---- Data ----

    private static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues").resolve("secretroutes");
    }

    static synchronized void ensure() {
        String file = FILES[Math.floorMod(Settings.get().secretRouteFile, FILES.length)];
        if (busy) return;
        boolean have = !byCore.isEmpty() && !routes.isEmpty() && file.equals(loadedFile);
        Path rooms = dir().resolve("rooms.json");
        Path route = dir().resolve(file);
        if (!have && Files.exists(rooms) && Files.exists(route)) {
            try {
                read(Files.readString(rooms), Files.readString(route), file);
                have = true;
            } catch (Exception e) {
                System.out.println("[BluesSkyblockClues] Couldn't read the saved secret routes: " + e);
            }
        }
        Path spots = dir().resolve("secretlocations.json");
        if (allSpots.isEmpty() && Files.exists(spots)) {
            try {
                readSpots(Files.readString(spots));
            } catch (Exception e) {
                System.out.println("[BluesSkyblockClues] Couldn't read the saved secret list: " + e);
            }
        }
        boolean old = !Files.exists(route) || !Files.exists(spots)
                || System.currentTimeMillis() - route.toFile().lastModified() > REFRESH;
        if (have && !old) return;
        busy = true;
        if (!have) status = "Downloading...";
        Thread.startVirtualThread(() -> {
            try {
                String roomText = get(BASE + ROOMS);
                String routeText = get(BASE + file);
                String spotText = get(BASE + SPOTS);
                read(roomText, routeText, file);
                readSpots(spotText);
                Files.createDirectories(dir());
                Files.writeString(rooms, roomText);
                Files.writeString(route, routeText);
                Files.writeString(spots, spotText);
            } catch (Exception e) {
                System.out.println("[BluesSkyblockClues] Couldn't download the secret routes: " + e);
                if (routes.isEmpty()) status = "Couldn't download. Check your connection";
            } finally {
                busy = false;
            }
        });
    }

    private static String get(String url) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).build();
        var response = Cache.HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IllegalStateException("HTTP " + response.statusCode() + " for " + url);
        return response.body();
    }

    static synchronized void readSpots(String text) {
        Map<String, List<Spot>> read = new HashMap<>();
        JsonObject object = JsonParser.parseString(text).getAsJsonObject();
        for (var entry : object.entrySet()) {
            if (!entry.getValue().isJsonArray()) continue;
            List<Spot> list = new ArrayList<>();
            for (JsonElement e : entry.getValue().getAsJsonArray()) {
                if (!e.isJsonObject()) continue;
                JsonObject o = e.getAsJsonObject();
                if (!o.has("x") || !o.has("y") || !o.has("z")) continue;
                String kind = o.has("category") ? o.get("category").getAsString().toLowerCase() : "";
                list.add(new Spot(kind, o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()));
            }
            read.put(entry.getKey().toLowerCase(), list);
        }
        allSpots = read;
        for (Room room : seen) room.spots = null;
    }

    static synchronized void read(String roomText, String routeText, String file) {
        RoomInfo[] list = new Gson().fromJson(roomText, RoomInfo[].class);
        Map<Integer, RoomInfo> cores = new HashMap<>();
        for (RoomInfo room : list) {
            if (room.cores() != null) for (int core : room.cores()) cores.put(core, room);
        }
        Map<String, JsonArray> read = new HashMap<>();
        JsonObject object = JsonParser.parseString(routeText).getAsJsonObject();
        for (var entry : object.entrySet()) {
            if (entry.getValue().isJsonArray()) read.put(entry.getKey().toLowerCase(), entry.getValue().getAsJsonArray());
        }
        byCore.clear();
        byCore.putAll(cores);
        routes = read;
        loadedFile = file;
        status = "";
        // Rooms already found keep working, but start their route over
        for (Room room : seen) {
            room.step = 0;
            room.spots = null;
        }
    }

    // ---- Finding the room ----

    static long key(int x, int z) {
        return (long) x << 32 | (z & 0xFFFFFFFFL);
    }

    // The middle of the room cell a spot is in
    static int[] centre(int x, int z) {
        int rx = (x - START + 16) >> 5;
        int rz = (z - START + 16) >> 5;
        return new int[] {(rx << 5) + START, (rz << 5) + START};
    }

    private static void tick(Minecraft client) {
        if (client.player == null || client.level == null) return;
        Settings s = Settings.get();
        if (!s.secretRoutes && !s.allSecrets && !s.puzzles) return;
        if (++ticks % 5 != 0 || testing) return;
        if (!DungeonDoors.inDungeon()) {
            if (current != null) reset();
            return;
        }
        ensure();
        int[] c = centre(client.player.getBlockX(), client.player.getBlockZ());
        // Only the 6 by 6 grid of rooms, not the boss room
        if (c[0] < START || c[0] > START + 5 * 32 || c[1] < START || c[1] > START + 5 * 32) {
            current = null;
            return;
        }
        long here = key(c[0], c[1]);
        if (current != null && current.parts.contains(here)) {
            checkNearby(client);
            return;
        }
        for (Room room : seen) {
            if (room.parts.contains(here)) {
                enter(room);
                return;
            }
        }
        current = null;
        long now = System.currentTimeMillis();
        if (byCore.isEmpty() || now - lastScan < 250 || !client.level.hasChunkAt(new BlockPos(c[0], 70, c[1]))) return;
        lastScan = now;
        Room room = scan(c[0], c[1]);
        if (room != null && room.turn != null) {
            // A bigger room can be found again from a part that hadn't loaded the first time. That made a second copy
            // with its own route and step, and the two took turns showing. Join it to the one already known instead
            for (Room known : seen) {
                if (known.info.name().equals(room.info.name())) {
                    known.parts.addAll(room.parts);
                    enter(known);
                    return;
                }
            }
            seen.add(room);
            enter(room);
        }
    }

    private static long enteredAt;

    private static void enter(Room room) {
        if (current != room) enteredAt = System.currentTimeMillis();
        current = room;
        secretsFound = -1;
    }

    static Room scan(int x, int z) {
        int top = top(x, z);
        RoomInfo info = byCore.get(core(x, z, top));
        if (info == null) return null;
        Set<Long> parts = new HashSet<>();
        grow(x, z, info.cores(), top, new HashSet<>(), parts);
        Room room = new Room(info, parts);
        turn(room, top);
        return room;
    }

    // Joins up the other cells of a bigger room
    private static void grow(int x, int z, List<Integer> cores, int top, Set<Long> visited, Set<Long> parts) {
        if (!visited.add(key(x, z)) || visited.size() > 8) return;
        Minecraft client = Minecraft.getInstance();
        if (!client.level.hasChunkAt(new BlockPos(x, 70, z)) || !cores.contains(core(x, z, top))) return;
        parts.add(key(x, z));
        grow(x + 32, z, cores, top, visited, parts);
        grow(x - 32, z, cores, top, visited, parts);
        grow(x, z + 32, cores, top, visited, parts);
        grow(x, z - 32, cores, top, visited, parts);
    }

    private static void turn(Room room, int top) {
        if (room.info.name().equals("Fairy")) {
            long part = room.parts.iterator().next();
            room.clay = new BlockPos((int) (part >> 32) - 15, top, (int) part - 15);
            room.turn = Turn.SOUTH;
            return;
        }
        // The blue clay is in a corner on the roof. Something sticking up in the middle of the room (like the
        // redstone block in Quartz Knight) makes the middle taller than the roof, so look a few blocks lower too
        for (int down = 0; down <= 8; down++) {
            int y = top - down;
            for (Turn turn : Turn.values()) {
                for (long part : room.parts) {
                    BlockPos check = new BlockPos((int) (part >> 32) + turn.x, y, (int) part + turn.z);
                    if (!blue(check)) continue;
                    boolean fits = true;
                    if (room.parts.size() > 1) {
                        for (BlockPos next : new BlockPos[] {check.north(), check.south(), check.east(), check.west()}) {
                            Block block = Minecraft.getInstance().level.getBlockState(next).getBlock();
                            if (block != Blocks.AIR && !blue(next)) fits = false;
                        }
                    }
                    if (fits) {
                        room.clay = check;
                        room.turn = turn;
                        return;
                    }
                }
            }
        }
    }

    private static boolean blue(BlockPos pos) {
        return Minecraft.getInstance().level.getBlockState(pos).getBlock() == Blocks.DYED_TERRACOTTA.blue();
    }

    static int top(int x, int z) {
        var level = Minecraft.getInstance().level;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 160; y >= 12; y--) {
            pos.set(x, y, z);
            if (!level.isEmptyBlock(pos)) return level.getBlockState(pos).getBlock() == Blocks.GOLD_BLOCK ? y - 1 : y;
        }
        return 0;
    }

    // A fingerprint of the column of blocks in the middle of the room
    static int core(int x, int z, int top) {
        var level = Minecraft.getInstance().level;
        int height = Math.max(11, Math.min(140, top));
        StringBuilder text = new StringBuilder(150);
        for (int i = 0; i < 140 - height; i++) text.append('0');
        int bedrock = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = height; y >= 12; y--) {
            pos.set(x, y, z);
            Block block = level.getBlockState(pos).getBlock();
            if (block == Blocks.AIR && bedrock >= 2 && y < 69) {
                for (int k = 0; k < y - 11; k++) text.append('0');
                break;
            }
            if (block == Blocks.BEDROCK) {
                bedrock++;
            } else {
                bedrock = 0;
                if (block == Blocks.OAK_PLANKS || block == Blocks.TRAPPED_CHEST || block == Blocks.CHEST) continue;
            }
            text.append(block);
        }
        return text.toString().hashCode();
    }

    // ---- Route positions ----

    static BlockPos actual(int rx, int ry, int rz, Room room) {
        int cx = room.clay.getX(), cz = room.clay.getZ();
        return switch (room.turn) {
            case WEST -> new BlockPos(cx - rz, ry, cz + rx);
            case NORTH -> new BlockPos(cx - rx, ry, cz - rz);
            case EAST -> new BlockPos(cx + rz, ry, cz - rx);
            case SOUTH -> new BlockPos(cx + rx, ry, cz + rz);
        };
    }

    private static BlockPos at(JsonElement element, Room room) {
        JsonArray a = element.getAsJsonArray();
        return actual(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), room);
    }

    private static List<BlockPos> list(JsonObject step, String name, Room room) {
        List<BlockPos> out = new ArrayList<>();
        if (step.has(name) && step.get(name).isJsonArray()) {
            for (JsonElement e : step.getAsJsonArray(name)) {
                if (e.isJsonArray() && e.getAsJsonArray().size() >= 3) out.add(at(e, room));
            }
        }
        return out;
    }

    static JsonArray route(Room room) {
        return room == null ? null : routes.get(room.info.name().toLowerCase());
    }

    private static JsonObject step(Room room, int index) {
        JsonArray route = route(room);
        if (route == null || index < 0 || index >= route.size() || !route.get(index).isJsonObject()) return null;
        return route.get(index).getAsJsonObject();
    }

    private static String secretType(JsonObject step) {
        if (step == null || !step.has("secret") || !step.get("secret").isJsonObject()) return "";
        JsonObject secret = step.getAsJsonObject("secret");
        return secret.has("type") ? secret.get("type").getAsString() : "";
    }

    private static BlockPos secretAt(JsonObject step, Room room) {
        if (step == null || !step.has("secret") || !step.get("secret").isJsonObject()) return null;
        JsonObject secret = step.getAsJsonObject("secret");
        return secret.has("location") ? at(secret.get("location"), room) : null;
    }

    static String label(String type) {
        return switch (type) {
            case "interact" -> "Chest / lever";
            case "item" -> "Item";
            case "bat" -> "Bat";
            case "exit", "exitroute" -> "Exit";
            default -> "Secret";
        };
    }

    private static int colorFor(String type) {
        return Colors.argb(switch (type) {
            case "item" -> "secretItem";
            case "bat" -> "secretBat";
            case "exit", "exitroute" -> "secretExit";
            default -> "secretChest";
        });
    }

    // ---- The full list of secrets ----

    private static boolean matches(String routeType, String kind) {
        return routeType.equals("item") ? kind.equals("item")
                : routeType.equals("interact") && (kind.equals("chest") || kind.equals("lever") || kind.equals("wither") || kind.isEmpty());
    }

    // The full list uses Dungeon Rooms Mod's numbers, which for some rooms are turned or shifted from the routes'.
    // The routes' own secrets show how to line the two up
    static List<Spot> spots(Room room) {
        if (room.spots != null) return room.spots;
        List<Spot> raw = allSpots.get(room.info.name().toLowerCase());
        if (raw == null) return List.of();
        List<int[]> known = new ArrayList<>();
        List<String> types = new ArrayList<>();
        JsonArray route = route(room);
        if (route != null) {
            for (JsonElement e : route) {
                if (!e.isJsonObject()) continue;
                JsonObject step = e.getAsJsonObject();
                String type = secretType(step);
                if (!type.equals("item") && !type.equals("interact")) continue;
                JsonArray at = step.getAsJsonObject("secret").getAsJsonArray("location");
                known.add(new int[] {at.get(0).getAsInt(), at.get(1).getAsInt(), at.get(2).getAsInt()});
                types.add(type);
            }
        }
        int bestTurn = 0, bestX = 0, bestZ = 0, bestVotes = 0;
        for (int turn = 0; turn < 4; turn++) {
            for (int i = 0; i < known.size(); i++) {
                for (Spot spot : raw) {
                    if (!matches(types.get(i), spot.kind())) continue;
                    int[] r = turned(turn, spot.x(), spot.z());
                    int dx = known.get(i)[0] - r[0], dz = known.get(i)[2] - r[1];
                    int votes = votes(raw, known, types, turn, dx, dz);
                    if (votes > bestVotes) { bestVotes = votes; bestTurn = turn; bestX = dx; bestZ = dz; }
                }
            }
        }
        int straight = votes(raw, known, types, 0, 0, 0);
        // Only move the list when at least two secrets agree on it, otherwise use it as it is
        if (bestVotes < 2 || bestVotes <= straight) {
            if (straight == 0 && !"1x1".equals(room.info.shape())) return room.spots = List.of();
            bestTurn = 0; bestX = 0; bestZ = 0;
        }
        List<Spot> out = new ArrayList<>();
        for (Spot spot : raw) {
            int[] r = turned(bestTurn, spot.x(), spot.z());
            out.add(new Spot(spot.kind(), r[0] + bestX, spot.y(), r[1] + bestZ));
        }
        return room.spots = out;
    }

    private static int votes(List<Spot> raw, List<int[]> known, List<String> types, int turn, int dx, int dz) {
        int votes = 0;
        for (int k = 0; k < known.size(); k++) {
            for (Spot other : raw) {
                if (!matches(types.get(k), other.kind())) continue;
                int[] o = turned(turn, other.x(), other.z());
                if (Math.abs(o[0] + dx - known.get(k)[0]) + Math.abs(other.y() - known.get(k)[1])
                        + Math.abs(o[1] + dz - known.get(k)[2]) <= 1) { votes++; break; }
            }
        }
        return votes;
    }

    private static int[] turned(int turn, int x, int z) {
        return switch (turn) {
            case 1 -> new int[] {-z, x};
            case 2 -> new int[] {-x, -z};
            case 3 -> new int[] {z, -x};
            default -> new int[] {x, z};
        };
    }

    static String kindLabel(String kind) {
        return switch (kind) {
            case "chest" -> "Chest";
            case "lever" -> "Lever";
            case "item" -> "Item";
            case "bat" -> "Bat";
            case "wither" -> "Wither essence";
            default -> null;
        };
    }

    static int kindColor(String kind) {
        return Colors.argb(switch (kind) {
            case "lever" -> "secretLever";
            case "item" -> "secretItem";
            case "bat" -> "secretBat";
            case "wither" -> "secretEssence";
            default -> "secretChest";
        });
    }

    // What an "interact" secret actually is, from the full list
    private static String refine(String type, BlockPos at, Room room) {
        if (!type.equals("interact")) return label(type);
        for (Spot spot : spots(room)) {
            BlockPos pos = actual(spot.x(), spot.y(), spot.z(), room);
            if (pos.distManhattan(at) <= 1 && kindLabel(spot.kind()) != null) return kindLabel(spot.kind());
        }
        return label(type);
    }

    // Secrets of the rooms you've been in, for the dungeon map
    record MapSpot(BlockPos pos, String kind, boolean done) {}

    static List<MapSpot> mapSpots() {
        List<MapSpot> out = new ArrayList<>();
        for (Room room : seen) {
            if (room.turn == null) continue;
            for (Spot spot : spots(room)) {
                if (kindLabel(spot.kind()) == null) continue;
                BlockPos pos = actual(spot.x(), spot.y(), spot.z(), room);
                out.add(new MapSpot(pos, spot.kind(), room.done || room.clicked.contains(pos)));
            }
        }
        return out;
    }

    // ---- Moving along the route ----

    private static void collected(boolean click) {
        long now = System.currentTimeMillis();
        if (!click && now - lastAdvance < 1500) return;
        next();
        lastAdvance = now;
    }

    static void next() {
        JsonArray route = route(current);
        if (route != null && current.step < route.size()) current.step++;
    }

    static void previous() {
        if (current != null && current.step > 0) current.step--;
    }

    static void restart() {
        if (current != null) current.step = 0;
    }

    private static void clicked(BlockPos pos) {
        current.clicked.add(pos.immutable());
        JsonObject step = step(current, current.step);
        BlockPos secret = secretAt(step, current);
        if (secret != null && secretType(step).equals("interact") && secret.distManhattan(pos) <= 1) collected(true);
    }

    private static void checkNearby(Minecraft client) {
        JsonObject step = step(current, current.step);
        BlockPos secret = secretAt(step, current);
        if (secret == null) return;
        String type = secretType(step);
        double distance = client.player.position().distanceTo(Vec3.atBottomCenterOf(secret));
        if ((type.equals("item") && distance < 1.6) || ((type.equals("exit") || type.equals("exitroute")) && distance < 2.5)) {
            collected(false);
        }
    }

    // ---- Drawing ----

    private static List<String> hudLines() {
        List<String> lines = new ArrayList<>();
        JsonArray route = route(current);
        lines.add("Room: " + current.info.name());
        if (current.done) {
            lines.add("All secrets found");
        } else if (route == null) {
            lines.add("No route for this room");
        } else if (current.step >= route.size()) {
            lines.add("Route done");
        } else {
            JsonObject now = step(current, current.step);
            BlockPos at = secretAt(now, current);
            lines.add("Secret " + (current.step + 1) + "/" + route.size() + ": "
                    + (at == null ? label(secretType(now)) : refine(secretType(now), at, current)));
        }
        return lines;
    }

    private static Vec3 middle(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5);
    }

    private static void draw() {
        Settings s = Settings.get();
        if (current == null || current.turn == null) return;
        boolean walls = s.secretThroughWalls;
        JsonArray route = route(current);

        // Every secret in the room, each kind in its own color, without numbers so it doesn't look like a second route
        if (s.allSecrets) {
            for (Spot spot : spots(current)) {
                String name = kindLabel(spot.kind());
                if (name == null) continue;
                BlockPos pos = actual(spot.x(), spot.y(), spot.z(), current);
                boolean got = current.done || current.clicked.contains(pos);
                int color = kindColor(spot.kind()) & 0x00FFFFFF | (got ? 0x40000000 : 0xC0000000);
                Draw.box(new AABB(pos), color, walls);
                if (!got) Markers.mark(pos, name, color, false);
            }
        }

        // The route goes away once the room's secrets are all found
        if (!s.secretRoutes || route == null || current.done) return;
        JsonObject step = step(current, current.step);
        if (step == null) return;
        // The line you walk: from the last secret through each stop to this one
        List<BlockPos> path = new ArrayList<>();
        BlockPos before = current.step > 0 ? secretAt(step(current, current.step - 1), current) : null;
        if (before != null) path.add(before);
        path.addAll(list(step, "locations", current));
        int line = Colors.argb("routeLine");
        for (int i = 1; i < path.size(); i++) {
            var gizmo = Gizmos.line(middle(path.get(i - 1)), middle(path.get(i)), line, 3.0f);
            if (walls) gizmo.setAlwaysOnTop();
        }
        for (BlockPos pos : list(step, "etherwarps", current)) {
            Draw.box(new AABB(pos), Colors.argb("routeEther"), walls);
        }
        for (BlockPos pos : list(step, "mines", current)) {
            Draw.box(new AABB(pos), Colors.argb("routeMine"), walls);
        }
        for (BlockPos pos : list(step, "interacts", current)) {
            Draw.box(new AABB(pos), Colors.argb("routeInteract"), walls);
            Markers.mark(pos, "Click", Colors.argb("routeInteract"), false);
        }
        for (BlockPos pos : list(step, "tnts", current)) {
            Draw.box(new AABB(pos), Colors.argb("routeTnt"), walls);
            Markers.mark(pos, "Superboom", Colors.argb("routeTnt"), false);
        }
        for (BlockPos pos : list(step, "enderpearls", current)) {
            Markers.mark(pos, "Ender pearl", Colors.argb("routeEther"), false);
        }
        BlockPos secret = secretAt(step, current);
        if (secret != null) {
            String type = secretType(step);
            int color = colorFor(type);
            Draw.box(new AABB(secret), color, walls);
            Markers.mark(secret, (current.step + 1) + ". " + refine(type, secret, current), color, false);
        }
    }

    // ---- For the puzzle solvers ----

    // Secret Routes' room names for the puzzle rooms, matched to the names the solvers use (found by comparing the
    // room fingerprints of both lists)
    private static final Map<String, String> PUZZLES = Map.ofEntries(
            Map.entry("Water Puzzle", "Water Board"), Map.entry("Boxes-Room", "Boulder"),
            Map.entry("Creeper-Room", "Creeper Beams"), Map.entry("Blaze-Room-1-Low", "Higher Blaze"),
            Map.entry("Blaze-Room-1-High", "Lower Blaze"), Map.entry("Ice-Silverfish-Room", "Ice"),
            Map.entry("Ice-Path", "Ice"), Map.entry("Trivia-Room", "Quiz"),
            Map.entry("Teleport-Pad-Room", "Teleport Maze"), Map.entry("Three-Chests", "Three Weirdos"),
            Map.entry("Tic-Tac-Toe-1", "Tic Tac Toe"), Map.entry("Blood Room", "Blood"));

    static String puzzle() {
        return current == null || current.turn == null ? "" : PUZZLES.getOrDefault(current.info.name(), "");
    }

    static Object roomNow() {
        return current;
    }

    // A spot in the room you're in, from the puzzle's own numbers
    static BlockPos real(int x, int y, int z) {
        return actual(x, y, z, current);
    }

    static BlockPos relative(BlockPos pos) {
        int dx = pos.getX() - current.clay.getX(), dz = pos.getZ() - current.clay.getZ();
        return switch (current.turn) {
            case WEST -> new BlockPos(dz, pos.getY(), -dx);
            case NORTH -> new BlockPos(-dx, pos.getY(), -dz);
            case EAST -> new BlockPos(-dz, pos.getY(), dx);
            case SOUTH -> new BlockPos(dx, pos.getY(), dz);
        };
    }

    // ---- For the debug file ----

    static List<String> describe() {
        List<String> out = new ArrayList<>();
        Minecraft client = Minecraft.getInstance();
        int[] c = centre(client.player.getBlockX(), client.player.getBlockZ());
        int top = top(c[0], c[1]);
        int core = core(c[0], c[1], top);
        RoomInfo info = byCore.get(core);
        out.add("Secret routes: " + roomCount() + " rooms, " + routeCount() + " routes and " + allSpots.size() + " secret lists loaded " + status);
        out.add("Room cell middle " + c[0] + "," + c[1] + " top " + top + " core " + core + " -> " + (info == null ? "no match" : info.name()));
        if (current != null) {
            out.add("Current room " + current.info.name() + " turned " + current.turn + " corner " + current.clay
                    + " step " + current.step + " cells " + current.parts.size());
        }
        return out;
    }

    // Lets the test put you in a room without a real dungeon
    static void setForTest(String name, BlockPos clay, String turn) {
        RoomInfo info = new RoomInfo(name, "PUZZLE", List.of(), "1x1", null);
        Room room = new Room(info, Set.of());
        room.clay = clay;
        room.turn = Turn.valueOf(turn);
        current = room;
        testing = true;
    }

    static int spotCountForTest() {
        return current == null ? -1 : spots(current).size();
    }

    static void doneForTest() {
        current.done = true;
    }

    static Object currentForTest() {
        return current;
    }
}
