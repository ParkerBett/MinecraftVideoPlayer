package com.parkerbett.videoplayer.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Persistent per-block screen configuration. Each screen block stores only
 * a selected filename; playback sessions will be managed separately.
 */
public final class ScreenBlockEntity extends BlockEntity {
    private String videoFile = "";

    public ScreenBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VIDEO_SCREEN, pos, state);
    }

    public String getVideoFile() {
        return this.videoFile;
    }

    public void setVideoFile(String videoFile) {
        String safeName = videoFile == null ? "" : videoFile.strip();
        if (safeName.contains("/") || safeName.contains("\\") || safeName.equals(".") || safeName.equals("..")) {
            throw new IllegalArgumentException("A screen video must be a filename, not a path");
        }

        if (!this.videoFile.equals(safeName)) {
            this.videoFile = safeName;
            this.setChanged();
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.videoFile = input.getStringOr("video_file", "");
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!this.videoFile.isEmpty()) {
            output.putString("video_file", this.videoFile);
        }
    }
}
