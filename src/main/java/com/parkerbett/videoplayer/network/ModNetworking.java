package com.parkerbett.videoplayer.network;

import com.parkerbett.videoplayer.block.ControlAction;
import com.parkerbett.videoplayer.block.ControlBlock;
import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.block.entity.ControlBlockEntity;
import com.parkerbett.videoplayer.video.ScreenLayout;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class ModNetworking {
    private static final double CONTROL_USE_RANGE_SQUARED = 64.0 * 64.0;
    private static final double PLAYBACK_BROADCAST_RANGE_SQUARED = 128.0 * 128.0;
    private static final long SKIP_INTERVAL_MICROS = 10_000_000L;
    private static final Map<PlaybackKey, PlaybackState> PLAYBACK_STATES = new ConcurrentHashMap<>();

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

            ControlAction action = controlBlock.getAction();
            long now = System.nanoTime();
            PlaybackState state = PLAYBACK_STATES.computeIfAbsent(
                    new PlaybackKey(level.dimension(), screenPos.asLong()),
                    ignored -> new PlaybackState()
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
                if (receiver.distanceToSqr(Vec3.atCenterOf(screenPos)) <= PLAYBACK_BROADCAST_RANGE_SQUARED) {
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

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 40 != 0) {
                return;
            }

            long now = System.nanoTime();
            for (Map.Entry<PlaybackKey, PlaybackState> entry : PLAYBACK_STATES.entrySet()) {
                PlaybackKey key = entry.getKey();
                PlaybackState state = entry.getValue();
                if (!state.isPlaying()) {
                    continue;
                }

                ServerLevel level = server.getLevel(key.dimension());
                if (level == null) {
                    continue;
                }

                BlockPos screenPos = BlockPos.of(key.screenPosition());
                if (!level.hasChunkAt(screenPos)) {
                    continue;
                }
                if (!level.getBlockState(screenPos).is(ModBlocks.VIDEO_SCREEN)) {
                    PLAYBACK_STATES.remove(key, state);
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

    private record PlaybackKey(ResourceKey<Level> dimension, long screenPosition) {
    }

    private static final class PlaybackState {
        private long positionMicros;
        private long startedAtNanos;
        private boolean playing;

        private boolean isPlaying() {
            return this.playing;
        }

        private long positionAt(long nowNanos) {
            if (!this.playing) {
                return this.positionMicros;
            }
            return this.positionMicros + Math.max(0L, nowNanos - this.startedAtNanos) / 1_000L;
        }

        private void play(long nowNanos) {
            if (!this.playing) {
                this.startedAtNanos = nowNanos;
                this.playing = true;
            }
        }

        private void pause(long nowNanos) {
            this.positionMicros = this.positionAt(nowNanos);
            this.playing = false;
        }

        private void stop() {
            this.positionMicros = 0L;
            this.startedAtNanos = 0L;
            this.playing = false;
        }

        private void seek(long nowNanos, long offsetMicros) {
            this.positionMicros = Math.max(0L, this.positionAt(nowNanos) + offsetMicros);
            if (this.playing) {
                this.startedAtNanos = nowNanos;
            }
        }
    }
}
