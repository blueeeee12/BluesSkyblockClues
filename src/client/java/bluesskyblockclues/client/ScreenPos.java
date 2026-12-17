package bluesskyblockclues.client;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

// Reads where an inventory window is on screen
public class ScreenPos {
    private static final Map<String, Field> FIELDS = new HashMap<>();

    public static int get(AbstractContainerScreen<?> screen, String name) {
        try {
            Field field = FIELDS.get(name);
            if (field == null) {
                field = AbstractContainerScreen.class.getDeclaredField(name);
                field.setAccessible(true);
                FIELDS.put(name, field);
            }
            return field.getInt(screen);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
