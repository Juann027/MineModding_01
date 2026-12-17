#!/usr/bin/env bash
# Teste de fumaça do servidor dedicado: sobe o servidor, confirma carregamento sem classes de cliente,
# invoca zumbis vanilla e consulta os catálogos e o autoteste das regras.
set -uo pipefail
export LC_ALL=C.UTF-8

mkdir -p run smoke
echo "eula=true" > run/eula.txt
# Mundo proprio e novo a cada execucao (run/smoke_worlds/<data>): nunca reaproveita nem apaga o mundo de
# desenvolvimento run/world nem execucoes anteriores. O server.properties anterior fica em smoke/server.properties.before.
WORLD="smoke_worlds/$(date +%Y%m%d-%H%M%S)-$$"
rm -f smoke/server.properties.before
[ -f run/server.properties ] && cp run/server.properties smoke/server.properties.before
# Etapa 4.18.4 (revisao de QA): as fixtures dev_only de sinergia vem DESLIGADAS por padrao (dev_fixtures = false). O
# smoke liga explicitamente na config do servidor quando as fixtures existem no repositorio, e devolve a config anterior
# ao sair. Sem as fixtures (o Juan pode remove-las), as conferencias delas sao puladas e o probe precisa dizer "skipped".
SYN_FIX=0; [ -d src/main/resources/data/respectcraft/relic_synergy/dev ] && SYN_FIX=1
SYN_RELICS=0; [ -d src/main/resources/data/respectcraft/relics/dev/synergy ] && SYN_RELICS=1
RELIC_CFG=run/config/respectcraft-relics-server.toml
RELIC_CFG_SET=0
rm -f smoke/relics-server.toml.before
# Stage 4.19: the dev_only unlock fixtures (unlockable/dev) are OFF by default too; the smoke turns them on the same way
# and restores the previous config on exit. Without the fixture folder the probe must say "skipped".
UNLOCK_FIX=0; [ -d src/main/resources/data/respectcraft/unlockable/dev ] && UNLOCK_FIX=1
UNLOCK_CFG=run/config/respectcraft-unlocks-server.toml
UNLOCK_CFG_SET=0
rm -f smoke/unlocks-server.toml.before
# Ao sair, devolve o server.properties e a config de reliquias anteriores (o servidor de desenvolvimento volta ao normal).
restore() {
  [ -f smoke/server.properties.before ] && cp smoke/server.properties.before run/server.properties
  if [ "$RELIC_CFG_SET" = 1 ]; then
    if [ -f smoke/relics-server.toml.before ]; then cp smoke/relics-server.toml.before "$RELIC_CFG"; else rm -f "$RELIC_CFG"; fi
  fi
  if [ "$UNLOCK_CFG_SET" = 1 ]; then
    if [ -f smoke/unlocks-server.toml.before ]; then cp smoke/unlocks-server.toml.before "$UNLOCK_CFG"; else rm -f "$UNLOCK_CFG"; fi
  fi
  return 0
}
trap restore EXIT
if [ "$SYN_FIX" = 1 ]; then
  mkdir -p run/config
  RELIC_CFG_SET=1
  if [ -f "$RELIC_CFG" ]; then
    cp "$RELIC_CFG" smoke/relics-server.toml.before
    if grep -qE '^[[:space:]]*dev_fixtures[[:space:]]*=' "$RELIC_CFG"; then
      sed -i -E 's/^([[:space:]]*dev_fixtures[[:space:]]*=[[:space:]]*).*/\1true/' "$RELIC_CFG"
    elif grep -qE '^[[:space:]]*\[synergy\]' "$RELIC_CFG"; then
      sed -i -E 's/^([[:space:]]*\[synergy\].*)$/\1\n\tdev_fixtures = true/' "$RELIC_CFG"
    else
      printf '\n[synergy]\n\tdev_fixtures = true\n' >> "$RELIC_CFG"
    fi
  else
    printf '[synergy]\n\tdev_fixtures = true\n' > "$RELIC_CFG"
  fi
  echo "Fixtures de sinergia ligadas para o smoke em $RELIC_CFG"
fi
if [ "$UNLOCK_FIX" = 1 ]; then
  mkdir -p run/config
  UNLOCK_CFG_SET=1
  if [ -f "$UNLOCK_CFG" ]; then
    cp "$UNLOCK_CFG" smoke/unlocks-server.toml.before
    if grep -qE '^[[:space:]]*dev_fixtures[[:space:]]*=' "$UNLOCK_CFG"; then
      sed -i -E 's/^([[:space:]]*dev_fixtures[[:space:]]*=[[:space:]]*).*/\1true/' "$UNLOCK_CFG"
    elif grep -qE '^[[:space:]]*\[unlocks\]' "$UNLOCK_CFG"; then
      sed -i -E 's/^([[:space:]]*\[unlocks\].*)$/\1\n\tdev_fixtures = true/' "$UNLOCK_CFG"
    else
      printf '\n[unlocks]\n\tdev_fixtures = true\n' >> "$UNLOCK_CFG"
    fi
  else
    printf '[unlocks]\n\tdev_fixtures = true\n' > "$UNLOCK_CFG"
  fi
  echo "Unlock fixtures enabled for the smoke test in $UNLOCK_CFG"
fi
mkdir -p run/smoke_worlds
[ -e "run/$WORLD" ] && { echo "::error::mundo do smoke ja existe: run/$WORLD"; exit 1; }
echo "Mundo do teste de fumaca: run/$WORLD"
cat > run/server.properties <<PROPS
level-name=$WORLD
online-mode=false
level-type=minecraft\:flat
generate-structures=false
spawn-protection=0
PROPS

FAILED=0
fail() { echo "::error::$1"; FAILED=1; }

log=smoke/first.log; fifo=smoke/first.fifo
rm -f "$fifo"; mkfifo "$fifo"
./gradlew runServer --no-daemon --no-configuration-cache --console=plain < "$fifo" > "$log" 2>&1 &
pid=$!
exec 3>"$fifo"
ready=0
for _ in $(seq 1 900); do
  if grep -q 'Done (' "$log"; then ready=1; break; fi
  if ! kill -0 "$pid" 2>/dev/null; then break; fi
  sleep 1
