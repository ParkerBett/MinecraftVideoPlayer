package com.parkerbett.videoplayer.block;

import com.parkerbett.videoplayer.block.entity.ControlBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** A physical button that can be linked to one assembled video screen. */
public final class ControlBlock extends Block implements EntityBlock {
    private final ControlAction action;

    public ControlBlock(BlockBehaviour.Properties properties, ControlAction action) {
        super(properties);
        this.action = action;
    }

    public ControlAction getAction() {
        return this.action;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ControlBlockEntity(pos, state);
    }
}
