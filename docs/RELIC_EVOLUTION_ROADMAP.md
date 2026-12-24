# RespectCraft — Relic Evolution Roadmap (Etapas 4.18.x)

Documento de planejamento da evolução do Relic Framework depois da Etapa 4.17. **A Etapa 4.18.0 está implementada**
(seção 1, handoff [`HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md`](handoffs/HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md)); as
Etapas 4.18.1 (maestria), 4.18.2 (Arcane Forge) e 4.18.3 (fusão cinematográfica) estão implementadas (handoffs próprios);
a 4.18.4 continua só planejada. O marco visual **Arcane Onboarding & Elemental UI** (depois da 4.18.0,
só cliente, handoff [`HANDOFF_VISUAL_ARCANE_ONBOARDING.md`](handoffs/HANDOFF_VISUAL_ARCANE_ONBOARDING.md)) não é uma
etapa desta sequência e não renumera nada. Visão geral do projeto: [`ROADMAP.md`](ROADMAP.md) (este arquivo não a substitui). Estado do código:
`CLAUDE.md`. Autoria de relíquias hoje: [`RELIC_DEVELOPMENT_GUIDE.md`](RELIC_DEVELOPMENT_GUIDE.md).

Leia **só a seção da etapa** em que vai trabalhar. Cada etapa, quando começar, ganha handoff próprio em
`docs/handoffs/`.

Legenda de status: **Implementado** (código na `main`) · **Validado** (conferido em teste automático e/ou cliente
real) · **Aguarda aprovação do dono** · **Parcial** · **Planejado** · **Experimental** (conteúdo temporário,
removível).

## 0. Estado atual (base: `main` `ef30e480`, PR #61)

### 0.1 Consolidação

| Item | Status |
|---|---|
| PRs #55 (morango), #56 (Quest Engine/HUD V2), #57 (Time Warp), #58 (Anomalous) | Implementado (merged) |
| PR #59 (Holographic UI Phenomena) | Implementado **pelo PR #61** (commit de consolidação `4d958e2`); o PR #59 continua aberto no GitHub e pode ser fechado como superado (decisão do dono) |
| PR #61 — Etapa 4.17 | Implementado, merged em `ef30e480` |

### 0.2 Etapa 4.17 (handoff [`HANDOFF_STAGE4_17_RELIC_INVENTORY_PACK.md`](handoffs/HANDOFF_STAGE4_17_RELIC_INVENTORY_PACK.md))

| Capacidade | Status | Onde |
|---|---|---|
| Menu K arcano, seção Relics (placa larga, modos mundo e tela) | Implementado · Validado (cliente real) | `client.holo.RelicsView`, `HoloMenu` |
| Inventário gráfico (cofre em grade, filtros, ordem, raridade, rolagem) | Implementado · Validado | `RelicsView` |
| Três encaixes equipáveis (clique, arrasto, segundo clique para substituir) | Implementado · Validado | `RelicRules.EQUIP_SLOTS = 3`, `RelicLoadout` |
| Ícones animados (`.png.mcmeta`) | Implementado · Validado | `RelicIcons` |
| Vitrine 3D giratória (idle, arrasto, enquadramento automático) | Implementado · Validado | `RelicModelPainter`, `RelicAnimator`, `Holo3D` |
| Comparação de duplicatas (▲/▼, "menor é melhor") | Implementado · Validado | `RelicsView` |
| Visual físico no corpo (âncoras, tingimento por máscara) | Implementado · Validado | `client.relic.RelicRenderLayer`, `RelicAnchor` |
| RNG individual por cópia e origem multiversal (texto de dígitos) | Implementado · Validado | `RelicRng`, `RelicInstance`, `RelicOriginDef` |
| Experimental Relic Collection (20 relíquias, 6 `prototype`, 14 `placeholder`) | **Experimental** (`dev_only`; o dono pode remover inteira) | `relic_packs/experimental/` |
| Importador de assets por dados (`--check` no CI) | Implementado · Validado | `tools/relic/import_pack.py` |
| Registro modular por pacotes (desligáveis) | Implementado · Validado | `Relics.packs()`, `RelicPackConfig` |
| Condições de Element | Implementado (um consumidor: Tideglass Vial) | `RelicCondition` |
| Integração Body & Status | Implementado · Validado | `RelicStatusProvider` |
| Render multiplayer (segundo cliente vê as relíquias) | Validado | evidência `13_multiplayer_second_client` |
| Desligar/religar pacote sem perder cópias | Validado (sementes conferidas byte a byte) | evidências `10`/`11` |
| Trocar asset sem perder dados da cópia | Validado | importador + `--check` |
| Relíquia nova sem Java | Validado (21ª relíquia, revertida) | evidência `12` |
| Escala por atributos em stats de relíquia | **Parcial**: stats aceitam `scaling` (Vermilion Oathseed); habilidades/cargas/recargas ainda não passam todas pelo `ScalingRegistry` | `RelicMath`, `scaling` |
| Progressão (XP, níveis, patentes, fontes com limite) | **Parcial**: XP/nível/patentes por cópia existem; sem desbloqueio de habilidade, especialização, evolução visual nem transferência | `RelicProgression`, `RelicProgressionDef` |
| Sinergias | **Parcial**: contrato `RelicSynergy` existe; sem conteúdo real | `RelicSynergy` |

