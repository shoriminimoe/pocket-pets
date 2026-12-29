# Pocket Pets

A small Android game about looking after a cat, a few minutes at a time.

| | | | |
|---|---|---|---|
| ![Three kittens in a box, waiting to be adopted](docs/screenshots/adopt.png) | ![A cat on the rug in its room, with four treasures on the shelf](docs/screenshots/room.png) | ![A cat in the park with a star stone in its mouth](docs/screenshots/park.png) | ![A cat by the pond at dusk, watching the fish](docs/screenshots/pond.png) |

Adopt a kitten, give it a name, and look in on it now and then. It gets hungry, needs brushing, makes a mess, and grows up within a week or so. In between you can:

- let it chase a mouse on a string, or play hide and seek in the room
- take it to the park, where it digs up treasures for the shelf and fishes in the pond
- come home to a gift, a toppled plant, or a cat tangled in the curtain

You can have more than one cat. A cat that is left alone gets grumpy, but it never falls ill or dies. The game works without an internet connection, and has no ads and no accounts.

## Install

You need a phone with Android 7.0 or newer.

1. On the phone, open the [releases](https://github.com/shoriminimoe/pocket-pets/releases) and download the `.apk` file of the newest one.
2. Open the file. Android asks once whether your browser may install apps: allow it.

To update, install a newer release the same way. Your cats stay.

## Build

You need JDK 17 or newer, and the Android SDK with `platforms;android-37.2` and `build-tools;36.0.0`. Set `JAVA_HOME` and `ANDROID_HOME` to them.

```bash
./gradlew :app:assembleDebug   # the app, in app/build/outputs/apk/debug/
./gradlew test                 # the tests, which need no phone
./gradlew ktlintCheck          # the code style
./gradlew :app:lintDebug       # Android Lint
```

A build of your own has another signature than a release, so uninstall one before you install the other. That deletes your cats.

All art and sound is made by the Python scripts in `tools/`. With [uv](https://docs.astral.sh/uv/) installed, this draws and records everything again:

```bash
uv run tools/generate_cat.py
uv run tools/generate_sprites.py
uv run tools/generate_park.py
uv run tools/generate_sounds.py
```

[CLAUDE.md](CLAUDE.md) explains how the code is put together.

## Licence

The code, the art and the sounds are under the [MIT licence](LICENSE). The font, [Jersey 10](https://github.com/scfried/soft-type-jersey), is under the [SIL Open Font License](docs/licenses/Jersey10-OFL.txt).
