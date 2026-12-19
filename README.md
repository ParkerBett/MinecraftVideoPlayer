# Minecraft Video Player

A Fabric mod for Minecraft 26.3 that lets players build in-world video screens, load videos, and operate each screen from linked control blocks.

## Current implementation

- A placeable Video Screen block with a directional front face.
- Bounded discovery of connected screen blocks, including rectangular-layout validation (rendering is not wired up yet).

## Planned features

- A screen made from connected screen blocks, with one continuous picture across the assembled surface.
- Automatic screen dimensions, centred video, and preserved source aspect ratio (letterboxing or pillarboxing when needed).
- A screen menu for choosing a video from the active instance's `video_player/` folder.
- Individually linked Play, Pause, Stop, Seek Forward, and Seek Backward control blocks.
- Independent playback state for each screen.
- Client-side decoding and rendering with server-authoritative playback state.
- Optional server-hosted libraries, so multiplayer servers can provide videos without every player keeping a local copy.

## Multiplayer modes

**Local library:** Each client selects files from its own Minecraft instance's `video_player/` folder. The server synchronises playback commands and timestamps, but does not receive the local video.

**Server library:** The server administrator places videos in the server's `video_player/` folder. The server advertises available titles and streams video data only to clients watching an authorised screen. Clients still decode and render the video locally. Streaming will be range-aware and buffered; it will not send full video files to every connected player.

Server streaming is subject to bandwidth and server-resource limits. The implementation will include safeguards and configurable limits before this mode is considered production-ready.

## Video files

The mod creates a `video_player` directory in the active game directory. Supported formats will depend on the selected decoder backend; the initial file discovery layer recognises MP4, M4V, MKV, WebM, MOV, and AVI files.

## Target platform

- Minecraft 26.3
- Fabric Loader 0.20.1 or newer
- Java 25
- Fabric API

## External libraries

Fabric API and Fabric Loader are the Minecraft mod platform dependencies. No third-party video decoder has been added yet. WATERMeDIA has been evaluated as a promising option, but its current published version matrix lists support through Minecraft 26.2 rather than 26.3, and it has separate API/binaries dependencies and non-commercial licensing conditions. It will not be integrated until the exact target version and distribution terms are suitable. The decoder choice will be validated against Minecraft 26.3, native-library packaging, and multiplayer streaming before it is introduced.

## Build

Use JDK 25 and the included Gradle wrapper:

```sh
./gradlew build
```

The distributable jars are written to `build/libs/`.

## License

MIT
