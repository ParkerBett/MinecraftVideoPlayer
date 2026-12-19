package com.parkerbett.videoplayer.client;

import net.minecraft.core.BlockPos;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks control links immediately on the client while the server update is in flight. */
public final class ClientControlLinks {
    private static final Set<Long> LINKED_CONTROLS = ConcurrentHashMap.newKeySet();

    private ClientControlLinks() {
    }

    public static void setLinked(BlockPos controlPosition, boolean linked) {
        long key = controlPosition.asLong();
        if (linked) {
            LINKED_CONTROLS.add(key);
        } else {
            LINKED_CONTROLS.remove(key);
        }
    }

    public static boolean isLinked(BlockPos controlPosition) {
        return LINKED_CONTROLS.contains(controlPosition.asLong());
    }

    public static void clear() {
        LINKED_CONTROLS.clear();
    }
}
