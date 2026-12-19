# SlashGuard

**SlashGuard protects you from malicious resource packs — and tells you when it does.**

SlashGuard is a small client-side mod for **Minecraft 1.20.5 through 1.21.11** on **Fabric, NeoForge and MinecraftForge** (NeoForge and Forge from 1.20.6). It is a guard, not a general antivirus: it neutralises a specific, known class of attack and reports when it does so.

> **Status (December 2026).** SlashGuard mitigates **Minecraft2Shell**, a bug in the FreeType font library that a malicious resource pack could use to run code. The affected Minecraft versions still ship the buggy library and have no official patch. **No working public exploit is known for Minecraft 1.20.5–1.21.11 as of this date** — the [published proof of concept](https://github.com/bikini/minecraft2shell) is built for one binary, the FreeType 2.14.3 in Minecraft 26.3 for Windows, and its memory offsets and code addresses do not carry over. The bug itself does: FreeType 2.13.2, which these versions ship, has the same unchecked `Ins_SHZ` loop. SlashGuard exists because the underlying library is still unpatched, not because an attack is currently in the wild.

## The problem

In November 2026 a security bug nicknamed **Minecraft2Shell** was made public. Minecraft draws TrueType fonts with a library called FreeType. FreeType had a bug in the code that runs a font's built-in *hinting* instructions (small programs inside a font that nudge letters onto the pixel grid). A specially crafted font can use that bug to run code on your computer. All an attacker needs is to get that font into a resource pack you load — for example a server resource pack you accept when joining a server.

FreeType fixed the bug in version 2.15.0 (upstream commits [`1803559c`](https://github.com/freetype/freetype/commit/1803559c4ee407d0bcbf2a67dbe96690cee869d2) and [`7d600a02`](https://github.com/freetype/freetype/commit/7d600a022e1d813e85a8c94ffd395f6135872267), both in `Ins_SHZ`). Mojang ships the fixed FreeType from Minecraft 26.x. **Minecraft 1.20.5 through 1.21.11 still ship FreeType 2.13.2**, which has the bug, and Mojang has not backported the fix to them. Minecraft 1.20.4 and older do not use FreeType at all.

## What SlashGuard does

SlashGuard has two jobs:

1. **Guard.** It tells FreeType to **never run a font's hinting instructions**. The buggy code only runs when hinting is on, so with hinting off a malicious font cannot reach it. Fonts still load and display.
2. **Alert.** It tells you, in chat and in the log, that the protection is active and which resource packs it neutralised: packs that ship a TrueType font carrying a hinting program (a font program or control-value program). It says whether each pack came from the server you joined or was installed by you. It never sends any data anywhere.

What you'll notice:

- **Almost nothing.** Minecraft's own fonts are pixel (bitmap) fonts and look exactly the same. Text drawn with TrueType fonts from some resource packs or mods may look slightly softer at small sizes.
- **No settings and no off switch.** The protection is not optional; there is deliberately no way to disable it.
- **Fails safe.** If SlashGuard cannot apply a guard that applies to your version, the game stops at startup with a clear error instead of running unprotected.

When it's working, your game log contains one line per guard:

```
[SlashGuard] font-hinting: applied (2 sites, flags 0x8002)
[SlashGuard] protection active (1 guard(s))
```

The first time you're in a world each launch, you get one chat message saying the same, followed by the packs SlashGuard neutralised if there were any, for example:

```
[SlashGuard] protection active (1 guard(s)). Neutralised font hinting in 1 pack(s): file/MyFontPack.zip [installed by you]
```

After that, a resource reload that loads such a font (joining a server with a resource pack, changing packs, F3+T) adds one line of its own. Being named is not an accusation: most ordinary TrueType fonts carry hinting programs, and SlashGuard simply stopped them from running. A pack that isn't named isn't proven safe either: a font whose bytecode sits only in its per-glyph programs is neutralised all the same but not named.

## Install

Put the jar for your Minecraft version and loader in your instance's `mods` folder. It is only needed on the client: servers don't need it, and players with or without it can join the same server.

| Minecraft | Fabric | NeoForge | Forge |
|---|---|---|---|
| 1.20.5 | `fabric-1.20.5-1.21.1` | — | — |
| 1.20.6 – 1.21.1 | `fabric-1.20.5-1.21.1` | `neoforge-1.20.6-1.21.1` | `forge-1.20.6-1.21.1` |
| 1.21.2 | `fabric-1.21.2-1.21.8` | `neoforge-1.21.2-1.21.11` | — |
| 1.21.3 – 1.21.8 | `fabric-1.21.2-1.21.8` | `neoforge-1.21.2-1.21.11` | `forge-1.21.3-1.21.11` |
| 1.21.9 – 1.21.11 | `fabric-1.21.9-1.21.11` | `neoforge-1.21.2-1.21.11` | `forge-1.21.3-1.21.11` |

Each jar is named `slashguard-<version>-<loader>-<range>.jar`, e.g. `slashguard-1.3.0-forge-1.21.3-1.21.11.jar`.

On NeoForge, Minecraft 1.20.5 isn't supported (NeoForge only ever released betas for it), and Forge never released builds for 1.20.5 or 1.21.2; use the Fabric jar there. The Fabric jars need only Fabric Loader, not Fabric API, so Quilt should load them too, but we have only tested them on Fabric. If you pick the wrong jar, the loader refuses it at startup with a version message. Minecraft 26.x doesn't need SlashGuard, because Mojang already ships the fixed FreeType there.

## How it works

Minecraft asks FreeType for a glyph in exactly two places:

| Class | Method | What it does |
|---|---|---|
| `com.mojang.blaze3d.font.TrueTypeGlyphProvider` | `getGlyph` (1.20.5–1.21.1) or `loadGlyph` (1.21.2–1.21.11) | measures the glyph |
| `com.mojang.blaze3d.platform.NativeImage` | `copyFromFont` | draws the glyph |

SlashGuard uses two small mixins to add `FT_LOAD_NO_HINTING | FT_LOAD_NO_AUTOHINT` (`0x8002`) to the `FT_Load_Glyph` call in each. With `FT_LOAD_NO_HINTING`, FreeType never prepares or runs any of the font's bytecode: the `fpgm`, `prep` and per-glyph programs (`tt_loader_init` in FreeType 2.13.2's `src/truetype/ttgload.c`). Both places must use the same flags, because Minecraft checks that the measured and drawn glyph sizes match.

In 1.21.2 Mojang moved the measuring call from `getGlyph` into a new `loadGlyph` method, and in 1.21.9 its return type changed. The two mixins live in one source tree; each jar compiles the variant that matches the code of its versions. See `CLAUDE.md` for the matrix.

SlashGuard is a **mitigation, not a FreeType upgrade**. It removes the hinting interpreter, where this bug lives, from reach. It does not change the FreeType version, and it does not bundle anyone else's copy of FreeType: Mojang's build of the library is theirs to distribute, not ours.

## What SlashGuard does not do

- It is **not** a general antivirus. It neutralises a specific class of font-hinting attack. It cannot detect every malicious resource pack, and "no warning" does not mean "safe".
- It does **not** patch Minecraft or replace official updates. When a fixed Minecraft (26.x) is available to you, that is the better fix.
- It does **not** send data anywhere, and it never will.

## How it's tested

We test with a harmless font instead of attack code:

- `tools/make_test_font.py` builds `hint-canary.ttf`: one glyph, a plain box, whose hinting moves it 100 pixels up. The move needs all three kinds of TrueType program: the control-value program (`prep`) sets the distance, the font program (`fpgm`) defines the function that moves it, and the glyph's own program calls it. If the hinting code runs, the box jumps; if it doesn't, the box stays put.
- **Unit tests** (`HintFlagsFreeTypeTest`) load that font with the same FreeType that Minecraft 1.20.5–1.21.11 ship (LWJGL 3.3.3, FreeType 2.13.2). With the load flags Minecraft uses (taken from 1.21.1) the box moves; with SlashGuard's settings it doesn't, and the measuring and drawing passes agree on its size.
- **Boot tests** (`smoke/matrix.sh`) start a real client for every Minecraft version from 1.20.5 to 1.21.11 on Fabric, every NeoForge line from 20.6 to 21.11 and every MinecraftForge line from 1.20.6 to 1.21.11, each with the shipped jar, `testpack/` (a resource pack that draws every capital A with the canary font) and `testpack-plain/` (the same font with its font and control-value programs removed). Each one must log the startup check, reach the title screen (which draws an A through both patched calls), and report the startup reload exactly once, naming the canary pack and not the plain one. Two negative controls put the NeoForge and the Forge 1.20.6–1.21.1 jar on 1.21.3, and each must stop at startup with a mixin injection error, not some other failure.
- **Interpreter coverage** (`tools/interpreter-coverage/run.sh`): builds upstream FreeType 2.13.2 with code coverage and loads 12,802 glyphs from the canary and 25 ordinary system fonts the way Minecraft does. With Minecraft's flags the bytecode interpreter runs 1.66 million instructions; with SlashGuard's flags it runs none, and its entry points (`fpgm`, `prep`, glyph programs) are never called.
- **By eye:** in `./gradlew :versions:neoforge-1.20.6:runClient` (with the mod) the canary A sits on the line; in `runVanillaClient` (without it) the A is pushed out of place.

## Building

Requires JDK 21.

```bash
./gradlew build                # the five Fabric and NeoForge jars
./gradlew collectJars          # copy them to dist/
(cd forge && ./gradlew build && ./gradlew collectJars)   # the two Forge jars (own build: ForgeGradle 7 needs Gradle 9.3+)
./gradlew test                 # unit tests: FreeType, sfnt reader, font definitions, summary
smoke/matrix.sh               # boot tests: one real client per version (needs a desktop session)
```

## Credits

The idea of turning off hinting where Minecraft loads glyphs comes from the community fixes [Ctrl-Creeper/minecraft2shell-fix](https://github.com/Ctrl-Creeper/minecraft2shell-fix) and [sunrisemc-tw/minecraft2shell-fix](https://github.com/sunrisemc-tw/minecraft2shell-fix). SlashGuard is a separate implementation and doesn't use their code.

Made by [The Block Academy](https://theblock.academy).

## License

[MIT](LICENSE)
