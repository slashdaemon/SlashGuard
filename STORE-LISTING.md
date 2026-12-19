# SlashGuard

**SlashGuard protects you from malicious resource packs, and tells you when it does.**

A small client-side mod for **Minecraft 1.20.5–1.21.11** on **Fabric, NeoForge and Forge**. It is a guard, not a general antivirus: it neutralises one specific, known class of attack and reports when it does so.

> **Status (December 2026).** SlashGuard mitigates **Minecraft2Shell**, a bug in the FreeType font library that a malicious resource pack could use to run code on your computer. Minecraft 1.20.5–1.21.11 still ship the affected FreeType (2.13.2) and have no official patch. **No working public exploit is known for these versions as of this date.** The published proof of concept targets a different FreeType build (Minecraft 26.3 on Windows) and does not carry over, but the underlying bug is present. SlashGuard exists because the library is still unpatched, not because an attack is known to be in the wild.

## The problem

Minecraft draws TrueType fonts with FreeType. FreeType had a bug in the code that runs a font's built-in *hinting* instructions, small programs inside a font that nudge letters onto the pixel grid. A specially crafted font can use it to run code. An attacker only needs to get that font into a resource pack you load, for example a server resource pack you accept when joining.

FreeType fixed this in 2.15.0, and Mojang ships the fix from Minecraft 26.x. Minecraft 1.20.5–1.21.11 were never updated. Minecraft 1.20.4 and older don't use FreeType at all.

## What SlashGuard does

1. **Guard.** It tells FreeType to never run a font's hinting instructions. The buggy code only runs when hinting is on, so a malicious font can't reach it. Fonts still load and display.
2. **Alert.** Once per launch it tells you in chat, and in the log, that protection is active and which resource packs it neutralised. It also says whether each pack came from the server you joined or was installed by you. Later resource reloads (joining a server with a pack, F3+T, changing packs) add one line when there's something to report.

**What you'll notice:** almost nothing. Minecraft's own fonts are bitmap fonts and look exactly the same. TrueType fonts from some packs or mods may look slightly softer at small sizes.

**No settings and no off switch.** The protection is deliberately not optional.

**Fails safe.** If SlashGuard can't apply its protection on your version, the game stops at startup with a clear error instead of running unprotected.

**Nothing leaves your computer.** SlashGuard makes no network connections, ever.

### Reading the alert

Being named is not an accusation. Most ordinary TrueType fonts carry hinting programs, and SlashGuard simply stopped them from running. A pack that isn't named isn't proven safe either. SlashGuard names fonts that carry a font program or control-value program (`fpgm`/`prep`); a font whose bytecode sits only in per-glyph programs is neutralised all the same, but not named.

## Install

Client only: servers don't need it, and players with or without it can join the same server.

| Minecraft | Fabric | NeoForge | Forge |
|---|---|---|---|
| 1.20.5 | fabric-1.20.5-1.21.1 | — | — |
| 1.20.6 – 1.21.1 | fabric-1.20.5-1.21.1 | neoforge-1.20.6-1.21.1 | forge-1.20.6-1.21.1 |
| 1.21.2 | fabric-1.21.2-1.21.8 | neoforge-1.21.2-1.21.11 | — |
| 1.21.3 – 1.21.8 | fabric-1.21.2-1.21.8 | neoforge-1.21.2-1.21.11 | forge-1.21.3-1.21.11 |
| 1.21.9 – 1.21.11 | fabric-1.21.9-1.21.11 | neoforge-1.21.2-1.21.11 | forge-1.21.3-1.21.11 |

- **Fabric:** needs only Fabric Loader, not Fabric API. Quilt should load it too, but it's untested there.
- **1.20.5 and 1.21.2:** NeoForge only released betas for 1.20.5, and Forge has no build for 1.20.5 or 1.21.2; use the Fabric jar there.
- **Not needed:** Minecraft 26.x ships the fixed FreeType.

## What SlashGuard does not do

- It is **not** a general antivirus. It can't detect every malicious pack, and no warning does not mean safe.
- It does **not** patch Minecraft or replace official updates. If you can move to Minecraft 26.x, that is the better fix.
- It does **not** bundle or replace FreeType; it changes how Minecraft calls it.

## How it's tested

- A harmless test font whose hinting visibly moves a letter shows the hinting code runs without SlashGuard and doesn't with it.
- Every release boots a real client on every supported Minecraft version (Fabric) and every NeoForge and Forge line.
- A coverage build of FreeType 2.13.2 confirms the bytecode interpreter runs zero instructions under SlashGuard's settings, across 12,802 glyphs from 26 fonts.

## AI disclosure

SlashGuard's code was written with substantial AI assistance (Anthropic's Claude), directed and tested by The Block Academy. The test results above come from real runs.

## Credits

The idea of turning off hinting where Minecraft loads glyphs comes from the community fixes by Ctrl-Creeper and sunrisemc-tw. SlashGuard is a separate implementation and uses none of their code.

Source and issues: github.com/slashdaemon/slashguard · MIT License · Made by The Block Academy