Limitações conhecidas (mantidas): 14 placeholders sem mecânica; números das 6 funcionais provisórios; sem busca por
texto no cofre; âncoras compartilhadas sobrepõem relíquias (só visual); placa compacta no modo mundo; idle só com
keyframes lineares; sem fontes de sobrevivência (loot, chefes, WorldForge); armazenamento atual usa `ItemStack`
(`RelicItem` + Data Component) com depósito/retirada da mão (`RelicService.depositHand`/`withdraw`).

### 0.3 Etapa 4.17.1 — Arcane UI (handoff [`HANDOFF_STAGE4_17_1_ARCANE_UI.md`](handoffs/HANDOFF_STAGE4_17_1_ARCANE_UI.md))

Camada **só visual** já na `main`: kit de pixel art, seis famílias de tema, componentes `ArcaneDraw`, seção Relics com
**busca por texto** no cofre (resolve a limitação acima), prateleira de favoritas (não é tipo de encaixe) e cartões de
habilidade. Nada das etapas 4.18.x foi implementado. As telas novas das 4.18.x (5 secundárias na 4.18.0, Arcane Forge na
4.18.2) devem usar esses componentes e as famílias de tema (`docs/ARCANE_UI_GUIDE.md`), sem UI paralela.

## Diretrizes que valem para todas as etapas 4.18.x

- `RelicService` continua o **único dono** de acervo, equipamento, efeitos, XP e sincronização. Estender, não duplicar.
- Regras puras novas entram no `RelicSelfTest`; ids persistidos (`respectcraft:relics`, campos `storage`/`equipped`/
  `hidden`, `respectcraft:relic`) não são renomeados — mudanças de formato migram na leitura (`RelicMigration`).
- Rolagens nunca são sorteadas de novo fora de regra explícita de receita (4.18.2).
- Qualidade intrínseca (RNG), progressão, escala do jogador, condições e sinergias são **eixos separados** até o valor
  efetivo final (`RelicMath.Breakdown`).
- A view nunca conhece relíquia por id; conteúdo novo = dados.
- Visual nunca muda dado mecânico; cosmético nunca muda gameplay.
- Conteúdo experimental continua removível; nenhuma etapa pode depender da Experimental Relic Collection.

---

## 1. Etapa 4.18.0 — Relic Equipment Expansion

**Status: Implementado** (handoff [`HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md`](handoffs/HANDOFF_STAGE4_18_0_RELIC_EQUIPMENT.md)).

