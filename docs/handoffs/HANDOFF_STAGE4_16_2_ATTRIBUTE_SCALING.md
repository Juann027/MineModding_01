# Handoff — Etapa 4.16.2: Attribute Scaling Framework

Base: `5fd0cb4` (4.16.1). Branch: `claude/exciting-bardeen-vofs4w`. Sem merge na `main`. Calamidade não foi atualizado.
Guia completo com exemplos Java: [`docs/ATTRIBUTE_SCALING_GUIDE.md`](../ATTRIBUTE_SCALING_GUIDE.md).

## O que foi feito

1. **Pacote `scaling`** (comum, puro onde possível): `ScalingFormula` (linear, pontos acima do pivô, potência,
   retorno decrescente, degraus/limiares, constante, lambda), `ScalingFormulas` (fórmulas com nome de addons),
   `ScalingInput` (vários atributos com peso), `ScalingTerm` (FLAT/PERCENT + condição), `ScalableProperty` (base,
   min/max, inteiro + arredondamento, condição, `EvaluationPolicy`, `PropertyFormat`), `SkillScaling` (várias
   propriedades por dono), `ScalingRegistry` (donos SKILL/PASSIVE/ACTIVE/FINISHER), `ScalingContext` (atributos da ficha
   + flags), `ScalingConditions` (flags `target_ally`, `target_player`, `self_burning`, `self_low_health` +
   `registerProvider`), `ScalingEvaluator` (limites, `NaN`→0, `HARD_LIMIT`, corte de recursão), `ScalingCache`,
   `ScalingSnapshot`, `ScalingText` (descrições) e `SkillProperties` (ids padrão, só nomes).
2. **Integração** (sem sistema paralelo de atributos; a fonte é `CharacterProfile.attribute`):
   - `SkillDef.Builder.scaling` + `SkillService.effectAmount`: `SkillProperties.effect(i)` escala o valor do efeito de
     atributo `i` (convencionais e elementais); refeito só quando a ficha muda.
   - `PassiveDef.Builder.scaling/scaledStatus`; `IncomingContext/OutgoingContext.values` (DYNAMIC, cache, flags do par).
   - `ActiveSkillDef.Builder.scaling`; `CastContext.scaling()` (snapshot na ativação) e `against(alvo)`; o motor lê
     `COOLDOWN`, `RANGE`, `RADIUS` e `MAX_TARGETS` (alvos mais próximos). Correção: no cone o raio (ângulo) não infla
     mais a caixa de busca.
   - Finalizações: `ScalingRegistry` (FINISHER) + `finisher.FinisherScalingHooks` (só depois de `SUCCESS`, com o
     snapshot tirado no início da cena em `FinisherTestMechanic`); `FinisherDef.scaling()`.
3. **Menu K e Body & Status:** a dica do nó (`SkillsView`) mostra base, atributos, valor efetivo, teto, limiares (✔) e
   condições; a recarga mostrada da ativa é a escalada. Body & Status: a linha da passiva ganha as linhas da escala, a
   passiva pode ter linha mecânica própria (`scaledStatus`) e o novo provedor `attribute_scaling` mostra uma linha por
   habilidade/ativa/finalização escalada: valor efetivo, condicional (`*`), **Superseded** (evolução) ou **Not equipped**
   (ativa fora dos espaços) e se o valor é fixado na ativação ou dinâmico. Tudo pela mesma avaliação do servidor.
   Novo comando `/respectcraft scaling [player|registry]`.