done
if [ "$ready" != 1 ]; then
  fail "servidor não ficou pronto"
  exec 3>&-; kill "$pid" 2>/dev/null; wait "$pid"
else
  # O ultimo comando usa a raiz antiga de proposito: ela nao pode existir mais (Etapa 4.7.1).
  # Etapa 4.8: dois zumbis vanilla marcados (noite, para nao queimarem); uma finalizacao mob x mob precisa ser recusada
  # (sem jogador nao ha sessao). O Leao do Fim saiu do mod: o teste usa so mobs vanilla.
  # Etapa 4.9: Inverted Realm (dimensao em dados: gera a chegada e uma amostra 5x5) e as agua-vivas.
  # Etapa 4.10: /calamidade status confirma o Calamidade_Awakening carregado e nenhum efeito preso no servidor.
  # Etapa 4.10.1: classificacao de chefes e regra das finalizacoes (comuns nunca executam chefes) no servidor, e o
  # Wither continua morrendo por dano comum de combate (golpe de um golem; morto-vivo nao fere o Wither no vanilla),
  # anunciado como derrota NORMAL.
  for cmd in "time set midnight" "summon minecraft:zombie 0 -60 0" "summon minecraft:zombie 0 -60 0 {Tags:[\"rc_a\"],PersistenceRequired:1b}" "summon minecraft:zombie 2 -60 0 {Tags:[\"rc_b\"],PersistenceRequired:1b}" "respectcraft admin finisher @e[tag=rc_a,limit=1] @e[tag=rc_b,limit=1]" "summon minecraft:wither 8 -58 8 {Tags:[\"rc_w\"],NoAI:1b,PersistenceRequired:1b,CustomName:'\"SmokeWither\"'}" "summon minecraft:ender_dragon 20 -40 20 {Tags:[\"rc_d\"],NoAI:1b}" "respectcraft finishers @e[tag=rc_a,limit=1]" "respectcraft finishers @e[tag=rc_w,limit=1]" "respectcraft finishers @e[tag=rc_d,limit=1]" "summon minecraft:iron_golem 4 -60 8 {Tags:[\"rc_g\"],NoAI:1b,PersistenceRequired:1b}" "damage @e[tag=rc_w,limit=1] 2000 minecraft:mob_attack by @e[tag=rc_g,limit=1]" "kill @e[tag=rc_d]" "respectcraft anim list" "respectcraft selftest" "respectcraft skills list" "respectcraft scaling registry" "respectcraft finishers" "respectcraft element list" "respectcraft element odds" "respectcraft realm check 2" "respectcraft warp check" "respectcraft warp anomalous" "respectcraft warp survey 8192 1" "respectcraft warp survey 8192 42" "respectcraft warp survey 8192 20111118" "respectcraft warp census 4096 1" "respectcraft quest list" "respectcraft notice styles" "respectcraft notice cinematic secret_discovered 0.5" "respectcraft notice kinds" "respectcraft notice test boss_spawn" "respectcraft bounty list" "summon respectcraft:agua_viva_filhote 6 -55 6" "summon respectcraft:agua_viva 12 -50 12" "kill @e[type=respectcraft:agua_viva_filhote]" "summon respectcraft:dev_rig_mannequin_a -4 -60 4 {Tags:[\"rc_ma\"]}" "summon respectcraft:dev_rig_mannequin_b -6 -60 4 {Tags:[\"rc_mb\"]}" "respectcraft rig list" "respectcraft rig inspect @e[tag=rc_mb,limit=1]" "respectcraft rig inspect @e[tag=rc_a,limit=1]" "respectcraft rig clips @e[tag=rc_ma,limit=1]" "respectcraft rig clips @e[tag=rc_mb,limit=1]" "respectcraft rig clips @e[tag=rc_a,limit=1]" "respectcraft rig part @e[tag=rc_mb,limit=1] shell hide" "respectcraft rig part @e[tag=rc_mb,limit=1] reset" "respectcraft rig part @e[tag=rc_ma,limit=1] shell_missing hide" "respectcraft rig check @e[tag=rc_a,limit=1] @e[tag=rc_mb,limit=1]" "kill @e[tag=rc_ma]" "kill @e[tag=rc_mb]" "summon respectcraft:strawberry -8 -60 4 {Tags:[\"rc_s\"]}" "respectcraft rig inspect @e[tag=rc_s,limit=1]" "respectcraft rig clips @e[tag=rc_s,limit=1]" "respectcraft rig part @e[tag=rc_s,limit=1] face_normal hide" "respectcraft rig part @e[tag=rc_s,limit=1] reset" "respectcraft finishers @e[tag=rc_s,limit=1]" "respectcraft fruit music @e[tag=rc_s,limit=1] false" "respectcraft fruit music @e[tag=rc_s,limit=1] true" "kill @e[tag=rc_s]" "respectcraft fruit spawns" "respectcraft relic list" "respectcraft relic validate" "respectcraft relic report respectcraft:dev/resonance_prism 2000" "respectcraft relic report respectcraft:dev/kinetic_aegis 2000" "respectcraft relic report respectcraft:dev/stride_band 2000" "respectcraft relic variants respectcraft:dev/stride_band 3" "respectcraft relic packs" "respectcraft relic assets" "respectcraft relic report respectcraft:experimental/clockwork_ventricle 2000" "respectcraft relic thresholds respectcraft:dev/mastery/prism_path" "respectcraft relic thresholds respectcraft:dev/mastery/dawn_lantern" "respectcraft relic report respectcraft:dev/mastery/ember_focus 2000" "respectcraft forge check" "respectcraft forge recipes" "setblock ~ 302 ~ respectcraft:arcane_forge[half=lower,facing=south]" "setblock ~ 303 ~ respectcraft:arcane_forge[half=upper,facing=south]" "respectcraft forge anim ~ 302 ~ resonating" "setblock ~ 302 ~ minecraft:air" "respectcraft rifter check" "respectcraft rifter codes" "respectcraft rifter resolve vrtx 7q2m" "respectcraft rifter resolve ab#d" "respectcraft rifter verify" "respectcraft rifter resonance catalog" "respectcraft rifter resonance preview 42 minecraft:sand*8 minecraft:ice*8" "respectcraft rifter resonance probe 42 minecraft:prismarine*32" "respectcraft rifter resonance probe 42 minecraft:ender_pearl*16 minecraft:amethyst_shard*16" "respectcraft rifter resonance probe 42 minecraft:stone*64 minecraft:obsidian*8" "respectcraft rifter resonance profiles" "respectcraft rifter resonance survey 64 minecraft:stone*64 minecraft:obsidian*8" "respectcraft rifter regions" "respectcraft rifter regions list" "setblock ~ 300 ~ respectcraft:dimension_rifter[half=lower,facing=north]" "setblock ~ 301 ~ respectcraft:dimension_rifter[half=upper,facing=north]" "respectcraft rifter anim ~ 301 ~ rift_opening" "setblock ~ 300 ~ minecraft:air" "calamidade status" "tupini selftest"; do
    echo "$cmd" >&3; sleep 5
  done
  # Etapa 4.18.4: sinergias e recompensas de reliquia por dados, em lote proprio (a lista acima fica intacta). O probe
  # equipa as fixtures synergy_dev num jogador falso, confere modificadores reais, desequipa, recarrega e limpa.
  for cmd in "respectcraft relic synergy list" "respectcraft relic synergy validate" "respectcraft relic synergy rules 300" "respectcraft relic synergy sim 4184 50 200" "respectcraft relic synergy probe" "respectcraft relic reward list"; do
    echo "$cmd" >&3; sleep 5
  done
  # Roadmap item 4 (Finisher Selection & Loadout), before the unlock batch so its "stats" lines stay equal: fake players
  # check the codec, preset editing, the unlock gate, Preset picks, Manual offers/answers/expiry and the invite binding.
  echo "respectcraft loadout probe" >&3; sleep 5
  # Stage 4.19: Unlock & Progression Framework, in its own batch. The probe uses fake players and the dev fixtures
  # (quest reward, boss marks, chained unlock, admin grant/revoke, isolation, death copy, codec, sync counts). The two
  # "stats" lines (5 s apart, nothing happening) must match: no sync is sent by itself. "probe save" writes a fake
  # player's data to the world folder; the second server start below reads it back ("probe verify").
  for cmd in "respectcraft unlock list" "respectcraft unlock validate" "respectcraft unlock rules 300" "respectcraft unlock probe" "respectcraft unlock stats" "respectcraft unlock stats" "respectcraft unlock probe save"; do
    echo "$cmd" >&3; sleep 5
  done
  echo "stop" >&3
  exec 3>&-
  for _ in $(seq 1 180); do kill -0 "$pid" 2>/dev/null || break; sleep 1; done
  kill "$pid" 2>/dev/null; wait "$pid"
