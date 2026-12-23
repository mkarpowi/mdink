#!/bin/bash
# The page in a stand-in browser with the real core: tests/page.sh OUT TEST.js [folder with notes] [width height] (after run.sh has compiled into OUT)
here=$(cd "$(dirname "$0")/.." && pwd); cp=$(ls "$here"/libs/*.jar | tr '\n' ':'); notes=${3:-$(mktemp -d)}
timeout ${LIMIT:-50} java -Xmx256m -Dmdink="$here" -XX:TieredStopAtLevel=1 -cp "$cp:$1/classes" io.github.mkarpowi.mdink.PageTest "$2" "$notes" ${4:-1200} ${5:-800} ${6:-0}
