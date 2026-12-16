#!/usr/bin/env bash
# Stage 4.19: pure-Java unlock rules (com.respectcraft.unlock.rules).
# Compiles ONLY that package with javac (no Minecraft/NeoForge), checks that it imports nothing from the game, and runs
# the rules check (deterministic cases + property test with a fixed seed).
#   bash tools/unlock/run.sh            # default (CI)
#   bash tools/unlock/run.sh 99 5000    # seed and rounds of the property test
set -euo pipefail
cd "$(dirname "$0")/../.."
PKG=src/main/java/com/respectcraft/unlock/rules
OUT=$(mktemp -d)
trap 'rm -rf -- "$OUT"' EXIT

# Purity: the package must not depend on the game (so it can be tested here and the rules never read client state).
set +e
grep -nP '^import (static )?(net\.minecraft|net\.neoforged|com\.mojang|com\.google|com\.respectcraft\.(?!unlock\.rules\.))' "$PKG"/*.java
rc=$?
set -e
if [ "$rc" -eq 0 ]; then
  echo "ERROR: the unlock.rules package must stay pure Java (imports above)" >&2
  exit 1
elif [ "$rc" -ne 1 ]; then
  echo "ERROR: the import check failed (grep $rc)" >&2
  exit 1
fi

javac -Xlint:all -Werror -d "$OUT" "$PKG"/*.java
java -cp "$OUT" com.respectcraft.unlock.rules.UnlockRulesCheck "${1:-20261216}" "${2:-2000}"
