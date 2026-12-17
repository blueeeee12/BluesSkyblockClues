package bluesskyblockclues.client;

import net.minecraft.util.Mth;

// The color, opacity and rainbow setting for everything that gets drawn
public class Colors {
    public static class Look {
        Integer rgb;
        int opacity = -1;
        boolean rainbow;
    }

    private static Look look(String id) {
        return Settings.get().looks.computeIfAbsent(id, key -> new Look());
    }

    // Menu colors and the popup can't fade or cycle
    public static boolean fancy(String id) {
        return !id.startsWith("menu") && !id.equals("accent") && !id.equals("panel") && !id.equals("text")
                && !id.equals("popup");
    }

    private static int fallback(String id, Settings s) {
        return switch (id) {
            case "waypoint", "beam", "tracer" -> s.waypointColor;
            case "ether" -> s.etherColor;
            case "corpse", "corpseBeam" -> s.corpseColor;
            case "look" -> s.lookColor;
            case "accent" -> s.accentColor;
            case "panel" -> s.panelColor;
            case "splits" -> 0x99E6FF;
            case "commissionBar" -> 0x8B87D9;
            case "menuSide" -> 0x0E0D12;
            case "menuSection" -> 0x2A2834;
            case "menuRow" -> 0xFFFFFF;
            case "menuOff" -> 0x3A3944;
            case "menuKnob" -> 0xFFFFFF;
            case "menuBox" -> 0x15141A;
            case "menuBorder" -> s.accentColor;
            case "etherBlocked", "lock" -> 0xFF3333;
            case "protect", "popup" -> 0xFFAA00;
            case "crosshair" -> 0xFFFFFF;
            case "catEarOuter" -> 0x3A2A22;
            case "catEarInner" -> 0xFF9EC4;
            case "precision" -> 0x55FFFF;
            case "precisionHit" -> 0x55FF55;
            case "chestSpot" -> 0xFFFF55;
            case "orb" -> 0x55AAFF;
            case "music" -> 0x1ED760;
            case "invhud" -> 0x101018;
            case "invhudBorder" -> s.accentColor;
            case "dogEarOuter" -> 0x8B5A2B;
            case "dogEarInner" -> 0xD9A066;
            case "sockMain" -> 0x1C1A1F;
            case "sockRing1", "sockRing2", "sockRing3" -> 0xF4F4F4;
            case "profit" -> 0xFFD966;
            case "powderMithril" -> 0x55FF99;
            case "powderGemstone" -> 0xFF77DD;
            case "powderGlacite" -> 0x77DDFF;
            case "powderDone" -> 0x55FF55;
            case "chestNext" -> 0x55FF55;
            case "chest" -> 0xFFAA33;
            case "events" -> 0xC9A7FF;
            case "mobglow" -> 0xFFD700;
            case "slayerboss" -> 0xFF4040;
            case "alert" -> 0xFF5555;
            case "egg" -> 0xFFAA00;
            case "skull" -> 0xFF55FF;
            case "beacon" -> 0x55FFFF;
            case "pillar" -> 0xFF8800;
            case "doorWither" -> 0x111111;
            case "doorBlood" -> 0xFF2222;
            case "secretChest" -> 0xFFAA00;
            case "puzzle", "terminal" -> 0x55FF55;
            case "secretLever" -> 0xE8E800;
            case "secretEssence" -> 0xAA55FF;
            case "starred" -> 0xFF8800;
            case "bloodMob" -> 0xFF3355;
            case "svenTarget" -> 0x55FF55;
            case "puzzleNext" -> 0xFFAA00;
            case "puzzleWrong" -> 0xFF5555;
            case "secretItem" -> 0x55FFFF;
            case "secretBat" -> 0xFF55FF;
            case "secretExit" -> 0x55FF55;
            case "routeLine" -> 0xFFFFFF;
            case "routeEther" -> 0x7777FF;
            case "routeMine" -> 0xFF5555;
            case "routeInteract" -> 0xFFFF55;
            case "routeTnt" -> 0xFF0000;
            case "search" -> 0x55FFFF;
            case "scatha" -> 0xFF8855;
            case "fishing" -> 0x55FFFF;
            case "foraging" -> 0x88DD55;
            case "sweep" -> 0x88DD55;
            case "entrance" -> 0xFFFF55;
            case "corpseSpot" -> 0xDDDDFF;
            case "camp" -> 0xFFAA55;
            case "commissionSpot" -> 0x55FFAA;
            case "king" -> 0xFFC857;
            case "commissions" -> 0x7FD7FF;
            case "bar" -> 0x8B87D9;
            case "barDone" -> 0x55FF55;
            default -> s.textColor;
        };
    }

    // The color picked, ignoring rainbow
    public static int picked(String id) {
        Look look = look(id);
        return look.rgb != null ? look.rgb : fallback(id, Settings.get());
    }

    public static int rgb(String id) {
        if (!rainbow(id)) return picked(id) & 0xFFFFFF;
        return Mth.hsvToRgb(System.currentTimeMillis() % 4000 / 4000f, 1, 1) & 0xFFFFFF;
    }

    public static int opacity(String id) {
        int opacity = look(id).opacity;
        if (opacity >= 0) return opacity;
        if (id.equals("invhud")) return 65;
        return id.equals("beam") || id.equals("corpseBeam") ? 38 : 100;
    }

    public static int argb(String id) {
        return opacity(id) * 255 / 100 << 24 | rgb(id);
    }

    public static boolean rainbow(String id) {
        return look(id).rainbow;
    }

    public static void setRainbow(String id, boolean on) {
        look(id).rainbow = on;
    }

    public static void setOpacity(String id, int percent) {
        look(id).opacity = percent;
    }

    public static void set(String id, int rgb) {
        Settings s = Settings.get();
        look(id).rainbow = false;
        // The older colors keep their own fields
        switch (id) {
            case "waypoint" -> s.waypointColor = rgb;
            case "ether" -> s.etherColor = rgb;
            case "corpse" -> s.corpseColor = rgb;
            case "look" -> s.lookColor = rgb;
            case "accent" -> s.accentColor = rgb;
            case "panel" -> s.panelColor = rgb;
            case "text" -> s.textColor = rgb;
            default -> look(id).rgb = rgb;
        }
    }

    public static void reset(String id) {
        Settings defaults = new Settings();
        if (id.equals("waypoint") || id.equals("ether") || id.equals("corpse") || id.equals("look")
                || id.equals("accent") || id.equals("panel") || id.equals("text")) {
            set(id, fallback(id, defaults));
        }
        Settings.get().looks.remove(id);
    }
}
