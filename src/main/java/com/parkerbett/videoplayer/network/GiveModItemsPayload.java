package com.parkerbett.videoplayer.network;

import com.parkerbett.videoplayer.MinecraftVideoPlayer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Development-only request to receive one of every mod block item. */
public record GiveModItemsPayload() implements CustomPacketPayload {
    public static final Type<GiveModItemsPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(MinecraftVideoPlayer.MOD_ID, "give_mod_items")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, GiveModItemsPayload> CODEC =
            StreamCodec.unit(new GiveModItemsPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
