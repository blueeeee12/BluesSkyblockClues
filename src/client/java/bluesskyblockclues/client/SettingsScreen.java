package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.KeyMapping;
import net.minecraft.util.Mth;
import net.minecraft.network.chat.Component;

public class SettingsScreen extends Screen {
    private static final String[] TABS = {"Slayers", "Dungeons",
            "Tools", "Trackers", "Scatha", "Locations", "Routes",
            "Fishing", "Foraging", "Garden",
            "Utilities", "Inventory", "Chat & sound", "HUD", "Media", "Collections",
            "Performance", "Menu", "Visuals", "Cosmetics", "Crosshair", "Viewmodel"};
    // Sidebar headings, and the first tab under each
    private static final String[] GROUPS = {"COMBAT", "MINING", "FISHING", "FORAGING", "FARMING", "GENERAL", "MISC"};
    private static final int[] GROUP_STARTS = {0, 2, 7, 8, 9, 10, 16};
    private static final int VIEWMODEL = java.util.Arrays.asList(TABS).indexOf("Viewmodel");
    private static final String[] STYLES = {"Outline", "Filled", "Both"};
    private static final int SIDE = 88;
    private static final int TOP = 28;
    // Row height the widgets are laid out for
    private static final int ROW = 19;
    private static final int WHEEL_HEIGHT = 76;
    private static final int RADIUS = 33;

    private enum Type { HEADER, TOGGLE, SLIDER, BUTTON, COLOR, WHEEL, HEX, PREVIEW, INFO, TEXT }

    private static class Row {
        final Type type;
        final String name;
        BooleanSupplier on;
        IntSupplier value;
        IntConsumer set;
        int min;
        int max;
        Supplier<String> text;
        Runnable click;
        // Set on rows that have a color drop-down, and on the rows inside it
        String color;
        boolean inside;
        // Set on section headings you can open and close
        String key;
        boolean expanded;
        int size;
        // The hotkey feature this row controls, if it has one
        String hotkey;

        Row(Type type, String name) {
            this.type = type;
            this.name = name;
        }

        int height() {
            int row = Settings.get().menuRow;
            return type == Type.WHEEL ? WHEEL_HEIGHT : type == Type.PREVIEW ? 48 : type == Type.HEADER ? row + 3 : row;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    // Reopens on the tab you used last, with the same drop-downs open
    private static int tab = 0;
    private static final Set<String> open = new HashSet<>();
    private final Map<String, float[]> hsv = new HashMap<>();
    private int scroll = 0;
    private static final int HEADING = 12;
    private String query = "";
    private EditBox search;
    private Row dragging;
    private Row wheel;
    // The number or hex box being typed in
    private Row typing;
    private String typed = "";
    private boolean fresh;
    // Waiting for the new menu key
    private boolean binding;
    private boolean presetsOpen;
    // Where you grabbed the title bar, while moving the menu
    private double[] grab;

    // A section to scroll to when opening, and the screen to go back to afterwards
    private String jumpTo;
    private Screen back;

    public SettingsScreen() {
        super(Component.literal("BluesSkyblockClues"));
    }

    // Opens on one section, already unfolded
    static SettingsScreen at(String tabName, String section, Screen back) {
        int whichTab = Math.max(0, java.util.Arrays.asList(TABS).indexOf(tabName));
        tab = whichTab;
        Settings.get().menuSections.put(TABS[whichTab] + "/" + section, true);
        SettingsScreen screen = new SettingsScreen();
        screen.jumpTo = section;
        screen.back = back;
        return screen;
    }

    @Override
    protected void init() {
        search = new EditBox(font, 0, 0, 120, 14, Component.literal("Search settings"));
        search.setMaxLength(30);
        search.setHint(Component.literal("Search..."));
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            scroll = 0;
            build();
        });
        build();
        if (jumpTo != null) {
            int above = 0;
            for (Row row : rows) {
                if (row.type == Type.HEADER && row.name.equals(jumpTo)) {
                    scroll = above;
                    break;
                }
                above += row.height();
            }
            jumpTo = null;
        }
    }

    private void header(String name) {
        currentHeader = name;
        rows.add(new Row(Type.HEADER, name));
    }

    // Rows whose name isn't the same as the feature they switch: "Section/Row" or just "Row"
    private static final Map<String, String> KEYED = new HashMap<>();
    static {
        String[] pairs = {
            "Mining helpers/Lantern and wisp radius", "Lantern radius",
            "Cat ears/Cat ears on you", "Cat ears", "Dog ears/Dog ears on you", "Dog ears",
            "Thigh highs/Thigh highs on you", "Thigh highs",
            "Glacite Mineshaft/Corpse ESP (through walls, ban risk)", "Corpse ESP",
            "Glacite Mineshaft/Entrance waypoint", "Mineshaft entrance",
            "Glacite Mineshaft/Possible corpse spots", "Corpse spots",
            "Glacite Mineshaft/Automatic route through corpse spots", "Mineshaft route",
            "Glacite Mineshaft/Announce the mineshaft (party chat if in one)", "Mineshaft announcer",
            "Glacite Mineshaft/List its corpses (party chat if in one)", "List mineshaft corpses",
            "Crystal Hollows/Location waypoints", "Hollows waypoints",
            "Crystal Hollows/Minimap", "Hollows minimap",
            "Crystal Hollows/Structure scanner", "Hollows structure scanner",
            "Treasure chests/Chest tracker", "Treasure chest tracker",
            "Nucleus run splits/Enabled", "Nucleus run timer",
            "Nucleus run splits/This run", "Restart nucleus timer",
            "Mining events/Event display", "Mining event display",
            "Dwarven Base Camp/Commission waypoints", "Base camp commissions",
            "Spotify player/Show Spotify player", "Spotify player",
            "Inventory HUD/Show inventory on screen", "Inventory HUD",
            "On-screen text/Ping", "Ping display", "On-screen text/TPS", "TPS display", "On-screen text/FPS", "FPS display",
            "Appearance/Beacon beam", "Waypoint beam", "Appearance/Tracer", "Waypoint tracer",
            "Appearance/Through walls", "Waypoints through walls",
            "Routes/Saved routes", "Open saved routes",
            "Looking-at highlight/Enabled", "Looking-at highlight",
            "Inventory buttons/Enabled", "Inventory buttons",
            "Party chat commands/Enabled", "Party commands",
            "Custom crosshair/Enabled", "Custom crosshair",
            "Also show it/In third person (behind)", "Crosshair: In third person (behind)",
            "Also show it/In third person (front)", "Crosshair: In third person (front)",
            "Also show it/With the F3 crosshair", "Crosshair: With the F3 crosshair",
            "Also show it/In spectator mode", "Crosshair: In spectator mode",
            "Also show it/With HUD hidden (F1)", "Crosshair: With HUD hidden (F1)",
            "Also show it/Over menus and chat", "Crosshair: Over menus and chat",
            "Profit tracker/Enabled", "Profit tracker",
            "Profit tracker/Separate gemstones", "Profit tracker: separate gemstones",
            "Profit tracker/Idle timer when profit stops", "Profit idle timer",
            "Profit tracker/Timer", "Pause or resume profit timer",
            "Profit tracker/Start over", "Reset profit tracker",
            "Item tracker/Enabled", "Item tracker", "Item tracker/Start over", "Reset item tracker",
            "Powder tracker/Enabled", "Powder tracker", "Powder tracker/Start over", "Reset powder tracker",
            "Powder tracker/Track mithril", "Powder: Mithril", "Powder tracker/Track gemstone", "Powder: Gemstone",
            "Powder tracker/Track glacite", "Powder: Glacite",
            "Collection tracker/Enabled", "Collection tracker",
            "Collection tracker/Progress bar", "Collection progress bar",
            "Collection tracker/Exact numbers", "Collection exact numbers",
            "Collection tracker/Items per hour", "Collection items per hour",
            "Bestiary tracker/Enabled", "Bestiary tracker", "Scatha tracker/Enabled", "Scatha tracker",
            "Commissions/Progress as", "Commissions as counts",
            "King Talisman/King tracker", "King Talisman tracker",
            "Heart of the Mountain presets/Enabled", "HOTM presets",
            "World/Hide block break particles", "Hide break particles",
            "Armor/Hide armor on", "Hide armor (next mode)",
            "Recipe menu/Recipe menu", "Open recipe menu",
            "Picture in picture/Browse the web", "Video: browse the web",
            "Picture in picture/Browse or type in it", "Video: browse in game",
            "Picture in picture/Watch the link you copied", "Video: open copied link",
            "Picture in picture/Close the video", "Video: open or close",
        };
        for (int i = 0; i < pairs.length; i += 2) KEYED.put(pairs[i], pairs[i + 1]);
    }
    private String currentHeader;
    private String pendingId;
    private IntConsumer pendingKey;

    private void claim(Row row) {
        String feature = KEYED.get(currentHeader + "/" + row.name);
        if (feature == null) feature = KEYED.get(row.name);
        if (feature == null) feature = row.name;
        if (Hotkeys.find(feature) != null) row.hotkey = feature;
    }

    static String keyLabel(int key) {
        return InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
    }

    private void startBinding(String id, IntConsumer done) {
        pendingId = id;
        pendingKey = done;
    }

    // A button that sets one of the game's own key bindings
    private void mappingRow(String name, KeyMapping mapping) {
        button(name, () -> pendingKey != null && name.equals(pendingId) ? "Press a key..."
                : mapping.getTranslatedKeyMessage().getString(), () -> startBinding(name, code -> {
                    mapping.setKey(code < 0 ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(code));
                    KeyMapping.resetMapping();
                    minecraft.options.save();
                }));
    }

    private void toggle(String name, BooleanSupplier on, Runnable flip) {
        Row row = new Row(Type.TOGGLE, name);
        row.on = on;
        row.click = flip;
        claim(row);
        rows.add(row);
    }

    private void slider(String name, int min, int max, IntSupplier value, IntConsumer set) {
        Row row = new Row(Type.SLIDER, name);
        row.min = min;
        row.max = max;
        row.value = value;
        row.set = set;
        rows.add(row);
    }

    private void button(String name, Supplier<String> text, Runnable click) {
        Row row = new Row(Type.BUTTON, name);
        row.text = text;
        row.click = click;
        claim(row);
        rows.add(row);
    }

    private void info(String name, Supplier<String> text) {
        Row row = new Row(Type.INFO, name);
        row.text = text;
        rows.add(row);
    }

    // Gives the row just added a color drop-down
    private void swatch(String id) {
        rows.getLast().color = id;
        if (open.contains(id)) dropDown(id);
    }

    private void colorRow(String name, String id) {
        rows.add(new Row(Type.COLOR, name));
        swatch(id);
    }

    private void dropDown(String id) {
        int start = rows.size();
        Row picker = new Row(Type.WHEEL, "");
        picker.color = id;
        rows.add(picker);
        slider("Brightness", 0, 100, () -> Math.round(hsv(id)[2] * 100), v -> {
            float[] c = hsv(id);
            c[2] = v / 100f;
            apply(id, c);
        });
        if (Colors.fancy(id)) {
            slider("Opacity", 10, 100, () -> Colors.opacity(id), v -> Colors.setOpacity(id, v));
            toggle("Rainbow", () -> Colors.rainbow(id), () -> Colors.setRainbow(id, !Colors.rainbow(id)));
        }
        Row hex = new Row(Type.HEX, "Hex code");
        hex.color = id;
        rows.add(hex);
        button("Default color", () -> "Reset", () -> Colors.reset(id));
        rows.subList(start, rows.size()).forEach(row -> row.inside = true);
    }

    // Hue, strength and brightness. Kept so the hue survives going to black or white
    private float[] hsv(String id) {
        int rgb = Colors.picked(id) & 0xFFFFFF;
        float[] c = hsv.get(id);
        if (c != null && (Mth.hsvToRgb(c[0], c[1], c[2]) & 0xFFFFFF) == rgb) return c;

        float r = (rgb >> 16 & 255) / 255f;
        float g = (rgb >> 8 & 255) / 255f;
        float b = (rgb & 255) / 255f;
        float high = Math.max(r, Math.max(g, b));
        float range = high - Math.min(r, Math.min(g, b));
        float hue = range == 0 ? 0 : high == r ? (g - b) / range : high == g ? (b - r) / range + 2 : (r - g) / range + 4;
        c = new float[] {(hue / 6 + 1) % 1, high == 0 ? 0 : range / high, high};
        hsv.put(id, c);
        return c;
    }

    private void apply(String id, float[] c) {
        hsv.put(id, c);
        Colors.set(id, Mth.hsvToRgb(c[0] % 1, c[1], c[2]) & 0xFFFFFF);
    }

