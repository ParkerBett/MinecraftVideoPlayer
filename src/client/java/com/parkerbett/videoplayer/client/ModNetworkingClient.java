package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.block.ControlAction;
import com.parkerbett.videoplayer.network.PlaybackCommandPayload;
import com.parkerbett.videoplayer.video.VideoPlaybackManager;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

public final class ModNetworkingClient {
    private ModNetworkingClient() {
    }

    public static void initialize() {
        ClientPlayNetworking.registerGlobalReceiver(PlaybackCommandPayload.TYPE, (payload, context) -> {
            Minecraft client = context.client();
            client.execute(() -> {
                if (client.level == null) {
                    return;
                }

                final ControlAction action;
                try {
                    action = ControlAction.fromId(payload.actionId());
                } catch (IllegalArgumentException exception) {
                    return;
                }

                BlockPos screenPos = BlockPos.of(payload.screenPos());
                switch (action) {
                    case PLAY -> VideoPlaybackManager.play(client.level.dimension(), screenPos, payload.positionMicros());
                    case PAUSE -> VideoPlaybackManager.pauseAt(client.level.dimension(), screenPos, payload.positionMicros());
                    case STOP -> VideoPlaybackManager.stop(client.level.dimension(), screenPos);
                    case SKIP_FORWARD -> VideoPlaybackManager.seekTo(client.level.dimension(), screenPos, payload.positionMicros());
                    case SKIP_BACKWARD -> VideoPlaybackManager.seekTo(client.level.dimension(), screenPos, payload.positionMicros());
                    case SYNC -> VideoPlaybackManager.syncOrStart(client.level.dimension(), screenPos, payload.positionMicros());
                }
            });
        });
    }
}
