// Color variants of swappable SkyBlock skins, from the NotEnoughUpdates repo's animatedskulls.json (MIT, Moulberry)
package bluesskyblockclues.client;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.google.common.collect.ImmutableMultimap;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

// Skins like Glacial Divan or Blazing Crimson come in many colors. Each color is its own head texture, picked in
// the armor customizer instead of tinting the skin
public class SkinVariants {
    record Variant(String id, String name, String skin) {}
    record Family(String name, List<Variant> variants) {}

    private static Map<String, Family> families;
    private static final Map<String, Variant> byId = new HashMap<>();
    private static final Map<String, ItemStack> heads = new HashMap<>();

    private static void load() {
        if (families != null) return;
        families = new HashMap<>();
        try (var in = SkinVariants.class.getResourceAsStream("/assets/bluesskyblockclues/data/skinvariants.json")) {
            for (var e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().entrySet()) {
                var o = e.getValue().getAsJsonObject();
                List<Variant> list = new ArrayList<>();
                for (var v : o.getAsJsonArray("variants")) {
                    var vo = v.getAsJsonObject();
                    Variant variant = new Variant(vo.get("id").getAsString(), vo.get("name").getAsString(), vo.get("skin").getAsString());
                    list.add(variant);
                    byId.put(variant.id(), variant);
                }
                families.put(e.getKey(), new Family(o.get("name").getAsString(), list));
            }
        } catch (Exception e) {
            System.out.println("[BluesSkyblockClues] Couldn't load skin variants: " + e);
        }
    }

    // The skin family for a slot: the look's skin, or the skin on the real item, or the real item itself
    static String familyFor(Settings.Look look, ItemStack real) {
        load();
        if (look != null && look.item != null && families.containsKey(look.item)) return look.item;
        if (!real.isEmpty()) {
            var data = Cache.data(real);
            String skin = data.getStringOr("skin", "");
            if (families.containsKey(skin)) return skin;
            String id = data.getStringOr("id", "");
            if (families.containsKey(id)) return id;
        }
        return null;
    }

    static Family family(String base) {
        load();
        return base == null ? null : families.get(base);
    }

    static Variant variant(String id) {
        load();
        return id == null ? null : byId.get(id);
    }

    // Puts a variant's texture on a head
    static void apply(ItemStack head, Variant variant) {
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + variant.skin() + "\"}}}";
        String value = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", value)));
        UUID uuid = UUID.nameUUIDFromBytes(variant.skin().getBytes(StandardCharsets.UTF_8));
        head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(uuid, "skin", properties)));
    }

    // A head showing a variant, for the picker
    static ItemStack icon(Family family, Variant variant) {
        return heads.computeIfAbsent(variant.id(), k -> {
            ItemStack head = new ItemStack(Items.PLAYER_HEAD);
            apply(head, variant);
            head.set(DataComponents.CUSTOM_NAME, Component.literal(family.name() + " (" + variant.name() + ")"));
            return head;
        });
    }
}
