#!/usr/bin/env bash
# Etapa 4.18.4: motor de sinergias de reliquias em Java puro (com.respectcraft.relic.synergy).
# Compila SO esse pacote com javac (sem Minecraft/NeoForge), confere que ele nao importa nada do jogo, roda os testes
# de regras (deterministicos + propriedade com semente fixa) e a simulacao sem cliente.
#   bash tools/relic_synergy/run.sh            # padrao (CI)
#   bash tools/relic_synergy/run.sh 99 5000    # semente e rodadas extras dos testes de propriedade
set -euo pipefail
cd "$(dirname "$0")/../.."
PKG=src/main/java/com/respectcraft/relic/synergy
OUT=$(mktemp -d)
trap 'rm -rf -- "$OUT"' EXIT

# Pureza: o pacote nao pode depender do jogo (e o que permite testa-lo aqui e garante que a regra nao le estado do cliente).
set +e
grep -nP '^import (static )?(net\.minecraft|net\.neoforged|com\.mojang|com\.google|com\.respectcraft\.(?!relic\.synergy\.))' "$PKG"/*.java
rc=$?
set -e
if [ "$rc" -eq 0 ]; then
  echo "ERRO: o pacote relic.synergy precisa ficar em Java puro (imports acima)" >&2
  exit 1
elif [ "$rc" -ne 1 ]; then
  echo "ERRO: a verificacao de imports falhou (grep $rc)" >&2
  exit 1
fi

javac -Xlint:all -Werror -d "$OUT" "$PKG"/*.java
java -cp "$OUT" com.respectcraft.relic.synergy.SynergyRulesCheck "${1:-20260412}" "${2:-2000}"
# Simulacao: 100 jogadores x 2000 janelas de 10 ticks, 64 sinergias sinteticas, 4 misturas de troca de equipamento/mundo.
java -cp "$OUT" com.respectcraft.relic.synergy.SynergySimulation 4184 100 2000 64
