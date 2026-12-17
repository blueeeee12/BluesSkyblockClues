package bluesskyblockclues.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

// Optional keys for every feature
public class Hotkeys {
    public static final String SETTINGS = "Open settings";
    public static final String LOCK = "Lock slot";
    public static final String PROTECT = "Protect item";

    // "on" is null for one-off actions
    public record Feature(String name, BooleanSupplier on, Runnable run) {}

    public static final List<Feature> features = new ArrayList<>();
    private static final Set<String> held = new HashSet<>();

    public static Feature find(String name) {
        for (Feature feature : features) if (feature.name().equals(name)) return feature;
        return null;
    }

    public static boolean enabled(String name) {
        return !Settings.get().disabledHotkeys.contains(name);
    }

    public static void init() {
        Settings s = Settings.get();
        action("Open wardrobe", () -> command("wd"));
        action("Save nearby names to a file", Debug::dump);
        toggle("Secret routes", () -> Settings.get().secretRoutes, () -> Settings.get().secretRoutes = !Settings.get().secretRoutes);
        toggle("Show all secrets", () -> Settings.get().allSecrets, () -> Settings.get().allSecrets = !Settings.get().allSecrets);
        toggle("Puzzle solvers", () -> Settings.get().puzzles, () -> Settings.get().puzzles = !Settings.get().puzzles);
        toggle("Sven real boss finder", () -> Settings.get().svenSolver, () -> Settings.get().svenSolver = !Settings.get().svenSolver);
        toggle("Always sprint", () -> Settings.get().alwaysSprint, () -> Settings.get().alwaysSprint = !Settings.get().alwaysSprint);
        toggle("No weather", () -> Settings.get().noWeather, () -> Settings.get().noWeather = !Settings.get().noWeather);
        toggle("Fishing tracker", () -> Settings.get().fishing, () -> Settings.get().fishing = !Settings.get().fishing);
        toggle("Foraging tracker", () -> Settings.get().foraging, () -> Settings.get().foraging = !Settings.get().foraging);
        toggle("Stats overlay", () -> Settings.get().statsDisplay, () -> Settings.get().statsDisplay = !Settings.get().statsDisplay);
        toggle("Sweep overlay", () -> Settings.get().sweepDisplay, () -> Settings.get().sweepDisplay = !Settings.get().sweepDisplay);
        toggle("Chat stacker", () -> Settings.get().chatStack, () -> Settings.get().chatStack = !Settings.get().chatStack);
        action("Armor customizer", () -> Minecraft.getInstance().gui.setScreen(new ArmorScreen(null)));
        toggle("Terminal helper", () -> Settings.get().terminals, () -> Settings.get().terminals = !Settings.get().terminals);
        action("Next secret", SecretRoutes::next);
        action("Previous secret", SecretRoutes::previous);
        action("Start the room's route over", SecretRoutes::restart);
        action("Open recipe menu", () -> { if (Settings.get().recipes) Minecraft.getInstance().gui.setScreen(new RecipeScreen()); });
        action("Add or remove mob under crosshair", MobGlow::addLookedAt);
        action("Open equipment", () -> command("eq"));
        action("Open loadouts", () -> command("loadout"));
        toggle("Cat ears", () -> Settings.get().catEars, () -> Settings.get().catEars = !Settings.get().catEars);
        toggle("Corpse ESP", () -> Settings.get().corpseEsp, () -> Settings.get().corpseEsp = !Settings.get().corpseEsp);
        toggle("Spotify player", () -> Settings.get().music, () -> Settings.get().music = !Settings.get().music);
        toggle("Precision Mining spot", () -> Settings.get().precision, () -> Settings.get().precision = !Settings.get().precision);
        toggle("Lantern radius", () -> Settings.get().orbRadius, () -> Settings.get().orbRadius = !Settings.get().orbRadius);
        toggle("Lock picking helper", () -> Settings.get().chestHelper, () -> Settings.get().chestHelper = !Settings.get().chestHelper);
        action("Music: play or pause", Music::playPause);
        action("Music: next song", Music::next);
        action("Music: previous song", Music::previous);
        action("Music: shuffle", Music::shuffle);
        action("Music: repeat", Music::repeat);
        toggle("Dog ears", () -> Settings.get().dogEars, () -> Settings.get().dogEars = !Settings.get().dogEars);
        toggle("Inventory HUD", () -> Settings.get().invHud, () -> Settings.get().invHud = !Settings.get().invHud);
        toggle("Thigh highs", () -> Settings.get().thighHighs, () -> Settings.get().thighHighs = !Settings.get().thighHighs);
        action("Video: open or close", PictureInPicture::openOrClose);
        action("Video: browse in game", PictureInPicture::browseKey);
        action("Video: browse the web", PictureInPicture::web);
        action("Video: play or pause", PictureInPicture::playPause);
        action("Video: hide or show", PictureInPicture::hideOrShow);
        action("Video: open copied link", PictureInPicture::copied);
        action("Open saved routes", () -> Minecraft.getInstance().gui.setScreen(new RoutesScreen(null)));
        action("Add waypoint here", Waypoints::add);
        action("Restart routes", Waypoints::restart);
        action("All / sequence (this island)", Waypoints::toggleShowAll);
        toggle("Ability popup", () -> s.popup, () -> s.popup = !s.popup);
        toggle("Ability sound", () -> s.sound, () -> s.sound = !s.sound);
        toggle("Storage previews", () -> s.previews, () -> s.previews = !s.previews);
        toggle("Item locking", () -> s.locking, () -> s.locking = !s.locking);
        toggle("Inventory buttons", () -> s.buttons, () -> s.buttons = !s.buttons);
        toggle("Fullbright", () -> s.fullbright, () -> s.fullbright = !s.fullbright);
        toggle("Mining stats", () -> s.statsDisplay, () -> s.statsDisplay = !s.statsDisplay);
        toggle("Ping display", () -> s.pingDisplay, () -> s.pingDisplay = !s.pingDisplay);
        toggle("TPS display", () -> s.tpsDisplay, () -> s.tpsDisplay = !s.tpsDisplay);
        toggle("FPS display", () -> s.fpsDisplay, () -> s.fpsDisplay = !s.fpsDisplay);
        toggle("Looking-at highlight", () -> s.lookOutline, () -> s.lookOutline = !s.lookOutline);
        toggle("Ether warp overlay", () -> s.etherwarp, () -> s.etherwarp = !s.etherwarp);
        toggle("Corpse highlight", () -> s.corpses, () -> s.corpses = !s.corpses);
        toggle("Corpse beam", () -> s.corpseBeam, () -> s.corpseBeam = !s.corpseBeam);
        toggle("Waypoint beam", () -> s.beam, () -> s.beam = !s.beam);
        toggle("Waypoint tracer", () -> s.tracer, () -> s.tracer = !s.tracer);
        toggle("Waypoints through walls", () -> s.throughWalls, () -> s.throughWalls = !s.throughWalls);
        toggle("Party commands", () -> s.party, () -> s.party = !s.party);
        toggle("No cursor reset", () -> s.noCursorReset, () -> s.noCursorReset = !s.noCursorReset);
        toggle("Scrollable tooltips", () -> s.scrollTooltips, () -> s.scrollTooltips = !s.scrollTooltips);
        toggle("Hotbar scroll lock", () -> s.scrollLock, () -> s.scrollLock = !s.scrollLock);
        toggle("Custom crosshair", () -> s.crosshair, () -> s.crosshair = !s.crosshair);
        toggle("Crosshair: In third person (behind)", () -> s.crosshairThirdBack, () -> s.crosshairThirdBack = !s.crosshairThirdBack);
        toggle("Crosshair: In third person (front)", () -> s.crosshairThirdFront, () -> s.crosshairThirdFront = !s.crosshairThirdFront);
        toggle("Crosshair: With the F3 crosshair", () -> s.crosshairDebug, () -> s.crosshairDebug = !s.crosshairDebug);
        toggle("Crosshair: In spectator mode", () -> s.crosshairSpectator, () -> s.crosshairSpectator = !s.crosshairSpectator);
        toggle("Crosshair: With HUD hidden (F1)", () -> s.crosshairHidden, () -> s.crosshairHidden = !s.crosshairHidden);
        toggle("Crosshair: Over menus and chat", () -> s.crosshairMenus, () -> s.crosshairMenus = !s.crosshairMenus);
        toggle("Profit tracker", () -> s.profit, () -> s.profit = !s.profit);
        toggle("Profit tracker: separate gemstones", () -> s.profitSplit, () -> s.profitSplit = !s.profitSplit);
        toggle("Profit idle timer", () -> s.profitIdle, () -> s.profitIdle = !s.profitIdle);
        action("Pause or resume profit timer", Profit::togglePause);
        action("Reset profit tracker", Profit::reset);
        toggle("Collection tracker", () -> s.collections, () -> s.collections = !s.collections);
        toggle("Collection progress bar", () -> s.collectionBar, () -> s.collectionBar = !s.collectionBar);
        toggle("Collection exact numbers", () -> s.collectionNumbers, () -> s.collectionNumbers = !s.collectionNumbers);
        toggle("Collection items per hour", () -> s.collectionHourly, () -> s.collectionHourly = !s.collectionHourly);
        toggle("Commission display", () -> s.commissions, () -> s.commissions = !s.commissions);
        toggle("Commissions as counts", () -> s.commissionFormat == 1, () -> s.commissionFormat = s.commissionFormat == 1 ? 0 : 1);
        toggle("King Talisman tracker", () -> s.kingTracker, () -> s.kingTracker = !s.kingTracker);
        toggle("Powder tracker", () -> s.powder, () -> s.powder = !s.powder);
        toggle("Powder: Mithril", () -> s.powderMithril, () -> s.powderMithril = !s.powderMithril);
        toggle("Powder: Gemstone", () -> s.powderGemstone, () -> s.powderGemstone = !s.powderGemstone);
        toggle("Powder: Glacite", () -> s.powderGlacite, () -> s.powderGlacite = !s.powderGlacite);
        action("Reset powder tracker", Powder::reset);
        toggle("Nucleus run timer", () -> s.splits, () -> s.splits = !s.splits);
        action("Restart nucleus timer", Splits::restart);
        toggle("Treasure chest tracker", () -> s.chestTracker, () -> s.chestTracker = !s.chestTracker);
        toggle("Mining event display", () -> s.events, () -> s.events = !s.events);
        toggle("Mineshaft entrance", () -> s.mineshaftEntrance, () -> s.mineshaftEntrance = !s.mineshaftEntrance);
        toggle("Corpse spots", () -> s.mineshaftCorpses, () -> s.mineshaftCorpses = !s.mineshaftCorpses);
        toggle("Mineshaft route", () -> s.mineshaftRoute, () -> s.mineshaftRoute = !s.mineshaftRoute);
        toggle("Mineshaft announcer", () -> s.mineshaftAnnounce, () -> s.mineshaftAnnounce = !s.mineshaftAnnounce);
        toggle("List mineshaft corpses", () -> s.mineshaftListCorpses,
                () -> s.mineshaftListCorpses = !s.mineshaftListCorpses);
        toggle("Hollows waypoints", () -> s.hollowsWaypoints, () -> s.hollowsWaypoints = !s.hollowsWaypoints);
        toggle("Hollows structure scanner", () -> s.hollowsScanner, () -> s.hollowsScanner = !s.hollowsScanner);
        toggle("Hollows minimap", () -> s.minimap, () -> s.minimap = !s.minimap);
        toggle("Base camp waypoints", () -> s.campWaypoints, () -> s.campWaypoints = !s.campWaypoints);
        toggle("Base camp commissions", () -> s.campCommissions, () -> s.campCommissions = !s.campCommissions);
        toggle("Mute corpse ping", () -> s.mutedGroups.contains(Sounds.CORPSE_PING),
                () -> Sounds.toggleGroup(Sounds.CORPSE_PING));
        toggle("HOTM presets", () -> s.hotmPresets, () -> s.hotmPresets = !s.hotmPresets);
        toggle("Scatha tracker", () -> s.scatha, () -> s.scatha = !s.scatha);
        toggle("Bestiary tracker", () -> s.bestiary, () -> s.bestiary = !s.bestiary);
        toggle("Hide fire on screen", () -> s.noFire, () -> s.noFire = !s.noFire);
        toggle("Hide fire on mobs", () -> s.noEntityFire, () -> s.noEntityFire = !s.noEntityFire);
        toggle("Hide break particles", () -> s.noBreakParticles, () -> s.noBreakParticles = !s.noBreakParticles);
        toggle("Hide explosions", () -> s.noExplosions, () -> s.noExplosions = !s.noExplosions);
        toggle("Hide all particles", () -> s.noParticles, () -> s.noParticles = !s.noParticles);
        toggle("Hide fog", () -> s.noFog, () -> s.noFog = !s.noFog);
        toggle("Hide lightning", () -> s.noLightning, () -> s.noLightning = !s.noLightning);
        toggle("Hide falling blocks", () -> s.noFallingBlocks, () -> s.noFallingBlocks = !s.noFallingBlocks);
        toggle("Hide XP orbs", () -> s.noXpOrbs, () -> s.noXpOrbs = !s.noXpOrbs);
        toggle("Hide dying mobs", () -> s.noDeadEntities, () -> s.noDeadEntities = !s.noDeadEntities);
        toggle("Hide stuck arrows", () -> s.noStuckArrows, () -> s.noStuckArrows = !s.noStuckArrows);
        toggle("Hide nausea", () -> s.noNausea, () -> s.noNausea = !s.noNausea);
        toggle("Hide screen overlays", () -> s.noOverlays, () -> s.noOverlays = !s.noOverlays);
        toggle("Hide boss bar", () -> s.noBossBar, () -> s.noBossBar = !s.noBossBar);
        toggle("Hide armor bar", () -> s.noArmorBar, () -> s.noArmorBar = !s.noArmorBar);
        toggle("Hide food bar", () -> s.noFoodBar, () -> s.noFoodBar = !s.noFoodBar);
        toggle("Hide potion effects", () -> s.noEffects, () -> s.noEffects = !s.noEffects);
        toggle("Hide held item name", () -> s.noItemName, () -> s.noItemName = !s.noItemName);

        action("Hide armor (next mode)", Players::cycleArmor);
        toggle("Only hide helmets", () -> s.helmetOnly, () -> s.helmetOnly = !s.helmetOnly);

        ClientTickEvents.END_CLIENT_TICK.register(Hotkeys::tick);
    }

    private static void command(String command) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.connection.sendCommand(command);
    }

    private static void action(String name, Runnable run) {
        features.add(new Feature(name, null, run));
    }

    private static void toggle(String name, BooleanSupplier on, Runnable flip) {
        features.add(new Feature(name, on, flip));
    }

    private static void tick(Minecraft client) {
        for (Feature feature : features) {
            Integer key = Settings.get().hotkeys.get(feature.name());
            if (key == null) continue;
            if (!InputConstants.isKeyDown(client.getWindow(), key)) {
                held.remove(feature.name());
                continue;
            }
            // Act once per press, and never while a menu or chat is open
            if (!held.add(feature.name())) continue;
            if (client.player == null || client.gui.screen() != null || !enabled(feature.name())) continue;

            feature.run().run();
            Settings.save();
            if (feature.on() != null) {
                client.player.sendSystemMessage(Component.literal("[BluesSkyblockClues] " + feature.name() + ": "
                        + (feature.on().getAsBoolean() ? "ON" : "OFF")).withStyle(ChatFormatting.AQUA));
            }
        }
    }
}
