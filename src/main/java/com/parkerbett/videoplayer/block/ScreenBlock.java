package com.parkerbett.videoplayer.block;

import com.parkerbett.videoplayer.block.entity.ScreenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * A vertical screen surface. The FACING direction identifies the side
 * on which the video surface will be rendered.
 */
public final class ScreenBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public ScreenBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!level.isClientSide() && !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof ScreenBlockEntity removed
                && (removed.isControllerAnchor() || removed.getControllerAnchorPosition().filter(pos::equals).isPresent())) {
            // The old anchor is going away. Transfer its identity to every
            // surviving tile in the connected screen before the old entity is removed.
            for (Direction direction : Direction.values()) {
                BlockPos neighbour = pos.relative(direction);
                if (level.getBlockState(neighbour).is(com.parkerbett.videoplayer.block.ModBlocks.VIDEO_SCREEN)) {
                    com.parkerbett.videoplayer.video.ScreenLayout.discover(level, neighbour).ifPresent(layout -> {
                        for (BlockPos tile : layout.blocks()) {
                            if (level.getBlockEntity(tile) instanceof ScreenBlockEntity screen) {
                                screen.setControllerAnchorPosition(pos);
                            }
                        }
                    });
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ScreenBlockEntity(pos, state);
    }
}
