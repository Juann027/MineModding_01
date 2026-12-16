# Handoff — Etapa 4.14.1: Core Rebirth, Final Cleanup

Continuação da Etapa 4.14 (`HANDOFF_STAGE4_14_CORE_REBIRTH.md`), na mesma branch. Objetivo: tirar do Core os últimos
restos do sistema antigo (Birth Traits, elegibilidade por corpo, Hidratação/Energia) e documentar como um **addon
adulto opcional** poderá recuperar o que saiu, sem que o Core dependa dele.

## O que saiu do Core

| Removido | Onde estava | Commit com o código antigo |
|---|---|---|
| **Birth Traits** (`HIGH_ENDURANCE`, `LIMP`/Short of Breath, `AVERAGE`/Perfectly Average), categorias, polaridades, pesos, sorteio no nascimento e no novo giro | `profile/BirthTrait.java`; `BirthRoulette.Result.traits`; `CharacterProfile.traits`/`birthTraits()`/`withTraitsCoherentWith`; campo `birth_traits` | `581dff9` |
| **Elegibilidade por sexo/corpo** (`BirthTrait.Body`, `BirthTrait.Eligibility`) para traços **e** Elements | `Element.eligibility`/`eligibleFor`; `ElementCatalog.eligible(rarity, body)`; parâmetro `body` de `ElementRoll`/`BirthRoulette.roll`; `ProfileService.body`/`onBodyChanged` | `581dff9` |
| **Acoplamento Character Creator → ficha** (trocar o corpo reescrevia traços não confirmados) | `CharacterAppearanceService.save` → `ProfileService.onBodyChanged` | `581dff9` |
| Traços na interface: roleta (janela e tela de reserva), Overview, Body, fita do Hub, painel do inventário; dicas, classificação e chaves `gui.respectcraft.trait.*`/`trait.respectcraft.*` | `client/holo/{RouletteView,OverviewView,BodyView,HoloNav}`, `client/roulette/BirthRouletteScreen`, `client/hud/BodyStatusInventoryPanel`, `en_us.json` | `581dff9` |
| Fontes de efeito `trait/<id>` no `SkillService` | `SkillService.sources/allSources` | `581dff9` |
| **Hidratação e Energia** (inativas desde a 4.5) | `Need.HYDRATION/ENERGY`, campos de `Needs`/`NeedsDelta`, `NeedsDelta.activeOnly`, `HudMeters`, deltas dos consumíveis | `581dff9` |
| `SkillEffect.Kind.NEED_RATE`, `SkillEffect.needRate`, `SkillService.needRate` (ninguém o lia) e os efeitos de ritmo de `cantil`, `rede`, `sertanejo`, `rolezinho` | `skill/` | `581dff9` |
| Ritmos de consumíveis (`NeedEffectDef.rates`, `Builder.rate`, `NeedEffectTimeline.rateActive/combinedRate`; nenhum consumível nem serviço os usava) | `needs/` | `581dff9` |
| `Need.active()` e `Need.highIsGood()`, `NeedsRules.URGENT` (só serviam a necessidades "cheio = urgente", todas removidas) | `needs/` | `581dff9` (o ramo "urgente" vinha de Bexiga/Intestino: `b05530f`) |

Conteúdo adulto removido na 4.14 (Coom, Bexiga, Intestino, penico, consumíveis ligados, Specialities de fetiche,
traços adultos, ícones): código, assets e documentação no commit **`b05530f`** (último da `main` antes do Core Rebirth).
Lista de arquivos apagados: `git show --stat --diff-filter=D 5169eed`.

Revisão de sobras adultas: nenhuma outra mecânica adulta ficou no Core. O que ainda cita esses nomes é **só leitura de
saves antigos** (`CoreRebirthMigration`: ids de Speciality como alias de raridade, habilidades removidas com reembolso;
`ElementRarity`: alias `boner`) e os testes dessa migração no `SelfTest`. O teste `coomAndEffects` foi renomeado
`consumableEffects`. Nada foi mantido "renomeado".

