# Handoff — Etapa 4.16: Elemental Skill Framework

**Branch:** `claude/exciting-bardeen-vofs4w` (base `7efe662` — Arcane Interface Redesign 4.15.1)
**Status:** Implementado e validado (`./gradlew build` + `server-smoke-test.sh` com `/respectcraft selftest`).

---

## O que foi construído

### 1. Arquitetura Dual Element & Substituição com Reembolso Atômico (`com.respectcraft.profile`)
- **`ElementSlot`** (`PRIMARY`, `SECONDARY`), **`ElementSlotState`** (`element`, `skills`, `invested`) e **`ElementLoadout`** (`secondaryUnlocked`, `primary`, `secondary`, `equipped[3]`, `finisher`).
- **`CharacterProfile`**: campo opcional `elemental` no `CODEC` e no `STREAM_CODEC` (totalmente compatível com saves anteriores à 4.16 via `ElementLoadout.bind`).
- **Substituição atômica** (`CharacterProfile.replaceElement` + `ProfileService.replaceElement`):
  - Remove todos os nós da árvore substituída e reembolsa **100%** dos Skill Points efetivamente pagos (`invested`).
  - Limpa ativas equipadas e finalização escolhida da árvore substituída; cancela conjurações em andamento e limpa cooldowns via `ActiveSkillService.onElementReplaced`.
  - Preserva atributos, XP, nível, habilidades convencionais, `birthElement` e o outro espaço elemental intactos.
  - Pedidos repetidos ou com o mesmo Element retornam `SAME_ELEMENT` com 0 reembolso (resistente a duplicação).
  - Duplicar o mesmo Element nos dois espaços retorna `DUPLICATE_ELEMENT`.
  - Espaço secundário inicia trancado (`secondaryUnlocked = false`); nenhum progresso de Elements abandonados é armazenado.

### 2. Skill Trees Elementais & Evoluções (`com.respectcraft.skill`)
- **`SkillKind`** (`PASSIVE`, `ACTIVE`, `FINISHER`), **`SkillPrerequisite`** (interface extensível para Core e addons), novos `SkillEffect.Kind.PASSIVE` e `SkillEffect.Kind.ACTIVE_SKILL`.
- **`SkillDef`**: suporte a árvores elementais (`elementId`, `replaces`, `prerequisites`, `SkillDef.elemental(...)` builder) preservando integralmente as 16 habilidades convencionais (`SkillBranch`).
- **`Skills`**: `ofElement(elementId)`, `conventional()`, `purchaseBlocker(def, profile, level)`, `effectiveSkills(profile)` / `supersededIds(...)` / `replacedBy(...)` e validação de árvores elementais + `replaces` em `Skills.validate()`.
- **`SkillService`**: compra em árvore convencional ou elemental (com auto-equip em espaço ativo livre / seleção inicial de finalização) e modificadores com namespace completo.

### 3. Passivas Condicionais Orientadas a Eventos (`com.respectcraft.skill.passive`)
- **`PassiveStacking`** (`HIGHEST`, `ADDITIVE`, `MULTIPLICATIVE`, `OVERRIDE`), **`PassiveRules`** (regras puras de combinação e resolução de fogo), **`PassiveDef`**, **`PassiveEffects`** (registro aberto) e **`PassiveService`** (`LivingIncomingDamageEvent`, sem custo por tick).
- Proteção contra loops de cura (`ThreadLocal` de reentrância + cadência mínima `ABSORPTION_COOLDOWN_TICKS = 10` ticks).

