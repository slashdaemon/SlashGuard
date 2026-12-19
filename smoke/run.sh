#!/bin/sh
# Boot test for one shipped jar on one real client, with the canary font pack enabled so the title
# screen's capital A goes through both patched FT_Load_Glyph calls.
#
#   smoke/run.sh fabric   <mc version>       <jar>     e.g. smoke/run.sh fabric 1.21.4 dist/slashguard-1.2.0-fabric-1.21.2-1.21.8.jar
#   smoke/run.sh neoforge <neoforge version> <jar>     e.g. smoke/run.sh neoforge 21.4.161 dist/...-neoforge-1.21.2-1.21.11.jar
#   smoke/run.sh forge    <mc>-<forge version>   <jar>   e.g. smoke/run.sh forge 1.21.4-54.1.22 dist/...-forge-1.21.3-1.21.11.jar
#
# PASS: the mod logged its startup check, resources finished loading, the client was still alive with
# no crash report SETTLE seconds later, and the alert layer reported exactly once, naming the canary pack
# (hinted font) and not the plain pack (unhinted font: the false-alarm check).
# Needs JAVA_HOME = a JDK 21 and a desktop session.
# Prints one "RESULT <loader> <version> PASS|FAIL <reason>" line; logs stay in smoke/runs/<run>/.
#
# EXPECT_FAIL=<regex>: a negative control. The run must FAIL *and* the regex must match the run's game
# log, Gradle log or crash report; it then prints "EXPECTED-FAIL", otherwise "FAIL wrong failure ...".
# A control that fails for an unrelated reason (a dependency range, a download) proves nothing.
#
# WORLD=<save directory> (NeoForge and Forge): copy that save into the run and join it at startup with
# --quickPlaySingleplayer; PASS then also needs the in-world chat message ("[CHAT] [SlashGuard] protection
# active ... Neutralised font hinting ... fhg-canary"). The save must be from the same Minecraft version.
#
# PRISM=1 (NeoForge and Forge): launch through Prism Launcher instead of the Gradle dev runtime, i.e. a
# real loader install as a player has it. For a line whose dev runtime cannot start (ForgeGradle 7 on
# Forge 1.21 / 51.x: "Module jopt.simple not found"). Builds instances/SG-Smoke-<loader>-<ver> in
# PRISM_HOME (default ~/.local/share/PrismLauncher) and runs it with JAVA_HOME's java, using Prism's
# default account; the same checks apply. The instance is deleted at the start of the next run.
set -u
loader=$1 ver=$2 jar=$(cd "$(dirname "$3")" && pwd)/$(basename "$3")
root=$(cd "$(dirname "$0")/.." && pwd)
TIMEOUT=${TIMEOUT:-900} SETTLE=${SETTLE:-30}

# The jar path can pick up a space ("Program Files") and a JVM -D property splits on it, so always
# copy the jar into the project (whose path has no spaces) and hand that copy to the launcher.
mkdir -p "$root/smoke/runs"
cp "$jar" "$root/smoke/runs/under-test.jar" || echo "SLASHGUARD-TEST: copy failed from $jar" >&2
jar="$root/smoke/runs/under-test.jar"
echo "SLASHGUARD-TEST: jar=$jar ($(ls -la "$jar" 2>&1))" >&2

# Minecraft version of the run (NeoForge 21.4.161 -> 1.21.4, 21.0.x -> 1.21, 20.6.x -> 1.20.6)
if [ "$loader" = neoforge ]; then
  mc=$(echo "$ver" | awk -F. '{ if ($2 == "0") print "1." $1; else print "1." $1 "." $2 }')
elif [ "$loader" = forge ]; then
  mc=${ver%%-*}
else
  mc=$ver
fi

# Resource pack format per Minecraft version (1.21.9+ uses min_format/max_format)
case $mc in
  1.20.5|1.20.6) fmt=32 ;; 1.21|1.21.1) fmt=34 ;; 1.21.2|1.21.3) fmt=42 ;; 1.21.4) fmt=46 ;;
  1.21.5) fmt=55 ;; 1.21.6) fmt=63 ;; 1.21.7|1.21.8) fmt=64 ;; 1.21.9|1.21.10) fmt=69 ;; 1.21.11) fmt=75 ;;
  *) echo "RESULT $loader $ver FAIL unknown MC version $mc"; exit 1 ;;
esac

