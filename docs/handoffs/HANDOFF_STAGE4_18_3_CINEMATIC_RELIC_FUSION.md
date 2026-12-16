# Handoff — Etapa 4.18.3: Cinematic Relic Fusion

Status: implementada na branch `claude/stage-4-18-3-cinematic-relic-fusion` (PR #74, rascunho, **sem merge** por
decisão do dono; sem release; `mod_version` continua 0.6.0). Depende da 4.18.2 (Arcane Forge) e não muda a transação dela.

## 1. O que muda para o jogador

Confirmar uma fusão na Arcane Forge agora toca uma cinematica escolhida pela **família** da relíquia e pelo **porte** da
receita. A bancada acende um selo no chão, os modelos dos ingredientes saem da bancada, convergem, orbitam e são
absorvidos no núcleo (cada família com sua coreografia), há um impacto curto e o resultado se materializa sobre a
bancada, assenta e some. O resultado **já está no acervo** antes de qualquer efeito começar. Quem confirmou pode pular
(botão **Skip** na tela ou **Shift + clique direito** na bancada); os outros jogadores só assistem.

## 2. Arquitetura

| Peça | Arquivo | Papel |
|---|---|---|
| Regras puras | `relic.forge.ForgeFusion` | famílias, portes, marcas, as oito batidas, resolução família/porte, regra do pulo (sem Minecraft) |
| Cena | `relic.forge.ForgeShow` | só aparência: família, porte, evolve, peças (definição, semente cosmética, qualidade, estágio visual, consumida, primária), quem confirmou. NBT `show` do BE |
| Roteiros | `fx.ForgeFusionScenes` | timeline + decal + primitivas + partículas + luzes de uma família × porte (só `api.v1`, sem tipos do Minecraft) |
| Ponte Calamidade | `fx.ForgeFusionFx` | registra os 27 efeitos `respectcraft:forge_fusion/<família>_<porte>` no construtor do mod (lado comum) e os começa no commit |
| Serviço | `relic.forge.ForgeService` | monta a cena **antes** do `applyForge` (as cópias consumidas somem dele) e começa o efeito **depois** do acervo e do diário; `ACTION_SKIP`; Shift + clique direito pula (`skipByClick`) |
| Block entity | `relic.forge.block.ArcaneForgeBlockEntity` | `present(show, handle)`, `skip(uuid)`, `phaseTicks()` pelo porte, `clipPhase` (porte longo segura o laço `resonating` antes do clip `fusing`), handle transiente, `stopFx` ao sair da apresentação e em `setRemoved` |
| Receita | `relic.forge.ForgeRecipe.Presentation` | campo opcional `"presentation": { "family": "...", "tier": "..." }`, nomes conferidos no Codec |
| Cliente | `client.forge.ForgeFusionRenderer` (chamado por `ArcaneForgeRenderer.render`) | modelos das relíquias da cena; sem estado, tudo calculado da fase, do instante e da cena |
| Tela | `client.forge.ArcaneForgeScreen` | botão Skip (visível só em FUSING/REVEALING, ativo só para quem confirmou pelo campo `skippable` do `Status`), fecha sozinha e/ou pula sozinha conforme as opções |
| Opções | `client.relic.RelicClientConfig` (`respectcraft-relics-client.toml`, seção `forge`) | `cinematic` (true), `closeOnFusion` (true), `autoSkip` (false) |
| Comando | `ForgeCommands`, `ForgeVerify` | `/respectcraft forge cinematic <pos> <família> <porte>` (prévia sem transação; recusada com a bancada em uso; peças = as três primeiras definições carregadas, sem ids fixos); `forge check` conta as cinematicas; `forge verify <pos>` testa o caminho real no servidor (seção 11) |
| Testes | `selftest.ArcaneForgeSelfTest.cinematic` + `server-smoke-test.sh` | ver seção 8 |

## 3. As oito batidas sobre as fases existentes

Nenhuma máquina de estado nova; `ForgePhase` não ganhou fase (ordinal salvo e na rede intacto).

