package bluesskyblockclues.client;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

public class Settings {
    public boolean popup = true;
    public boolean sound = true;
    public boolean previews = true;
    public boolean buttons = true;
    public boolean locking = true;
    public boolean beam = true;
    public boolean tracer = false;
    public boolean throughWalls = true;
    public int style = 2; // 0 outline, 1 filled, 2 both
    public int waypointColor = 0x55FF55;
    public int etherColor = 0x55FFFF;
    public int corpseColor = 0xFF55FF;
    public int accentColor = 0x8B87D9;
    public int panelColor = 0x17161C;
    public int textColor = 0xE0E0E0;
    public boolean statsDisplay = true;
    public boolean pingDisplay = true;
    public boolean lookOutline = true;
    public int lookStyle = 2;
    public int lookColor = 0x8B87D9;
    public boolean tpsDisplay = true;
    public boolean fpsDisplay = true;
    public java.util.Map<String, int[]> hud = new java.util.HashMap<>();
    // Size of each HUD element in percent, where it isn't 100
    public java.util.Map<String, Integer> hudScale = new java.util.HashMap<>();
    public boolean noCursorReset = true;
    public boolean scrollTooltips = true;
    public boolean scrollLock = false;
    public boolean noFire;
    public boolean noEntityFire;
    public boolean noBreakParticles;
    public boolean noExplosions;
    public boolean noFog;
    public boolean noWeather;
    public boolean fishing = true;
    public boolean fishingBobber = true;
    public boolean fishingRareAlert = true;
    public boolean fishingParty;
    public boolean fishingCap = true;
    public int fishingCapAt = 10;
    public boolean fishingOld = true;
    public int fishingOldMinutes = 5;
    public boolean airWarning = true;
    public boolean foraging = true;
    public boolean sweepDisplay = true;
    public boolean statsPerIsland;
    public java.util.Map<String, Set<String>> statsHidden = new java.util.HashMap<>();
    public boolean trackerTime = true;
    public boolean trackerIdle = true;
    public int trackerIdleMinutes = 3;
    public boolean chatStack = true;
    // The armor customizer's outfit: helmet, chestplate, leggings, boots, held item
    public String[] outfitItems = new String[5];
    public Integer[] outfitDyes = new Integer[5];
    public int[] outfitGlint = new int[5];
    public int[] outfitMaterials = new int[5];
    public String[] outfitTrims = new String[5];
    public String[] outfitTrimColors = new String[5];
    public String heldName = "";
    public boolean wearOutfit;
    // Custom looks, by the SkyBlock item's uuid, or "slot:0" to "slot:4" for things without one
    public java.util.Map<String, Look> itemLooks = new java.util.HashMap<>();

