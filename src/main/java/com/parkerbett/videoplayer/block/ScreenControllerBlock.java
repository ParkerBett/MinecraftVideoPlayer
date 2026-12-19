package com.parkerbett.videoplayer.block;

import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * A dedicated interaction block for choosing the local video assigned to an
 * assembled screen. Playback buttons remain separate physical blocks.
 */
public final class ScreenControllerBlock extends ControlBlock {
    public ScreenControllerBlock(BlockBehaviour.Properties properties) {
        super(properties, ControlAction.SYNC);
    }
}
