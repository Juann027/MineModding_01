#!/usr/bin/env bash
# Confere o gerador Anomalous em Java (AnomalousPaint, o mesmo codigo do jogo) contra os PNGs que o script do dono
# gerou (pacote "anomalous-beta-complete-local"). Os PNGs de referencia sao da Mojang/Microsoft: ficam so na maquina
# de quem confere, nunca no repositorio nem no jar.
# Uso: bash tools/anomalous/check_paint.sh <pasta do pacote local (a que tem assets/)> [client.jar] [programmer_art.zip]
set -euo pipefail
REPO=$(cd "$(dirname "$0")/../.." && pwd)
LOCAL=${1:?pasta do pacote local}
JAR=${2:-$HOME/.gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar}
PA=${3:-}
if [ -z "$PA" ]; then
  IDX=$(ls "$HOME"/.gradle/caches/neoformruntime/assets/indexes/*.json | head -1)
  H=$(python3 -c "import json,sys;print(json.load(open(sys.argv[1]))['objects']['minecraft/resourcepacks/programmer_art.zip']['hash'])" "$IDX")
  PA="$HOME/.gradle/caches/neoformruntime/assets/objects/${H:0:2}/$H"
fi
OUTDIR=$(mktemp -d)
javac -d "$OUTDIR" "$REPO/src/main/java/com/respectcraft/anomalous/AnomalousPaint.java" "$REPO/tools/anomalous/CheckPaint.java"
java -cp "$OUTDIR" CheckPaint "$REPO/src/main/resources/assets/respectcraft/anomalous/asset-manifest.json" "$JAR" "$PA" "$LOCAL"
