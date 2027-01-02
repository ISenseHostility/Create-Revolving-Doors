#!/usr/bin/env bash
# Plays with the doors in the real game, without a screen:
#
#     tools/client_test/run.sh <folder> [all|walks|riding|locked|overstress|building|leaving|stutter|sounds|liquids|looks|languages|server|speed] [project]
#
# "all" is the default, and plays in singleplayer. "server" does the walks and rides on a real server, which test_jars.py has to have
# installed before, and uses the finished jar there. "speed" measures frames and ticks next to 50 doors. Give it the
# folder of another version of the project to compare that one, such as build/last-release/1.0.1.
#
# Put other mods in a folder and its name in EXTRA_MODS to play along with those. That works for 1.21.1 and 26.x.
#
# The results and pictures end up in build/client-test/<folder>-<mode>.
set -euo pipefail
folder=${1:?Which folder of versions?}
mode=${2:-all}
tools=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$tools/../.." && pwd)
project=$(cd "${3:-$root}" && pwd)
run="$root/build/client-test/$folder-$mode"
[ "$project" = "$root" ] || run="$run-$(basename "$project")"
[ -d "$root/versions/$folder" ] || { echo "There is no versions/$folder"; exit 2; }
command -v xdotool > /dev/null || apt-get install -y xdotool > /dev/null || { echo "Install xdotool first"; exit 2; }

rm -rf "$run"
mkdir -p "$run/runtime"
chmod 700 "$run/runtime"
cat > "$run/options.txt" <<OPTIONS
pauseOnLostFocus:false
onboardAccessibility:false
skipMultiplayerWarning:true
joinedFirstServer:true
tutorialStep:none
renderDistance:5
simulationDistance:5
enableVsync:false
maxFps:$([ "$mode" = speed ] && echo 260 || echo 30)
guiScale:2
showSubtitles:true
OPTIONS

if [ -n "${EXTRA_MODS:-}" ]; then
    mkdir -p "$run/mods"
    cp "$EXTRA_MODS"/*.jar "$run/mods"
fi

export CLIENT_TEST_DIR="$tools" CLIENT_TEST_RUN_DIR="$run" DOORS_MODE="$mode" CLIENT_TEST_ARGUMENTS="--username Tester --width 1280 --height 720"
export LIBGL_ALWAYS_SOFTWARE=1 SDL_VIDEO_FORCE_EGL=1 XDG_RUNTIME_DIR="$run/runtime" ALSOFT_DRIVERS=null
if [ "$mode" = server ]; then
    port=25650
    export DOORS_SERVER_LOG="$run/server.log" CLIENT_TEST_ARGUMENTS="--username Tester --width 1280 --height 720 --quickPlayMultiplayer 127.0.0.1:$port"
    python3 "$tools/server.py" "$folder" "$port" "$run/server.log" "$run/server-ready" &
    server=$!
    trap 'kill $server 2> /dev/null || true; wait $server 2> /dev/null || true' EXIT
    until [ -e "$run/server-ready" ]; do
        kill -0 $server 2> /dev/null || { echo "FAILED: the server did not start"; exit 1; }
        sleep 1
    done
    # Create Fabric brings this along with its own item. Gradle leaves it out, and then the server refuses the game.
    mkdir -p "$run/mods"
    cp "$run"/server/.fabric/processedMods/porting_lib_gametest-*.jar "$run/mods" 2> /dev/null || true
fi

cd "$project"
timeout 2400 xvfb-run -a -s "-screen 0 1280x720x24" ./gradlew -I "$tools/client_test.gradle" ":$folder:runClientTest" \
    --max-workers=2 > "$run/game.log" 2>&1 || echo "The game stopped with an error. See $run/game.log"
cat "$run/results.txt" 2> /dev/null || true
grep -q '^DONE 0$' "$run/results.txt" 2> /dev/null || { echo "$folder $mode: FAILED"; exit 1; }
echo "$folder $mode: passed"
