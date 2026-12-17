package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

// The outfit from the armor customizer, saved in your settings: for each slot the SkyBlock item, a material
// that turns it into another kind of armor, a dye, a trim and glint. Only your own screen ever sees it
public class Outfit {
    static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
    static final String[] MATERIALS = {"Item's own", "Leather", "Chainmail", "Iron", "Gold", "Diamond", "Netherite",
            "Copper", "Turtle"};
    private static final String[] MATERIAL_IDS = {"", "leather", "chainmail", "iron", "golden", "diamond", "netherite",
            "copper", "turtle"};
    private static final String[] PIECES = {"helmet", "chestplate", "leggings", "boots"};

    private static ItemStack[] cache;
    private static Object cacheLevel;

    // Call after any change, so the next look builds the items again
    static void changed() {
        cache = null;
        heldShown = null;
        Settings.save();
    }

    static ItemStack stack(int i) {
        var level = Minecraft.getInstance().level;
        if (cache == null || cacheLevel != level) {
            cache = new ItemStack[5];
            cacheLevel = level;
        }
        if (cache[i] == null) cache[i] = build(i);
        return cache[i];
    }

    // The vanilla armor piece of a material, or null when there isn't one (a turtle chestplate)
    static Item vanilla(int material, int slot) {
        if (material <= 0 || slot > 3) return null;
        String id = MATERIAL_IDS[material] + "_" + PIECES[slot];
        return BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(id)).orElse(null);
    }

    private static ItemStack build(int i) {
        Settings s = Settings.get();
        String id = s.outfitItems[i];
        Item swap = vanilla(s.outfitMaterials[i], i);
        ItemStack stack;
        if (swap != null) {
            stack = new ItemStack(swap);
        } else if (id != null && Recipes.lookup(id) != null) {
            stack = Icons.of(Recipes.lookup(id)).copy();
        } else {
            return ItemStack.EMPTY;
        }
        try {
            if (s.outfitDyes[i] != null) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(s.outfitDyes[i]));
            glint(stack, s.outfitGlint[i]);
            Holder<TrimPattern> pattern = holder(Registries.TRIM_PATTERN, s.outfitTrims[i]);
            Holder<TrimMaterial> color = holder(Registries.TRIM_MATERIAL, s.outfitTrimColors[i]);
            if (pattern != null && color != null && i < 4) stack.set(DataComponents.TRIM, new ArmorTrim(color, pattern));
        } catch (RuntimeException e) {
            // An item that can't take one of these still shows
        }
        return stack;
    }

    private static <T> Holder<T> holder(ResourceKey<net.minecraft.core.Registry<T>> registry, String id) {
        var level = Minecraft.getInstance().level;
        if (level == null || id == null || id.isEmpty()) return null;
        return level.registryAccess().lookupOrThrow(registry)
                .get(ResourceKey.create(registry, Identifier.parse(id))).map(h -> (Holder<T>) h).orElse(null);
    }

    // Every trim pattern or trim material the game knows, by id
    static List<String> choices(ResourceKey<? extends net.minecraft.core.Registry<?>> registry) {
        List<String> out = new ArrayList<>();
        var level = Minecraft.getInstance().level;
        if (level == null) return out;
        level.registryAccess().lookupOrThrow(registry).listElements()
                .forEach(ref -> out.add(ref.key().identifier().toString()));
        out.sort(null);
        return out;
    }

    static String nameOf(String id) {
        if (id == null || id.isEmpty()) return "None";
        String path = id.substring(id.indexOf(':') + 1).replace('_', ' ');
        return Character.toUpperCase(path.charAt(0)) + path.substring(1);
    }

    static boolean isHead(ItemStack stack) {
        return stack.is(Items.PLAYER_HEAD);
    }

    static final String[] GLINTS = {"Glint: auto", "Glint: on", "Glint: off"};

    // 0 leaves the item as it is, 1 adds the enchanted shine, 2 takes it away
    private static void glint(ItemStack stack, int mode) {
        if (mode == 1) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        else if (mode == 2) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
    }

    // ---- The item in your hand ----

    static boolean heldChanged() {
        Settings s = Settings.get();
        return s.outfitItems[4] != null || !s.heldName.isBlank() || s.outfitDyes[4] != null || s.outfitGlint[4] != 0;
    }

    // Your name for the held item, with & color codes like &6Golden &lSword
    static net.minecraft.network.chat.Component heldName() {
        String name = Settings.get().heldName;
        if (name.isBlank()) return null;
        return net.minecraft.network.chat.Component.literal(name.replace('&', '\u00a7'))
                .withStyle(style -> style.withItalic(false));
    }

    private static ItemStack heldFrom;
    private static ItemStack heldShown;

    // What the item in your hand looks like with your changes: another item's look if you picked one, your name,
    // dye and glint. Returns the same item when nothing is changed
    static ItemStack held(ItemStack real) {
        if (!heldChanged() || real.isEmpty()) return real;
        if (real == heldFrom && heldShown != null && cache != null) return heldShown;
        Settings s = Settings.get();
        ItemStack shown = s.outfitItems[4] != null ? stack(4).copy() : real.copy();
        if (shown.isEmpty()) shown = real.copy();
        try {
            var name = heldName();
            if (name != null) shown.set(DataComponents.CUSTOM_NAME, name);
            if (s.outfitDyes[4] != null) shown.set(DataComponents.DYED_COLOR, new DyedItemColor(s.outfitDyes[4]));
            glint(shown, s.outfitGlint[4]);
        } catch (RuntimeException e) {
            // Shown without that change
        }
        heldFrom = real;
        heldShown = shown;
        return shown;
    }

    // The name on your real held item, for tooltips and the name above the hotbar
    public static net.minecraft.network.chat.Component nameFor(ItemStack stack) {
        var player = Minecraft.getInstance().player;
        if (player == null || !Settings.get().wearOutfit || stack != player.getMainHandItem() || stack.isEmpty()) return null;
        return heldName();
    }

    // First person: the item drawn in your hand
    public static ItemStack inHand(ItemStack stack) {
        var player = Minecraft.getInstance().player;
        if (player == null || !Settings.get().wearOutfit || stack != player.getMainHandItem()) return stack;
        return held(stack);
    }

    // Third person and the inventory model: your armor and held item swapped for the outfit
    static void dress(net.minecraft.world.entity.LivingEntity entity, net.minecraft.client.renderer.entity.state.AvatarRenderState state) {
        var resolver = Minecraft.getInstance().getItemModelResolver();
        for (int i = 0; i < 4; i++) {
            ItemStack stack = stack(i);
            if (stack.isEmpty()) continue;
            switch (i) {
                case 0 -> {
                    if (isHead(stack)) {
                        state.headEquipment = ItemStack.EMPTY;
                        state.headItem.clear();
                        state.wornHeadType = net.minecraft.world.level.block.SkullBlock.Types.PLAYER;
                        state.wornHeadProfile = stack.get(DataComponents.PROFILE);
                    } else if (stack.has(DataComponents.EQUIPPABLE)) {
                        state.headEquipment = stack;
                        state.headItem.clear();
                        state.wornHeadType = null;
                        state.wornHeadProfile = null;
                    } else {
                        state.headEquipment = ItemStack.EMPTY;
                        state.wornHeadType = null;
                        state.wornHeadProfile = null;
                        resolver.updateForLiving(state.headItem, stack, net.minecraft.world.item.ItemDisplayContext.HEAD, entity);
                    }
                }
                case 1 -> state.chestEquipment = stack;
                case 2 -> state.legsEquipment = stack;
                default -> state.feetEquipment = stack;
            }
        }
        if (heldChanged()) {
            ItemStack real = entity.getMainHandItem();
            ItemStack shown = held(real);
            if (shown != real) {
                boolean right = state.mainArm == net.minecraft.world.entity.HumanoidArm.RIGHT;
                resolver.updateForLiving(right ? state.rightHandItemState : state.leftHandItemState, shown,
                        right ? net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                                : net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND, entity);
                if (right) state.rightHandItemStack = shown;
                else state.leftHandItemStack = shown;
            }
        }
    }
}