## O que o Core faz agora

- **Roleta:** sorteia só o Element (raridade primeiro, uniforme dentro dela) e os seis atributos. Novo giro (1),
  confirmação, `requestId`, odds do servidor e roda: iguais à 4.14.
- **Elements:** os 18, as raridades, as chances e o registro aberto (`Elements.register`) não mudaram. `Element` agora é
  `(id, rarity, color)`: **todo Element é acessível a qualquer corpo**.
- **Character Creator:** Body, Hairstyle e Hair Color continuam; salvar a aparência não mexe mais na ficha.
- **Necessidades:** só a Emoção (`humor`). Consumíveis continuam (os nove), agora só com Emoção + buffs; o Café
  Extraforte, que só mexia em Energia/Hidratação, ficou com Pressa + Velocidade e a recarga.
- **Habilidades:** as 16 continuam. **`sobrevivencia/cantil` (Canteen) e `sobrevivencia/rede` (Porch Hammock) ficaram
  sem efeito** (só mexiam em Hidratação/Energia). Continuam compráveis como degraus da árvore e a dica mostra
  "No effect yet." — decisão do dono: dar efeitos novos, trocar o custo ou removê-las (com reembolso pela
  `CoreRebirthMigration`, como `bexiga_de_aco`). `sertanejo` e `rolezinho` perderam só a parte legada.
- Seção do menu K e painel do inventário: "Body & Traits" → **"Body & Status"** (id da seção, `BODY`, igual).

## Saves (compatibilidade)

- `birth_traits` não é mais declarado no Codec da ficha: o campo de saves antigos é **ignorado** e some na próxima
  gravação. **Nada é sorteado** por causa disso: Element, atributos, habilidades, pontos, nível recompensado e novo
  giro ficam idênticos (teste `birthTraitsDiscarded`).
- `hidratacao`/`energia` em `respectcraft:needs`: ignorados na leitura e não regravados (teste `consumableEffects`).
- A migração de Speciality da 4.14 (sorteio do Element **da mesma raridade** no login) continua igual; ela já existia e
  só vale para fichas com Speciality pendente.
- Pacote da ficha (`CharacterProfile.STREAM_CODEC`) e de `Needs` mudaram de formato: servidor e clientes na **mesma
  versão** (como sempre).
- Ids aposentados (não reutilize): traços `high_endurance`, `limp`, `average`; campo `birth_traits`; necessidades
  `hidratacao`, `energia`; `SkillEffect.Kind.NEED_RATE`.

## Guia de extração para o addon adulto (futuro; não implementado)

Regra: **o addon depende do Core, nunca o contrário.** O Core funciona inteiro sem ele e não guarda ganchos ocultos.

### Onde buscar o código antigo

```bash
git show b05530f:src/main/java/com/respectcraft/profile/Speciality.java
```

```bash
git show 581dff9:src/main/java/com/respectcraft/profile/BirthTrait.java
```

- `b05530f`: Coom/Bexiga/Intestino (`Need`, `Needs`, `NeedsRules`, `NeedsConfig`), `ChamberPotItem`, os seis
  consumíveis adultos (`NeedEffects`, modelos e texturas), Specialities (`Speciality*`, `Specialities`), traços
  adultos, habilidades `bexiga_de_aco`/`intestino_preso`, ícones e textos (`en_us.json`), handoffs 4.5–4.7.
- `581dff9`: Birth Traits com elegibilidade por corpo (`BirthTrait`), `withTraitsCoherentWith`, UI dos traços,
  Hidratação/Energia inativas, `NEED_RATE` e ritmos de consumíveis.

### Pontos de integração que o Core já oferece