| Batida | Fase | Quando |
|---|---|---|
| Preparação | `PREPARING`/`RESONATING` | prévia (nada aplicado) |
| Convergência | `FUSING` | 0 → 35 % |
| Ressonância | `FUSING` | 35 → 65 % |
| Acúmulo | `FUSING` | 65 → 100 % |
| Impacto | `REVEALING` | primeiros 6 ticks |
| Materialização | `REVEALING` | até 50 % |
| Revelação | `REVEALING` | 50 → 100 % |
| Conclusão | `COMPLETED` | assenta e some |

Portes (ticks de FUSING / REVEALING / COMPLETED): **curto** 40/40/30 = 110 (exatamente a 4.18.2), **padrão** 64/48/30 =
142, **grandioso** 100/60/40 = 200. Marcas desde o commit (ressonância, acúmulo, impacto, revelação, conclusão, fim):
curto 14/26/40/60/80/110, padrão 22/42/64/88/112/142, grandioso 35/65/100/130/160/200.

## 4. Famílias (coreografia, não só cor)

| Família | Cores (primária/secundária/acento) | Selo | Ingredientes | Impacto |
|---|---|---|---|---|
| Arcane | B07CFF / 6A3FD8 / E9DDFF | runas, gira devagar | espiral | anel (nova) |
| Cosmic | 7FB8FF / 2B3A8F / F4F8FF | anel | deriva lenta em órbita | anel |
| Temporal | E8C46A / 2F8F8A / FFF3D0 | anel em saltos de relógio | órbita em degraus | implosão |
| Divine | FFE6A0 / FFB347 / FFFFFF | runas | descem do alto | pilar de luz |
| Demonic | FF4A2E / 4A0A12 / FFB070 | rachaduras, giro inverso rápido | arrancados com tremor | estilhaços com gravidade |
| Technological | 4FE3FF / 1C5A8F / E0FCFF | sólido em grade | linha reta, rastro esticado | pilar |
| Natural | 6BE3A0 / 2E6B3A / E6FFD0 | geada/folhagem | brotam do chão | flor que se abre |
| Abyssal | 3FD0C0 / 1A0A3A / 9FFFF0 | contaminação | afundam e são puxados | implosão |
| Comedic | FF7AD9 / FFD24A / 7AF0FF | anel girando rápido | quicam | "pop" de confete, revelação com overshoot |

Resolução: o que a receita declara vence; sem declaração, vota pelas `material.tags` do resultado e dos ingredientes
(tag igual ao id da família ou que começa com `<família>_`, ex. `cosmic_gem`; empate = a primeira citada); sem nenhuma,
**Arcane**. Porte: declarado vence; senão raridade do resultado (comum/incomum = curto, raro/épico = padrão,
lendário/mítico = grandioso). Fixtures: `mastery_infusion` arcane/curto, `starlit_synthesis` cosmic/grandioso,
`ember_refinement` sem declaração (resolve sozinha).

## 5. Calamidade (0.16.9, fixado)

Só `dev.calamidade_awakening.api.v1`, conferida com `javap` no jar fixado e no código-fonte (só leitura):
`Effects.register/timeline/decals/primitives/particles/lights/cue/start`, `Effects.Definition(...).withRange(48)
.withPriority(HERO)` (só o grandioso), `Timeline.builder`, `Decal.ground`, `Primitive.billboard/ring/column/disc`,
`ParticleEmitter.at(...)`, `Light.point/disc`, `Placement.at(...).withYaw(...).withSource(EffectSource.block(be))
.boundTo(be)`, `Trail.Curve`. Nenhuma API inventada, nenhuma dependência nova, nada mudou no repositório do Calamidade.

- Os 27 roteiros foram montados contra o jar real fora do jogo e passaram nos validadores públicos do próprio motor
  (`Decal/Primitive/ParticleEmitter/Light.validate(Timeline)`); o self-test repete isso no servidor.
- Orçamento por cena: 1 decal, até 5 primitivas, 3 emissores (máximo de partículas por emissor 28–252, escalado pelo
  porte), 4 luzes, 5 sons. O motor ainda aplica o perfil de qualidade do jogador, o limite de 2 instâncias por bloco e
  64 por servidor.