fi

# Stage 4.19: restart persistence. Same world, second start: reads back the fake player data that "probe save" wrote.
log2=smoke/second.log; fifo2=smoke/second.fifo
if [ "$UNLOCK_FIX" = 1 ] && [ "$ready" = 1 ]; then
  rm -f "$fifo2"; mkfifo "$fifo2"
  ./gradlew runServer --no-daemon --no-configuration-cache --console=plain < "$fifo2" > "$log2" 2>&1 &
  pid2=$!
  exec 4>"$fifo2"
  ready2=0
  for _ in $(seq 1 900); do
    if grep -q 'Done (' "$log2"; then ready2=1; break; fi
    if ! kill -0 "$pid2" 2>/dev/null; then break; fi
    sleep 1
  done
  if [ "$ready2" = 1 ]; then
    for cmd in "respectcraft unlock probe verify" "respectcraft unlock stats"; do
      echo "$cmd" >&4; sleep 5
    done
    echo "stop" >&4
  else
    fail "servidor não ficou pronto na segunda partida (persistência dos desbloqueios)"
  fi
  exec 4>&-
  for _ in $(seq 1 180); do kill -0 "$pid2" 2>/dev/null || break; sleep 1; done
  kill "$pid2" 2>/dev/null; wait "$pid2"
fi

grep -v DEBUG "$log" | grep -E 'respectcraft|RespectCraft|Inverted Realm|Exception|Error|Summon|summon|Unknown|entity' | head -60
grep -q 'Summoned new Zombie' "$log" || fail "zumbi vanilla não foi invocado no servidor dedicado"

# Animation Manager carregado no servidor dedicado (catalogo e comando), sem classes de cliente.
grep -q 'Player animations: respectcraft:idle, respectcraft:wave' "$log" || fail "catálogo de animações de jogador não respondeu no servidor"
# Etapa 3: autoteste das regras (roleta, necessidades, habilidades, camera, Codecs) e catalogos.
grep -q 'RespectCraft self-test: OK' "$log" || { grep 'Self-test failed' "$log"; fail "autoteste das regras falhou"; }
grep -q 'Skills (20)' "$log" || fail "catálogo de habilidades não respondeu"
grep -q 'respectcraft:element/fire/heat_resistance' "$log" || fail "habilidades elementais de Fire fora do catálogo"
# Etapa 4.16.2: Attribute Scaling Framework (exemplos experimentais de Fire) e limpeza do legado.
grep -qE 'Scaling owners \([0-9]+\):' "$log" || fail "registro de escalas por atributo não respondeu"
# Etapa 4.18.1: relíquias no dono RELIC (stat com dois atributos, limites declarados) ao lado dos três donos de Fire.
[ "$(grep -cE '^(active|passive|finisher):respectcraft:' "$log")" -ge 3 ] || fail "donos de escala de Fire ausentes"
grep -q 'relic:respectcraft:dev/mastery/ember_focus: dev/mastery/ember_focus/surge_damage/relative=0%(max 60%)\[forca\]' "$log" \
  || fail "escala canônica da relíquia ember_focus fora do registro RELIC"
