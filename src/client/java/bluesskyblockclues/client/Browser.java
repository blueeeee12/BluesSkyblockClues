package bluesskyblockclues.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

// The player's own web browser: the one they have open right now, or else the one Windows opens links in. There's
// nothing to pick. Brave, Chrome, Edge and other Chromium browsers can draw the video inside the game; any other
// browser (like Firefox) shows it in a small window kept on top instead
public class Browser {
    private static final Set<String> IN_GAME = Set.of("brave", "chrome", "msedge", "vivaldi", "chromium", "thorium");
    // Edge often runs in the background without being open, so it counts last
    private static final String[] OPEN_ORDER = {"brave", "chrome", "firefox", "vivaldi", "opera", "chromium", "thorium", "msedge"};
    private static volatile Path fallback;
    private static volatile boolean looked;
    private static volatile boolean done;
    private static Path running;
    private static long runningAt;

    // Looks up the default browser once, in the background
    static void find() {
        if (looked) return;
        looked = true;
        Thread lookup = new Thread(() -> {
            try {
                fallback = lookUp();
            } finally {
                done = true;
            }
        }, "bluesskyblockclues-browser");
        lookup.setDaemon(true);
        lookup.start();
    }

    // The browser you have open (checked at most every 10 seconds), or your default one. Null if neither is known
    static synchronized Path own() {
        find();
        long now = System.currentTimeMillis();
        if (now - runningAt > 10_000) {
            running = open();
            runningAt = now;
        }
        return running != null ? running : fallback;
    }

    static boolean known() {
        return done || running != null;
    }

    // A browser that's running now, by the order above
    private static Path open() {
        Path[] found = new Path[OPEN_ORDER.length];
        try {
            ProcessHandle.allProcesses().forEach(process -> {
                var command = process.info().command();
                if (command.isEmpty()) return;
                Path path;
                try {
                    path = Path.of(command.get());
                } catch (RuntimeException e) {
                    return;
                }
                String name = name(path);
                for (int i = 0; i < OPEN_ORDER.length; i++) {
                    if (OPEN_ORDER[i].equals(name) && found[i] == null) found[i] = path;
                }
            });
        } catch (RuntimeException e) {
            return null;
        }
        for (Path path : found) if (path != null) return path;
        return null;
    }

    static boolean drawsInGame(Path browser) {
        return browser != null && IN_GAME.contains(name(browser));
    }

    private static String name(Path browser) {
        return browser.getFileName().toString().toLowerCase(Locale.ROOT).replaceFirst("\\.exe$", "");
    }

    // For the menu: which browser, and where the video shows
    static String describe() {
        Path mine = own();
        if (mine == null) return done ? "None open; using one that's installed" : "Looking...";
        String name = switch (name(mine)) {
            case "msedge" -> "Edge";
            case "chrome" -> "Chrome";
            case "brave" -> "Brave";
            case "firefox" -> "Firefox";
            default -> {
                String n = name(mine);
                yield n.isEmpty() ? "Yours" : Character.toUpperCase(n.charAt(0)) + n.substring(1);
            }
        };
        return name + (drawsInGame(mine) ? " (in the game)" : " (in a window)");
    }

    private static Path lookUp() {
        if (!System.getProperty("os.name", "").startsWith("Windows")) return null;
        String base = "HKCU\\Software\\Microsoft\\Windows\\Shell\\Associations\\UrlAssociations\\";
        String progId = null;
        for (String key : new String[] {"https\\UserChoiceLatest", "https\\UserChoice", "http\\UserChoice"}) {
            progId = query(base + key, "/v", "ProgId");
            if (progId != null) break;
        }
        if (progId == null) return null;
        String command = query("HKCR\\" + progId + "\\shell\\open\\command", "/ve");
        if (command == null) return null;
        String exe;
        if (command.startsWith("\"")) {
            int end = command.indexOf('"', 1);
            exe = end > 0 ? command.substring(1, end) : command.substring(1);
        } else {
            int end = command.toLowerCase(Locale.ROOT).indexOf(".exe");
            exe = end > 0 ? command.substring(0, end + 4) : command;
        }
        try {
            Path found = Path.of(exe.trim());
            return Files.isRegularFile(found) ? found : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    // One value from the Windows registry, or null
    private static String query(String key, String... what) {
        try {
            String[] command = new String[3 + what.length];
            command[0] = "reg";
            command[1] = "query";
            command[2] = key;
            System.arraycopy(what, 0, command, 3, what.length);
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            process.waitFor(3, TimeUnit.SECONDS);
            for (String line : out.split("\\R")) {
                int at = line.indexOf("REG_SZ");
                if (at >= 0) {
                    String value = line.substring(at + 6).trim();
                    return value.isEmpty() ? null : value;
                }
            }
        } catch (IOException e) {
            System.out.println("[BluesSkyblockClues] couldn't read the default browser: " + e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return null;
    }
}
