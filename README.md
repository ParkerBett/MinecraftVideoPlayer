# Parker's Cinema Screens

A Fabric mod for Minecraft 26.3 that lets players build in-world cinema screens, play local videos, and operate each screen from linked control blocks.

## Current implementation

- A placeable Video Screen block with a directional front face and persistent block entity.
- Bounded discovery of connected screen blocks, including rectangular-layout validation and a persistent physical controller anchor that remains stable as the screen is resized.
- Automatic creation of the `video_player/` directory in both client instances and dedicated server game directories.
- Video-file discovery for MP4, M4V, MKV, WebM, MOV, and AVI files, plus filename-only lookup that rejects paths, unsupported files, and symbolic links.
- A separate Screen Controller block opens the video picker for a linked assembled screen. Video Screen blocks themselves are plain black blocks with no menu or interaction.
- Client-local screen selections, kept separate from server block data so one player's local library is not imposed on other players.
- A client-side FFmpeg decoder using JavaCV. It opens local video files, extracts ARGB video frames, reports stream metadata, and supports timestamp seeking. Decoded frames are capped at 1920×1080 to bound memory use.
- Independent client-local playback sessions for assembled screens, with play, pause, stop, and ten-second skip operations. Up to eight screens can decode concurrently.
- Dynamic video textures uploaded during render extraction, plus a block entity renderer that maps one continuous video image across each connected screen while preserving aspect ratio.
- Audio playback through Java Sound using FFmpeg-decoded 16-bit PCM, with pause, resume, seek, and a silent-video fallback when system audio output is unavailable.
- Five separate physical playback buttons: Play, Pause, Stop, Skip Forward, and Skip Backward. A separate Screen Controller block handles video selection. The controller and each playback button can be linked to an assembled screen.
- Per-screen video selections and screen names are saved separately for each singleplayer world or multiplayer server. Physical controls can link to named screens at distant locations.
- Server-validated control links and server-broadcast playback commands for nearby players. Each client uses its own selected local video file.

The FFmpeg CI smoke test generates an MP4 containing video and AAC audio, then verifies that a real video frame and 16-bit audio samples can be decoded. The mod has not yet had an in-game runtime test, and physical audio output still needs testing on a desktop client. The server now tracks playback position, includes it in control commands, and sends drift corrections every two seconds. Clients seek when they drift by more than 300 ms, with an estimated one-way network-latency adjustment. Sub-frame synchronisation, late-join catch-up, and server-hosted video streaming are still in development.

## Planned features

- A complete screen configuration menu with richer playback and display settings.
- Sub-frame playback synchronisation and automatic catch-up for players who join while a screen is already playing.
- Optional server-hosted libraries, so multiplayer servers can provide videos without every player keeping a local copy.

## In-game test procedure

1. Install the mod with Minecraft 26.3, Fabric Loader 0.20.1 or newer, Fabric API, and Java 25.
2. Launch the game once so the mod creates the `video_player/` folder in the Minecraft instance directory. Put a supported video file in that folder.
3. Place Video Screen blocks in a complete rectangle, all facing the same direction. They appear as plain black blocks and have no menu.
4. Place a Screen Controller nearby. Right-click it to link it to the assembled screen, then right-click it again to choose a local video. Shift-right-click it to change or remove its screen link.
5. Place one or more physical playback buttons near the screen. Shift-right-click each button, choose the target screen, then right-click normally to activate it. Shift-right-click again to change or remove its link.
5. In multiplayer local-library mode, every viewer needs their own local copy of the video and must select it for that screen. The server broadcasts control commands with an authoritative position and sends periodic drift corrections. For best results, each viewer should use an identical local copy of the video.

Play starts or resumes, Pause pauses, Stop clears the current playback, and the skip controls move ten seconds backward or forward.

## Multiplayer modes

**Local library (partially implemented):** Each client selects files from its own Minecraft instance's `video_player/` folder. The server tracks playback position and broadcasts control commands plus periodic drift corrections to nearby clients, but does not receive or distribute the local video. Clients should use identical video files for best synchronisation.

**Server library (planned):** The server administrator places videos in the server's `video_player/` folder. The server will advertise available titles and stream video data only to clients watching an authorised screen. Clients will still decode and render the video locally. Streaming will be range-aware and buffered; it will not send full video files to every connected player.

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