grep -q 'relic:respectcraft:dev/kinetic_aegis: dev/kinetic_aegis/mitigation/relative=0%' "$log" || fail "escala antiga da kinetic_aegis fora do registro RELIC"
grep -q 'active:respectcraft:flame_burst: damage=6(max 12)\[forca+inteligencia\] max_targets=3(max 5)\[carisma\]' "$log" \
  || fail "escala de Flame Burst (dano com dois atributos, alvos por Carisma) fora do esperado"
grep -q 'passive:respectcraft:ember_ward: damage_reduction=10%(max 25%)\[carisma\]' "$log" || fail "escala de Ember Ward fora do esperado"
grep -q 'finisher:respectcraft:inferno_verdict:' "$log" || fail "escala de Inferno Verdict não registrada"
if grep -q 'respectcraft:malandragem/labia' "$log"; then fail "Lábia ainda está no catálogo de habilidades"; fi
grep -q 'Finishers: respectcraft:takedown, respectcraft:rasteira, respectcraft:combo' "$log" || fail "catálogo de finalizações não respondeu"
grep -q 'RespectCraft active skill FX registered on Calamidade_Awakening' "$log" || fail "efeitos de habilidades ativas não registrados no Calamidade"
# Etapa 4.14 (Core Rebirth): os 18 Elements no registro e as chances de raridade carregadas da config do servidor
# (padrão aprovado; MYTHIC = a antiga raridade mais alta, mesma chance).
grep -q 'Elements (18):' "$log" || fail "registro de Elements não respondeu"
grep -q 'mythic: respectcraft:void, respectcraft:time' "$log" || fail "Elements MYTHIC fora do catálogo"
grep -q 'mythic = 0.5% (elements: 2)' "$log" || fail "chances dos Elements não responderam"
# Quest Engine (definicoes dos datapacks, nenhuma recusada) e estilos da Notification HUD V2.
grep -q 'RespectCraft quests: 4 loaded, 0 invalid' "$log" || fail "missoes do datapack nao carregaram"
grep -q 'Quests (4 loaded, 0 invalid)' "$log" || fail "/respectcraft quest list nao respondeu"
grep -q 'Notice styles: system_info' "$log" || fail "estilos de aviso nao responderam"
grep -q 'Cinematic notice secret_discovered (500 ms) sent to 0 players' "$log" || fail "janela cinematografica de teste nao respondeu"
# Etapa 4.7.1: mod id, config e comandos so com o nome RespectCraft.
[ -f run/config/respectcraft-element-server.toml ] || fail "config respectcraft-element-server.toml não foi gerada"
# Etapa 4.14: reliquias (definicoes de dados, tipos de habilidade, relatorio de RNG com semente fixa, config).
[ -f run/config/respectcraft-relics-server.toml ] || fail "config respectcraft-relics-server.toml não foi gerada"
# sem o pacote synergy_dev (4 reliquias de fixture), o catalogo tem 31 definicoes em 2 pacotes
RELICS=35; PACKS=3
[ "$SYN_RELICS" = 1 ] || RELICS=31
[ -f src/main/resources/data/respectcraft/relics/packs/synergy_dev.json ] || PACKS=2
grep -q "Relics: $RELICS definitions loaded, $PACKS packs" "$log" || fail "definições de relíquia não carregaram"
grep -q "Relics ($RELICS): respectcraft:dev/resonance_prism \[epic, power\], respectcraft:dev/kinetic_aegis" "$log" \
  || fail "/respectcraft relic list não respondeu"
grep -q "Relic definitions: OK ($RELICS)" "$log" || fail "/respectcraft relic validate encontrou problemas (esperado: 3 de dev + 4 materiais de dev + 20 do pacote experimental + 4 do pacote mastery_dev + 4 do pacote synergy_dev)"
grep -q 'respectcraft:experimental — Experimental Relic Collection: enabled, 20/20 loaded' "$log" || fail "pacote experimental de reliquias não carregou inteiro"
grep -q 'Relic assets: OK' "$log" || fail "/respectcraft relic assets encontrou arquivos faltando"
# Etapa 4.18.1: Relic Mastery (pacote mastery_dev: curva em tabela, caminhos em dois tiers, estagios visuais).
grep -q 'respectcraft:mastery_dev — Relic Mastery Fixtures: enabled, 4/4 loaded' "$log" || fail "pacote mastery_dev de reliquias não carregou inteiro"
grep -q 'respectcraft:dev/mastery/prism_path max level 10, curve table' "$log" || fail "/respectcraft relic thresholds não respondeu"
# Etapa 4.18.4: Relic Synergies (motor puro + leitor JSON + probe com jogador falso) e regras de recompensa por dados.
# Motor puro (regras e simulacao) roda sempre; o que depende das fixtures dev_only so quando elas existem (ligadas acima).
grep -qE 'Relic synergy rules: OK \([0-9]+ checks\)' "$log" || { grep 'Relic synergy rule failed' "$log" | head; fail "regras do motor de sinergias falharam no servidor"; }
grep -qE 'Relic synergy simulation: seed=4184 players=50 steps=200 .* failures=0' "$log" || { grep 'Relic synergy simulation' "$log" | head; fail "simulacao de sinergias falhou no servidor"; }
grep -qE 'Relic synergies: [0-9]+ loaded \([0-9]+ dev_only\), 0 refused' "$log" || { grep 'relic synergy refused' "$log"; fail "/respectcraft relic synergy list não respondeu ou recusou definições"; }
if [ "$SYN_FIX" = 1 ]; then
  grep -q 'respectcraft:synergy_dev — Relic Synergy Fixtures: enabled, 4/4 loaded' "$log" || fail "pacote synergy_dev de reliquias não carregou inteiro"
  grep -q 'RespectCraft relic synergies: 9 loaded (9 dev_only), 0 refused' "$log" || { grep 'relic synergy refused' "$log"; fail "sinergias de reliquia não carregaram (dev_fixtures ligado pelo smoke?)"; }
  grep -q 'RespectCraft relic rewards: 2 loaded, 0 refused' "$log" || { grep 'relic reward refused' "$log"; fail "regras de recompensa de reliquia não carregaram"; }
  grep -q 'Relic synergies: 9 loaded (9 dev_only), 0 refused' "$log" || fail "/respectcraft relic synergy list não respondeu"
  grep -q 'Relic synergies: OK (9)' "$log" || fail "/respectcraft relic synergy validate encontrou problemas"
  grep -q 'Relic rewards: OK (2)' "$log" || fail "/respectcraft relic synergy validate não conferiu as recompensas"
  grep -qE 'Relic synergy probe: OK \([0-9]+ checks\)' "$log" || { grep 'Relic synergy probe' "$log" | head -20; fail "probe de sinergias (equipar, handlers de tick/login/respawn, desequipar, recarregar) falhou"; }
  grep -q 'Relic rewards: 2 loaded, 0 refused' "$log" || fail "/respectcraft relic reward list não respondeu"
