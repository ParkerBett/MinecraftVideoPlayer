package com.parkerbett.videoplayer.network;

import com.parkerbett.videoplayer.MinecraftVideoPlayer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record LinkControlPayload(long controlPos, long screenPos) implements CustomPacketPayload {
    public static final Type<LinkControlPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(MinecraftVideoPlayer.MOD_ID, "link_control")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, LinkControlPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_LONG, LinkControlPayload::controlPos,
                    ByteBufCodecs.VAR_LONG, LinkControlPayload::screenPos,
                    LinkControlPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
