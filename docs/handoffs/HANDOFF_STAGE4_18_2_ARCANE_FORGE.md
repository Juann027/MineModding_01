# Handoff — Etapa 4.18.2: Arcane Forge (bancada física)

Status: implementada (sem release; `mod_version` 0.6.0). Emenda do dono: a Forge é uma **bancada física animada 1×1×2**,
como a Dimension Rifter, e não uma subvista do menu K. A 4.18.3 (fusão cinematográfica) continua uma etapa separada.

## 1. Arquitetura

| Peça | Arquivo | Papel |
|---|---|---|
| Registro | `relic.forge.ArcaneForge` | bloco/BE/item/menu `respectcraft:arcane_forge` |
| Bloco 1×2 | `relic.forge.block.ArcaneForgeBlock` | `HALF` + `FACING`; só a metade de baixo tem BE e loot; a de cima só derruba com ferramenta que colhe a de baixo (padrão da Rifter, sem acoplamento) |
| Block entity | `relic.forge.block.ArcaneForgeBlockEntity` | só **apresentação**: fase (`ForgePhase`), `phase_start`, `serial`; operador transitório (nunca salvo). Nunca guarda relíquias nem progresso |
| Menu | `relic.forge.block.ArcaneForgeMenu` | sem slots; `stillValid` = BE existe + alcance (`ForgeService.RANGE` 6) |
| Receitas | `ForgeRecipe`, `ForgeRecipes` | dados `data/<ns>/arcane_forge/` listados em `index.json` (lidos do jar, os dois lados) |
| Planejador | `ForgePlanner` | **puro** e determinístico: entradas → `Plan` (resultado, consumidas/mantidas, XP, níveis, excesso, `digest`) ou recusa |
| Diário | `ForgeJournal` | attachment `respectcraft:arcane_forge` (`serial`, `recent` ≤ 16): proteção contra confirmação duplicada |
| Serviço | `ForgeService` | **único dono** da Forge: abrir, prévia, confirmação, cancelamento, trava, limite de taxa, avisos de fase |
| Mutação | `RelicService.applyForge` | a **única** escrita no acervo (o `RelicService` continua dono das relíquias) |
| Âncoras | `ForgeAnchors` | `assets/respectcraft/arcane_forge/anchors.json`: bone + deslocamento; `point(nome, facing)` |
| Rede | `network.ForgeNetworking` (`"1"`) + `ForgeClientCache` | `Request`, `Status`, `Preview`, `Result` |
| Cliente | `client.forge.ArcaneForgeRenderer`, `ArcaneForgeScreen`, `ForgeClient` | renderer GeckoLib (camada de brilho), tela própria (fora do menu K) |
| Comando | `ForgeCommands` | `/respectcraft forge check|recipes|journal <p>|plan <p> <receita> <cópias…>|anim <pos> <fase>` (permissão 2) |
| Testes | `selftest.ArcaneForgeSelfTest` | regras puras no `/respectcraft selftest` |

O menu K **não** forja: a seção Relics continua dona do inventário, equipamento, inspeção e progressão. Só a bancada
(menu aberto, mesma dimensão, até 6 blocos) aceita pedidos — sem forja remota.

## 2. Formato de receita

```json
{
  "id": "respectcraft:dev/forge/starlit_synthesis",
  "mode": "create",               // evolve (mantém a cópia primária) | create (cópia nova)
  "dev_only": true,
  "allow_equipped": false,         // equipada só é consumida se a receita permitir
  "inputs": [                      // 1..6; evolve: exatamente um "primary", o primeiro, nunca consumido
    { "role": "material", "requirement": { ... RelicRequirement ... }, "consume": true, "xp": false,
      "weight": 2, "specializations": false }
  ],
  "output": {
    "relic": "respectcraft:dev/resonance_prism", // obrigatório em create; em evolve troca a definição
    "xp_ratio": 0.5, "cross_definition": false, "keep_xp": true,
    "rolls": "keep|weighted|best|new", "missing": "minimum|new",
    "fixed": { "<stat>": 0.75 }, "specializations": "keep|none|union"
  }
}
```

Papéis: `primary`, `donor`, `catalyst`, `material` (só texto/organização; o comportamento vem dos campos). Nada é
universal: razão de XP, consumo por ingrediente, herança de rolagens/XP/especialização, propriedades fixas, pesos e
rolagem nova controlada (`rolls: new` / `missing: new`) são todos da receita. Fixtures: `respectcraft:dev/forge/
mastery_infusion` (evolução + XP de doadora), `ember_refinement` (evolução, melhor rolagem, catalisador consumido),
`starlit_synthesis` (criação ponderada, catalisador mantido).

## 3. Regras de segurança

