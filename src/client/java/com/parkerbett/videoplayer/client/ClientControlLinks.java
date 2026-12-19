package com.parkerbett.videoplayer.client;

import net.minecraft.core.BlockPos;

import java.util.concurrent.ConcurrentHashMap;

/** Tracks control links immediately on the client while the server update is in flight. */
public final class ClientControlLinks {
    private static final ConcurrentHashMap<Long, BlockPos> LINKED_CONTROLS = new ConcurrentHashMap<>();

    private ClientControlLinks() {
    }

    public static void setLinked(BlockPos controlPosition, BlockPos screenPosition) {
        if (screenPosition == null) {
            LINKED_CONTROLS.remove(controlPosition.asLong());
        } else {
            LINKED_CONTROLS.put(controlPosition.asLong(), screenPosition.immutable());
        }
    }

    public static boolean isLinked(BlockPos controlPosition) {
        return LINKED_CONTROLS.containsKey(controlPosition.asLong());
    }

    public static java.util.Optional<BlockPos> getLinkedScreen(BlockPos controlPosition) {
        return java.util.Optional.ofNullable(LINKED_CONTROLS.get(controlPosition.asLong()));
    }

    public static void clear() {
        LINKED_CONTROLS.clear();
    }
}
