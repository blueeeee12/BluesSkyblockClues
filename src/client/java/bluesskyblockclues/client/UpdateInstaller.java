package bluesskyblockclues.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;

// Runs on its own after the game: waits for it to close, then puts the new jar over the old one.
// Only the JDK can be used here, and no inner classes, because this one file is copied out alone.
public class UpdateInstaller {
    public static void main(String[] args) throws Exception {
        var game = ProcessHandle.of(Long.parseLong(args[0]));
        if (game.isPresent()) game.get().onExit().get(10, TimeUnit.MINUTES);
        // Removing the jar from before the mod was renamed
        if (args[1].equals("--delete")) {
            Path old = Path.of(args[2]);
            for (int attempt = 0; attempt < 60 && Files.exists(old); attempt++) {
                try {
                    Files.delete(old);
                } catch (IOException e) {
                    Thread.sleep(1000);
                }
            }
            return;
        }
        Path update = Path.of(args[1]);
        Path installed = Path.of(args[2]);
        // Someone who has taken the mod out doesn't want it put back
        if (!Files.exists(installed) || !Files.exists(update)) return;
        Path part = installed.resolveSibling(installed.getFileName() + ".tmp");
        // Windows can hold on to the old jar for a moment
        for (int attempt = 0; attempt < 60; attempt++) {
            try {
                Files.copy(installed, update.resolveSibling("previous.jar"), StandardCopyOption.REPLACE_EXISTING);
                Files.copy(update, part, StandardCopyOption.REPLACE_EXISTING);
                Files.move(part, installed, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                Files.delete(update);
                return;
            } catch (IOException e) {
                Thread.sleep(1000);
            }
        }
        Files.deleteIfExists(part);
    }
}
