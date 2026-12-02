#!/usr/bin/env bash
# Builds the Java runtime bundled with MyCalendar, with a startup cache of exactly the Java classes it uses.
#   build-runtime.sh <MyCalendar.jar> <output dir> <modules>
# The cache (lib/server/classes.jsa, or bin/server on Windows) is where Java looks by default, so the app
# uses it with no extra settings. If anything goes wrong making it, the runtime still works, just without it.
set -euo pipefail
JAR=$1
OUT=$2
MODULES=$3
WORK=$(mktemp -d)

jlink --add-modules "$MODULES" --strip-debug --no-man-pages --no-header-files --compress=zip-9 --output "$OUT"

JAVA="$OUT/bin/java"
[ -f "$JAVA.exe" ] && JAVA="$JAVA.exe"
JVM_LIB=$(find "$OUT" \( -name 'libjvm.so' -o -name 'libjvm.dylib' -o -name 'jvm.dll' \) | head -n 1)
CACHE="$(dirname "$JVM_LIB")/classes.jsa"

# Training run: opens each screen once (throwaway home folder, no network) and records every class loaded
RUN=()
if [ "$(uname -s)" = Linux ] && [ -z "${DISPLAY:-}" ]; then RUN=(xvfb-run -a); fi
if ${RUN[@]+"${RUN[@]}"} "$JAVA" -Dmycalendar.training=true -Duser.home="$WORK/home" -Djava.util.prefs.userRoot="$WORK/prefs" \
        -XX:DumpLoadedClassList="$WORK/classes.lst" -cp "$JAR" Calendar.Main; then
    # MyCalendar's own classes stay out: they're tiny, and leaving them out lets the cache work wherever the app is installed
    grep -v -e '^#' -e 'Calendar/' "$WORK/classes.lst" > "$WORK/jdk-classes.lst"
    echo "Startup cache: $(wc -l < "$WORK/jdk-classes.lst") classes"
    "$JAVA" -Xshare:dump -XX:SharedClassListFile="$WORK/jdk-classes.lst" -XX:SharedArchiveFile="$CACHE" -Xlog:cds=warning
else
    echo "::warning::Training run failed, so this build has no startup cache (the app works, but opens slower)"
fi

# The app has its own launcher, so the runtime's command-line tools aren't needed (on Windows, bin also holds DLLs)
find "$OUT/bin" -maxdepth 1 -type f \( -name '*.exe' -o ! -name '*.*' \) -delete
rm -rf "$WORK"
ls -la "$(dirname "$JVM_LIB")"