    // Settings and ranges match Custom Hand Model
    private void viewmodel(HandModelConfig c) {
        var p = c.position;
        var a = c.animations;
        var o = c.offhand;
        button("Presets", () -> "Open", () -> minecraft.gui.setScreen(new PresetScreen(this)));
        button("Reset viewmodel", () -> "Reset", () -> c.copyFrom(new HandModelConfig()));
        header("Position");
        slider("Scale %", 5, 150, () -> Math.round(p.scale * 100), v -> p.scale = v / 100f);
        slider("X offset", -150, 150, () -> p.xOffset, v -> p.xOffset = v);
        slider("Y offset", -150, 150, () -> p.yOffset, v -> p.yOffset = v);
        slider("Z offset", -150, 150, () -> p.zOffset, v -> p.zOffset = v);
        slider("Rotation X", -180, 180, () -> Math.round(p.rotX), v -> p.rotX = v);
        slider("Rotation Y", -180, 180, () -> Math.round(p.rotY), v -> p.rotY = v);
        slider("Rotation Z", -180, 180, () -> Math.round(p.rotZ), v -> p.rotZ = v);
        toggle("Only if holding item", () -> p.onlyIfItem, () -> p.onlyIfItem = !p.onlyIfItem);

        header("Swing");
        slider("Swing speed %", 10, 300, () -> Math.round(a.swingSpeed * 100), v -> a.swingSpeed = v / 100f);
        toggle("Constant swing speed", () -> a.constantSwingSpeed, () -> a.constantSwingSpeed = !a.constantSwingSpeed);
        toggle("Block hitting (1.8)", () -> a.blockHitting, () -> a.blockHitting = !a.blockHitting);
        toggle("Suppress bobbing", () -> a.suppressBobbing, () -> a.suppressBobbing = !a.suppressBobbing);
        slider("Swing drift X", -150, 150, () -> a.swingDriftX, v -> a.swingDriftX = v);
        slider("Swing drift Y", -150, 150, () -> a.swingDriftY, v -> a.swingDriftY = v);
        slider("Swing drift Z", -150, 150, () -> a.swingDriftZ, v -> a.swingDriftZ = v);
        slider("Swing arc X", -150, 150, () -> a.swingArcX, v -> a.swingArcX = v);
        slider("Swing arc Y", -150, 150, () -> a.swingArcY, v -> a.swingArcY = v);
        slider("Swing arc Z", -150, 150, () -> a.swingArcZ, v -> a.swingArcZ = v);
        header("Offhand");
        toggle("Counter rotation", () -> o.swingCounterRotation, () -> o.swingCounterRotation = !o.swingCounterRotation);
        toggle("Cancel re-equip", () -> o.cancelReEquip, () -> o.cancelReEquip = !o.cancelReEquip);
        toggle("Affect item", () -> o.affectItem, () -> o.affectItem = !o.affectItem);
        toggle("Affect arm", () -> o.affectArm, () -> o.affectArm = !o.affectArm);
        toggle("No drink rotation", () -> o.rotationlessDrink, () -> o.rotationlessDrink = !o.rotationlessDrink);

        toggle("Offhand mirrors main", () -> o.mirrorMainHand, () -> {
            o.mirrorMainHand = !o.mirrorMainHand;
            build();
        });
        slider("Offhand scale %", 5, 150, () -> Math.round(o.offScale * 100), v -> o.offScale = v / 100f);
        if (!o.mirrorMainHand) {
            slider("Offhand X", -150, 150, () -> o.offX, v -> o.offX = v);
            slider("Offhand Y", -150, 150, () -> o.offY, v -> o.offY = v);
            slider("Offhand Z", -150, 150, () -> o.offZ, v -> o.offZ = v);
            slider("Offhand rotation X", -180, 180, () -> Math.round(o.offRotX), v -> o.offRotX = v);
            slider("Offhand rotation Y", -180, 180, () -> Math.round(o.offRotY), v -> o.offRotY = v);
            slider("Offhand rotation Z", -180, 180, () -> Math.round(o.offRotZ), v -> o.offRotZ = v);
        }
    }