else
  echo "Fixtures de sinergia ausentes no repositorio: conferencias das fixtures puladas"
  grep -q 'Relic synergy probe: skipped' "$log" || fail "probe de sinergias deveria ser pulado sem as fixtures"
fi
grep -q 'XP to reach: 2=40, 3=100, 4=190, 5=310, 6=470, 7=670, 8=920, 9=1220, 10=1580' "$log" || fail "curva em tabela da prism_path fora do esperado"
grep -q 'path edge_mastery tier 2 from level 6' "$log" || fail "caminho de segundo tier da prism_path ausente"
grep -q 'visual radiant at level 6' "$log" || fail "estágio visual da dawn_lantern ausente"
grep -q 'Relic RNG report respectcraft:dev/mastery/ember_focus: 2000 samples, seed 1234, all rolls within bounds: yes' "$log" || fail "relatório de RNG da ember_focus fora dos limites"
[ -f run/config/respectcraft-relics-startup.toml ] || fail "config respectcraft-relics-startup.toml não foi gerada"
for id in resonance_prism kinetic_aegis stride_band; do
  grep -q "Relic RNG report respectcraft:dev/$id: 2000 samples, seed 1234, all rolls within bounds: yes" "$log" \
    || fail "relatório de RNG de $id fora dos limites"
done
[ "$(grep -c ' cosmetic seed ' "$log")" -ge 3 ] || fail "/respectcraft relic variants não respondeu"
if ls run/config run/$WORLD/serverconfig 2>/dev/null | grep -i tupini; then fail "config com o prefixo antigo foi gerada"; fi
grep -q 'Unknown or incomplete command' "$log" || fail "a raiz de comando antiga /tupini ainda responde"
# Etapa 4.8: Rimulib 1.3.0 carregado no servidor dedicado e conectado pela API comum.
grep -q 'RespectCraft connected to Rimulib 1\.3\.' "$log" || fail "Rimulib não foi carregado/conectado no servidor dedicado"
# Etapa 4.8: finalizacao sem jogador recusada antes de comecar (nenhum mob fica preso numa sessao).
grep -q 'has no player participant' "$log" || fail "finalização mob x mob não foi recusada"
grep -q 'Could not start' "$log" || fail "comando de finalização mob x mob não respondeu com recusa"
# Etapa 4.10.1: zumbi = mob comum (todas as finalizacoes podem executa-lo); Wither e Dragao do Fim = chefes (c:bosses):
# toda finalizacao do catalogo e recusada contra eles. O Wither morre por dano comum (golpe de mob), sem imunidade.
grep -q 'Finisher eligibility for minecraft:zombie (MOB)' "$log" || fail "elegibilidade contra zumbi não respondeu"
grep -q 'Finisher eligibility for minecraft:wither (BOSS)' "$log" || fail "Wither não foi classificado como chefe"
grep -q 'Finisher eligibility for minecraft:ender_dragon (BOSS)' "$log" || fail "Dragão do Fim não foi classificado como chefe"
for id in takedown rasteira combo; do
  grep -q "respectcraft:$id: ELIGIBLE" "$log" || fail "finalização $id não ficou elegível contra mob comum"
  [ "$(grep -c "respectcraft:$id: BOSS_REQUIRES_EXCLUSIVE" "$log")" -ge 2 ] || fail "finalização $id não foi recusada contra os chefes"
done
# Etapa 4.11: chefes vanilla nao tem ficha de chefe personalizado (registro Bosses vazio): so derrota comum.
[ "$(grep -c 'Boss profile: none (normal defeat only)' "$log")" -ge 2 ] || fail "chefes vanilla deveriam ficar sem ficha de chefe"
grep -q 'Named entity .*SmokeWither.* died' "$log" || fail "o Wither não morreu por dano comum de combate"
grep -q 'Boss defeat minecraft:wither (NORMAL)' "$log" || fail "derrota comum do Wither não foi anunciada como NORMAL"
# Etapa 4.9: a dimensao Inverted Realm carrega (dimension_type, noise_settings, bioma e features em dados), gera
# terreno com o bioma certo e a hora fixa do ceu roxo; as agua-vivas sao invocadas no servidor dedicado.
grep -q 'Inverted Realm ready: arrival .* biome respectcraft:twisted_wilds, fixed time 12400' "$log" \
  || fail "dimensão Inverted Realm não carregou/gerou terreno"
# Etapa 4.15: Time Warp (dimensao propria, escala 3,33, nada do Inverted Realm). Etapa 4.15.6: terreno de blocos
# Anomalous (tag respectcraft:time_warp_native) e mar em ~90% (88-93% nas seeds 1, 42 e 20111118).
grep -qE 'Time Warp ready: arrival .* biome respectcraft:time_warp_(ocean|island), scale 3\.33 .* 0 foreign blocks, [1-9][0-9]* anomalous blocks' "$log" \
  || fail "Time Warp nao carregou/gerou terreno Anomalous ou tem blocos do Inverted Realm"
