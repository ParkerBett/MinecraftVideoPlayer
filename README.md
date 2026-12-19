# Minecraft Video Player

A Fabric mod for Minecraft 26.3 that lets players build in-world video screens, load videos, and operate each screen from linked control blocks.

## Current implementation

- A placeable Video Screen block with a directional front face and persistent block entity.
- Bounded discovery of connected screen blocks, including rectangular-layout validation and a deterministic controller position for shared screen settings.
- Automatic creation of the `video_player/` directory in both client instances and dedicated server game directories.
- Video-file discovery for MP4, M4V, MKV, WebM, MOV, and AVI files, plus filename-only lookup that rejects paths, unsupported files, and symbolic links.
- A client-side video picker opened by right-clicking a Video Screen. It lists files from the local `video_player/` folder and supports paging.
- Client-local screen selections, kept separate from server block data so one player's local library is not imposed on other players.
- A client-side FFmpeg decoder using JavaCV. It opens local video files, extracts ARGB video frames, reports stream metadata, and supports timestamp seeking. Decoded frames are capped at 1920×1080 to bound memory use.

The decoder is not yet connected to playback controls or the screen renderer. Audio playback, playback scheduling, screen rendering, physical controls, persistent client-side selections, and multiplayer playback synchronisation/streaming are still in development.

## Planned features

- A screen made from connected screen blocks, with one continuous picture across the assembled surface.
- Automatic screen dimensions, centred video, and preserved source aspect ratio (letterboxing or pillarboxing when needed).
- Persistent per-screen video selections and a complete screen configuration menu.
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

- Fabric Loader and Fabric API provide the Minecraft mod platform.
- JavaCV 1.5.14 and JavaCPP 1.5.14 provide the Java/native bridge.
- FFmpeg 8.1.2 provides local video decoding. The universal jar currently bundles native runtimes for Windows x64, Linux x64/ARM64, and macOS x64/ARM64, making the jar approximately 131 MB.

The project uses the standard FFmpeg artifacts, not the separate GPL-enabled FFmpeg build. FFmpeg's default licensing is LGPL v2.1 or later; optional GPL components change the licensing when explicitly enabled. See [FFmpeg's official licensing notes](https://www.ffmpeg.org/legal.html) and [third-party notices](THIRD_PARTY_NOTICES.md).

## Build

Use JDK 25 and the included Gradle wrapper:

```sh
./gradlew build
```

The distributable jars are written to `build/libs/`.

## License

MIT
