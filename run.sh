#!/usr/bin/env bash
# Compile and run the harness. Usage: ./run.sh [Main args...]
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p out
find src/main/java -name '*.java' > out/sources.txt
javac -d out @out/sources.txt
java -cp out com.aryanmouli.evalharness.Main "$@"
