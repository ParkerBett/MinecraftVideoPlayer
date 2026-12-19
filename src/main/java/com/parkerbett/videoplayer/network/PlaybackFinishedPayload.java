package com.parkerbett.videoplayer.network;

import com.parkerbett.videoplayer.MinecraftVideoPlayer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record PlaybackFinishedPayload(long screenPos, long durationMicros) implements CustomPacketPayload {
    public static final Type<PlaybackFinishedPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(MinecraftVideoPlayer.MOD_ID, "playback_finished")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, PlaybackFinishedPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_LONG, PlaybackFinishedPayload::screenPos,
                    ByteBufCodecs.VAR_LONG, PlaybackFinishedPayload::durationMicros,
                    PlaybackFinishedPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
