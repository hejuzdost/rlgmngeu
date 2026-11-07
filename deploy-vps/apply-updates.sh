#!/usr/bin/env bash
# Pending updates, applied by start.sh right before the server starts (Linux version of apply-updates.ps1).
#   update/paper-*.jar      -> replaces paper.jar
#   update/plugins/*.jar    -> replaces plugins/<same name>-<old version>.jar
# The replaced files go to update/old/<date>/ so they can be put back.
# (RedlineCore itself goes to plugins/update/, which the server swaps in on its own.)
cd "$(dirname "$0")"
[ -d update ] || exit 0
old="update/old/$(date +%Y-%m-%d_%H-%M)"
shopt -s nullglob

papers=(update/paper-*.jar)
if [ ${#papers[@]} -gt 0 ]; then
    paper=$(printf '%s\n' "${papers[@]}" | sort | tail -n 1)
    mkdir -p "$old"
    [ -f paper.jar ] && mv -f paper.jar "$old/paper.jar"
    mv -f "$paper" paper.jar
    echo "Update: paper.jar <- $(basename "$paper")"
fi

for jar in update/plugins/*.jar; do
    # "ViaVersion-5.12.2.jar" -> "ViaVersion": the old "ViaVersion-<version>.jar" goes
    name=$(basename "$jar" .jar)
    base=${name%%-[0-9]*}
    mkdir -p "$old"
    for prev in plugins/*.jar; do
        p=$(basename "$prev" .jar)
        [ "${p%%-[0-9]*}" = "$base" ] && mv -f "$prev" "$old/"
    done
    mv -f "$jar" plugins/
    echo "Update: plugins/$(basename "$jar")"
done
exit 0