| Capacidade | Status | Onde |
|---|---|---|
| 3 primários (I–III) + 5 secundários (i–v), elegibilidade por definição (`equip`), empilhamento e condições por categoria | Implementado · Validado (`RelicSelfTest`) | `RelicSlotCategory`, `RelicEquipDef`, `RelicRules.canEquip/canMove` |
| Classificação de material separada da elegibilidade (`kind`: complete, functional_material, fragment, crafting_material, fusion_catalyst) + ponto de extensão `material` (tags/set) | Implementado · Validado | `RelicKind`, `RelicMaterialDef`, fixtures `dev/materials/*` |
| Acervo exclusivo: aquisição direta, absorção de pilhas do inventário, fila pendente persistida, identidade repetida re-identificada (rolagens intactas), migração 4.17.1 → 4.18.0 | Implementado · Validado (selftest + servidor) | `RelicService.absorb/migrateLoadout`, `RelicLoadout` formato 2 |
| Visibilidade global/categoria/slot + modo de conflito do dono (todos os clientes) e faísca de combate de relíquia escondida | Implementado · Validado (selftest + dois clientes reais) | `RelicVisibility`, `RelicVisualLayout.resolve(..., mode)`, `RelicClientCache` |
| Cinco teclas de habilidade (N-ésima equipada com ativa) | Implementado | `RelicRules.slotForKey`, `RelicClient` |
| Remoção do contador de derrotas (commit separado) | Implementado · Validado (smoke test) | `FinisherRules.playerVictim`; lista de aposentados no `CLAUDE.md` |
| Seção Relics: placas primárias + faixa secundária, olhos por grupo/slot/global, conflito, filtro de classificação, materiais sem ações de equipamento | Implementado · Validado (cliente real, WORLD e SCREEN) | `RelicsView`, `RelicLayout` |

Decisões tomadas na etapa (delegadas ao implementador pelo roadmap): `withdraw`/`deposit` **removidos** (o acervo é
exclusivo; o comando `relic item` ainda gera uma pilha física para testar a absorção); a fila pendente não tem limite e
nunca descarta; `unique` vale para o equipamento inteiro, as outras políticas contam por categoria; teclas = cinco, pela
ordem dos slots com ativa.

### Decisões do dono (obrigatórias)

- **3 encaixes primários + 5 secundários** (8 equipadas no máximo), no lugar dos 3 atuais.
- Primária tende a efeitos fortes, ativas e mecânicas únicas; secundária tende a passivas e complementos.
  **Tendência, não restrição:** a definição declara a elegibilidade (`primary`, `secondary` ou ambas).
- As duas categorias têm RNG, escala, progressão, visual e política de empilhamento independentes.
- **Classificações independentes** (não misturar categoria de encaixe com tipo de material):
  primária · secundária · relíquia completa · relíquia-material funcional · fragmento · material só de criação ·
  catalisador de fusão. Uma relíquia-material funcional pode ser primária ou secundária e funciona sozinha,
  independentemente de receitas (ex.: seis gemas cósmicas funcionais que, juntas, formam um artefato completo).
  Material só de criação não ocupa encaixe nem tem habilidade.
- **Inventário exclusivo:** relíquias e materiais de relíquia ficam no acervo do menu K, nunca em slots comuns do
  inventário como armazenamento permanente. Representação física no mundo (descoberta) continua possível; a aquisição
  transfere para o acervo, com tratamento seguro de excesso (acervo cheio).
- **Visibilidade cosmética:** global, por categoria (primárias/secundárias), por cópia ou encaixe, e resolução
  configurável de conflitos de âncora. Nunca muda gameplay; feedback essencial de combate permanece.
- **Remover o contador de vítimas/finalizações do jogador** (`DefeatCounter`, plaqueta `DefeatCounterNameplate`,
  persistência `respectcraft_special_defeats`, sincronização). Vai para um addon futuro. **Preservar** o Finisher
  Engine e os eventos genéricos (`FinisherSessionEvent`, `BossDefeatEvent`).

### Pontos de entrada (código existente)

- `relic.RelicRules` (`EQUIP_SLOTS`, `firstFreeSlot`, validação de slot) → modelo de encaixes por categoria.
- `relic.RelicLoadout` (array `equipped`, `hiddenMask` de 3 bits, Codec) → 8 encaixes + migração dos 3 antigos para
  os primários I–III (mesma ordem), `hidden` ampliado; `RelicMigration` para o formato.
