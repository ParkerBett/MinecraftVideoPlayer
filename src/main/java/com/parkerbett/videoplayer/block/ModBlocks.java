package com.parkerbett.videoplayer.block;

import java.util.function.Function;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.references.BlockItemId;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;

import com.parkerbett.videoplayer.MinecraftVideoPlayer;

public final class ModBlocks {
    private static final BlockItemId VIDEO_SCREEN_ID = BlockItemId.create(
            Identifier.fromNamespaceAndPath(MinecraftVideoPlayer.MOD_ID, "video_screen"),
            Identifier.fromNamespaceAndPath(MinecraftVideoPlayer.MOD_ID, "video_screen")
    );

    public static final Block VIDEO_SCREEN = register(
            VIDEO_SCREEN_ID,
            ScreenBlock::new,
            BlockBehaviour.Properties.of().strength(2.0f, 6.0f)
    );

    private ModBlocks() {
    }

    private static Block register(
            BlockItemId id,
            Function<BlockBehaviour.Properties, Block> factory,
            BlockBehaviour.Properties properties
    ) {
        Block block = register(id.block(), factory, properties);
        BlockItem item = new BlockItem(
                block,
                new Item.Properties().useBlockDescriptionPrefix().setId(id.item())
        );
        Registry.register(BuiltInRegistries.ITEM, id.item(), item);
        return block;
    }

    private static Block register(
            net.minecraft.resources.ResourceKey<Block> id,
            Function<BlockBehaviour.Properties, Block> factory,
            BlockBehaviour.Properties properties
    ) {
        Block block = factory.apply(properties.setId(id));
        return Registry.register(BuiltInRegistries.BLOCK, id, block);
    }

    public static void initialize() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS)
                .register(entries -> entries.accept(VIDEO_SCREEN.asItem()));
    }
}
