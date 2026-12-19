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

    public static final BlockEntityType<ScreenBlockEntity> VIDEO_SCREEN = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE,
            VIDEO_SCREEN_ID,
            FabricBlockEntityTypeBuilder.create(ScreenBlockEntity::new, ModBlocks.VIDEO_SCREEN).build()
    );

    private ModBlockEntities() {
    }

    public static void initialize() {
        // Loading this class registers the screen block entity type.
    }
}