    // No blur on the viewmodel tab so the hand is clear
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (!narrow() && Settings.get().menuBlur) super.extractBackground(graphics, mouseX, mouseY, delta);
    }

    private void build() {
        commit();
        rows.clear();
        if (query.isBlank()) {
            fill(tab);
            fold();
        } else {
            results();
        }
    }

    // Turns each heading into a drop-down and leaves out what's inside the closed ones
    private void fold() {
        Map<String, Boolean> saved = Settings.get().menuSections;
        long headings = rows.stream().filter(row -> row.type == Type.HEADER).count();
        List<Row> shown = new ArrayList<>();
        Row heading = null;
        for (Row row : rows) {
            if (row.type == Type.HEADER) {
                heading = row;
                row.key = TABS[tab] + "/" + row.name;
                // A tab with only one section starts open
                row.expanded = saved.getOrDefault(row.key, headings == 1);
                shown.add(row);
                continue;
            }
            if (heading != null) {
                // An on/off switch on the heading, so you don't have to open it
                if (heading.size++ == 0 && row.type == Type.TOGGLE && row.name.equals("Enabled")) {
                    heading.on = row.on;
                    heading.click = row.click;
                }
                if (!heading.expanded) continue;
            }
            shown.add(row);
        }
        rows.clear();
        rows.addAll(shown);
    }

    private void expandAll(boolean expand) {
        for (Row row : rows) {
            if (row.key != null) Settings.get().menuSections.put(row.key, expand);
        }
        Settings.save();
        build();
    }

    private void fill(int which) {
        Settings s = Settings.get();
        currentHeader = null;
        switch (TABS[which]) {
            case "Slayers" -> slayers(s);
            case "Dungeons" -> dungeons(s);
            case "Tools" -> tools(s);
            case "Trackers" -> trackers(s);
            case "Scatha" -> scathaTab(s);
            case "Fishing" -> fishingTab(s);
            case "Foraging" -> foragingTab(s);
            case "Garden" -> gardenTab(s);
            case "Locations" -> locations(s);
            case "Routes" -> routes(s);
            case "Utilities" -> utilities(s);
            case "Inventory" -> inventory(s);
            case "Chat & sound" -> chat(s);
            case "HUD" -> hudTab(s);
            case "Media" -> media(s);
            case "Collections" -> collectionsTab(s);
            case "Performance" -> performance(s);
            case "Visuals" -> visuals(s);
            case "Cosmetics" -> cosmetics(s);
            case "Crosshair" -> crosshairTab(s);
            case "Viewmodel" -> viewmodel(s.hand);
            default -> menu(s);
        }
    }

    // Every setting whose name, section or tab matches what you typed
    private void results() {
        String wanted = query.toLowerCase().strip();
        List<Row> matches = new ArrayList<>();
        for (int i = 0; i < TABS.length; i++) {
            rows.clear();
            fill(i);
            String section = TABS[i];
            boolean whole = section.toLowerCase().contains(wanted);
            boolean keep = false;
            String shown = null;
            for (Row row : rows) {
                if (row.type == Type.HEADER) {
                    section = row.name;
                    whole = (TABS[i] + " " + section).toLowerCase().contains(wanted);
                    keep = false;
                    continue;
                }
                // Drop-down contents follow the row they belong to
                if (!row.inside) keep = whole || row.name.toLowerCase().contains(wanted);
                if (!keep) continue;
                String title = section.equals(TABS[i]) ? section : TABS[i] + " - " + section;
                if (!title.equals(shown)) {
                    matches.add(new Row(Type.HEADER, title));
                    shown = title;
                }
                matches.add(row);
            }
        }
        if (matches.isEmpty()) matches.add(new Row(Type.HEADER, "Nothing matches"));
        rows.clear();
        rows.addAll(matches);
    }

    private void tools(Settings s) {
        header("Abilities");
        toggle("Ability popup", () -> s.popup, () -> s.popup = !s.popup); swatch("popup");
        toggle("Ability sound", () -> s.sound, () -> s.sound = !s.sound);
        header("Mining helpers");
        toggle("Precision Mining spot", () -> s.precision, () -> s.precision = !s.precision); swatch("precision");
        colorRow("Precision color when aimed at", "precisionHit");
        toggle("Lantern and wisp radius", () -> s.orbRadius, () -> s.orbRadius = !s.orbRadius); swatch("orb");
        header("Heart of the Mountain perks");
        toggle("Powder on perk tooltips", () -> s.hotmPowderTooltip, () -> s.hotmPowderTooltip = !s.hotmPowderTooltip);
        header("Heart of the Mountain presets");
        toggle("Enabled", () -> s.hotmPresets, () -> s.hotmPresets = !s.hotmPresets);
        button("Saved presets", () -> "Open", () -> minecraft.gui.setScreen(new HotmScreen(this)));
    }

    private void trackers(Settings s) {
        header("Every tracker");
        toggle("Show time spent", () -> s.trackerTime, () -> s.trackerTime = !s.trackerTime);
        toggle("Pause when idle", () -> s.trackerIdle, () -> s.trackerIdle = !s.trackerIdle);
        slider("Idle after (minutes)", 1, 15, () -> s.trackerIdleMinutes, v -> s.trackerIdleMinutes = v);
        header("Profit tracker");
        toggle("Enabled", () -> s.profit, () -> s.profit = !s.profit); swatch("profit");
        toggle("Separate gemstones", () -> s.profitSplit, () -> s.profitSplit = !s.profitSplit);
        button("Prices", () -> Profit.PRICE_MODES[Math.floorMod(s.profitPrices, 3)],
                () -> s.profitPrices = (s.profitPrices + 1) % 3);
        slider("Items listed", 0, 20, () -> s.profitLines, v -> s.profitLines = v);
        toggle("Timer and hourly rate", () -> s.profitTimer, () -> s.profitTimer = !s.profitTimer);
        button("Timer", () -> Profit.paused() ? "Resume" : "Pause", Profit::togglePause);
        toggle("Idle timer when profit stops", () -> s.profitIdle, () -> s.profitIdle = !s.profitIdle);
        slider("Idle timer minutes", 5, 15, () -> s.profitIdleMinutes, v -> s.profitIdleMinutes = v);
        button("When it runs out", () -> Profit.IDLE_ENDS[Math.floorMod(s.profitIdleEnd, 2)],
                () -> s.profitIdleEnd = (s.profitIdleEnd + 1) % 2);
        button("Start over", () -> "Reset", Profit::reset);
        header("Powder tracker");
        toggle("Enabled", () -> s.powder, () -> s.powder = !s.powder);
        toggle("Exact numbers", () -> s.powderNumbers, () -> s.powderNumbers = !s.powderNumbers);
        toggle("Powder per hour", () -> s.powderHourly, () -> s.powderHourly = !s.powderHourly);
        toggle("Progress bar", () -> s.powderBar, () -> s.powderBar = !s.powderBar);
        toggle("Goal counts powder spent in HOTM", () -> s.goalCountsSpent, () -> s.goalCountsSpent = !s.goalCountsSpent);
        colorRow("Goal reached color", "powderDone");
        button("Start over", () -> "Reset", Powder::reset);
        toggle("Track mithril", () -> s.powderMithril, () -> s.powderMithril = !s.powderMithril); swatch("powderMithril");
        slider("Mithril goal (0 = none)", 0, 20000000, () -> s.goalMithril, v -> s.goalMithril = v);
        toggle("Track gemstone", () -> s.powderGemstone, () -> s.powderGemstone = !s.powderGemstone); swatch("powderGemstone");
        slider("Gemstone goal (0 = none)", 0, 20000000, () -> s.goalGemstone, v -> s.goalGemstone = v);
        toggle("Track glacite", () -> s.powderGlacite, () -> s.powderGlacite = !s.powderGlacite); swatch("powderGlacite");
        slider("Glacite goal (0 = none)", 0, 20000000, () -> s.goalGlacite, v -> s.goalGlacite = v);
        toggle("Count corpses opened", () -> s.powderCorpses, () -> s.powderCorpses = !s.powderCorpses);
        header("Bestiary tracker");
        toggle("Enabled", () -> s.bestiary, () -> s.bestiary = !s.bestiary);
        button("Bestiaries to track", () -> "Choose", () -> minecraft.gui.setScreen(new BestiaryPickScreen(this)));
        header("Commissions");
        toggle("Commission display", () -> s.commissions, () -> s.commissions = !s.commissions); swatch("commissions");
        toggle("What to do", () -> s.commissionHelp, () -> s.commissionHelp = !s.commissionHelp);
        toggle("Hide event commissions", () -> s.hideEventCommissions,
                () -> s.hideEventCommissions = !s.hideEventCommissions);
        button("Progress as", () -> Commissions.FORMATS[Math.floorMod(s.commissionFormat, 2)],
                () -> s.commissionFormat = (s.commissionFormat + 1) % 2);
        toggle("Completion bar", () -> s.commissionBar, () -> s.commissionBar = !s.commissionBar); swatch("commissionBar");
        header("King Talisman");
        toggle("King tracker", () -> s.kingTracker, () -> s.kingTracker = !s.kingTracker); swatch("king");
        button("Current king", () -> "Mark visited", KingTracker::markCurrent);
        button("Visited kings", () -> "Reset", KingTracker::reset);
    }

    // Collections are on every island, so this lives under General
    private void collectionsTab(Settings s) {
        header("Collection tracker");
        toggle("Enabled", () -> s.collections, () -> s.collections = !s.collections); swatch("collections");
        button("Collections to track", () -> "Choose", () -> minecraft.gui.setScreen(new CollectionPickScreen(this)));
        toggle("Progress bar", () -> s.collectionBar, () -> s.collectionBar = !s.collectionBar); swatch("bar");
        button("Bar measures", () -> Collections.GOALS[Math.floorMod(s.collectionGoal, 2)],
                () -> s.collectionGoal = (s.collectionGoal + 1) % 2);
        colorRow("Completed color", "barDone");
        toggle("Exact numbers", () -> s.collectionNumbers, () -> s.collectionNumbers = !s.collectionNumbers);
        toggle("Items per hour", () -> s.collectionHourly, () -> s.collectionHourly = !s.collectionHourly);
        button("Hourly rate", () -> "Reset", Collections::resetRates);
    }

    private void fishingTab(Settings s) {
        header("Fishing tracker");
        toggle("Enabled", () -> s.fishing, () -> s.fishing = !s.fishing); swatch("fishing");
        info("Shows", () -> "While you fish: sea creatures nearby, catches per hour, trophy fish");
        toggle("Show how long your line has been out", () -> s.fishingBobber, () -> s.fishingBobber = !s.fishingBobber);
        button("Start over", () -> "Reset", Fishing::reset);
        header("Sea creature alerts");
        toggle("Alert for Legendary and Mythic catches", () -> s.fishingRareAlert, () -> s.fishingRareAlert = !s.fishingRareAlert);
        toggle("Tell my party about them", () -> s.fishingParty, () -> s.fishingParty = !s.fishingParty);
        toggle("Warn when many are out", () -> s.fishingCap, () -> s.fishingCap = !s.fishingCap);
        slider("Warn at (the cap is 10)", 1, 10, () -> s.fishingCapAt, v -> s.fishingCapAt = v);
        toggle("Warn when one gets old", () -> s.fishingOld, () -> s.fishingOld = !s.fishingOld);
        slider("Minutes", 1, 10, () -> s.fishingOldMinutes, v -> s.fishingOldMinutes = v);
        profitRows(ActivityProfit.FISHING, () -> s.fishingProfit, () -> s.fishingProfit = !s.fishingProfit);
        // Ported from Feesh by Sleepy-Panda (Apache-2.0)
        header("Alerts");
        toggle("Play a sound with alerts", () -> s.fishSounds, () -> s.fishSounds = !s.fishSounds);
        toggle("Rare sea creatures (yours and your party's)", () -> s.fishRareAlert, () -> s.fishRareAlert = !s.fishRareAlert);
        toggle("Rare drops", () -> s.fishRareDropAlert, () -> s.fishRareDropAlert = !s.fishRareDropAlert);
        toggle("Any Reindrake in the lobby (click to warp)", () -> s.fishAnyReindrake, () -> s.fishAnyReindrake = !s.fishAnyReindrake);
        toggle("Spirit Mask used and back", () -> s.fishSpiritMask, () -> s.fishSpiritMask = !s.fishSpiritMask);
        toggle("Pet reached max level", () -> s.fishPetMax, () -> s.fishPetMax = !s.fishPetMax);
        toggle("Hotspot nearby and gone", () -> s.fishHotspot, () -> s.fishHotspot = !s.fishHotspot);
        toggle("Wormhole gone", () -> s.fishWormhole, () -> s.fishWormhole = !s.fishWormhole);
        toggle("Fishing with Baits From Sacks off", () -> s.fishBaitSack, () -> s.fishBaitSack = !s.fishBaitSack);
        toggle("No fishing armor on", () -> s.fishNoArmor, () -> s.fishNoArmor = !s.fishNoArmor);
        toggle("\"Lootshare!\" in party chat", () -> s.fishLootshareAlert, () -> s.fishLootshareAlert = !s.fishLootshareAlert);
        toggle("Chum bucket picked up by itself", () -> s.fishChum, () -> s.fishChum = !s.fishChum);
        toggle("Golden Fish", () -> s.fishGoldenFish, () -> s.fishGoldenFish = !s.fishGoldenFish);
        toggle("Thunder, Storm or Hurricane bottle charged", () -> s.fishBottle, () -> s.fishBottle = !s.fishBottle);
        toggle("Salt expired", () -> s.fishSalt, () -> s.fishSalt = !s.fishSalt);
        toggle("Worm the Fish", () -> s.fishWorm, () -> s.fishWorm = !s.fishWorm);
        toggle("Fishing Festival over, with your shark count", () -> s.fishFestival, () -> s.fishFestival = !s.fishFestival);
        toggle("Day and night started", () -> s.fishDayNight, () -> s.fishDayNight = !s.fishDayNight);
        toggle("New Trophy Fish or Frog", () -> s.fishTrophyDiscovered, () -> s.fishTrophyDiscovered = !s.fishTrophyDiscovered);
        toggle("Out of air (Moonglade Marsh, Torrhus Canyon)", () -> s.fishOutOfAir, () -> s.fishOutOfAir = !s.fishOutOfAir);
        toggle("Fishing with a Grappling Hook or whip", () -> s.fishWrongTool, () -> s.fishWrongTool = !s.fishWrongTool);
        header("Chat");
        toggle("Party commands (!bsc, !bsc sc, !bsc rate, !bsc dh)", () -> s.fishPartyCommands, () -> s.fishPartyCommands = !s.fishPartyCommands);
        toggle("Shorter sea creature messages", () -> s.fishCompact, () -> s.fishCompact = !s.fishCompact);
        toggle("Tell my party about rare sea creatures", () -> s.fishShareCreatures, () -> s.fishShareCreatures = !s.fishShareCreatures);
        toggle("Tell all chat where Mythic ones are", () -> s.fishShareAllChat, () -> s.fishShareAllChat = !s.fishShareAllChat);
        toggle("Tell my party when a fishing boss kills me", () -> s.fishDeathMessage, () -> s.fishDeathMessage = !s.fishDeathMessage);
        toggle("Tell my party about rare drops", () -> s.fishShareDrops, () -> s.fishShareDrops = !s.fishShareDrops);
        toggle("Hotspot message to share it", () -> s.fishShareHotspot, () -> s.fishShareHotspot = !s.fishShareHotspot);
        toggle("Tell my party about new trophies", () -> s.fishShareTrophy, () -> s.fishShareTrophy = !s.fishShareTrophy);
        for (String r : new String[] {"BRONZE", "SILVER", "GOLD", "DIAMOND"}) {
            toggle("Hide " + r.toLowerCase(java.util.Locale.ROOT) + " Trophy Fish messages", () -> s.fishHideTrophy.contains(r), () -> { if (!s.fishHideTrophy.remove(r)) s.fishHideTrophy.add(r); });
        }
        for (String r : new String[] {"BRONZE", "SILVER", "GOLD", "DIAMOND"}) {
            toggle("Hide " + r.toLowerCase(java.util.Locale.ROOT) + " Trophy Frog messages", () -> s.fishHideFrog.contains(r), () -> { if (!s.fishHideFrog.remove(r)) s.fishHideFrog.add(r); });
        }
        toggle("Hide loot share messages in Frozen Blaze", () -> s.fishHideLootshare, () -> s.fishHideLootshare = !s.fishHideLootshare);
        header("Overlays");
        toggle("Sea creature tracker (and catches since each rare one)", () -> s.fishScTracker, () -> s.fishScTracker = !s.fishScTracker); swatch("seacreatures");
        button("Sea creature tracker", () -> "Reset", FishingPlus::reset);
        toggle("Players and hooks nearby", () -> s.fishNearby, () -> s.fishNearby = !s.fishNearby); swatch("fishextra");
        toggle("Bait left (hotbar slot 9)", () -> s.fishBait, () -> s.fishBait = !s.fishBait);
        toggle("Rare sea creatures' health", () -> s.fishScHp, () -> s.fishScHp = !s.fishScHp);
        toggle("Hook timer over your crosshair", () -> s.fishHookTimer, () -> s.fishHookTimer = !s.fishHookTimer);
        button("Hook timer shows", () -> s.fishHookMode == 0 ? "Hypixel's countdown" : "Time since cast", () -> s.fishHookMode = 1 - s.fishHookMode);
        info("Countdown", () -> "Needs Hypixel's Fishing Timer on (SkyBlock Settings > Personal > Fishing)");
        header("Price commands");
        info("Pets", () -> "/bscpetprices: levelling fishing pets 1 to 100");
        info("Gear", () -> "/bscgearprices: crafting gear from fragments");
        info("Shops", () -> "/bscfearmongerer, /bscjunkerjoel, /bscterry");
        info("Bests", () -> "/bscbests: your fishing personal bests");
        header("Items");
        toggle("Bottle charge on the item", () -> s.fishBottleProgress, () -> s.fishBottleProgress = !s.fishBottleProgress);
        toggle("R on recombobulated fishing drops", () -> s.fishRecombFlag, () -> s.fishRecombFlag = !s.fishRecombFlag);
        toggle("Rod parts on the rod", () -> s.fishRodParts, () -> s.fishRodParts = !s.fishRodParts);
        toggle("Highlight trash enchanted books", () -> s.fishTrashBooks, () -> s.fishTrashBooks = !s.fishTrashBooks);
        header("World");
        toggle("Highlight rare sea creatures", () -> s.fishHighlightRare, () -> s.fishHighlightRare = !s.fishHighlightRare);
        toggle("Hide other players' hooks", () -> s.fishHideHooks, () -> s.fishHideHooks = !s.fishHideHooks);
        toggle("Hide players near your bobber", () -> s.fishHidePlayersNearBobber, () -> s.fishHidePlayersNearBobber = !s.fishHidePlayersNearBobber);
        toggle("Hide Tadgang name tags", () -> s.fishHideTadgang, () -> s.fishHideTadgang = !s.fishHideTadgang);
        header("Personal bests");
        info("Records", () -> FishingPlus.personalBests().isEmpty() ? "None yet" : String.join(", ", FishingPlus.personalBests()));
    }

    // A profit tracker's rows: on or off, pause and start over
    private void profitRows(ActivityProfit tracker, java.util.function.BooleanSupplier on, Runnable flip) {
        header("Profit tracker");
        toggle("Enabled", on, flip); swatch(tracker.key);
        info("Counts", () -> "Drops in your inventory and sacks while you're at it, at their sell price");
        button("Tracker", () -> tracker.isPaused() ? "Resume" : "Pause", tracker::togglePause);
        button("Start over", () -> "Reset", tracker::reset);
    }

    private void gardenTab(Settings s) {
        header("Garden");
        toggle("Visitor offer cost and copper", () -> s.gardenVisitors, () -> s.gardenVisitors = !s.gardenVisitors);
        toggle("Pests and Jacob's contest on screen", () -> s.gardenHud, () -> s.gardenHud = !s.gardenHud);
        toggle("Outline pests", () -> s.pestOutline, () -> s.pestOutline = !s.pestOutline);
        toggle("Outline plots that have pests", () -> s.gardenPestPlots, () -> s.gardenPestPlots = !s.gardenPestPlots);
        toggle("Plot teleport grid next to your inventory", () -> s.gardenPlotMenu, () -> s.gardenPlotMenu = !s.gardenPlotMenu);
        header("Visitors");
        toggle("Shopping list of what your visitors want", () -> s.gardenShopping, () -> s.gardenShopping = !s.gardenShopping); swatch("shopping");
        button("Shopping list", () -> "Clear", GardenPlus::clearShopping);
        header("Mouse lock");
        info("Key", () -> GardenPlus.lockKey == null ? "-" : GardenPlus.lockKey.getTranslatedKeyMessage().getString());
        info("How", () -> "Set the key in Controls (BluesSkyblockClues). Press it in the Garden to stop the mouse turning you");
        profitRows(ActivityProfit.FARMING, () -> s.gardenProfit, () -> s.gardenProfit = !s.gardenProfit);
    }

    private void foragingTab(Settings s) {
        header("Foraging tracker");
        toggle("Enabled", () -> s.foraging, () -> s.foraging = !s.foraging); swatch("foraging");
        info("Shows", () -> "Tree gifts and Foraging XP, with hourly rates");
        button("Start over", () -> "Reset", Foraging::reset);
        header("Sweep");
        toggle("Sweep overlay", () -> s.sweepDisplay, () -> s.sweepDisplay = !s.sweepDisplay); swatch("sweep");
        info("Shows", () -> "Your Sweep while you hold an axe or forage (from the Stats widget in /tablist)");
        profitRows(ActivityProfit.FORAGING, () -> s.foragingProfit, () -> s.foragingProfit = !s.foragingProfit);
    }

    private void scathaTab(Settings s) {
        header("Scatha tracker");
        toggle("Enabled", () -> s.scatha, () -> s.scatha = !s.scatha); swatch("scatha");
        button("Kill count", () -> "Add one", () -> Scatha.adjust(1));
        button("Wrong count?", () -> "Take one off", () -> Scatha.adjust(-1));
        button("Start over", () -> "Reset", Scatha::reset);
        header("Spawn timer");
        toggle("30 second worm timer", () -> s.scathaTimer, () -> s.scathaTimer = !s.scathaTimer);
        button("Timer starts on", () -> s.scathaTimerOnKill ? "Kill" : "Spawn",
                () -> s.scathaTimerOnKill = !s.scathaTimerOnKill);
        toggle("Sound when ready", () -> s.scathaSound, () -> s.scathaSound = !s.scathaSound);
        header("Pet drop calculator");
        slider("Your Magic Find", 0, 900, () -> s.scathaMagicFind, v -> s.scathaMagicFind = v);
        slider("Kills to try (0 = yours)", 0, 2000, () -> s.scathaTry, v -> s.scathaTry = v);
        info("Chance per kill", () -> String.format("%.2f%%", Scatha.chance(s.scathaMagicFind) * 100));
        info("At least one pet", () -> {
            int kills = s.scathaTry > 0 ? s.scathaTry : s.scathaSincePet;
            return Scatha.percent(Scatha.atLeastOne(kills, s.scathaMagicFind)) + " in " + kills;
        });
        info("Kills for 50% / 90%", () -> Scatha.killsFor(0.5, s.scathaMagicFind) + " / "
                + Scatha.killsFor(0.9, s.scathaMagicFind));
    }

    private void locations(Settings s) {
        header("Hub events");
        toggle("Diana: burrows and where the next one is", () -> s.diana, () -> s.diana = !s.diana);
        toggle("Hoppity's Hunt: chocolate eggs", () -> s.hoppity, () -> s.hoppity = !s.hoppity);
        header("Glacite");
        toggle("Fossil Excavator solver and Fossil Muncher answers", () -> s.fossils, () -> s.fossils = !s.fossils);
        header("Rift and Carnival");
        toggle("Mirrorverse safe blocks (Lava Path and both parkours)", () -> s.mirrorverse, () -> s.mirrorverse = !s.mirrorverse);
        toggle("Warn when Rift time is almost up", () -> s.riftWarn, () -> s.riftWarn = !s.riftWarn);
        toggle("Zombie Shootout outlines", () -> s.carnival, () -> s.carnival = !s.carnival);
        header("Dwarven Base Camp");
        toggle("Base camp waypoints", () -> s.campWaypoints, () -> s.campWaypoints = !s.campWaypoints);
        swatch("camp");
        toggle("Commission waypoints", () -> s.campCommissions, () -> s.campCommissions = !s.campCommissions);
        swatch("commissionSpot");
        toggle("Line to commission", () -> s.campLine, () -> s.campLine = !s.campLine);
        header("Glacite Mineshaft");
        toggle("Entrance waypoint", () -> s.mineshaftEntrance, () -> s.mineshaftEntrance = !s.mineshaftEntrance);
        swatch("entrance");
        toggle("Possible corpse spots", () -> s.mineshaftCorpses, () -> s.mineshaftCorpses = !s.mineshaftCorpses);
        swatch("corpseSpot");
        toggle("Mine-out route through veins (ban risk)", () -> s.mineshaftVeins,
                () -> s.mineshaftVeins = !s.mineshaftVeins);
        info("Skip a vein", () -> "/wp skip");
        toggle("Automatic route through corpse spots", () -> s.mineshaftRoute,
                () -> s.mineshaftRoute = !s.mineshaftRoute);
        toggle("Announce the mineshaft (party chat if in one)", () -> s.mineshaftAnnounce,
                () -> s.mineshaftAnnounce = !s.mineshaftAnnounce);
        toggle("List its corpses (party chat if in one)", () -> s.mineshaftListCorpses,
                () -> s.mineshaftListCorpses = !s.mineshaftListCorpses);
        toggle("Corpse highlight", () -> s.corpses, () -> s.corpses = !s.corpses); swatch("corpse");
        toggle("Corpse ESP (through walls, ban risk)", () -> s.corpseEsp, () -> s.corpseEsp = !s.corpseEsp);
        toggle("Line to nearest ESP corpse", () -> s.corpseEspLine, () -> s.corpseEspLine = !s.corpseEspLine);
        toggle("Corpse beam", () -> s.corpseBeam, () -> s.corpseBeam = !s.corpseBeam); swatch("corpseBeam");
        header("Crystal Hollows");
        toggle("Wishing Compass solver", () -> s.compassSolver, () -> s.compassSolver = !s.compassSolver);
        toggle("Location waypoints", () -> s.hollowsWaypoints, () -> s.hollowsWaypoints = !s.hollowsWaypoints);
        toggle("Minimap", () -> s.minimap, () -> s.minimap = !s.minimap);
        slider("Minimap size %", 100, 300, () -> s.mapSize, v -> s.mapSize = v);
        toggle("Structure scanner", () -> s.hollowsScanner, () -> s.hollowsScanner = !s.hollowsScanner);
        info("Scanner can get you banned", () -> s.hollowsScanner ? Scanner.count() + " found" : "Off");
        header("Treasure chests");
        toggle("Chest tracker", () -> s.chestTracker, () -> s.chestTracker = !s.chestTracker);
        toggle("Highlight chests", () -> s.chestHighlight, () -> s.chestHighlight = !s.chestHighlight);
        toggle("Line to next chest", () -> s.chestTracer, () -> s.chestTracer = !s.chestTracer);
        colorRow("Open first color", "chestNext");
        colorRow("Other chest color", "chest");
        toggle("Lock picking helper", () -> s.chestHelper, () -> s.chestHelper = !s.chestHelper); swatch("chestSpot");
        header("Nucleus run splits");
        toggle("Enabled", () -> s.splits, () -> s.splits = !s.splits); swatch("splits");
        toggle("Show each split", () -> s.splitList, () -> s.splitList = !s.splitList);
        button("Timer starts when", () -> Splits.STARTS[Math.floorMod(s.splitStart, 2)],
                () -> s.splitStart = (s.splitStart + 1) % 2);
        button("Timer stops at", () -> Splits.ENDS[Math.floorMod(s.splitEnd, 2)],
                () -> s.splitEnd = (s.splitEnd + 1) % 2);
        info("Best run", () -> s.splitBest == 0 ? "None yet" : Splits.time(s.splitBest));
        button("This run", () -> "Restart", Splits::restart);
        button("Best run", () -> "Forget", Splits::resetBest);
        header("Mining events");
        toggle("Event display", () -> s.events, () -> s.events = !s.events); swatch("events");
        header("Forge reminder");
        toggle("Remind me when forging is done", () -> s.forgeReminder, () -> s.forgeReminder = !s.forgeReminder);
        toggle("Big text on screen", () -> s.forgePopup, () -> s.forgePopup = !s.forgePopup);
        toggle("Sound", () -> s.forgeSound, () -> s.forgeSound = !s.forgeSound);
        info("Waiting on", () -> s.forgeEnds.isEmpty() ? "Nothing" : s.forgeEnds.size() + " item(s). Open the Forge after adding more");
        header("Drill fuel");
        toggle("Show drill fuel", () -> s.drillFuel, () -> s.drillFuel = !s.drillFuel); swatch("drill");
        toggle("Warn when low", () -> s.drillFuelWarn, () -> s.drillFuelWarn = !s.drillFuelWarn);
        slider("Warn below (%)", 1, 50, () -> s.drillWarnPercent, v -> s.drillWarnPercent = v);
        header("Fetchur and Puzzler");
        toggle("Fetchur: show what he wants", () -> s.fetchur, () -> s.fetchur = !s.fetchur); swatch("fetchur");
        toggle("Puzzler: mark the block to mine", () -> s.puzzler, () -> s.puzzler = !s.puzzler);
        header("Sky Mall");
        toggle("Show today's Sky Mall buff", () -> s.skyMall, () -> s.skyMall = !s.skyMall); swatch("skymall");
        header("Pristine tracker");
        toggle("Count pristine procs", () -> s.pristine, () -> s.pristine = !s.pristine); swatch("pristine");
        button("Pristine count", () -> "Reset", Pristine::reset);
    }

    private void slayers(Settings s) {
        header("Timer and boss outline");
        toggle("Boss spawn and kill times in chat", () -> s.slayer, () -> s.slayer = !s.slayer);
        toggle("Outline slayer bosses", () -> s.slayerOutline, () -> s.slayerOutline = !s.slayerOutline); swatch("slayerboss");
        button("Splits", () -> "Reset", Slayer::reset);
        profitRows(ActivityProfit.SLAYER, () -> s.slayerProfit, () -> s.slayerProfit = !s.slayerProfit);
        header("Revenant Horror (Atoned Horror)");
        toggle("Warn when it charges its big explosion", () -> s.revBoom, () -> s.revBoom = !s.revBoom); swatch("alert");
        header("Tarantula Broodfather");
        toggle("Show the egg sacs to shoot", () -> s.spiderEggs, () -> s.spiderEggs = !s.spiderEggs); swatch("egg");
        header("Sven Packmaster");
        toggle("Sven real boss finder", () -> s.svenSolver, () -> s.svenSolver = !s.svenSolver); swatch("svenTarget");
        info("How it finds it", () -> SlayerFx.svenFoundBy().isEmpty() ? "The wolf the boss goes into, or the first to use an ability"
                : "Found: " + SlayerFx.svenFoundBy());
        header("Voidgloom Seraph");
        toggle("Warn about the beacon", () -> s.beaconWarn, () -> s.beaconWarn = !s.beaconWarn); swatch("alert");
        toggle("Highlight the beacon", () -> s.beaconHighlight, () -> s.beaconHighlight = !s.beaconHighlight); swatch("beacon");
        toggle("Line to the beacon", () -> s.beaconTracer, () -> s.beaconTracer = !s.beaconTracer);
        toggle("Warn about flying skulls", () -> s.skullWarn, () -> s.skullWarn = !s.skullWarn); swatch("skull");
        toggle("Highlight the skulls", () -> s.skullHighlight, () -> s.skullHighlight = !s.skullHighlight);
        header("Blaze");
        toggle("Dagger helper (shield, dagger and mode)", () -> s.blaze, () -> s.blaze = !s.blaze);
        toggle("Warn when my dagger is in the wrong mode", () -> s.blazeWarn, () -> s.blazeWarn = !s.blazeWarn);
        toggle("Warn about the fire pillar", () -> s.pillarWarn, () -> s.pillarWarn = !s.pillarWarn); swatch("pillar");
        slider("Warn when it has this many seconds left", 1, 10, () -> s.pillarSeconds, v -> s.pillarSeconds = v);
        button("Move the dagger helper", () -> "Open", () -> minecraft.gui.setScreen(new HudEditScreen(this)));
        header("Mob highlights");
        toggle("Outline the mobs on my list", () -> s.mobGlow, () -> s.mobGlow = !s.mobGlow); swatch("mobglow");
        toggle("Outlines hug the mob (corpses, skulls, slayers too)", () -> s.tightOutlines, () -> s.tightOutlines = !s.tightOutlines);
        info("Add a mob", () -> "Look at it, then use the button below (right-click it to set a key)");
        button("Add or remove mob under crosshair", () -> "Run", MobGlow::addLookedAt);
        info("On the list", () -> s.mobGlowNames.isEmpty() ? "Nothing yet" : String.join(", ", s.mobGlowNames));
        button("Last mob added", () -> "Remove", () -> { if (!s.mobGlowNames.isEmpty()) s.mobGlowNames.removeLast(); });
        button("Whole list", () -> "Clear", () -> s.mobGlowNames.clear());
    }

    private void dungeons(Settings s) {
        header("Mobs");
        toggle("Outline starred mobs and boss fight mobs", () -> s.starredMobs, () -> s.starredMobs = !s.starredMobs); swatch("starred");
        info("Boss fight mobs", () -> "Spirit Bear, Scarf and his minions, the giants and golems");
        header("Dungeon map");
        toggle("Show the dungeon map", () -> s.dungeonMap, () -> s.dungeonMap = !s.dungeonMap);
        toggle("Dark background", () -> s.dungeonMapBackground, () -> s.dungeonMapBackground = !s.dungeonMapBackground);
        toggle("Spirit Leap menu on the map", () -> s.leapMenu, () -> s.leapMenu = !s.leapMenu);
        header("Doors");
        toggle("Highlight wither doors", () -> s.doorWither, () -> s.doorWither = !s.doorWither); swatch("doorWither");
        toggle("Highlight blood doors", () -> s.doorBlood, () -> s.doorBlood = !s.doorBlood); swatch("doorBlood");
        toggle("Only the next door", () -> s.doorCurrentOnly, () -> s.doorCurrentOnly = !s.doorCurrentOnly);
        toggle("Highlight wither and blood keys", () -> s.keyEsp, () -> s.keyEsp = !s.keyEsp);
        header("Secret routes");
        toggle("Secret routes", () -> s.secretRoutes, () -> s.secretRoutes = !s.secretRoutes); swatch("routeLine");
        toggle("Room and secret text", () -> s.secretsHud, () -> s.secretsHud = !s.secretsHud);
        toggle("Big NEXT when a room is done", () -> s.roomDoneNext, () -> s.roomDoneNext = !s.roomDoneNext);
        toggle("Show all secrets", () -> s.allSecrets, () -> s.allSecrets = !s.allSecrets);
        toggle("Through walls", () -> s.secretThroughWalls, () -> s.secretThroughWalls = !s.secretThroughWalls);
        button("Route set", () -> SecretRoutes.FILE_NAMES[Math.floorMod(s.secretRouteFile, SecretRoutes.FILES.length)],
                () -> s.secretRouteFile = (s.secretRouteFile + 1) % SecretRoutes.FILES.length);
        button("Next secret", () -> "Run", SecretRoutes::next);
        button("Previous secret", () -> "Run", SecretRoutes::previous);
        button("Start the room's route over", () -> "Run", SecretRoutes::restart);
        info("Loaded", () -> SecretRoutes.status().isEmpty()
                ? SecretRoutes.roomCount() + " rooms, " + SecretRoutes.routeCount() + " routes" : SecretRoutes.status());
        colorRow("Chest", "secretChest");
        colorRow("Lever", "secretLever");
        colorRow("Wither essence", "secretEssence");
        colorRow("Item", "secretItem");
        colorRow("Bat", "secretBat");
        colorRow("Exit", "secretExit");
        colorRow("Etherwarp spot", "routeEther");
        colorRow("Block to mine", "routeMine");
        colorRow("Block to click", "routeInteract");
        colorRow("Superboom spot", "routeTnt");
        info("Routes by", () -> "Secret Routes mod");
        header("Puzzles");
        toggle("Puzzle solvers", () -> s.puzzles, () -> s.puzzles = !s.puzzles);
        toggle("Water Board", () -> s.puzzleWater, () -> s.puzzleWater = !s.puzzleWater);
        toggle("Water Board: faster solutions", () -> s.puzzleWaterFast, () -> s.puzzleWaterFast = !s.puzzleWaterFast);
        toggle("Boulder", () -> s.puzzleBoulder, () -> s.puzzleBoulder = !s.puzzleBoulder);
        toggle("Boulder: show every push", () -> s.puzzleBoulderAll, () -> s.puzzleBoulderAll = !s.puzzleBoulderAll);
        toggle("Ice Fill", () -> s.puzzleIceFill, () -> s.puzzleIceFill = !s.puzzleIceFill);
        toggle("Ice Fill: shorter paths", () -> s.puzzleIceFillHard, () -> s.puzzleIceFillHard = !s.puzzleIceFillHard);
        toggle("Ice Path (silverfish)", () -> s.puzzleIcePath, () -> s.puzzleIcePath = !s.puzzleIcePath);
        toggle("Creeper Beams", () -> s.puzzleBeams, () -> s.puzzleBeams = !s.puzzleBeams);
        toggle("Higher or Lower (blaze)", () -> s.puzzleBlaze, () -> s.puzzleBlaze = !s.puzzleBlaze);
        toggle("Three Weirdos", () -> s.puzzleWeirdos, () -> s.puzzleWeirdos = !s.puzzleWeirdos);
        toggle("Quiz", () -> s.puzzleQuiz, () -> s.puzzleQuiz = !s.puzzleQuiz);
        toggle("Teleport Maze", () -> s.puzzleTpMaze, () -> s.puzzleTpMaze = !s.puzzleTpMaze);
        toggle("Tic Tac Toe", () -> s.puzzleTicTacToe, () -> s.puzzleTicTacToe = !s.puzzleTicTacToe);
        toggle("Livid (floor 5): outline the real one", () -> s.lividFinder, () -> s.lividFinder = !s.lividFinder);
        colorRow("Do this", "puzzle");
        colorRow("Do this next", "puzzleNext");
        colorRow("Wrong / don't", "puzzleWrong");
        info("Solvers by", () -> "Odin and Skyblocker");
        header("Floor 7 terminals");
        toggle("Terminal helper", () -> s.terminals, () -> s.terminals = !s.terminals); swatch("terminal");
        toggle("Only show what to click", () -> s.terminalsOnlyNeeded, () -> s.terminalsOnlyNeeded = !s.terminalsOnlyNeeded);
        toggle("Block wrong clicks (hold shift to override)", () -> s.terminalsBlockWrong, () -> s.terminalsBlockWrong = !s.terminalsBlockWrong);
        info("What it does", () -> "Colours what to click and can stop wrong clicks. It never clicks for you");
        header("Score");
        toggle("Score display", () -> s.dungeonScore, () -> s.dungeonScore = !s.dungeonScore);
        toggle("Alert at 300 score", () -> s.scoreAlert, () -> s.scoreAlert = !s.scoreAlert);
        toggle("Count Paul's +10 (when he's in office)", () -> s.scorePaul, () -> s.scorePaul = !s.scorePaul);
        toggle("Party Finder joins: class level and stats link", () -> s.partyFinderStats, () -> s.partyFinderStats = !s.partyFinderStats);
        header("Floor 7 boss");
        toggle("Phase splits in chat (floor 7 and Kuudra)", () -> s.bossSplits, () -> s.bossSplits = !s.bossSplits);
        toggle("Device helpers (Simon Says, Lights, Arrows, Sharpshooter)", () -> s.devices, () -> s.devices = !s.devices);
        toggle("Devices: block wrong clicks (sneak to override)", () -> s.devicesBlockWrong, () -> s.devicesBlockWrong = !s.devicesBlockWrong);
        toggle("M7 dragon spawns and alerts", () -> s.m7Dragons, () -> s.m7Dragons = !s.m7Dragons);
        toggle("M7 relics and their cauldrons", () -> s.m7Relics, () -> s.m7Relics = !s.m7Relics);
        header("Kuudra");
        toggle("Supply crates", () -> s.kuudraSupplies, () -> s.kuudraSupplies = !s.kuudraSupplies);
        toggle("Pre spots during supplies", () -> s.kuudraPres, () -> s.kuudraPres = !s.kuudraPres);
        toggle("Kuudra health", () -> s.kuudraHp, () -> s.kuudraHp = !s.kuudraHp);
        header("Reward chests");
        toggle("Croesus overlay: profit on every chest", () -> s.chestProfit, () -> s.chestProfit = !s.chestProfit);
        info("What it does", () -> "Shows each chest's profit and marks the best one");
        info("Prices", () -> "Bazaar sell price, or lowest BIN");
        header("Blood room and Mimic");
        toggle("Watcher move timer", () -> s.bloodTimer, () -> s.bloodTimer = !s.bloodTimer);
        toggle("Mimic killed alert", () -> s.mimicAlert, () -> s.mimicAlert = !s.mimicAlert);
        toggle("Tell my party when the Mimic dies", () -> s.mimicParty, () -> s.mimicParty = !s.mimicParty);
        toggle("Outline trapped chests (floors 6 and 7)", () -> s.trappedChests, () -> s.trappedChests = !s.trappedChests);
        header("Help me improve it");
        button("Save nearby names to a file", () -> "Save", Debug::dump);
        info("Saved to", () -> "config/bluesskyblockclues/debug-dump.txt");
    }

    private void utilities(Settings s) {
        header("Teleporting");
        toggle("Ether warp overlay", () -> s.etherwarp, () -> s.etherwarp = !s.etherwarp); swatch("ether");
        colorRow("Ether warp blocked", "etherBlocked");
        header("Combat HUD");
        toggle("Boss health bar", () -> s.bossHp, () -> s.bossHp = !s.bossHp);
        toggle("Damage per second", () -> s.dps, () -> s.dps = !s.dps);
        toggle("Ability cooldowns", () -> s.cooldowns, () -> s.cooldowns = !s.cooldowns);
        toggle("Booster Cookie and God Potion timers", () -> s.buffs, () -> s.buffs = !s.buffs);
        header("Solvers");
        toggle("Experimentation Table (all three)", () -> s.expSolvers, () -> s.expSolvers = !s.expSolvers);
        toggle("Melody's Harp", () -> s.harpSolver, () -> s.harpSolver = !s.harpSolver);
        header("Item helpers");
        toggle("Reforge menu: every reforge that fits and what it gives", () -> s.reforgeHelper, () -> s.reforgeHelper = !s.reforgeHelper);
        toggle("Museum: say when an item isn't donated yet", () -> s.museumHelper, () -> s.museumHelper = !s.museumHelper);
        toggle("Minion menu: stored value and next tier cost", () -> s.minionHelper, () -> s.minionHelper = !s.minionHelper);
        header("Recipe menu");
        toggle("Allow the recipe menu", () -> s.recipes, () -> s.recipes = !s.recipes);
        button("Recipe menu", () -> "Open", () -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(new RecipeScreen()));
        header("Mayor");
        toggle("Mayor display", () -> s.mayor, () -> s.mayor = !s.mayor); swatch("mayor");
        toggle("Show perks", () -> s.mayorPerks, () -> s.mayorPerks = !s.mayorPerks);
        header("Pet");
        toggle("Show pet out", () -> s.pet, () -> s.pet = !s.pet); swatch("pet");
        toggle("Remind me if I have none out", () -> s.petReminder, () -> s.petReminder = !s.petReminder);
    }

    private void routes(Settings s) {
        header("Routes");
        button("Saved routes", () -> "Open", () -> minecraft.gui.setScreen(new RoutesScreen(this)));
        button("Add waypoint here", () -> "Run", Waypoints::add);
        button("Restart routes", () -> "Run", Waypoints::restart);
        button("All / sequence (this island)", () -> "Run", Waypoints::toggleShowAll);
        slider("Next waypoint radius", 2, 15, () -> s.radius, v -> s.radius = v);
        header("Appearance");
        toggle("Beacon beam", () -> s.beam, () -> s.beam = !s.beam); swatch("beam");
        toggle("Tracer", () -> s.tracer, () -> s.tracer = !s.tracer); swatch("tracer");
        toggle("Through walls", () -> s.throughWalls, () -> s.throughWalls = !s.throughWalls);
        button("Block style", () -> STYLES[Math.floorMod(s.style, 3)], () -> s.style = (s.style + 1) % 3);
        colorRow("Waypoint block color", "waypoint");
    }

    private void visuals(Settings s) {
        header("Players");
        toggle("Hide players near NPCs (not in dungeons)", () -> s.hidePlayers, () -> s.hidePlayers = !s.hidePlayers);
        slider("Within this many blocks of an NPC", 1, 16, () -> Math.max(1, s.hidePlayersRange), v -> s.hidePlayersRange = v);
        header("World");
        toggle("Fullbright", () -> s.fullbright, () -> s.fullbright = !s.fullbright);
        toggle("Hide fog", () -> s.noFog, () -> s.noFog = !s.noFog);
        toggle("Hide lightning", () -> s.noLightning, () -> s.noLightning = !s.noLightning);
        toggle("Hide explosions", () -> s.noExplosions, () -> s.noExplosions = !s.noExplosions);
        toggle("Hide block break particles", () -> s.noBreakParticles, () -> s.noBreakParticles = !s.noBreakParticles);
        toggle("Hide falling blocks", () -> s.noFallingBlocks, () -> s.noFallingBlocks = !s.noFallingBlocks);
        header("Looking-at highlight");
        toggle("Enabled", () -> s.lookOutline, () -> s.lookOutline = !s.lookOutline); swatch("look");
        button("Style", () -> STYLES[Math.floorMod(s.lookStyle, 3)],
                () -> s.lookStyle = (s.lookStyle + 1) % 3);
        header("Mobs");
        toggle("Hide fire on mobs", () -> s.noEntityFire, () -> s.noEntityFire = !s.noEntityFire);
        toggle("Hide dying mobs", () -> s.noDeadEntities, () -> s.noDeadEntities = !s.noDeadEntities);
        toggle("Hide stuck arrows", () -> s.noStuckArrows, () -> s.noStuckArrows = !s.noStuckArrows);
        toggle("Hide XP orbs", () -> s.noXpOrbs, () -> s.noXpOrbs = !s.noXpOrbs);
        header("Your screen");
        toggle("Hide fire on screen", () -> s.noFire, () -> s.noFire = !s.noFire);
        toggle("No weather (rain, snow and thunder)", () -> s.noWeather, () -> s.noWeather = !s.noWeather);
        toggle("Always sprint", () -> s.alwaysSprint, () -> s.alwaysSprint = !s.alwaysSprint);
        toggle("Hide nausea", () -> s.noNausea, () -> s.noNausea = !s.noNausea);
        toggle("Hide screen overlays", () -> s.noOverlays, () -> s.noOverlays = !s.noOverlays);
        header("Minecraft HUD");
        toggle("Hide boss bar", () -> s.noBossBar, () -> s.noBossBar = !s.noBossBar);
        toggle("Hide armor bar", () -> s.noArmorBar, () -> s.noArmorBar = !s.noArmorBar);
        toggle("Hide food bar", () -> s.noFoodBar, () -> s.noFoodBar = !s.noFoodBar);
        toggle("Hide potion effects", () -> s.noEffects, () -> s.noEffects = !s.noEffects);
        toggle("Hide held item name", () -> s.noItemName, () -> s.noItemName = !s.noItemName);
    }

    private void cosmetics(Settings s) {
        header("Armor customizer");
        button("Try on armor, skins and dyes", () -> "Open", () -> minecraft.gui.setScreen(new ArmorScreen(this)));
        header("Armor");
        button("Hide armor on", () -> Players.ARMOR_MODES[Math.floorMod(s.hideArmor, 4)], Players::cycleArmor);
        toggle("Only hide helmets", () -> s.helmetOnly, () -> s.helmetOnly = !s.helmetOnly);
        header("Cat ears");
        toggle("Cat ears on you", () -> s.catEars, () -> s.catEars = !s.catEars);
        colorRow("Outer ear color", "catEarOuter");
        colorRow("Inner ear color", "catEarInner");
        slider("Cat ear size %", 50, 250, () -> s.catEarSize, v -> s.catEarSize = v);
        header("Dog ears");
        toggle("Dog ears on you", () -> s.dogEars, () -> s.dogEars = !s.dogEars);
        colorRow("Outer dog ear color", "dogEarOuter");
        colorRow("Inner dog ear color", "dogEarInner");
        slider("Dog ear size %", 50, 250, () -> s.dogEarSize, v -> s.dogEarSize = v);
        header("Thigh highs");
        toggle("Thigh highs on you", () -> s.thighHighs, () -> s.thighHighs = !s.thighHighs);
        colorRow("Sock color", "sockMain");
        colorRow("Top ring color", "sockRing1");
        colorRow("Middle ring color", "sockRing2");
        colorRow("Bottom ring color", "sockRing3");
        slider("Sock height %", 40, 100, () -> s.thighHighSize, v -> s.thighHighSize = v);
        header("Size");
        slider("Your size %", 25, 300, () -> s.playerSize, v -> s.playerSize = v);
        button("Reset size", () -> "Reset", () -> s.playerSize = 100);
    }

    private void inventory(Settings s) {
        header("Price tooltips");
        toggle("Enabled", () -> s.priceTooltips, () -> s.priceTooltips = !s.priceTooltips);
        toggle("NPC sell price", () -> s.priceNpc, () -> s.priceNpc = !s.priceNpc);
        toggle("Bazaar prices", () -> s.priceBazaar, () -> s.priceBazaar = !s.priceBazaar);
        toggle("Lowest BIN", () -> s.priceLowest, () -> s.priceLowest = !s.priceLowest);
        toggle("24 hour average", () -> s.priceAverage, () -> s.priceAverage = !s.priceAverage);
        toggle("Estimated value with upgrades", () -> s.priceValue, () -> s.priceValue = !s.priceValue);
        button("Auction prices by SkyCofl", () -> "Website", () -> net.minecraft.util.Util.getPlatform()
                .openUri(java.net.URI.create("https://sky.coflnet.com/data")));
        header("Items");
        toggle("Storage menu: every Ender Chest page and backpack at once", () -> s.previews, () -> s.previews = !s.previews);
        toggle("Item locking", () -> s.locking, () -> s.locking = !s.locking);
        colorRow("Locked slot color", "lock");
        colorRow("Protected item color", "protect");
        mappingRow("Lock slot key", ItemLocking.lockSlot);
        mappingRow("Protect item key", ItemLocking.protectItem);
        toggle("Scrollable tooltips", () -> s.scrollTooltips, () -> s.scrollTooltips = !s.scrollTooltips);
        header("Item search");
        toggle("Enabled", () -> s.itemSearch, () -> s.itemSearch = !s.itemSearch);
        button("Search your items", () -> "Open", () -> minecraft.gui.setScreen(new ItemSearchScreen("")));
        mappingRow("Item search key", ItemSearch.key);
        colorRow("Found item color", "search");
        button("Saved items", () -> "Forget all", () -> {
            ItemSearch.forget();
            StoragePreview.forget();
        });
        header("Inventory buttons");
        toggle("Enabled", () -> s.buttons, () -> s.buttons = !s.buttons);
        for (int i = 0; i < InventoryButtons.buttons.length; i++) {
            int index = i;
            button((i < 7 ? "Top " : "Bottom ") + (i % 7 + 1), () -> {
                String command = InventoryButtons.buttons[index].command;
                return command.isBlank() ? "empty" : command;
            }, () -> minecraft.gui.setScreen(new ButtonEditScreen(index, this)));
        }
        header("Wardrobe, equipment and loadouts");
        toggle("Number keys pick a set", () -> s.gearKeys, () -> s.gearKeys = !s.gearKeys);
        toggle("Keys never take off what you're wearing", () -> s.gearKeepOn, () -> s.gearKeepOn = !s.gearKeepOn);
        button("Open wardrobe", () -> "Run", () -> Hotkeys.find("Open wardrobe").run().run());
        button("Open equipment", () -> "Run", () -> Hotkeys.find("Open equipment").run().run());
        button("Open loadouts", () -> "Run", () -> Hotkeys.find("Open loadouts").run().run());
        for (int i = 0; i < GearKeys.COUNT; i++) {
            int gear = i;
            button(GearKeys.name(i), () -> pendingKey != null && pendingId.equals("gear" + gear) ? "Press a key..."
                    : s.gearBinds[gear] < 0 ? "None" : keyLabel(s.gearBinds[gear]),
                    () -> startBinding("gear" + gear, code -> s.gearBinds[gear] = code));
        }
        header("Mouse");
        toggle("No cursor reset", () -> s.noCursorReset, () -> s.noCursorReset = !s.noCursorReset);
        toggle("Hotbar scroll lock", () -> s.scrollLock, () -> s.scrollLock = !s.scrollLock);
    }

    private void chat(Settings s) {
        header("Chat filters");
        toggle("Hide ability damage messages", () -> s.filterAbility, () -> s.filterAbility = !s.filterAbility);
        toggle("Hide 'blocks in the way' and cooldown spam", () -> s.filterSpam, () -> s.filterSpam = !s.filterSpam);
        toggle("Hide dungeon boss dialog", () -> s.filterBoss, () -> s.filterBoss = !s.filterBoss);
        toggle("Hide lobby and warp messages", () -> s.filterLobby, () -> s.filterLobby = !s.filterLobby);
        header("Waypoints from chat");
        toggle("Mark coordinates posted in chat", () -> s.chatWaypoints, () -> s.chatWaypoints = !s.chatWaypoints);
        info("How", () -> "Shows for a minute, or until you get there");
        header("Party chat commands");
        toggle("Enabled", () -> s.party, () -> s.party = !s.party);
        toggle("!warp", () -> s.partyWarp, () -> s.partyWarp = !s.partyWarp);
        toggle("!allinv", () -> s.partyAllInvite, () -> s.partyAllInvite = !s.partyAllInvite);
        toggle("!pt (transfer to sender)", () -> s.partyTransfer, () -> s.partyTransfer = !s.partyTransfer);
        toggle("!coords", () -> s.partyCoords, () -> s.partyCoords = !s.partyCoords);
        header("Turn sounds off");
        for (Sounds.Group group : Sounds.GROUPS) {
            toggle("Mute " + group.name().toLowerCase(), () -> s.mutedGroups.contains(group.name()),
                    () -> Sounds.toggleGroup(group.name()));
        }
        header("Anything else");
        button("Recently heard", () -> "Open list", () -> minecraft.gui.setScreen(new SoundsScreen(this)));
        header("Chat");
        toggle("Stack repeated messages", () -> s.chatStack, () -> s.chatStack = !s.chatStack);
        header("Command keys");
        info("Bound", () -> s.commandBinds.size() + " command" + (s.commandBinds.size() == 1 ? "" : "s"));
        button("Bind commands to keys", () -> "Edit", () -> minecraft.gui.setScreen(new CommandBindsScreen(this)));
    }

    private void hudTab(Settings s) {
        header("Layout");
        button("Move HUD elements", () -> "Move", () -> minecraft.gui.setScreen(new HudEditScreen(this)));
        header("On-screen text");
        toggle("Stats overlay", () -> s.statsDisplay, () -> s.statsDisplay = !s.statsDisplay); swatch("stats");
        info("This island", () -> Stats.area().isEmpty() ? "Not on SkyBlock" : Stats.area());
        List<String> stats = Stats.names();
        if (stats.isEmpty()) info("Stats to show", () -> "Turn on the Stats widget with /tablist");
        for (String stat : stats) {
            String island = Stats.area();
            toggle("Show " + stat + " here", () -> !s.statsHidden.getOrDefault(island, Set.of()).contains(stat), () -> {
                Set<String> hidden = s.statsHidden.computeIfAbsent(island, k -> new HashSet<>());
                if (!hidden.remove(stat)) hidden.add(stat);
            });
        }
        toggle("Ping", () -> s.pingDisplay, () -> s.pingDisplay = !s.pingDisplay); swatch("ping");
        toggle("TPS", () -> s.tpsDisplay, () -> s.tpsDisplay = !s.tpsDisplay); swatch("tps");
        toggle("FPS", () -> s.fpsDisplay, () -> s.fpsDisplay = !s.fpsDisplay); swatch("fps");
        header("Inventory HUD");
        toggle("Show inventory on screen", () -> s.invHud, () -> s.invHud = !s.invHud); swatch("invhud");
        toggle("Border", () -> s.invHudBorder, () -> s.invHudBorder = !s.invHudBorder); swatch("invhudBorder");
        toggle("Include hotbar", () -> s.invHudHotbar, () -> s.invHudHotbar = !s.invHudHotbar);
        button("Move or resize it", () -> "Open", () -> minecraft.gui.setScreen(new HudEditScreen(this)));
    }

    private void media(Settings s) {
        header("Spotify player");
        toggle("Show Spotify player", () -> s.music, () -> s.music = !s.music); swatch("music");
        slider("Spotify volume %", 0, 100, () -> Math.max(0, Music.state.volume), Music::setVolume);
        button("Music: play or pause", () -> "Run", Music::playPause);
        button("Music: next song", () -> "Run", Music::next);
        button("Music: previous song", () -> "Run", Music::previous);
        button("Music: shuffle", () -> "Run", Music::shuffle);
        button("Music: repeat", () -> "Run", Music::repeat);
        button("Move or resize it", () -> "Open", () -> minecraft.gui.setScreen(new HudEditScreen(this)));
        header("Picture in picture");
        button("Browse the web", () -> "Open", PictureInPicture::web);
        button("Watch YouTube", () -> "Open", PictureInPicture::youtube);
        button("Watch Netflix", () -> "Open", PictureInPicture::netflix);
        button("Watch Crunchyroll", () -> "Open", PictureInPicture::crunchyroll);
        button("Watch the link you copied", () -> "Open", PictureInPicture::copied);
        button("Browse or type in it", () -> "Open", PictureInPicture::browseKey);
        button("Sign in to sites (opens a window)", () -> "Open", PictureInPicture::signIn);
        button("Close the video", () -> "Close", PictureInPicture::close);
        mappingRow("Key to return to the video", PictureInPicture.returnKey);
        button("Video: play or pause", () -> "Run", PictureInPicture::playPause);
        button("Video: hide or show", () -> "Run", PictureInPicture::hideOrShow);
        button("Show in", () -> s.pipInGame ? "The game" : "A window", () -> {
            PictureInPicture.close();
            s.pipInGame = !s.pipInGame;
        });
        button("Size", () -> PictureInPicture.SIZES[Math.floorMod(s.pipSize, 3)], () -> {
            s.pipSize = (s.pipSize + 1) % 3;
            PictureInPicture.place();
        });
        button("Corner", () -> PictureInPicture.CORNERS[Math.floorMod(s.pipCorner, 4)], () -> {
            s.pipCorner = (s.pipCorner + 1) % 4;
            PictureInPicture.place();
        });
        button("Picture quality", () -> GameVideo.QUALITIES[GameVideo.quality()],
                () -> s.pipQuality = (GameVideo.quality() + 1) % GameVideo.QUALITIES.length);
        button("Frame rate", () -> s.pipSmooth ? "Smooth" : "Normal", () -> s.pipSmooth = !s.pipSmooth);
        info("Browser", Browser::describe);
    }

    private void crosshairTab(Settings s) {
        header("Custom crosshair");
        toggle("Enabled", () -> s.crosshair, () -> s.crosshair = !s.crosshair); swatch("crosshair");
        rows.add(new Row(Type.PREVIEW, "Preview"));
        button("Shape", () -> Crosshair.STYLES[Math.floorMod(s.crosshairStyle, 6)], () -> {
            s.crosshairStyle = (s.crosshairStyle + 1) % 6;
            build();
        });
        button("Draw your own", () -> "Open", () -> minecraft.gui.setScreen(new CrosshairDrawScreen(this)));
        if (s.crosshairStyle == Crosshair.DRAWN) {
            slider("Pixel size", 1, 8, () -> s.crosshairPixelSize, v -> s.crosshairPixelSize = v);
        } else {
            slider("Size", 1, 40, () -> s.crosshairSize, v -> s.crosshairSize = v);
            slider("Gap", 0, 30, () -> s.crosshairGap, v -> s.crosshairGap = v);
            slider("Thickness", 1, 10, () -> s.crosshairThickness, v -> s.crosshairThickness = v);
            toggle("Center dot", () -> s.crosshairDot, () -> s.crosshairDot = !s.crosshairDot);
        }
        toggle("Black outline", () -> s.crosshairOutline, () -> s.crosshairOutline = !s.crosshairOutline);
        header("Also show it");
        toggle("In third person (behind)", () -> s.crosshairThirdBack, () -> s.crosshairThirdBack = !s.crosshairThirdBack);
        toggle("In third person (front)", () -> s.crosshairThirdFront, () -> s.crosshairThirdFront = !s.crosshairThirdFront);
        toggle("With the F3 crosshair", () -> s.crosshairDebug, () -> s.crosshairDebug = !s.crosshairDebug);
        toggle("In spectator mode", () -> s.crosshairSpectator, () -> s.crosshairSpectator = !s.crosshairSpectator);
        toggle("With HUD hidden (F1)", () -> s.crosshairHidden, () -> s.crosshairHidden = !s.crosshairHidden);
        toggle("Over menus and chat", () -> s.crosshairMenus, () -> s.crosshairMenus = !s.crosshairMenus);
    }

    private void performance(Settings s) {
        header("Video settings");
        button("Low-end preset", () -> "Apply", Performance::lowEnd);
        button("Your old settings",
                () -> s.savedVideo == null ? "Nothing saved" : "Restore", Performance::restore);
        header("Extra FPS");
        slider("Hide mobs past (0 = off)", 0, 128, () -> s.entityRange, v -> s.entityRange = v);
        toggle("Hide all particles", () -> s.noParticles, () -> s.noParticles = !s.noParticles);
    }

    // Name, accent, background, text
    private static final Object[][] THEMES = {
            {"Lavender", 0x8B87D9, 0x17161C, 0xE0E0E0}, {"Ocean", 0x3FA9F5, 0x101820, 0xE6F2FF},
            {"Emerald", 0x4CC76A, 0x121A14, 0xE4F5E8}, {"Ruby", 0xE0525C, 0x1C1214, 0xF7E4E6},
            {"Amber", 0xF2A33C, 0x1C1710, 0xFFF1DC}, {"Slate", 0x9AA4B2, 0x15171B, 0xECEFF4}};

    private String themeName(Settings s) {
        for (Object[] theme : THEMES) {
            if ((int) theme[1] == s.accentColor && (int) theme[2] == s.panelColor
                    && (int) theme[3] == s.textColor) return (String) theme[0];
        }
        return "Custom";
    }

    private String menuKey() {
        return binding ? "Press a key..." : BluesSkyblockCluesClient.settingsKey.getTranslatedKeyMessage().getString();
    }

    private void menu(Settings s) {
        header("Controls");
        button("Menu key", this::menuKey, () -> binding = true);

        header("Updates");
        toggle("Enabled", () -> s.autoUpdate, () -> s.autoUpdate = !s.autoUpdate);
        info("Your version", Updater::version);
        info("Status", () -> Updater.status);
        button("Look for an update", () -> "Check now", Updater::checkNow);

        header("Color theme");
        button("Theme", () -> themeName(s) + (presetsOpen ? "  \u25B4" : "  \u25BE"), () -> {
            presetsOpen = !presetsOpen;
            build();
        });
        if (presetsOpen) {
            for (Object[] theme : THEMES) {
                button((String) theme[0], () -> themeName(s).equals(theme[0]) ? "Selected" : "Use", () -> {
                    s.accentColor = (int) theme[1];
                    s.panelColor = (int) theme[2];
                    s.textColor = (int) theme[3];
                    presetsOpen = false;
                    build();
                });
                rows.getLast().inside = true;
            }
        }
        header("Menu colors");
        colorRow("Accent", "accent");
        colorRow("Background", "panel");
        colorRow("Text", "text");
        colorRow("Sidebar", "menuSide");
        colorRow("Section headings", "menuSection");
        colorRow("Setting rows", "menuRow");
        colorRow("Switch when off", "menuOff");
        colorRow("Switch and slider knob", "menuKnob");
        colorRow("Number boxes", "menuBox");
        colorRow("Border", "menuBorder");

        header("Size and shape");
        slider("Width", 260, 460, () -> s.menuWidth, v -> s.menuWidth = v);
        slider("Height", 220, 480, () -> s.menuHeight, v -> s.menuHeight = v);
        slider("Row height", 16, 26, () -> s.menuRow, v -> s.menuRow = v);
        slider("Corner roundness", 0, 6, () -> s.menuCorner, v -> s.menuCorner = v);
        slider("Background opacity", 30, 100, () -> s.menuOpacity, v -> s.menuOpacity = v);

        header("Extras");
        Row title = new Row(Type.TEXT, "Menu title");
        title.text = () -> s.menuTitle;
        rows.add(title);
        toggle("Border", () -> s.menuBorder, () -> s.menuBorder = !s.menuBorder);
        toggle("Shadow", () -> s.menuShadow, () -> s.menuShadow = !s.menuShadow);
        toggle("Blur the game behind", () -> s.menuBlur, () -> s.menuBlur = !s.menuBlur);
        toggle("Tabs on the right", () -> s.tabsRight, () -> s.tabsRight = !s.tabsRight);
        info("Drag the title bar to move", () -> "");
        button("Menu position", () -> "Center it", () -> {
            s.menuX = 0;
            s.menuY = 0;
        });
        button("Whole menu look", () -> "Reset", () -> {
            Settings d = new Settings();
            s.accentColor = d.accentColor;
            s.panelColor = d.panelColor;
            s.textColor = d.textColor;
            for (String id : new String[] {"menuSide", "menuSection", "menuRow", "menuOff", "menuKnob",
                    "menuBox", "menuBorder"}) s.looks.remove(id);
            s.menuTitle = d.menuTitle;
            s.menuWidth = d.menuWidth;
            s.menuHeight = d.menuHeight;
            s.menuRow = d.menuRow;
            s.menuCorner = d.menuCorner;
            s.menuOpacity = d.menuOpacity;
            s.menuShadow = d.menuShadow;
            s.menuBorder = d.menuBorder;
            s.menuBlur = d.menuBlur;
            s.menuHeadings = d.menuHeadings;
            s.tabsRight = d.tabsRight;
            s.menuX = 0;
            s.menuY = 0;
        });
    }

    private boolean narrow() {
        return tab == VIEWMODEL && query.isBlank();
    }

    // Narrower on the viewmodel tab so you can see your hand
    private int contentWidth() {
        return narrow() ? 240 : Math.min(Settings.get().menuWidth, width - SIDE - 8);
    }

    private int panelWidth() {
        return SIDE + contentWidth();
    }

    private int panelHeight() {
        return Math.min(height - 4, Settings.get().menuHeight);
    }

    private int panelX() {
        if (narrow()) return 4;
        return Math.clamp((width - panelWidth()) / 2 + Settings.get().menuX, 0, Math.max(0, width - panelWidth()));
    }

    private int panelY() {
        return Math.clamp((height - panelHeight()) / 2 + Settings.get().menuY, 0,
                Math.max(0, height - panelHeight()));
    }

    private int sideX() {
        return Settings.get().tabsRight ? panelX() + contentWidth() : panelX();
    }

    private int contentX() {
        return Settings.get().tabsRight ? panelX() : panelX() + SIDE;
    }

    private int viewHeight() {
        return panelHeight() - TOP - 4;
    }

    private int maxScroll() {
        return Math.max(0, rows.stream().mapToInt(Row::height).sum() - viewHeight());
    }

    // Where a row is on screen
    private int rowY(Row row) {
        int y = panelY() + TOP - scroll;
        for (Row other : rows) {
            if (other == row) break;
            y += other.height();
        }
        return y;
    }

    private int left(Row row) {
        return contentX() + (row.inside ? 16 : 6);
    }

    private int right() {
        return contentX() + contentWidth() - 8;
    }

    private int headingHeight() {
        return HEADING;
    }

    // Which sidebar section a tab is in
    private static int groupOf(int i) {
        int g = 0;
        for (int k = 0; k < GROUP_STARTS.length; k++) if (GROUP_STARTS[k] <= i) g = k;
        return g;
    }

    // The sidebar sections open and close like drop-downs. When the window is too short for every open section,
    // only the section with the tab you're on stays open, so nothing falls off the bottom
    private static boolean cramped;
    private static int openTab;

    private static boolean groupOpen(int g) {
        boolean open = Settings.get().menuSections.getOrDefault("group/" + GROUPS[g], true);
        return open && (!cramped || g == groupOf(openTab));
    }

    private void checkRoom() {
        cramped = false;
        openTab = tab;
        int room = panelHeight() - TOP - 2 - GROUPS.length * headingHeight();
        cramped = room / shownTabs() < 11;
    }

    private int shownTabs() {
        int n = 0;
        for (int i = 0; i < TABS.length; i++) if (groupOpen(groupOf(i))) n++;
        return Math.max(1, n);
    }

    private int tabHeight() {
        return Math.clamp((panelHeight() - TOP - 2 - GROUPS.length * headingHeight()) / shownTabs(), 9, 17);
    }

    // Where a section heading sits
    private int headingY(int g) {
        int y = panelY() + TOP - 2;
        for (int k = 0; k < g; k++) {
            y += headingHeight();
            if (groupOpen(k)) {
                int end = k + 1 < GROUP_STARTS.length ? GROUP_STARTS[k + 1] : TABS.length;
                y += (end - GROUP_STARTS[k]) * tabHeight();
            }
        }
        return y;
    }

    // Where a tab's button sits, or -1 when its section is closed
    private int tabY(int i) {
        int g = groupOf(i);
        if (!groupOpen(g)) return -1;
        return headingY(g) + headingHeight() + (i - GROUP_STARTS[g]) * tabHeight();
    }

    private int trackLength() {
        return narrow() ? 80 : 110;
    }

    private int trackStart() {
        return right() - 48 - trackLength();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        checkRoom();
        Settings s = Settings.get();
        int x = panelX();
        int y = panelY();
        int w = panelWidth();
        int h = panelHeight();
        int accent = 0xFF000000 | s.accentColor;
        int text = 0xFF000000 | s.textColor;
        int faded = 0x99000000 | s.textColor;

        // Frame, title bar and sidebar
        int solid = s.menuOpacity * 255 / 100 << 24;
        Ui.frame(graphics, x, y, w, h, solid | s.panelColor);
        // A soft wash of the accent color behind the title
        graphics.fillGradient(x + 1, y + 4, x + w - 1, y + TOP - 5, 0x38000000 | s.accentColor, s.accentColor);
        rounded(graphics, sideX() + 2, y + TOP - 4, SIDE - 4, h - TOP + 2, 0x90000000 | Colors.rgb("menuSide"));
        graphics.fill(x + 8, y + TOP - 5, x + w - 8, y + TOP - 4, 0x60000000 | s.accentColor);
        rounded(graphics, x + 9, y + 7, 10, 10, accent);
        rounded(graphics, x + 12, y + 10, 4, 4, 0xFF000000 | s.panelColor);
        String name = s.menuTitle.isBlank() ? "BluesSkyblockClues" : s.menuTitle;
        graphics.text(font, font.plainSubstrByWidth(name, w - 180), x + 24, y + 8, text, true);

        // Open all and close all
        if (query.isBlank()) {
            for (int i = 0; i < 2; i++) {
                int bx = x + w - 156 + i * 13;
                boolean over = inside(mouseX, mouseY, bx, y + 6, 11, 11);
                rounded(graphics, bx, y + 6, 11, 11, over ? accent : 0x50000000 | s.accentColor);
                graphics.fill(bx + 3, y + 11, bx + 8, y + 12, text);
                if (i == 0) graphics.fill(bx + 5, y + 9, bx + 6, y + 14, text);
            }
        }

        {
            for (int g = 0; g < GROUPS.length; g++) {
                int hx = sideX() + 4, hy = headingY(g);
                boolean overHeading = inside(mouseX, mouseY, hx, hy, SIDE - 8, HEADING);
                if (overHeading) rounded(graphics, hx, hy, SIDE - 8, HEADING - 1, 0x18FFFFFF);
                boolean opened = groupOpen(g);
                chevron(graphics, hx + 3, hy + 3, opened, accent);
                graphics.text(font, GROUPS[g], hx + 12, hy + 2, accent, false);
                if (!opened) {
                    int end = g + 1 < GROUP_STARTS.length ? GROUP_STARTS[g + 1] : TABS.length;
                    String count = String.valueOf(end - GROUP_STARTS[g]);
                    graphics.text(font, count, hx + SIDE - 12 - font.width(count), hy + 2, faded, false);
                }
            }
        }
        for (int i = 0; i < TABS.length; i++) {
            int tabX = sideX() + 4;
            int tabY = tabY(i);
            if (tabY < 0) continue;
            boolean over = inside(mouseX, mouseY, tabX, tabY, SIDE - 8, tabHeight());
            if (i == tab && query.isBlank()) {
                rounded(graphics, tabX, tabY, SIDE - 8, tabHeight() - 1, 0x66000000 | s.accentColor);
                graphics.fill(tabX + 1, tabY + 3, tabX + 3, tabY + tabHeight() - 4, accent);
            } else if (over) {
                rounded(graphics, tabX, tabY, SIDE - 8, tabHeight() - 1, 0x18FFFFFF);
            }
            graphics.text(font, TABS[i], tabX + (over ? 10 : 8), tabY + (tabHeight() - 9) / 2,
                    i == tab && query.isBlank() || over ? text : faded, false);
        }

        scroll = Math.clamp(scroll, 0, maxScroll());
        graphics.enableScissor(contentX(), y + TOP, contentX() + contentWidth(), y + TOP + viewHeight());
        int rowY = y + TOP - scroll;
        for (Row row : rows) {
            if (rowY + row.height() > y + TOP && rowY < y + TOP + viewHeight()) {
                drawRow(graphics, row, rowY, mouseX, mouseY);
            }
            rowY += row.height();
        }
        graphics.disableScissor();

        search.setX(x + w - 128);
        search.setY(y + 5);
        search.extractRenderState(graphics, mouseX, mouseY, delta);

        // Scroll bar
        if (maxScroll() > 0) {
            int track = viewHeight();
            int size = Math.max(12, track * track / (track + maxScroll()));
            int top = y + TOP + (track - size) * scroll / maxScroll();
            int barX = contentX() + contentWidth() - 5;
            graphics.fill(barX, y + TOP, barX + 2, y + TOP + track, 0x20FFFFFF);
            graphics.fill(barX, top, barX + 2, top + size, accent);
        }
    }

    private void drawRow(GuiGraphicsExtractor graphics, Row row, int rowY, int mouseX, int mouseY) {
        Settings s = Settings.get();
        int accent = 0xFF000000 | s.accentColor;
        int text = 0xFF000000 | s.textColor;
        int cx = left(row);
        int right = right();
        int cw = right - cx;

        if (row.type == Type.HEADER) {
            drawHeader(graphics, row, rowY, mouseX, mouseY);
            return;
        }
        if (row.inside) graphics.fill(cx - 6, rowY, cx - 5, rowY + row.height(), 0x80000000 | s.accentColor);

        if (row.type == Type.WHEEL) {
            drawWheel(graphics, row.color, cx, rowY);
            return;
        }
        if (row.type == Type.PREVIEW) {
            // A two-tone backdrop so you can judge it on light and dark
            graphics.fill(cx, rowY + 1, cx + cw / 2, rowY + 46, 0xFF2A3038);
            graphics.fill(cx + cw / 2, rowY + 1, right, rowY + 46, 0xFF9DB8D8);
            Crosshair.preview(graphics, cx + cw / 2, rowY + 23);
            return;
        }

        int h = row.height() - 2;
        // Keeps the widgets centered in taller and shorter rows
        int wy = rowY + (row.height() - ROW) / 2;
        boolean over = inside(mouseX, mouseY, cx, rowY, cw, h);
        rounded(graphics, cx, rowY, cw, h, (over ? 0x22000000 : 0x0E000000) | Colors.rgb("menuRow"));
        graphics.text(font, row.name, cx + 7, wy + 5, text, false);
        if (row.hotkey != null) {
            Integer bound = s.hotkeys.get(row.hotkey);
            boolean waiting = pendingKey != null && ("feature:" + row.hotkey).equals(pendingId);
            boolean off = !Hotkeys.enabled(row.hotkey);
            if (waiting || bound != null) {
                String tag = waiting ? "[press a key]" : "[" + keyLabel(bound) + "]" + (off ? " off" : "");
                graphics.text(font, tag, cx + 12 + font.width(row.name), wy + 5,
                        waiting ? accent : 0x80000000 | (s.textColor & 0xFFFFFF), false);
            }
            if (over && !waiting) {
                graphics.setTooltipForNextFrame(font, Component.literal(
                        "Right-click: set a key. Middle-click: turn the key on or off. Delete clears it."), mouseX, mouseY);
            }
        }

        if (row.color != null && row.type != Type.HEX) {
            int sx = row.type == Type.COLOR ? right - 22 : right - 60;
            rounded(graphics, sx, wy + 3, 16, 11, 0xFF000000 | Colors.rgb(row.color));
            chevron(graphics, sx - 10, wy + 6, open.contains(row.color), text);
        }

        if (row.type == Type.TOGGLE) {
            pill(graphics, right - 34, wy + 3, row.on.getAsBoolean());
        } else if (row.type == Type.SLIDER) {
            int value = row.value.getAsInt();
            int start = trackStart();
            int knob = start + (Math.clamp(value, row.min, row.max) - row.min) * trackLength() / (row.max - row.min);
            graphics.fill(start, wy + 7, start + trackLength(), wy + 10, 0xFF000000 | Colors.rgb("menuOff"));
            graphics.fill(start, wy + 7, knob, wy + 10, accent);
            disc(graphics, knob - 4, wy + 4, 9, 0xFF000000 | Colors.rgb("menuKnob"));
            field(graphics, right - 38, wy, 36, typing == row ? typed + "_" : String.valueOf(value), typing == row);
        } else if (row.type == Type.HEX) {
            String code = String.format("#%06X", Colors.picked(row.color) & 0xFFFFFF);
            field(graphics, right - 66, wy, 62, typing == row ? "#" + typed + "_" : code, typing == row);
        } else if (row.type == Type.TEXT) {
            field(graphics, right - 122, wy, 118,
                    font.plainSubstrByWidth(typing == row ? typed + "_" : row.text.get(), 112), typing == row);
        } else if (row.type == Type.INFO) {
            String value = row.text.get();
            graphics.text(font, value, right - 6 - font.width(value), wy + 5, accent, false);
        } else if (row.type == Type.BUTTON) {
            String label = font.plainSubstrByWidth(row.text.get(), 100);
            rounded(graphics, right - 112, wy + 2, 108, 13, over ? accent : 0x60000000 | s.accentColor);
            graphics.centeredText(font, label, right - 58, wy + 5, text);
        }
    }

    // A section heading: click it to open or close the section
    private void drawHeader(GuiGraphicsExtractor graphics, Row row, int rowY, int mouseX, int mouseY) {
        Settings s = Settings.get();
        int accent = 0xFF000000 | s.accentColor;
        int x = contentX() + 6;
        int w = right() - x;
        int h = row.height() - 2;
        int ty = rowY + (h - 8) / 2;

        // Search results have plain headings
        if (row.key == null) {
            graphics.text(font, row.name, x + 2, ty, accent, false);
            graphics.fill(x + 8 + font.width(row.name), ty + 4, x + w, ty + 5, 0x40000000 | s.accentColor);
            return;
        }
        boolean over = inside(mouseX, mouseY, x, rowY, w, h);
        rounded(graphics, x, rowY, w, h, 0xFF000000 | Colors.rgb("menuSection"));
        if (over) rounded(graphics, x, rowY, w, h, 0x14FFFFFF);
        graphics.fill(x, rowY + 3, x + 2, rowY + h - 3, accent);
        chevron(graphics, x + 9, ty + 2, row.expanded, accent);
        graphics.text(font, row.name, x + 20, ty, 0xFF000000 | s.textColor, false);
        if (row.on != null) {
            pill(graphics, x + w - 34, rowY + (h - 11) / 2, row.on.getAsBoolean());
        } else {
            String count = String.valueOf(row.size);
            graphics.text(font, count, x + w - 8 - font.width(count), ty, 0x80000000 | s.textColor, false);
        }
    }

    // Points down when open and right when closed
    private static void chevron(GuiGraphicsExtractor graphics, int x, int y, boolean down, int color) {
        for (int i = 0; i < 3; i++) {
            if (down) graphics.fill(x + i, y + i, x + 6 - i, y + i + 1, color);
            else graphics.fill(x + 1 + i, y - 1 + i, x + 2 + i, y + 4 - i, color);
        }
    }

    private static void disc(GuiGraphicsExtractor graphics, int x, int y, int size, int color) {
        float r = size / 2f;
        for (int i = 0; i < size; i++) {
            int inset = Math.round(r - (float) Math.sqrt(r * r - (i + 0.5f - r) * (i + 0.5f - r)));
            graphics.fill(x + inset, y + i, x + size - inset, y + i + 1, color);
        }
    }

    // An on/off switch with round ends, unless the corners are set square
    private void pill(GuiGraphicsExtractor graphics, int x, int y, boolean on) {
        Settings s = Settings.get();
        int back = 0xFF000000 | (on ? s.accentColor : Colors.rgb("menuOff"));
        int knob = 0xFF000000 | Colors.rgb("menuKnob");
        int kx = x + (on ? 18 : 2);
        if (s.menuCorner == 0) {
            graphics.fill(x, y, x + 28, y + 11, back);
            graphics.fill(kx, y + 2, kx + 8, y + 9, knob);
            return;
        }
        disc(graphics, x, y, 11, back);
        disc(graphics, x + 17, y, 11, back);
        graphics.fill(x + 6, y, x + 22, y + 11, back);
        disc(graphics, kx, y + 1, 9, knob);
    }

    // A box you can click and type in
    private void field(GuiGraphicsExtractor graphics, int x, int y, int w, String value, boolean active) {
        Settings s = Settings.get();
        rounded(graphics, x, y + 2, w, 13, (active ? 0xFF000000 : 0x60000000) | s.accentColor);
        rounded(graphics, x + 1, y + 3, w - 2, 11, 0xFF000000 | Colors.rgb("menuBox"));
        graphics.centeredText(font, value, x + w / 2, y + 5, 0xFF000000 | s.textColor);
    }

    private void drawWheel(GuiGraphicsExtractor graphics, String id, int x, int y) {
        float[] c = hsv(id);
        int midX = x + RADIUS + 6;
        int midY = y + RADIUS + 4;
        float light = Math.max(0.35f, c[2]);
        for (int dy = -RADIUS; dy <= RADIUS; dy++) {
            for (int dx = -RADIUS; dx <= RADIUS; dx++) {
                double distance = Math.sqrt(dx * dx + dy * dy);
                if (distance > RADIUS) continue;
                float hue = (float) (Math.atan2(dy, dx) / (Math.PI * 2) + 1) % 1;
                int color = Mth.hsvToRgb(hue, (float) distance / RADIUS, light);
                graphics.fill(midX + dx, midY + dy, midX + dx + 1, midY + dy + 1, 0xFF000000 | color);
            }
        }
        // Marks the chosen color
        double angle = c[0] * Math.PI * 2;
        int px = midX + (int) Math.round(Math.cos(angle) * c[1] * RADIUS);
        int py = midY + (int) Math.round(Math.sin(angle) * c[1] * RADIUS);
        rounded(graphics, px - 3, py - 3, 7, 7, 0xFF000000);
        rounded(graphics, px - 2, py - 2, 5, 5, 0xFFFFFFFF);

        int sampleX = midX + RADIUS + 14;
        rounded(graphics, sampleX, y + 8, 46, 46, 0xFF000000 | Colors.rgb(id));
        graphics.text(font, Colors.rainbow(id) ? "Rainbow" : "Click the wheel", sampleX, y + 60,
                0x99000000 | Settings.get().textColor, false);
    }

    private void pick(double mx, double my) {
        float[] c = hsv(wheel.color);
        double dx = mx - (left(wheel) + RADIUS + 6);
        double dy = my - (rowY(wheel) + RADIUS + 4);
        c[0] = (float) (Math.atan2(dy, dx) / (Math.PI * 2) + 1) % 1;
        c[1] = (float) Math.min(1, Math.sqrt(dx * dx + dy * dy) / RADIUS);
        // Picking on a black color would otherwise do nothing visible
        if (c[2] < 0.05f) c[2] = 1;
        apply(wheel.color, c);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // A rectangle with rounded corners
    static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        rounded(g, x, y, w, h, color, 0);
    }

    // Drawn at the screen's real pixels, not the GUI's bigger ones, so corners are smooth at any GUI scale.
    // The edge pixel of each corner row is partly see-through by how much of it the curve covers. grow widens
    // the box by real pixels on every side, for hairline borders and soft shadows
    static void rounded(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, int grow) {
        float s = (float) net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        int px = Math.round(x * s) - grow;
        int py = Math.round(y * s) - grow;
        int pw = Math.round(w * s) + 2 * grow;
        int ph = Math.round(h * s) + 2 * grow;
        if (pw <= 0 || ph <= 0) return;
        float r = Math.min(Settings.get().menuCorner * s + grow, Math.min(pw, ph) / 2f);
        int rows = (int) Math.ceil(r);
        int alpha = color >>> 24;
        int rgb = color & 0xFFFFFF;
        var pose = g.pose();
        pose.pushMatrix();
        pose.scale(1 / s, 1 / s);
        for (int i = 0; i < rows; i++) {
            float d = r - i - 0.5f;
            float edge = r - (float) Math.sqrt(Math.max(0, r * r - d * d));
            int solid = (int) Math.ceil(edge);
            float cover = solid - edge;
            int soft = (int) (alpha * cover) << 24 | rgb;
            int top = py + i;
            int bottom = py + ph - i - 1;
            for (int row : bottom == top ? new int[] {top} : new int[] {top, bottom}) {
                g.fill(px + solid, row, px + pw - solid, row + 1, color);
                if (solid > 0 && cover > 0.03f) {
                    g.fill(px + solid - 1, row, px + solid, row + 1, soft);
                    g.fill(px + pw - solid, row, px + pw - solid + 1, row + 1, soft);
                }
            }
        }
        if (ph - 2 * rows > 0) g.fill(px, py + rows, px + pw, py + ph - rows, color);
        pose.popMatrix();
    }

    // The row under the mouse, or null
    private Row rowAt(double mx, double my) {
        int top = panelY() + TOP;
        if (!inside(mx, my, contentX(), top, contentWidth(), viewHeight())) return null;
        int y = top - scroll;
        for (Row row : rows) {
            if (my >= y && my < y + row.height()) return row;
            y += row.height();
        }
        return null;
    }

    private void startTyping(Row row) {
        setFocused(null);
        search.setFocused(false);
        typing = row;
        typed = row.type == Type.TEXT ? row.text.get() : row.type == Type.HEX
                ? String.format("%06X", Colors.picked(row.color) & 0xFFFFFF)
                : String.valueOf(row.value.getAsInt());
        // The first key you press replaces what's there, except in a text box
        fresh = row.type != Type.TEXT;
    }

    private void commit() {
        Row row = typing;
        typing = null;
        // Leaving a box untouched changes nothing
        if (row == null || fresh) return;
        try {
            if (row.type == Type.TEXT) {
                Settings.get().menuTitle = typed;
            } else if (row.type == Type.HEX) {
                if (typed.length() == 6) Colors.set(row.color, Integer.parseInt(typed, 16));
            } else {
                row.set.accept((int) Math.clamp(Long.parseLong(typed), row.min, row.max));
            }
            Settings.save();
        } catch (NumberFormatException e) {
            // Not a number yet, so keep the old value
        }
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (typing == null) return super.charTyped(event);
        char c = (char) event.codepoint();
        if (typing.type == Type.TEXT) {
            if (c >= ' ' && typed.length() < 24) typed += c;
            return true;
        }
        boolean allowed = typing.type == Type.HEX
                ? Character.digit(c, 16) >= 0
                : c >= '0' && c <= '9' || c == '-' && typing.min < 0;
        if (!allowed) return true;
        if (fresh) typed = "";
        fresh = false;
        if (typed.length() < (typing.type == Type.HEX ? 6 : 9)) typed += Character.toUpperCase(c);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (pendingKey != null) {
            IntConsumer done = pendingKey;
            pendingKey = null;
            pendingId = null;
            if (key != InputConstants.KEY_ESCAPE) {
                done.accept(key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE ? -1 : key);
                Settings.save();
            }
            return true;
        }
        if (binding) {
            binding = false;
            if (key != InputConstants.KEY_ESCAPE) {
                var mapping = BluesSkyblockCluesClient.settingsKey;
                boolean clear = key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE;
                mapping.setKey(clear ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(key));
                KeyMapping.resetMapping();
                minecraft.options.save();
            }
            return true;
        }
        if (typing == null) {
            // Escape clears the search before it closes the menu
            if (key == InputConstants.KEY_ESCAPE && !query.isEmpty()) {
                search.setValue("");
                return true;
            }
            return super.keyPressed(event);
        }
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
            commit();
        } else if (key == InputConstants.KEY_ESCAPE) {
            typing = null;
        } else if (key == InputConstants.KEY_BACKSPACE && !typed.isEmpty()) {
            typed = typed.substring(0, typed.length() - 1);
            fresh = false;
        }
        return true;
    }

    @Override
    public void onClose() {
        commit();
        if (back == null) {
            super.onClose();
            return;
        }
        Settings.save();
        minecraft.gui.setScreen(back);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x();
        double my = event.y();
        if (event.button() == 1 || event.button() == 2) {
            // Right-click sets the key for what's under the mouse, middle-click turns that key on or off
            Row hovered = rowAt(mx, my);
            if (hovered == null || hovered.hotkey == null) return false;
            commit();
            if (event.button() == 1) {
                String feature = hovered.hotkey;
                startBinding("feature:" + feature, code -> {
                    if (code < 0) Settings.get().hotkeys.remove(feature);
                    else Settings.get().hotkeys.put(feature, code);
                });
            } else if (!Settings.get().disabledHotkeys.remove(hovered.hotkey)) {
                Settings.get().disabledHotkeys.add(hovered.hotkey);
            }
            Settings.save();
            return true;
        }
        if (event.button() != 0) return false;
        if (inside(mx, my, search.getX(), search.getY(), search.getWidth(), search.getHeight())) {
            commit();
            setFocused(search);
            search.setFocused(true);
            search.mouseClicked(event, doubled);
            return true;
        }
        setFocused(null);
        search.setFocused(false);
        Row row = rowAt(mx, my);
        if (typing != null && row == typing) return true;
        commit();
        binding = false;
        pendingKey = null;
        pendingId = null;

        if (query.isBlank()) {
            for (int i = 0; i < 2; i++) {
                if (inside(mx, my, panelX() + panelWidth() - 156 + i * 13, panelY() + 6, 11, 11)) {
                    expandAll(i == 0);
                    return true;
                }
            }
        }
        // Grabbing the title bar moves the menu
        if (!narrow() && inside(mx, my, panelX(), panelY(), panelWidth(), TOP - 6)) {
            grab = new double[] {mx - panelX(), my - panelY()};
            return true;
        }

        {
            for (int g = 0; g < GROUPS.length; g++) {
                if (inside(mx, my, sideX(), headingY(g), SIDE, HEADING)) {
                    if (cramped && g != groupOf(tab)) {
                        // Short window: opening a section goes to its first tab
                        Settings.get().menuSections.put("group/" + GROUPS[g], true);
                        tab = GROUP_STARTS[g];
                        openTab = tab;
                        if (!query.isEmpty()) search.setValue("");
                        scroll = 0;
                        build();
                        Settings.save();
                        return true;
                    }
                    Settings.get().menuSections.put("group/" + GROUPS[g], !groupOpen(g));
                    Settings.save();
                    return true;
                }
            }
        }
        for (int i = 0; i < TABS.length; i++) {
            if (tabY(i) >= 0 && inside(mx, my, sideX(), tabY(i), SIDE, tabHeight())) {
                tab = i;
                if (!query.isEmpty()) search.setValue("");
                scroll = 0;
                build();
                return true;
            }
        }

        if (row == null || row.type == Type.PREVIEW || row.type == Type.INFO) return false;
        int right = right();
        if (row.type == Type.HEADER) {
            if (row.key == null) return false;
            if (row.on != null && mx >= right - 36) row.click.run();
            else Settings.get().menuSections.put(row.key, !row.expanded);
            Settings.save();
            build();
            return true;
        }

        // The swatch and arrow open or close the drop-down
        if (row.color != null && (row.type == Type.COLOR || row.type == Type.TOGGLE && mx >= right - 72 && mx < right - 40)) {
            if (!open.remove(row.color)) open.add(row.color);
            build();
        } else if (row.type == Type.SLIDER) {
            if (mx >= right - 40) {
                startTyping(row);
            } else if (mx >= trackStart() - 6) {
                dragging = row;
                slide(mx);
            }
        } else if (row.type == Type.HEX || row.type == Type.TEXT) {
            startTyping(row);
        } else if (row.type == Type.WHEEL) {
            if (mx < left(row) + RADIUS * 2 + 12) {
                wheel = row;
                pick(mx, my);
            }
        } else if (row.type != Type.COLOR) {
            row.click.run();
            Settings.save();
        }
        return true;
    }

    private void slide(double mouseX) {
        double part = Math.clamp((mouseX - trackStart()) / trackLength(), 0.0, 1.0);
        dragging.set.accept(dragging.min + (int) Math.round(part * (dragging.max - dragging.min)));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (wheel != null) {
            pick(event.x(), event.y());
            return true;
        }
        if (grab != null) {
            Settings s = Settings.get();
            s.menuX = (int) (event.x() - grab[0]) - (width - panelWidth()) / 2;
            s.menuY = (int) (event.y() - grab[1]) - (height - panelHeight()) / 2;
            return true;
        }
        if (dragging == null) return false;
        slide(event.x());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging == null && wheel == null && grab == null) return false;
        grab = null;
        dragging = null;
        wheel = null;
        Settings.save();
        return true;
    }

    // Scrolls the list. Over a slider's number box it nudges the value instead
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = (int) Math.signum(scrollY);
        Row row = rowAt(mouseX, mouseY);
        commit();
        if (row != null && row.type == Type.SLIDER && mouseX >= trackStart() - 6) {
            row.set.accept(Math.clamp(row.value.getAsInt() + step, row.min, row.max));
            Settings.save();
            return true;
        }
        scroll = Math.clamp(scroll - step * Settings.get().menuRow, 0, maxScroll());
        return true;
    }
}
