#!/usr/bin/env bash
# Compile main + test sources and run the plain-Java test harness.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p out
find src/main/java src/test/java -name '*.java' > out/sources.txt
javac -d out @out/sources.txt
java -cp out com.aryanmouli.evalharness.EvalHarnessTests
