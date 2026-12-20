# Parker's Cinema Screens

Parker's Cinema Screens is a Fabric mod that lets you build large cinema-style screens in Minecraft and play video files on them. Screens are assembled from placeable blocks and operated using separate physical controller blocks.

The project is in **early development**. Features and behaviour may change between releases, and compatibility has not yet been established across every system or multiplayer setup.

## Features

- Build a large screen by placing Video Screen blocks in a rectangular layout.
- Play local video files on an assembled screen while preserving the video's aspect ratio.
- Select videos using a separate Screen Controller block.
- Use physical Play, Pause, Stop, Skip Forward, and Skip Backward controls.
- Link multiple control blocks to a screen.
- Operate multiple assembled screens independently.
- Give each player their own local video selection.
- Use multiplayer playback controls with server-broadcast commands and playback-position corrections.
- Use the included video-decoding libraries without installing a separate FFmpeg application.

## Requirements

- Minecraft **26.3**
- **Fabric Loader 0.20.1** or newer
- **Fabric API** for Minecraft 26.3
- **Java 25** or newer

Install Fabric for the Minecraft version above, then place the mod JAR in the instance's `mods` folder along with Fabric API.

## Adding videos

1. Launch Minecraft once with the mod installed.
2. Open the Minecraft instance directory and find the `video_player` folder created by the mod.
3. Place supported video files in that folder.
4. In Minecraft, use a Screen Controller linked to your assembled screen to open the video picker and select a file.

The file discovery system recognises these extensions:

- `.mp4`
- `.m4v`
- `.mkv`
- `.webm`
- `.mov`
- `.avi`

Actual playback support depends on the codecs and features available in the bundled FFmpeg build. Not every file using a supported extension is guaranteed to decode.

## Building a screen

1. Place Video Screen blocks in a complete rectangle, with every block facing the same direction.
2. Place a Screen Controller and link it to the assembled screen.
3. Open the controller to choose a video from your local `video_player` folder.
4. Place playback control blocks and link them to the screen you want to operate.

The Video Screen blocks display the video. The Screen Controller is used to choose the video, while the physical playback controls operate playback.

## Playback controls

The mod provides separate physical controls for:

| Control | Action |
|---|---|
| Play | Starts or resumes playback |
| Pause | Pauses playback |
| Stop | Stops and clears the current playback |
| Skip Forward | Moves forward 10 seconds |
| Skip Backward | Moves backward 10 seconds |

A control block can be linked to an assembled screen. Use the block's linking interaction to select or change its target screen. The Screen Controller is used for video selection; playback buttons are used for playback actions.

## Multiplayer

The current multiplayer mode uses a **local video library**. Each player who wants to view a video must have a local copy of that video in their own Minecraft instance's `video_player` folder and select it for the screen.

The server broadcasts playback commands and playback-position updates. For the best synchronisation, all viewers should use identical copies of the same video. Differences in files, codecs, hardware, or network conditions may affect playback synchronisation.

Server-hosted video libraries and streaming are not currently available.

## Troubleshooting

- **A video does not appear in the picker:** Check that it is in the active Minecraft instance's `video_player` folder and has one of the supported file extensions.
- **A video is listed but does not play:** The file may use an unsupported codec or contain damaged media. Try another video encoded with widely supported video and audio codecs.
- **Multiplayer playback is out of sync:** Check that every viewer is using an identical copy of the video.
- **The mod does not load:** Confirm that the Minecraft, Fabric Loader, Fabric API, and Java versions match the requirements above.

When reporting a problem, include the Minecraft version, Fabric Loader version, operating system, mod version, relevant log output, and steps to reproduce the issue. Do not share copyrighted video files when reporting playback problems.

## Development

The project uses Gradle and the included Gradle wrapper. To build it, use JDK 25 or newer:

**Windows**
```bat
gradlew.bat build
```

**Linux and macOS**
```sh
./gradlew build
```

Build output is written to `build/libs/`.

## Third-party libraries

This mod bundles JavaCV, JavaCPP, and FFmpeg components for video decoding. Their licences and upstream project information are documented in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

- [JavaCV](https://github.com/bytedeco/javacv)
- [JavaCPP](https://github.com/bytedeco/javacpp)
- [FFmpeg](https://ffmpeg.org/)

## Source code and issue reports

- [Source code](https://github.com/ParkerBett/MinecraftVideoPlayer)
- [Report a bug or request an improvement](https://github.com/ParkerBett/MinecraftVideoPlayer/issues)

Please check existing issues before opening a new one. Include clear reproduction steps and relevant logs where possible.
