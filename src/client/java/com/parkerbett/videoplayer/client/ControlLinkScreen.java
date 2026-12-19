package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.network.LinkControlPayload;
import com.parkerbett.videoplayer.video.ScreenLayout;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Nearby-screen picker used to link one physical control to one assembled screen. */
public final class ControlLinkScreen extends Screen {
    private static final int PAGE_SIZE = 4;
    private static final int SEARCH_HORIZONTAL = 16;
    private static final int SEARCH_VERTICAL = 8;

    private final BlockPos controlPosition;
    private final Screen parent;
    private final List<BlockPos> screens;
    private int page;

    public ControlLinkScreen(BlockPos controlPosition, Screen parent) {
        super(Component.literal("Link control to screen"));
        this.controlPosition = controlPosition.immutable();
        this.parent = parent;
        this.screens = findNearbyScreens(this.controlPosition);
    }

    private static List<BlockPos> findNearbyScreens(BlockPos controlPosition) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return List.of();
        }

        Set<BlockPos> controllers = new LinkedHashSet<>();
        for (int x = -SEARCH_HORIZONTAL; x <= SEARCH_HORIZONTAL; x++) {
            for (int y = -SEARCH_VERTICAL; y <= SEARCH_VERTICAL; y++) {
                for (int z = -SEARCH_HORIZONTAL; z <= SEARCH_HORIZONTAL; z++) {
                    BlockPos candidate = controlPosition.offset(x, y, z);
                    if (!minecraft.level.getBlockState(candidate).is(ModBlocks.VIDEO_SCREEN)) {
                        continue;
                    }

                    ScreenLayoutCache.discover(minecraft.level, candidate)
                            .map(ScreenLayout::controllerPos)
                            .ifPresent(controllers::add);
                }
            }
        }

        ArrayList<BlockPos> result = new ArrayList<>(controllers);
        result.sort(Comparator.comparingDouble(position ->
                Vec3.atCenterOf(position).distanceToSqr(Vec3.atCenterOf(controlPosition))));
        return List.copyOf(result);
    }

    @Override
    protected void init() {
        super.init();
        int left = this.width / 2 - 105;
        int firstY = 60;
        int start = this.page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, this.screens.size());

        for (int index = start; index < end; index++) {
            BlockPos target = this.screens.get(index);
            String label = "Screen at " + target.getX() + ", "
                    + target.getY() + ", " + target.getZ();
            this.addRenderableWidget(Button.builder(
                    Component.literal(label),
                    button -> {
                        ClientControlLinks.setLinked(this.controlPosition, target);
                        ClientPlayNetworking.send(new LinkControlPayload(
                                this.controlPosition.asLong(),
                                target.asLong()
                        ));
                        Minecraft.getInstance().gui.setScreen(this.parent);
                    }
            ).bounds(left, firstY + (index - start) * 25, 210, 20).build());
        }

        this.addRenderableWidget(Button.builder(
                Component.literal("Unlink control"),
                button -> {
                    ClientControlLinks.setLinked(this.controlPosition, null);
                    ClientPlayNetworking.send(new LinkControlPayload(
                            this.controlPosition.asLong(),
                            Long.MIN_VALUE
                    ));
                    Minecraft.getInstance().gui.setScreen(this.parent);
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

        if (end < this.screens.size()) {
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
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xA0000000);
        graphics.centeredText(this.font, this.title, this.width / 2, 20, 0xFFFFFFFF);
        graphics.centeredText(
                this.font,
                Component.literal("Choose a screen within 16 blocks"),
                this.width / 2,
                38,
                0xFFA0A0A0
        );
        if (this.screens.isEmpty()) {
            graphics.centeredText(
                    this.font,
                    Component.literal("No assembled screens found nearby"),
                    this.width / 2,
                    92,
                    0xFFFF7777
            );
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