- `relic.RelicDefinition` (+ `RelicCodecs`) → campos novos `equip` (categorias elegíveis) e `kind` (classificação de
  material), opcionais com padrão compatível (sem campo = primária+secundária, `complete`).
- `relic.RelicStacking` → política por categoria.
- `relic.RelicService` (`depositHand`, `store`, `withdraw`, `giveNew`, `equip`, `unequip`, `toggleVisual`) →
  aquisição direta no acervo; `withdraw` vira só exportação controlada/debug ou é removido (decisão na etapa);
  migração de pilhas `respectcraft:relic` já em inventários comuns (no login: mover para o acervo, preservando id,
  sementes, rolagens, XP e aparência; excesso → fila pendente persistida, nunca apagar).
- `relic.RelicAcquisition`, `RollRelicFunction` → entregar ao acervo; drop físico só como representação.
- `network.RelicNetworking`/`RelicClientCache` → payload com 8 encaixes + flags de visibilidade.
- `client.holo.RelicsView` → 3 primários + 5 secundários na placa larga (modo mundo compacto).
- `client.relic.RelicRenderLayer`, `RelicVisualLayout` → filtro de visibilidade antes do desenho; orçamento para 8
  artefatos (reaproveitar composições `colorize` em LRU, sem alocação por quadro).
- Teclas por slot em `client.relic.RelicClient` → ativas só onde houver ativa equipada (8 teclas fixas não são
  obrigatórias; decidir layout na etapa).
- Remoção do contador: `testgame.DefeatCounter`, `client.testgame.DefeatCounterNameplate`, referências em
  `FinisherTestMechanic`, `TestGameCommands`, `RespectCraft`, `RespectCraftClient`, `SelfTest`
  (`FinisherRules.countsDefeat`), fonte `respectcraft:defeat_icons`; chave `respectcraft_special_defeats` passa à lista
  de aposentados (não reutilizar). Atualizar `CLAUDE.md`/`AGENTS.md` ("um dono por dado").

### Critérios de aceite

- Saves da 4.17 abrem com as 3 equipadas nos primários I–III, nada perdido; cópias em inventários comuns migram.
- Primária/secundária respeitam a elegibilidade da definição no servidor (recusa com mensagem).
- Visibilidade (4 níveis) não altera stats, efeitos nem cooldowns (`RelicSelfTest`).
- Dois clientes reais veem 8 relíquias e respeitam a visibilidade do dono.
- Contador e plaqueta não existem mais; finalizações e eventos continuam funcionando (smoke test).
- Pacote experimental desligado/religado continua íntegro.

### Adiado (balanceamento/decisão do dono)

Capacidade padrão do acervo com materiais; layout de teclas para ativas; limites por categoria de empilhamento.

---

## 2. Etapa 4.18.1 — Relic Mastery & Progression

Depende de: 4.18.0 (categorias). Auditar e **estender** `RelicProgression`/`RelicProgressionDef` (já há XP por cópia,
curva, patentes, fontes com `cooldownTicks`/`capPerMinute` e guarda contra recursão), sem reescrever.

> **Estado (consolidada na `main` pela Etapa 4.18.1.1, sem release; `mod_version` 0.6.0):** implementada como framework, com fixtures
> provisórias `respectcraft:dev/mastery/*` (pacote `mastery_dev`). Handoff
> [`HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md`](handoffs/HANDOFF_STAGE4_18_1_RELIC_MASTERY_PROGRESSION.md)
> (esquemas, anti-exploit, contratos da 4.18.2, validação). Tudo do "Planejado" abaixo existe; o "Adiado" continua
> adiado (curvas/tetos de produção, economia de transferência e de duplicatas, respec pago).

### Planejado

- XP e nível por cópia (existe), fontes configuráveis (existe; ampliar catálogo), patentes opcionais (existe).
- Desbloqueio de habilidades por nível; modificação progressiva de habilidades; caminhos de especialização;
  evolução visual opcional (troca de variante/emissiva por nível, sem PNG por cópia); limites configuráveis.
