package com.respectcraft.relic;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Catalogo das fontes de XP de reliquia (Etapa 4.18.1). Uma reliquia so recebe XP das fontes que a propria definicao
 * declara em {@code progression.sources}; nada e dado a todas as equipadas por padrao.
 *
 * <p>Dois tipos:
 * <ul>
 *   <li><b>evento</b> ({@link Kind#EVENT}): o framework despacha sozinho a partir de eventos do jogo que ja existem
 *       ({@code RelicService.awardSource}) para cada copia EQUIPADA cuja definicao declara a fonte;</li>
 *   <li><b>handler</b> ({@link Kind#HANDLER}): so a mecanica da propria habilidade premia
 *       ({@code RelicAbilityContext.awardXp}, ex.: {@code damage_prevented} do Kinetic Aegis, {@code dash}). Qualquer id
 *       {@code [a-z0-9_]+} nao registrado como evento e tratado assim.</li>
 * </ul>
 * Addons registram fontes novas com {@link #register} (no construtor do mod) e chamam
 * {@code RelicService.awardSource(jogador, id, quantidade, alvo)} do proprio evento.
 */
public final class RelicXpSources {
    public enum Kind { EVENT, HANDLER }

    /** Uma fonte registrada: tipo e o que a quantidade mede (texto de ajuda/diagnostico). */
    public record Info(String id, Kind kind, String unit) {}

    /** Inimigo elegivel morto pelo portador (quantidade 1; vida maxima do alvo como peso opcional nao e usada). */
    public static final String KILL = "kill";
    /** Dano causado a um alvo elegivel (quantidade = dano depois das reducoes). */
    public static final String DAMAGE_DEALT = "damage_dealt";
    /** Dano recebido de outra criatura elegivel (quantidade = dano recebido). */
    public static final String DAMAGE_TAKEN = "damage_taken";
    /** Chefe ({@code c:bosses}/{@code respectcraft:bosses}) morto pelo portador (quantidade 1). */
    public static final String BOSS_KILL = "boss_kill";
    /** Dano causado a um chefe (participacao; quantidade = dano). */
    public static final String BOSS_DAMAGE = "boss_damage";
    /** Uso bem-sucedido de uma ativa/alternavel DESTA reliquia (quantidade 1; recusas e recarga nao contam). */
    public static final String ABILITY_USED = "ability_used";
    /** Conquista nova (marco de exploracao; quantidade 1). */
    public static final String ADVANCEMENT = "advancement";
    /** Chegada a outra dimensao (marco de exploracao; quantidade 1). */
    public static final String DIMENSION_ENTERED = "dimension_entered";
    /** Missao do Quest Engine resgatada (quantidade 1). */
    public static final String QUEST_COMPLETED = "quest_completed";
    /** Cura de um aliado elegivel (contrato: handlers/addons premiam; quantidade = vida curada). */
    public static final String HEAL_ALLY = "heal_ally";
    /** Dano evitado por mecanica defensiva (contrato de handler; quantidade = dano evitado). */
    public static final String DAMAGE_PREVENTED = "damage_prevented";

    private static final Map<String, Info> REGISTRY = new LinkedHashMap<>();

    static {
        register(KILL, Kind.EVENT, "kills");
        register(DAMAGE_DEALT, Kind.EVENT, "damage");
        register(DAMAGE_TAKEN, Kind.EVENT, "damage");
        register(BOSS_KILL, Kind.EVENT, "boss_kills");
        register(BOSS_DAMAGE, Kind.EVENT, "damage");
        register(ABILITY_USED, Kind.EVENT, "uses");
        register(ADVANCEMENT, Kind.EVENT, "advancements");
        register(DIMENSION_ENTERED, Kind.EVENT, "arrivals");
        register(QUEST_COMPLETED, Kind.EVENT, "quests");
        register(HEAL_ALLY, Kind.HANDLER, "health_healed");
        register(DAMAGE_PREVENTED, Kind.HANDLER, "damage_prevented");
    }

    private RelicXpSources() {}

    public static synchronized void register(String id, Kind kind, String unit) {
        if (!id.matches("[a-z0-9_]+")) throw new IllegalArgumentException("relic XP source id must be [a-z0-9_]+: " + id);
        if (REGISTRY.putIfAbsent(id, new Info(id, kind, unit)) != null) throw new IllegalStateException("Duplicate relic XP source " + id);
    }

    public static synchronized boolean isEvent(String id) {
        Info i = REGISTRY.get(id);
        return i != null && i.kind() == Kind.EVENT;
    }

    /** Fonte registrada, ou uma fonte de handler sem registro (id livre da definicao). */
    public static synchronized Info info(String id) { return REGISTRY.getOrDefault(id, new Info(id, Kind.HANDLER, "units")); }

    public static synchronized Map<String, Info> all() { return Collections.unmodifiableMap(new LinkedHashMap<>(REGISTRY)); }

    /** Texto da fonte no menu K: {@code relic.respectcraft.xp_source.<id>} (reserva: o id). */
    public static String translationKey(String id) { return "relic.respectcraft.xp_source." + id; }
}
