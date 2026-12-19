# Minecraft Video Player

A Fabric mod for Minecraft 26.3 that lets players build large in-world video screens, load local video files, and operate each screen from linked control blocks.

## Current status

The repository is being established. Gameplay features are being implemented in stages; this is not yet a playable release.

## Planned features

- A screen block that detects connected screen panels and renders one continuous picture across them.
- Automatic screen dimensions, centred video, and preserved source aspect ratio (letterboxing/pillarboxing when needed).
- A screen menu for choosing a video from the instance's `video_player/` folder.
- Individually linked Play, Pause, Stop, Seek Forward, and Seek Backward control blocks.
- Independent playback state for each screen.
- Client-side video decoding and rendering, with server-synchronised playback commands.

## Target platform

- Minecraft 26.3
- Fabric Loader 0.20.1 or newer
- Java 25
- Fabric API

## Video files

The mod will create a `video_player` directory in the active game directory. Players will place supported video files there. Video files are local client assets and are not uploaded to a server.

## Build

Use JDK 25 and Gradle 9.7.1 or newer:

```sh
gradle build
```

The distributable jar will be written to `build/libs/`.

## External video library

The planned decoder is JavaCV backed by FFmpeg. The exact runtime packaging and supported formats will be documented once the first playback prototype has been validated.

## License

MIT
