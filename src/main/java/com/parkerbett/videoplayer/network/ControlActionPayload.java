package com.parkerbett.videoplayer.network;

import com.parkerbett.videoplayer.MinecraftVideoPlayer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record ControlActionPayload(long controlPos, int actionId) implements CustomPacketPayload {
    public static final Type<ControlActionPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(MinecraftVideoPlayer.MOD_ID, "control_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ControlActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, ControlActionPayload::controlPos,
            ByteBufCodecs.VAR_INT, ControlActionPayload::actionId,
            ControlActionPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
