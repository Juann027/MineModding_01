# Handoff — Etapa 4.17: Consolidação, inventário animado de relíquias e Experimental Relic Collection

Branch: `claude/compassionate-ramanujan-u6rx2p`. `mod_version` continua `0.5.7` (nenhuma release pedida).
Calamidade_Awakening continua 0.15.0 (sem rebaixar). Expansão experimental do Inverted Realm **não** integrada.
Guia de autoria: [`docs/RELIC_DEVELOPMENT_GUIDE.md`](../RELIC_DEVELOPMENT_GUIDE.md) (seções de pacotes, vitrine,
animação, `colorize` e importador). Pacote: [`relic_packs/experimental/README.md`](../../relic_packs/experimental/README.md).

## 1. Consolidação (PRs #55–#59)

Commit `4d958e2`: a linha dos PRs #55–#59 (finalizações do morango, Calamidade 0.15.0, Quest Engine, Notification HUD V2,
Time Warp, Holographic UI Phenomena) foi juntada ao Relic Framework, que já continha a `main` das Etapas 4.14–4.16.2.
Resoluções semânticas (não só textuais):

- `FinisherDef` mantém `requiredElement` (4.16) **e** `entityVictimEvents` (4.13.3); `Finishers.pickFor` aplica os pools de
  `FinisherSelection` e depois o requisito de Element e a finalização preferida.
- Calamidade fica em 0.15.0 (o lado das relíquias pedia 0.14; nada rebaixado).
- Menu K: Quests (silhueta CHART, sigilo de bússola) antes de Relics (silhueta RELIQUARY) — nove seções; cores de
  missões/avisos passadas para a paleta arcana.
- Teste de fumaça unido, sem as conferências das Specialities aposentadas.

Nada de sistemas legados voltou (Emoção, cabelo, painel do inventário, Lábia, consumíveis, Specialities).

## 2. Inventário de relíquias (seção Relics, `client.holo.RelicsView`)

Placa larga (`HoloView.wide()`, `HoloMenu.plateWidth`), nos dois modos (mundo e tela). O holograma do jogador recua para
não cobrir a placa larga (`HoloMenu.dockHalfW`).

- **Três encaixes:** número romano, anel com o ícone, nome em até duas linhas (quebra por palavra), estado
  (Ready / recarga / *Inactive (no effect)* para tipo desconhecido ou pacote desligado), barra de recarga. Clique numa
  relíquia + clique num encaixe equipa no encaixe escolhido; encaixe ocupado pede **segundo clique** (a dica avisa em
  vermelho); arrastar do cofre para um encaixe equipa; clique no encaixe = guardar.
- **Cofre em grade:** células vazias até a capacidade, duplicatas como cópias independentes, moldura por raridade,
  marcas de favorito/protegida, filtros (All / Favorites / Same type / Working), ordem (raridade, qualidade, nome, mais
  novas), filtro de raridade, rolagem própria; só as linhas visíveis são desenhadas. Ícones 16×16 animados por
  definição (`RelicIcons`, `.png.mcmeta`).
- **Vitrine 3D persistente:** mesmo `RelicModelPainter` do corpo (tingimento e emissiva da cópia), animação idle,
  giro automático, rotação por arrasto, enquadramento automático pela caixa do modelo, pedestal/anéis/runas; sem
  modelo → sprite. Altura adaptável: cede espaço às informações quando há uma relíquia selecionada.
- **Informação em camadas:** cabeçalho (nome, raridade, status de design, origem, qualidade) e abas Lore / Stats /
  Skills / Growth / Origin; comparação lado a lado com outra cópia do mesmo tipo (▲/▼ respeitam "menor é melhor", ex.:
  recarga).
- Movimento reduzido (`reducedMotion`: `HoloConfig.motion()` = 0) para o giro automático da vitrine e as transições do
  menu; a animação idle dos modelos segue `animate` em `respectcraft-relics-client.toml`. Fenômenos holográficos
  continuam pelo `HoloPhenomena`. A view nunca conhece uma relíquia pelo id.

## 3. Pacotes de relíquias e Experimental Relic Collection

- Pacote = `data/<ns>/relics/packs/<id>.json` listado em `index.json` (`packs`). STARTUP config
  `respectcraft-relics-startup.toml`, `packs.disabled_packs` (servidor e clientes iguais; reinício). Desligado, as
  cópias salvas ficam **intactas** como tipo desconhecido (célula "?", encaixe *Inactive*, sem efeito, sem visual) e
  voltam iguais ao religar (sementes e rolagens conferidas byte a byte).
- `tools/relic/import_pack.py <pasta>`: valida (geometria, texturas, máscaras, animações, âncoras, mcmeta, tipos de
  habilidade existentes) e instala; `--check` (CI), `--validate`, `--remove`, `--force`, `--scaffold`. Manifesto de hashes
  `generated_manifest.json` recusa sobrescrever arquivos editados à mão. Fonte entregue em
  `relic_packs/experimental/source/` (intocada); uso pelo RespectCraft em `pack.json`.
