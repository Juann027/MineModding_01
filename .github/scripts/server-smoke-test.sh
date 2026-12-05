#!/usr/bin/env bash
# Teste de fumaça do servidor dedicado: sobe o servidor, confirma carregamento sem classes de cliente,
# invoca zumbis vanilla e consulta os catálogos e o autoteste das regras.
set -uo pipefail
export LC_ALL=C.UTF-8

mkdir -p run smoke
echo "eula=true" > run/eula.txt
cat > run/server.properties <<'PROPS'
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
  for cmd in "time set midnight" "summon minecraft:zombie 0 -60 0" "summon minecraft:zombie 0 -60 0 {Tags:[\"rc_a\"],PersistenceRequired:1b}" "summon minecraft:zombie 2 -60 0 {Tags:[\"rc_b\"],PersistenceRequired:1b}" "respectcraft admin finisher @e[tag=rc_a,limit=1] @e[tag=rc_b,limit=1]" "summon minecraft:wither 8 -58 8 {Tags:[\"rc_w\"],NoAI:1b,PersistenceRequired:1b,CustomName:'\"SmokeWither\"'}" "summon minecraft:ender_dragon 20 -40 20 {Tags:[\"rc_d\"],NoAI:1b}" "respectcraft finishers @e[tag=rc_a,limit=1]" "respectcraft finishers @e[tag=rc_w,limit=1]" "respectcraft finishers @e[tag=rc_d,limit=1]" "summon minecraft:iron_golem 4 -60 8 {Tags:[\"rc_g\"],NoAI:1b,PersistenceRequired:1b}" "damage @e[tag=rc_w,limit=1] 2000 minecraft:mob_attack by @e[tag=rc_g,limit=1]" "kill @e[tag=rc_d]" "respectcraft anim list" "respectcraft selftest" "respectcraft skills list" "respectcraft scaling registry" "respectcraft finishers" "respectcraft element list" "respectcraft element odds" "respectcraft realm check 2" "respectcraft notice kinds" "respectcraft notice test boss_spawn" "respectcraft bounty list" "summon respectcraft:agua_viva_filhote 6 -55 6" "summon respectcraft:agua_viva 12 -50 12" "kill @e[type=respectcraft:agua_viva_filhote]" "summon respectcraft:dev_rig_mannequin_a -4 -60 4 {Tags:[\"rc_ma\"]}" "summon respectcraft:dev_rig_mannequin_b -6 -60 4 {Tags:[\"rc_mb\"]}" "respectcraft rig list" "respectcraft rig inspect @e[tag=rc_mb,limit=1]" "respectcraft rig inspect @e[tag=rc_a,limit=1]" "respectcraft rig clips @e[tag=rc_ma,limit=1]" "respectcraft rig clips @e[tag=rc_mb,limit=1]" "respectcraft rig clips @e[tag=rc_a,limit=1]" "respectcraft rig part @e[tag=rc_mb,limit=1] shell hide" "respectcraft rig part @e[tag=rc_mb,limit=1] reset" "respectcraft rig part @e[tag=rc_ma,limit=1] shell_missing hide" "respectcraft rig check @e[tag=rc_a,limit=1] @e[tag=rc_mb,limit=1]" "kill @e[tag=rc_ma]" "kill @e[tag=rc_mb]" "summon respectcraft:strawberry -8 -60 4 {Tags:[\"rc_s\"]}" "respectcraft rig inspect @e[tag=rc_s,limit=1]" "respectcraft rig clips @e[tag=rc_s,limit=1]" "respectcraft rig part @e[tag=rc_s,limit=1] face_normal hide" "respectcraft rig part @e[tag=rc_s,limit=1] reset" "kill @e[tag=rc_s]" "respectcraft relic list" "respectcraft relic validate" "respectcraft relic report respectcraft:dev/resonance_prism 2000" "respectcraft relic report respectcraft:dev/kinetic_aegis 2000" "respectcraft relic report respectcraft:dev/stride_band 2000" "respectcraft relic variants respectcraft:dev/stride_band 3" "calamidade status" "tupini selftest"; do
    echo "$cmd" >&3; sleep 5
  done
  echo "stop" >&3
  exec 3>&-
  for _ in $(seq 1 180); do kill -0 "$pid" 2>/dev/null || break; sleep 1; done
  kill "$pid" 2>/dev/null; wait "$pid"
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
grep -q 'Scaling owners (3):' "$log" || fail "registro de escalas por atributo não respondeu"
grep -q 'active:respectcraft:flame_burst: damage=6(max 12)\[forca+inteligencia\] max_targets=3(max 5)\[carisma\]' "$log" \
  || fail "escala de Flame Burst (dano com dois atributos, alvos por Carisma) fora do esperado"
