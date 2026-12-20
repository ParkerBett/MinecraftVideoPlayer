package com.parkerbett.videoplayer.block;

import com.parkerbett.videoplayer.MinecraftVideoPlayer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.references.BlockItemId;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import java.util.function.Function;

public final class ModBlocks {
    public static final Block VIDEO_SCREEN = register(itemId("video_screen"), ScreenBlock::new,
            BlockBehaviour.Properties.of().strength(2.0f, 6.0f));
    public static final ScreenControllerBlock SCREEN_CONTROLLER = register(itemId("screen_controller"),
            ScreenControllerBlock::new, BlockBehaviour.Properties.of().strength(1.5f, 4.0f).noOcclusion());
    public static final ControlBlock PLAY_CONTROL = register(itemId("play_control"),
            p -> new ControlBlock(p, ControlAction.PLAY), BlockBehaviour.Properties.of().strength(1.5f, 4.0f).noOcclusion());
    public static final ControlBlock PAUSE_CONTROL = register(itemId("pause_control"),
            p -> new ControlBlock(p, ControlAction.PAUSE), BlockBehaviour.Properties.of().strength(1.5f, 4.0f).noOcclusion());
    public static final ControlBlock STOP_CONTROL = register(itemId("stop_control"),
            p -> new ControlBlock(p, ControlAction.STOP), BlockBehaviour.Properties.of().strength(1.5f, 4.0f).noOcclusion());
    public static final ControlBlock SKIP_FORWARD_CONTROL = register(itemId("skip_forward_control"),
            p -> new ControlBlock(p, ControlAction.SKIP_FORWARD), BlockBehaviour.Properties.of().strength(1.5f, 4.0f).noOcclusion());
    public static final ControlBlock SKIP_BACKWARD_CONTROL = register(itemId("skip_backward_control"),
            p -> new ControlBlock(p, ControlAction.SKIP_BACKWARD), BlockBehaviour.Properties.of().strength(1.5f, 4.0f).noOcclusion());
    public static final CombinedControlPanelBlock COMBINED_CONTROL_PANEL = register(itemId("combined_control_panel"),
            CombinedControlPanelBlock::new, BlockBehaviour.Properties.of().strength(1.5f, 4.0f).noOcclusion());

    private ModBlocks() {}
    private static BlockItemId itemId(String path) {
        Identifier id = Identifier.fromNamespaceAndPath(MinecraftVideoPlayer.MOD_ID, path);
        return BlockItemId.create(id, id);
    }
    private static <T extends Block> T register(BlockItemId id, Function<BlockBehaviour.Properties,T> factory,
                                                 BlockBehaviour.Properties properties) {
        T block = register(id.block(), factory, properties);
        Registry.register(BuiltInRegistries.ITEM, id.item(),
                new BlockItem(block, new Item.Properties().useBlockDescriptionPrefix().setId(id.item())));
        return block;
    }
    private static <T extends Block> T register(ResourceKey<Block> id, Function<BlockBehaviour.Properties,T> factory,
                                                 BlockBehaviour.Properties properties) {
        return Registry.register(BuiltInRegistries.BLOCK, id, factory.apply(properties.setId(id)));
    }
    public static void initialize() {}
}
