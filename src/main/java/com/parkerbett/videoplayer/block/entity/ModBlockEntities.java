package com.parkerbett.videoplayer.block.entity;

import com.parkerbett.videoplayer.MinecraftVideoPlayer;
import com.parkerbett.videoplayer.block.ModBlocks;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
    private static final ResourceKey<BlockEntityType<?>> VIDEO_SCREEN_ID = ResourceKey.create(
            Registries.BLOCK_ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(MinecraftVideoPlayer.MOD_ID, "video_screen")
    );
    private static final ResourceKey<BlockEntityType<?>> CONTROL_ID = ResourceKey.create(
            Registries.BLOCK_ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(MinecraftVideoPlayer.MOD_ID, "control")
    );

    public static final BlockEntityType<ScreenBlockEntity> VIDEO_SCREEN = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            VIDEO_SCREEN_ID,
            FabricBlockEntityTypeBuilder.create(ScreenBlockEntity::new, ModBlocks.VIDEO_SCREEN).build()
    );

    public static final BlockEntityType<ControlBlockEntity> CONTROL = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            CONTROL_ID,
            FabricBlockEntityTypeBuilder.create(
                    ControlBlockEntity::new,
                    ModBlocks.SCREEN_CONTROLLER,
                    ModBlocks.PLAY_CONTROL,
                    ModBlocks.PAUSE_CONTROL,
                    ModBlocks.STOP_CONTROL,
                    ModBlocks.SKIP_FORWARD_CONTROL,
                    ModBlocks.SKIP_BACKWARD_CONTROL
            ).build()
    );

    private ModBlockEntities() {
    }

    public static void initialize() {
        // Loading this class registers all block entity types.
    }
}
