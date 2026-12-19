# Changelog

## [1.3.0] — first release on CurseForge and Modrinth

SlashGuard is a client-side guard for Minecraft 1.20.5–1.21.11 against Minecraft2Shell, the FreeType
font-hinting bug that these versions still ship unpatched. This is its first release on CurseForge and
Modrinth.

- **Guard.** Turns off TrueType font hinting at both places Minecraft loads a glyph
  (`FT_LOAD_NO_HINTING | FT_LOAD_NO_AUTOHINT`), so a font's hinting bytecode never runs. Fonts still
  load and display. If the guard can't be applied on your version, the game stops at startup with a
  clear error instead of running unprotected. No settings and no off switch.
- **Alerts.** At startup the log says `[SlashGuard] protection active`. After each resource reload, if a
  pack supplied a TrueType font carrying a hinting program, the log names the packs and says whether each
  came from the server you joined or was installed by you. The first time you are in a world each launch,
  one chat message repeats this; later reloads with something to report add one line each. Nothing
  leaves your computer.
- **New: MinecraftForge.** Two Forge jars join the Fabric and NeoForge ones: Forge 1.20.6–1.21.1 and
  1.21.3–1.21.11 (Forge has no 1.20.5 or 1.21.2 build).
- **Mod icon** in the mod list (NeoForge's and Forge's Mods screen, Mod Menu on Fabric).
- Seven jars, all client-only: Fabric 1.20.5–1.21.1, 1.21.2–1.21.8 and 1.21.9–1.21.11; NeoForge
  1.20.6–1.21.1 and 1.21.2–1.21.11; Forge 1.20.6–1.21.1 and 1.21.3–1.21.11.

## [1.2.0] — GitHub release only

The first public build, published on GitHub only; 1.3.0 is the first release on the mod stores. It is
the same font guard as the internal builds below, renamed, with a multi-guard architecture and an alert
layer on top.

- **Renamed to SlashGuard.** Mod ID `slashguard` (Fabric and NeoForge), Java package
  `dev.blockacademy.slashguard`, mixin config `slashguard.mixins.json`, log prefix `[SlashGuard]`,
  jars `slashguard-1.2.0-<loader>-<range>.jar`. There is no `fonthintguard` alias: earlier
  internal builds were research only and were never adopted by any pack.
- **Multi-guard architecture.** Each unpatched issue is a `Guard` (`id`, `applies()`, `check()`), run
  by a registry at startup. A guard that applies must apply or the game stops; a guard that does not
  apply logs `skipped (<reason>)` and never fails startup. Font hinting is guard #1 (`font-hinting`).
- **Alert layer.** The log says `[SlashGuard] protection active` at startup. After each resource reload,
  if a pack supplied a TrueType font carrying a hinting program (`fpgm` or `prep`), the log names the
  packs, saying which came from the server you joined and which you installed. The first time you are
  in a world each launch, one chat message repeats the protection line and the latest summary; later
  reloads with a summary add one chat line each. Vanilla is never named. Nothing leaves the machine.
- Startup log line is now per guard:
  `[SlashGuard] font-hinting: applied (2 sites, flags 0x8002)`.
- Same five jars and same Minecraft support: Fabric 1.20.5–1.21.1, 1.21.2–1.21.8 and 1.21.9–1.21.11;
  NeoForge 20.6–21.1 and 21.2–21.11.

## Internal research (never released)

These versions were built and tested internally and never distributed through a mod store. They are
kept for the record only; do not use them.

### [1.1.0]

- Minecraft 1.20.5 through 1.21.11 on Fabric and NeoForge (was NeoForge 1.21.1 only). Five jars from one source tree: NeoForge 20.6–21.1 and 21.2–21.11; Fabric 1.20.5–1.21.1, 1.21.2–1.21.8 and 1.21.9–1.21.11. The Fabric jars need only Fabric Loader (so Quilt should load them; not tested on Quilt).
- 1.21.2+ has the metrics-pass `FT_Load_Glyph` call in `TrueTypeGlyphProvider.loadGlyph` instead of `getGlyph`; the mixin targets the right method per jar. No change in behaviour: same flags (`0x8002`), same fail-safe startup check (now `GuardCheck`, shared by both loaders).
- NeoForge 1.21.1 jar renamed `fonthintguard-1.1.0-neoforge-1.20.6-1.21.1.jar` (it now also covers 1.20.6–1.21). NeoForge 20.5 (MC 1.20.5) is not supported: that line only ever shipped betas, which ModDevGradle cannot resolve, so it cannot be boot-tested. Use the Fabric jar on 1.20.5.
- `smoke/`: boot test harness that starts a real client per Minecraft version / NeoForge line with the canary pack, plus a negative control.

### [1.0.0]

- First internal implementation (Minecraft 1.21.1 on NeoForge): turns off TrueType hinting (`FT_LOAD_NO_HINTING | FT_LOAD_NO_AUTOHINT`) at both of Minecraft 1.21.1's `FT_Load_Glyph` call sites (`TrueTypeGlyphProvider.getGlyph`, `NativeImage.copyFromFont`). Required mixins plus a startup check, so it never runs half-applied.
- FreeType tests on LWJGL 3.3.3 / FreeType 2.13.2 with the harmless `hint-canary.ttf`, and a canary resource pack for in-game comparison.