- **20 relíquias** `respectcraft:experimental/*`, todas `dev_only` (fora de loot de sobrevivência; só por comandos de
  permissão 2). Coordenadas de encaixe convertidas da convenção do pacote para as âncoras do `RelicAnchor`; âncoras
  novas `left_waist`, `right_waist`, `face`, `float_left_shoulder`, `float_right_shoulder`.
- **Funcionais (`prototype`, números provisórios):** Clockwork Ventricle (investida ativa, cargas + recarga, proteção
  de queda, sobe de nível investindo), Foldwarden Casket (guarda reativa que acumula força absorvida e a devolve como
  absorção com pouca vida), Thunder Stitch (ressonância por contagem de golpes, modos focado/corrente), Moonwoven Knot
  (queda segura; velocidade à noite), Borrowed Gills (movimento e mineração na água), Vermilion Oathseed (dano de ataque
  escalado por Força e Carisma).
- **14 `placeholder`:** só visual + bônus de atributo simples; a UI avisa e mostra o conceito original na aba Lore.
  Tideglass Vial usa a condição de Element (bônus na água só com o Element Water).
- **Cosmético:** `tint_mode: colorize` (`RelicTextureComposer`): matiz/saturação trocados só nos texels das máscaras
  (primária e `secondary_mask`), brilho da arte preservado, emissiva com a mesma transformação; variantes da semente
  cosmética. Cache LRU de 64 composições, liberado no logout e na recarga.
- **Integrações:** escala por atributos (stats `scaling`), condição de Element, linhas no Body & Status
  (`RelicStatusProvider`: passivas, recarga, estado *Inactive*), Overview lista os efeitos.

## 4. Comandos de desenvolvimento (permissão 2)

`/respectcraft relic packs | givepack <pacote> [cópias] [player] | giveall | populate | demo | combo <n> [player] | look <slot> | assets |
clear`, além dos já existentes (`give`, `list`, `storage`, `equip`, `unequip`, `inspect`, `validate`, `report`, ...).
Jogador comum (permissão 0) não acessa nenhum deles.

## 5. Validação

Automática (rodada nesta etapa): `./gradlew build`; `bash .github/scripts/server-smoke-test.sh` (self-test com
`RelicSelfTest`, "Relics: 23 definitions loaded, 1 packs"); `import_pack.py relic_packs/experimental --check` (CI);
`make_relic_assets.py --check`.

Cliente real (Xvfb, mundo de teste plano isolado em `run/`, 1280×720, GUI 2). Evidências em
[`docs/evidencias/etapa4_17/`](../evidencias/etapa4_17/):

| Arquivo | O que foi conferido |
|---|---|
| `01_world_relics_plate` | Modo mundo com o código final: encaixes, abas inteiras, vitrine adaptável, célula "?" |
| `02`–`04_body_*` | As 20 relíquias no corpo (frente, costas, combinações), lados pelos nomes das âncoras |
| `05_drag_equip`, `06_replace_confirm` | Arrastar para equipar; substituição com segundo clique |
| `07_stats_compare`, `08_screen_mode` | Aba Stats com comparação (recarga "menor é melhor"); modo tela |
| `09_showcase_spin_sheet` | Quadros da gravação da vitrine (giro automático + arrasto) |
| `10_pack_disabled`, `11_pack_reenabled` | Pacote desligado (cópias "?", só a relíquia dev no corpo) e religado (mesmas sementes/rolagens) |
| `12_relic_21_via_importer` | 21ª relíquia instalada só pelo importador: 24 definições, menu/encaixe/vitrine sem mudar código (revertida) |
| `13_multiplayer_second_client` | Segundo cliente (Ana) vê as três relíquias equipadas de Dev |

Também: troca da textura de uma relíquia pelo importador e volta ao original (`--check` OK depois).

## 6. Limitações e notas

- 14 relíquias são placeholder (mecânica do conceito não implementada); números das 6 funcionais são provisórios.
- Sem busca por texto no cofre (só filtros/ordem).
- Âncoras compartilhadas (pescoço, cintura, costas) sobrepõem relíquias diferentes; nunca afeta a jogabilidade.
- As prévias do artista no pacote aparecem espelhadas em relação aos próprios rótulos; o jogo segue os nomes das
  âncoras (lado do portador).
- No modo mundo a placa é compacta: nomes longos de encaixe são encurtados (dica com o nome inteiro).
- O primeiro clique depois de o jogo ganhar o foco pode ser engolido (comportamento da janela, já existia).
- Animações idle: só keyframes numéricos lineares (molang/catmullrom → aviso do validador).

## 7. Desempenho

Composições `colorize` em LRU (64) e reaproveitadas por aparência; imagens-fonte lidas uma vez por recarga; clips idle
lidos uma vez; caixa do modelo calculada uma vez; cofre desenha só as linhas visíveis; tudo limpo no logout e na recarga
de recursos. Nada é alocado por quadro além do desenho.
