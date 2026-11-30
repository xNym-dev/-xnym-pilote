#!/bin/sh
# Compile le cœur du mod (sans Minecraft) et lance les tests de simulation.
set -e
cd "$(dirname "$0")/../.."
rm -rf build/simulation
mkdir -p build/simulation
javac -encoding UTF-8 -d build/simulation src/main/java/fr/xnym/pilote/core/*.java outils/simulation/Simulation.java
java -cp build/simulation Simulation
