#!/bin/sh
# Does FreeType's TrueType bytecode interpreter ever run under SlashGuard's load flags?
#
# Builds the FreeType Minecraft 1.20.5-1.21.11 ship (2.13.2) from upstream source with gcov coverage,
# then runs Probe.java twice over the same fonts: once with Minecraft's load flags, once with SlashGuard's.
# Reports how often each interpreter entry point executed in each run. No exploit input is involved: the
# fonts are the harmless canary and ordinary system fonts. Linux only (gcc, make, python3, curl, JDK 21).
#
#   tools/interpreter-coverage/run.sh [font...]     default fonts: the canary + up to 25 system TrueType fonts
#
# Work dir: $WORK (default ~/fleet-work/ft-coverage), deleted and recreated each run.
set -eu
here=$(cd "$(dirname "$0")" && pwd); root=$(cd "$here/../.." && pwd)
FT=2.13.2
WORK=${WORK:-$HOME/fleet-work/ft-coverage}
rm -rf "$WORK"; mkdir -p "$WORK"; cd "$WORK"

# Source tarball from two independent hosts; they must agree byte for byte.
tarball=freetype-$FT.tar.xz
curl -fsSL -o a.tar.xz "https://download.savannah.gnu.org/releases/freetype/$tarball"
curl -fsSL -o b.tar.xz "https://downloads.sourceforge.net/project/freetype/freetype2/$FT/$tarball"
sa=$(sha256sum a.tar.xz | cut -d' ' -f1); sb=$(sha256sum b.tar.xz | cut -d' ' -f1)
[ "$sa" = "$sb" ] || { echo "tarball mismatch between mirrors: $sa vs $sb"; exit 1; }
echo "freetype-$FT sha256 $sa (two mirrors agree)"
tar xf a.tar.xz; rm b.tar.xz
cd "freetype-$FT"
# Default module set and interpreter settings; only optional external libraries are left out.
./configure --with-zlib=no --with-bzip2=no --with-png=no --with-harfbuzz=no --with-brotli=no \
  CFLAGS="-O0 -g --coverage" LDFLAGS="--coverage" > ../configure.log 2>&1
make -j2 > ../make.log 2>&1
lib=$(pwd)/objs/.libs/libfreetype.so
[ -f "$lib" ] || { echo "build failed, see $WORK/make.log"; exit 1; }

# LWJGL 3.3.3 jars (the version Minecraft 1.20.5-1.21.11 ship) from the Gradle cache
jars=$(find "$HOME/.gradle/caches/modules-2/files-2.1/org.lwjgl" \
  \( -name 'lwjgl-3.3.3.jar' -o -name 'lwjgl-freetype-3.3.3.jar' -o -name 'lwjgl-3.3.3-natives-linux.jar' \) \
  | tr '\n' ':')

if [ $# -eq 0 ]; then
  set -- "$root/common/src/test/resources/hint-canary.ttf"
  for f in $(find /usr/share/fonts -iname '*.ttf' | sort | head -25); do set -- "$@" "$f"; done
fi

report=$here/report.py
probe() {
  mode=$1; shift
  find . -name '*.gcda' -delete
  java -Dorg.lwjgl.freetype.libname="$lib" -cp "$jars" "$here/Probe.java" "$mode" "$@" > "../$mode.log" 2>&1 \
    || { cat "../$mode.log"; exit 1; }
  head -1 "../$mode.log"; tail -1 "../$mode.log"
  # truetype.c is the module's single compilation unit (it includes ttinterp.c, ttobjs.c, ttgload.c);
  # libtool may put the PIC object and its coverage data under objs/.libs
  data=$(find objs -name 'truetype.gcda' | head -1)
  [ -n "$data" ] || { echo "no coverage data written"; exit 1; }
  gcov --json-format --stdout -o "$(dirname "$data")" src/truetype/truetype.c 2>/dev/null > "../$mode.json"
  python3 -I "$report" "../$mode.json" "$mode"
}
echo "fonts: $#"
probe vanilla "$@"
probe guarded "$@"
