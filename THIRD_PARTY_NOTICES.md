# Third-party notices

This project includes JavaCV, JavaCPP, and FFmpeg components in its distributable mod jar.

## JavaCV 1.5.14

- Project: https://github.com/bytedeco/javacv
- API documentation: https://bytedeco.org/javacv/apidocs/
- License: Apache License 2.0. See the upstream repository for the license text.

## JavaCPP 1.5.14

- Project: https://github.com/bytedeco/javacpp
- License: Apache License 2.0. See the upstream repository for the license text.

## FFmpeg 8.1.2

- Project: https://ffmpeg.org/
- Source: https://github.com/FFmpeg/FFmpeg/tree/n8.1.2
- Bytedeco preset and build recipes: https://github.com/bytedeco/javacpp-presets/tree/1.5.14/ffmpeg
- License: LGPL version 2.1 or later for the standard build. FFmpeg's optional GPL components are not enabled by this project.
- The project uses the standard `org.bytedeco:ffmpeg` platform classifiers. It does not use the separate GPL-enabled FFmpeg platform artifact.

FFmpeg's own licensing guidance explains that optional GPL components change the applicable license and that distributors of FFmpeg binaries must make the corresponding source and build information available: https://www.ffmpeg.org/legal.html

Before publishing a public binary release, the matching FFmpeg source archive and the exact Bytedeco build recipe/configuration will be attached alongside the mod release. The source links above identify the upstream versions currently bundled.

## Important

The Minecraft Video Player project itself is licensed under MIT. That project license does not replace or override the separate licenses for the bundled third-party components listed above.
