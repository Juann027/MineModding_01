# Handoff — Etapa 4.16.1: Legacy Cleanup & Status Refactor

Base: `0b5270a` (Elemental Skill Framework, 4.16). Branch: `claude/exciting-bardeen-vofs4w`. Sem merge na `main`.

## Resumo

1. **Inventário limpo.** O painel Body & Status ao lado do inventário vanilla saiu (`client.hud.BodyStatusInventoryPanel`
   e o listener de `ScreenEvent` em `RespectCraftClient`). O inventário volta a ser 100% vanilla; nada do mod mexe na
   tela do inventário (compatível com mods de inventário).
2. **Cabelo removido.** Hairstyle e Hair Color saíram do criador (janela `CreatorView` e tela de reserva
   `CharacterCreationScreen`), da aba Character, do rascunho `AppearanceDraft`, das Body Layers (`HairMeshes`,
   `hair_white.png`) e de `CharacterAppearance` (agora `created, bodyType, skinTone, face`). O valor empacotado
   (`respectcraft_character_appearance_v1` em `persistentData` e no pacote) mantém o formato: os bits 8–15 (cabelo/cor)
   são **ignorados** na leitura e gravados como zero. Skin da conta, corpo, rig e animações não mudaram. O bone
   `HairPlaceholder` do geo gerado continua escondido em `PlayerRigModel` (o exportador o mantém no `.bbmodel`).
3. **Emoção removida.** Saíram `needs.Need/Needs/NeedsDelta/NeedsRules`, orbe da tela (`EmotionOrbOverlay`,
   `HudMeters`, `HudStatusClient`), `NeedsSync`, o comando `/respectcraft need`, `SkillEffect.Kind.MOOD_BONUS`, o
   efeito de Emoção de `niobio` e `labia`, o handler "comida vanilla → Emoção" e 27 chaves de idioma. O attachment
   `respectcraft:needs` virou **lápide** (`ModAttachments.RETIRED_NEEDS`): lê o save antigo e não grava nada (evita o
   ERROR de attachment desconhecido; o dado some na próxima gravação). O que não era Emoção continua:
   - consumíveis viraram o pacote `consumable` (`ConsumableEffects`, `ConsumableEffect`, `ConsumableService`,
     `ActiveConsumableEffects`; attachment `respectcraft:need_effects` com o mesmo id/Codec);
   - os pontos de habilidade por nível (`ProfileService.rewardLevels`) seguem no tick de `ConsumableService`.
4. **Ícones do tema antigo** (128 px em `textures/item/skilltree/`) trocados por placeholders neutros de fantasia,
   gerados por `tools/holo/make_icons.py` (`--check` confere):

   | Removido (no histórico do Git) | Problema | Substituto | Usado em |
   |---|---|---|---|
   | `carteira_trabalho` | carteira de trabalho com brasão | `tome` | seção Overview, origem legada Classe Média |
   | `identidade_dinheiro` | documento + cédulas | `scroll` | seção Character, botão editar aparência |
   | `moeda_real` | moeda do real | `prism` | seção Element, origem legada Berço de Ouro |
   | `caveira` | emblema policial | `skull` / `swords` / `shield` | Bounty, Inferno Verdict, padrão do `SkillDef` / aba Combate / Pele Grossa |
   | `pix` | logotipo de pagamento | `mask` | aba Malandragem, Jeitinho |
   | `montanha` | arte parecida com logotipo | `mountain` | Sertanejo, Flame Absorption |
   | `tigrinho` | mascote de marca de apostas | `dice` | Tigrinho |

   Mantidos (neutros ou funcionais): os demais ícones de habilidade, texturas de itens/entidades, fundos da árvore,
   sigilos da Arcane Interface, fontes e recursos elementais. `face_*.png` e `skin_white.png` ainda são lidos pelas Body
   Layers (opções Skin/Face antigas, sempre "conta" desde a 4.8.4-C); não foram apagados.
5. **Body & Status no menu K** (`client.holo.BodyView`), sem Emoção, com quatro blocos e a linha dos espaços
   elementais:
   - **Resistances** (fogo, físico, explosão, queda, outros, geral);
   - **Immunities & Absorption** (+ corações de absorção, invulnerabilidade do criativo);
   - **Passive Effects** (passivas elementais equipadas por espaço, condicionais com `*`, modificadores de atributo da
     ficha e das habilidades agregados por atributo);
   - **Temporary Effects** (efeitos vanilla com duração/nível, efeitos atrasados de consumíveis).
   A Overview mostra as três primeiras linhas. Mesmo conteúdo em `/respectcraft status [player]` (outro jogador exige
   permissão 2).

