package bluesskyblockclues.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.sounds.SoundEvents;

public class BluesSkyblockCluesClient implements ClientModInitializer {
    private static final List<String> ABILITIES = List.of(
            "Mining Speed Boost", "Pickobulus", "Maniac Miner",
            "Tunnel Vision", "Gemstone Infusion", "Sheer Force");

    private static boolean openSettings = false;
    static KeyMapping settingsKey;

    // Copies settings saved under the mod's old names, leaving the originals alone. The newest name goes first
    private static final String[] OLD_NAMES = {"one" + "forall", "blue" + "miningclues", "blues" + "miningclues"};

    private static void bringOverOldSettings() {
        Path config = FabricLoader.getInstance().getConfigDir();
        for (String oldName : OLD_NAMES) {
            try (Stream<Path> found = Files.list(config)) {
                for (Path old : found.toList()) {
                    String name = old.getFileName().toString();
                    if (!name.equals(oldName) && !name.startsWith(oldName + "-")) continue;
                    Path renamed = config.resolve("bluesskyblockclues" + name.substring(oldName.length()));
                    if (Files.exists(renamed)) continue;
                    try (Stream<Path> parts = Files.walk(old)) {
                        for (Path part : parts.toList()) Files.copy(part, renamed.resolve(old.relativize(part).toString()));
                    }
                }
            } catch (IOException e) {
                System.out.println("[BluesSkyblockClues] Couldn't copy old settings: " + e);
            }
        }
    }

    @Override
    public void onInitializeClient() {
        bringOverOldSettings();
        StoragePreview.init();
        InventoryButtons.init();
        Waypoints.init();
        Extras.init();
        PartyCommands.init();
        Stats.init();
        LookOutline.init();
        Profit.init();
        Collections.init();
        Commissions.init();
        KingTracker.init();
        Powder.init();
        Chests.init();
        Events.init();
        Forge.init();
        Drill.init();
        MayorInfo.init();
        PetInfo.init();
        Dwarven.init();
        Pristine.init();
        MobGlow.init();
        Slayer.init();
        Alerts.init();
        SlayerFx.init();
        DungeonDoors.init();
        DungeonKeys.init();
        ChestProfit.init();
        ChatTools.init();
        Hy.init();
        DungeonScore.init();
        BossSplits.init();
        Devices.init();
        M7Helpers.init();
        Kuudra.init();
        BossBar.init();
        Cooldowns.init();
        Buffs.init();
        ActivityProfit.init();
        SweepOverlay.init();
        FishingPlus.init();
        PriceCommands.init();
        ExpSolvers.init();
        Islands.init();
        Diana.init();
        HoppityEggs.init();
        Fossils.init();
        Mirrorverse.init();
        Reforges.init();
        Museum.init();
        Minions.init();
        Livid.init();
        Terminals.init();
        SecretRoutes.init();
        RoomDone.init();
        LeapScreen.register();
        AlwaysSprint.init();
        Puzzles.init();
        DungeonExtras.init();
        DungeonMap.init();
        Mineshaft.init();
        MineRoute.init();
        HotmPowder.init();
        Prices.init();
        BaseCamp.init();
        Hollows.init();
        Scanner.init();
        Splits.init();
        CompassSolver.init();
        Updater.init();
        Hotm.init();
        GearKeys.init();
        CatEarsLayer.init();
        MiningHelpers.init();
        Music.init();
        PictureInPicture.init();
        GameVideo.init();
        InventoryHud.init();
        Scatha.init();
        Bestiary.init();
        Tooltips.init();
        HideHud.init();
        Fishing.init();
        Foraging.init();
        CommandBinds.init();
        Crosshair.init();
        Hotkeys.init();

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("bluesskyblockclues", "main"));
        ItemLocking.init(category);
        GardenPlus.init(category);
        ItemSearch.init(category);
        RecipeScreen.init(category);
        PictureInPicture.key(category);
        settingsKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("Open settings", InputConstants.KEY_K, category));

        // /bsc or /bluesskyblockclues opens the settings
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            dispatcher.register(ClientCommands.literal("bsc").executes(context -> {
                openSettings = true;
                return 1;
            }));
            dispatcher.register(ClientCommands.literal("bluesskyblockclues").executes(context -> {
                openSettings = true;
                return 1;
            }).then(ClientCommands.literal("search").executes(context -> {
                ItemSearch.open("");
                return 1;
            })));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (settingsKey.consumeClick()) {
                if (Hotkeys.enabled(Hotkeys.SETTINGS)) openSettings = true;
            }
            // Wait for chat to close before opening
            if (openSettings && client.gui.screen() == null) {
                openSettings = false;
                client.gui.setScreen(new SettingsScreen());
            }
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            String text = ChatFormatting.stripFormatting(message.getString());
            var player = Minecraft.getInstance().player;
            if (player == null || overlay) return;

            for (String ability : ABILITIES) {
                if (text.equals(ability + " is now available!")) {
                    if (Settings.get().popup) {
                        player.connection.setTitlesAnimation(
                                new ClientboundSetTitlesAnimationPacket(5, 40, 10));
                        player.connection.setTitleText(new ClientboundSetTitleTextPacket(
                                Component.literal(ability).withColor(Colors.rgb("popup"))));
                    }
                    if (Settings.get().sound) player.playSound(SoundEvents.PLAYER_LEVELUP, 1.0f, 1.0f);
                }
            }
        });
    }
}
