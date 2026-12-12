# Handoff — Etapa 4.18.4: Relic Synergies, Conditional Mechanics & Gameplay Framework

Status: implementada no PR rascunho #75 (branch `claude/stage-4-18-4-relic-synergies`, base `main` 6c689b6), **sem
merge e sem release** (`mod_version` 0.6.0). A 4.18.3 (fusão cinematográfica, PR #74) é uma etapa separada e não é
dependência desta. Guia de autoria: `docs/RELIC_SYNERGY_GUIDE.md`.

**Política de conteúdo (permanente, do Juan):** as relíquias definitivas são criadas pelo Juan em separado. Tudo o que
esta etapa traz de conteúdo (4 relíquias, 9 sinergias, 2 regras de recompensa) é fixture `dev_only`, removível, com
valores provisórios. Nenhum código conhece uma fixture pelo id; nenhuma fixture entra em loot de sobrevivência; nada aqui
é balanceamento.

## 1. Arquitetura

| Peça | Arquivo | Papel |
|---|---|---|
| Motor puro | `relic.synergy.*` (só `java.*`) | definição, condição, seletor, efeito, empilhamento, limites, catálogo, cache, avaliador, simulação e testes; compila com `javac` sem Minecraft |
| Avaliador | `SynergyEngine.evaluate(catálogo, snapshot, externas)` | uma passada, determinística (definições por id, encaixes 0–7); condições leem o snapshot, nunca o resultado (sem recursão) |
| Catálogo | `SynergyCatalog.build` | valida, ordena, aplica limites, recusa a definição inteira com mensagem; versão nova a cada recarga |
| Cache | `SynergyCache` (no `RelicRuntime` do jogador) | chave (versão do catálogo, snapshot); externas sempre reavaliadas |
| Leitor JSON | `relic.RelicSynergies` | reload listener de `data/<ns>/relic_synergy/`; erros com caminho do campo; condições de relíquia existentes viram folhas externas |
| Integração | `RelicService.evaluate/refreshModifiers/onPlayerTick` | `RelicService` continua o único dono dos dados de relíquia; modificadores transitórios `respectcraft:relic/synergy/<atributo>/<operação>` |
| Stats | `RelicMath` (camada `synergy` já existente) | a camada de dados soma no mesmo slot do campo antigo `synergies`, com o mesmo teto 0,5 |
| Eventos | condição `synergy` em `RelicCondition` | habilidades reativas/condicionais podem exigir uma sinergia ativa (`id`) ou uma marca (`flag`); proibida dentro de sinergias |
| Recompensas | `relic.RelicRewards` + `RelicAcquisition.grant/grantFromPool/hasEligible` | regras `data/<ns>/relic_reward/` (fonte → relíquia ou pool, chance) |
| Missões | `QuestReward` `relic` / `relic_pool` | entrega direta no acervo |
| Config | `respectcraft-relics-server.toml` seção `synergy` | `dev_fixtures`, `max_stat_bonus`, `max_attribute_add`, `max_attribute_multiply` |
| Comandos | `RelicSynergyCommands` | `relic synergy list|validate|inspect|rules|sim|probe`, `relic reward list|test` (permissão 2) |
| Testes | `SynergyRulesCheck`, `SynergyFuzz`, `SynergySimulation`, `selftest.RelicSynergySelfTest`, probe | ver seção 6 |

## 2. Semântica

- Entrada do motor: snapshot imutável do equipamento (encaixe, papel primário/secundário, definição, cópia,
  classificação, tags, raridade, nível, estágio visual base 1, especializações, `dev_only`), ficha de atributos e
  Element. Saída: sinergias ativas, bônus de stat por encaixe, mudanças de atributo, marcas.
- Condições: `all`, `any`, `not`, `equipped` (contagem com `min`/`max`), `distinct` (definições diferentes), `pair`
  (primária + secundária, cópias diferentes), `character_attribute`, `element_is` e qualquer `RelicCondition` existente
  (vida, bioma, dimensão, movimento, entidades próximas, `equipped_with`...).
- Efeitos: `stat` (fração num stat das relíquias que casam com `target`), `attribute` (`add`, `multiply_base`,
  `multiply_total`), `flag`.
- Empilhamento por (alvo, grupo): `additive`, `highest`, `multiplicative`, `diminishing`; depois `soft_cap`, depois
  `min`/`max` do grupo, depois os limites globais da config. A camada de stat nunca é negativa.
- Fixtures `dev_only` só enxergam membros `dev_only` (`SynergySnapshot.devView`): nunca afetam relíquias reais.
  Sinergia de jogo não pode citar relíquia `dev_only` pelo id (seletor e `equipped_with`).

## 3. Aquisição

- `relic_reward`: fontes `boss_defeat` (com `finisher_only`) e `advancement`; relíquia fixa ou pool; chance. Regra de jogo
  nunca entrega `dev_only`; regra `dev_only` só dispara pelo comando `relic reward test`. A cópia sai por
  `RelicAcquisition.grant` (instância, rolagens, origem `reward:<regra>`).
- Missões: `relic` recusada se a relíquia não existir ou for `dev_only`; `relic_pool` recusada se o pool não tiver
  relíquia elegível fora de `dev_only`.
- O mod **não traz** nenhuma regra de sobrevivência, chefe novo, loot novo ou economia. As fixtures ficam no pool próprio
  `respectcraft:synergy_dev`, fora de qualquer loot.

## 4. Desempenho e rede

- Motor puro (container de desenvolvimento, ruidoso): 47 sinergias estáticas, 99% de acerto no cache, ~0,9 µs por
  avaliação com cache e ~15–28 µs sem; com 4 condições externas, ~10% de acerto e ~9–13 µs.
- No servidor: avaliação no tick de relíquias (a cada 10 ticks, só jogadores com algo equipado). Modificadores só são
  recolocados quando o resultado muda (ou há bônus condicional). Mudança vinda do tick manda só `EquippedSync` (~3,4 KB),
  no máximo uma vez a cada 20 ticks e só se os bônus de stat mudaram; `LoadoutSync` só nas ações do dono.
- `sim` recusa jogadores × passos acima de 200 000. Nada foi medido com profiler num servidor real.

## 5. Compatibilidade e migração

- Campo antigo `synergies` das relíquias continua igual. `tags` nas relíquias é opcional. Nada novo é gravado no
  jogador: sem migração de save; morte, relog e reinício reconstroem os modificadores do loadout salvo.
- Namespace `synergy` reservado para relíquias (prefixo de modificador).
- Sobreposição com o PR #74: só documentação (CHANGELOG, roadmap, handoffs/README, CLAUDE.md), `RespectCraft.java`,
  script de smoke e `en_us.json`, em trechos diferentes. As entradas desta etapa foram postas longe dos trechos dele.

## 6. Validação

- Local (javac 21, sem Minecraft): `bash tools/relic_synergy/run.sh` — pureza dos imports, 2110 verificações de regras
  (empilhamento, limites, fuzz com semente fixa) e 4 simulações determinísticas (100 jogadores × 2000 passos), 0 falhas.
- CI (`build.yml`): o mesmo passo; build NeoForge; `/respectcraft selftest` (inclui `RelicSynergySelfTest`: leitor,
  recusas, fixtures, recompensas, missões); servidor dedicado com `relic synergy list/validate/rules/sim/probe` e
  `relic reward list`. O probe equipa as fixtures num jogador falso e confere modificadores reais, desequipar, vida
  baixa (resultado dinâmico), recarga e limpeza.
- Resultado no CI do código final (commit `ab2b7cf`, runs 48923246850 push e 48923251091 pull_request, ambos verdes):
  build NeoForge ok; `RespectCraft self-test: OK`; servidor dedicado com 35 relíquias em 3 pacotes, 9 sinergias
  (9 `dev_only`, 0 recusadas), 2 regras de recompensa (0 recusadas), regras do motor OK, simulação `seed=4184 players=50
  steps=200` sem falhas e probe OK. Só documentação mudou depois disso.
- Revisão independente por sub-agente nativo (sem plataforma externa): 1 achado importante e 10 menores; ver o PR #75.
- Defeito achado pelo probe no servidor e corrigido: `RelicProgression.visualStage` devolve -1 para relíquia sem
  estágios, o que deixava todo seletor falso; o estágio do membro agora é base 1 e nunca negativo.

## 7. Limitações

- Sinergia que muda o próprio gatilho (ex.: `health_above` + `max_health`) pode alternar e recolocar modificadores a cada
  10 ticks; os limites seguram o valor, não a alternância.
- Erros sem caminho de campo em alguns casos do leitor (melhoria de mensagem, sem efeito no jogo).
- Medições são do motor puro; o custo no servidor real não foi perfilado.
- Nenhuma interface: o cliente só vê o resultado nos stats e atributos já sincronizados.

## 8. Adiado (decisão do Juan)

- Elenco definitivo, valores de balanceamento, fontes de sobrevivência reais (chefes, loot, economia).
- Visual de sinergia ativa (UI/VFX), que estava despriorizado nesta etapa.

## 9. Remover as fixtures

Ver a seção 8 do `RELIC_SYNERGY_GUIDE.md` (arquivos, chaves de idioma, contagens do smoke, caso `fixtures` do self-test;
o probe se desliga sozinho sem a sinergia de par).
