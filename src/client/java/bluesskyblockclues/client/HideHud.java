package bluesskyblockclues.client;

import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;

// Hides parts of the normal HUD
public class HideHud {
    public static void init() {
        hide(VanillaHudElements.ARMOR_BAR, () -> Settings.get().noArmorBar);
        hide(VanillaHudElements.FOOD_BAR, () -> Settings.get().noFoodBar);
        hide(VanillaHudElements.BOSS_BAR, () -> Settings.get().noBossBar);
        hide(VanillaHudElements.MOB_EFFECTS, () -> Settings.get().noEffects);
        hide(VanillaHudElements.HELD_ITEM_TOOLTIP, () -> Settings.get().noItemName);
        hide(VanillaHudElements.MISC_OVERLAYS, () -> Settings.get().noOverlays);
    }

    private static void hide(Identifier id, BooleanSupplier hidden) {
        HudElementRegistry.replaceElement(id, original -> (graphics, delta) -> {
            if (!hidden.getAsBoolean()) original.extractRenderState(graphics, delta);
        });
    }
}