- Anti-exploit: limites por minuto (existe), sem XP de dano a si/aliados/fixtures, sem XP de efeitos de relíquia
  (existe), sem XP em loops de spawner/afk (regra na etapa).
- Progressão opcional: relíquia sem bloco `progression` continua válida.
- **Qualidade intrínseca × progressão separadas:** relíquia nova de alta qualidade e relíquia desenvolvida de baixa
  qualidade precisam ter valor. Preparar (sem finalizar economia) transferência de XP e uso de duplicatas.

### Attribute Scaling (canônico: `scaling`, guia [`ATTRIBUTE_SCALING_GUIDE.md`](ATTRIBUTE_SCALING_GUIDE.md))

- Toda propriedade mecânica de relíquia elegível a escala: percentuais, multiplicadores, valores fixos, inteiros,
  durações, recargas, custos, cargas, número de alvos, chances de ativação e propriedades arbitrárias de habilidade.
- Qualquer atributo influencia qualquer propriedade; relações crescentes e decrescentes, não lineares, vários
  atributos, condições e limites (`ScalingFormula`, `ScalingCondition`, min/max obrigatório com termos).
- Nada fixo no Core (Força ≠ único atributo de dano, Inteligência ≠ único de magia).
- Novo dono `RELIC` em `ScalingRegistry` (hoje SKILL/PASSIVE/ACTIVE/FINISHER); ativas fixam na ativação
  (`ScalingSnapshot`), passivas leem `DYNAMIC` pelo `ScalingCache`.
- Ordem do valor efetivo (exibida em camadas na aba Stats): rolagem intrínseca → progressão → escala do jogador →
  condições → sinergias → limites → valor final (`RelicMath.Breakdown`, `ScalingText`).

### Critérios de aceite

Valores idênticos no servidor, Body & Status e menu K; regras no `RelicSelfTest`; relíquias sem progressão inalteradas.

### Adiado

Curvas, tetos de nível, custo/economia de transferência de XP e de duplicatas.

---

## 3. Etapa 4.18.2 — Arcane Forge (criação e fusão)

> **Implementada** (sem release) como **bancada física** 1×1×2 (emenda do dono: não é mais subvista do menu K). Handoff
> `docs/handoffs/HANDOFF_STAGE4_18_2_ARCANE_FORGE.md`. Receitas em `data/<ns>/arcane_forge/` (não em `relics/recipes/`),
> diário `respectcraft:arcane_forge`, transação num tick. O texto abaixo é o plano original, mantido como histórico.

Depende de: 4.18.0 (acervo exclusivo, classificações), 4.18.1 (requisitos de progressão/qualidade).

Contratos prontos da 4.18.1 (só leitura, nada consome): `RelicRequirement` (ingrediente por relíquia/tipo/nível/patente/
qualidade/caminho/não protegida), `RelicTransfer.plan` (XP de doadoras com razão configurável, excesso informado, sem
consumo), `RelicProgression.addXp`, `RelicInstance.withXp/withSpecializations` (identidade intacta), `RelicUnlocks` e
`RelicSpecializationDef.check`. Falta tudo da transação (receitas, diário, consumo, herança de RNG, prévia).

### Planejado

- Subvista da seção Relics no menu K, visualmente integrada; sem bancada vanilla.
- Receitas por dados (`data/<ns>/relics/recipes/`), separadas das transações em execução.
- Ingredientes: relíquias funcionais, completas, fragmentos, materiais só de criação, catalisadores, várias cópias
  do mesmo tipo, requisitos opcionais de progressão e qualidade.
- Saídas: relíquias novas, artefatos combinados, evoluídos, especializados, materiais, formas despertadas.
- Receita define requisitos, consumo, condições de elegibilidade, tipo de saída, regras de herança e perfil de
  apresentação (4.18.3). Ponto de extensão para manipuladores customizados (registro como `RelicAbilityTypes`).
