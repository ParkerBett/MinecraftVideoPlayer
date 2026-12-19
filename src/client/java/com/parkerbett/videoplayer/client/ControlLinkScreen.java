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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Links a physical control to a previously named screen, regardless of distance. */
public final class ControlLinkScreen extends Screen {
    private static final int PAGE_SIZE = 5;
    private final BlockPos controlPosition;
    private final Screen parent;
    private final List<ClientScreenSelections.NamedScreen> screens;
    private int page;

    public ControlLinkScreen(BlockPos controlPosition, Screen parent) {
        super(Component.literal("Link control to screen"));
        this.controlPosition = controlPosition.immutable();
        this.parent = parent;
        this.screens = discoverSelectableScreens(this.controlPosition);
    }

    private static List<ClientScreenSelections.NamedScreen> discoverSelectableScreens(BlockPos controlPosition) {
        List<ClientScreenSelections.NamedScreen> result = new ArrayList<>(ClientScreenSelections.getNamedScreens());
        Set<BlockPos> known = new HashSet<>();
        for (ClientScreenSelections.NamedScreen screen : result) known.add(screen.position());

        // Nearby unnamed screens are included for first-time setup. Once named,
        // screens remain in the list even when controls are placed far away.
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) {
            for (int x = -16; x <= 16; x++) {
                for (int y = -8; y <= 8; y++) {
                    for (int z = -16; z <= 16; z++) {
                        BlockPos candidate = controlPosition.offset(x, y, z);
                        if (!minecraft.level.getBlockState(candidate).is(ModBlocks.VIDEO_SCREEN)) continue;
                        ScreenLayoutCache.discover(minecraft.level, candidate)
                                .map(ScreenLayout::controllerPos)
                                .filter(known::add)
                                .ifPresent(position -> result.add(
                                        new ClientScreenSelections.NamedScreen(position, "Unnamed screen")
                                ));
                    }
                }
            }
        }
        result.sort(Comparator.comparing(ClientScreenSelections.NamedScreen::name, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(result);
    }
    @Override
    protected void init() {
        super.init();
        int left = this.width / 2 - 130;
        int firstY = 58;
        int start = this.page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, this.screens.size());

        for (int index = start; index < end; index++) {
            ClientScreenSelections.NamedScreen screen = this.screens.get(index);
            BlockPos target = screen.position();
            String label = screen.name() + "  (" + target.getX() + ", "
                    + target.getY() + ", " + target.getZ() + ")";
            this.addRenderableWidget(Button.builder(Component.literal(label), button -> {
                ClientControlLinks.setLinked(this.controlPosition, target);
                ClientPlayNetworking.send(new LinkControlPayload(
                        this.controlPosition.asLong(), target.asLong()
                ));
                Minecraft.getInstance().gui.setScreen(this.parent);
            }).bounds(left, firstY + (index - start) * 25, 260, 20).build());
        }

        this.addRenderableWidget(Button.builder(Component.literal("Unlink control"), button -> {
            ClientControlLinks.setLinked(this.controlPosition, null);
            ClientPlayNetworking.send(new LinkControlPayload(this.controlPosition.asLong(), Long.MIN_VALUE));
            Minecraft.getInstance().gui.setScreen(this.parent);
        }).bounds(left, this.height - 82, 260, 20).build());

        if (this.page > 0) {
            this.addRenderableWidget(Button.builder(Component.literal("Previous"), button -> {
                this.page--;
                this.rebuildWidgets();
            }).bounds(left, this.height - 56, 125, 20).build());
        }
        if (end < this.screens.size()) {
            this.addRenderableWidget(Button.builder(Component.literal("Next"), button -> {
                this.page++;
                this.rebuildWidgets();
            }).bounds(left + 135, this.height - 56, 125, 20).build());
        }
        this.addRenderableWidget(Button.builder(Component.literal("Done"),
                button -> Minecraft.getInstance().gui.setScreen(this.parent))
                .bounds(this.width / 2 - 50, this.height - 30, 100, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xA0000000);
        graphics.centeredText(this.font, this.title, this.width / 2, 20, 0xFFFFFFFF);
        graphics.centeredText(this.font,
                Component.literal("Choose a named screen. Distance does not matter."),
                this.width / 2, 38, 0xFFA0A0A0);
        if (this.screens.isEmpty()) {
            graphics.centeredText(this.font,
                    Component.literal("No named screens yet. Name one at its Screen Controller."),
                    this.width / 2, 92, 0xFFFF7777);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
