// Adapted from Skyblocker's BackpackPreview (LGPL-3.0)
// https://github.com/SkyblockerMod/Skyblocker
package bluesskyblockclues.client;

import com.mojang.serialization.Codec;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class StoragePreview {
    private static final Pattern ENDER_CHEST = Pattern.compile("Ender Chest.*\\((\\d+)/\\d+\\)");
    private static final Pattern BACKPACK = Pattern.compile("Backpack.*\\(Slot #(\\d+)\\)");
    private static final Identifier TEXTURE =
            Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final Codec<Map<String, List<ItemStack>>> CODEC =
            Codec.unboundedMap(Codec.STRING, ItemStack.OPTIONAL_CODEC.listOf());

    private static final Map<String, List<ItemStack>> saved = new HashMap<>();
    private static boolean loaded = false;
    // Set when going back to Hypixel's own Storage menu, so it isn't swapped out again
    static boolean stayOnce;

    public static void init() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof ContainerScreen chest)) return;
            load();
            String title = chest.getTitle().getString();

            // Remember the items when a storage page is closed
            int page = pageFromTitle(title);
            if (page != -1) {
                ScreenEvents.remove(screen).register(closed -> save(page, chest.getMenu().getContainer()));
            }

            // The Storage menu opens as the storage screen, with every page at once
            if (title.equals("Storage") && Settings.get().previews) {
                if (stayOnce) {
                    stayOnce = false;
                } else {
                    client.execute(() -> {
                        if (client.gui.screen() == chest) client.gui.setScreen(new StorageScreen(chest));
                    });
                }
            }
        });
    }

    static Map<String, List<ItemStack>> pages() {
        if (Minecraft.getInstance().player != null) load();
        return saved;
    }

    static void forget() {
        pages().clear();
        try {
            Files.deleteIfExists(file());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // Ender chest pages are 0-8, backpacks are 9-26
    private static int pageFromTitle(String title) {
        Matcher m = ENDER_CHEST.matcher(title);
        if (m.find()) return Integer.parseInt(m.group(1)) - 1;
        m = BACKPACK.matcher(title);
        if (m.find()) return Integer.parseInt(m.group(1)) + 8;
        return -1;
    }

    private static void draw(ContainerScreen chest, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!Settings.get().previews) return;
        int left = ScreenPos.get(chest, "leftPos");
        int top = ScreenPos.get(chest, "topPos");

        for (Slot slot : chest.getMenu().slots) {
            int x = left + slot.x;
            int y = top + slot.y;
            if (mouseX < x || mouseX >= x + 16 || mouseY < y || mouseY >= y + 16) continue;

            int i = slot.index;
            int page = (i >= 9 && i < 18) ? i - 9 : (i >= 27 && i < 45) ? i - 18 : -1;
            List<ItemStack> items = saved.get(String.valueOf(page));
            if (items != null) drawPreview(graphics, items, mouseX, mouseY);
            return;
        }
    }

    private static void drawPreview(GuiGraphicsExtractor graphics, List<ItemStack> items, int mouseX, int mouseY) {
        int rows = (items.size() + 8) / 9;
        // Left of the cursor so it doesn't cover the tooltip
        int x = mouseX >= 188 ? mouseX - 188 : mouseX + 8;
        int y = Math.max(0, mouseY - 16);

        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0, 0, 176, rows * 18 + 17, 256, 256);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y + rows * 18 + 17, 0, 215, 176, 7, 256, 256);

        var font = Minecraft.getInstance().font;
        for (int i = 0; i < items.size(); i++) {
            int itemX = x + 8 + i % 9 * 18;
            int itemY = y + 18 + i / 9 * 18;
            graphics.item(items.get(i), itemX, itemY);
            graphics.itemDecorations(font, items.get(i), itemX, itemY);
        }
    }

    private static void save(int page, Container container) {
        List<ItemStack> items = new ArrayList<>();
        // The first row is the menu's navigation buttons
        for (int i = 9; i < container.getContainerSize(); i++) {
            items.add(container.getItem(i).copy());
        }
        saved.put(String.valueOf(page), items);
        try {
            NbtIo.write((CompoundTag) CODEC.encodeStart(ops(), saved).getOrThrow(), file());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (Files.exists(file())) {
                saved.putAll(CODEC.parse(ops(), NbtIo.read(file())).getOrThrow());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static RegistryOps<Tag> ops() {
        return Minecraft.getInstance().player.registryAccess().createSerializationContext(NbtOps.INSTANCE);
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues-storage.nbt");
    }
}
