# Handoff — Etapa 4.18.0: Relic Equipment Expansion

Branch: `claude/lucid-ramanujan-iu8g81` (a partir da `main` em `dee3b06`). `mod_version` continua `0.5.7` (nenhuma
release pedida). Sem dependências novas, sem repositórios externos. Plano de origem: seção 1 de
[`docs/RELIC_EVOLUTION_ROADMAP.md`](../RELIC_EVOLUTION_ROADMAP.md). Guia de autoria:
[`docs/RELIC_DEVELOPMENT_GUIDE.md`](../RELIC_DEVELOPMENT_GUIDE.md). Só a 4.18.0: nada de maestria, Forge, fusão ou
balanceamento (4.18.1+).

Commits (por assunto):

1. `Remove the defeat counter from the Core` — `DefeatCounter`, a plaqueta, o pacote `defeat_count_sync`, a fonte
   `respectcraft:defeat_icons` e `/respectcraft test defeats` saem; a chave `respectcraft_special_defeats` é apagada do
   `persistentData` no login. Vítima jogador que sobrevive ao golpe final volta à recuperação caída
   (`FinisherRules.playerVictim`). Addon futuro conta pelo `FinisherSessionEvent.Completed` com `SUCCESS`.
2. `Relic equipment expansion` — categorias, classificação de material, acervo exclusivo, visibilidade, migração.
3. `Relics K-menu section` — placas primárias, faixa secundária, olhos, conflito, filtro de classificação.
4. Ajustes finais da validação em cliente real + documentação (este handoff).

## 1. Arquitetura

| Peça | Onde | Observação |
|---|---|---|
| Categorias | `RelicSlotCategory` (`PRIMARY` 0..2 = I–III, `SECONDARY` 3..7 = i–v) | Índice plano 0..7 em tudo (teclas, pulsos, XP, comandos); rótulo por numeral (não depende de cor). |
| Elegibilidade | `RelicEquipDef` (campo `equip`) | Atalho `"primary"`/`"secondary"`/`"both"`/`"none"` ou objeto com `slots`, `stacking` e `conditions` **por categoria**. Ordem de `slots` = preferência do Equip automático. Ausente = `both` (definições antigas continuam válidas). |
| Classificação | `RelicKind` (campo `kind`) | `complete` (padrão), `functional_material`, `fragment`, `crafting_material`, `fusion_catalyst`. Separada da elegibilidade. `crafting_material` **nunca** equipa nem tem habilidade (o Codec recusa a definição). |
| Ponto de extensão de material | `RelicMaterialDef` (campo `material`: `tags`, `set`) | Só dados; nenhum consumidor (Forge/fusão são 4.18.2+). |
| Regras puras | `RelicRules` (`canEquip`, `autoSlot`, `canMove`, `slotForKey`/`keyForSlot`, `pendingToStore`) | `unique` vale para o equipamento inteiro; outras políticas contam por categoria com o `max_copies` da categoria (teto = tamanho da categoria); grupo exclusivo é global. |
| Acervo | `RelicLoadout` formato 2 (`storage`, `equipped` posicional, `hidden`, `visibility`, `conflict`, `pending`, `format`) | Formato 1 (até 4.17.1) abre com as 3 equipadas em I–III; entradas além de 8 (save adulterado) voltam ao acervo. |
| Dono único | `RelicService` | Equip (−1 = `autoSlot`), unequip, move/troca, absorção, fila pendente, visibilidade, conflito, migração, sincronização. |
| Acervo exclusivo | `RelicItem.inventoryTick` → `RelicService.absorbFromInventory` → `absorb` | Pilha no inventário vai para o cofre; cofre cheio = `pending` (persistida, sem limite, entra sozinha quando há espaço); identidade repetida ganha id novo (rolagens intactas). `deposit`/`withdraw` removidos. |
| Visibilidade | `RelicVisibility` (bits global/primárias/secundárias + bit por slot) + `ConflictMode` (`per_relic`, `shift`, `hide`, `fallback`) | Escolha do dono, filtrada no servidor antes do `VisualSync` (todos os clientes veem igual). Nunca muda jogabilidade (`RelicService.equipped(loadout)` ignora o visual). Pulso de combate de relíquia escondida vira faísca (`RelicClientCache.drainHiddenPulses`). |
| Layout no corpo | `RelicVisualLayout.resolve(requests, mode)` | Primárias têm prioridade sobre secundárias no mesmo âncora; o modo do dono substitui o `visual.conflict` da definição. |
| Teclas | `RelicClient` (5 teclas; a 1ª é `G`) | A N-ésima relíquia equipada **com ativa**, na ordem dos slots (slots sem ativa não gastam tecla). |
| Status | `RelicStatusProvider` | Origem "Relic · Primary I" / "Relic · Secondary iv" (slot real, vazios contam). |
| Rede | `RelicNetworking.ActionRequest(action, instance, slot, arg)` | MOVE: `slot` = destino, `arg` = origem; VISIBILITY: `arg` = bit; CONFLICT: `arg` = ordinal. Só intenção. |
| UI | `client.holo.RelicsView`, `ui.arcane.RelicLayout` | Placas primárias (32 px) + faixa secundária (24 px) com numerais e cabeçalho de grupo; olho por grupo, por slot e global; botão de conflito; filtro "Slot / material"; materiais só de criação inspecionáveis sem Equip/Abilities; Equip automático + botão da outra categoria. Tudo da 4.17.1 mantido (busca, favoritas, comparação, vitrine 3D, temas). Kit de assets **não** regenerado. |

