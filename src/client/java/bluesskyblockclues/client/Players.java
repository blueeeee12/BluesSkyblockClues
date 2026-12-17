package bluesskyblockclues.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemStack;

// How players look on your screen. Nothing here is sent to the server.
public class Players {
    public static final String[] ARMOR_MODES = {"Off", "Just me", "Other players", "Everyone"};

    public static void cycleArmor() {
        Settings s = Settings.get();
        s.hideArmor = (s.hideArmor + 1) % ARMOR_MODES.length;
    }

    public static void apply(Avatar entity, AvatarRenderState state) {
        Settings s = Settings.get();
        boolean me = entity == Minecraft.getInstance().player;
        if (s.hideArmor == 3 || s.hideArmor == (me ? 1 : 2)) {
            // Many SkyBlock helmets are heads, so clear those too
            state.headEquipment = ItemStack.EMPTY;
            state.headItem.clear();
            state.wornHeadType = null;
            state.wornHeadProfile = null;
            if (!s.helmetOnly) {
                state.chestEquipment = ItemStack.EMPTY;
                state.legsEquipment = ItemStack.EMPTY;
                state.feetEquipment = ItemStack.EMPTY;
            }
        }
        // The skin's outer trouser layer would poke through the fitted thigh highs
        if (me && s.thighHighs) {
            state.showLeftPants = false;
            state.showRightPants = false;
        }
        if (me) state.scale *= s.playerSize / 100f;
        // The armor customizer's outfit, worn on your own character
        if (me && s.wearOutfit) Outfit.dress(entity, state);
    }
}
