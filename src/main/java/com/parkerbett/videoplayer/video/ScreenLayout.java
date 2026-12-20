package com.parkerbett.videoplayer.video;

import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.block.ScreenBlock;
import com.parkerbett.videoplayer.block.entity.ScreenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Finds a connected screen made from touching screen blocks that all face
 * the same direction. Missing tiles are allowed so breaking one block does not
 * invalidate the remaining screen. The scan is limited so a malformed or enormous build
 * cannot cause an unbounded world traversal.
 */
public record ScreenLayout(
        Direction facing,
        Direction right,
        int width,
        int height,
        int minHorizontal,
        int minY,
        Set<BlockPos> blocks,
        BlockPos preferredControllerPos
) {
    public static final int MAX_BLOCKS = 256;

    public ScreenLayout {
        blocks = Set.copyOf(blocks);
    }

    public static Optional<ScreenLayout> discover(LevelReader level, BlockPos origin) {
        BlockState originState = level.getBlockState(origin);
        if (!originState.is(ModBlocks.VIDEO_SCREEN)) {
            return Optional.empty();
        }

        Direction facing = originState.getValue(ScreenBlock.FACING);
        // From the viewer's side, the screen's horizontal right points counter-clockwise
        // from the direction the screen faces (e.g. west when facing north).
        Direction right = facing.getCounterClockWise();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> pending = new ArrayDeque<>();
        pending.add(origin);
        visited.add(origin);

        Direction[] neighbours = {
                Direction.UP, Direction.DOWN, right, right.getOpposite()
        };

        while (!pending.isEmpty()) {
            BlockPos current = pending.removeFirst();
            for (Direction direction : neighbours) {
                BlockPos next = current.relative(direction);
                if (visited.contains(next)) {
                    continue;
                }

                BlockState nextState = level.getBlockState(next);
                if (nextState.is(ModBlocks.VIDEO_SCREEN)
                        && nextState.getValue(ScreenBlock.FACING) == facing) {
                    visited.add(next);
                    if (visited.size() > MAX_BLOCKS) {
                        return Optional.empty();
                    }
                    pending.addLast(next);
                }
            }
        }

        int minHorizontal = Integer.MAX_VALUE;
        int maxHorizontal = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;

        for (BlockPos pos : visited) {
            int horizontal = pos.getX() * right.getStepX()
                    + pos.getZ() * right.getStepZ();
            minHorizontal = Math.min(minHorizontal, horizontal);
            maxHorizontal = Math.max(maxHorizontal, horizontal);
            minY = Math.min(minY, pos.getY());
            maxY = Math.max(maxY, pos.getY());
        }

        int width = maxHorizontal - minHorizontal + 1;
        int height = maxY - minY + 1;

        // Prefer the persisted identity even when its original block has been
        // removed. Surviving tiles retain this position so playback, names and
        // control links do not change when the anchor block is broken.
        BlockPos preferredController = visited.stream()
                .map((BlockPos tilePos) -> level.getBlockEntity(tilePos))
                .filter(ScreenBlockEntity.class::isInstance)
                .map(ScreenBlockEntity.class::cast)
                .map(ScreenBlockEntity::getControllerAnchorPosition)
                .flatMap(Optional::stream)
                .findFirst()
                .orElseGet(() -> visited.stream()
                        .filter(pos -> level.getBlockEntity(pos) instanceof ScreenBlockEntity screen
                                && screen.isControllerAnchor())
                        .findFirst().orElse(null));

        return Optional.of(new ScreenLayout(
                facing, right, width, height, minHorizontal, minY, visited, preferredController
        ));
    }

    public int horizontalIndex(BlockPos pos) {
        return pos.getX() * this.right.getStepX()
                + pos.getZ() * this.right.getStepZ()
                - this.minHorizontal;
    }

    public int verticalIndex(BlockPos pos) {
        return pos.getY() - this.minY;
    }

    /**
     * Returns a stable anchor for settings shared by the assembled screen.
     * The anchor remains on the same physical corner as earlier builds, so
     * correcting the viewer-facing horizontal direction does not orphan saved
     * video selections or control links.
     */
    public BlockPos controllerPos() {
        if (this.preferredControllerPos != null) {
            return this.preferredControllerPos;
        }
        // A connected screen can have gaps, including at the preferred
        // bottom-right corner. Never let a missing corner crash world rendering.
        // Choose a deterministic surviving tile when no persisted anchor exists.
        return this.blocks.stream()
                .min(java.util.Comparator
                        .comparingInt((BlockPos pos) -> this.horizontalIndex(pos))
                        .thenComparingInt(this::verticalIndex)
                        .thenComparingLong(BlockPos::asLong))
                .orElseThrow(() -> new IllegalStateException("Cannot resolve an anchor for an empty screen layout"));
    }

    public boolean isController(BlockPos pos) {
        return this.controllerPos().equals(pos);
    }
}