## Fonte dos valores (nada calculado em paralelo)

- Pacote `status`: `StatusEntry` (linha), `StatusCategory` (+ `Section`), `StatusContext` (ficha, entidade, consumíveis
  pendentes), `StatusProvider`, `StatusProviders` (registro, exceção por provedor vira log único), `StatusRules`
  (precedência e formatação, puras), `CoreStatusProviders` (núcleo).
- Passivas: `PassiveRules.activePassives(profile)` — a mesma lista que o `PassiveService` usa no dano; só habilidades
  efetivas (`Skills.effectiveSkills`: a superada pela evolução some) dos espaços válidos (`ElementLoadout.bind`: Element
  trocado ou espaço travado some). Cada `PassiveDef` descreve a si mesma (`PassiveDef.status(PassiveStatus)`) com os
  auxiliares que o cálculo usa (`PassiveRules.resistanceReduction`, `absorptionHealRatio`). Heat Resistance → "-50%" de
  dano de fogo; Flame Absorption → "absorve e cura 50%" e a resistência some (imunidade > absorção > resistência por
  tipo de dano, `StatusRules.resolve`; "all" não supera grupos específicos).
- Modificadores: `SkillService.modifiers(profile)` — a mesma lista que `refreshModifiers` aplica (atributos de
  nascimento + efeitos de atributo das habilidades efetivas).
- Vanilla: atributos e efeitos do jogador (Fire Resistance → imunidade a fogo, Resistance → -20%/nível geral, Water
  Breathing, Slow Falling, armadura/tenacidade, multiplicador de queda, tempo de queima, knockback de explosão).
- **Addons:** `StatusProviders.register("ns:id", (ctx, out) -> ...)` nos dois lados; passiva nova só precisa de
  `PassiveDef.builder(...).status(...)` (e `.condition(key)` se for condicional). Nada no painel conhece Fire.

## Compatibilidade e saves

- Protocolo de rede `7` (`NeedsSync` saiu; `NeedEffectsSync` → `ConsumableEffectsSync`, mesmo id `need_effects_sync`).
  Cliente e servidor precisam da mesma versão.
- Saves antigos: Emoção descartada pela lápide; cabelo ignorado por máscara; nada de ficha, Element, SP ou árvore muda.
- Ids aposentados (não reutilize): necessidade `humor`, `MOOD_BONUS`, `needs_sync`, bits 8–15 da aparência, os sete
  ícones acima.

## Decisões pendentes do dono

- Seis consumíveis (Água de Coco, Cafezinho, Guaraná, Pão de Queijo, Coxinha, Brigadeiro) ficaram **inertes** (só
  mexiam na Emoção); Chá Calmante ficou só com regeneração. `labia` ficou sem efeito (degrau da árvore, como `cantil` e
  `rede`). O atributo Carisma não tem efeito no Core desde a saída da Emoção.
- Arte final dos ícones (os PNGs gerados são placeholders; trocar a arte mantendo o nome não exige código).

## Limitações

- O painel não soma encantamentos de proteção (Protection/Fire Protection) — o cálculo vanilla não é exposto como
  atributo; aparecem só armadura/tenacidade.
- No cliente só os atributos sincronizados pelo vanilla aparecem (knockback resistance e dano de ataque não são
  sincronizados; o dano de ataque do mod aparece pelos modificadores da ficha).
- `/respectcraft status` no servidor mostra tudo (inclusive atributos não sincronizados).

## Validação

- `./gradlew build` e `bash .github/scripts/server-smoke-test.sh` (`/respectcraft selftest` com o novo
  `StatusSelfTest`: precedência, Heat Resistance antes/depois da evolução, ativa fora das passivas, troca de Element,
  espaço secundário, soma dos modificadores, ficha vazia; lápide da Emoção; aparência com bits de cabelo antigos).
- `python3 tools/holo/make_icons.py --check`.
- Sem teste com cliente real nesta etapa (o render do painel usa só componentes existentes do `HoloCanvas`).
