package com.parkerbett.videoplayer.client;

import com.parkerbett.videoplayer.block.ControlAction;
import com.parkerbett.videoplayer.block.ControlBlock;
import com.parkerbett.videoplayer.block.ModBlocks;
import com.parkerbett.videoplayer.block.ScreenControllerBlock;
import com.parkerbett.videoplayer.block.entity.ControlBlockEntity;
import com.parkerbett.videoplayer.block.entity.ModBlockEntities;
import com.parkerbett.videoplayer.video.VideoLibrary;
import com.parkerbett.videoplayer.video.VideoPlaybackManager;
import com.parkerbett.videoplayer.network.ControlActionPayload;
import com.parkerbett.videoplayer.network.GiveModItemsPayload;
import com.parkerbett.videoplayer.network.LinkControlPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.network.chat.Component;
import com.parkerbett.videoplayer.video.VideoTextureManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class MinecraftVideoPlayerClient implements ClientModInitializer {
    private static final KeyMapping.Category KEY_CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("minecraft_video_player", "testing")
    );
    private static final KeyMapping GIVE_ITEMS_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.minecraft_video_player.give_items",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_J,
            KEY_CATEGORY
    ));

    private static final KeyMapping TOGGLE_SCREEN_FACING_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.minecraft_video_player.toggle_screen_facing",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_H,
            KEY_CATEGORY
    ));

    public static final Logger LOGGER = LoggerFactory.getLogger("minecraft_video_player/client");

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(LiteralArgumentBuilder.<FabricClientCommandSource>literal("cinema")
                        .then(LiteralArgumentBuilder.<FabricClientCommandSource>literal("clear").executes(context -> {
                            try {
                                int deleted = ClientScreenSelections.clearAllSaved();
                                ClientControlLinks.clear();
                                ScreenLayoutCache.clear();
                                VideoPlaybackManager.stopAll();
                                VideoTextureManager.clear();
                                context.getSource().sendFeedback(Component.literal(
                                        "Cleared saved screen names and video selections from " + deleted + " saved world/server records."
                                ));
                            } catch (java.io.IOException exception) {
                                context.getSource().sendFeedback(Component.literal(
                                        "Could not clear saved screen records: " + exception.getMessage()
                                ));
                            }
                            return 1;
                        })))
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (GIVE_ITEMS_KEY.consumeClick()) {
                if (client.player != null && client.getConnection() != null) {
                    ClientPlayNetworking.send(new GiveModItemsPayload());
                }
            }

            while (TOGGLE_SCREEN_FACING_KEY.consumeClick()) {
                ScreenFacingHud.toggle();
            }
        });

        ScreenFacingHud.register();
        BlockEntityRenderers.register(ModBlockEntities.VIDEO_SCREEN, VideoScreenRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.CONTROL, ControllerMonitorRenderer::new);
        try {
            VideoLibrary.initialize();
            LOGGER.info("Minecraft Video Player client initialised; video directory: {}",
                    VideoLibrary.getVideoDirectory());
        } catch (Exception exception) {
            LOGGER.error("Could not initialise the video library directory", exception);
        }

        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (!level.isClientSide()
                    || hand != InteractionHand.MAIN_HAND
                    || player.isSpectator()) {
                return InteractionResult.PASS;
            }

            BlockPos position = hitResult.getBlockPos();
            Minecraft minecraft = Minecraft.getInstance();
            if (level.getBlockState(position).getBlock() instanceof ScreenControllerBlock) {
                if (!(level.getBlockEntity(position) instanceof ControlBlockEntity control)) {
                    return InteractionResult.PASS;
                }

                if (player.isShiftKeyDown()) {
                    minecraft.gui.setScreen(new ControlLinkScreen(position, minecraft.gui.screen()));
                } else {
                    BlockPos target = ClientControlLinks.getLinkedScreen(position)
                            .or(() -> control.getLinkedScreen())
                            .orElse(null);
                    if (target != null) {
                        // Reaffirm legacy links so the server records their
                        // existing screen block as the persistent resize anchor.
                        ClientPlayNetworking.send(new LinkControlPayload(position.asLong(), target.asLong()));
                        minecraft.gui.setScreen(new VideoLibraryScreen(target, minecraft.gui.screen()));
                    }
                }
                return InteractionResult.SUCCESS;
            }

            if (level.getBlockState(position).getBlock() instanceof ControlBlock controlBlock) {
                if (!(level.getBlockEntity(position) instanceof ControlBlockEntity control)) {
                    return InteractionResult.PASS;
                }

                if (player.isShiftKeyDown()) {
                    minecraft.gui.setScreen(new ControlLinkScreen(position, minecraft.gui.screen()));
                } else if (controlBlock == ModBlocks.COMBINED_CONTROL_PANEL) {
                    ControlAction action = combinedPanelAction(level.getBlockState(position).getValue(ControlBlock.FACING),
                            hitResult.getLocation().x - position.getX(),
                            hitResult.getLocation().z - position.getZ(),
                            hitResult.getDirection());
                    if (action != null) ClientPlayNetworking.send(new ControlActionPayload(position.asLong(), action.ordinal()));
                } else {
                    ClientPlayNetworking.send(new ControlActionPayload(position.asLong(), controlBlock.getAction().ordinal()));
                }
                return InteractionResult.SUCCESS;
            }

            return InteractionResult.PASS;
        });

        ModNetworkingClient.initialize();

        LevelExtractionEvents.END_EXTRACTION.register(
                context -> VideoTextureManager.uploadPendingFrames()
        );

        ClientPlayConnectionEvents.JOIN.register(
                (handler, sender, client) -> {
                    ClientScreenSelections.loadCurrentWorld();
                    ClientControlLinks.loadCurrentWorld();
                }
        );

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            VideoPlaybackManager.stopAll();
            ClientScreenSelections.clear();
            ClientControlLinks.clear();
            ScreenLayoutCache.clear();
            VideoTextureManager.clear();
        });
    }
    private static ControlAction combinedPanelAction(Direction facing, double worldX, double worldZ,
                                                       Direction hitFace) {
        if (hitFace != Direction.UP) return null;
        double localX = switch (facing) {
            case NORTH -> 1.0 - worldX;
            case EAST -> worldZ;
            case SOUTH -> worldX;
            case WEST -> 1.0 - worldZ;
            default -> -1.0;
        };
        double localZ = switch (facing) {
            case NORTH -> 1.0 - worldZ;
            case EAST -> 1.0 - worldX;
            case SOUTH -> worldZ;
            case WEST -> worldX;
            default -> -1.0;
        };
        if (localZ < 6.6 / 16.0 || localZ > 9.4 / 16.0) return null;
        double x = localX * 16.0;
        if (x >= 1.0 && x <= 3.6) return ControlAction.PLAY;
        if (x >= 4.0 && x <= 6.4) return ControlAction.PAUSE;
        if (x >= 6.8 && x <= 9.2) return ControlAction.STOP;
        if (x >= 9.6 && x <= 12.0) return ControlAction.SKIP_FORWARD;
        if (x >= 12.4 && x <= 14.8) return ControlAction.SKIP_BACKWARD;
        return null;
    }

}