- Referencial: âncora do manifesto (frente para o norte) → `Point.facing(x, y, -z)`, com yaw = `facing.toYRot()` da
  bancada; confere com `ForgeAnchors.point` nas quatro frentes.
- Lacunas: nenhuma bloqueante. Distorção de tela, "impact frame" e câmera existem no motor, mas ficaram de fora de
  propósito (direção de arte: sem obstruir a tela nem tremer a câmera).

## 6. Integridade de gameplay

- Ordem no `confirm`: plano → impressão → trava → cena (só leitura) → `applyForge` → diário → `present` (efeito +
  `FUSING`). A apresentação não lê nem escreve acervo, diário ou inventário. Falha ao montar a cena nunca impede o
  commit: cai para uma cena mínima (Arcane, curta, só o resultado) com aviso no log.
- `present` encerra o efeito anterior antes de começar o novo (nunca dois efeitos da mesma bancada vivos juntos).
- Pular só muda a fase para `COMPLETED` e para o efeito; resultado idêntico com ou sem pulo. Só quem confirmou, só em
  `FUSING`/`REVEALING`; o pedido exige o menu aberto (Shift + clique direito vale sem menu; clique comum só abre a tela).
- Destruição da bancada, troca do bloco e descarga do chunk: `boundTo` encerra o efeito; `setRemoved` solta a referência.
- Recarga/reinício: o handle não é salvo; `PREPARING/RESONATING` → `CANCELLED`, `FUSING/REVEALING` → `COMPLETED`; o
  efeito **nunca** recomeça.
- Vários jogadores/bancadas: a cena vai na update tag (quem chega depois vê a mesma cena); cada bancada é fonte própria
  no motor. A cena é pública (ids de definição e aparência, sem stats nem ids de cópias).
- Servidor dedicado: o cliente só é carregado por `ArcaneForgeRenderer`/`ArcaneForgeScreen` (já registrados pelo
  `ForgeClient` só no cliente); o lado comum só toca `api.v1`.
- Modelo de relíquia ausente: pulado (o `RelicModelPainter` já registra o erro uma vez); o efeito continua. Efeito não
  registrado ou recusado: `Optional.empty()`, a fusão segue sem efeito.

## 7. Acessibilidade e desempenho

- Movimento reduzido do holograma (`reducedMotion` ou `motion = 0`): os modelos não giram, não quicam nem tremem; só
  deslizam e somem. Isso vale só para os modelos desenhados pelo RespectCraft: o giro do anel (Demonic), do sigilo no
  chão (Comedic) e o passo do Temporal são do Calamidade e seguem as opções de acessibilidade e qualidade dele.
- Sem flash de tela, sem tremor de câmera, sem tela cheia. O momento mais claro é uma luz pontual do impacto de 6 ticks
  com descida de 8.
- Opções de cliente: desligar os modelos (`forge.cinematic`), não fechar a tela (`forge.closeOnFusion`), pular sempre
  (`forge.autoSkip`); `relics.show = false` também esconde os modelos. As opções do próprio Calamidade (qualidade,
  intensidade de efeitos) continuam valendo.
- Ciclo de vida: tudo tem fim (110–200 ticks); o cliente não cria objetos por tick; no máximo 7 modelos por bancada, só
  a até 48 blocos da câmera.
- Desempenho: **não medido** nesta etapa (sem cliente real aqui). Estimativa: custo comparável a uma cena de finalização
  da 4.10 (mesmo motor, menos elementos).

## 8. Testes

