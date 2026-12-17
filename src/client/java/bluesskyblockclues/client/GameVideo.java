package bluesskyblockclues.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

// The video drawn inside the game, so it shows in fullscreen too. A browser with its own
// profile plays the page without a window (a window would take the game out of fullscreen),
// and its picture is copied into a texture over the DevTools protocol.
public class GameVideo {
    // The size the page is laid out at, whatever size it's drawn at
    public static final int PAGE_WIDTH = 960, PAGE_HEIGHT = 540;
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("bluesskyblockclues", "video");
    private static final float[] SHARE = {0.22f, 0.30f, 0.42f};
    static final String[] QUALITIES = {"360p", "480p", "720p", "1080p"};
    // The widest picture each quality asks for, and how hard it's squeezed
    private static final int[] WIDTHS = {640, 854, 1280, 1920};
    private static final int[] JPEG = {70, 80, 88, 92};
    // YouTube's names for the same four
    private static final String[] STREAMS = {"medium", "large", "hd720", "hd1080"};
    // What the browser is set to now
    private static int appliedWidth;

    // Makes the biggest video (or embedded player) cover the whole page. The top layer is
    // used so nothing on the site can clip it.
    private static final String FILL = """
            ((on) => {
              const mark = 'data-bmc-fill';
              let found = null;
              if (on) {
                const watching = /^\\/(watch|shorts)/.test(location.pathname);
                let video = null, best = 0;
                for (const v of document.querySelectorAll('video')) {
                  const box = v.getBoundingClientRect(), area = box.width * box.height;
                  if (v.videoWidth && area > best && (watching || (!v.muted && area > 40000))) { best = area; video = v; }
                }
                if (video) found = video.closest('#movie_player') || video;
                else if (/watch|episode|embed|video/i.test(location.pathname)) {
                  let most = innerWidth * innerHeight * 0.2;
                  for (const f of document.querySelectorAll('iframe')) {
                    const box = f.getBoundingClientRect();
                    if (box.width * box.height > most) { most = box.width * box.height; found = f; }
                  }
                }
              }
              const old = document.querySelector('[' + mark + ']');
              if (old && old !== found) {
                if (old.matches(':popover-open')) old.hidePopover();
                old.removeAttribute(mark);
                old.removeAttribute('popover');
                dispatchEvent(new Event('resize'));
              }
              if (!found) return 'page';
              if (!window.bmcSheet) {
                window.bmcSheet = new CSSStyleSheet();
                window.bmcSheet.replaceSync(`
                  [data-bmc-fill] { position: fixed !important; inset: 0 !important; margin: 0 !important;
                    padding: 0 !important; border: 0 !important; width: 100vw !important; height: 100vh !important;
                    max-width: none !important; max-height: none !important; transform: none !important;
                    background: #000 !important; object-fit: contain !important; }
                  [data-bmc-fill] .html5-video-container { width: 100% !important; height: 100% !important; }
                  [data-bmc-fill] video { width: 100% !important; height: 100% !important; left: 0 !important;
                    top: 0 !important; object-fit: contain !important; }`);
                document.adoptedStyleSheets = [...document.adoptedStyleSheets, window.bmcSheet];
              }
              if (!found.hasAttribute(mark)) {
                found.setAttribute(mark, '');
                found.setAttribute('popover', 'manual');
              }
              if (!found.matches(':popover-open')) {
                found.showPopover();
                dispatchEvent(new Event('resize'));
              }
              return 'filled';
            })
            """;

