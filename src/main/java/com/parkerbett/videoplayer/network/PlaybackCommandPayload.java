package com.parkerbett.videoplayer.network;

import com.parkerbett.videoplayer.MinecraftVideoPlayer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record PlaybackCommandPayload(long screenPos, int actionId, long positionMicros)
        implements CustomPacketPayload {
    public static final Type<PlaybackCommandPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(MinecraftVideoPlayer.MOD_ID, "playback_command")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, PlaybackCommandPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_LONG, PlaybackCommandPayload::screenPos,
                    ByteBufCodecs.VAR_INT, PlaybackCommandPayload::actionId,
                    ByteBufCodecs.VAR_LONG, PlaybackCommandPayload::positionMicros,
                    PlaybackCommandPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
