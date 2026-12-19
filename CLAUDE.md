# CLAUDE.md

SlashGuard: client-only mod (MIT, public `slashdaemon/slashguard`) for Minecraft 1.20.5 through 1.21.11 on Fabric, NeoForge and MinecraftForge (Quilt should load the Fabric jars, which use only Fabric Loader, but is not boot-tested). It does two things: it **guards** against known unpatched issues (starting with the Minecraft2Shell FreeType font-hinting bug, by adding `FT_LOAD_NO_HINTING | FT_LOAD_NO_AUTOHINT` to Minecraft's two `FT_Load_Glyph` calls) and it **alerts** — it reports which resource packs it neutralised, once per launch in chat and in the log. Releases go to GitHub Releases and are mirrored to CurseForge and Modrinth. MinecraftForge (LexForge) is supported from 1.20.6 (owner, 2026-12-19); Forge has no 1.20.5 or 1.21.2 build.

**Owner decision reversed (2026-12).** Earlier notes recorded a deliberate choice *not* to be on CurseForge/Modrinth (owner decisions 2026-11-25). That is superseded: a modpack bundling the jar as an override was rejected because the project was not on CurseForge or the Non-CurseForge approved list. SlashGuard is published on both stores (1.3.0 is the first store release). TBA removed the bundled jar from every build in 2.0.17 and its `audit-artifacts.py` allowlist has no SlashGuard entry; SlashGuard returns to TBA as a normal store install (`packwiz cf install`) once the stores approve it, as an ordinary TBA release.

SlashGuard 1.2.0 was the first public build (GitHub only); **1.3.0 is the first release on CurseForge and Modrinth**, and its changelog entry is written to stand on its own. `1.0.0` and `1.1.0` were internal research milestones, never distributed, and nobody adopted the old `fonthintguard` ID — so there is **no** `provides` alias, legacy-ID fallback or migration code, and there must not be one.

## Layout

One source tree, seven jars. No per-version copies of logic.

| Path | What |
|---|---|
| `common/src/main` | `SlashGuard` (startup + tick), `alert/` (`AlertReporter`, `FontScan`, `FontAttribution`, `FontDefinitionFile`, `FontLocations`, `SfntTables`), `HintFlags`, `guard/` (`Guard`, `GuardRegistry`, `GuardResult`, `GuardedFontHint`), `guard/fonthint/FontHintGuard`, `mixin/NativeImageMixin`, `mixin/ClientTickMixin`, `mixin/FontResourceStackMixin`, `slashguard.mixins.json` |
| `common/src/getglyph`, `common/src/loadglyph` | Per-era: `TrueTypeGlyphProviderMixin` (the metrics pass) |
| `common/src/test` | Unit tests (root project): `HintFlagsFreeTypeTest`, `SfntTablesTest`, `alert/FontDefinitionFileTest`, `alert/FontScanTest`. The root project compiles only the Minecraft-free classes (`HintFlags`, `SfntTables`, `FontDefinitionFile`, `FontScan`); keep testable logic in those |
| `fabric/`, `neoforge/`, `forge/` | Loader entry point + metadata; each calls `SlashGuard.init()`. `forge/` is also its own Gradle build (`forge/settings.gradle`, `forge/gradlew` on Gradle 9.3.1): ForgeGradle 7 needs Gradle 9.3+, the main build stays on 8.14 for Loom and ModDevGradle |
| `gradle/fabric.gradle`, `gradle/neoforge.gradle`, `gradle/forge.gradle` | Shared per-loader build; `versions/<name>/gradle.properties` holds the coordinates, `glyph_era` and the shipped range |
| `smoke/` | Boot test harness (separate Gradle build): `run.sh` one client, `matrix.sh` every version |
| `testpack/`, `testpack-plain/` | Smoke resource packs: the canary font (must be reported) and the same font without `fpgm`/`prep` (must not be) |
| `tools/` | `make_test_font.py` (canary, fontTools), `strip_hint_programs.py` (plain variant, stdlib), `interpreter-coverage/` (gcov-instrumented FreeType 2.13.2: proves the bytecode interpreter never runs under our flags; Linux node) |

## Jars

| Jar | MC | Built on | Metrics call | Why the split |
|---|---|---|---|---|
| `neoforge-1.20.6-1.21.1` | NeoForge 20.6–21.1 | 21.1.265 | `getGlyph` | call moved at 1.21.2; NeoForge 20.5 is beta-only and ModDevGradle cannot resolve it, so it is left out (Fabric covers MC 1.20.5) |
| `neoforge-1.21.2-1.21.11` | NeoForge 21.2–21.11 | 21.11.48 | `loadGlyph` | |
| `forge-1.20.6-1.21.1` | Forge 50–52 (MC 1.20.6, 1.21, 1.21.1) | 1.21.1-52.1.22 | `getGlyph` | as NeoForge; there is no Forge for MC 1.20.5 |
| `forge-1.21.3-1.21.11` | Forge 53–61 (MC 1.21.3–1.21.11) | 1.21.11-61.2.6 | `loadGlyph` | no Forge exists for MC 1.21.2 |
| `fabric-1.20.5-1.21.1` | 1.20.5–1.21.1 | 1.21.1 | `getGlyph` `method_2040` → `class_379` | |
| `fabric-1.21.2-1.21.8` | 1.21.2–1.21.8 | 1.21.8 | `loadGlyph` `method_61902` → `class_379` | |
| `fabric-1.21.9-1.21.11` | 1.21.9–1.21.11 | 1.21.11 | `loadGlyph` `method_61902` → `class_11759` | `GlyphInfo` became `UnbakedGlyph`; Loom writes full intermediary descriptors into the mixin |

The render pass is `NativeImage.copyFromFont(FT_Face, int)` (`method_4316`) in every version. All of 1.20.5–1.21.11 ship LWJGL 3.3.3 / FreeType 2.13.2, and 1.20.4 ships no FreeType at all. All of this was checked per version against Mojang's jars (javap) and mappings plus Fabric intermediary.

## Multi-guard rules

- Every guard is a `Guard` in `guard/`; add it to `GuardRegistry.GUARDS` and it runs. Nothing else needs to know about it.
- **An applicable guard is required.** If any guard whose `applies()` is true fails, `SlashGuard.init()` throws and the game stops. Do not add a "degrade gracefully" path: a half-applied guard is exactly the failure `Guard` exists to prevent.
- **A guard that does not apply must not fail startup.** Log `skipped (<reason>)` and carry on. On a version where no guard applies, the mod starts and says so.
- **No config, no kill switch.** Guards are independent in code, not toggleable in behaviour.
- **Per-guard marker interfaces**, not one shared marker (`GuardedFontHint`, not `Guarded`): with several guards, a shared marker would let one guard "verify" on another guard's patch.
- Each guard has an `id()` (`font-hinting`), and its startup line is `[SlashGuard] <id>: <detail>`. Grep for `[SlashGuard]` and the id.
- Guards must be fixes to a real, documented issue, and each one gets a line in the store listing. Never ship someone else's binary (see "Natives" below).

## Alert layer

`alert/` renders what the guards did. Rules: nothing leaves the machine (no network calls, ever); never say "suspicious" unless we actually detected it, because false alarms destroy trust and are a store-rule problem; cap the chat output to one message per launch plus at most one summary per resource reload.

**Never find a Minecraft class or method by name at runtime.** Our code runs against intermediary
names (`ResourceLocation` is `net.minecraft.class_2960`, `parse` is `method_12829`) and string literals
are not remapped, so `Class.forName` and `getMethod(String, ...)` fail on every version — silently.
Take the class from a typed value or a method signature (`FontLocations` reads the location type off
`ResourceProvider.getResource`'s parameter) and match methods by descriptor, checking the result. This one mistake disabled attribution for most of 1.2.0's development.

**Never name the resource-location type in a mixin handler.** Mojmap renamed `ResourceLocation` to
`Identifier` in **1.21.11**, NeoForge runs Mojang names, and the NeoForge 1.21.2–1.21.11 jar spans the
rename; Mixin validates handler descriptors, so a handler naming either type crashes on the other side.
`FontResourceStackMixin` is a `@ModifyVariable` on the `List<Resource>` parameter for this reason.

Reporting: every resource reload (startup, F3+T, pack changes, a server's pack) goes through
`Minecraft.reloadResourcePacks`, which shows a loading overlay and removes it only after the reload has
finished; `SlashGuard.tick()` summarises on each overlay-to-none transition. **Do not register a reload
listener directly**: NeoForge 21.4+ freezes `ReloadableResourceManager`'s listener list and
`registerReloadListener` throws (a 1.2.0 matrix run crashed on exactly this). The tick body is wrapped so
the alert layer can never crash the game. Pack sources come from the pack id: `server/…` (from the
server), `file/…` (installed by you), anything else unlabelled. Chat is held until the player is in a
world (`Gui.onDisconnected` clears chat on joining): one message per launch (protection active + latest
summary), then one per reload that has a summary. Only fonts with a non-empty `fpgm` or `prep` are reported.

**There is no on-screen badge**, deliberately. `GuiGraphics.drawString` returns `int` through 1.21.4
and `void` from 1.21.8; the return type is part of the JVM descriptor and Loom remaps calls to the
build version's shape, so one jar cannot call it across the range. The log line and the chat message
carry the same information.

## Natives

Do not bundle FreeType. Mojang's `lwjgl-freetype:3.4.3-mojang-2.15.0` is *their* build and redistributing it on a store risks the project and the account. A self-compiled upstream FreeType would be license-clean but makes this a different product (per-platform natives, LWJGL ABI coupling, supply-chain burden). Hinting-off reaches the same goal: `FT_LOAD_NO_HINTING` means the interpreter never runs the font's bytecode.

## Build and test

Never on this PC (mindfulent). Use a fleet node (`fleet` skill): `bin/fleet sync <node> ../SlashGuard`, then on the node (JDK 21; on archbox `~/.gradle/jdks/eclipse_adoptium-21-*`; `chmod +x gradlew smoke/*.sh` after a sync):

```bash
./gradlew build          # run each task separately: chained, a failed build hides behind collectJars
./gradlew test
./gradlew collectJars    # five jars in dist/
(cd forge && ./gradlew build && ./gradlew collectJars)   # the two Forge jars, into the same dist/
smoke/matrix.sh                    # boots every MC version / NeoForge line / Forge line; ONLY=forge etc. for one loader
```

`smoke/run.sh` boots one real client with one shipped jar and the canary and plain packs enabled. PASS means the startup check logged, both packs were in the resource reload, the client survived the title screen (which draws a capital A through both patched calls), and the startup reload was summarised exactly once, naming `file/fhg-canary [installed by you]` and not `fhg-plain`. `matrix.sh` has two negative controls, one NeoForge and one Forge: the getGlyph-era jar forced onto 1.21.3 must print `EXPECTED-FAIL`, i.e. fail with a mixin injection error (`EXPECT_FAIL` regex), not for any other reason. Clear `build/`, `versions/*/build` and `dist/` after a source-layout change: Gradle can call stale classes up to date. Run the matrix before every release.

Forge 1.21 (51.0.33) cannot run from ForgeGradle 7's dev runtime (`Module jopt.simple not found`, a ForgeGradle problem, not the mod). Boot it through Prism instead: `PRISM=1 smoke/run.sh forge 1.21-51.0.33 <jar>` builds a throwaway Prism instance `SG-Smoke-forge-<ver>` and needs a signed-in Prism account, plus `XAUTHORITY` and `WAYLAND_DISPLAY` on ubuntubox. `WORLD` is not supported with `PRISM`. Delete the instance afterwards.

The unit tests need `common/src/test/resources/hint-canary.ttf`, made by `tools/make_test_font.py` (fontTools) and committed. Regenerate it only if the script changes, and copy it to `testpack/assets/minecraft/font/` too. `plain.ttf` (test resources and `testpack-plain/assets/slashguard/font/`) is the canary with `fpgm`/`prep` stripped by `tools/strip_hint_programs.py` (stdlib only); regenerate it whenever the canary changes. The smoke run loads both packs: the canary must be named, the plain pack must not.

## Per-release checklist

1. `./gradlew build`, `test`, `collectJars` (separately) on a fleet node (never mindfulent).
2. `smoke/matrix.sh` full run with the current artefacts; every line PASS and both negative controls `EXPECTED-FAIL` (Forge 1.21 via `PRISM=1`, see above).
3. Run `WORLD=<save of the same MC version> smoke/run.sh neoforge|forge ...` once per loader (on Forge use 1.21.11: Forge 1.21.1-52.1.22 crashes on a fresh world with no mods at all, `Can not retrieve LootModifierManager until resources have loaded once`, after our chat message has shown; checked 2026-12-19) (joins the save with `--quickPlaySingleplayer`) and check the `[SlashGuard] protection active … Neutralised font hinting …` chat message appears (the matrix stops at the title screen, so it verifies the log lines only).
4. Bump `mod_version`; add a `CHANGELOG.md` entry (the first public entry is `1.2.0`).
5. Create the GitHub release with all seven jars.
6. Upload each jar to CurseForge and Modrinth as a **version**, tagged with the correct loader and MC range, with the changelog.
7. Update the "Status (date)" block in README and the listings.

## Rules

- Both mixins must stay in sync. `NativeImage.copyFromFont` throws if the render pass's bitmap size differs from the metrics pass.
- Mixins are `required` with `defaultRequire 1`, and `SlashGuard.init()` (run from each loader's client entry point) checks both targets carry `GuardedFontHint`. Don't relax this: a half-applied guard must crash, never run silently.
- Don't add a kill switch or config.
- Don't widen a jar's range without rerunning the matrix: Fabric mixin targets carry exact intermediary descriptors, and the metrics call has already moved once (1.21.2).
- New MC version: re-check the `FT_Load_Glyph` call sites in its `TrueTypeGlyphProvider` and `NativeImage`, and its intermediary names. 26.x doesn't need this, because Mojang ships FreeType 2.15.0 there.
- Be honest in the store listing: SlashGuard mitigates a specific class of attack; it is not a general antivirus, and no public working exploit is known for 1.20.5–1.21.11 as of December 2026.