4. **Exemplos experimentais de Fire** (`skill.FireScaling`; validação, não balanceamento):
   - **Flame Burst**: dano 6 + 0,5/Força + 0,35/Inteligência acima de 3 (3–12); alvos 3 (+1 com Carisma ≥ 5, +2 com ≥ 8,
     máx. 5); recarga 100 t com −30%·y/(y+4) de Inteligência (60–100 t); alcance 5 + 0,25/Agilidade (até 7); contra
     aliado (time/animal domado, com fogo amigo ligado) −50% −7%/Carisma do dano e sem queimar; queima 4 s fixa.
   - **Ember Ward** (nó novo `respectcraft:element/fire/ember_ward`, passiva `respectcraft:ember_ward`, custo 1, filho de
     Heat Resistance): em chamas, dano que não é de fogo −10% −2%/Carisma (teto 25%) e, vindo de aliado, mais
     −15% −3%/Carisma (até 50%).
   - **Inferno Verdict**: depois da execução confirmada, brasas incendeiam até 2 (+1/+2 por Carisma 5/8) inimigos num
     raio 2,5 (+0,35/Inteligência, até 5) por 3 s (+2/+4 com Força 6/9, até 7). Nunca aliados, participantes de cena ou
     jogadores que o PvP protege.
   - Heat Resistance (50% fixo) e Flame Absorption (evolução, cura 50%) **não mudaram**.
5. **Legado:**
   - **Lábia** saiu (`malandragem/labia`): alias de leitura em `CoreRebirthMigration` devolve 1 SP uma vez e a ficha é
     regravada sem ela; Tigrinho passou a depender de Jeitinho. Ícone `skilltree/cafezinho.png` removido.
   - **Seis consumíveis** (Água de Coco, Cafezinho, Guaraná, Pão de Queijo, Coxinha, Brigadeiro) saíram do registro,
     dos efeitos, do idioma, dos modelos/texturas e do gerador de texturas. Pilhas salvas viram itens vanilla pelo alias
     do registro (`ModItems.RETIRED_ITEM_ALIASES`: comidas → pão, batata assada, cookie; bebidas → garrafa de vidro);
     efeitos atrasados gravados com esses ids são descartados na leitura (já era assim). Os três consumíveis da Etapa 3.1
     continuam.
   - Carisma continua um atributo completo; o uso vem das escalas de cada habilidade (sem modificador universal).

## Políticas

- `ON_ACTIVATION`: ativas/finalizações (snapshot); `DYNAMIC`: passivas e modificadores (cache por ficha + flags).
- Sem recursão (só a ficha é lida), sem bônus duplicado (um dono = uma avaliação), sem valores inválidos/ilimitados.
- Servidor autoritativo; o cliente só descreve com a mesma função sobre a ficha sincronizada.

## Ids novos e aposentados

- Novos (estáveis): habilidade `respectcraft:element/fire/ember_ward`, passiva `respectcraft:ember_ward`, flags
  `respectcraft:target_ally|target_player|self_burning|self_low_health`, propriedades em `SkillProperties`.
- Aposentados (não reutilize): habilidade `respectcraft:malandragem/labia`; itens `respectcraft:agua_de_coco`,
  `cafezinho`, `guarana`, `pao_de_queijo`, `coxinha`, `brigadeiro` (alias para vanilla); efeitos de consumível de mesmo id.
- Protocolo de rede inalterado (nenhum pacote novo; escalas são calculadas dos dois lados a partir da ficha).

## Validação

- `./gradlew build`, `bash .github/scripts/server-smoke-test.sh` (`/respectcraft selftest` com o novo
  `ScalingSelfTest`: fórmulas, limites/`NaN`/recursão, dois atributos, limiares inteiros, aliados, cache, snapshot,
  fórmula registrada, modificador convencional escalado, Heat Resistance/Flame Absorption preservadas, troca de Element
  com reembolso, espaço secundário sem bônus duplicado, textos e linhas do Body & Status, migração da Lábia; e
  `/respectcraft scaling registry` no teste de fumaça).
- Sem teste com cliente real (a dica e o painel usam só componentes existentes do `HoloCanvas`; dicas longas ficaram
  maiores — conferir na menor GUI quando houver sessão com cliente).

## Pendências do dono

- Balanceamento real e árvores completas (os números de Fire são provisórios).
- Efeito definitivo de Carisma por habilidade; destino dos degraus sem efeito `cantil` e `rede`.
- Ícone próprio para Ember Ward (usa `shield`).