run=$root/smoke/runs/$loader-$ver
if [ -n "${PRISM:-}" ]; then
  case $loader in forge) uid=net.minecraftforge lv=${ver#*-} ;; neoforge) uid=net.neoforged lv=$ver ;;
    *) echo "RESULT $loader $ver FAIL PRISM is supported on NeoForge and Forge runs only"; exit 1 ;; esac
  inst_name=SG-Smoke-$loader-$ver inst=${PRISM_HOME:-$HOME/.local/share/PrismLauncher}/instances/SG-Smoke-$loader-$ver
  rm -rf "$inst"; mkdir -p "$inst"; run=$inst/minecraft
  printf '{"components": [{"uid": "net.minecraft", "version": "%s", "important": true}, {"uid": "%s", "version": "%s"}], "formatVersion": 1}\n' \
    "$mc" "$uid" "$lv" > "$inst/mmc-pack.json"
  printf '[General]\nConfigVersion=1.3\nInstanceType=OneSix\nname=%s\nOverrideJavaLocation=true\nJavaPath=%s\nAutomaticJava=false\nnotes=SlashGuard smoke/run.sh PRISM=1; safe to delete\n' \
    "$inst_name" "$JAVA_HOME/bin/java" > "$inst/instance.cfg"
fi
rm -rf "$run"; mkdir -p "$run/mods" "$run/resourcepacks/fhg-canary" "$run/resourcepacks/fhg-plain"
cp -R "$root/testpack/assets" "$run/resourcepacks/fhg-canary/"
cp -R "$root/testpack-plain/assets" "$run/resourcepacks/fhg-plain/"
if [ "$fmt" -ge 65 ]; then
  meta="\"min_format\": $fmt, \"max_format\": $fmt"
else
  meta="\"pack_format\": $fmt"
fi
printf '{"pack": {%s, "description": "SlashGuard canary"}}\n' "$meta" > "$run/resourcepacks/fhg-canary/pack.mcmeta"
printf '{"pack": {%s, "description": "SlashGuard plain font"}}\n' "$meta" > "$run/resourcepacks/fhg-plain/pack.mcmeta"
printf 'resourcePacks:["vanilla","file/fhg-plain","file/fhg-canary"]\nonboardAccessibility:false\nnarrator:0\nsoundCategory_master:0.0\n' > "$run/options.txt"

quickplay=
if [ -n "${WORLD:-}" ]; then
  [ "$loader" = fabric ] && { echo "RESULT $loader $ver FAIL WORLD is supported on NeoForge and Forge runs only"; exit 1; }
  mkdir -p "$run/saves" && cp -R "$WORLD" "$run/saves/sgworld" && quickplay=-Pquickplay=sgworld
fi

if [ "$loader" = neoforge ]; then
  # No NeoForge early loading window. On ubuntubox's Xwayland, NeoForge 21.5's window hand-over makes GLFW
  # report an error, Minecraft opens a native message box (Window.bootCrash) and the client waits on it
  # forever; a run without any mod hangs the same way. This changes only the loading screen.
  mkdir -p "$run/config" && printf 'earlyWindowControl = false\n' > "$run/config/fml.toml"
  cp "$jar" "$run/mods/"
  set -- -Ploader=neoforge -Pneoforge="$ver" -Pgamedir="$run" ${quickplay} :neoforge:runClient
elif [ "$loader" = forge ]; then
  # Forge has the same early loading window (fml.toml); off for the same reason as NeoForge
  mkdir -p "$run/config" && printf 'earlyWindowControl = false\n' > "$run/config/fml.toml"
  cp "$jar" "$run/mods/"
  set -- -Pmc="$mc" -Pforge="${ver#*-}" -Pgamedir="$run" ${quickplay} runClient
else
  set -- -Ploader=fabric -Pmc="$ver" -Ploader_version="${FABRIC_LOADER:-0.18.6}" -Pjar="$jar" -Pgamedir="$run" :fabric:prodClient
fi
# Forge runs use the Forge build's wrapper: ForgeGradle 7 needs Gradle 9.3+ (forge/settings.gradle)
# and smoke/forge is its own build (smoke/forge/settings.gradle)
gw=$root/gradlew proj=$root/smoke; [ "$loader" = forge ] && gw=$root/forge/gradlew proj=$root/smoke/forge
if [ -n "${PRISM:-}" ]; then
  [ -z "$quickplay" ] || { echo "RESULT $loader $ver FAIL WORLD is not supported with PRISM"; exit 1; }
  prismlauncher -l "$inst_name" > "$run/gradle.log" 2>&1 &
else
  "$gw" --no-daemon -p "$proj" "$@" > "$run/gradle.log" 2>&1 &
fi
gpid=$!
# Is the client still running? Under Prism the launcher stays open after the game exits, so follow the
# game's own java process (its command line holds the instance path) once it has appeared.
seen=
alive() {
  if [ -n "${PRISM:-}" ]; then
    if pgrep -f "instances/$inst_name/" >/dev/null; then seen=1; return 0; fi
    [ -z "$seen" ] && kill -0 "$gpid" 2>/dev/null
  else
    kill -0 "$gpid" 2>/dev/null
  fi
}

