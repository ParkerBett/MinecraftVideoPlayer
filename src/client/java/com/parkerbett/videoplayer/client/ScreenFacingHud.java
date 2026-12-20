package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.block.ControlBlock;
import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.block.entity.ControlBlockEntity;
import com.parkerbett.videoplayer.video.ScreenLayout;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Locale;
import java.util.Optional;

/** Toggleable HUD hint showing screen identity and facing, or a control's linked screen. */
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
                || !(minecraft.hitResult instanceof BlockHitResult hit)) {
            return;
        }

        BlockPos position = hit.getBlockPos();
        BlockState state = minecraft.level.getBlockState(position);

        if (state.is(ModBlocks.VIDEO_SCREEN)) {
            ScreenLayout.discover(minecraft.level, position).ifPresent(layout -> {
                Direction facing = layout.facing();
                String direction = facing.getName().toUpperCase(Locale.ROOT);
                String name = ClientScreenSelections.getName(layout.controllerPos()).orElse("Unnamed screen");
                drawLabel(graphics, minecraft, "Screen: " + name + " | Facing: " + direction);
            });
            return;
        }

        if (state.getBlock() instanceof ControlBlock
                && minecraft.level.getBlockEntity(position) instanceof ControlBlockEntity control) {
            Optional<BlockPos> linked = control.getLinkedScreen()
                    .or(() -> ClientControlLinks.getLinkedScreen(position));
            String screenName = linked
                    .flatMap(ClientScreenSelections::getName)
                    .orElse(linked.isPresent() ? "Unnamed screen" : "Not linked");
            drawLabel(graphics, minecraft, "Attached screen: " + screenName);
        }
    }

    private static void drawLabel(
            net.minecraft.client.gui.GuiGraphicsExtractor graphics,
            Minecraft minecraft,
            String text
    ) {
        Component label = Component.literal(text);
        int x = 8;
        int y = 8;
        int width = minecraft.font.width(label);
        graphics.fill(x - 4, y - 3, x + width + 4, y + 13, 0xA0000000);
        graphics.text(minecraft.font, label, x, y, 0xFFFFFFFF, true);
    }
}
