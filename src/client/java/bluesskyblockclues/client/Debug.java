package bluesskyblockclues.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;

// Writes what's around you to a file, so a feature that guesses wrong can be fixed from real names
public class Debug {
    static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("bluesskyblockclues").resolve("debug-dump.txt");
    }

    static void dump() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        List<String> out = new ArrayList<>();
        out.add("BluesSkyblockClues dump " + Instant.now());
        out.add("You are at " + client.player.blockPosition().toShortString());
        out.add("");
        out.add("Scoreboard:");
        for (String line : Markers.sidebar()) out.add("  " + line);
        out.add("");
        ItemStack held = client.player.getMainHandItem();
        out.add("In hand: " + ChatFormatting.stripFormatting(held.getHoverName().getString()));
        var lore = held.get(DataComponents.LORE);
        if (lore != null) lore.lines().forEach(line -> out.add("  " + ChatFormatting.stripFormatting(line.getString())));
        out.add("");
        // The last menu you closed, with each character of its title as a code, to see hidden ones
        String title = ChestProfit.lastTitle;
        StringBuilder codes = new StringBuilder();
        title.codePoints().forEach(c -> codes.append(String.format("%04X ", c)));
        out.add("Last menu closed: '" + ChatFormatting.stripFormatting(title) + "' read as '"
                + Ui.title(Component.literal(title)) + "'");
        out.add("  title characters: " + codes.toString().trim());
        out.addAll(ChestProfit.lastItems);
        out.add("");
        out.add("Everything within 40 blocks (distance, type, name, helmet):");
        List<Entity> near = new ArrayList<>();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity != client.player && entity.distanceToSqr(client.player) < 40 * 40) near.add(entity);
        }
        near.sort((a, b) -> Double.compare(a.distanceToSqr(client.player), b.distanceToSqr(client.player)));
        for (Entity entity : near) {
            String type = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
            String name = entity.getCustomName() == null ? "" : ChatFormatting.stripFormatting(entity.getCustomName().getString());
            String helmet = "";
            if (entity instanceof ArmorStand stand) {
                ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
                helmet = head.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(head.getItem()) + " "
                        + ChatFormatting.stripFormatting(head.getHoverName().getString());
                String skin = Skins.hash(head);
                if (!skin.isEmpty()) helmet += " skin " + skin;
            }
            out.add(String.format("  %.1f  %s  '%s'  %s  at %.1f %.1f %.1f%s", Math.sqrt(entity.distanceToSqr(client.player)), type, name,
                    helmet, entity.getX(), entity.getY(), entity.getZ(), entity.isInvisible() ? "  invisible" : ""));
        }
        out.add("");

        // The column of blocks at the middle of the dungeon room you're in, from the top down
        int cellX = Math.floorDiv(client.player.getBlockX() + 200, 32);
        int cellZ = Math.floorDiv(client.player.getBlockZ() + 200, 32);
        int cx = -200 + cellX * 32 + 15;
        int cz = -200 + cellZ * 32 + 15;
        out.add("Dungeon room cell " + cellX + "," + cellZ + " middle " + cx + "," + cz + " (blocks from y 140 down to 12):");
        String last = null;
        int from = 140;
        for (int y = 140; y >= 11; y--) {
            String block = y < 12 ? "end" : BuiltInRegistries.BLOCK.getKey(client.level.getBlockState(new BlockPos(cx, y, cz)).getBlock()).toString();
            if (last != null && !block.equals(last)) {
                out.add("  y " + from + " to " + (y + 1) + ": " + last);
                from = y;
            }
            last = block;
        }
        out.add("");
        out.addAll(SecretRoutes.describe());
        out.add("");
        out.add("Door spots at y 69 (wither doors are coal blocks, blood doors red terracotta):");
        for (int room = 0; room < 6; room++) {
            for (int gap = 0; gap < 5; gap++) {
                doorLine(client, out, -200 + 32 * gap + 31, -200 + 32 * room + 15);
                doorLine(client, out, -200 + 32 * room + 15, -200 + 32 * gap + 31);
            }
        }
        try {
            Files.createDirectories(file().getParent());
            Files.write(file(), out);
            client.player.sendSystemMessage(Component.literal("[BluesSkyblockClues] Saved what's around you to " + file()).withStyle(ChatFormatting.GREEN));
        } catch (IOException e) {
            client.player.sendSystemMessage(Component.literal("[BluesSkyblockClues] Couldn't save it: " + e.getMessage()).withStyle(ChatFormatting.RED));
        }
    }

    private static void doorLine(Minecraft client, List<String> out, int x, int z) {
        BlockPos pos = new BlockPos(x, 69, z);
        if (!client.level.hasChunkAt(pos)) return;
        String block = BuiltInRegistries.BLOCK.getKey(client.level.getBlockState(pos).getBlock()).toString();
        if (!block.equals("minecraft:air")) out.add("  " + x + " 69 " + z + ": " + block);
    }
}
