package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

// Custom looks from the armor customizer. Each look belongs to one SkyBlock item, by the item's own id (its uuid),
// so every set keeps its own look and swapping armor or weapons swaps the look too. Things without an id (and an
// empty slot) use a look for the slot instead. Only your own screen ever shows any of it
public class Outfit {
    static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
    static final String[] MATERIALS = {"Item's own", "Leather", "Chainmail", "Iron", "Gold", "Diamond", "Netherite",
            "Copper", "Turtle"};
    private static final String[] MATERIAL_IDS = {"", "leather", "chainmail", "iron", "golden", "diamond", "netherite",
            "copper", "turtle"};
    private static final String[] PIECES = {"helmet", "chestplate", "leggings", "boots"};
    static final String[] GLINTS = {"Glint: auto", "Glint: on", "Glint: off"};

    // What each real item looks like with its look, worked out once until something changes
    private static final Map<ItemStack, ItemStack> shownCache = new IdentityHashMap<>();
    private static final ItemStack[] emptyCache = new ItemStack[5];
    private static Object cacheLevel;
    private static boolean migrated;

    static void changed() {
        shownCache.clear();
        java.util.Arrays.fill(emptyCache, null);
        Settings.save();
    }

    // ---- Which look an item uses ----

    static String uuid(ItemStack stack) {
        return stack.isEmpty() ? "" : Cache.data(stack).getStringOr("uuid", "");
    }

    static String key(ItemStack real, int slot) {
        String id = uuid(real);
        return id.isEmpty() ? "slot:" + slot : id;
    }

    // What's in one of your slots right now
    static ItemStack worn(int slot) {
        var player = Minecraft.getInstance().player;
        return player == null ? ItemStack.EMPTY : player.getItemBySlot(SLOTS[slot]);
    }

    static Settings.Look peek(int slot) {
        migrate();
        return Settings.get().itemLooks.get(key(worn(slot), slot));
    }

    // The look for what's in this slot, made if there isn't one yet
    static Settings.Look edit(int slot) {
        migrate();
        return Settings.get().itemLooks.computeIfAbsent(key(worn(slot), slot), k -> new Settings.Look());
    }

    static void clear(int slot) {
        Settings.get().itemLooks.remove(key(worn(slot), slot));
        changed();
    }

    static boolean linked(int slot) {
        return !uuid(worn(slot)).isEmpty();
    }

    // The outfit from before looks were linked to items becomes looks for the slots
    private static void migrate() {
        if (migrated) return;
        migrated = true;
        Settings s = Settings.get();
        boolean any = false;
        for (int i = 0; i < 5; i++) {
            if (s.outfitItems[i] == null && s.outfitDyes[i] == null && s.outfitGlint[i] == 0 && s.outfitMaterials[i] == 0
                    && s.outfitTrims[i] == null && (i < 4 || s.heldName.isBlank())) continue;
            Settings.Look look = new Settings.Look();
            look.item = s.outfitItems[i];
            look.dye = s.outfitDyes[i];
            look.glint = s.outfitGlint[i];
            look.material = s.outfitMaterials[i];
            look.trim = s.outfitTrims[i];
            look.trimColor = s.outfitTrimColors[i];
            if (i == 4) look.name = s.heldName;
            s.itemLooks.putIfAbsent("slot:" + i, look);
            any = true;
        }
        if (any) {
            s.outfitItems = new String[5];
            s.outfitDyes = new Integer[5];
            s.outfitGlint = new int[5];
            s.outfitMaterials = new int[5];
            s.outfitTrims = new String[5];
            s.outfitTrimColors = new String[5];
            s.heldName = "";
            Settings.save();
        }
    }

    // ---- Building the item that's shown ----

