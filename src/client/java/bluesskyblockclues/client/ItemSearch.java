// Remembers what's in your menus and chests so you can search them, like SkyOcean's item search
package bluesskyblockclues.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class ItemSearch {
    public static final String KEY_NAME = "Item search";

    // Counts can be far above a normal stack, so they're kept separately
    public record Stored(ItemStack stack, long count) {}

    // Where one lot of an item is. The place says which menu or chest
    public record Spot(String place, long count) {}

    public record Result(String name, ItemStack icon, long count, List<Spot> spots) {}

    private static final Codec<Stored> STORED = RecordCodecBuilder.create(i -> i.group(
            ItemStack.CODEC.fieldOf("item").forGetter(Stored::stack),
            Codec.LONG.fieldOf("count").forGetter(Stored::count)).apply(i, Stored::new));
    private static final Codec<Map<String, List<Stored>>> CODEC =
            Codec.unboundedMap(Codec.STRING, STORED.listOf());

    private static final Pattern STORED_LINE = Pattern.compile("^Stored: ([\\d,]+)/.*");
    private static final Pattern GEM_LINE = Pattern.compile("^\\s*(Rough|Flawed|Fine|Flawless): ([\\d,]+).*");
    private static final Pattern PETS = Pattern.compile("(\\(\\d+/\\d+\\) )?Pets.*");
    private static final Pattern MUSEUM = Pattern.compile("(\\(\\d+/\\d+\\) )?Museum .*");
    // The parts fitted to a drill are written on the drill itself
    private static final String[] DRILL_PARTS = {"drill_part_fuel_tank", "drill_part_engine", "drill_part_upgrade_module"};
    // Item names from Hypixel, for showing those parts properly
    private static volatile Map<String, String> names = Map.of();
    private static boolean askedForNames;
    // Goes up when the names arrive so an open search can refresh
    static volatile int version;
    private static final Pattern ACCESSORIES = Pattern.compile("Accessory Bag( \\(\\d+/\\d+\\))?");

    private static final Map<String, List<Stored>> saved = new LinkedHashMap<>();
    private static boolean loaded;

    static KeyMapping key;
    private static boolean openScreen;
    private static String openWith = "";

    // The chest you just right clicked
    private static BlockPos clicked;
    private static long clickedAt;

    // What to light up after picking a result
    private static String highlight;
    private static long highlightUntil;
    private static BlockPos guide;
    private static long guideUntil;
    private static int ticks;

    public static void init(KeyMapping.Category category) {
        key = KeyMappingHelper.registerKeyMapping(new KeyMapping(KEY_NAME, InputConstants.KEY_O, category));

        ClientTickEvents.END_CLIENT_TICK.register(ItemSearch::tick);
        LevelRenderEvents.BEFORE_GIZMOS.register(context -> drawGuide());
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() && level.getBlockState(hit.getBlockPos()).getBlock() instanceof ChestBlock) {
                clicked = hit.getBlockPos().immutable();
                clickedAt = System.currentTimeMillis();
            }
            return InteractionResult.PASS;
        });

        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof AbstractContainerScreen<?> menu)) return;

            // Pressing the key over an item searches for it
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
                if (!key.matches(event) || !Hotkeys.enabled(KEY_NAME) || !Settings.get().itemSearch) return true;
                Slot slot = ItemLocking.slotUnderMouse(menu);
                if (slot == null || !slot.hasItem()) return true;
                open(name(slot.getItem()));
                client.player.closeContainer();
                return false;
            });

            // Taking the item you looked for stops it lighting up
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (highlight != null) {
                    Slot slot = ItemLocking.slotUnderMouse(menu);
                    if (slot != null && slot.hasItem() && matches(slot.getItem())) {
                        highlight = null;
                        guide = null;
                    }
                }
                return true;
            });

            if (!(screen instanceof ContainerScreen chest) || !Settings.get().itemSearch) return;
            String title = chest.getTitle().getString();
            BlockPos at = null;
            if ((title.equals("Chest") || title.equals("Large Chest")) && clicked != null
                    && System.currentTimeMillis() - clickedAt < 3000 && onOwnIsland(client)) {
                at = canonical(client, clicked);
                clicked = null;
            }
            BlockPos pos = at;
            ScreenEvents.remove(screen).register(closed -> capture(title, chest, pos));
        });
    }

    public static void open(String query) {
        openScreen = true;
        openWith = query;
    }

    private static void tick(Minecraft client) {
        ticks++;
        if (client.player == null) return;
        while (key.consumeClick()) {
            if (Hotkeys.enabled(KEY_NAME) && Settings.get().itemSearch) open("");
        }
        // Wait for chat to close before opening
        if (openScreen && client.gui.screen() == null) {
            openScreen = false;
            client.gui.setScreen(new ItemSearchScreen(openWith));
        }
        // Forget chests that were broken or moved
        if (ticks % 100 == 0 && Settings.get().itemSearch && onOwnIsland(client)) {
            load();
            boolean removed = saved.keySet().removeIf(place -> {
                BlockPos pos = chestPos(place);
                if (pos == null || !client.level.hasChunkAt(pos)) return false;
                return !(client.level.getBlockState(pos).getBlock() instanceof ChestBlock)
                        || !canonical(client, pos).equals(pos);
            });
            if (removed) write();
        }
    }

    private static boolean onOwnIsland(Minecraft client) {
        if (!Stats.area().equals("Private Island")) return false;
        var board = client.level.getScoreboard();
        for (var team : board.getPlayerTeams()) {
            String line = ChatFormatting.stripFormatting(
                    team.getPlayerPrefix().getString() + team.getPlayerSuffix().getString());
            // Don't record a friend's chests while visiting
            if (line.contains("'s Island") || line.contains("Island Guest")) return false;
        }
        return true;
    }

    // Both halves of a double chest count as one
    private static BlockPos canonical(Minecraft client, BlockPos pos) {
        BlockState state = client.level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return pos;
        BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
        return other.asLong() < pos.asLong() ? other : pos;
    }

    // A fitted part's place ends with "|" and the drill's name
    private static String base(String place) {
        int bar = place.indexOf('|');
        return bar < 0 ? place : place.substring(0, bar);
    }

    private static String drill(String place) {
        int bar = place.indexOf('|');
        return bar < 0 ? null : place.substring(bar + 1);
    }

    private static BlockPos chestPos(String place) {
        place = base(place);
        return place.startsWith("chest:") ? BlockPos.of(Long.parseLong(place.substring(6))) : null;
    }

    private static void capture(String title, ContainerScreen chest, BlockPos pos) {
        var container = chest.getMenu().getContainer();
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) items.add(container.getItem(i).copy());
        capture(title, items, pos);
    }

    // Works out which menu this is from its title and keeps the real items in it
    static void capture(String title, List<ItemStack> items, BlockPos pos) {
        String place;
        List<Stored> found = new ArrayList<>();
        if (pos != null) {
            place = "chest:" + pos.asLong();
            for (ItemStack stack : items) add(found, stack, stack.getCount());
        } else if (title.endsWith(" Sack")) {
            place = "sack:" + title;
            for (ItemStack stack : items) readSack(found, stack);
        } else if (title.startsWith("The Forge")) {
            place = "forge:The Forge";
            // Only the slots with something cooking have a timer
            for (ItemStack stack : items) {
                if (hasLine(stack, "Time Remaining:")) add(found, stack, stack.getCount());
            }
        } else {
            if (title.startsWith("Wardrobe")) place = "wardrobe:" + title;
            else if (ACCESSORIES.matcher(title).matches()) place = "accessories:" + title;
            else if (title.equals("Personal Vault")) place = "vault:" + title;
            else if (title.equals("Your Equipment and Stats")) place = "equipment:" + title;
            else if (PETS.matcher(title).matches()) place = "pets:" + title;
            else if (title.startsWith("Quiver")) place = "quiver:" + title;
            else if (title.startsWith("Potion Bag")) place = "potionbag:" + title;
            else if (title.startsWith("Fishing Bag")) place = "fishingbag:" + title;
            else if (title.startsWith("Rift Storage")) place = "rift:" + title;
            else if (MUSEUM.matcher(title).matches()) place = "museum:" + title;
            else return;
            for (int i = 0; i < items.size(); i++) {
                // The equipment menu also shows your armor and stats
                if (place.startsWith("equipment") && i != 10 && i != 19 && i != 28 && i != 37) continue;
                // Menu buttons don't have a SkyBlock ID
                if (!skyblockId(items.get(i)).isEmpty()) add(found, items.get(i), items.get(i).getCount());
            }
        }
        load();
        if (found.isEmpty()) saved.remove(place);
        else saved.put(place, found);
        write();
    }

    private static void add(List<Stored> found, ItemStack stack, long count) {
        if (!stack.isEmpty() && count > 0) found.add(new Stored(stack.copyWithCount(1), count));
    }

    private static void readSack(List<Stored> found, ItemStack stack) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) return;
        for (Component component : lore.lines()) {
            String line = ChatFormatting.stripFormatting(component.getString()).trim();
            Matcher m = STORED_LINE.matcher(line);
            if (m.matches()) {
                add(found, stack, number(m.group(1)));
                return;
            }
            // Gemstone sacks list each quality separately
            m = GEM_LINE.matcher(line);
            if (m.matches()) {
                ItemStack gem = stack.copy();
                String base = name(stack).replaceFirst("s?$", "").replaceFirst(" Gemstone$", "");
                gem.set(DataComponents.CUSTOM_NAME, Component.literal(m.group(1) + " " + base + " Gemstone"));
                add(found, gem, number(m.group(2)));
            }
        }
    }

    private static boolean hasLine(ItemStack stack, String start) {
        ItemLore lore = stack.get(DataComponents.LORE);
        return lore != null && lore.lines().stream()
                .anyMatch(l -> ChatFormatting.stripFormatting(l.getString()).trim().startsWith(start));
    }

    private static long number(String text) {
        return Long.parseLong(text.replace(",", ""));
    }

    static String name(ItemStack stack) {
        return ChatFormatting.stripFormatting(stack.getHoverName().getString()).trim();
    }

    static String skyblockId(ItemStack stack) {
        return Cache.data(stack).getStringOr("id", "");
    }

    // Which filter button a place belongs under
    static String category(String place) {
        if (place.startsWith("inventory")) return "Inventory";
        if (place.startsWith("storage")) return "Storage";
        if (place.startsWith("chest")) return "Chests";
        if (place.startsWith("sack")) return "Sacks";
        return "Other";
    }

    static String describe(String place) {
        String drill = drill(place);
        if (drill != null) return describe(base(place)) + ", fitted to " + drill;
        if (place.equals("inventory")) return "Inventory";
        if (place.startsWith("storage:")) {
            int page = Integer.parseInt(place.substring(8));
            return page < 9 ? "Ender Chest page " + (page + 1) : "Backpack slot " + (page - 8);
        }
        BlockPos pos = chestPos(place);
        if (pos != null) return "Island chest at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
        return place.substring(place.indexOf(':') + 1);
    }

    // Everything known, grouped by item name
    static List<Result> results() {
        load();
        Map<String, List<Stored>> all = new LinkedHashMap<>();
        var player = Minecraft.getInstance().player;
        if (player != null) {
            List<Stored> carried = new ArrayList<>();
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                // Slot 9 of the hotbar is the SkyBlock menu
                if (!skyblockId(stack).equals("SKYBLOCK_MENU")) add(carried, stack, stack.getCount());
            }
            all.put("inventory", carried);
        }
        StoragePreview.pages().forEach((page, items) -> {
            List<Stored> list = new ArrayList<>();
            for (ItemStack stack : items) add(list, stack, stack.getCount());
            all.put("storage:" + page, list);
        });
        all.putAll(saved);
        return group(all);
    }

    static List<Result> group(Map<String, List<Stored>> all) {
        Map<String, ItemStack> icons = new LinkedHashMap<>();
        Map<String, Map<String, Long>> counts = new HashMap<>();
        all.forEach((place, list) -> {
            for (Stored stored : list) {
                String name = name(stored.stack());
                icons.putIfAbsent(name, stored.stack());
                counts.computeIfAbsent(name, n -> new LinkedHashMap<>()).merge(place, stored.count(), Long::sum);

                for (ItemStack part : parts(stored.stack())) {
                    String partName = name(part);
                    icons.putIfAbsent(partName, part);
                    counts.computeIfAbsent(partName, n -> new LinkedHashMap<>())
                            .merge(place + "|" + name, stored.count(), Long::sum);
                }
            }
        });
        List<Result> results = new ArrayList<>();
        icons.forEach((name, icon) -> {
            List<Spot> spots = counts.get(name).entrySet().stream()
                    .map(e -> new Spot(e.getKey(), e.getValue()))
                    .sorted((a, b) -> Long.compare(b.count(), a.count())).toList();
            results.add(new Result(name, icon, spots.stream().mapToLong(Spot::count).sum(), spots));
        });
        return results;
    }

    private static List<ItemStack> parts(ItemStack drill) {
        CustomData data = drill.get(DataComponents.CUSTOM_DATA);
        if (data == null) return List.of();
        CompoundTag tag = Cache.data(drill);
        List<ItemStack> parts = new ArrayList<>();
        Item[] icons = {Items.BUCKET, Items.PISTON, Items.COMPARATOR};
        for (int i = 0; i < DRILL_PARTS.length; i++) {
            String id = tag.getStringOr(DRILL_PARTS[i], "").toUpperCase();
            if (id.isEmpty()) continue;
            fetchNames();
            ItemStack part = new ItemStack(icons[i]);
            part.set(DataComponents.CUSTOM_NAME, Component.literal(names.getOrDefault(id, pretty(id))));
            part.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Drill part"))));
            parts.add(part);
        }
        return parts;
    }

    private static String pretty(String id) {
        StringBuilder text = new StringBuilder();
        for (String word : id.split("_")) {
            if (word.isEmpty()) continue;
            text.append(text.isEmpty() ? "" : " ").append(word.charAt(0)).append(word.substring(1).toLowerCase());
        }
        return text.toString();
    }

    private static void fetchNames() {
        if (askedForNames) return;
        askedForNames = true;
        var request = HttpRequest.newBuilder(URI.create("https://api.hypixel.net/v2/resources/skyblock/items")).build();
        Cache.HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
            try {
                if (error != null || response.statusCode() != 200) throw new IllegalStateException("No item list", error);
                Map<String, String> found = new HashMap<>();
                for (JsonElement element : JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("items")) {
                    JsonObject item = element.getAsJsonObject();
                    if (item.has("name")) {
                        found.put(item.get("id").getAsString(), ChatFormatting.stripFormatting(item.get("name").getAsString()));
                    }
                }
                names = found;
                version++;
            } catch (Exception e) {
                System.out.println("[BluesSkyblockClues] Couldn't get item names: " + e);
                askedForNames = false;
            }
        });
    }

    // Lights up the item you picked, as each slot is drawn
    public static void drawSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (highlight == null || System.currentTimeMillis() > highlightUntil) return;
        ItemStack stack = slot.getItem();
        if (!stack.isEmpty() && matches(stack)) {
            graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x99000000 | Colors.rgb("search"));
        }
    }

    private static boolean matches(ItemStack stack) {
        if (name(stack).equals(highlight)) return true;
        // Gem qualities live in the lore of one sack item
        String gem = name(stack).replaceFirst(" Gemstones?$", "");
        return highlight.endsWith(" " + gem + " Gemstone");
    }

    // Takes you to where an item is, as if you had typed the command yourself
    static void goTo(Result result, Spot spot) {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null) return;
        // A fitted part is found by lighting up its drill
        highlight = drill(spot.place()) != null ? drill(spot.place()) : result.name();
        highlightUntil = System.currentTimeMillis() + 60_000;
        mc.gui.setScreen(null);

        String place = base(spot.place());
        BlockPos pos = chestPos(place);
        if (pos != null) {
            guide = pos;
            guideUntil = System.currentTimeMillis() + 90_000;
            if (!Stats.area().equals("Private Island")) {
                // The chest is on your island, so go there first; the line to it shows up when you arrive
                player.connection.sendCommand("warp home");
                say(result.name() + " is in a chest on your island at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
                        + ". Warping you there.");
            } else {
                say(result.name() + " is in the chest at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
            }
        } else if (place.equals("inventory")) {
            mc.gui.setScreen(new InventoryScreen(player));
        } else if (place.startsWith("storage:")) {
            int page = Integer.parseInt(place.substring(8));
            player.connection.sendCommand(page < 9 ? "enderchest " + (page + 1) : "backpack " + (page - 8));
        } else {
            String command = switch (place.substring(0, place.indexOf(':'))) {
                case "sack" -> "sacks";
                case "wardrobe" -> "wardrobe";
                case "accessories" -> "accessories";
                case "equipment" -> "equipment";
                case "pets" -> "pets";
                case "quiver" -> "quiver";
                case "potionbag" -> "potionbag";
                case "fishingbag" -> "fishingbag";
                // Places you have to travel to
                case "museum" -> "warp museum";
                case "forge" -> "warp forge";
                case "rift" -> "warp rift";
                case "vault" -> "warp hub";
                default -> null;
            };
            if (command != null) player.connection.sendCommand(command);
            String where = switch (place.substring(0, place.indexOf(':'))) {
                case "museum" -> " Warping you to the Museum (if you haven't unlocked that warp, it's in the Hub).";
                case "forge" -> " Warping you to the Forge.";
                case "rift" -> " Warping you to the Rift.";
                case "vault" -> " Your Personal Vault is in the Hub's bank. Warping you to the Hub.";
                default -> "";
            };
            say(result.name() + ": " + describe(spot.place()) + where);
        }
    }

    // Puts the get-from-sacks command in chat for you to finish
    static void fromSack(Result result) {
        String id = skyblockId(result.icon());
        if (id.isEmpty()) id = result.name().toUpperCase().replace("'", "").replace(' ', '_');
        Minecraft.getInstance().gui.setScreen(new ChatScreen("/gfs " + id + " ", false));
    }

    private static void drawGuide() {
        if (guide == null || System.currentTimeMillis() > guideUntil) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !Stats.area().equals("Private Island")) return;
        Draw.box(new AABB(guide), Colors.argb("search"), 2, true);
        Camera camera = mc.gameRenderer.mainCamera();
        var look = camera.forwardVector();
        Vec3 start = camera.position().add(look.x(), look.y(), look.z());
        Gizmos.line(start, Vec3.atCenterOf(guide), Colors.argb("search"), 2.0f).setAlwaysOnTop();
    }

    static void forget() {
        load();
        saved.clear();
        write();
    }

    private static void say(String text) {
        Minecraft.getInstance().player.sendSystemMessage(
                Component.literal("[BluesSkyblockClues] " + text).withStyle(ChatFormatting.AQUA));
    }

    private static RegistryOps<Tag> ops() {
        return Minecraft.getInstance().player.registryAccess().createSerializationContext(NbtOps.INSTANCE);
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues-items.nbt");
    }

    private static void load() {
        if (loaded || Minecraft.getInstance().player == null) return;
        loaded = true;
        try {
            if (Files.exists(file())) saved.putAll(CODEC.parse(ops(), NbtIo.read(file())).getOrThrow());
        } catch (Exception e) {
            System.out.println("[BluesSkyblockClues] Couldn't read saved items: " + e);
        }
    }

    private static void write() {
        if (Minecraft.getInstance().player == null) return;
        try {
            // An item picked up under another server's data can't be written now, so it's left out
            // rather than stopping everything else from being saved
            var ops = ops();
            Map<String, List<Stored>> writable = new LinkedHashMap<>();
            for (var place : saved.entrySet()) {
                List<Stored> good = place.getValue().stream()
                        .filter(item -> STORED.encodeStart(ops, item).result().isPresent()).toList();
                if (!good.isEmpty()) writable.put(place.getKey(), good);
            }
            NbtIo.write((CompoundTag) CODEC.encodeStart(ops, writable).getOrThrow(), file());
        } catch (Exception e) {
            System.out.println("[BluesSkyblockClues] Couldn't save items: " + e);
        }
    }
}