grep -q 'passive:respectcraft:ember_ward: damage_reduction=10%(max 25%)\[carisma\]' "$log" || fail "escala de Ember Ward fora do esperado"
grep -q 'finisher:respectcraft:inferno_verdict:' "$log" || fail "escala de Inferno Verdict não registrada"
if grep -q 'respectcraft:malandragem/labia' "$log"; then fail "Lábia ainda está no catálogo de habilidades"; fi
grep -q 'Finishers: respectcraft:takedown, respectcraft:rasteira, respectcraft:combo, respectcraft:inferno_verdict' "$log" || fail "catálogo de finalizações não respondeu"
grep -q 'RespectCraft active skill FX registered on Calamidade_Awakening' "$log" || fail "efeitos de habilidades ativas não registrados no Calamidade"
# Etapa 4.14 (Core Rebirth): os 18 Elements no registro e as chances de raridade carregadas da config do servidor
# (padrão aprovado; MYTHIC = a antiga raridade mais alta, mesma chance).
grep -q 'Elements (18):' "$log" || fail "registro de Elements não respondeu"
grep -q 'mythic: respectcraft:void, respectcraft:time' "$log" || fail "Elements MYTHIC fora do catálogo"
grep -q 'mythic = 0.5% (elements: 2)' "$log" || fail "chances dos Elements não responderam"
# Etapa 4.7.1: mod id, config e comandos so com o nome RespectCraft.
[ -f run/config/respectcraft-element-server.toml ] || fail "config respectcraft-element-server.toml não foi gerada"
# Etapa 4.14: reliquias (definicoes de dados, tipos de habilidade, relatorio de RNG com semente fixa, config).
[ -f run/config/respectcraft-relics-server.toml ] || fail "config respectcraft-relics-server.toml não foi gerada"
grep -q 'Relics: 3 definitions loaded' "$log" || fail "definições de relíquia não carregaram"
grep -q 'Relics (3): respectcraft:dev/resonance_prism \[epic, power\], respectcraft:dev/kinetic_aegis' "$log" \
  || fail "/respectcraft relic list não respondeu"
grep -q 'Relic definitions: OK (3)' "$log" || fail "/respectcraft relic validate encontrou problemas"
for id in resonance_prism kinetic_aegis stride_band; do
  grep -q "Relic RNG report respectcraft:dev/$id: 2000 samples, seed 1234, all rolls within bounds: yes" "$log" \
    || fail "relatório de RNG de $id fora dos limites"
done
[ "$(grep -c ' cosmetic seed ' "$log")" -ge 3 ] || fail "/respectcraft relic variants não respondeu"
if ls run/config run/world/serverconfig 2>/dev/null | grep -i tupini; then fail "config com o prefixo antigo foi gerada"; fi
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
grep -q 'a finisher needs a player participant' "$log" || fail "rig check mob x mob não recusou"
# Etapa 4.10: Calamidade_Awakening da versao de gradle.properties (hoje 0.14.0) carregado no servidor dedicado, efeitos das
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
[ "$FAILED" = 0 ] && echo "Teste de fumaça do servidor dedicado: OK"
exit "$FAILED"
