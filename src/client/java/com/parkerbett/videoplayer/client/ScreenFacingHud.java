package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.block.ScreenBlock;
import com.parkerbett.videoplayer.video.ScreenLayout;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Locale;

/** Toggleable HUD hint showing the facing of the screen block currently targeted. */
public final class ScreenFacingHud {
    private static boolean enabled;

    private ScreenFacingHud() {
    }

    public static void toggle() {
        enabled = !enabled;
    }

    public static void register() {
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("minecraft_video_player", "screen_facing"),
                ScreenFacingHud::extract
        );
    }

    private static void extract(
            net.minecraft.client.gui.GuiGraphicsExtractor graphics,
            net.minecraft.client.DeltaTracker deltaTracker
    ) {
        if (!enabled) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.gui.hud.isHidden()
                || !(minecraft.hitResult instanceof BlockHitResult hit)
                || !minecraft.level.getBlockState(hit.getBlockPos()).is(ModBlocks.VIDEO_SCREEN)) {
            return;
        }

        ScreenLayout.discover(minecraft.level, hit.getBlockPos()).ifPresent(layout -> {
            Direction facing = layout.facing();
            String direction = facing.getName().toUpperCase(Locale.ROOT);
            Component label = Component.literal("Screen facing: " + direction);
            int x = 8;
            int y = 8;
            int width = minecraft.font.width(label);
            graphics.fill(x - 4, y - 3, x + width + 4, y + 13, 0xA0000000);
            graphics.text(minecraft.font, label, x, y, 0xFFFFFFFF, true);
        });
    }
}
