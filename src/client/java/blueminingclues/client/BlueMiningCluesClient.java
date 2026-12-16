package blueminingclues.client;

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

public class BlueMiningCluesClient implements ClientModInitializer {
    private static final List<String> ABILITIES = List.of(
            "Mining Speed Boost", "Pickobulus", "Maniac Miner",
            "Tunnel Vision", "Gemstone Infusion", "Sheer Force");

    private static boolean openSettings = false;
    static KeyMapping settingsKey;

    // Copies settings saved under the mod's old name, leaving the originals alone
    private static void bringOverOldSettings() {
        Path config = FabricLoader.getInstance().getConfigDir();
        try (Stream<Path> found = Files.list(config)) {
            for (Path old : found.filter(p -> p.getFileName().toString().startsWith("bluesminingclues-")).toList()) {
                Path renamed = config.resolve(old.getFileName().toString().replaceFirst("bluesminingclues", "blueminingclues"));
                if (Files.exists(renamed)) continue;
                try (Stream<Path> parts = Files.walk(old)) {
                    for (Path part : parts.toList()) Files.copy(part, renamed.resolve(old.relativize(part).toString()));
                }
            }
        } catch (IOException e) {
            System.out.println("[blueminingclues] Couldn't copy old settings: " + e);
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
        ItemTracker.init();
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
        BazaarOrders.init();
        Dwarven.init();
        Pristine.init();
        MobGlow.init();
        Slayer.init();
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
        Crosshair.init();
        Hotkeys.init();

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("blueminingclues", "main"));
        ItemLocking.init(category);
        ItemSearch.init(category);
        PictureInPicture.key(category);
        settingsKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("Open settings", InputConstants.KEY_K, category));

        // /blueminingclues opens the settings
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
                ClientCommands.literal("blueminingclues").executes(context -> {
                    openSettings = true;
                    return 1;
                }).then(ClientCommands.literal("search").executes(context -> {
                    ItemSearch.open("");
                    return 1;
                }))));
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
