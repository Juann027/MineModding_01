# Handoff — Etapa 4.14: Core Rebirth

**Objetivo:** tornar o RespectCraft um RPG independente de conteúdo adulto, preservando arquitetura, progressão,
combate e sistemas existentes. O conteúdo adulto será um **addon opcional separado** (não implementado aqui).

**Arquivo do código removido:** histórico do Git. O último estado com o conteúdo adulto é o commit `b05530f`
(merge da Etapa 4.13.2 na `main`); um futuro addon pode partir dele (`git show b05530f:<caminho>`).

## 1. Removido do Core

| Sistema | O que saiu |
|---|---|
| Necessidades | `Need.COOM`, `Need.BLADDER` (`bexiga`), `Need.BOWEL` (`intestino`), regras de acúmulo, "acidentes", alívio, penalidades, avisos; config `respectcraft-needs-server.toml` (`NeedsConfig`, só tinha a taxa do Coom) |
| Itens | `penico` (`ChamberPotItem`), `laxante_industrial`, `antidiarreico`, `cha_diuretico`, `afrodisiaco_misterioso`, `pilula_azul` (modelos, texturas, efeitos em `NeedEffects`, gerador em `tools/gen_ui_textures.py`) |
| Sons | `needs.accident`, `needs.relief` |
| Habilidades | `sobrevivencia/bexiga_de_aco`, `sobrevivencia/intestino_preso` (ícones `penico`, `cus`); `sertanejo` agora depende só de `vacinado` |
| Traços | `heavy_loader`, `loadless`, `hung`, `tiny_dick`, `fertile`, `infertile` (categorias Load, Endowment, Fertility) |
| Specialities | as 15 de fetiche (enum `Speciality`), raridade `BONER` |
| Contador de derrotas | ícones 🍆💦 da fonte `respectcraft:defeat_icons` → caveira + espadas (mesma mecânica, mesmo dado salvo) |
| Textos | chaves de idioma de tudo acima; descrições de consumíveis que citavam bexiga/Coom |

Dependências verificadas antes da remoção: HUD/painel Body & Traits/menu K (medidores e ícones por necessidade),
`SkillEffect.needRate` (habilidades e traços), `NeedEffectDef` (ritmos), `ModItems`/aba criativa, `ModSounds`,
seção Body do menu (ícone `penico` → `vacina`), `SelfTest`, teste de fumaça, `tools/gen_ui_textures.py`.

## 2. Preservado

Atributos, roleta (mecânica, chances, novo giro, `requestId`, protocolo), Skill Trees e `SkillEffect` (inclusive
`NEED_RATE`, genérico), Emoção + infraestrutura de necessidades e consumíveis (`NeedEffectDef`/timeline/ritmos),
finalizações e execuções reais, incapacitação/recuperação, contador de derrotas (mecânica e `respectcraft_special_defeats`),
animações sincronizadas, rig, Body Layers (o busto da variante feminina é geometria de corpo, não conteúdo adulto),
chefes, avisos, caça a recompensa, Custom Rig Framework, kits, Inverted Realm, Calamidade_Awakening, multiplayer.
Sem dependências novas ou atualizadas.

**Não existem no repositório** (nada a converter): Quest Engine, moedas/custos de spin, níveis/fórmulas por
Speciality. A roleta não cobra nada; "progressão" = pontos de habilidade por nível de XP (inalterado).

## 3. Elements (antigo sistema de Specialities)

- `profile.Element` (record puro: id `namespace:path`, `ElementRarity`, cor do ícone provisório, elegibilidade) e
  `profile.Elements` (registro + `catalog()`); `ElementCatalog` (catálogo por raridade, usado pelo sorteio e pelos
  testes); `ElementRarity` (COMMON…**MYTHIC**, mesmas chances 41,5/25/20/10/3/0,5; `byId("boner")` → MYTHIC);
  `ElementOdds`, `ElementRoll` (`NO_ELEMENT_IN_RARITY`, nunca redistribui), `ElementConfig`
  (`respectcraft-element-server.toml`, seção `element_rarity`).
- 18 Elements: Common Fire, Water, Earth, Ice · Uncommon Lightning, Crystal, Poison · Rare Blood, Redstone, Light ·
  Epic Sculk, Wither, Ender · Legendary Shadow, Gravity, Dragon · Mythic Void, Time.
- **Addons:** `Elements.register(Element.of("meuaddon:storm", ElementRarity.RARE, 0xFF5577FF))` no construtor do mod,
  nos dois lados; o sorteio lê `Elements.catalog()` (sem lista fixa). Habilidades, atributos e progressão de addons
  usam os registros que já existiam (`Skills.register(SkillDef)`, `SkillEffect`, `NeedEffects`/necessidades,
  `Finishers`, eventos `FinisherSessionEvent`, `BossDefeatEvent`, `HoloNoticeEvent`, `BossExecutionCheckEvent`).
- Rede: `ElementOddsSync` (id `respectcraft:element_odds_sync`); ficha leva também `element_migration`.
- Interface: seção **Element** do menu K, roleta, painel Body & Traits; nome/descrição em `element.<ns>.<path>`;
  ícone provisório = quadrado na cor do Element. Comando `/respectcraft element list|odds|simulate`.
- Nenhuma habilidade elemental foi implementada.

## 4. Migração (`profile.CoreRebirthMigration`)

Na leitura do Codec da ficha (idempotente; a ficha volta a ser gravada já migrada):

1. `birth_speciality`/`current_speciality` antigos → `element_migration` = **raridade** da Speciality antiga
   (id desconhecido → `any` = chances normais). Nenhum fetiche é associado a um Element específico.
2. No login, antes de sincronizar, `ProfileService.resolveElementMigration` sorteia no servidor um Element elegível
   **da mesma raridade** e grava só isso (`withMigratedElement`: atributos, traços, habilidades, pontos, nível,
   novo giro e `rollCount` intactos) e avisa o jogador (`msg.respectcraft.element.migrated`). Sem Element na raridade
   ou exceção: continua pendente, com log; o login nunca falha.
3. Habilidades removidas saem e devolvem o custo (1 e 2 pontos).
4. Traços removidos viram `average`.
5. `Needs`: campos `bexiga`, `intestino`, `coom` de saves antigos são ignorados e não voltam a ser gravados.
6. Efeitos ativos de consumíveis removidos são descartados pelo `NeedsService` (já era a regra).
7. Itens removidos somem dos mundos (registry). Configs antigas ficam no disco sem uso.

Testes: `SelfTest.coreRebirthMigration` (ficha 0.5.7 com Speciality legendary, habilidades e traço removidos;
idempotência; rede; cada raridade; origem social; dados corrompidos), mais os testes de necessidades/Elements.

## 5. Limitações

- Elements sem arte (ícone por cor) e sem habilidades.
- Ficha com migração pendente mostra "não nascido" no cliente até o login concluir (instantes; resolvida no login).
- Um Element de addon removido fica guardado na ficha como id desconhecido (sem crash; aparece sem Element).
- Handoffs anteriores continuam citando o conteúdo removido (históricos).
- Testes com clientes reais não foram repetidos (mudança de UI pequena: troca de textos, ícone por cor).
