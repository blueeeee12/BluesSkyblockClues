package blueminingclues.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

// Reads where an inventory window is on screen
public class ScreenPos {
    public static int get(AbstractContainerScreen<?> screen, String name) {
        try {
            var field = AbstractContainerScreen.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.getInt(screen);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
