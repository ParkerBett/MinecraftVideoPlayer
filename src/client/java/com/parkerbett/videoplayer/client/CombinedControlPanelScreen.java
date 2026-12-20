package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.block.ControlAction;
import com.parkerbett.videoplayer.network.ControlActionPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Action menu for the combined physical playback panel. */
public final class CombinedControlPanelScreen extends Screen {
    private final BlockPos panelPosition;
    private final Screen parent;
    public CombinedControlPanelScreen(BlockPos panelPosition, Screen parent) {
        super(Component.literal("Cinema Control Panel"));
        this.panelPosition = panelPosition.immutable();
        this.parent = parent;
    }
    @Override protected void init() {
        super.init();
        int x = this.width / 2 - 105;
        int y = this.height / 2 - 66;
        addActionButton(x, y, "Play", ControlAction.PLAY);
        addActionButton(x, y + 27, "Pause", ControlAction.PAUSE);
        addActionButton(x, y + 54, "Stop", ControlAction.STOP);
        addActionButton(x, y + 81, "Skip Back 10s", ControlAction.SKIP_BACKWARD);
        addActionButton(x, y + 108, "Skip Forward 10s", ControlAction.SKIP_FORWARD);
        this.addRenderableWidget(Button.builder(Component.literal("Done"),
                button -> Minecraft.getInstance().gui.setScreen(this.parent))
                .bounds(x, y + 137, 210, 20).build());
    }
    private void addActionButton(int x, int y, String label, ControlAction action) {
        this.addRenderableWidget(Button.builder(Component.literal(label), button ->
                ClientPlayNetworking.send(new ControlActionPayload(this.panelPosition.asLong(), action.ordinal())))
                .bounds(x, y, 210, 22).build());
    }
    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xA0000000);
        graphics.centeredText(this.font, this.title, this.width / 2, this.height / 2 - 91, 0xFFFFFFFF);
        graphics.centeredText(this.font, Component.literal("Choose a playback action"),
                this.width / 2, this.height / 2 - 77, 0xFFA0A0A0);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
