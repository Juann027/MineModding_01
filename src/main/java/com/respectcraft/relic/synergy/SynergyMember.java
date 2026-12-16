package com.respectcraft.relic.synergy;

import java.util.Set;

/**
 * Uma reliquia EQUIPADA vista pelo motor de sinergias (Etapa 4.18.4). Puro, imutavel e comparavel por valor: o
 * {@link SynergyCache} usa a igualdade do conjunto para saber se precisa reavaliar. Reliquias guardadas, pendentes ou
 * sem definicao conhecida nunca viram membro (o adaptador so monta membros do equipamento real).
 *
 * @param slot            indice do encaixe (0..7; primarios antes)
 * @param role            primario ou secundario
 * @param relic           id da definicao ({@code ns:caminho})
 * @param instance        id da copia (duas copias do mesmo tipo sao membros distintos)
 * @param classification  classificacao livre da definicao
 * @param tags            tags de gameplay da definicao (minusculas)
 * @param rarity          indice da raridade (0 = common, crescente)
 * @param level           nivel de maestria da copia (1 sem progressao)
 * @param stage           estagio visual/evolucao da copia, base 1 (0 = nenhum estagio atingido ou reliquia sem estagios)
 * @param specializations caminhos escolhidos na copia
 * @param devOnly         definicao de desenvolvimento (so sinergias {@code dev_only} a enxergam como fixture)
 */
public record SynergyMember(int slot, SlotRole role, String relic, String instance, String classification, Set<String> tags,
                            int rarity, int level, int stage, Set<String> specializations, boolean devOnly) {
    public SynergyMember {
        tags = Set.copyOf(tags);
        specializations = Set.copyOf(specializations);
        classification = classification == null ? "" : classification;
        stage = Math.max(0, stage); // -1 (sem estagio) nunca pode esconder o membro de um seletor sem min_stage
        level = Math.max(0, level);
    }
}
