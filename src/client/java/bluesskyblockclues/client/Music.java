package bluesskyblockclues.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import com.google.gson.Gson;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

// A player for the Spotify app on this computer. It goes through Windows' own media controls,
// so there is no account to link and nothing is sent anywhere.
public class Music {
    public static final int WIDTH = 180;
    public static final int HEIGHT = 58;
    // Centres of the buttons across the player
    private static final int SHUFFLE = 50, PREVIOUS = 70, PLAY = 90, NEXT = 110, REPEAT = 130;
    private static final int BAR_LEFT = 32, BAR_RIGHT = WIDTH - 32;
    private static final int VOLUME_LEFT = 58, VOLUME_RIGHT = 122;

    static class State {
        boolean found;
        boolean playing;
        boolean shuffle;
        int repeat; // 0 off, 1 this song, 2 the list
        long position;
        long duration;
        int volume = -1; // -1 while unknown
        String title = "";
        String artist = "";
        transient long received;
    }

    static volatile State state = new State();
    private static Process process;
    private static PrintWriter input;
    private static int failures;
    private static long retryAt;

    static void init() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bluesskyblockclues", "music"), (graphics, delta) -> {
            if (Settings.get().music && !Hud.editing() && Minecraft.getInstance().player != null) drawHud(graphics);
        });
        // With chat or an inventory open you can click the buttons
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!clickable(screen)) return;
            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> {
                if (Settings.get().music) drawHud(graphics);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (event.button() != 0) return true;
                draggingVolume = overVolume(event.x(), event.y(), s.width, s.height);
                return !click(event.x(), event.y(), s.width, s.height);
            });
            ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dragX, dragY) -> {
                if (!draggingVolume) return true;
                setVolume(volumeAt((event.x() - Hud.x("music", s.width)) / (Hud.percent("music") / 100f)));
                return false;
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
                draggingVolume = false;
                return true;
            });
            // Scrolling over the player turns it up and down
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) -> {
                if (!over(mouseX, mouseY, s.width, s.height) || state.volume < 0 || vertical == 0) return true;
                setVolume(state.volume + (vertical > 0 ? 5 : -5));
                return false;
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> keepRunning());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> stop());
    }

    private static boolean clickable(Screen screen) {
        return screen instanceof ChatScreen || screen instanceof AbstractContainerScreen<?>;
    }

    static boolean supported() {
        return System.getProperty("os.name").startsWith("Windows");
    }

    private static void keepRunning() {
        if (!Settings.get().music || !supported()) {
            failures = 0;
            stop();
            return;
        }
        if (process != null && process.isAlive()) return;
        if (failures >= 3 || System.currentTimeMillis() < retryAt) return;
        failures++;
        retryAt = System.currentTimeMillis() + 5000;
        start();
    }

    private static void start() {
        try {
            Path script = FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues-spotify.ps1");
            try (InputStream in = Music.class.getResourceAsStream("/assets/bluesskyblockclues/music/spotify.ps1")) {
                Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
            }
            process = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy",
                    "Bypass", "-File", script.toString()).redirectErrorStream(true).start();
            input = new PrintWriter(process.getOutputStream(), true, StandardCharsets.UTF_8);
            Process running = process;
            Thread reader = new Thread(() -> read(running), "bluesskyblockclues-spotify");
            reader.setDaemon(true);
            reader.start();
        } catch (IOException e) {
            System.out.println("[BluesSkyblockClues] Couldn't start the Spotify player: " + e);
        }
    }

    private static void read(Process running) {
        Gson gson = new Gson();
        try (BufferedReader out = new BufferedReader(
                new InputStreamReader(running.getInputStream(), StandardCharsets.UTF_8))) {
            for (String line; (line = out.readLine()) != null; ) {
                if (!line.startsWith("{")) {
                    System.out.println("[BluesSkyblockClues] spotify: " + line);
                    continue;
                }
                State next = gson.fromJson(line, State.class);
                next.received = System.currentTimeMillis();
                state = next;
                failures = 0;
            }
        } catch (IOException | RuntimeException e) {
            System.out.println("[BluesSkyblockClues] Spotify player stopped: " + e);
        }
    }

    private static void stop() {
        if (process == null) return;
        // Closing its input ends the script
        input.close();
        process.destroy();
        process = null;
        state = new State();
    }

    private static boolean draggingVolume;
    private static final java.util.Map<String, Identifier> ICONS = new java.util.HashMap<>();

    private static boolean over(double mouseX, double mouseY, int screenWidth, int screenHeight) {
        if (!Settings.get().music) return false;
        float scale = Hud.percent("music") / 100f;
        double x = (mouseX - Hud.x("music", screenWidth)) / scale;
        double y = (mouseY - Hud.y("music", screenHeight)) / scale;
        return x >= 0 && y >= 0 && x < WIDTH && y < HEIGHT;
    }

    private static boolean overVolume(double mouseX, double mouseY, int screenWidth, int screenHeight) {
        if (!over(mouseX, mouseY, screenWidth, screenHeight)) return false;
        double y = (mouseY - Hud.y("music", screenHeight)) / (Hud.percent("music") / 100f);
        double x = (mouseX - Hud.x("music", screenWidth)) / (Hud.percent("music") / 100f);
        return y >= 46 && x >= VOLUME_LEFT - 3 && x <= VOLUME_RIGHT + 3;
    }

    private static int volumeAt(double x) {
        return (int) Math.round((x - VOLUME_LEFT) * 100 / (VOLUME_RIGHT - VOLUME_LEFT));
    }

    public static void setVolume(int percent) {
        State now = state;
        int wanted = Math.clamp(percent, 0, 100);
        if (now.volume < 0 || now.volume == wanted) return;
        // Show it straight away, the next report confirms it
        now.volume = wanted;
        send("volume " + wanted);
    }

    static void send(String command) {
        if (process != null && process.isAlive()) input.println(command);
    }

    public static void playPause() {
        send("playpause");
    }

    public static void next() {
        send("next");
    }

    public static void previous() {
        send("previous");
    }

    public static void shuffle() {
        send("shuffle " + !state.shuffle);
    }

    // Off, then the list, then this song
    public static void repeat() {
        send("repeat " + switch (state.repeat) {
            case 0 -> 2;
            case 2 -> 1;
            default -> 0;
        });
    }

    private static long position(State now) {
        long at = now.position + (now.playing ? System.currentTimeMillis() - now.received : 0);
        return Math.clamp(at, 0, Math.max(0, now.duration));
    }

    // True if the click was on the player
    static boolean click(double mouseX, double mouseY, int screenWidth, int screenHeight) {
        if (!Settings.get().music) return false;
        float scale = Hud.percent("music") / 100f;
        double x = (mouseX - Hud.x("music", screenWidth)) / scale;
        double y = (mouseY - Hud.y("music", screenHeight)) / scale;
        if (x < 0 || y < 0 || x >= WIDTH || y >= HEIGHT) return false;
        State now = state;
        if (y >= 13 && y < 31) {
            if (Math.abs(x - SHUFFLE) <= 8) shuffle();
            else if (Math.abs(x - PREVIOUS) <= 8) previous();
            else if (Math.abs(x - PLAY) <= 9) playPause();
            else if (Math.abs(x - NEXT) <= 8) next();
            else if (Math.abs(x - REPEAT) <= 8) repeat();
        } else if (y >= 46) {
            if (x >= VOLUME_LEFT - 3 && x <= VOLUME_RIGHT + 3) setVolume(volumeAt(x));
        } else if (y >= 34 && x >= BAR_LEFT && x <= BAR_RIGHT && now.duration > 0) {
            send("seek " + (long) ((x - BAR_LEFT) / (BAR_RIGHT - BAR_LEFT) * now.duration));
        }
        return true;
    }

    private static void drawHud(GuiGraphicsExtractor graphics) {
        int x = Hud.x("music", graphics.guiWidth());
        int y = Hud.y("music", graphics.guiHeight());
        Hud.scaled(graphics, "music", x, y, () -> draw(graphics, x, y, state));
    }

    static void draw(GuiGraphicsExtractor graphics, int x, int y, State now) {
        Font font = Minecraft.getInstance().font;
        int on = Colors.argb("music");
        graphics.fill(x, y, x + WIDTH, y + HEIGHT, 0xE6000000);

        String title = !supported() ? "Spotify player needs Windows"
                : !now.found ? "Open Spotify and play something"
                : now.artist.isEmpty() ? now.title : now.title + " - " + now.artist;
        if (font.width(title) > WIDTH - 8) title = font.plainSubstrByWidth(title, WIDTH - 14) + "...";
        graphics.centeredText(font, title, x + WIDTH / 2, y + 3, 0xFFFFFFFF);

        int middle = y + 22;
        icon(graphics, "shuffle", x + SHUFFLE, middle, 12, now.shuffle ? on : 0xFFB3B3B3);
        icon(graphics, "previous", x + PREVIOUS, middle, 12, 0xFFB3B3B3);
        icon(graphics, "circle", x + PLAY, middle, 16, 0xFFFFFFFF);
        icon(graphics, now.playing ? "pause" : "play", x + PLAY, middle, 10, 0xFF000000);
        icon(graphics, "next", x + NEXT, middle, 12, 0xFFB3B3B3);
        icon(graphics, now.repeat == 1 ? "repeat_one" : "repeat", x + REPEAT, middle, 12,
                now.repeat != 0 ? on : 0xFFB3B3B3);
        // The dot under a button that's switched on
        if (now.shuffle) graphics.fill(x + SHUFFLE - 1, middle + 7, x + SHUFFLE + 1, middle + 9, on);
        if (now.repeat != 0) graphics.fill(x + REPEAT - 1, middle + 7, x + REPEAT + 1, middle + 9, on);

        long at = position(now);
        String played = time(at);
        graphics.text(font, played, x + BAR_LEFT - 3 - font.width(played), y + 35, 0xFFB3B3B3, false);
        graphics.text(font, time(now.duration), x + BAR_RIGHT + 4, y + 35, 0xFFB3B3B3, false);
        graphics.fill(x + BAR_LEFT, y + 38, x + BAR_RIGHT, y + 40, 0xFF4D4D4D);
        if (now.duration > 0) {
            int filled = (int) ((BAR_RIGHT - BAR_LEFT) * at / now.duration);
            graphics.fill(x + BAR_LEFT, y + 38, x + BAR_LEFT + filled, y + 40, 0xFFFFFFFF);
        }
        // Volume, once it's known
        if (now.volume >= 0) {
            icon(graphics, "volume", x + VOLUME_LEFT - 8, y + 50, 9, 0xFFB3B3B3);
            graphics.fill(x + VOLUME_LEFT, y + 49, x + VOLUME_RIGHT, y + 51, 0xFF4D4D4D);
            int level = x + VOLUME_LEFT + (VOLUME_RIGHT - VOLUME_LEFT) * now.volume / 100;
            graphics.fill(x + VOLUME_LEFT, y + 49, level, y + 51, on);
            graphics.fill(level - 1, y + 47, level + 1, y + 53, 0xFFFFFFFF);
            graphics.text(font, now.volume + "%", x + VOLUME_RIGHT + 5, y + 46, 0xFFB3B3B3, false);
        }
    }

    private static String time(long millis) {
        long seconds = millis / 1000;
        return seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    private static void icon(GuiGraphicsExtractor graphics, String name, int cx, int cy, int size, int color) {
        Identifier id = ICONS.computeIfAbsent(name,
                n -> Identifier.fromNamespaceAndPath("bluesskyblockclues", "textures/music/" + n + ".png"));
        graphics.blit(RenderPipelines.GUI_TEXTURED, id, cx - size / 2, cy - size / 2, 0, 0, size, size, size, size,
                color);
    }
}
