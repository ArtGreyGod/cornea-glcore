# Cornea GLCore

Runs **Minecraft 1.16.1** (Fabric) on a forward-compatible OpenGL 4.1 core context. The game needs the old fixed-function
pipeline, which core contexts don't have, so this mod emulates it: matrices, lighting, fog, quads and display state become
shaders and vertex buffers.

That is what makes modern shaders possible on macOS, where only core contexts go beyond OpenGL 2.1. It is part of
[Cornea](https://github.com/ArtGreyGod/cornea).

> Not affiliated with or endorsed by IrisShaders or CaffeineMC. It is included in the [downloads of Cornea](https://github.com/ArtGreyGod/cornea/releases).

## Building

You need a Java 21 JDK to run Gradle and a Java 8 JDK to compile.

```sh
./gradlew build
```

## License

[LGPL-3.0-only](LICENSE). See [NOTICE](NOTICE) for credits.
