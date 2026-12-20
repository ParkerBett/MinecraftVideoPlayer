package com.parkerbett.videoplayer.item;

import com.parkerbett.videoplayer.MinecraftVideoPlayer;
import com.parkerbett.videoplayer.block.ModBlocks;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/** Dedicated creative inventory tab containing every cinema screen block. */
public final class ModCreativeTabs {
    private static final ResourceKey<CreativeModeTab> VIDEO_PLAYER_KEY = ResourceKey.create(
            BuiltInRegistries.CREATIVE_MODE_TAB.key(),
            Identifier.fromNamespaceAndPath(MinecraftVideoPlayer.MOD_ID, "video_player")
    );

    private ModCreativeTabs() {
    }

    public static void initialize() {
        Registry.register(
                BuiltInRegistries.CREATIVE_MODE_TAB,
                VIDEO_PLAYER_KEY,
                FabricCreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.minecraft_video_player.video_player"))
                        .icon(() -> new ItemStack(ModBlocks.SCREEN_CONTROLLER))
                        .displayItems((parameters, output) -> {
                            output.accept(ModBlocks.VIDEO_SCREEN);
                            output.accept(ModBlocks.SCREEN_CONTROLLER);
                            output.accept(ModBlocks.PLAY_CONTROL);
                            output.accept(ModBlocks.PAUSE_CONTROL);
                            output.accept(ModBlocks.STOP_CONTROL);
                            output.accept(ModBlocks.SKIP_FORWARD_CONTROL);
                            output.accept(ModBlocks.SKIP_BACKWARD_CONTROL);
                            output.accept(ModBlocks.COMBINED_CONTROL_PANEL);
                        })
                        .build()
        );
    }
}
