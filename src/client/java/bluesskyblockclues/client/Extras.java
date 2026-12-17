// Ether warp range and corpse detection adapted from Skyblocker (LGPL-3.0)
// https://github.com/SkyblockerMod/Skyblocker
package bluesskyblockclues.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class Extras {
    static final Set<String> CORPSE_HELMETS = Set.of(
            "LAPIS_ARMOR_HELMET", "ARMOR_OF_YOG_HELMET", "MINERAL_HELMET", "VANGUARD_HELMET");
    private static final List<Entity> corpses = new ArrayList<>();
    private static final List<Entity> looted = new ArrayList<>();
    // Every corpse loaded around you, seen or not
    static final List<Entity> espCorpses = new ArrayList<>();
    private static boolean gaveNightVision = false;
    private static int ticks = 0;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) return;
            fullbright(client);
            if (++ticks % 5 != 0) return;
            // Corpses are only in the Glacite Mineshafts
            if (Settings.get().corpses && Stats.miningIsland()) findCorpses(client);
            scanCorpses(client);
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());

        // Stop highlighting a corpse once it has been looted
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            var player = Minecraft.getInstance().player;
            if (overlay || player == null) return;
            String text = ChatFormatting.stripFormatting(message.getString()).trim();
            if (!text.matches("[A-Z]+ CORPSE LOOT!.*")) return;
            java.util.stream.Stream.concat(corpses.stream(), espCorpses.stream())
                    .filter(c -> !looted.contains(c))
                    .min((a, b) -> Double.compare(a.distanceToSqr(player), b.distanceToSqr(player)))
                    .ifPresent(looted::add);
        });

        LevelRenderEvents.BEFORE_GIZMOS.register(context -> draw());
    }

    private static void reset() {
        corpses.clear();
        looted.clear();
        espCorpses.clear();
    }

    // Night vision that only exists on your screen
    private static void fullbright(Minecraft client) {
        if (Settings.get().fullbright) {
            if (!client.player.hasEffect(MobEffects.NIGHT_VISION)) {
                client.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, -1, 0, false, false));
                gaveNightVision = true;
            }
        } else if (gaveNightVision) {
            client.player.removeEffect(MobEffects.NIGHT_VISION);
            gaveNightVision = false;
        }
    }

    // Only remembers corpses you have actually seen
    private static void findCorpses(Minecraft client) {
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || corpses.contains(stand)) continue;
            if (stand.hasCustomName() || stand.isInvisible() || stand.showBasePlate()) continue;
            String id = data(stand.getItemBySlot(EquipmentSlot.HEAD)).getStringOr("id", "");
            if (CORPSE_HELMETS.contains(id) && client.player.hasLineOfSight(stand)) corpses.add(stand);
        }
    }

    // Works like the structure scanner: whatever is loaded gets marked, walls or not
    private static void scanCorpses(Minecraft client) {
        espCorpses.clear();
        if (!Settings.get().corpseEsp || !Stats.area().equals("Mineshaft")) return;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) continue;
            if (stand.hasCustomName() || stand.isInvisible() || stand.showBasePlate()) continue;
            if (CORPSE_HELMETS.contains(helmet(stand))) espCorpses.add(stand);
        }
    }

    private static String helmet(Entity corpse) {
        return data(((ArmorStand) corpse).getItemBySlot(EquipmentSlot.HEAD)).getStringOr("id", "");
    }

    private static void drawEsp(Minecraft client, Settings s) {
        Entity nearest = null;
        for (Entity corpse : espCorpses) {
            if (corpse.isRemoved() || looted.contains(corpse)) continue;
            String type;
            int color;
            switch (helmet(corpse)) {
                case "LAPIS_ARMOR_HELMET" -> { type = "Lapis"; color = 0xFF5577FF; }
                case "ARMOR_OF_YOG_HELMET" -> { type = "Umber"; color = 0xFFFFAA33; }
                case "MINERAL_HELMET" -> { type = "Tungsten"; color = 0xFFDDDDDD; }
                default -> { type = "Vanguard"; color = 0xFFFF55FF; }
            }
            if (Settings.get().tightOutlines) Glow.mark(corpse, color);
            else Draw.box(corpse.getBoundingBox(), color, 2, true);
            Markers.mark(corpse.blockPosition(), type + " corpse", color, false);
            if (nearest == null || corpse.distanceToSqr(client.player) < nearest.distanceToSqr(client.player)) {
                nearest = corpse;
            }
        }
        if (nearest != null && s.corpseEspLine) Markers.line(nearest.blockPosition().above(), Colors.argb("corpse"));
    }

    private static void draw() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        Settings s = Settings.get();

        if (s.corpses) {
            for (Entity corpse : corpses) {
                if (corpse.isRemoved() || looted.contains(corpse)) continue;
                Glow.outline(corpse, corpse.getBoundingBox(), Colors.argb("corpse"), true);
                if (s.corpseBeam) {
                    Draw.beam(corpse.getX(), corpse.getY() + 2, corpse.getZ(), Colors.argb("corpseBeam"), true);
                }
            }
        }

        if (s.corpseEsp) drawEsp(client, s);

        if (s.etherwarp) drawEtherwarp(client, s);
    }

    private static void drawEtherwarp(Minecraft client, Settings s) {
        ItemStack held = client.player.getMainHandItem();
        CompoundTag data = data(held);
        boolean conduit = data.getStringOr("id", "").equals("ETHERWARP_CONDUIT");
        boolean merged = data.getIntOr("ethermerge", 0) == 1 && client.options.keyShift.isDown();
        if (!conduit && !merged) return;

        int range = 57 + data.getIntOr("tuned_transmission", 0);
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 eye = client.player.getEyePosition(partial);
        Vec3 end = eye.add(client.player.getViewVector(partial).scale(range));
        BlockHitResult hit = client.level.clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player));
        if (hit.getType() != HitResult.Type.BLOCK) return;

        BlockPos pos = hit.getBlockPos();
        boolean room = isOpen(client, pos.above()) && isOpen(client, pos.above(2));
        // Red means you can't warp there
        Draw.box(new AABB(pos), Colors.argb(room ? "ether" : "etherBlocked"), true);
    }

    private static boolean isOpen(Minecraft client, BlockPos pos) {
        return client.level.getBlockState(pos).getCollisionShape(client.level, pos).isEmpty();
    }

    private static CompoundTag data(ItemStack stack) {
        return Cache.data(stack);
    }
}
