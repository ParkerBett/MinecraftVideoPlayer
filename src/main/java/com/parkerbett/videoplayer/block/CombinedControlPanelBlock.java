package com.parkerbett.videoplayer.block;

import net.minecraft.world.level.block.state.BlockBehaviour;

/** One physical panel containing all five playback controls. */
public final class CombinedControlPanelBlock extends ControlBlock {
    public CombinedControlPanelBlock(BlockBehaviour.Properties properties) {
        super(properties, ControlAction.SYNC);
    }
}