    private static final Gson GSON = new Gson();
    // Video frames are unpacked on these, below the game's own threads so they give way to it
    private static final ExecutorService WORKERS = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "bluesskyblockclues-video-worker");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 2);
        return thread;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY)
            .executor(WORKERS)
            .connectTimeout(Duration.ofSeconds(2)).build();

    private static volatile Connection page;
    private static volatile Connection browser;
    private static Process process;
    // The sign-in window, while it's open
    static Process setup;
    private static volatile boolean starting;
    private static volatile String wanted = "";

    static volatile boolean open;
    static volatile boolean hidden;
    static volatile boolean filled;
    static boolean fill = true;
    static boolean showScreen;
    static final String SEARCH_HOME = "https://search.brave.com/";
    // Where the page is now, for the address bar
    static volatile String url = "";

    // Turns what's typed in the address bar into somewhere to go: an address, or a search for it.
    // Only web pages, so nothing on the computer can be opened this way.
    static String address(String typed) {
        String text = typed.trim();
        if (text.isEmpty()) return "";
        if (text.regionMatches(true, 0, "https://", 0, 8) || text.regionMatches(true, 0, "http://", 0, 7)) {
            if (PictureInPicture.isLink(text)) return text;
        } else if (text.matches("(?i)[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}(:\\d+)?([/?#]\\S*)?")) {
            return "https://" + text;
        }
        return SEARCH_HOME + "search?q=" + java.net.URLEncoder.encode(text, java.nio.charset.StandardCharsets.UTF_8);
    }

    public static void forward() {
        script("history.forward()", result -> {});
    }
    // Goes up on every close, so a browser still starting knows it isn't wanted any more
    private static volatile int generation;
    static volatile int frames;

    // The newest frame waiting to be drawn
    private static final Object LOCK = new Object();
    private static ByteBuffer pixels;
    private static int pixelsWide, pixelsHigh;
    // Frames the browser is waiting to hear were shown. It sends no more until then
    private static int unshown, unshownSession;
    private static Connection unshownFrom;
    private static long lastAsked;
    // At most about 30 pictures a second are asked for, or 60 with smooth video on
    private static final long NORMAL_GAP = 31_000_000, SMOOTH_GAP = 15_000_000;
    private static DynamicTexture texture;
    static int textureWide, textureHigh;
    // The width frames are being sent at, 0 while stopped
    private static int sending;
    private static int ticks;

    static void init() {
        HudElementRegistry.addLast(TEXTURE, (graphics, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!open || hidden || Hud.editing() || mc.player == null || mc.gui.screen() instanceof VideoScreen) return;
            drawCorner(graphics);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> close());
    }

    static void signIn(String link) {
        Path path = browserPath();
        if (path == null || starting) return;
        // Two browsers can't share the profile
        close();
        try {
            Path profile = profile();
            Files.createDirectories(profile);
            addProtectedVideo(path, profile);
            setup = new ProcessBuilder(path.toString(), "--user-data-dir=" + profile, "--no-first-run",
                    "--no-default-browser-check", link)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            say("sign in, then close that window.");
        } catch (IOException e) {
            System.out.println("[BluesSkyblockClues] video sign-in: " + e);
            say("couldn't open the sign-in window.");
        }
    }

    private static Path profile() {
        return FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues-browser").toAbsolutePath();
    }

    // Netflix and Crunchyroll need the browser's protected-video add-on (Widevine), which a browser
    // with no window can't ask to install. Chrome and Edge come with it. For Brave, this copies the
    // one you already turned on in your own Brave, and does nothing if you haven't.
    private static void addProtectedVideo(Path browser, Path profile) {
        if (!browser.endsWith("brave.exe")) return;
        try {
            Path own = Path.of(System.getenv("LOCALAPPDATA"), "BraveSoftware", "Brave-Browser", "User Data");
            JsonObject settings = JsonParser.parseString(Files.readString(own.resolve("Local State"))).getAsJsonObject();
            JsonElement on = settings.has("brave") ? settings.getAsJsonObject("brave").get("widevine_opted_in") : null;
            if (on == null || !on.getAsBoolean()) return;
            Path from = own.resolve("WidevineCdm");
            Path to = profile.resolve("WidevineCdm");
            try (var parts = Files.walk(from)) {
                for (Path part : parts.toList()) {
                    Path copy = to.resolve(from.relativize(part).toString());
                    if (!Files.exists(copy)) Files.copy(part, copy);
                }
            }
            Path state = profile.resolve("Local State");
            JsonObject mine = Files.exists(state)
                    ? JsonParser.parseString(Files.readString(state)).getAsJsonObject() : new JsonObject();
            if (!mine.has("brave")) mine.add("brave", new JsonObject());
            mine.getAsJsonObject("brave").addProperty("widevine_opted_in", true);
            Files.writeString(state, GSON.toJson(mine));
        } catch (IOException | RuntimeException e) {
            System.out.println("[BluesSkyblockClues] video: no protected playback: " + e);
        }
    }

    public static void open(String link) {
        if (setup != null && setup.isAlive()) {
            say("close the sign-in window first.");
            return;
        }
        wanted = link;
        hidden = false;
        Connection now = page;
        if (now != null && now.alive()) {
            now.send("Page.navigate", object("url", link));
            return;
        }
        if (starting) return;
        starting = true;
        Thread thread = new Thread(GameVideo::start, "bluesskyblockclues-video");
        thread.setDaemon(true);
        thread.start();
    }

    public static void close() {
        if (open) Settings.save();
        generation++;
        showScreen = false;
        Connection control = browser;
        if (control != null && control.alive()) control.send("Browser.close", new JsonObject()).join();
        drop();
        // Only ever the browser started here
        if (process != null && process.isAlive()) {
            try {
                if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroy();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        process = null;
    }

    private static void drop() {
        open = false;
        filled = false;
        sending = 0;
        url = "";
        if (page != null) page.stop();
        if (browser != null) browser.stop();
        page = null;
        browser = null;
    }

    public static void playPause() {
        script("""
                (() => {
                  const videos = [...document.querySelectorAll('video')]
                      .sort((a, b) => b.clientWidth * b.clientHeight - a.clientWidth * a.clientHeight);
                  if (!videos.length) return 'none';
                  if (videos[0].paused) videos[0].play(); else videos[0].pause();
                  return 'ok';
                })()
                """, result -> {
            // A player inside a frame can't be reached, so click the middle of it
            if (result.equals("none") && filled) {
                mouse("mousePressed", PAGE_WIDTH / 2, PAGE_HEIGHT / 2);
                mouse("mouseReleased", PAGE_WIDTH / 2, PAGE_HEIGHT / 2);
            }
        });
    }

    public static void back() {
        script("history.back()", result -> {});
    }

    public static void reload() {
        Connection now = page;
        if (now != null) now.send("Page.reload", new JsonObject());
    }

    static void script(String code, Consumer<String> then) {
        Connection now = page;
        if (now == null) return;
        JsonObject params = object("expression", code);
        params.addProperty("returnByValue", true);
        now.send("Runtime.evaluate", params, reply -> {
            JsonObject result = reply.has("result") ? reply.getAsJsonObject("result").getAsJsonObject("result") : null;
            then.accept(result != null && result.has("value") ? result.get("value").getAsString() : "");
        });
    }

    static void mouse(String type, double x, double y) {
        Connection now = page;
        if (now == null) return;
        JsonObject params = object("type", type);
        params.addProperty("x", x);
        params.addProperty("y", y);
        if (!type.equals("mouseMoved")) {
            params.addProperty("button", "left");
            params.addProperty("clickCount", 1);
        }
        now.send("Input.dispatchMouseEvent", params);
    }

    static void scroll(double x, double y, double amount) {
        Connection now = page;
        if (now == null) return;
        JsonObject params = object("type", "mouseWheel");
        params.addProperty("x", x);
        params.addProperty("y", y);
        params.addProperty("deltaX", 0);
        params.addProperty("deltaY", -amount * 100);
        now.send("Input.dispatchMouseEvent", params);
    }

    static void type(String text) {
        Connection now = page;
        if (now != null) now.send("Input.insertText", object("text", text));
    }

    // A key that isn't a character, like Enter or Backspace
    static void key(String name, int code, String text, int modifiers, String command) {
        Connection now = page;
        if (now == null) return;
        for (String type : new String[] {"keyDown", "keyUp"}) {
            JsonObject params = object("type", type);
            params.addProperty("key", name);
            params.addProperty("code", name);
            params.addProperty("windowsVirtualKeyCode", code);
            params.addProperty("modifiers", modifiers);
            if (type.equals("keyDown") && text != null) params.addProperty("text", text);
            if (type.equals("keyDown") && command != null) {
                JsonArray commands = new JsonArray();
                commands.add(command);
                params.add("commands", commands);
            }
            now.send("Input.dispatchKeyEvent", params);
        }
    }

    // Where the small video sits: { left, top, width, height }
    static int[] corner(int screenWidth, int screenHeight) {
        Settings s = Settings.get();
        int width = Math.round(screenWidth * SHARE[Math.floorMod(s.pipSize, 3)]);
        int height = width * 9 / 16;
        int where = Math.floorMod(s.pipCorner, 4);
        int x = where % 2 == 0 ? 4 : screenWidth - width - 4;
        int y = where < 2 ? 4 : screenHeight - height - 4;
        return new int[] {x, y, width, height};
    }

    private static void drawCorner(GuiGraphicsExtractor graphics) {
        int[] box = corner(graphics.guiWidth(), graphics.guiHeight());
        graphics.fill(box[0] - 1, box[1] - 1, box[0] + box[2] + 1, box[1] + box[3] + 1, 0xFF000000);
        draw(graphics, box[0], box[1], box[2], box[3]);
    }

    static void draw(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        upload();
        if (texture == null || !open) {
            graphics.fill(x, y, x + width, y + height, 0xFF101010);
            graphics.centeredText(Minecraft.getInstance().font, starting ? "Opening video..." : "No video open",
                    x + width / 2, y + height / 2 - 4, 0xFFB3B3B3);
            return;
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0, 0, width, height, width, height, 0xFFFFFFFF);
    }

    private static void upload() {
        askForNext();
        ByteBuffer frame;
        int wide, high;
        synchronized (LOCK) {
            if (pixels == null) return;
            frame = pixels;
            pixels = null;
            wide = pixelsWide;
            high = pixelsHigh;
        }
        // Copied outside the lock, so the next frame can be unpacked meanwhile
        if (texture == null || textureWide != wide || textureHigh != high) {
            textureWide = wide;
            textureHigh = high;
            // Registering over the old one closes it
            texture = new DynamicTexture("bluesskyblockclues video", textureWide, textureHigh, false);
            Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
        }
        NativeImage image = texture.getPixels();
        MemoryUtil.memCopy(MemoryUtil.memAddress(frame), image.getPointer(), (long) wide * high * 4);
        texture.upload();
        STBImage.stbi_image_free(frame);
    }

    // The browser only sends more once it hears a picture arrived. Answering while the video is
    // being drawn, and not too often, means it never makes them faster than they can be shown
    private static void askForNext() {
        long now = System.nanoTime();
        Connection from;
        int session;
        synchronized (LOCK) {
            if (unshown == 0 || now - lastAsked < (Settings.get().pipSmooth ? SMOOTH_GAP : NORMAL_GAP)) return;
            unshown--;
            from = unshownFrom;
            session = unshownSession;
        }
        lastAsked = now;
        ack(from, session);
    }

    private static void ack(Connection to, int session) {
        to.send("Page.screencastFrameAck", object("sessionId", session));
    }

    static int quality() {
        return Math.clamp(Settings.get().pipQuality, 0, QUALITIES.length - 1);
    }

    // The page keeps its layout and is only rendered as sharp as it's being shown
    private static void sizePage(Connection to, int width) {
        JsonObject size = object("width", PAGE_WIDTH);
        size.addProperty("height", PAGE_HEIGHT);
        size.addProperty("deviceScaleFactor", width / (double) PAGE_WIDTH);
        size.addProperty("mobile", false);
        to.send("Emulation.setDeviceMetricsOverride", size);
        appliedWidth = width;
    }

    // The lowest quality that's still as wide as what's on screen, and never above your setting.
    // Sites only send 60 pictures a second from 720p up, so smooth video doesn't go below that
    private static int streamFor(int width, int quality) {
        int level = Settings.get().pipSmooth ? Math.min(2, quality) : 0;
        while (level < quality && WIDTHS[level] < width) level++;
        return level;
    }

    // Asks for frames at the size they're drawn at, and for none while nothing shows them
    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (showScreen) {
            showScreen = false;
            mc.gui.setScreen(new VideoScreen());
        }
        Connection now = page;
        if (now == null) return;
        if (!now.alive()) {
            // The browser window was closed from outside
            drop();
            return;
        }
        int width = 0;
        int screenWidth = mc.getWindow().getGuiScaledWidth();
        int screenHeight = mc.getWindow().getGuiScaledHeight();
        if (mc.gui.screen() instanceof VideoScreen view) width = view.videoWidth();
        else if (!hidden && mc.player != null) width = corner(screenWidth, screenHeight)[2];
        int quality = quality();
        width = width == 0 ? 0
                : Math.clamp((int) Math.round(width * mc.getWindow().getGuiScale()), 160, WIDTHS[quality]) / 16 * 16;
        boolean changed = false;
        // A small corner video doesn't need a page or a stream as sharp as full view does
        int shownAt = width == 0 ? appliedWidth : Math.max(WIDTHS[0], width);
        if (shownAt != appliedWidth) {
            sizePage(now, shownAt);
            changed = true;
        }
        if (width != sending || changed) {
            if (sending != 0) now.send("Page.stopScreencast", new JsonObject());
            if (width != 0) {
                JsonObject params = object("format", "jpeg");
                params.addProperty("quality", JPEG[quality]);
                params.addProperty("maxWidth", width);
                params.addProperty("maxHeight", width * PAGE_HEIGHT / PAGE_WIDTH);
                params.addProperty("everyNthFrame", 1);
                now.send("Page.startScreencast", params);
            }
            sending = width;
        }
        // Sites swap the player out as you click around, so keep checking
        if (++ticks % 10 == 0) {
            script(FILL + "(" + fill + ")", result -> filled = result.equals("filled"));
            // YouTube picks its own resolution unless told, so tell it once per video and setting
            script("""
                    (() => {
                      const player = document.getElementById('movie_player');
                      const video = player && player.querySelector('video');
                      if (!video || !player.setPlaybackQualityRange || !player.getAvailableQualityLevels().length) return;
                      const want = '%s';
                      const key = video.currentSrc + want;
                      if (window.bmcQuality === key) return;
                      window.bmcQuality = key;
                      player.setPlaybackQualityRange(want, want);
                    })()
                    """.formatted(STREAMS[streamFor(appliedWidth, quality)]), result -> {});
            script("location.href", result -> {
                url = result;
                // So it comes back here next time, even after restarting the game
                if (result.startsWith("http")) Settings.get().pipLast = result;
            });
            // With no window to close, the page pauses itself if the game stops checking in
            script("""
                    // Signed out, Crunchyroll's front page can end on a broken offer page
                    if (location.hostname === 'www.crunchyroll.com' && location.pathname === '/premium/error')
                      location.replace('https://sso.crunchyroll.com/login');
                    window.bmcSeen = Date.now();
                    window.bmcWatch ||= setInterval(() => {
                      if (Date.now() - window.bmcSeen > 30000) document.querySelectorAll('video').forEach(v => v.pause());
                    }, 5000);
                    """, result -> {});
        }
    }

    private static void frame(String encoded, int session, Connection from) {
        byte[] jpeg = Base64.getDecoder().decode(encoded);
        ByteBuffer data = MemoryUtil.memAlloc(jpeg.length);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            data.put(jpeg).flip();
            var width = stack.mallocInt(1);
            var height = stack.mallocInt(1);
            var channels = stack.mallocInt(1);
            ByteBuffer decoded = STBImage.stbi_load_from_memory(data, width, height, channels, 4);
            if (decoded != null) {
                synchronized (LOCK) {
                    if (pixels != null) STBImage.stbi_image_free(pixels);
                    if (unshownFrom != from || unshownSession != session) unshown = 0;
                    unshown++;
                    unshownSession = session;
                    unshownFrom = from;
                    pixels = decoded;
                    pixelsWide = width.get(0);
                    pixelsHigh = height.get(0);
                }
                frames++;
            } else {
                // Nothing to show, so don't leave the browser waiting
                ack(from, session);
            }
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    // Your own browser when it can draw into the game (Brave, Chrome, Edge and other Chromium browsers). If yours
    // is one that can't, like Firefox, there's none and the video goes in a window. Only when your browser can't
    // be found is an installed one used
    static Path browserPath() {
        Path own = Browser.own();
        if (own != null) return Browser.drawsInGame(own) ? own : null;
        if (!Browser.known()) return null;
        List<String> folders = new ArrayList<>();
        for (String name : new String[] {"ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"}) {
            if (System.getenv(name) != null) folders.add(System.getenv(name));
        }
        for (String browser : new String[] {"BraveSoftware\\Brave-Browser\\Application\\brave.exe",
                "Google\\Chrome\\Application\\chrome.exe", "Microsoft\\Edge\\Application\\msedge.exe"}) {
            for (String folder : folders) {
                Path path = Path.of(folder, browser);
                if (Files.exists(path)) return path;
            }
        }
        return null;
    }

    private static void start() {
        int started = generation;
        try {
            Path profile = profile();
            Path portFile = profile.resolve("DevToolsActivePort");
            // One left over from a crash is used again, a second can't share its profile
            int port = port(portFile);
            if (port == 0) {
                Path path = browserPath();
                if (path == null) {
                    say("your browser can't show video in the game, so it opens in a window instead.");
                    return;
                }
                Files.createDirectories(profile);
                Files.deleteIfExists(portFile);
                addProtectedVideo(path, profile);
                process = new ProcessBuilder(path.toString(), "--user-data-dir=" + profile,
                        "--remote-debugging-port=0", "--no-first-run", "--no-default-browser-check",
                        "--autoplay-policy=no-user-gesture-required",
                        // Otherwise the page is told it's automated, and YouTube stops the video partway
                        "--disable-blink-features=AutomationControlled",
                        "--headless=new", "--window-size=" + PAGE_WIDTH + "," + PAGE_HEIGHT, "about:blank")
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD).start();
                // End it even if the game shuts down some other way
                Process launched = process;
                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    launched.descendants().forEach(ProcessHandle::destroy);
                    launched.destroy();
                }));
                for (int i = 0; i < 80 && port == 0; i++) {
                    Thread.sleep(250);
                    port = port(portFile);
                }
                if (port == 0) {
                    say("the browser didn't answer.");
                    return;
                }
            }
            String base = "http://127.0.0.1:" + port;
            String target = null;
            for (int i = 0; i < 40 && target == null; i++) {
                for (JsonElement element : JsonParser.parseString(get(base + "/json/list")).getAsJsonArray()) {
                    JsonObject one = element.getAsJsonObject();
                    String url = one.get("url").getAsString();
                    if (one.get("type").getAsString().equals("page")
                            && (url.startsWith("http") || url.equals("about:blank"))) {
                        target = one.get("webSocketDebuggerUrl").getAsString();
                        break;
                    }
                }
                if (target == null) Thread.sleep(250);
            }
            if (target == null) {
                say("the page didn't open.");
                return;
            }
            JsonObject version = JsonParser.parseString(get(base + "/json/version")).getAsJsonObject();
            String control = version.get("webSocketDebuggerUrl").getAsString();
            browser = new Connection(control);
            Connection now = new Connection(target);
            now.send("Page.enable", new JsonObject());
            // There's one view, so links that want a new tab open in it
            JsonObject sameTab = object("source", """
                    addEventListener('click', e => {
                      const link = e.target.closest && e.target.closest('a[target]');
                      if (link) link.target = '_self';
                    }, true);
                    addEventListener('submit', e => e.target.target = '_self', true);
                    """);
            now.send("Page.addScriptToEvaluateOnNewDocument", sameTab);
            // Nothing gets saved to the computer from in here
            browser.send("Browser.setDownloadBehavior", object("behavior", "deny"));
            sizePage(now, WIDTHS[quality()]);
            JsonObject focus = new JsonObject();
            focus.addProperty("enabled", true);
            now.send("Emulation.setFocusEmulationEnabled", focus);
            // Some sites turn away a browser that says it has no window
            now.send("Network.setUserAgentOverride",
                    object("userAgent", version.get("User-Agent").getAsString().replace("Headless", "")));
            JsonObject bars = new JsonObject();
            bars.addProperty("hidden", true);
            now.send("Emulation.setScrollbarsHidden", bars);
            now.send("Page.navigate", object("url", wanted));
            if (started != generation) {
                browser.send("Browser.close", new JsonObject()).join();
                browser.stop();
                now.stop();
                return;
            }
            sending = 0;
            page = now;
            open = true;
            System.out.println("[BluesSkyblockClues] video: connected");
        } catch (Exception e) {
            System.out.println("[BluesSkyblockClues] video: " + e);
            say("couldn't open it.");
        } finally {
            starting = false;
        }
    }

    // The port of a browser already listening with our profile, or 0
    private static int port(Path file) {
        try {
            if (!Files.exists(file)) return 0;
            int port = Integer.parseInt(Files.readAllLines(file).getFirst().trim());
            get("http://127.0.0.1:" + port + "/json/version");
            return port;
        } catch (IOException | InterruptedException | RuntimeException e) {
            return 0;
        }
    }

    private static String get(String url) throws IOException, InterruptedException {
        return HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(2)).build(),
                HttpResponse.BodyHandlers.ofString()).body();
    }

    private static JsonObject object(String name, String value) {
        JsonObject object = new JsonObject();
        object.addProperty(name, value);
        return object;
    }

    private static JsonObject object(String name, int value) {
        JsonObject object = new JsonObject();
        object.addProperty(name, value);
        return object;
    }

    private static void say(String message) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.gui.hud.getChat()
                .addClientSystemMessage(Component.literal("Picture in picture: " + message)));
    }

    // One DevTools socket
    private static class Connection implements WebSocket.Listener {
        private final WebSocket socket;
        private final StringBuilder partial = new StringBuilder();
        private final java.util.Map<Integer, Consumer<JsonObject>> waiting = new java.util.concurrent.ConcurrentHashMap<>();
        private CompletableFuture<?> last = CompletableFuture.completedFuture(null);
        private int id;
        private volatile boolean closed;

        Connection(String url) {
            socket = HTTP.newWebSocketBuilder().buildAsync(URI.create(url), this).orTimeout(5, TimeUnit.SECONDS).join();
        }

        boolean alive() {
            return !closed && !socket.isOutputClosed();
        }

        CompletableFuture<?> send(String method, JsonObject params) {
            return send(method, params, null);
        }

        // Sends have to go one at a time
        synchronized CompletableFuture<?> send(String method, JsonObject params, Consumer<JsonObject> reply) {
            JsonObject message = object("id", ++id);
            message.addProperty("method", method);
            message.add("params", params);
            if (reply != null) waiting.put(id, reply);
            String text = GSON.toJson(message);
            last = last.handle((result, error) -> null)
                    .thenCompose(nothing -> socket.sendText(text, true))
                    .orTimeout(3, TimeUnit.SECONDS)
                    .exceptionally(error -> {
                        closed = true;
                        return null;
                    });
            return last;
        }

        void stop() {
            closed = true;
            socket.abort();
        }

        // Pictures are most of what arrives and are large, so they're cut straight out of the
        // message instead of building all of it into objects first
        private boolean takeFrame() {
            if (!partial.substring(0, Math.min(60, partial.length())).contains("\"Page.screencastFrame\"")) return false;
            int start = partial.indexOf("\"data\":\"");
            int end = start < 0 ? -1 : partial.indexOf("\"", start + 8);
            int id = partial.lastIndexOf("\"sessionId\":");
            if (end < 0 || id < 0) return false;
            int from = id + 12, to = from;
            while (to < partial.length() && Character.isDigit(partial.charAt(to))) to++;
            try {
                frame(partial.substring(start + 8, end), Integer.parseInt(partial.substring(from, to)), this);
            } catch (RuntimeException e) {
                System.out.println("[BluesSkyblockClues] video: " + e);
            }
            return true;
        }

        @Override
        public CompletionStage<?> onText(WebSocket from, CharSequence data, boolean finished) {
            partial.append(data);
            if (finished && takeFrame()) partial.setLength(0);
            else if (finished) {
                String text = partial.toString();
                partial.setLength(0);
                try {
                    JsonObject message = JsonParser.parseString(text).getAsJsonObject();
                    if (message.has("id")) {
                        Consumer<JsonObject> reply = waiting.remove(message.get("id").getAsInt());
                        if (reply != null) reply.accept(message);
                    } else if (message.has("method")) {
                        String method = message.get("method").getAsString();
                        if (method.equals("Page.javascriptDialogOpening")) {
                            // A popup would freeze a page nobody can see. Say no, but let you leave.
                            JsonObject answer = new JsonObject();
                            answer.addProperty("accept", message.getAsJsonObject("params").get("type")
                                    .getAsString().equals("beforeunload"));
                            send("Page.handleJavaScriptDialog", answer);
                        }
                    }
                } catch (RuntimeException e) {
                    System.out.println("[BluesSkyblockClues] video: " + e);
                }
            }
            from.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket from, int status, String reason) {
            closed = true;
            return null;
        }

        @Override
        public void onError(WebSocket from, Throwable error) {
            closed = true;
        }
    }
}
