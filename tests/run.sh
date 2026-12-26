#!/bin/bash
# Compiles the plain Java part and runs its tests: tests/run.sh OUT [list of Markdown files]
set -e; here=$(cd "$(dirname "$0")/.." && pwd); out=$1; mkdir -p "$out/classes"; cp=$(ls "$here"/libs/*.jar | tr '\n' ':')
javac -encoding UTF-8 -Xlint:-options -cp "$cp" -d "$out/classes" $(ls "$here"/src/io/github/mkarpowi/mdink/*.java | grep -v -e Main.java -e Voice.java) "$here"/tests/*.java
cd "$out"; shift; java -cp "$cp:$out/classes" io.github.mkarpowi.mdink.CoreTest && java -cp "$cp:$out/classes" io.github.mkarpowi.mdink.ReviewTest && java -cp "$cp:$out/classes" io.github.mkarpowi.mdink.TextTest "$@" && java -cp "$cp:$out/classes" io.github.mkarpowi.mdink.FilesTest && java -cp "$cp:$out/classes" io.github.mkarpowi.mdink.AgainTest && java -Dmdink="$here" -cp "$cp:$out/classes" io.github.mkarpowi.mdink.TalkTest && java -cp "$cp:$out/classes" io.github.mkarpowi.mdink.GptTest