for sd in 1 42 20111118; do
  w=$(grep -oE "Time Warp survey seed $sd, .*water [0-9.]+%" "$log" | head -1 | grep -oE '[0-9.]+%$' | tr -d %)
  [ -n "$w" ] && awk -v w="$w" 'BEGIN{exit !(w>=88 && w<=93)}' || fail "Time Warp seed $sd: agua fora de 88-93% ($w)"
done
grep -qE 'Anomalous content: [0-9]+ blocks, 0 without loot, [0-9]{3} recipes \| harvest wood->iron_ore true, wood->diamond_ore false, stone->diamond_ore true, iron->obsidian true \| stone pickaxe on diamond ore drops 1x respectcraft:anomalous_diamond \| diamond sword 8\.0 \(vanilla netherite 8\.0\) \| iron pickaxe uses 1561 \(vanilla diamond 1561\)' "$log" \
  || fail "conteudo Anomalous (loot, receitas, extracao, drop ou atributos) fora do esperado"
# Dimension Rifter (Phase 1): catalogo de destinos, codigos, colocacao/quebra (um drop) e previa de animacao.
grep -q 'Arcane Forge: 3 recipes loaded' "$log" || fail "receitas da Arcane Forge nao carregaram (ou com problemas)"
grep -q 'Arcane Forge: 3 recipes, 7 anchors, 9 phases — OK' "$log" || fail "/respectcraft forge check encontrou problemas"
grep -q 'respectcraft:dev/forge/starlit_synthesis \[create\] dev' "$log" || fail "/respectcraft forge recipes nao respondeu"
grep -q 'Arcane Forge at .* -> animation.arcane_forge.resonating' "$log" || fail "clip placeholder da Arcane Forge nao respondeu"
grep -q 'RespectCraft rifter destinations: 14 loaded, 0 invalid' "$log" || fail "destinos do Dimension Rifter nao carregaram"
grep -q 'Rifter destinations: 14 loaded, 0 invalid, 13 travel-capable, 0 missing levels, 8 codes: OK' "$log" || fail "/respectcraft rifter check encontrou problemas"
grep -q 'VRTX-7Q2M -> respectcraft:inverted_realm' "$log" || fail "codigo do Inverted Realm nao resolveu"
grep -q 'Code refused: invalid_characters' "$log" || fail "codigo com simbolos nao foi recusado"
grep -q 'Rifter placement check: OK (both halves, one block entity, one drop each way, player breaks: hand 0' "$log" || { grep 'Rifter verify:' "$log"; fail "colocacao/quebra do Dimension Rifter falhou"; }
grep -q 'previewing rift_opening (animation.dimension_rifter.rift_opening)' "$log" || fail "previa de animacao do Rifter nao respondeu"
# Dimension Rifter (Phase 2): Material Resonance (dados), combinacao recusada, e geracao real no nivel experimental
# (cada coluna gerada confere com a forma pura do perfil; perfis diferentes => terreno diferente).
grep -q 'Rifter resonance: 20 materials, 14 archetypes (12 native), 12 biome families, 0 invalid: OK' "$log" || fail "dados de Material Resonance nao carregaram"
grep -q 'Resonance refused: incompatible respectcraft:ice respectcraft:sand' "$log" || fail "combinacao incompativel nao foi recusada"
[ "$(grep -cE 'Rift probe RFT-[0-9A-Z-]+ region [0-9]+: 6/6 columns match the profile shape' "$log")" -ge 3 ] \
  || { grep 'Rift probe' "$log"; fail "geracao do Rift experimental nao confere com os perfis"; }
grep -q 'Rift profiles: 3 stored, 3 regions allocated' "$log" || fail "perfis do Rift nao foram guardados no registro do mundo"
# Phase 2.1: diagnostico das regioes (nada em quarentena, nada ilegivel) e estatistica de influencia dos materiais
grep -qE 'Rift regions: 3/[0-9]+ allocated, [0-9]+ free, OK' "$log" || { grep -A5 'profiles [0-9]* (unreadable' "$log"; fail "/respectcraft rifter regions encontrou problemas"; }
grep -qE 'Resonance survey \(64 seeds\): focus [0-9]+%, most common (mountainous|barren|volcanic) ' "$log" \
  || { grep 'Resonance survey' "$log"; fail "pedra + obsidiana nao favoreceu um mundo rochoso"; }
grep -q 'RespectCraft rift level respectcraft:rift_experimental attached:' "$log" || fail "nivel do Rift nao foi anexado ao registro"
[ -f run/config/respectcraft-rifter-server.toml ] || [ -f run/$WORLD/serverconfig/respectcraft-rifter-server.toml ] \
  || fail "config respectcraft-rifter-server.toml nao foi gerada"
grep -q 'RespectCraft Time Warp watch FX registered on Calamidade_Awakening' "$log" || fail "efeitos do relogio de bolso nao registrados"
grep -qE 'Time Warp census seed 1, .*time_warp_houses [1-9][0-9]* built' "$log" || fail "Time Warp sem casas no censo"
[ -f run/config/respectcraft-timewarp-server.toml ] || [ -f run/$WORLD/serverconfig/respectcraft-timewarp-server.toml ] \
  || fail "config respectcraft-timewarp-server.toml nao foi gerada"
grep -qE 'Summoned new (Baby Jellyfish|entity\.respectcraft\.agua_viva_filhote)' "$log" || fail "Baby Jellyfish não foi invocada"
grep -qE 'Summoned new (Giant Jellyfish|entity\.respectcraft\.agua_viva\b)' "$log" || fail "Giant Jellyfish não foi invocada"
# Etapa 4.12: Custom Rig Framework (familia de referencia, manequins de teste, resolucao de clips, partes).
grep -q 'RespectCraft custom rigs: 1 rig(s), 3 bound entity type(s)' "$log" || fail "familias de rig não carregaram"
grep -q 'respectcraft:fruit_humanoid_v1 v1: 25 bones (16 required), 9 sockets, 2 parts, 3 shared animations' "$log" \
  || fail "/respectcraft rig list não mostrou a família de referência"
