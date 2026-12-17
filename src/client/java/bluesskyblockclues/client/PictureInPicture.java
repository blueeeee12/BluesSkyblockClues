package bluesskyblockclues.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

// Picture in picture, in your own browser. Normally the video is drawn inside the game (GameVideo). When your
// browser can't do that (Firefox), or "Show in" is set to a window, it's a real window kept on top.
public class PictureInPicture {
    public static final String[] SIZES = {"Small", "Medium", "Large"};
    public static final String[] CORNERS = {"Top left", "Top right", "Bottom left", "Bottom right"};

    private static Process process;
    private static PrintWriter input;
    static volatile boolean open;
    static volatile String status = "";

    static void init() {
        // Find your browser now, so it's known before the first video
        Browser.find();
        // Closing its input lets the script unpin the video and end
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (input != null) input.close();
        });
    }

    public static void youtube() {
        if (!already("youtube.com")) open("https://www.youtube.com/");
    }

    public static void netflix() {
        if (!already("netflix.com")) open("https://www.netflix.com/browse");
    }

    public static void crunchyroll() {
        if (!already("crunchyroll.com")) open("https://www.crunchyroll.com/");
    }

    static final String RETURN = "Return to video";
    static KeyMapping returnKey;

    // Also in Minecraft's Controls menu
    static void key(KeyMapping.Category category) {
        returnKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(RETURN, InputConstants.KEY_J, category));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (returnKey.consumeClick()) {
                if (Hotkeys.enabled(RETURN)) comeBack();
            }
        });
    }

    // Back to the big view with the page just as you left it. With nothing running, the last page.
    public static void comeBack() {
        if (GameVideo.open) {
            GameVideo.hidden = false;
            browse();
        } else if (!open) {
            open(Settings.get().pipLast);
        }
    }

    // If the site is already up, show it as it is instead of loading it again
    private static boolean already(String site) {
        if (!GameVideo.open) return false;
        String host = GameVideo.url.startsWith("http") ? URI.create(GameVideo.url.split("[?#]")[0]).getHost() : null;
        if (host == null || !(host.equals(site) || host.endsWith("." + site))) return false;
        comeBack();
        return true;
    }

    // The web, with an address bar
    public static void web() {
        if (GameVideo.open) browse();
        else open(GameVideo.SEARCH_HOME);
    }

    // Any site, from the link you copied
    public static void copied() {
        String link = Minecraft.getInstance().keyboardHandler.getClipboard().trim();
        if (link.startsWith("www.")) link = "https://" + link;
        if (!isLink(link)) {
            say("Copy a video's web address first, then try again.");
            return;
        }
        open(link);
    }

    static boolean isLink(String link) {
        try {
            URI uri = new URI(link);
            return ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) && uri.getHost() != null
                    && link.indexOf('"') < 0;
        } catch (java.net.URISyntaxException e) {
            return false;
        }
    }

    static boolean inGame() {
        Settings s = Settings.get();
        return s.pipInGame && GameVideo.browserPath() != null;
    }

    // A normal window on the video browser's profile, for signing in once
    public static void signIn() {
        if (!inGame()) {
            say("Signing in here is for the in-game video, which needs Brave, Chrome or Edge as your default browser.");
            return;
        }
        String link = Settings.get().pipLast;
        GameVideo.signIn(link.contains("crunchyroll.com") ? "https://sso.crunchyroll.com/login" : link);
    }

    static void open(String link) {
        if (!Music.supported()) {
            say("Picture in picture needs Windows.");
            return;
        }
        Settings s = Settings.get();
        s.pipLast = link;
        if (inGame()) {
            if (open) send("close", false);
            GameVideo.open(link);
            browse();
            return;
        }
        GameVideo.close();
        java.nio.file.Path own = Browser.own();
        if (own != null) send("browser " + own, true);
        send("open 0 " + s.pipSize + " " + s.pipCorner + " " + link, true);
    }

    // The hotkey: close the video, or bring back the last one
    public static void openOrClose() {
        if (open || GameVideo.open) close();
        else open(Settings.get().pipLast);
    }

    // The big view, to pick a video or type
    public static void browse() {
        Minecraft mc = Minecraft.getInstance();
        if (!GameVideo.open && !inGame()) return;
        // On the next tick, after whatever opened it (chat, a menu) has finished closing
        GameVideo.showScreen = true;
    }

    public static void browseKey() {
        if (!GameVideo.open && inGame()) open(Settings.get().pipLast);
        else browse();
    }

    public static void close() {
        send("close", false);
        GameVideo.close();
    }

    public static void hideOrShow() {
        if (GameVideo.open) GameVideo.hidden = !GameVideo.hidden;
        send("toggle", false);
    }

    public static void playPause() {
        if (GameVideo.open) GameVideo.playPause();
        else send("playpause", false);
    }

    static void place() {
        Settings s = Settings.get();
        send("place " + s.pipSize + " " + s.pipCorner, false);
    }

    private static void send(String command, boolean start) {
        if (process == null || !process.isAlive()) {
            if (!start || !start()) return;
        }
        input.println(command);
    }

    private static boolean start() {
        try {
            Path script = FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues-pip.ps1");
            try (InputStream in = PictureInPicture.class.getResourceAsStream("/assets/bluesskyblockclues/music/pip.ps1")) {
                Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
            }
            process = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy",
                    "Bypass", "-File", script.toString()).redirectErrorStream(true).start();
            input = new PrintWriter(process.getOutputStream(), true, StandardCharsets.UTF_8);
            Process running = process;
            Thread reader = new Thread(() -> read(running), "bluesskyblockclues-pip");
            reader.setDaemon(true);
            reader.start();
            return true;
        } catch (IOException e) {
            say("Couldn't start picture in picture.");
            System.out.println("[BluesSkyblockClues] pip: " + e);
            return false;
        }
    }

    private static void read(Process running) {
        try (BufferedReader out = new BufferedReader(
                new InputStreamReader(running.getInputStream(), StandardCharsets.UTF_8))) {
            for (String line; (line = out.readLine()) != null; ) {
                System.out.println("[BluesSkyblockClues] pip: " + line);
                status = line;
                if (line.startsWith("opened")) open = true;
                if (line.equals("closed")) open = false;
                if (line.startsWith("failed ")) say("Picture in picture: " + line.substring(7));
            }
        } catch (IOException e) {
            System.out.println("[BluesSkyblockClues] pip stopped: " + e);
        }
        open = false;
    }

    private static void say(String message) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.gui.hud.getChat().addClientSystemMessage(Component.literal(message)));
    }
}
