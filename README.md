<div align="center">

  <h1>VYRO</h1>

  <p>
    A light Android TV app for streaming, with AIOStreams as the only stream source.
    <br />
    Built as a fork of NuvioTV, with a focus on fast start-up and a simple interface.
  </p>

</div>

## What VYRO is

- A lean Android TV app (Kotlin, Jetpack Compose, TV Material 3).
- Playback with Media3.
- Streams come only from [AIOStreams](https://github.com/Viren070/AIOStreams).
- Cinema-only titles are hidden from catalogs until they are out on streaming or digital.

## Build

See [VYRO_MAC_DEVELOPMENT.md](./VYRO_MAC_DEVELOPMENT.md) for the setup on macOS with Android Studio and the Android TV emulator.

```bash
./gradlew :app:installFullDebug
```

More design and plan documents are in the root of this repo, starting with [VYRO_ARCHITECTURE.md](./VYRO_ARCHITECTURE.md) and [VYRO_ROADMAP.md](./VYRO_ROADMAP.md).

## Credits

VYRO is a fork of [NuvioTV](https://github.com/NuvioMedia/NuvioTV) by NuvioMedia, licensed under the GNU General Public License v3.0. Changes made in this fork are also released under that license.

## License

[GNU General Public License v3.0](./LICENSE)