grep -q 'Rig of respectcraft:dev_rig_mannequin_b: respectcraft:fruit_humanoid_v1 v1' "$log" || fail "manequim B sem rig"
grep -q 'Rig of minecraft:zombie: none' "$log" || fail "zumbi deveria ficar sem rig"
grep -q 'respectcraft:takedown VICTIM: BINDING main/animation.dev_rig_mannequin_a.takedown_victim' "$log" \
  || fail "override do manequim A não foi resolvido"
grep -q 'respectcraft:takedown VICTIM: FAMILY main/animation.fruit_humanoid_v1.finisher.takedown_victim' "$log" \
  || fail "clip da família não foi resolvido para o manequim B"
[ "$(grep -c 'respectcraft:dev/rig_peel_demo VICTIM: FAMILY main/animation.fruit_humanoid_v1.finisher.demo_peel' "$log")" -ge 2 ] \
  || fail "os dois manequins não compartilham a animação da família"
grep -q 'respectcraft:dev/rig_peel_demo VICTIM: REFUSED (victim: minecraft:zombie has no custom rig' "$log" \
  || fail "cena de rig não recusou o zumbi"
# Finisher Scene Authoring Kit: clip da vitima separado do projeto conjunto, so no manequim B (override do binding).
grep -q 'respectcraft:dev/authoring_demo VICTIM: BINDING main/animation.dev_rig_mannequin_b.dev.authoring_demo_victim' "$log" \
  || fail "cena do kit de autoria não resolveu o clip do manequim B"
grep -q 'respectcraft:dev/authoring_demo VICTIM: REFUSED' "$log" || fail "cena do kit de autoria não recusou quem não tem o clip"
grep -q 'respectcraft:takedown VICTIM: HOLD hold 60t' "$log" || fail "zumbi não ficou parado no Takedown (retrocompatibilidade)"
grep -q 'Rig parts of respectcraft:dev_rig_mannequin_b: {shell=false}' "$log" || fail "parte do manequim B não foi escondida"
grep -q 'Rig parts of respectcraft:dev_rig_mannequin_b: {}' "$log" || fail "partes do manequim B não voltaram ao padrão"
grep -q 'No rig or no such part on respectcraft:dev_rig_mannequin_a' "$log" || fail "parte inexistente não foi recusada"
# Etapa 4.13.1: morango (assets externos) — rig, Takedown pela familia, parte de expressao trocada e restaurada.
grep -q 'Rig of respectcraft:strawberry: respectcraft:fruit_humanoid_v1 v1' "$log" || fail "morango sem rig"
grep -A2 'Clip resolution for respectcraft:strawberry:' "$log" | grep -q 'respectcraft:takedown VICTIM: FAMILY main/animation.fruit_humanoid_v1.finisher.takedown_victim' \
  || fail "morango não resolve o Takedown pela família"
grep -q 'Rig parts of respectcraft:strawberry: {face_normal=false}' "$log" || fail "expressão do morango não foi trocada"
grep -q 'Rig parts of respectcraft:strawberry: {}' "$log" || fail "partes do morango não voltaram ao padrão"
# Etapa 4.13.3: cinco finalizacoes do morango pelo binding, pool proprio no sorteio, nada delas contra o zumbi; spawn so
# em plains/savanna; corte e volta da musica.
for s in strawberry_crusher fruit_punch ground_smasher shut_up strawberry_blender; do
  grep -A40 'Clip resolution for respectcraft:strawberry:' "$log" | grep -q "respectcraft:$s VICTIM: BINDING main/animation.strawberry.scene.${s}_victim" \
    || fail "morango não resolve $s pelo binding"
done
grep -A12 'Finisher eligibility for respectcraft:strawberry' "$log" | grep -q 'Selection pool (no unlocks): \[respectcraft:strawberry_crusher, respectcraft:fruit_punch, respectcraft:ground_smasher, respectcraft:shut_up, respectcraft:strawberry_blender\]' \
  || fail "pool do morango errado"
grep -A12 'Finisher eligibility for minecraft:zombie' "$log" | grep 'Selection pool' | grep -q 'strawberry\|fruit_punch\|shut_up\|ground_smasher' \
  && fail "finalização do morango no pool do zumbi"
grep -A3 'Fruit spawns (CREATURE):' "$log" | grep -q 'minecraft:plains: respectcraft:strawberry weight=5 group=1-2' || fail "morango sem spawn em plains"
grep -A3 'Fruit spawns (CREATURE):' "$log" | grep -q 'minecraft:savanna: respectcraft:strawberry weight=5 group=1-2' || fail "morango sem spawn em savanna"
grep -A9 'Fruit spawns (CREATURE):' "$log" | grep -E 'minecraft:(sunflower_plains|savanna_plateau|windswept_savanna|forest|desert|meadow):' | grep -q strawberry \
  && fail "morango com spawn fora de plains/savanna"
grep -q 'Fruit music cut for' "$log" && grep -q 'Fruit music on for' "$log" || fail "música do morango sem controle"
grep -q 'a finisher needs a player participant' "$log" || fail "rig check mob x mob não recusou"
# Etapa 4.10: Calamidade_Awakening da versao de gradle.properties (hoje 0.16.9) carregado no servidor dedicado, efeitos das
# finalizacoes registrados no lado comum e nenhuma instancia ativa sem sessao (a recusa mob x mob acima nao comeca efeito
# nenhum). O zero e conferido qualquer que seja o limite exibido depois da barra (64 hoje; pode mudar entre versoes).
cal_version=$(sed -n 's/^calamidade_version=//p' gradle.properties | tr -d '[:space:]')
[ -n "$cal_version" ] || fail "calamidade_version ausente em gradle.properties"
grep -qF "Calamidade_Awakening $cal_version (calamidade_awakening)" "$log" \
  || fail "Calamidade_Awakening $cal_version não foi carregado no servidor dedicado"
