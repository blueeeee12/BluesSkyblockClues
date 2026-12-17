package bluesskyblockclues.client;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.serialization.Dynamic;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;

// What SkyBlock items look like in the recipe menu. The item data is written for Minecraft 1.8, so the item ids go
// through Minecraft's own upgrader for old worlds. Heads get their skins, leather its color, and when Hypixel's
// resource pack is loaded, items with their own texture in it use that
public class Icons {
    private static final Map<String, ItemStack> cache = new HashMap<>();
    private static final Map<String, Item> legacy = new HashMap<>();
    private static final Identifier MISSING = Identifier.fromNamespaceAndPath("bluesskyblockclues", "no_such_model");

    static ItemStack of(Recipes.Item item) {
        if (item == null) return new ItemStack(Items.PAPER);
        String model = item.model() == null ? "" : item.model();
        boolean packModel = !model.isEmpty() && !model.startsWith("minecraft:") && loaded(model);
        return cache.computeIfAbsent(item.id() + (packModel ? "|pack" : ""), k -> build(item, model, packModel));
    }

    private static ItemStack build(Recipes.Item item, String model, boolean packModel) {
        Item base = null;
        if (model.startsWith("minecraft:")) {
            Identifier key = Identifier.tryParse(model);
            if (key != null) base = BuiltInRegistries.ITEM.getOptional(key).orElse(null);
        }
        if (base == null) base = legacy(item.icon(), item.dm());
        ItemStack stack = new ItemStack(base);
        try {
            if (packModel) stack.set(DataComponents.ITEM_MODEL, Identifier.parse(model));
            String skin = item.skin();
            if (skin != null && !skin.isEmpty() && stack.is(Items.PLAYER_HEAD)) {
                PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", skin)));
                UUID uuid = UUID.nameUUIDFromBytes(skin.getBytes(StandardCharsets.UTF_8));
                stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(uuid, "bsc", properties)));
            }
            if (item.dye() >= 0) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(item.dye()));
            if (item.glint()) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        } catch (RuntimeException e) {
            // A plain icon is better than none
        }
        return stack;
    }

    // Whether a resource pack (Hypixel's) has this item model
    private static boolean loaded(String model) {
        Identifier key = Identifier.tryParse(model);
        if (key == null) return false;
        var models = Minecraft.getInstance().getModelManager();
        return models.getItemModel(key) != models.getItemModel(MISSING);
    }

    // Runs the upgrader once so its first real use is quick. Nothing is kept, so it's safe on another thread
    static void warm() {
        try {
            CompoundTag tag = new CompoundTag();
            tag.putString("id", "minecraft:skull");
            tag.putShort("Damage", (short) 3);
            tag.putByte("Count", (byte) 1);
            DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, tag), 99,
                    SharedConstants.getCurrentVersion().dataVersion().version());
        } catch (RuntimeException e) {
            // It'll start when it's needed instead
        }
    }

    // "minecraft:skull" with damage 3 is a player head today, "minecraft:dye" with 4 is lapis, and so on
    static Item legacy(String id, int damage) {
        if (id == null || id.isEmpty()) return Items.PAPER;
        String full = id.contains(":") ? id : "minecraft:" + id;
        return legacy.computeIfAbsent(full + "." + damage, k -> {
            try {
                CompoundTag tag = new CompoundTag();
                tag.putString("id", full);
                tag.putShort("Damage", (short) damage);
                tag.putByte("Count", (byte) 1);
                Dynamic<Tag> fixed = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, tag),
                        99, SharedConstants.getCurrentVersion().dataVersion().version());
                Identifier key = Identifier.tryParse(fixed.get("id").asString("minecraft:paper"));
                if (key != null) {
                    var found = BuiltInRegistries.ITEM.getOptional(key);
                    if (found.isPresent() && found.get() != Items.AIR) return found.get();
                }
            } catch (RuntimeException e) {
                System.out.println("[BluesSkyblockClues] Couldn't update the old item id " + full + ": " + e);
            }
            Identifier key = Identifier.tryParse(full);
            return key == null ? Items.PAPER : BuiltInRegistries.ITEM.getOptional(key).filter(i -> i != Items.AIR).orElse(Items.PAPER);
        });
    }
}