    public static class Look {
        public String item;
        public int material;
        public Integer dye;
        // A color variant of a swappable skin, like GLACIAL_DIVAN_ROSE
        public String variant;
        public int glint;
        public String trim;
        public String trimColor;
        public String name = "";
    }
    public java.util.List<CommandBinds.Bind> commandBinds = new java.util.ArrayList<>();
    public boolean noBossBar;
    public boolean noArmorBar;
    public boolean noFoodBar;
    public boolean noEffects;
    public boolean noItemName;
    public boolean noDeadEntities;
    public boolean noLightning;
    public boolean noFallingBlocks;
    public boolean noXpOrbs;
    public boolean noNausea;
    public boolean noOverlays;
    public boolean noStuckArrows;
    public java.util.Map<String, Integer> hotkeys = new java.util.HashMap<>();
    public Set<String> disabledHotkeys = new HashSet<>();
    public boolean noParticles;
    public int entityRange = 0; // blocks, 0 means no limit
    public Performance.Video savedVideo;
    public int hideArmor = 0; // off, just me, other players, everyone
    public boolean helmetOnly;
    public int playerSize = 100; // percent
    public boolean tabsRight;
    public java.util.Map<String, Colors.Look> looks = new java.util.HashMap<>();
    public boolean crosshair;
    public int crosshairStyle = 0;
    public int crosshairSize = 8;
    public int crosshairGap = 4;
    public int crosshairThickness = 2;
    public boolean crosshairDot;
    public boolean crosshairOutline = true;
    public boolean crosshairThirdBack;
    public boolean crosshairThirdFront;
    public boolean crosshairDebug;
    public boolean crosshairSpectator;
    public boolean crosshairHidden;
    public boolean crosshairMenus;
    public int[] crosshairPixels;
    public int crosshairPixelSize = 2;
    public boolean profit = true;
    public boolean profitSplit;
    public boolean itemTracker;
    public int itemLines = 10;
    public boolean itemMenus;
    public boolean profitTimer = true;
    public boolean profitIdle;
    public int profitIdleMinutes = 5;
    public int profitIdleEnd; // stop the timer, start over
    public int profitPrices; // instant sell, sell offer, NPC
    public int profitLines = 8;
    public boolean collections = true;
    public boolean collectionBar = true;
    public int collectionGoal; // whole collection, next tier
    public java.util.List<String> trackedCollections = new java.util.ArrayList<>();
    public boolean collectionNumbers = true;
    public boolean collectionHourly;
    public boolean commissions = true;
    public boolean commissionHelp = true;
    public boolean hideEventCommissions;
    public int commissionFormat; // percent, count
    public boolean kingTracker = true;
    public boolean kingEverywhere;
    public java.util.List<String> kingsVisited = new java.util.ArrayList<>();
    public boolean powder = true;
    public boolean powderMithril = true;
    public boolean powderGemstone = true;
    public boolean powderGlacite = true;
    public boolean powderNumbers = true;
    public boolean powderHourly = true;
    public boolean powderBar = true;
    public boolean powderCorpses = true;
    public int goalMithril;
    public int goalGemstone;
    public int goalGlacite;
    public boolean chestTracker = true;
    public boolean chestHighlight = true;
    public boolean chestTracer;
    public boolean events = true;
    public boolean eventsEverywhere;
    public boolean forgeReminder = true;
    public boolean forgePopup = true;
    public boolean forgeSound = true;
    public boolean drillFuel = true;
    public boolean drillFuelWarn = true;
    public int drillWarnPercent = 10;
    public boolean mayor = true;
    public boolean pet = true;
    public boolean petReminder = true;
    // The pet you have out, from the last message about it
    public String petOut = "";
    public boolean bazaar = true;
    public boolean mayorPerks = true;
    public boolean slayerProfit = true;
    public boolean foragingProfit = true;
    public boolean fishingProfit = true;
    public boolean gardenProfit = true;
    public boolean gardenPestPlots = true;
    // Fishing (ported from Feesh)
    public boolean fishSounds = true, fishRareAlert = true, fishRareDropAlert = true, fishAnyReindrake = true, fishSpiritMask = true;
    public boolean fishPetMax = true, fishHotspot = true, fishWormhole = true, fishBaitSack = true, fishNoArmor = false;
    public boolean fishLootshareAlert = true, fishChum = true, fishGoldenFish = true, fishBottle = true, fishSalt = true;
    public boolean fishWorm = true, fishFestival = true, fishDayNight = false, fishTrophyDiscovered = true, fishOutOfAir = true;
    public boolean fishWrongTool = true, fishPartyCommands = true, fishCompact = false, fishShareCreatures = false;
    public boolean fishShareAllChat = false, fishDeathMessage = true, fishShareDrops = false, fishShareHotspot = true;
    public boolean fishShareTrophy = false, fishHideLootshare = false, fishScTracker = true, fishNearby = true, fishBait = true;
    public boolean fishScHp = true, fishBottleProgress = true, fishRecombFlag = true, fishRodParts = true, fishTrashBooks = false;
    public boolean fishHookTimer = true;
    // 0: Hypixel's countdown until you reel in; 1: time since you cast
    public int fishHookMode = 0;
    public boolean fishHideHooks = false, fishHighlightRare = true, fishHidePlayersNearBobber = false, fishHideTadgang = false;
    public String fishTrashBookNames = "Angler, Caster, Frail, Spiked Hook, Magnet, Blessing, Corruption";
    public java.util.Set<String> fishHideTrophy = new java.util.HashSet<>();
    public java.util.Set<String> fishHideFrog = new java.util.HashSet<>();
    public java.util.Map<String, Integer> fishBests = new java.util.LinkedHashMap<>();
    public boolean gardenPlotMenu = true;
    public boolean gardenShopping = true;
    public boolean bazaarSound = true;
    public boolean fetchur = true;
    public boolean puzzler = true;
    public boolean skyMall = true;
    public String skyMallBuff = "";
    public long skyMallAt;
    public boolean pristine = true;
    public boolean mobGlow = true;
    public boolean slayer = true;
    public boolean slayerChat = true;
    public boolean slayerOutline = true;
    public boolean dungeonMap = true;
    public boolean dungeonMapBackground = true;
    public boolean recipes = true;
    public java.util.List<String> recipeFavorites = new java.util.ArrayList<>();
    public boolean revBoom = true;
    public boolean spiderEggs = true;
    public boolean beaconWarn = true;
    public boolean beaconHighlight = true;
    public boolean beaconTracer = false;
    public boolean skullWarn = true;
    public boolean skullHighlight = true;
    public boolean blaze = true;
    public boolean blazeWarn = true;
    public boolean pillarWarn = true;
    public int pillarSeconds = 5;
    public boolean doorWither = true;
    public boolean doorBlood = true;
    // Boxes around wither and blood keys, through walls
    public boolean keyEsp = true;
    // What a dungeon or Kuudra reward chest's loot is worth, against what it costs to open
    public boolean chestProfit = true;
    // Other players near you aren't drawn (never in dungeons). 0 blocks means everywhere
    public boolean hidePlayers;
    public int hidePlayersRange = 8;
    public boolean filterAbility;
    public boolean filterSpam;
    public boolean filterBoss;
    public boolean filterLobby;
    // A marker where someone posts coordinates in chat
    public boolean chatWaypoints = true;
    public boolean dungeonScore = true;
    public boolean scoreAlert = true;
    // Paul's +10 score perk, when he's mayor or minister
    public boolean scorePaul;
    public boolean partyFinderStats = true;
    public boolean bossSplits = true;
    public boolean devices = true;
    public boolean m7Dragons = true;
    public boolean m7Relics = true;
    public boolean kuudraSupplies = true;
    public boolean kuudraPres = true;
    public boolean kuudraHp = true;
    public boolean bossHp = true;
    public boolean dps;
    public boolean cooldowns = true;
    public boolean buffs = true;
    public boolean expSolvers = true;
    public boolean harpSolver = true;
    public boolean gardenVisitors = true;
    public boolean gardenHud = true;
    public boolean pestOutline = true;
    public boolean riftWarn = true;
    public boolean carnival = true;
    public boolean bazaarUndercut = true;
    public boolean diana = true;
    public boolean hoppity = true;
    public boolean fossils = true;
    public boolean mirrorverse = true;
    public boolean reforgeHelper = true;
    public boolean museumHelper = true;
    public boolean minionHelper = true;
    public boolean lividFinder = true;
    // Stop clicks on the wrong slot in terminals and the wrong button or arrow on devices (shift or sneak to override)
    public boolean terminalsBlockWrong = true;
    public boolean devicesBlockWrong = true;
    // Museum entries seen in your Museum's pages
    public java.util.Set<String> museumDonated = new java.util.HashSet<>();
    // What each of your bazaar orders was placed at, per coin, by "type|item"
    public java.util.Map<String, Double> bazaarPrices = new java.util.HashMap<>();
    // Only the closest closed door, the one you're on your way to
    public boolean doorCurrentOnly = true;
    // Boxes on the Watcher's blood mobs as they fly out, and once they land
    public boolean bloodCamp = true;
    public boolean secretRoutes = true;
    public boolean allSecrets = false;
    public boolean secretThroughWalls = true;
    public int secretRouteFile = 0;
    public boolean puzzles = true;
    public boolean tightOutlines = true;
    public boolean svenSolver = true;
    // Mining text that only shows on mining islands
    public Set<String> miningOnly = new HashSet<>(java.util.List.of("profit", "powder", "collections",
            "commissions", "drill", "pristine", "skymall", "fetchur"));
    public boolean starredMobs = true;
    public boolean puzzleWater = true;
    public boolean puzzleWaterFast = false;
    public boolean puzzleBoulder = true;
    public boolean puzzleBoulderAll = false;
    public boolean puzzleIceFill = true;
    public boolean puzzleIceFillHard = false;
    public boolean puzzleIcePath = true;
    public boolean puzzleBeams = true;
    public boolean puzzleBlaze = true;
    public boolean puzzleWeirdos = true;
    public boolean puzzleQuiz = true;
    public boolean puzzleTpMaze = true;
    public boolean puzzleTicTacToe = true;
    public boolean terminals = true;
    // Covers everything in a terminal except what you need to click
    public boolean terminalsOnlyNeeded = true;
    // A big NEXT when a dungeon room's secrets are all found
    public boolean roomDoneNext = true;
    public boolean alwaysSprint;
    // The Room / secret text for secret routes
    public boolean secretsHud = true;
    // The map with teammates' heads in place of Hypixel's Spirit Leap menu
    public boolean leapMenu = true;
    public boolean bloodTimer = true;
    public boolean mimicAlert = true;
    public boolean mimicParty = false;
    public boolean trappedChests = true;
    public java.util.List<String> mobGlowNames = new java.util.ArrayList<>();
    public int pristineProcs;
    public long pristineStart;
    public java.util.Map<String, Integer> pristineGems = new java.util.TreeMap<>();
    public java.util.List<String> bazaarOrders = new java.util.ArrayList<>();
    // When each forge slot finishes (milliseconds since 1970) and what's in it, kept between sessions
    public java.util.Map<String, Long> forgeEnds = new java.util.HashMap<>();
    public java.util.Map<String, String> forgeNames = new java.util.HashMap<>();
    public boolean itemSearch = true;
    public boolean mineshaftEntrance = true;
    public boolean mineshaftCorpses = true;
    public boolean mineshaftRoute = true;
    public boolean mineshaftVeins = false;
    // Perk levels last seen in the HOTM menu, for counting the powder you've spent
    public java.util.Map<String, Integer> hotmLevels = new java.util.HashMap<>();
    public boolean goalCountsSpent = false;
    // The powder you were last seen holding, so a goal counts it before the game shows it again
    public java.util.Map<String, Long> powderHeld = new java.util.HashMap<>();
    public boolean hotmPowderTooltip = true;
    public boolean priceTooltips = true;
    public boolean priceNpc = true;
    public boolean priceBazaar = true;
    public boolean priceLowest = true;
    public boolean priceAverage = true;
    public boolean priceValue = true;
    public boolean mineshaftAnnounce = false;
    public boolean mineshaftListCorpses = false;
    public boolean hollowsWaypoints = true;
    public boolean minimap = true;
    public int mapSize = 150;
    public boolean campWaypoints = true;
    public boolean campCommissions = true;
    public boolean campLine = true;
    public java.util.List<String> mutedGroups = new java.util.ArrayList<>();
    public java.util.List<String> mutedSounds = new java.util.ArrayList<>();
    public boolean hotmPresets = true;
    public java.util.List<Hotm.Preset> hotmSaved = new java.util.ArrayList<>();
    // Keys for picking a set in the wardrobe, equipment and loadouts menus: 1 to 9, 0, - and =
    public boolean catEars = false;
    public int catEarSize = 100;
    public boolean dogEars = false;
    public int dogEarSize = 100;
    public boolean thighHighs = false;
    public int thighHighSize = 75;
    public boolean corpseEsp = false;
    public boolean corpseEspLine = true;
    public boolean music = false;
    public boolean invHud = false;
    public boolean invHudBorder = true;
    public boolean invHudHotbar = false;
    public boolean pipInGame = true;
    public int pipQuality = 2;
    public boolean pipSmooth = false;
    public int pipSize = 1;
    public int pipCorner = 1;
    public String pipLast = "https://www.youtube.com/";
    public boolean orbRadius = false;
    public boolean precision = false;
    public boolean chestHelper = false;
    public boolean gearKeys = true;
    public boolean gearKeepOn = true;
    public int[] gearBinds = {49, 50, 51, 52, 53, 54, 55, 56, 57, 48, 45, 61};
    public boolean scatha = true;
    public boolean scathaTimer = true;
    public boolean scathaTimerOnKill;
    public boolean scathaSound = true;
    public int scathaKills;
    public int wormKills;
    public int scathaSincePet;
    public int scathaPets;
    public int scathaMagicFind;
    public int scathaTry;
    public boolean bestiary = true;
    public java.util.List<String> trackedBestiary = new java.util.ArrayList<>();
    public java.util.Map<String, Bestiary.Mob> bestiaryProgress = new java.util.LinkedHashMap<>();
    public boolean hollowsScanner;
    public boolean autoUpdate = true;
    public boolean splits = true;
    public boolean compassSolver = true;
    public boolean commissionBar = true;
    public boolean splitList = true;
    public int splitStart; // last run ends, first crystal
    public int splitEnd; // loot claimed, last crystal placed
    public long splitBest;
    public java.util.Map<String, Long> splitBestTimes = new java.util.LinkedHashMap<>();
    public java.util.Map<String, Boolean> menuSections = new java.util.HashMap<>();
    public String menuTitle = "BluesSkyblockClues";
    public int menuWidth = 330;
    public int menuHeight = 340;
    public int menuRow = 19;
    public int menuCorner = 4;
    public int menuOpacity = 96;
    public boolean menuShadow = true;
    public boolean menuBorder = true;
    public boolean menuBlur = true;
    public boolean menuHeadings = true;
    public int menuX;
    public int menuY;
    public HandModelConfig hand = new HandModelConfig();
    public boolean fullbright = false;
    public boolean etherwarp = true;
    public boolean corpses = true;
    public boolean corpseBeam = true;
    public boolean party = false;
    public boolean partyWarp = true;
    public boolean partyAllInvite = true;
    public boolean partyTransfer = false;
    public boolean partyCoords = true;
    public int radius = 3;
    public Set<Integer> lockedSlots = new HashSet<>();
    public Set<String> protectedItems = new HashSet<>();

    private static Settings instance;

    public static Settings get() {
        if (instance == null) {
            try {
                if (Files.exists(file())) {
                    instance = new Gson().fromJson(Files.readString(file()), Settings.class);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            if (instance == null) instance = new Settings();
            // The menu's title still saying the old name
            if (instance.menuTitle == null || instance.menuTitle.equals("blue" + "miningclues")
                    || instance.menuTitle.equals("One" + "ForAll")) instance.menuTitle = "BluesSkyblockClues";
        }
        return instance;
    }

    public static void save() {
        try {
            Files.writeString(file(), new Gson().toJson(get()));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues-settings.json");
    }
}
