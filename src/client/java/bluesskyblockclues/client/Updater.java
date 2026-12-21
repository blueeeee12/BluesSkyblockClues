package bluesskyblockclues.client;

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
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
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
    // The repository's name, then its last one, so updates work before and after it's renamed
    private static final String[] REPOS = {"blueeeee12/BluesSkyblockClues", "blueeeee12/One" + "ForAll"};
    // Not final so a test can point them at its own server
    static String latestUrl = "https://api.github.com/repos/" + REPOS[0] + "/releases/latest";
    static String oldLatestUrl = "https://api.github.com/repos/" + REPOS[1] + "/releases/latest";
    static String downloadPrefix = "https://github.com/" + REPOS[0] + "/releases/download/";
    static String oldDownloadPrefix = "https://github.com/" + REPOS[1] + "/releases/download/";
    // The jar being run, or null in a development setup where there isn't one
    static Path installed;

    static volatile String status = "Not checked yet";
    private static volatile String message;
    private static volatile Path downloaded;
    private static volatile boolean checking;
    private static volatile boolean asked;
    // A finished download waiting to be shown in its own menu: the version, its release page and notes
    static volatile String readyVersion;
    static volatile String readyPage;
    static volatile String readyNotes = "";
    private static volatile boolean shown;
    // The command that starts the game again once the update is in, or null to just close
    private static volatile List<String> relaunch;

    // The mod's jar from before it was renamed, if it's still in the mods folder
    private static Path oldJar;

    public static void init() {
        installed = ownJar();
        Runtime.getRuntime().addShutdownHook(new Thread(Updater::install, "bluesskyblockclues-update"));
        oldJar = jarOf("blue" + "miningclues");
        if (oldJar != null) {
            message = "The old blueminingclues file is still in your mods folder. It's removed when you close"
                    + " Minecraft. Until then some things may show twice.";
            Runtime.getRuntime().addShutdownHook(new Thread(Updater::removeOld, "bluesskyblockclues-remove-old"));
        }
        ClientTickEvents.END_CLIENT_TICK.register(Updater::tell);
        ClientTickEvents.END_CLIENT_TICK.register(Updater::offer);
        if (Settings.get().autoUpdate) check();
    }

    private static void tell(Minecraft client) {
        if (message == null || client.player == null) return;
        client.gui.hud.getChat().addClientSystemMessage(Component.literal("[BluesSkyblockClues] " + message));
        message = null;
    }

    // Once the update is downloaded, the next time you're on the title screen or the pause menu
    private static void offer(Minecraft client) {
        if (readyVersion == null || shown) return;
        var screen = client.gui.screen();
        if (screen instanceof net.minecraft.client.gui.screens.TitleScreen
                || screen instanceof net.minecraft.client.gui.screens.PauseScreen) {
            shown = true;
            client.gui.setScreen(new UpdateScreen(screen));
        }
    }

    // Closes the game so the update goes in, and starts it again when the launcher allows that
    static void restart() {
        asked = true;
        relaunch = relaunchCommand();
        Minecraft.getInstance().stop();
    }

    static boolean canRestart() {
        return relaunchCommand() != null;
    }

    // Prism Launcher (and MultiMC, which it comes from) can start an instance by its folder name. Other
    // launchers have no way to be asked, so the game just closes
    private static List<String> relaunchCommand() {
        try {
            String launcher = ProcessHandle.current().parent().flatMap(p -> p.info().command()).orElse("");
            String name = Path.of(launcher.isEmpty() ? "x" : launcher).getFileName().toString().toLowerCase();
            if (!(name.startsWith("prismlauncher") || name.startsWith("multimc") || name.startsWith("polymc"))) return null;
            String instance = System.getenv("INST_ID");
            if (instance == null || instance.isBlank()) {
                Path game = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
                String folder = game.getFileName().toString();
                if (!folder.equals("minecraft") && !folder.equals(".minecraft")) return null;
                instance = game.getParent().getFileName().toString();
            }
            return List.of(launcher, "--launch", instance);
        } catch (RuntimeException e) {
            return null;
        }
    }

    static String version() {
        return FabricLoader.getInstance().getModContainer("bluesskyblockclues")
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }

    private static Path ownJar() {
        return jarOf("bluesskyblockclues");
    }

    private static Path jarOf(String id) {
        ModContainer mod = FabricLoader.getInstance().getModContainer(id).orElse(null);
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
                System.out.println("[BluesSkyblockClues] Update check failed: " + e);
            } finally {
                checking = false;
            }
        }, "bluesskyblockclues-update-check");
        thread.setDaemon(true);
        thread.start();
    }

    private static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues-update");
    }

    private static String download() throws Exception {
        try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL).build()) {
            HttpResponse<String> response = http.send(request(latestUrl), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) response = http.send(request(oldLatestUrl), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404) return "No releases yet";
            if (response.statusCode() != 200) return "Couldn't check (" + response.statusCode() + ")";
            JsonObject release = JsonParser.parseString(response.body()).getAsJsonObject();
            String latest = release.get("tag_name").getAsString().replaceFirst("^v", "");
            // The same version can still be new, if it was patched and published again
            int newer = Version.parse(latest).compareTo(Version.parse(version()));
            if (newer < 0) return "Up to date";

            for (JsonElement element : release.getAsJsonArray("assets")) {
                JsonObject asset = element.getAsJsonObject();
                if (!asset.get("name").getAsString().equals("bluesskyblockclues-" + latest + ".jar")) continue;
                String url = asset.get("browser_download_url").getAsString();
                // GitHub's checksum of the file, which the download has to match
                String digest = asset.has("digest") && !asset.get("digest").isJsonNull()
                        ? asset.get("digest").getAsString() : "";
                if (!(url.startsWith(downloadPrefix) || url.startsWith(oldDownloadPrefix)) || !digest.startsWith("sha256:")) break;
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
                readyPage = release.has("html_url") ? release.get("html_url").getAsString()
                        : "https://github.com/" + REPOS[0] + "/releases";
                readyNotes = release.has("body") && !release.get("body").isJsonNull() ? release.get("body").getAsString() : "";
                readyVersion = newer == 0 ? latest + " (a fix)" : latest;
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
            String built = manifest == null ? null : manifest.getMainAttributes().getValue("Bluesskyblockclues-Built");
            if (built == null) return false;
            Instant released = Instant.parse(asset.get("updated_at").getAsString());
            // The build date can be stale (Gradle reuses it between builds), so a jar that was put in place after the
            // release came out is never swapped for it either
            Instant placed = Files.getLastModifiedTime(installed).toInstant();
            return released.isAfter(Instant.parse(built)) && released.isAfter(placed);
        }
    }

    private static HttpRequest request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60))
                .header("User-Agent", "bluesskyblockclues").build();
    }

    // Stops an update that would leave the game unable to start
    private static String problemWith(Path jar, String latest) throws Exception {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entry = zip.getEntry("fabric.mod.json");
            if (entry == null) return "it isn't a mod";
            try (InputStream in = zip.getInputStream(entry)) {
                JsonObject info = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                if (!info.get("id").getAsString().equals("bluesskyblockclues")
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
        Path target = folder().resolve("installer/bluesskyblockclues/client/UpdateInstaller.class");
        Files.createDirectories(target.getParent());
        try (InputStream in = Updater.class.getResourceAsStream("UpdateInstaller.class")) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // A file can't be deleted while the game has it open, so a separate program does it afterwards
    private static void removeOld() {
        boolean windows = System.getProperty("os.name").startsWith("Windows");
        Path java = Path.of(System.getProperty("java.home"), "bin", windows ? "javaw.exe" : "java");
        Path classes = folder().resolve("installer");
        try {
            extractInstaller();
            new ProcessBuilder(java.toString(), "-cp", classes.toString(), "bluesskyblockclues.client.UpdateInstaller",
                    String.valueOf(ProcessHandle.current().pid()), "--delete", oldJar.toAbsolutePath().toString())
                    .directory(classes.toFile())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (IOException e) {
            System.out.println("[BluesSkyblockClues] Couldn't remove the old jar: " + e);
        }
    }

    private static void install() {
        if (downloaded == null || !(asked || Settings.get().autoUpdate)) return;
        boolean windows = System.getProperty("os.name").startsWith("Windows");
        Path java = Path.of(System.getProperty("java.home"), "bin", windows ? "javaw.exe" : "java");
        Path classes = folder().resolve("installer");
        try {
            List<String> command = new ArrayList<>(List.of(java.toString(), "-cp",
                    classes.toString(), "bluesskyblockclues.client.UpdateInstaller",
                    String.valueOf(ProcessHandle.current().pid()), downloaded.toAbsolutePath().toString(),
                    installed.toAbsolutePath().toString()));
            // After the jar is swapped, the installer starts the game again
            if (relaunch != null) command.addAll(relaunch);
            new ProcessBuilder(command)
                    .directory(classes.toFile())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (IOException e) {
            System.out.println("[BluesSkyblockClues] Couldn't start the update: " + e);
        }
    }
}
