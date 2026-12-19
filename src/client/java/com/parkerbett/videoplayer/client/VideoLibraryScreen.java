package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.video.ScreenLayout;
import com.parkerbett.videoplayer.video.VideoLibrary;
import com.parkerbett.videoplayer.video.VideoPlaybackManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Client-side picker for the local video library. */
public final class VideoLibraryScreen extends Screen {
    private static final int PAGE_SIZE = 4;

    private final BlockPos screenPosition;
    private final Screen parent;
    private final List<Path> videos;
    private final String loadError;
    private int page;
    private EditBox screenNameInput;

    public VideoLibraryScreen(BlockPos screenPosition, Screen parent) {
        super(Component.literal("Select a video"));
        Minecraft minecraft = Minecraft.getInstance();
        this.screenPosition = minecraft.level == null
                ? screenPosition.immutable()
                : ScreenLayout.discover(minecraft.level, screenPosition)
                        .map(ScreenLayout::controllerPos)
                        .orElse(screenPosition.immutable());
        this.parent = parent;

        List<Path> discovered;
        String error = "";
        try {
            discovered = VideoLibrary.findVideos();
        } catch (IOException exception) {
            discovered = List.of();
            error = exception.getMessage() == null
                    ? "Could not read the video_player folder"
                    : exception.getMessage();
        }
        this.videos = discovered;
        this.loadError = error;
    }

    @Override
    protected void init() {
        super.init();
        int left = this.width / 2 - 105;
        int firstY = 112;
        this.screenNameInput = new EditBox(
                this.font, left, 58, 210, 20, Component.literal("Screen name")
        );
        this.screenNameInput.setMaxLength(32);
        this.screenNameInput.setValue(ClientScreenSelections.getName(this.screenPosition).orElse(""));
        this.addRenderableWidget(this.screenNameInput);
        this.addRenderableWidget(Button.builder(Component.literal("Save screen name"), button -> {
            ClientScreenSelections.setName(this.screenPosition, this.screenNameInput.getValue());
        }).bounds(left, 82, 210, 20).build());

        int start = this.page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, this.videos.size());

        for (int index = start; index < end; index++) {
            Path video = this.videos.get(index);
            String filename = video.getFileName().toString();
            int buttonY = firstY + (index - start) * 25;
            this.addRenderableWidget(Button.builder(
                    Component.literal(filename),
                    button -> {
                        Minecraft minecraft = Minecraft.getInstance();
                        if (minecraft.level != null) {
                            VideoPlaybackManager.stop(minecraft.level.dimension(), this.screenPosition);
                        }
                        ClientScreenSelections.select(this.screenPosition, filename);
                        minecraft.gui.setScreen(this.parent);
                    }
            ).bounds(left, buttonY, 210, 20).build());
        }

        this.addRenderableWidget(Button.builder(
                Component.literal("Clear selection"),
                button -> {
                    Minecraft minecraft = Minecraft.getInstance();
                    if (minecraft.level != null) {
                        VideoPlaybackManager.stop(minecraft.level.dimension(), this.screenPosition);
                    }
                    ClientScreenSelections.select(this.screenPosition, "");
                    minecraft.gui.setScreen(this.parent);
                }
        ).bounds(left, this.height - 82, 210, 20).build());

        if (this.page > 0) {
            this.addRenderableWidget(Button.builder(
                    Component.literal("Previous"),
                    button -> {
                        this.page--;
                        this.rebuildWidgets();
                    }
            ).bounds(left, this.height - 56, 100, 20).build());
        }

        if (end < this.videos.size()) {
            this.addRenderableWidget(Button.builder(
                    Component.literal("Next"),
                    button -> {
                        this.page++;
                        this.rebuildWidgets();
                    }
            ).bounds(left + 110, this.height - 56, 100, 20).build());
        }

        this.addRenderableWidget(Button.builder(
                Component.literal("Done"),
                button -> Minecraft.getInstance().gui.setScreen(this.parent)
        ).bounds(this.width / 2 - 50, this.height - 30, 100, 20).build());
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        graphics.fill(0, 0, this.width, this.height, 0xA0000000);
        graphics.centeredText(this.font, this.title, this.width / 2, 20, 0xFFFFFFFF);
        graphics.centeredText(
                this.font,
                Component.literal("Name this screen, then choose its local video below."),
                this.width / 2,
                34,
                0xFFA0A0A0
        );
        String selected = ClientScreenSelections.getSelected(this.screenPosition).orElse("None");
        graphics.centeredText(
                this.font,
                Component.literal("Selected: " + selected),
                this.width / 2,
                48,
                0xFFFFFFFF
        );
        graphics.centeredText(
                this.font,
                Component.literal("Video decoding by FFmpeg (LGPL v2.1+)"),
                this.width / 2,
                this.height - 8,
                0xFFA0A0A0
        );

        if (this.videos.isEmpty()) {
            String message = this.loadError.isEmpty()
                    ? "No supported video files found."
                    : this.loadError;
            graphics.centeredText(
                    this.font,
                    Component.literal(message),
                    this.width / 2,
                    96,
                    0xFFFF7777
            );
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
