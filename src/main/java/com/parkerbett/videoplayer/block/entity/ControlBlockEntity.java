package com.parkerbett.videoplayer.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.Optional;

/** Stores the assembled screen controller position assigned to a control. */
public final class ControlBlockEntity extends BlockEntity {
    private BlockPos linkedScreen;

    public ControlBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CONTROL, pos, state);
    }

    public Optional<BlockPos> getLinkedScreen() {
        return Optional.ofNullable(this.linkedScreen);
    }

    public void setLinkedScreen(BlockPos screenPosition) {
        BlockPos safePosition = screenPosition == null ? null : screenPosition.immutable();
        if (java.util.Objects.equals(this.linkedScreen, safePosition)) {
            return;
        }

        this.linkedScreen = safePosition;
        this.setChanged();
        if (this.level != null && !this.level.isClientSide()) {
            this.level.sendBlockUpdated(
                    this.worldPosition,
                    this.getBlockState(),
                    this.getBlockState(),
                    3
            );
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        long storedPosition = input.getLongOr("linked_screen", Long.MIN_VALUE);
        this.linkedScreen = storedPosition == Long.MIN_VALUE ? null : BlockPos.of(storedPosition);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (this.linkedScreen != null) {
            output.putLong("linked_screen", this.linkedScreen.asLong());
        }
    }
}
