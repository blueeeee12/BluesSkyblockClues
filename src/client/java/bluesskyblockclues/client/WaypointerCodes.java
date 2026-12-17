package bluesskyblockclues.client;

import bluesskyblockclues.client.waypointer.codec.RouteLibraryMetadata;
import bluesskyblockclues.client.waypointer.codec.V11Codec;
import bluesskyblockclues.client.waypointer.codec.WaypointCodec;
import bluesskyblockclues.client.waypointer.codec.WaypointImporter;
import bluesskyblockclues.client.waypointer.core.Waypoint;
import bluesskyblockclues.client.waypointer.core.WaypointGroup;
import bluesskyblockclues.client.waypointer.core.Zone;
import java.util.ArrayList;
import java.util.List;

// Reads and writes the "WP:" route codes of the Waypointer mod, using its own codec
public class WaypointerCodes {
    static boolean isCode(String text) {
        String trimmed = text.trim();
        // A code can be copied together with the chat message around it
        return trimmed.contains(WaypointCodec.MAGIC) && !trimmed.startsWith("[{") && !trimmed.startsWith("{");
    }

    // One code can hold several routes. Point names, colours and styles aren't kept
    static List<Waypoints.Route> read(String text, String area) {
        String code = text.substring(text.indexOf(WaypointCodec.MAGIC)).trim();
        return routes(WaypointCodec.decodeFull(code).groups(), area);
    }

    // Anything the Waypointer importer knows: Skytils, Skyblocker, SkyHanni, Coleweight, Soopy,
    // Firmament, Odin and plain JSON. The second value is the mod it came from
    static Imported readAny(String text, String area) {
        WaypointImporter.ImportResult result;
        try {
            result = WaypointImporter.importAny(text);
        } catch (RuntimeException first) {
            // Copied together with a chat message: start at the export itself
            result = null;
            for (String start : new String[] {"<Skytils-Waypoint-Data>", "[Skyblocker-", "[Skyblocker::", "[{", "{"}) {
                int at = text.indexOf(start);
                if (at <= 0) continue;
                try {
                    result = WaypointImporter.importAny(text.substring(at));
                    break;
                } catch (RuntimeException ignored) {
                }
            }
            if (result == null) throw first;
        }
        List<Waypoints.Route> routes = routes(result.groups(), area);
        if (!result.label().isBlank() && routes.size() == 1) routes.get(0).name = result.label();
        return new Imported(routes, source(result.source()));
    }

    record Imported(List<Waypoints.Route> routes, String from) {}

    private static String source(WaypointImporter.Source source) {
        return switch (source) {
            case WAYPOINTER -> "Waypointer";
            case SKYBLOCKER -> "Skyblocker";
            case SKYTILS -> "Skytils";
            case SKYHANNI, COLEWEIGHT -> "SkyHanni/Coleweight";
            case SOOPY -> "Soopy";
            case FIRMAMENT -> "Firmament";
            case ODIN -> "Odin";
            case CHUNKLOGGER -> "ChunkLogger";
            case SKYSOFT -> "Skysoft";
            default -> "JSON";
        };
    }

    private static List<Waypoints.Route> routes(List<WaypointGroup> groups, String area) {
        List<Waypoints.Route> routes = new ArrayList<>();
        for (WaypointGroup group : groups) {
            Waypoints.Route route = new Waypoints.Route();
            route.name = group.name();
            route.island = island(group.zoneId(), area);
            // Waypointer keeps one route per kind of mineshaft. The code in the name does that here
            String shaft = Zone.mineshaftLayoutCode(group.zoneId());
            if (shaft != null) {
                route.island = "Mineshaft";
                if (!route.name.contains(shaft)) route.name = shaft + " " + route.name;
            }
            for (Waypoint w : group.waypoints()) route.points.add(new Waypoints.Point(w.x(), w.y(), w.z()));
            if (!route.points.isEmpty()) routes.add(route);
        }
        return routes;
    }

    static String write(Waypoints.Route route) {
        Zone zone = Zone.resolveFromDisplayName(route.island);
        if (route.island.equals("Mineshaft")) {
            Zone shaft = Zone.tryResolveMineshaftTypeFromSidebarBlob(route.name);
            if (shaft != null) zone = shaft;
        }
        WaypointGroup group = WaypointGroup.create(route.name, zone == null ? "unknown" : zone.id());
        for (Waypoints.Point p : route.points) group.add(Waypoint.at(p.x(), p.y(), p.z()));
        return V11Codec.encodeBest(List.of(group), WaypointCodec.Options.FULL_FIDELITY, RouteLibraryMetadata.empty());
    }

    // Routes only show when the island's name matches the tab list exactly, so use that if it is this island
    private static String island(String zoneId, String area) {
        Zone here = Zone.resolveFromDisplayName(area);
        if (here != null && here.id().equals(zoneId)) return area;
        Zone zone = Zone.fromId(zoneId);
        return zone.id().equals("unknown") ? area : zone.displayName();
    }
}
