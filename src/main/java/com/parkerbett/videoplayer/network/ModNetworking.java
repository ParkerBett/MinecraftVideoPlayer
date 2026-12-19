package com.parkerbett.videoplayer.network;

import com.parkerbett.videoplayer.block.ControlAction;
import com.parkerbett.videoplayer.block.ControlBlock;
import com.parkerbett.videoplayer.block.entity.ControlBlockEntity;
import com.parkerbett.videoplayer.video.ScreenLayout;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

public final class ModNetworking {
    private static final double CONTROL_USE_RANGE_SQUARED = 64.0 * 64.0;
    private static final double PLAYBACK_BROADCAST_RANGE_SQUARED = 128.0 * 128.0;

    private ModNetworking() {
    }

    public static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(LinkControlPayload.TYPE, LinkControlPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ControlActionPayload.TYPE, ControlActionPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(PlaybackCommandPayload.TYPE, PlaybackCommandPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(LinkControlPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!(player.level() instanceof ServerLevel level)) {
                return;
            }

            BlockPos controlPos = BlockPos.of(payload.controlPos());
            if (player.distanceToSqr(Vec3.atCenterOf(controlPos)) > CONTROL_USE_RANGE_SQUARED) {
                return;
            }

            BlockEntity blockEntity = level.getBlockEntity(controlPos);
            if (!(blockEntity instanceof ControlBlockEntity control)
                    || !(level.getBlockState(controlPos).getBlock() instanceof ControlBlock)) {
                return;
            }

            if (payload.screenPos() == Long.MIN_VALUE) {
                control.setLinkedScreen(null);
                return;
            }

            BlockPos screenPos = BlockPos.of(payload.screenPos());
            if (player.distanceToSqr(Vec3.atCenterOf(screenPos)) > CONTROL_USE_RANGE_SQUARED) {
                return;
            }

            Optional<ScreenLayout> layout = ScreenLayout.discover(level, screenPos);
            if (layout.isEmpty() || !layout.get().controllerPos().equals(screenPos)) {
                return;
            }

            control.setLinkedScreen(screenPos);
        });

        ServerPlayNetworking.registerGlobalReceiver(ControlActionPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!(player.level() instanceof ServerLevel level)) {
                return;
            }

            BlockPos controlPos = BlockPos.of(payload.controlPos());
            if (player.distanceToSqr(Vec3.atCenterOf(controlPos)) > CONTROL_USE_RANGE_SQUARED) {
                return;
            }

            BlockEntity blockEntity = level.getBlockEntity(controlPos);
            if (!(blockEntity instanceof ControlBlockEntity control)
                    || !(level.getBlockState(controlPos).getBlock() instanceof ControlBlock controlBlock)) {
                return;
            }

            Optional<BlockPos> linkedScreen = control.getLinkedScreen();
            if (linkedScreen.isEmpty()) {
                return;
            }

            BlockPos screenPos = linkedScreen.get();
            Optional<ScreenLayout> layout = ScreenLayout.discover(level, screenPos);
            if (layout.isEmpty() || !layout.get().controllerPos().equals(screenPos)) {
                control.setLinkedScreen(null);
                return;
            }

            PlaybackCommandPayload command = new PlaybackCommandPayload(
                    screenPos.asLong(),
                    controlBlock.getAction().ordinal()
            );
            for (ServerPlayer receiver : level.players()) {
                if (receiver.distanceToSqr(Vec3.atCenterOf(screenPos)) <= PLAYBACK_BROADCAST_RANGE_SQUARED) {
                    ServerPlayNetworking.send(receiver, command);
                }
            }
        });
    }
}
