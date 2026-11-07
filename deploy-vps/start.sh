#!/usr/bin/env bash
# Starts the server and keeps it going: after /restart (restart.flag from the admin menu) and after a crash
# it starts again by itself; a normal "stop" ends it. Runs inside tmux, started by the rlgmng service.
cd "$(dirname "$0")"
while true; do
    # pending updates in update/ (Paper, plugins) replace the old jars before each start
    ./apply-updates.sh
    java -Xms5G -Xmx5G -XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 -XX:+UnlockExperimentalVMOptions \
        -XX:+DisableExplicitGC -XX:+AlwaysPreTouch -XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1HeapRegionSize=8M \
        -XX:G1ReservePercent=20 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4 -XX:InitiatingHeapOccupancyPercent=15 \
        -XX:G1MixedGCLiveThresholdPercent=90 -XX:SurvivorRatio=32 -XX:+PerfDisableSharedMem -XX:MaxTenuringThreshold=1 \
        -jar paper.jar --nogui
    code=$?
    if [ -f restart.flag ]; then
        rm -f restart.flag
        echo "== restarting"
    elif [ "$code" -ne 0 ]; then
        echo "== the server crashed (exit $code), starting again in 10 seconds (Ctrl+C to cancel)"
        sleep 10
    else
        break
    fi
done
