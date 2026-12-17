// Preset format from Custom Hand Model by j4top (MIT License)
// https://github.com/j4top/chm
package bluesskyblockclues.client;

import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

public class HandPresets {
    private static Path folder() throws Exception {
        return Files.createDirectories(FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues-hands"));
    }

    private static Path file(String name) throws Exception {
        return folder().resolve(name.replaceAll("[^A-Za-z0-9 _-]", "") + ".json");
    }

    public static List<String> names() {
        try (var files = Files.list(folder())) {
            return files.map(f -> f.getFileName().toString().replace(".json", "")).sorted().toList();
        } catch (Exception e) {
            return List.of();
        }
    }

    public static void save(String name) {
        if (name.isBlank()) return;
        try {
            Files.writeString(file(name), new Gson().toJson(Settings.get().hand));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void load(String name) {
        try {
            apply(Files.readString(file(name)));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void delete(String name) {
        try {
            Files.deleteIfExists(file(name));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // The same text format Custom Hand Model uses for sharing
    public static String export() {
        String json = new Gson().toJson(Settings.get().hand);
        return "CHM:" + Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    public static boolean importText(String text) {
        try {
            String clean = text.trim();
            if (clean.startsWith("CHM:")) {
                clean = new String(Base64.getDecoder().decode(clean.substring(4)), StandardCharsets.UTF_8);
            }
            apply(clean);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void apply(String json) {
        Settings.get().hand.copyFrom(new Gson().fromJson(json, HandModelConfig.class));
        Settings.save();
    }
}
