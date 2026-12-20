package com.parkerbett.videoplayer.network;

import com.parkerbett.videoplayer.block.ControlAction;
import com.parkerbett.videoplayer.block.ControlBlock;
import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.block.ScreenBlock;
import com.parkerbett.videoplayer.block.entity.ControlBlockEntity;
import com.parkerbett.videoplayer.video.ScreenLayout;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class ModNetworking {
    private static final double CONTROL_USE_RANGE_SQUARED = 64.0 * 64.0;
    private static final double PLAYBACK_BROADCAST_RANGE_SQUARED = 128.0 * 128.0;
    private static final long SKIP_INTERVAL_MICROS = 10_000_000L;
    private static final Map<PlaybackKey, PlaybackTimeline> PLAYBACK_STATES = new ConcurrentHashMap<>();

    private ModNetworking() {
    }

    public static void initialize() {
        PayloadTypeRegistry.serverboundPlay().register(LinkControlPayload.TYPE, LinkControlPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ControlActionPayload.TYPE, ControlActionPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PlaybackFinishedPayload.TYPE, PlaybackFinishedPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(GiveModItemsPayload.TYPE, GiveModItemsPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(PlaybackCommandPayload.TYPE, PlaybackCommandPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(GiveModItemsPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            // This test shortcut is intentionally restricted to creative-mode players.
            if (!player.getAbilities().instabuild) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "The test item key only works in Creative Mode."
                ));
                return;
            }

            player.getInventory().add(new ItemStack(ModBlocks.VIDEO_SCREEN));
            player.getInventory().add(new ItemStack(ModBlocks.SCREEN_CONTROLLER));
            player.getInventory().add(new ItemStack(ModBlocks.PLAY_CONTROL));
            player.getInventory().add(new ItemStack(ModBlocks.PAUSE_CONTROL));
            player.getInventory().add(new ItemStack(ModBlocks.STOP_CONTROL));
            player.getInventory().add(new ItemStack(ModBlocks.SKIP_FORWARD_CONTROL));
            player.getInventory().add(new ItemStack(ModBlocks.SKIP_BACKWARD_CONTROL));
            player.getInventory().add(new ItemStack(ModBlocks.COMBINED_CONTROL_PANEL));
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Received all Minecraft Video Player items."
            ));
        });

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
            // Store the selected screen position even if its chunk is unloaded.
            // The target is validated when it is available, and controls can be
            // installed far away without requiring the screen to stay loaded.
            Optional<ScreenLayout> layout = Optional.empty();
            if (level.hasChunkAt(screenPos)) {
                layout = ScreenLayout.discover(level, screenPos);
                if (layout.isEmpty() || !layout.get().controllerPos().equals(screenPos)) {
                    player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                            "That position is not a valid video screen."
                    ));
                    return;
                }

                // Turn the whole screen towards the projector without replacing
                // any screen blocks. Use the assembled screen's centre so the
                // orientation remains consistent for wide and tall screens.
                double centreX = layout.get().blocks().stream().mapToInt(BlockPos::getX).average().orElse(screenPos.getX());
                double centreZ = layout.get().blocks().stream().mapToInt(BlockPos::getZ).average().orElse(screenPos.getZ());
                double dx = controlPos.getX() - centreX;
                double dz = controlPos.getZ() - centreZ;
                Direction screenFacing = Math.abs(dx) >= Math.abs(dz)
                        ? (dx >= 0 ? Direction.EAST : Direction.WEST)
                        : (dz >= 0 ? Direction.SOUTH : Direction.NORTH);

                for (BlockPos screenBlock : layout.get().blocks()) {
                    var screenState = level.getBlockState(screenBlock);
                    if (screenState.is(ModBlocks.VIDEO_SCREEN)
                            && screenState.getValue(ScreenBlock.FACING) != screenFacing) {
                        level.setBlock(screenBlock, screenState.setValue(ScreenBlock.FACING, screenFacing), 3);
                    }
                    if (level.getBlockEntity(screenBlock) instanceof com.parkerbett.videoplayer.block.entity.ScreenBlockEntity screenEntity) {
                        screenEntity.setControllerAnchorPosition(screenPos);
                    }
                }

                // Make the projector lens point back at the screen.
                var projectorState = level.getBlockState(controlPos);
                if (projectorState.getBlock() == ModBlocks.SCREEN_CONTROLLER
                        && projectorState.getValue(com.parkerbett.videoplayer.block.ScreenControllerBlock.FACING)
                        != screenFacing.getOpposite()) {
                    level.setBlock(controlPos, projectorState.setValue(
                            com.parkerbett.videoplayer.block.ScreenControllerBlock.FACING,
                            screenFacing.getOpposite()
                    ), 3);
                }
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

            ControlAction action;
            try {
                action = ControlAction.fromId(payload.actionId());
            } catch (IllegalArgumentException ignored) {
                return;
            }
            boolean combinedPanel = controlBlock == ModBlocks.COMBINED_CONTROL_PANEL;
            if (combinedPanel) {
                if (action == ControlAction.SYNC) return;
            } else if (action != controlBlock.getAction()) {
                return;
            }

            Optional<BlockPos> linkedScreen = control.getLinkedScreen();
            if (linkedScreen.isEmpty()) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "This playback button is not linked. Shift-right-click it to choose a screen."
                ));
                return;
            }

            BlockPos screenPos = linkedScreen.get();
            // A named target may be in an unloaded chunk. Keep the link intact
            // and ask the player to load the screen area rather than treating the
            // saved target as a broken link.
            if (!level.hasChunkAt(screenPos)) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "The linked screen is not currently loaded. Load its area before using this control."
                ));
                return;
            }

            // A screen can be reshaped or partly dismantled while playing. Its
            // former anchor may no longer describe a valid rectangle, but STOP
            // must still be able to terminate the session stored under that key.
            Optional<ScreenLayout> layout = ScreenLayout.discover(level, screenPos);
            if (layout.isEmpty() || !layout.get().controllerPos().equals(screenPos)) {
                if (action == ControlAction.STOP) {
                    PlaybackKey staleKey = new PlaybackKey(level.dimension(), screenPos.asLong());
                    PlaybackTimeline staleState = PLAYBACK_STATES.remove(staleKey);
                    if (staleState != null) {
                        staleState.stop();
                    }
                    PlaybackCommandPayload stop = new PlaybackCommandPayload(
                            screenPos.asLong(),
                            ControlAction.STOP.ordinal(),
                            0L
                    );
                    for (ServerPlayer receiver : level.players()) {
                        if (receiver.distanceToSqr(Vec3.atCenterOf(screenPos))
                                <= PLAYBACK_BROADCAST_RANGE_SQUARED) {
                            ServerPlayNetworking.send(receiver, stop);
                        }
                    }
                } else {
                    control.setLinkedScreen(null);
                    player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                            "The linked screen is no longer valid. Link this button to a screen again."
                    ));
                }
                return;
            }

            controlBlock.press(level, controlPos);

            // Existing links may point to the screen's previous calculated
            // corner. If that block is still part of the resized screen, adopt
            // it as the persistent anchor instead of forcing the user to relink.
            for (BlockPos screenBlock : layout.get().blocks()) {
                if (level.getBlockEntity(screenBlock) instanceof com.parkerbett.videoplayer.block.entity.ScreenBlockEntity screenEntity) {
                    screenEntity.setControllerAnchor(screenBlock.equals(screenPos));
                }
            }

            long now = System.nanoTime();
            PlaybackTimeline state = PLAYBACK_STATES.computeIfAbsent(
                    new PlaybackKey(level.dimension(), screenPos.asLong()),
                    ignored -> new PlaybackTimeline()
            );
            boolean wasPlaying = state.isPlaying();
            long positionMicros;

            switch (action) {
                case PLAY -> {
                    state.play(now);
                    positionMicros = state.positionAt(now);
                }
                case PAUSE -> {
                    positionMicros = state.positionAt(now);
                    state.pause(now);
                }
                case STOP -> {
                    state.stop();
                    positionMicros = 0L;
                }
                case SKIP_FORWARD -> {
                    state.seek(now, SKIP_INTERVAL_MICROS);
                    positionMicros = state.positionAt(now);
                }
                case SKIP_BACKWARD -> {
                    state.seek(now, -SKIP_INTERVAL_MICROS);
                    positionMicros = state.positionAt(now);
                }
                case SYNC -> {
                    return;
                }
                default -> {
                    return;
                }
            }

            if (action == ControlAction.STOP) {
                PLAYBACK_STATES.remove(new PlaybackKey(level.dimension(), screenPos.asLong()), state);
            }

            boolean compensateForNetworkDelay = action == ControlAction.PLAY
                    || (action == ControlAction.PAUSE && wasPlaying)
                    || ((action == ControlAction.SKIP_FORWARD || action == ControlAction.SKIP_BACKWARD)
                    && wasPlaying);

            for (ServerPlayer receiver : level.players()) {
                if (receiver == player
                        || receiver.distanceToSqr(Vec3.atCenterOf(screenPos)) <= PLAYBACK_BROADCAST_RANGE_SQUARED) {
                    long clientPosition = positionMicros;
                    if (compensateForNetworkDelay) {
                        long oneWayLatencyMicros = Math.max(0, receiver.connection.latency()) * 500L;
                        clientPosition += oneWayLatencyMicros;
                    }
                    ServerPlayNetworking.send(receiver, new PlaybackCommandPayload(
                            screenPos.asLong(),
                            action.ordinal(),
                            clientPosition
                    ));
                }
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(PlaybackFinishedPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!(player.level() instanceof ServerLevel level)) {
                return;
            }

            BlockPos screenPos = BlockPos.of(payload.screenPos());
            // A player may be operating a named screen from a distant
            // control panel, so completion is validated against the server
            // playback timeline rather than the player's distance to the screen.
            if (!level.hasChunkAt(screenPos)
                    || !level.getBlockState(screenPos).is(ModBlocks.VIDEO_SCREEN)
                    || payload.durationMicros() <= 0L) {
                return;
            }

            PlaybackKey key = new PlaybackKey(level.dimension(), screenPos.asLong());
            PlaybackTimeline state = PLAYBACK_STATES.get(key);
            if (state == null || !state.isPlaying()) {
                return;
            }

            long now = System.nanoTime();
            if (state.positionAt(now) + 2_000_000L < payload.durationMicros()) {
                return;
            }

            state.stop();
            PLAYBACK_STATES.remove(key, state);
            PlaybackCommandPayload stop = new PlaybackCommandPayload(
                    screenPos.asLong(),
                    ControlAction.STOP.ordinal(),
                    0L
            );
            for (ServerPlayer receiver : level.players()) {
                if (receiver.distanceToSqr(Vec3.atCenterOf(screenPos))
                        <= PLAYBACK_BROADCAST_RANGE_SQUARED) {
                    ServerPlayNetworking.send(receiver, stop);
                }
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 40 != 0) {
                return;
            }

            long now = System.nanoTime();
            for (Map.Entry<PlaybackKey, PlaybackTimeline> entry : PLAYBACK_STATES.entrySet()) {
                PlaybackKey key = entry.getKey();
                PlaybackTimeline state = entry.getValue();
                ServerLevel level = server.getLevel(key.dimension());
                if (level == null) {
                    continue;
                }

                BlockPos screenPos = BlockPos.of(key.screenPosition());
                if (!level.hasChunkAt(screenPos)) {
                    continue;
                }
                if (!level.getBlockState(screenPos).is(ModBlocks.VIDEO_SCREEN)) {
                    state.stop();
                    PLAYBACK_STATES.remove(key, state);
                    broadcastStop(level, screenPos);
                    continue;
                }
                if (!state.isPlaying()) {
                    continue;
                }

                Optional<ScreenLayout> currentLayout = ScreenLayout.discover(level, screenPos);
                if (currentLayout.isEmpty() || !currentLayout.get().controllerPos().equals(screenPos)) {
                    state.stop();
                    PLAYBACK_STATES.remove(key, state);
                    broadcastStop(level, screenPos);
                    continue;
                }

                long positionMicros = state.positionAt(now);
                for (ServerPlayer receiver : level.players()) {
                    if (receiver.distanceToSqr(Vec3.atCenterOf(screenPos))
                            <= PLAYBACK_BROADCAST_RANGE_SQUARED) {
                        long oneWayLatencyMicros = Math.max(0, receiver.connection.latency()) * 500L;
                        ServerPlayNetworking.send(receiver, new PlaybackCommandPayload(
                                screenPos.asLong(),
                                ControlAction.SYNC.ordinal(),
                                positionMicros + oneWayLatencyMicros
                        ));
                    }
                }
            }
        });
    }

    private static void broadcastStop(ServerLevel level, BlockPos screenPos) {
        PlaybackCommandPayload stop = new PlaybackCommandPayload(
                screenPos.asLong(),
                ControlAction.STOP.ordinal(),
                0L
        );
        for (ServerPlayer receiver : level.players()) {
            if (receiver.distanceToSqr(Vec3.atCenterOf(screenPos))
                    <= PLAYBACK_BROADCAST_RANGE_SQUARED) {
                ServerPlayNetworking.send(receiver, stop);
            }
        }
    }

    private record PlaybackKey(ResourceKey<Level> dimension, long screenPosition) {
    }

}
