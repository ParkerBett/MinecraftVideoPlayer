package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.video.ScreenLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Avoids repeating the same bounded multiblock scan for every screen segment. */
public final class ScreenLayoutCache {
    private static final Map<BlockPos, Optional<ScreenLayout>> CACHE = new HashMap<>();
    private static Level cachedLevel;
    private static long cachedGameTime = Long.MIN_VALUE;

    private ScreenLayoutCache() {
    }

    public static Optional<ScreenLayout> discover(Level level, BlockPos origin) {
        long gameTime = level.getGameTime();
        if (cachedLevel != level || cachedGameTime != gameTime) {
            CACHE.clear();
            cachedLevel = level;
            cachedGameTime = gameTime;
        }

        Optional<ScreenLayout> cached = CACHE.get(origin);
        if (cached != null) {
            return cached;
        }

        Optional<ScreenLayout> discovered = ScreenLayout.discover(level, origin);
        if (discovered.isPresent()) {
            for (BlockPos block : discovered.get().blocks()) {
                CACHE.put(block, discovered);
            }
        } else {
            CACHE.put(origin, Optional.empty());
        }
        return discovered;
    }

    public static void clear() {
        CACHE.clear();
        cachedLevel = null;
        cachedGameTime = Long.MIN_VALUE;
    }
}
