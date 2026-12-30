#!/bin/sh
# Compile csvjson and package it as csvjson.jar (tests included in out/).
set -eu
cd "$(dirname "$0")"
rm -rf out
mkdir -p out
find src -name '*.java' > out/sources.txt
javac -d out @out/sources.txt
printf 'Main-Class: csvjson.Main\n' > out/manifest.mf
jar cfm csvjson.jar out/manifest.mf -C out csvjson
echo "Built csvjson.jar"
