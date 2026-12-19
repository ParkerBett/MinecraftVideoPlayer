package com.parkerbett.videoplayer.block.entity;

import com.parkerbett.videoplayer.video.VideoLibrary;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Persistent configuration for one screen segment. The assembled screen's
 * controller block will own the shared selection and playback configuration.
 */
public final class ScreenBlockEntity extends BlockEntity {
    private String videoFile = "";
    private boolean controllerAnchor;

    public ScreenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VIDEO_SCREEN, pos, state);
    }

    public String getVideoFile() {
        return this.videoFile;
    }

    public boolean isControllerAnchor() {
        return this.controllerAnchor;
    }

    public void setControllerAnchor(boolean controllerAnchor) {
        if (this.controllerAnchor == controllerAnchor) return;
        this.controllerAnchor = controllerAnchor;
        this.setChanged();
        if (this.level != null && !this.level.isClientSide()) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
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
        this.videoFile = storedName.isEmpty()
                || VideoLibrary.isSupportedVideoName(storedName)
                ? storedName
                : "";
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (this.controllerAnchor) output.putBoolean("controller_anchor", true);
        if (!this.videoFile.isEmpty()) {
            output.putString("video_file", this.videoFile);
        }
    }
}