| Teste | Estado |
|---|---|
| Regras puras (`ForgeFusion`): marcas, batidas, família pelas tags | executado localmente (javac 21), passou |
| 27 roteiros montados e validados contra o jar 0.16.9 real | executado localmente, passou |
| `ArcaneForgeSelfTest.cinematic` (portes, marcas, batidas, progresso, resolução, Codec, NBT, pulo, ação 4, 27 perfis registrados, roteiros validados no servidor) | executado no CI (PR #74, job `build`), passou (`RespectCraft self-test: OK`) |
| Teste de fumaça: `forge check` com "27 cinematics", `forge cinematic … comedic short` e `cosmic grand` com `fx alive=true`, log de registro | executado no CI (PR #74), passou (log `... (27 profiles)` e as duas cenas com `fx alive=true`) |
| Compilação NeoForge | executada no CI, passou (a rede do Duet bloqueia os mavens aqui) |
| Revisão independente (subagente) | feita; sem bloqueios; 3 correções e os detalhes aplicáveis corrigidos no segundo commit |
| Revisão de QA: regras puras do pulo por clique (`clickSkips`) e da recarga (`afterLoad`, todas as fases) | executado no CI (PR #74, commit `faba0d4`), passou (`RespectCraft self-test: OK`) |
| Revisão de QA: `forge verify` (pulo, quebra, recarga, transação real) e recusa do `forge cinematic` em uso | executado no CI (PR #74, commit `faba0d4`), passou (`is in use (fusing)` e `verify: skip, break, reload, transaction respectcraft:dev/forge/starlit_synthesis (consumed 2, retained 1) — OK`) |
| Visual, som, dois jogadores reais, reinício real no meio | **precisa de validação manual** (seção 9); a lógica correspondente é testada pelo `forge verify` |

## 9. Procedimento manual de validação visual

Pré-requisito: jar do artifact do CI do PR #74 (ou `./gradlew runServer` + `runClient`), Calamidade 0.16.9.

1. Mundo criativo plano, `/gamerule doDaylightCycle false`, `/time set night`.
2. Coloque a bancada (`respectcraft:arcane_forge`) virada para você.
3. Para cada família e porte: `/respectcraft forge cinematic ~ ~ ~ <família> <porte>` com a mira na metade de baixo
   (ou as coordenadas dela). Confira: selo no chão revela em ângulo; partículas da família; núcleo cresce; impacto
   curto; luz some; som em cada marca, sem nada alto demais.
4. Fusão real: `/respectcraft relic give` das fixtures (`starlit_shard`, `ember_fragment`, `binding_catalyst`), abra a
   bancada, `starlit_synthesis`, confirme duas vezes. A tela fecha; os modelos convergem e a Resonance Prism aparece.
   Abra o menu K: a cópia está lá mesmo antes do fim.
5. Repita e aperte **Skip** antes de fechar (`closeOnFusion = false`) e depois com Shift + clique direito na bancada: a cena
   para na hora, a cópia é a mesma.
6. Segundo jogador perto: vê a cena; o Skip e o Shift + clique direito dele não fazem nada. Clique direito comum de
   quem confirmou abre a tela sem pular.
7. Quebre a bancada no meio da cena: efeito e modelos somem, nada dropa além da bancada, a cópia continua no acervo.
8. Saia do mundo no meio de `FUSING` e volte: a bancada termina em `completed` e não toca de novo.
9. `holo.reducedMotion = true`: modelos sem giro/quique. `relics.show = false` ou `forge.cinematic = false`: sem modelos.
10. Opções de vídeo no mínimo e qualidade do Calamidade baixa: nada some de forma estranha, FPS estável.

Registre capturas em `docs/evidencias/stage4_18_3/` (capturas reais do jogo, nunca montagens).

## 10. Limitações e próximos passos

- Modelo, animações e texturas da bancada continuam os placeholders da 4.18.2; o porte longo segura o laço
  `resonating` antes do clip `fusing` em vez de clips próprios.
- Sem câmera cinematográfica nem vitrine de "propriedades herdadas" na revelação (o roadmap cita; ficou para quando
  houver direção de arte final, sem tremor de câmera).
- Sons vanilla provisórios.
- Nos portes padrão e grande, os clips `revealing` (40 ticks) e `completed` (30 ticks) da 4.18.2 terminam antes da fase:
  a bancada volta ao laço `idle` nos últimos 8–20 ticks da revelação. Some quando houver clips finais com a duração do
  porte (ou segurando o laço como no `fusing`).
- Os helpers `Family.byOrdinal`/`Tier.byOrdinal`, a fase `afterglow` da timeline e o campo `primary` das peças ainda não
  têm uso visual (reservados para a direção de arte final).
- Pular com o menu fechado é só por Shift + clique direito; sem tecla própria.
- Visual e desempenho sem validação em cliente real (seção 9).
- A 4.18.4 não começou e espera aprovação do dono.

## 11. Revisão de QA (2026-12-16)

Achados da revisão de QA do PR #74 e o que mudou (commits novos na mesma branch; nada de arte, efeito ou balanceamento):

1. **Cobertura (médio).** Novo `/respectcraft forge verify <pos>` (`relic.forge.ForgeVerify`, permissão 2), rodado no
   teste de fumaça com dois jogadores falsos (`FakePlayer`) e uma bancada colocada e removida pelo próprio comando:
   - **pulo:** o outro jogador não pula (`canSkip`/`skip`), quem confirmou pula, o efeito Calamidade para, pular de novo não faz nada;
   - **quebra:** remover a bancada no meio da cena encerra o efeito na hora e não deixa block entity;
   - **recarga:** o NBT salvo em `FUSING` volta igual e, no primeiro tick (`recoverAfterLoad`), vira `COMPLETED` com a
     mesma cena e sem efeito; uma prévia salva volta `CANCELLED` sem cena (regra pura `ForgeFusion.afterLoad`);
   - **transação:** prévia e duas confirmações pelo `ForgeService.handle` (o mesmo caminho dos pacotes), com cópias novas
     no acervo do jogador falso. Confere acervo (consumidas saem, retidas ficam, resultado igual à prévia), diário,
     a cena montada a partir das cópias (definição, semente cosmética e flag de consumida de cada peça, resultado e quem
     confirmou), confirmação repetida sem efeito, pulo recusado ao outro jogador (pacote e Shift + clique), clique comum
     de quem confirmou sem pulo e acervo igual depois do pulo. A receita é a primeira carregada que planeja com cópias
     novas (criação antes de evolução, depois pelo id): o código não conhece nenhum id de relíquia ou de receita.
   Não substitui o teste com clientes reais (seção 9): o caminho do cliente (tela, botão, renderer) não roda aqui.
2. **`forge cinematic` durante uma cena real (baixo).** Recusa com a bancada em uso (operador de prévia ou fase de
   apresentação): `Arcane Forge at <pos> is in use (<clip>)`. Conferido no teste de fumaça.
3. **Clique direito comum pulava a cena (baixo).** Agora pula só com **Shift + clique direito** de quem confirmou
   (`ForgeService.skipByClick` → `ForgeFusion.clickSkips`); clique comum abre a tela como sempre. **Decisão reversível
   do dono:** para voltar ao clique comum basta trocar `clickSkips` por `canSkip` (uma linha). Detalhe do vanilla: com
   item na mão e Shift o jogo não chama o uso do bloco, então o Shift + clique pula com a mão vazia (ou pelo Skip).
4. **Ids fixos no comando de dev (baixo).** `forge cinematic` monta as peças com as três primeiras definições do catálogo
   carregado (ordem pelo id; `ForgeCommands.sampleShow`); sem definições, a cena fica só com o selo e as partículas.
   O teste de fumaça não depende de nenhuma relíquia específica.
5. **Informativo, aceito e documentado (sem mudança):** a qualidade agregada de cada peça (0–1, só aparência) vai na
   update tag para os jogadores por perto, junto com os ids de definição; não leva stats nem ids de cópias. Com
   `forge.closeOnFusion = true` (padrão) a tela fecha antes do botão Skip aparecer; o pulo fica pelo Shift + clique
   direito ou por `forge.autoSkip`.

Resultado no CI do PR #74 (commit `faba0d4`, job `build`, servidor dedicado): self-test OK; `forge cinematic` recusado
com a cena grandiosa em `fusing`; `forge verify` OK nas quatro partes, com a receita `starlit_synthesis` (2 consumidas,
1 retida) escolhida pelo catálogo. A primeira tentativa (`fac762e`) falhou só porque o teste de fumaça procurava o id da
animação em vez do nome curto da fase na mensagem de recusa; corrigido no `faba0d4`.