## 2. Relatório de migração (4.17.1 → 4.18.0)

Automática, no login (`RelicService.migrateLoadout`, idempotente), com uma linha no log e mensagem ao jogador quando
algo mudou:

- **Formato:** acervo formato 1 → 2. As três equipadas ficam nos primários I–III, mesma ordem, mesmos bits de
  `hidden`. Secundários começam vazios. Visibilidade = tudo visível; conflito = `per_relic`.
- **Identidade:** cópias com o mesmo `instanceId` dentro do acervo (equipadas + cofre + fila) → a segunda ganha id
  novo; semente, rolagens, XP e cosméticos intactos (aviso no log com os dois ids).
- **Categoria:** equipada num slot que a definição não permite mais → primeiro slot permitido livre, senão cofre/fila.
  Tipo desconhecido (pacote desligado) fica onde está.
- **Inventário:** pilhas de relíquia no inventário comum (saves da 4.17 ou `relic item`) → acervo exclusivo (cofre ou
  fila).
- **Nada é apagado ou sorteado de novo.** Acervo acima da capacidade (config reduzida) continua inteiro; só não cabe
  mais nada até liberar espaço.
- `/respectcraft relic migrate [player]` roda a mesma rotina sob demanda e imprime o relatório
  ("N equipped kept in primary I-III; N moved from the inventory, N relocated, N duplicate identities re-identified,
  N pending").

Saves sem acervo de relíquias não são afetados. Recomende backup antes de atualizar (como sempre).

## 3. Comandos de desenvolvimento (`/respectcraft relic …`)

| Comando | Uso |
|---|---|
| `loadout [player]` | Formato, visibilidade, conflito, pendentes e cada slot ("primary I: …", "secondary iv (hidden): …"). |
| `storage [player]` | Cofre com classificação e "(not equippable)"; pendentes. |
| `equip <n.º no cofre> [slot 1-8]` / `unequip <slot>` | Sem slot = Equip automático (`autoSlot`). |
| `move <from 1-8> <to 1-8>` | Move/troca validando as duas categorias. |
| `visibility all\|primary\|secondary\|slot <1-8>` | Alterna para quem executa. |
| `conflict per_relic\|shift\|hide\|fallback` | Modo de conflito de quem executa. |
| `migrate [player]` | Migração sob demanda + relatório. |
| `item <id>` | Gera uma pilha física (testa a absorção pelo inventário). |
| `combo <n> [player]` | Preenche os 8 slots com definições que cada categoria aceita. |
| `clear confirm [player]` | Limpa cofre, equipadas e fila (permissão 2). |

Os outros (`give`, `givepack`, `giveall`, `populate`, `demo`, `look`, `assets`, `packs`, `report`, `validate`) seguem
como na 4.17/4.17.1. Fixtures de material: `respectcraft:dev/materials/{starlit_shard,ember_fragment,binding_catalyst,volt_coil}`
(`dev_only`): fragmento só secundário, material funcional, catalisador de fusão (não equipa) e material de criação.

Pacote experimental: `teacup`, `wick` e `moth` passaram a só secundário e `aeon_prism` a só primário (override em
`relic_packs/experimental/pack.json`, regerado pelo importador; `source/` intocado). O pacote continua desligável.

## 4. Validação

- `./gradlew build` OK; `bash .github/scripts/server-smoke-test.sh` OK ("RespectCraft self-test: OK", 27 definições, 1
  pacote).
- `RelicSelfTest`: 8 slots e categorias, atalho/objeto `equip`, empilhamento e condições por categoria, `autoSlot`
  (categoria no limite é pulada), `canMove`, classificações (`crafting_material`/`fusion_catalyst` recusados), Codec do
  acervo (3 equipadas antigas → I–III, formato 1→2, 10 equipadas adulteradas → 2 no cofre), `pendingToStore`,
  `withInstanceId` (rolagens iguais), visibilidade (`equipped` = 8 com `HIDE_ALL`), conflitos `HIDE`/`SHIFT`/`PER_RELIC`,
  8 relíquias flutuantes, teclas. `ArcaneSelfTest`: layout da faixa secundária e campos de `ActionRequest`.
- Ferramentas: `make_content.py --check`, `import_kit.py --check`, `import_pack.py relic_packs/experimental --check`,
  `make_relic_assets.py --check`, `bbsync.py`, `make_sigils.py --check`, `make_icons.py --check` — todos OK. `en_us.json`
  mantém a ordem (bloco Anomalous gerado no fim).
- Cliente real (Xvfb, servidor dedicado, 1280×720): pilha no inventário absorvida com a mesma identidade; 8/8 equipadas;
  material só de criação inspecionado sem ações; só-secundária recusada com secundários cheios; olho do grupo secundário
  esconde/mostra no corpo; WORLD e SCREEN; **dois clientes**: o outro jogador vê as 8 relíquias, o "esconder tudo" e o
  modo de conflito `hide`.

Evidências em [`docs/evidencias/stage4_18_0/`](../evidencias/stage4_18_0/):

| Arquivo | O que mostra |
|---|---|
| `01_screen_relics_8_slots.jpg` | SCREEN: placas I–III, faixa i–v, olhos, filtro "Slot / material", 8/8 equipadas. |
| `02_screen_crafting_material_inspect.jpg` | Material só de criação inspecionado, sem Equip/Abilities (captura antes do ajuste final de rótulos). |
| `03_screen_secondary_only_full.jpg` | Relíquia só secundária com Equip desativado (secundários cheios; captura antes do ajuste final de rótulos). |
| `04_secondary_group_hidden.jpg` / `05_secondary_group_shown.jpg` | Olho do grupo secundário: só as primárias no corpo × todas. |
| `06_world_relics_inspect.jpg` | WORLD: vitrine 3D à esquerda, chip de categoria na ficha. |
| `07_multiplayer_8_relics_seen_by_other.jpg` | Segundo cliente vendo as relíquias da Ana. |
| `08_multiplayer_hide_all_seen_by_other.jpg` | "Esconder tudo" da Ana visto pelo outro cliente. |
| `09_multiplayer_conflict_hide.jpg` | Modo de conflito `hide`: o peito disputado fica com uma peça só. |

## 5. Limitações e próximos passos

- Rolar a roda numa placa com lista rola a lista (comportamento da 4.15.1); no modo mundo, troque de seção pelos chips.
- A fila pendente não tem limite (decisão: nunca descartar); um acervo muito grande só pesa no `LoadoutSync`.
- Teclas: cinco; com mais de cinco ativas equipadas, as excedentes só por clique na seção Relics.
- `material` (tags/set) e `fusion_catalyst` são só dados/pontos de extensão: nenhuma receita, Forge ou fusão (4.18.2).
- Sem balanceamento das categorias (primária forte × secundária leve é tendência de autoria, não regra).
- Capturas 02 e 03 são de antes do ajuste final de rótulos (botão "Equip" + botão da categoria); o comportamento é o
  mesmo.

## 6. Ids persistentes

Novos e estáveis: campos do acervo `visibility`, `conflict`, `pending`, `format`; campos de definição `equip`, `kind`,
`material`; valores de `RelicSlotCategory` (`primary`, `secondary`), `RelicKind` e `ConflictMode`; ids
`respectcraft:dev/materials/*`. Aposentados (não reutilize): `respectcraft_special_defeats` (persistentData),
`respectcraft:defeat_count_sync`, `respectcraft:defeat_icons`. Nenhum id existente foi renomeado.
