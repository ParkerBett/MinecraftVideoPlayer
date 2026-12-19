package com.parkerbett.videoplayer.client;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Direction;

public final class VideoScreenRenderState extends BlockEntityRenderState {
    public boolean visible;
    public boolean buffering;
    public boolean loadingIcon;
    public float loadingPhase;
    public Identifier texture;
    public Direction facing;
    public float left;
    public float right;
    public float bottom;
    public float top;
    public float uLeft;
    public float uRight;
    public float vTop;
    public float vBottom;
}