### 4. Motor de Habilidades Ativas (`com.respectcraft.skill.active` + `com.respectcraft.fx.SkillFx`)
- **`ActiveSkillDef`**, **`ActiveSkills`** (registro aberto), **`ActiveSkillRules`** (regras puras), **`ActiveSkillTargeting`** (`SELF`, `LINE_OF_SIGHT`, `CONE`, `RADIUS_AOE`, respeitando PvP e sessões de finalização) e **`ActiveSkillService`** (autoritativo no servidor: cooldowns individuais, timeline, animações via `PlayerAnimationService`, VFX via `SkillFx` no Calamidade_Awakening, cancelamento seguro em morte/dano/finalização/troca de Element/dimensão/logout/shutdown).
- Rede (`GameplayNetworking` protocolo `"6"`): `EquipActiveSkillRequest`, `SelectFinisherRequest`, `CastActiveSkillRequest`, `ActiveSkillStateSync` + `ActiveSkillClientCache` + teclas `V`/`G`/`B` (`client.skill.ActiveSkillKeybinds`).

### 5. Finalizações Elementais (`com.respectcraft.finisher` + `FinisherTestMechanic`)
- `FinisherDef.requiredElement` (`withElement(...)`), `Finishers.meetsRequirements(...)` e `Finishers.pickFor(...)` com suporte a Element equipado e finalização elemental preferida.
- `FinisherTestMechanic` recusa finalizações elementais sem Element/habilidade antes de palco/animação/trava e cancela conjurações ativas ao iniciar cena. Finalizações convencionais permanecem independentes.

### 6. Primeiro Exemplo Funcional — Fire (`ElementalSkills`, `PassiveEffects`, `ActiveSkills`, `Finishers`)
- **Heat Resistance** (`respectcraft:element/fire/heat_resistance`, Passiva, custo 1): reduz em 50% dano de fontes de fogo (`DamageTypeTags.IS_FIRE`).
- **Flame Absorption** (`respectcraft:element/fire/flame_absorption`, Passiva evolutiva, custo 2, requer e substitui Heat Resistance): cancela dano de fogo aplicável e converte em cura sem aplicação simultânea nem loops.
- **Flame Burst** (`respectcraft:element/fire/flame_burst`, Ativa, custo 2): cone frontal de fogo (5 s cooldown, timeline 12 ticks, `PlayerAnimations.PUNCH`, `SkillFx.FLAME_BURST_FX`, dano + ignição).
- **Inferno Verdict** (`respectcraft:element/fire/inferno_verdict` → `respectcraft:inferno_verdict`, Finalização demonstrativa, custo 3): exige Fire equipado + habilidade desbloqueada.

### 7. Arcane Interface (Menu K)
- `SkillsView`: preserva integralmente o visual 4.15.1; exibe aba do Element equipado (e do secundário somente quando liberado), diferencia visualmente Passivas, Ativas (losango dourado + selo de slot `1/2/3`) e Finalizações (duplo losango ametista + selo `F`), mostra evolução (`↑` / "Replaces" / "Evolved into") e permite clicar em nós comprados para equipar/selecionar. Nenhum controle de funcionalidade late game bloqueada é exibido.
- `ElementView`: exibe linha do Element secundário somente quando liberado e preenchido.

### 8. Comandos de Diagnóstico (`/respectcraft admin`)
- `/respectcraft admin element replace <player> <primary|secondary> <element_id>`
- `/respectcraft admin element secondary <player> <true|false>`
- `/respectcraft admin skill_cast <player> <1..3>`

---

## Limitações conhecidas & próximos passos
- Apenas a mini-árvore demonstrativa de **Fire** (4 nós) está populada; os outros 17 Elements mostram o estado vazio estilizado até suas árvores serem projetadas.
- NPC/dimensão de spins adicionais e desbloqueio late game do espaço secundário não foram implementados nesta etapa (API pronta em `ProfileService.replaceElement` e `ProfileService.setSecondaryUnlocked`).
- Fusões elementais e habilidades híbridas não fazem parte desta etapa.
- `Inferno Verdict` reutiliza temporariamente os clips de jogador da Rasteira até animações dedicadas de Fire serem produzidas.

Guia compacto para criação de novos Elements e árvores: [`docs/ELEMENTAL_SKILLS_GUIDE.md`](../ELEMENTAL_SKILLS_GUIDE.md).
