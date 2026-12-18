package bluesskyblockclues.client;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

// The texture id of a player head's skin: the last part of its textures.minecraft.net address, or "" if it has none
public class Skins {
    public static String hash(ItemStack stack) {
        var profile = stack.get(DataComponents.PROFILE);
        if (profile == null) return "";
        try {
            for (var property : profile.partialProfile().properties().get("textures")) {
                String json = new String(Base64.getDecoder().decode(property.value()), StandardCharsets.UTF_8);
                int at = json.indexOf("/texture/");
                if (at < 0) continue;
                int end = at + 9;
                while (end < json.length() && Character.isLetterOrDigit(json.charAt(end))) end++;
                return json.substring(at + 9, end);
            }
        } catch (RuntimeException e) {
            // A broken skin is just no skin
        }
        return "";
    }
}