    // The vanilla armor piece of a material, or null when there isn't one (a turtle chestplate)
    static Item vanilla(int material, int slot) {
        if (material <= 0 || slot > 3) return null;
        String id = MATERIAL_IDS[material] + "_" + PIECES[slot];
        return BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(id)).orElse(null);
    }

    // The real item as it looks with its look, or the same item when it has none
    static ItemStack shown(ItemStack real, int slot) {
        migrate();
        var looks = Settings.get().itemLooks;
        if (looks.isEmpty()) return real;
        var level = Minecraft.getInstance().level;
        if (cacheLevel != level) {
            cacheLevel = level;
            shownCache.clear();
            java.util.Arrays.fill(emptyCache, null);
        }
        Settings.Look look = looks.get(key(real, slot));
        if (look == null) return real;
        // Right after joining, the item list that other items' looks come from may not be loaded yet. Ask for it and show
        // the real item for now, without remembering that, so the look appears once the list is there
        if (look.item != null && Recipes.lookup(look.item) == null && look.material == 0) {
            if (Recipes.items().isEmpty()) Recipes.ensure();
            return real;
        }
        if (real.isEmpty()) {
            if (emptyCache[slot] == null) emptyCache[slot] = build(look, real, slot);
            return emptyCache[slot];
        }
        if (shownCache.size() > 64) shownCache.clear();
        return shownCache.computeIfAbsent(real, r -> build(look, r, slot));
    }

    private static ItemStack build(Settings.Look look, ItemStack real, int slot) {
        Item swap = vanilla(look.material, slot);
        ItemStack stack;
        if (swap != null) {
            stack = new ItemStack(swap);
        } else if (look.item != null && Recipes.lookup(look.item) != null) {
            stack = Icons.of(Recipes.lookup(look.item)).copy();
        } else if (!real.isEmpty()) {
            stack = real.copy();
        } else {
            return ItemStack.EMPTY;
        }
        try {
            if (look.name != null && !look.name.isBlank()) stack.set(DataComponents.CUSTOM_NAME, NameFormat.parse(look.name));
            if (look.dye != null && !isHead(stack)) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(look.dye));
            // Head skins get the color variant picked for them instead
            SkinVariants.Variant variant = SkinVariants.variant(look.variant);
            if (variant != null && isHead(stack)) {
                boolean named = stack.has(DataComponents.CUSTOM_NAME);
                SkinVariants.apply(stack, variant);
                if (!named) {
                    var family = SkinVariants.family(SkinVariants.familyFor(look, real));
                    if (family != null) stack.set(DataComponents.CUSTOM_NAME, Component.literal(family.name() + " (" + variant.name() + ")"));
                }
            }
            if (look.glint == 1) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            else if (look.glint == 2) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
            Holder<TrimPattern> pattern = holder(Registries.TRIM_PATTERN, look.trim);
            Holder<TrimMaterial> color = holder(Registries.TRIM_MATERIAL, look.trimColor);
            if (pattern != null && color != null && slot < 4) stack.set(DataComponents.TRIM, new ArmorTrim(color, pattern));
        } catch (RuntimeException e) {
            // Shown without that change
        }
        return stack;
    }

    private static <T> Holder<T> holder(ResourceKey<net.minecraft.core.Registry<T>> registry, String id) {
        var level = Minecraft.getInstance().level;
        if (level == null || id == null || id.isEmpty()) return null;
        return level.registryAccess().lookupOrThrow(registry)
                .get(ResourceKey.create(registry, Identifier.parse(id))).map(h -> (Holder<T>) h).orElse(null);
    }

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

    // ---- Where looks show ----

    // Your name for an item, in its tooltip and above the hotbar. The rainbow moves, so it's made fresh each time
    public static Component nameFor(ItemStack stack) {
        Settings s = Settings.get();
        if (!s.wearOutfit || s.itemLooks.isEmpty() || stack.isEmpty()) return null;
        String id = uuid(stack);
        Settings.Look look = null;
        if (!id.isEmpty()) {
            look = s.itemLooks.get(id);
        } else {
            var player = Minecraft.getInstance().player;
            if (player != null) {
                for (int i = 0; i < 5 && look == null; i++) {
                    if (player.getItemBySlot(SLOTS[i]) == stack) look = s.itemLooks.get("slot:" + i);
                }
            }
        }
        if (look == null || look.name == null || look.name.isBlank()) return null;
        return NameFormat.parse(look.name);
    }

    // First person: the item drawn in your hand
    public static ItemStack inHand(ItemStack stack) {
        var player = Minecraft.getInstance().player;
        if (player == null || !Settings.get().wearOutfit || stack != player.getMainHandItem()) return stack;
        return shown(stack, 4);
    }

    // Third person and the inventory model: each worn item and the held item with its look
    static void dress(LivingEntity entity, net.minecraft.client.renderer.entity.state.AvatarRenderState state) {
        if (Settings.get().itemLooks.isEmpty()) return;
        var resolver = Minecraft.getInstance().getItemModelResolver();
        for (int i = 0; i < 4; i++) {
            ItemStack real = entity.getItemBySlot(SLOTS[i]);
            ItemStack stack = shown(real, i);
            if (stack == real) continue;
            switch (i) {
                case 0 -> {
                    if (isHead(stack)) {
                        state.headEquipment = ItemStack.EMPTY;
                        state.headItem.clear();
                        state.wornHeadType = net.minecraft.world.level.block.SkullBlock.Types.PLAYER;
                        state.wornHeadProfile = stack.get(DataComponents.PROFILE);
                    } else if (stack.has(DataComponents.EQUIPPABLE) || stack.isEmpty()) {
                        state.headEquipment = stack;
                        state.headItem.clear();
                        state.wornHeadType = null;
                        state.wornHeadProfile = null;
                    } else {
                        state.headEquipment = ItemStack.EMPTY;
                        state.wornHeadType = null;
                        state.wornHeadProfile = null;
                        resolver.updateForLiving(state.headItem, stack, ItemDisplayContext.HEAD, entity);
                    }
                }
                case 1 -> state.chestEquipment = stack;
                case 2 -> state.legsEquipment = stack;
                default -> state.feetEquipment = stack;
            }
        }
        ItemStack real = entity.getMainHandItem();
        ItemStack shown = shown(real, 4);
        if (shown != real) {
            boolean right = state.mainArm == net.minecraft.world.entity.HumanoidArm.RIGHT;
            resolver.updateForLiving(right ? state.rightHandItemState : state.leftHandItemState, shown,
                    right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND, entity);
            if (right) state.rightHandItemStack = shown;
            else state.leftHandItemStack = shown;
        }
    }
}