| Precisa de | API do Core (pública hoje) |
|---|---|
| Elements próprios na roleta | `Elements.register(Element.of("ns:id", raridade, cor))` no construtor do mod, nos dois lados; nome em `element.<ns>.<path>` |
| Habilidades | `Skills.register(SkillDef)` com `SkillEffect` (`ATTRIBUTE_ADD`, `ATTRIBUTE_MULTIPLY`, `MOOD_BONUS`, `FINISHER`, `VISUAL_FX`); aplicadas por `SkillService` |
| Peças de corpo/visuais do jogador | `BodyLayers.register(BodyLayerDefinition)` (cliente) |
| Reagir a finalizações | `FinisherSessionEvent` (início/fim, `getOutcome()` = `SUCCESS`/`CANCELLED`/`FAILED`), `BossDefeatEvent`, `BossExecutionCheckEvent` (só recusa) |
| Animações do jogador | `PlayerAnimationService` + `PlayerAnimationEvent` |
| Avisos na tela | `HoloNotices` (API) e `HoloNoticeEvent` (cancelável) |
| Contador de derrotas | `DefeatCounter.get/increment` (dono único; o addon lê/escuta, não cria contador paralelo) |
| Dados próprios do jogador | attachments **do addon** (namespace dele), nunca campos novos nos Codecs do Core |

### O que o addon precisaria e o Core **não** oferece (decidir na etapa do addon)

1. **Necessidades extras (Coom, Bexiga, Intestino):** `Need`, `Needs` e `NeedsDelta` são fechados (enum/records). O
   addon deve ter o **próprio** attachment de medidores, serviço e HUD; ou o Core ganha um registro genérico de
   medidores (mudança no Core, pedida explicitamente e sem nada adulto).
2. **Consumíveis do addon:** `NeedEffects.register` é privado e `NeedsDelta` só tem a Emoção. Consumível que só mexe
   na Emoção pode usar `ConsumableItem` se o registro virar público; os que mexem em medidores do addon ficam no addon.
3. **Traços de nascimento:** o Core não sorteia traços. O addon pode sortear os dele ao ouvir a confirmação do
   nascimento — hoje **não há evento** para isso (candidato: um `BirthRolledEvent`/`BirthConfirmedEvent` genérico
   disparado por `ProfileService.roll/confirm`). Elegibilidade por corpo seria do addon, lendo
   `CharacterAppearanceService.get(player).bodyType()`.
4. **Specialities:** se o addon quiser reintroduzi-las, que sejam dele (registro próprio) ou Elements registrados por
   ele; o sorteio do Core escolhe raridade e depois Element, sem filtro por corpo.
5. **Efeitos de traço/necessidade em atributos:** `SkillService` só lê habilidades compradas. Fontes externas de
   modificadores exigiriam uma API pública de fontes no Core (genérica).

## Arquivos tocados

`profile/{Element,ElementCatalog,ElementRoll,BirthRoulette,CharacterProfile,CoreRebirthMigration,ProfileService}`,
`profile/BirthTrait.java` (apagado), `character/CharacterAppearanceService`, `skill/{Skills,SkillEffect,SkillService}`,
`needs/{Need,Needs,NeedsDelta,NeedsRules,NeedsService,NeedEffects,NeedEffectDef,NeedEffectTimeline,ConsumableItem}`,
`client/hud/{HudMeters,BodyStatusInventoryPanel}`, `client/holo/{RouletteView,OverviewView,BodyView,HoloNav,SkillsView}`,
`client/roulette/BirthRouletteScreen`, `command/RespectCraftCommands`, `selftest/SelfTest`, `en_us.json`,
`neoforge.mods.toml` (descrição), `.github/release-notes.md`, `CLAUDE.md`, `AGENTS.md`, `README.md`, `docs/ROADMAP.md`,
`docs/handoffs/README.md`.

## Validação

- `./gradlew build`: OK.
- `bash .github/scripts/server-smoke-test.sh` (servidor dedicado, `/respectcraft selftest`, catálogos): OK.
- Sem teste com clientes reais nesta etapa: a mudança de interface é remoção de blocos de texto (os layouts restantes
  são os mesmos). Conferir na próxima sessão com cliente: roleta (janela), Overview, Body & Status e painel do
  inventário na menor GUI.