killtree() { for c in $(pgrep -P "$1"); do killtree "$c"; done; kill -9 "$1" 2>/dev/null; }
finish() {
  killtree "$gpid"
  [ -n "${PRISM:-}" ] && pkill -9 -f "instances/$inst_name/"
  result=$1
  if [ -n "${EXPECT_FAIL:-}" ]; then
    case $result in
      FAIL*) if cat "$log" "$run/gradle.log" "$run"/crash-reports/*.txt 2>/dev/null | grep -q -E "$EXPECT_FAIL"; then
               result="EXPECTED-FAIL $(cat "$log" "$run/gradle.log" "$run"/crash-reports/*.txt 2>/dev/null | grep -m1 -o -E "$EXPECT_FAIL.{0,120}")"
             else
               result="FAIL wrong failure (expected /$EXPECT_FAIL/): ${result#FAIL }"
             fi ;;
      *) result="FAIL negative control did not fail: $result" ;;
    esac
  fi
  echo "RESULT $loader $ver $result"; exit 0
}

log=$run/logs/latest.log t=0
while [ $t -lt "$TIMEOUT" ]; do
  sleep 5; t=$((t + 5))
  ls "$run"/crash-reports/*.txt >/dev/null 2>&1 && finish "FAIL crash report: $(grep -m1 -E 'Description|Exception' "$run"/crash-reports/*.txt)"
  alive || finish "FAIL client/gradle exited: $(grep -m1 -E 'Exception|FAILED|Error' "$run/gradle.log" "$log" 2>/dev/null)"
  [ -f "$log" ] || continue
  grep -q -E 'MixinApplyError|InvalidInjectionException|InjectionError|guard not applied|patch not applied' "$log" && finish "FAIL $(grep -m1 -E 'MixinApplyError|InvalidInjectionException|InjectionError|guard not applied|patch not applied' "$log")"
  if grep -q 'font-hinting: applied' "$log" && grep -q 'Sound engine started' "$log"; then
    sleep "$SETTLE"
    ls "$run"/crash-reports/*.txt >/dev/null 2>&1 && finish "FAIL crash after load: $(grep -m1 -E 'Description|Exception' "$run"/crash-reports/*.txt)"
    alive || finish "FAIL exited after load"
    grep -q 'Reloading ResourceManager:.*fhg-canary' "$log" || finish "FAIL canary pack not in the resource reload"
    grep -q 'Reloading ResourceManager:.*fhg-plain' "$log" || finish "FAIL plain pack not in the resource reload"
    # Alert layer: the startup line must log, and the startup reload must be summarised exactly once,
    # naming the canary pack (hinted font: proves attribution, not just the mixin) and not the plain pack
    # (unhinted font: proves there is no false alarm).
    grep -q 'protection active' "$log" || finish "FAIL no 'protection active' line (alert layer)"
    n=$(grep -v '\[CHAT\]' "$log" | grep -c 'Neutralised font hinting')
    [ "$n" -eq 1 ] || finish "FAIL $n per-pack summaries, expected exactly 1"
    summary=$(grep -v '\[CHAT\]' "$log" | grep -m1 -o 'Neutralised font hinting.*')
    case $summary in *'file/fhg-canary [installed by you]'*) ;; *) finish "FAIL summary does not name the canary: $summary" ;; esac
    case $summary in *fhg-plain*) finish "FAIL false alarm, plain pack named: $summary" ;; esac
    if [ -n "$quickplay" ]; then
      # Chat is held until the player is in a world; ChatComponent logs each message as [CHAT]
      while [ $t -lt "$TIMEOUT" ] && ! grep -q '\[CHAT\] \[SlashGuard\]' "$log"; do sleep 5; t=$((t + 5)); done
      chat=$(grep -m1 -o '\[CHAT\] \[SlashGuard\].*' "$log")
      case $chat in *'protection active'*'Neutralised font hinting'*'file/fhg-canary [installed by you]'*) ;;
        *) finish "FAIL in-world chat message missing or wrong: ${chat:-none}" ;; esac
      [ "$(grep -c '\[CHAT\] \[SlashGuard\]' "$log")" -eq 1 ] || finish "FAIL more than one SlashGuard chat message"
      finish "PASS $chat"
    fi
    finish "PASS $(grep -m1 -o '\[SlashGuard\] font-hinting:.*' "$log") | $summary"
  fi
done
finish "FAIL timeout after ${TIMEOUT}s"
