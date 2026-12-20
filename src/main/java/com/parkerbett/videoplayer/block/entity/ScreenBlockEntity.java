package com.parkerbett.videoplayer.block.entity;

import com.parkerbett.videoplayer.video.VideoLibrary;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.Optional;

/**
 * Persistent configuration for one screen segment. The assembled screen's
 * controller block will own the shared selection and playback configuration.
 */
public final class ScreenBlockEntity extends BlockEntity {
    private String videoFile = "";
    private boolean controllerAnchor;
    private BlockPos controllerAnchorPosition;

    public ScreenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VIDEO_SCREEN, pos, state);
    }

    public String getVideoFile() {
        return this.videoFile;
    }

    public boolean isControllerAnchor() {
        return this.controllerAnchor;
    }

    /** Stable screen identity, retained by surviving tiles if the original anchor is broken. */
    public Optional<BlockPos> getControllerAnchorPosition() {
        return Optional.ofNullable(this.controllerAnchorPosition);
    }

    public void setControllerAnchorPosition(BlockPos anchorPosition) {
        BlockPos safe = anchorPosition == null ? null : anchorPosition.immutable();
        boolean isAnchor = safe != null && safe.equals(this.worldPosition);
        if (java.util.Objects.equals(this.controllerAnchorPosition, safe) && this.controllerAnchor == isAnchor) return;
        this.controllerAnchorPosition = safe;
        this.controllerAnchor = isAnchor;
        this.setChanged();
        if (this.level != null && !this.level.isClientSide()) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    public void setControllerAnchor(boolean controllerAnchor) {
        if (this.controllerAnchor == controllerAnchor) return;
        this.controllerAnchor = controllerAnchor;
        this.setChanged();
        if (this.level != null && !this.level.isClientSide()) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }


    /**
     * Minecraft 26.3 invokes this before removing the block entity. Transfer
     * legacy anchor identity while this entity and its data are still available.
     */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (this.level instanceof ServerLevel serverLevel
                && (this.controllerAnchor
                || Optional.ofNullable(this.controllerAnchorPosition).filter(pos::equals).isPresent())) {
            for (Direction direction : Direction.values()) {
                BlockPos neighbour = pos.relative(direction);
                if (serverLevel.getBlockState(neighbour).is(com.parkerbett.videoplayer.block.ModBlocks.VIDEO_SCREEN)) {
                    com.parkerbett.videoplayer.video.ScreenLayout.discover(serverLevel, neighbour).ifPresent(layout -> {
                        for (BlockPos tile : layout.blocks()) {
                            if (serverLevel.getBlockEntity(tile) instanceof ScreenBlockEntity screen) {
                                screen.setControllerAnchorPosition(pos);
                            }
                        }
                    });
                }
            }
        }
        super.preRemoveSideEffects(pos, state);
    }

    public boolean hasVideoSelected() {
        return !this.videoFile.isEmpty();
    }

    /** Stores a supported filename, never an arbitrary path. */
    public void setVideoFile(String videoFile) {
        String safeName = videoFile == null ? "" : videoFile;
        if (!safeName.isEmpty() && !VideoLibrary.isSupportedVideoName(safeName)) {
            throw new IllegalArgumentException(
                    "A screen video must be a supported video filename, not a path");
        }

        if (!this.videoFile.equals(safeName)) {
            this.videoFile = safeName;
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
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        String storedName = input.getStringOr("video_file", "");
        this.controllerAnchor = input.getBooleanOr("controller_anchor", false);
        long storedAnchor = input.getLongOr("controller_anchor_position", Long.MIN_VALUE);
        this.controllerAnchorPosition = storedAnchor == Long.MIN_VALUE ? null : BlockPos.of(storedAnchor);
        if (this.controllerAnchorPosition == null && this.controllerAnchor) this.controllerAnchorPosition = this.worldPosition.immutable();
        this.videoFile = storedName.isEmpty()
                || VideoLibrary.isSupportedVideoName(storedName)
                ? storedName
                : "";
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (this.controllerAnchor) output.putBoolean("controller_anchor", true);
        if (this.controllerAnchorPosition != null) output.putLong("controller_anchor_position", this.controllerAnchorPosition.asLong());
        if (!this.videoFile.isEmpty()) {
            output.putString("video_file", this.videoFile);
        }
    }
}
