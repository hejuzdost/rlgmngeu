#!/usr/bin/env bash
# The server console. Type commands as in the Windows window; leave with Ctrl+B and then D (the server keeps running).
if [ "$(id -un)" = mc ]; then exec tmux attach -t mc; else exec sudo -u mc tmux attach -t mc; fi
