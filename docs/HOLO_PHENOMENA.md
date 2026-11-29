# Holographic UI Phenomena — contrato (Etapa 4.16.1)

Modificadores **só visuais** da interface holográfica. Nada aqui muda estado de jogo, ficha, missões ou avisos; o texto
real nunca é alterado (a corrupção é uma cópia usada só no desenho).

## Peças

| Peça | Papel |
|---|---|
| `ui.HoloPhenomenaRules` | Puro (no `SelfTest`): ids, leitura de especificações, envelope de tempo, limites de segurança, corrupção visual de texto, ruído determinístico. |
| `client.holo.HoloPhenomena` | Registro (`register(id, Modifier)`), fontes ativas, `apply(Look, notice, age)` e `overlay(...)` (retângulos por cima do painel). |
| `HoloCinematic`, `HoloToasts`, `QuestTrackerHud`, `HoloMenu` | Montam um `Look`, chamam `apply` e desenham; o menu desenha o `overlay` na passada 3D comum (WORLD e SCREEN). |
| `TimeWarpClient.holoStrength()` | Intensidade do `time_warp` pelo estágio de exposição já sincronizado (0 fora da dimensão). |

## Fenômenos

`static` (linhas de ruído), `glitch` (deslocamento e blocos de corrupção em rajadas, letras trocadas),
`haunted` (neblina violeta, respiração lenta), `danger` (tema vermelho), `low_power` (escurece, pequenas quedas),
`time_warp` (verde-água, ondulação; interferência a partir de INSTABILITY, letras trocadas em CRITICAL).

## Especificação

`[phenomenon:|preview:]<id>[@intensidade][/segundos]`: intensidade 0..1 (padrão 0,6), segundos 0..60 (0 = enquanto a
fonte durar). Ids desconhecidos (ex.: `phenomenon:none`) são ignorados. Em `HoloNotice.modifiers` (máx. 4):
`phenomenon:*` vale para aquele aviso; `preview:*` também liga o fenômeno no menu K pelo tempo dado.

## Composição

Ordem por quadro: ambiente (Time Warp) → temporários (preview/comando; máx. 8, o mais antigo sai) → ids do aviso.
Campos do `Look` combinam por máximo (tinta, neblina, interferência, escurecimento) ou soma (deslocamentos);
opacidade é multiplicada.

## Regras

- **Hitboxes:** o menu nunca move painéis nem conteúdo; fenômenos são retângulos no referencial do painel, por cima.
  Deslocamentos (`offsetX/Y`) só nos cartões e janelas (não interativos).
- **Acessibilidade:** `phenomenaIntensity` (config de cliente, 0 = desligado); movimento reduzido = sem deslocamento,
  rajada ou letras trocadas; alto contraste = intensidade ≤ 0,4 e texto nunca corrompido.
- **Sem flash:** opacidade cai no máximo 35%; nada alterna mais rápido que ~3 Hz (as linhas de ruído mudam de lugar,
  com alfa baixo). Sem passe fullscreen nem framebuffer novo; `Look` reutilizado no menu e nos cartões.
- **Limpeza:** logout (`HoloClient`), troca de nível/dimensão (detectada no `apply`) e fim do prazo.

## Comando

`/respectcraft notice phenomena` lista os ids. `/respectcraft notice phenomenon <id> [seconds] [intensity] [players]`
(permissão 2; padrão 6 s, 0,6; sem jogadores = quem rodou) manda um aviso de exemplo (janela + cartão) com o fenômeno
e o liga no menu K pelo mesmo tempo.

## Novo fenômeno

`HoloPhenomena.register("<id>", (look, strength, time) -> ...)` + id em `HoloPhenomenaRules.IDS` (para comando e
leitura) + `notice.respectcraft.phenomenon.<id>` no `en_us.json`. Respeite `look.motion` e `look.highContrast`.
