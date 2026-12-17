package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

// Shown once a new version has downloaded: what's new, a link to the release, and restart or ignore
public class UpdateScreen extends Screen {
    private record Area(int x, int y, int w, int h, Runnable run) {}

    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private final boolean restartable;
    private int mouseX;
    private int mouseY;

    public UpdateScreen(Screen parent) {
        super(Component.literal("BluesSkyblockClues update"));
        this.parent = parent;
        this.restartable = Updater.canRestart();
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, int style, Runnable run) {
        Ui.button(g, x, y, w, 18, label, style, mouseX, mouseY);
        areas.add(new Area(x, y, w, 18, run));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        areas.clear();
        int w = Math.min(300, width - 20);
        int textW = w - 24;
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.addAll(font.split(Component.literal("BluesSkyblockClues " + Updater.readyVersion
                + " is downloaded. It goes in when the game closes" + (restartable ? ", so restart to use it now." : ".")), textW));
        // The first few lines of what changed
        List<FormattedCharSequence> notes = new ArrayList<>();
        for (String line : Updater.readyNotes.split("\\R")) {
            if (line.isBlank() || line.startsWith("## ") || line.startsWith("Version ")) continue;
            notes.addAll(font.split(Component.literal(line.replaceFirst("^- ", "\u2022 ")), textW));
        }
        int maxNotes = Math.max(0, (height - 150) / 10);
        boolean more = notes.size() > maxNotes;
        if (more) notes = notes.subList(0, maxNotes);
        int h = 26 + 8 + lines.size() * 10 + (notes.isEmpty() ? 0 : 8 + notes.size() * 10 + (more ? 10 : 0)) + 36;
        int x = (width - w) / 2;
        int y = (height - h) / 2;
        Ui.panel(g, x, y, w, h, "Update ready");
        int ly = y + 34;
        for (var line : lines) {
            g.text(font, line, x + 12, ly, 0xFFFFFFFF, false);
            ly += 10;
        }
        if (!notes.isEmpty()) {
            ly += 8;
            for (var line : notes) {
                g.text(font, line, x + 12, ly, 0xFFB8B8B8, false);
                ly += 10;
            }
            if (more) {
                g.text(font, "...and more on GitHub", x + 12, ly, 0xFF8A8A8A, false);
                ly += 10;
            }
        }
        int by = y + h - 28;
        int bw = (w - 24 - 12) / 3;
        button(g, x + 12, by, bw, "View on GitHub", Ui.PLAIN, () -> ConfirmLinkScreen.confirmLinkNow(this, Updater.readyPage));
        button(g, x + 12 + bw + 6, by, bw, "Ignore", Ui.PLAIN, this::onClose);
        button(g, x + 12 + 2 * (bw + 6), by, bw, restartable ? "Restart game" : "Close game", Ui.ON, Updater::restart);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0) {
            for (Area a : areas) {
                if (Ui.over(event.x(), event.y(), a.x(), a.y(), a.w(), a.h())) {
                    a.run().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
