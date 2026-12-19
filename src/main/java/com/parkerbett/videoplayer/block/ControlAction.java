package com.parkerbett.videoplayer.block;

/** The action performed by an individual physical control block. */
public enum ControlAction {
    PLAY,
    PAUSE,
    STOP,
    SKIP_FORWARD,
    SKIP_BACKWARD,
    SYNC;

    public static ControlAction fromId(int id) {
        ControlAction[] values = values();
        if (id < 0 || id >= values.length) {
            throw new IllegalArgumentException("Unknown video control action: " + id);
        }
        return values[id];
    }
}
