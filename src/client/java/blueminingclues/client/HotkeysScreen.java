package blueminingclues.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class HotkeysScreen extends Screen {
    private static final int WIDTH = 340;
    private static final int ROW = 18;

    private record Area(int x, int y, int w, Runnable click) {}

    // mapping is set for keys that also appear in Minecraft's Controls menu, and gear for the
    // keys used inside the wardrobe menus
    private record Entry(String name, KeyMapping mapping, int gear) {
        Entry(String name, KeyMapping mapping) {
            this(name, mapping, -1);
        }
    }

    private final Screen parent;
    private final List<Area> areas = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private Entry waiting;
    private int scroll = 0;

    public HotkeysScreen(Screen parent) {
        super(Component.literal("Hotkeys"));
        this.parent = parent;
        entries.add(new Entry(Hotkeys.SETTINGS, BlueMiningCluesClient.settingsKey));
        entries.add(new Entry(Hotkeys.LOCK, ItemLocking.lockSlot));
        entries.add(new Entry(Hotkeys.PROTECT, ItemLocking.protectItem));
        entries.add(new Entry(ItemSearch.KEY_NAME, ItemSearch.key));
        entries.add(new Entry(PictureInPicture.RETURN, PictureInPicture.returnKey));
        Hotkeys.features.forEach(f -> entries.add(new Entry(f.name(), null)));
        // Right after the keys that open the menus
        int after = 0;
        while (after < entries.size() && !entries.get(after).name().equals("Open loadouts")) after++;
        for (int i = 0; i < GearKeys.COUNT; i++) {
            entries.add(Math.min(entries.size(), after + 1 + i), new Entry(GearKeys.name(i), null, i));
        }
    }

    private int visible() {
        return Math.max(1, (height - 64) / ROW);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        Settings s = Settings.get();
        int x = (width - WIDTH) / 2;
        int y = 8;
        int text = 0xFF000000 | s.textColor;
        int bottom = y + 26 + visible() * ROW;
        areas.clear();

        graphics.fill(x - 1, y - 1, x + WIDTH + 1, bottom + 19, 0xFF000000 | s.accentColor);
        graphics.fill(x, y, x + WIDTH, bottom + 18, 0xFF000000 | s.panelColor);
        graphics.text(font, title, x + 10, y + 8, text, false);
        button(graphics, x + WIDTH - 24, y + 4, 18, "X", false, this::onClose);

        for (int i = 0; i < visible() && i + scroll < entries.size(); i++) {
            Entry entry = entries.get(i + scroll);
            int rowY = y + 24 + i * ROW;
            boolean on = Hotkeys.enabled(entry.name());
            graphics.text(font, entry.name(), x + 10, rowY + 4, text, false);

            String label = waiting == entry ? "Press a key..." : keyName(entry);
            button(graphics, x + 190, rowY, 100, label, waiting == entry, () -> waiting = entry);
            button(graphics, x + 296, rowY, 34, on ? "ON" : "OFF", on, () -> {
                if (!s.disabledHotkeys.remove(entry.name())) s.disabledHotkeys.add(entry.name());
                Settings.save();
            });
        }
        graphics.centeredText(font, waiting == null ? "Click a key to change it" : "Esc cancels, Delete removes",
                width / 2, bottom + 5, text);
    }

    private String keyName(Entry entry) {
        if (entry.mapping() != null) return entry.mapping().getTranslatedKeyMessage().getString();
        Integer key = entry.gear() < 0 ? Settings.get().hotkeys.get(entry.name())
                : Settings.get().gearBinds[entry.gear()] < 0 ? null : Integer.valueOf(Settings.get().gearBinds[entry.gear()]);
        return key == null ? "None" : InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
    }

    private void bind(Entry entry, int code) {
        if (entry.mapping() != null) {
            entry.mapping().setKey(code < 0 ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(code));
            KeyMapping.resetMapping();
            minecraft.options.save();
        } else if (entry.gear() >= 0) {
            Settings.get().gearBinds[entry.gear()] = code;
        } else if (code < 0) {
            Settings.get().hotkeys.remove(entry.name());
        } else {
            Settings.get().hotkeys.put(entry.name(), code);
        }
        Settings.save();
    }

    private void button(GuiGraphicsExtractor graphics, int x, int y, int w, String label,
                        boolean active, Runnable click) {
        Settings s = Settings.get();
        graphics.fill(x, y, x + w, y + 15, active ? 0xFF000000 | s.accentColor : 0xFF33323D);
        graphics.centeredText(font, font.plainSubstrByWidth(label, w - 4), x + w / 2, y + 4,
                0xFF000000 | s.textColor);
        areas.add(new Area(x, y, w, click));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (waiting == null) return super.keyPressed(event);
        int key = event.key();
        if (key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE) bind(waiting, -1);
        else if (key != InputConstants.KEY_ESCAPE) bind(waiting, key);
        waiting = null;
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        for (Area area : areas) {
            if (event.x() >= area.x() && event.x() < area.x() + area.w()
                    && event.y() >= area.y() && event.y() < area.y() + 15) {
                area.click().run();
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.clamp(scroll - (int) Math.signum(scrollY) * 2, 0, Math.max(0, entries.size() - visible()));
        return true;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
