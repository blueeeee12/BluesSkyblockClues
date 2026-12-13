package blueminingclues.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.zip.ZipFile;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

// Downloads new releases from GitHub and swaps them in once the game has closed
public class Updater {
    private static final String REPO = "blueeeee12/bluesminingclues";
    // Not final so a test can point them at its own server
    static String latestUrl = "https://api.github.com/repos/" + REPO + "/releases/latest";
    static String downloadPrefix = "https://github.com/" + REPO + "/releases/download/";
    // The jar being run, or null in a development setup where there isn't one
    static Path installed;

    static volatile String status = "Not checked yet";
    private static volatile String message;
    private static volatile Path downloaded;
    private static volatile boolean checking;
    private static volatile boolean asked;

    public static void init() {
        installed = ownJar();
        Runtime.getRuntime().addShutdownHook(new Thread(Updater::install, "blueminingclues-update"));
        ClientTickEvents.END_CLIENT_TICK.register(Updater::tell);
        if (Settings.get().autoUpdate) check();
    }

    private static void tell(Minecraft client) {
        if (message == null || client.player == null) return;
        client.gui.hud.getChat().addClientSystemMessage(Component.literal("[blueminingclues] " + message));
        message = null;
    }

    static String version() {
        return FabricLoader.getInstance().getModContainer("blueminingclues")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }

    private static Path ownJar() {
        ModContainer mod = FabricLoader.getInstance().getModContainer("blueminingclues").orElse(null);
        if (mod == null || mod.getOrigin().getKind() != ModOrigin.Kind.PATH) return null;
        for (Path path : mod.getOrigin().getPaths()) {
            if (Files.isRegularFile(path) && path.toString().endsWith(".jar")) return path;
        }
        return null;
    }

    // The button in the menu, which installs even with automatic updates off
    static void checkNow() {
        asked = true;
        check();
    }

    static synchronized void check() {
        if (checking || downloaded != null) return;
        if (installed == null) {
            status = "Only works from the jar";
            return;
        }
        checking = true;
        status = "Checking...";
        Thread thread = new Thread(() -> {
            try {
                status = download();
            } catch (Exception e) {
                status = "Couldn't check";
                System.out.println("[blueminingclues] Update check failed: " + e);
            } finally {
                checking = false;
            }
        }, "blueminingclues-update-check");
        thread.setDaemon(true);
        thread.start();
    }

    private static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("blueminingclues-update");
    }

    private static String download() throws Exception {
        try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL).build()) {
            HttpResponse<String> response = http.send(request(latestUrl), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) return "No releases yet";
            if (response.statusCode() != 200) return "Couldn't check (" + response.statusCode() + ")";
            JsonObject release = JsonParser.parseString(response.body()).getAsJsonObject();
            String latest = release.get("tag_name").getAsString().replaceFirst("^v", "");
            // The same version can still be new, if it was patched and published again
            int newer = Version.parse(latest).compareTo(Version.parse(version()));
            if (newer < 0) return "Up to date";

            for (JsonElement element : release.getAsJsonArray("assets")) {
                JsonObject asset = element.getAsJsonObject();
                if (!asset.get("name").getAsString().equals("blueminingclues-" + latest + ".jar")) continue;
                String url = asset.get("browser_download_url").getAsString();
                // GitHub's checksum of the file, which the download has to match
                String digest = asset.has("digest") && !asset.get("digest").isJsonNull()
                        ? asset.get("digest").getAsString() : "";
                if (!url.startsWith(downloadPrefix) || !digest.startsWith("sha256:")) break;
                if (newer == 0 && !patched(asset, digest)) return "Up to date";

                Files.createDirectories(folder());
                Path part = folder().resolve("download.tmp");
                HttpResponse<Path> file = http.send(request(url), HttpResponse.BodyHandlers.ofFile(part));
                if (file.statusCode() != 200 || !digest.equalsIgnoreCase(checksum(part))) {
                    Files.deleteIfExists(part);
                    return "Download failed";
                }
                String problem = problemWith(part, latest);
                if (problem != null) {
                    Files.deleteIfExists(part);
                    message = "Version " + latest + " is out, but " + problem + ".";
                    return latest + ": " + problem;
                }
                extractInstaller();
                Path ready = folder().resolve("update.jar");
                Files.move(part, ready, StandardCopyOption.REPLACE_EXISTING);
                downloaded = ready;
                String what = newer == 0 ? "A fix for " + latest : "Version " + latest;
                message = what + " downloaded. It installs when you close Minecraft.";
                return latest + (newer == 0 ? " fix" : "") + " installs on exit";
            }
            return newer == 0 ? "Up to date" : latest + " has no usable jar";
        }
    }

    private static String checksum(Path file) throws Exception {
        return "sha256:" + HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
    }

    // Whether the release's jar is a different one, published after this copy was built.
    // The date keeps a newer local build from being replaced by an older release.
    private static boolean patched(JsonObject asset, String digest) throws Exception {
        if (digest.equalsIgnoreCase(checksum(installed))) return false;
        try (JarFile jar = new JarFile(installed.toFile())) {
            Manifest manifest = jar.getManifest();
            String built = manifest == null ? null : manifest.getMainAttributes().getValue("Blueminingclues-Built");
            return built != null && Instant.parse(asset.get("updated_at").getAsString()).isAfter(Instant.parse(built));
        }
    }

    private static HttpRequest request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60))
                .header("User-Agent", "blueminingclues").build();
    }

    // Stops an update that would leave the game unable to start
    private static String problemWith(Path jar, String latest) throws Exception {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entry = zip.getEntry("fabric.mod.json");
            if (entry == null) return "it isn't a mod";
            try (InputStream in = zip.getInputStream(entry)) {
                JsonObject info = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                if (!info.get("id").getAsString().equals("blueminingclues")
                        || !info.get("version").getAsString().equals(latest)) return "it's the wrong file";
                Version minecraft = FabricLoader.getInstance().getModContainer("minecraft")
                        .orElseThrow().getMetadata().getVersion();
                String wanted = info.getAsJsonObject("depends").get("minecraft").getAsString();
                if (!VersionPredicate.parse(wanted).test(minecraft)) return "it needs a different Minecraft version";
                return null;
            }
        }
    }

    // The installer runs from its own copy, since the jar it replaces can't be in use
    private static void extractInstaller() throws IOException {
        Path target = folder().resolve("installer/blueminingclues/client/UpdateInstaller.class");
        Files.createDirectories(target.getParent());
        try (InputStream in = Updater.class.getResourceAsStream("UpdateInstaller.class")) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void install() {
        if (downloaded == null || !(asked || Settings.get().autoUpdate)) return;
        boolean windows = System.getProperty("os.name").startsWith("Windows");
        Path java = Path.of(System.getProperty("java.home"), "bin", windows ? "javaw.exe" : "java");
        Path classes = folder().resolve("installer");
        try {
            new ProcessBuilder(java.toString(), "-cp", classes.toString(), "blueminingclues.client.UpdateInstaller",
                    String.valueOf(ProcessHandle.current().pid()), downloaded.toAbsolutePath().toString(),
                    installed.toAbsolutePath().toString())
                    .directory(classes.toFile())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (IOException e) {
            System.out.println("[blueminingclues] Couldn't start the update: " + e);
        }
    }
}