- **Herança de RNG** por receita: herança direta de propriedade, ponderada, saída fixa, bônus configurável, nova
  rolagem controlada, comportamento custom. Sem fórmula única de qualidade (ex.: artefato das gemas cósmicas herda
  cada poder da gema correspondente).
- **Anti-reroll:** semente da saída derivada de forma determinística dos ids/sementes dos ingredientes + receita
  (prévia = resultado); cancelar e repetir a prévia nunca muda o resultado.
- **Transação no servidor, atômica:** seleção → prévia → validação → confirmação explícita → consumo → saída
  persistida → entrega. Diário de transação persistido (estado `pending` gravado antes de consumir) para recuperar
  desconexão/reinício; nunca duplicar nem perder. Fechar/pular a animação nunca muda o resultado.

### Critérios de aceite

Transação idempotente (dupla confirmação = uma saída); queda do servidor no meio recupera para "antes" ou "depois",
nunca "nenhum"; prévia estável; regras puras no `RelicSelfTest`.

### Aguarda aprovação do dono

Economias destrutivas de upgrade, custos de desmontagem, taxas e chances de falha.

### Direção provisória do dono (registrada na Etapa 4.18.1.1)

A Arcane Forge **não** impõe uma razão universal de transferência de XP, uma fórmula universal de herança de qualidade
nem uma política universal de consumo. Cada **receita** declara:

| Campo da receita (proposta) | O que decide |
|---|---|
| razão de transferência de XP | quanto da XP das doadoras vira XP da saída (`RelicTransfer.Policy.ratio`) |
| transferência entre definições | se doadoras de outra definição valem (`Policy.crossDefinition`) |
| consumo por ingrediente | cada ingrediente é **consumido** ou **mantido** (ex.: catalisador mantido) |
| herança das rolagens intrínsecas | direta por propriedade, ponderada, fixa, ou nova rolagem **só se a receita pedir** |
| herança de XP | nenhuma, da base, soma com razão, maior, ponderada |
| herança de especialização | mantém, limpa, mapeia caminho → caminho, fixa |
| requisitos | qualidade e progressão por ingrediente (`RelicRequirement`) |
| propriedades fixas da saída | stats/caminhos/estágio fixados pela receita |
| herança ponderada | pesos por ingrediente para cada propriedade |
| identidade e transformação | mantém o id da cópia (evolução) ou cria cópia nova (fusão/criação) |

Direção de segurança padrão (vale enquanto o dono não decidir outra coisa):

- relíquia **protegida** nunca é consumida;
- relíquia **equipada** não é consumida por padrão (a receita precisa permitir, e a transação confere de novo);
- receita de **evolução** que preserva uma relíquia preserva identidade (id da cópia), sementes e rolagens intrínsecas,
  salvo definição explícita da receita;
- **prévia** nunca modifica nem consome nada; prévias repetidas com as mesmas entradas dão o mesmo resultado
  (semente derivada dos ids/sementes dos ingredientes + id da receita);
- nenhuma economia permanente ou regra destrutiva de upgrade está decidida; sem chance aleatória de falha na criação.

A política atual de reset de especialização (só comando de admin, sem custo) continua **provisória**.

### Política de placeholders (4.18.2, 4.18.3 e 4.18.4)

Só conteúdo experimental existente e fixtures de desenvolvimento removíveis (`dev_only`). Nada de assets finais do dono,
artefatos de franquias, coleções de produção, modelos ou texturas finais. Os assets visuais continuam substituíveis sem
mudar dados mecânicos (definição → `visual`/`icon_texture`/`showcase`; rolagens, XP e ids independem da arte).

---

## 4. Etapa 4.18.3 — Cinematic Relic Fusion

> **Implementada** (sem release). Handoff `docs/handoffs/HANDOFF_STAGE4_18_3_CINEMATIC_RELIC_FUSION.md`. Nove perfis
> (uma coreografia por família: anel, constelação, relojoaria, ascensão, vórtice, grade, flor, afundar, quique) em
> `assets/respectcraft/arcane_forge/fusion_profiles.json`; receita escolhe `presentation.profile`/`scale`; cena no
> mundo sobre a bancada (não no menu K), vista por quem acompanha o chunk; luz do impacto pelo Calamidade
> (`fx.ForgeFusionFx`); movimento reduzido, clarão, qualidade, sons e pular. O texto abaixo é o plano original.

