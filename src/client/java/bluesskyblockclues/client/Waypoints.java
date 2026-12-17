// Ordered route idea adapted from Skyblocker's waypoints (LGPL-3.0)
// https://github.com/SkyblockerMod/Skyblocker
package bluesskyblockclues.client;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class Waypoints {
    public record Point(int x, int y, int z) {}

    public static class Route {
        public String name = "Route";
        public String island = "";
        public boolean show = true;
        // Every point at once, instead of one after another
        public boolean showAll = false;
        public List<Point> points = new ArrayList<>();
        transient int current = 0;
    }

    public static final List<Route> routes = new ArrayList<>();
    // The route that add, remove and copy work on
    public static int selected = 0;
    private static String lastArea = "";

    public static void init() {
        load();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;
            // Start every route over after changing islands
            if (!Stats.area().equals(lastArea)) {
                lastArea = Stats.area();
                routes.forEach(route -> route.current = 0);
            }

            // Move to the next waypoint when close enough
            double radius = Settings.get().radius;
            for (Route route : routes) {
                if (!visible(route)) continue;
                Point p = route.points.get(route.current % route.points.size());
                if (client.player.position().distanceToSqr(p.x() + 0.5, p.y() + 1, p.z() + 0.5) <= radius * radius) {
                    route.current = (route.current + 1) % route.points.size();
                }
            }
        });

        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                ClientCommands.literal("wp")
                        .then(ClientCommands.literal("add").executes(c -> { add(); return 1; }))
                        .then(ClientCommands.literal("remove").executes(c -> { removeLast(); return 1; }))
                        .then(ClientCommands.literal("skip").executes(c -> { MineRoute.skip(); return 1; }))
                        .then(ClientCommands.literal("restart").executes(c -> { restart(); return 1; }))
                        .then(ClientCommands.literal("clear").executes(c -> { clear(); return 1; }))));
    }

    private static boolean visible(Route route) {
        return route.show && !route.points.isEmpty() && route.island.equals(Stats.area()) && rightShaft(route);
    }

    private static final java.util.regex.Pattern SHAFT = java.util.regex.Pattern.compile(
            "(?<![A-Z])([A-Z]{4}_[A-Z0-9]|CRYSTAL)(?![A-Z0-9])");

    // A mineshaft route with a shaft code in its name, like TOPA_1, only shows in that kind of shaft
    private static boolean rightShaft(Route route) {
        if (!route.island.equals("Mineshaft")) return true;
        var code = SHAFT.matcher(route.name);
        if (!code.find()) return true;
        String shaft = Mineshaft.shaft();
        if (shaft == null) return false;
        return code.group(1).equals("CRYSTAL") ? shaft.endsWith("_C") : shaft.equals(code.group(1));
    }

    // Whether one of your own routes is already showing in this mineshaft
    static boolean hasShaftRoute() {
        return routes.stream().anyMatch(route -> route.island.equals("Mineshaft") && visible(route));
    }

    private static void draw() {
        Minecraft mc = Minecraft.getInstance();
        Settings s = Settings.get();
        if (mc.player == null) return;

        for (Route route : routes) {
            if (!visible(route)) continue;
            int next = route.current % route.points.size();
            for (int i = 0; i < route.points.size(); i++) {
                if (!route.showAll && i != next) continue;
                Point p = route.points.get(i);
                Draw.box(new AABB(new BlockPos(p.x(), p.y(), p.z())), Colors.argb("waypoint"), s.throughWalls);
                if (s.beam) Draw.beam(p.x() + 0.5, p.y() + 1, p.z() + 0.5, Colors.argb("beam"), s.throughWalls);

                // The tracer only points at the next one
                if (s.tracer && i == next) {
                    // Start from the camera, not the player, so crouching can't make it trail
                    Camera camera = mc.gameRenderer.mainCamera();
                    var look = camera.forwardVector();
                    Vec3 start = camera.position().add(look.x(), look.y(), look.z());
                    Vec3 end = new Vec3(p.x() + 0.5, p.y() + 0.5, p.z() + 0.5);
                    Gizmos.line(start, end, Colors.argb("tracer"), 2.0f).setAlwaysOnTop();
                }
            }
        }
    }

    public static void rename(Route route, String name) {
        if (route == null || name.isBlank()) return;
        route.name = name.trim();
        save();
    }

    // Switches every route on this island between all points and one at a time
    public static void toggleShowAll() {
        List<Route> here = routes.stream().filter(r -> r.island.equals(Stats.area())).toList();
        boolean all = here.stream().anyMatch(r -> !r.showAll);
        here.forEach(r -> r.showAll = all);
        save();
        say(all ? "Showing all waypoints" : "Showing waypoints in sequence");
    }

    public static Route selectedRoute() {
        return selected >= 0 && selected < routes.size() ? routes.get(selected) : null;
    }

    public static void create(String name) {
        Route route = new Route();
        route.name = name.isBlank() ? "Route " + (routes.size() + 1) : name.trim();
        route.island = Stats.area();
        routes.add(route);
        selected = routes.size() - 1;
        save();
    }

    public static void delete(Route route) {
        routes.remove(route);
        selected = 0;
        save();
    }

    // Adds the block you are standing on to the selected route
    public static void add() {
        if (selectedRoute() == null) create("");
        Route route = selectedRoute();
        if (!route.island.equals(Stats.area())) {
            say(route.name + " is for " + islandName(route) + ", not this island");
            return;
        }
        BlockPos pos = Minecraft.getInstance().player.blockPosition().below();
        route.points.add(new Point(pos.getX(), pos.getY(), pos.getZ()));
        save();
        say("Added waypoint " + route.points.size() + " to " + route.name);
    }

    public static void removeLast() {
        Route route = selectedRoute();
        if (route == null || route.points.isEmpty()) return;
        route.points.remove(route.points.size() - 1);
        route.current = 0;
        save();
        say("Removed the last waypoint from " + route.name);
    }

    public static void clear() {
        Route route = selectedRoute();
        if (route == null) return;
        route.points.clear();
        route.current = 0;
        save();
        say("Cleared " + route.name);
    }

    public static void restart() {
        routes.forEach(route -> route.current = 0);
    }

    public static void moveHere() {
        Route route = selectedRoute();
        if (route == null) return;
        route.island = Stats.area();
        save();
        say(route.name + " is now for " + islandName(route));
    }

    public static String islandName(Route route) {
        return route.island.isEmpty() ? "no island" : route.island;
    }

    // Moves a point to another place in its route. The one you were heading for stays the same
    public static void move(Route route, int from, int to) {
        int size = route.points.size();
        if (from < 0 || from >= size || to < 0 || to >= size || from == to) return;
        int next = route.current % size;
        route.points.add(to, route.points.remove(from));
        if (next == from) next = to;
        else if (from < next && to >= next) next--;
        else if (from > next && to <= next) next++;
        route.current = next;
        save();
    }

    public static void copyWaypointer() {
        Route route = selectedRoute();
        if (route == null || route.points.isEmpty()) {
            say("Pick a route with waypoints in it first");
            return;
        }
        try {
            Minecraft.getInstance().keyboardHandler.setClipboard(WaypointerCodes.write(route));
            say("Copied " + route.name + " as a Waypointer code");
        } catch (RuntimeException e) {
            e.printStackTrace();
            say("Couldn't make a Waypointer code for " + route.name);
        }
    }

    public static void copy() {
        Route route = selectedRoute();
        if (route == null) return;
        Minecraft.getInstance().keyboardHandler.setClipboard(new Gson().toJson(route.points));
        say("Copied " + route.name);
    }

    public static void paste(String name) {
        String clipboard = Minecraft.getInstance().keyboardHandler.getClipboard();
        if (clipboard == null || clipboard.isBlank()) {
            say("The clipboard is empty. Copy a waypoint export first");
            return;
        }
        if (WaypointerCodes.isCode(clipboard)) {
            pasteWaypointer(clipboard, name);
            return;
        }
        WaypointerCodes.Imported imported;
        try {
            imported = WaypointerCodes.readAny(clipboard, Stats.area());
        } catch (RuntimeException e) {
            System.out.println("[BluesSkyblockClues] Waypoint import failed: " + e.getMessage());
            say("Couldn't read the clipboard as waypoints. It takes exports from Skytils, Skyblocker, SkyHanni, "
                    + "Coleweight, Soopy, Firmament, Odin and Waypointer. Make sure you copied all of it");
            return;
        }
        add(imported.routes(), name, imported.from());
    }

    private static void pasteWaypointer(String code, String name) {
        try {
            add(WaypointerCodes.read(code, Stats.area()), name, "Waypointer");
        } catch (RuntimeException e) {
            e.printStackTrace();
            say("Couldn't read that Waypointer code. Make sure you copied all of it");
        }
    }

    private static void add(List<Route> imported, String name, String from) {
        if (imported.isEmpty()) {
            say("That export has no waypoints in it");
            return;
        }
        // A typed name replaces the export's own
        if (!name.isBlank() && imported.size() == 1) imported.get(0).name = name.trim();
        selected = routes.size();
        routes.addAll(imported);
        save();
        int points = imported.stream().mapToInt(r -> r.points.size()).sum();
        say("Imported " + (imported.size() == 1 ? imported.get(0).name : imported.size() + " routes")
                + " with " + points + " waypoints from " + from);
    }

    private static Path file(String name) {
        return FabricLoader.getInstance().getConfigDir().resolve(name);
    }

    private static void load() {
        try {
            Path saved = file("bluesskyblockclues-routes.json");
            Path old = file("bluesskyblockclues-route.json");
            if (Files.exists(saved)) {
                routes.addAll(Arrays.asList(new Gson().fromJson(Files.readString(saved), Route[].class)));
            } else if (Files.exists(old)) {
                // Keep the single route from the earlier version
                Route route = new Route();
                route.name = "Route 1";
                route.points = new ArrayList<>(Arrays.asList(
                        new Gson().fromJson(Files.readString(old), Point[].class)));
                routes.add(route);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void save() {
        try {
            Files.writeString(file("bluesskyblockclues-routes.json"), new Gson().toJson(routes));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void say(String text) {
        Minecraft.getInstance().player.sendSystemMessage(
                Component.literal("[BluesSkyblockClues] " + text).withStyle(ChatFormatting.AQUA));
    }
}
