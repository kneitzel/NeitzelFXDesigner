#!/usr/bin/env bash
# Observe the real top-level window through X11 while preserving launcher failures.
set -euo pipefail
"$@" &
host=$!
trap 'kill "$host" 2>/dev/null || true; wait "$host" || true' EXIT
for ((poll=0; poll<120; poll++)); do
    if ! kill -0 "$host" 2>/dev/null; then
        status=0
        wait "$host" || status=$?
        echo "Native host exited before opening its FXML editor (status $status)." >&2
        exit 1
    fi
    if xdotool search --onlyvisible --name '^Neitzel FX Designer — source$' >/dev/null 2>&1; then
        echo 'Native host opened only the source fallback.' >&2
        exit 1
    fi
    if windows=$(xdotool search --onlyvisible --name '^Neitzel FX Designer — Person.fxml \[fixture\]$'); then
        xdotool getwindowname "${windows%%$'\n'*}"
        exit 0
    fi
    sleep .5
done
echo 'Timed out before the native FXML editor appeared.' >&2
exit 1