Depende de: 4.18.2 (transação concluída antes de qualquer efeito). Qualidade audiovisual é requisito primário do dono.

### Planejado

- **Relic Fusion Visual Framework**: timelines reutilizáveis + perfis de apresentação por receita (apresentação dos
  modelos, trajetórias/órbitas, coreografia de convergência, runas e círculos, partículas, feixes, rastros,
  emissiva, distorção, luz, sons, câmera/vitrine, revelação, duração/intensidade, extensões).
- Famílias com **coreografia distinta** (não só cor): Arcane, Cosmic, Temporal, Divine, Demonic, Technological,
  Natural, Abyssal, Comedic.
- Sequência: apresentação → convergência → ressonância/acúmulo → impacto → revelação → propriedades herdadas e
  qualidade final.
- Receitas simples = curtas; fusões excepcionais/cósmicas = longas.
- Acessibilidade: presets de qualidade, movimento reduzido (`HoloConfig.motion()`), menos flashes
  (`flashAllowed()`), pular animação.
- Calamidade_Awakening (0.15.0) e RimuLib (1.3.0) **onde a API compatível ajudar** — conferir versões fixadas e
  assinaturas com `javap` antes. **Não assumir** que efeitos do Calamidade desenham dentro do menu K (SCREEN/WORLD):
  planejar ponte (`HoloView.draw3D`/`Holo3D` + partículas/sprites próprios) ou fallback leve. Sem engine gráfica nova.
- Execução visual independente da transação autoritativa (cliente toca a cena a partir do resultado já gravado).

### Reutilizar

`Holo3D`, `RelicModelPainter`, `RelicAnimator`, `HoloCanvas`/`HoloStyle`, `client.holo.HoloPhenomena` (distorção
estética), `RelicFx`, padrões de `fx.FinisherFx` (timeline, HERO, stop no abort).

---

## 5. Etapa 4.18.4 — Relic Synergies & Content

Depende de: 4.18.0–4.18.2.

- Sinergias primária × secundária, entre relíquias, elementais; builds dependentes de atributos; mecânicas
  condicionais; empilhamento e retornos decrescentes configuráveis (`RelicSynergy`, `RelicStacking`,
  `RelicConditionalBonus`).
- Aquisição temática, recompensas de chefes/exploração (depende de chefes reais, roadmap 9), descobertas raras,
  coleção de duplicatas com sentido (4.18.1/4.18.2).
- Primeiras relíquias de produção: inspiração livre (anime, filmes, mitologia, jogos, conceitos originais), com
  preferência por assets e identidades originais. **Roster definitivo não decidido.** Pacote experimental continua
  removível.

---

## Dependências entre etapas

`4.18.0` → `4.18.1` → `4.18.2` → `4.18.3`; `4.18.4` depois de `4.18.2` (sinergias de categoria podem começar após
`4.18.0`). Nenhuma delas bloqueia os outros objetivos do `ROADMAP.md` (habilidades elementais, Calamidade, dimensões,
missões, chefes).

## Entrada rápida — começar a Etapa 4.18.0

1. Ler esta seção 1, `RelicRules`, `RelicLoadout`, `RelicService` (equip/store/withdraw/giveNew/sync) e `RelicMigration`.
2. Ordem sugerida: (a) modelo de encaixes por categoria + migração do Codec + `RelicSelfTest`; (b) elegibilidade na
   definição; (c) aquisição direta no acervo + migração de pilhas em inventários; (d) rede/cache; (e) `RelicsView` e
   `RelicRenderLayer` com visibilidade; (f) remoção do `DefeatCounter` (commit separado).
3. Validação: `./gradlew build`, smoke test, `import_pack.py --check`; um cliente real para a view e um segundo para
   render multiplayer.

(Concluída: ver o handoff da 4.18.0. A próxima entrada é a seção 2, Etapa 4.18.1.)