grep -q 'RespectCraft finisher FX registered on Calamidade_Awakening' "$log" \
  || fail "efeitos das finalizações não foram registrados no Calamidade"
# Etapa 4.11: avisos holograficos (farois no Calamidade) e caca a recompensa.
grep -q 'RespectCraft notice FX registered on Calamidade_Awakening' "$log" \
  || fail "faróis dos avisos não foram registrados no Calamidade_Awakening"
grep -q 'Notice kinds: system world_event\* boss_spawn\*' "$log" || fail "/respectcraft notice kinds não respondeu"
grep -q 'Notice boss_spawn sent to 0 players' "$log" || fail "/respectcraft notice test não respondeu"
grep -qE 'Bounties: [0-9]+ active, [0-9]+ rewards waiting' "$log" || fail "/respectcraft bounty list não respondeu"
grep -qE 'Live instances on server: 0 / [0-9]+' "$log" || fail "/calamidade status não respondeu ou há efeito preso"
grep -E 'Live instances on server: [0-9]+ / [0-9]+' "$log" | grep -qvE ': 0 / ' \
  && fail "/calamidade status mostrou efeito ativo depois das cenas"
# Etapa 4.8: o jar do RespectCraft nao embute o Rimulib (o jogador instala ao lado).
jar=$(ls build/libs/respectcraft-*.jar 2>/dev/null | grep -v -- '-sources' | head -1)
if [ -z "$jar" ]; then fail "jar do RespectCraft não encontrado em build/libs"
elif unzip -l "$jar" | grep -E 'cyou/rimuru|META-INF/jarjar'; then fail "o jar embute classes do Rimulib"; fi
# Etapa 4.10: nem o Calamidade (o jogador instala ao lado; servidor e clientes na mesma versao).
if [ -n "$jar" ] && unzip -l "$jar" | grep -E 'dev/calamidade_awakening|calamidade_awakening-'; then
  fail "o jar embute o Calamidade_Awakening"
fi
# O Leao do Fim foi removido do mod (pedido do dono): nenhum recurso ou classe dele pode voltar ao jar.
if [ -n "$jar" ] && unzip -l "$jar" | grep -iE 'leao|lionxx'; then fail "o jar ainda contém recursos do Leão do Fim"; fi
# Etapa 4.8: nada fora de client importa classes exclusivas do cliente (Minecraft ou client.api do Rimulib).
if grep -rlE 'import (net\.minecraft\.client\.|cyou\.rimuru\.rimulib\.mc1211\.client\.|dev\.calamidade_awakening\.api\.v1\.client\.)' src/main/java --include=*.java \
    | grep -v '^src/main/java/com/respectcraft/client/'; then
  fail "classe comum importando código exclusivo do cliente"
fi
if grep -E 'NoClassDefFoundError|ClassNotFoundException|invalid dist|RuntimeDistCleaner' "$log"; then
  fail "erro de classe exclusiva do cliente no servidor dedicado"
fi
if grep -E 'Exception (in|while)|Caught exception|Failed to (load|save)' "$log" | grep -i respectcraft; then
  fail "exceção envolvendo o respectcraft"
fi
# Stage 4.19: Unlock & Progression Framework. The pure rules run always; the rest needs the dev fixtures.
grep -qE 'Unlock rules: OK \([0-9]+ checks\)' "$log" || { grep 'Unlock rule failed' "$log" | head; fail "unlock rules failed on the server"; }
grep -qE 'Unlock syncs sent: [0-9]+' "$log" || fail "/respectcraft unlock stats did not answer"
syncs=$(grep -oE 'Unlock syncs sent: [0-9]+' "$log" | tail -2 | grep -oE '[0-9]+$' | sort -u | wc -l)
[ "$syncs" = 1 ] || { grep 'Unlock syncs sent' "$log"; fail "unlock syncs were sent while nothing happened"; }
if [ "$UNLOCK_FIX" = 1 ]; then
  grep -q 'RespectCraft unlockables: 3 loaded (3 dev_only), 0 refused' "$log" || { grep 'unlockable refused' "$log"; fail "unlock fixtures did not load (dev_fixtures enabled by the smoke?)"; }
  grep -q 'Unlockables: 3 loaded (3 dev_only), 0 refused; dev fixtures on' "$log" || fail "/respectcraft unlock list did not answer"
  grep 'Locked finishers: ' "$log" | grep -q 'respectcraft:combo' || fail "the combo fixture does not lock the combo finisher"
  grep -q 'Unlockables: OK (3)' "$log" || { grep 'Unlockable problem' "$log"; fail "/respectcraft unlock validate found problems"; }
  grep -qE 'Unlock probe: OK \([0-9]+ checks\)' "$log" || { grep 'Unlock probe' "$log" | head -20; fail "unlock probe (quest reward, boss marks, chain, admin, isolation, death, codec, sync) failed"; }
  grep -q 'Unlock probe save: wrote 4 entries' "$log" || { grep 'Unlock probe save' "$log"; fail "unlock probe save did not write the fake player data"; }
  grep -q 'Unlock probe verify: OK (4 entries kept across restart)' "$log2" || { grep -E 'Unlock probe verify|Exception' "$log2" | head; fail "unlocks were not kept across a server restart"; }
  if grep -E 'Exception (in|while)|Caught exception|Failed to (load|save)' "$log2" | grep -i respectcraft; then
    fail "exceção envolvendo o respectcraft na segunda partida"
  fi
else
  echo "Unlock fixtures missing in the repository: fixture checks skipped"
  grep -q 'Unlock probe: skipped' "$log" || fail "unlock probe should be skipped without the fixtures"
fi
grep -qE 'Finisher loadout probe: OK \([0-9]+ checks\)' "$log" || { grep 'Finisher loadout probe' "$log" | head -20; fail "finisher loadout probe (codec, preset, unlock gate, preset pick, manual offer/answer/expiry) failed"; }
[ "$FAILED" = 0 ] && echo "Teste de fumaça do servidor dedicado: OK"
exit "$FAILED"