- Protegida nunca é consumida (`PROTECTED`); equipada só com `allow_equipped` (`EQUIPPED`); mantidas nunca mudam.
- Evolução preserva id, origem, sementes, aquisição, estado e rolagens (salvo `rolls`/`fixed` explícitos).
- XP nunca diminui: base já no máximo fica, o que entra vira excesso (informado).
- Entrada repetida, cópia de outro jogador ou id desconhecido = recusa (`DUPLICATE_INPUT`/`MISSING_INPUT`). As cópias
  são resolvidas só por `RelicService.stackOf` (acervo do remetente).
- Prévia nunca muda nada; mesma seleção + mesmo `serial` do diário = mesmo resultado (semente por `RelicRng.mix` de
  serial, receita, ids e sementes das entradas). O `digest` da prévia vai com a confirmação; diferente = "stale" e nova
  prévia. Sem chance de falha, sem economia.
- Duas confirmações iguais = uma saída (o diário grava o `digest`; a segunda recebe "already applied"). A forja seguinte
  usa o próximo `serial`.

## 4. Atomicidade e recuperação

A confirmação roda inteira num tick do servidor: replaneja, confere `digest` e trava, chama `RelicService.applyForge`
(confere tudo de novo antes de escrever, depois tira as consumidas e grava o resultado) e grava o diário. Acervo e diário
são attachments do **mesmo jogador**, salvos juntos: uma queda deixa "antes" ou "depois", nunca "nenhum". Antes da
confirmação nada é tocado: fechar a tela, sair do alcance, morrer, deslogar, descarregar o chunk, quebrar a bancada ou
parar o servidor só cancela (o vigia do BE derruba a trava a cada 8 ticks). Depois da confirmação, quebrar a bancada ou
interromper a animação não muda o resultado (já está no acervo). BE carregado no meio de PREPARING/RESONATING vira
CANCELLED; no meio de FUSING/REVEALING vira COMPLETED.

## 5. Apresentação (placeholders)

Fases (`ForgePhase`, ordinal salvo/na rede; novas só no **fim**): DORMANT, IDLE, INTERACT, PREPARING, RESONATING,
FUSING, REVEALING, COMPLETED, CANCELLED → clips `animation.arcane_forge.<fase>`. Troca pelo pacote vanilla do BE +
`serial` (nunca um pacote por clip). Âncoras para a 4.18.3: `fx_core`, `fx_ingredient_origin`, `fx_orbit_center`,
`fx_convergence`, `fx_impact`, `fx_result`, `fx_ground_sigil` (bones no geo + `anchors.json`).

Modelo, animações, textura e máscara de brilho são **provisórios**, gerados por `tools/forge/make_placeholder_assets.py`
(`--check` no CI). O modelo final do dono substitui `geo/block/arcane_forge.geo.json`, `animations/block/
arcane_forge.animation.json` e as texturas sem mexer em dados mecânicos: basta manter os nomes das nove animações e dos
sete bones de âncora (o self-test confere). Sem efeitos do Calamidade nesta etapa.

## 6. Testes e evidências

- `./gradlew build`, `/respectcraft selftest` (`ArcaneForgeSelfTest`), teste de fumaça (`forge check`, `recipes`,
  bancada colocada e `anim`), `tools/forge/make_placeholder_assets.py --check`.
- Clientes reais (Xvfb, dois jogadores; `docs/evidencias/stage4_18_2/`): render; abrir pelo clique; prévia da evolução
  (Lv 3→4, +150 XP, consome 1, mantém 1) = resultado (id e qualidade 61% iguais, continua equipada); criação: prévia 34%
  = cópia criada 34%, catalisador mantido; quebrar durante FUSING mantém o resultado; diário serial 2; segundo jogador
  vê "Another player is using this Arcane Forge" e o botão desligado; sair do alcance/deslogar durante a prévia volta a
  IDLE sem consumir; quebrar com picareta de ferro = 1 item, com a mão = 0; reinício mantém diário e acervo.
- Não testado em cliente real: descarregamento do chunk, repetição de pacote, morte durante a prévia (cobertos pelo vigia
  e pelo self-test); aviso de fase a outros jogadores com a tela aberta (só por código).

## 7. Limitações

- Receitas só do jar (sem recarga por datapack); só fixtures `dev_only`.
- Sem efeitos, relíquias flutuando ou revelação no mundo (4.18.3).
- Sem receitas de materiais puros que gerem item vanilla; saída é sempre uma relíquia.
- Reset de especialização continua só de admin (provisório).

## 8. Contratos para a 4.18.3

- `ForgePhase` (presenting = FUSING/REVEALING/COMPLETED) e `ArcaneForgeBlockEntity.phase()/phaseStart()/serial()`.
- `ForgeAnchors.point(nome, facing)` → posição relativa à metade de baixo.
- `ForgeService` loga e responde `Result(pos, ok, mensagem, id do resultado)`; a 4.18.3 pode publicar um evento de
  apresentação no mesmo ponto (como `RifterPresentationEvent`), sem mudar a transação.
- `ForgePlanner.Plan` tem tudo o que uma cena precisa (entradas, consumidas, resultado, níveis).
