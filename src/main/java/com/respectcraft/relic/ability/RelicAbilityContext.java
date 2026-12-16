package com.respectcraft.relic.ability;

import com.respectcraft.relic.RelicAbilityDef;
import com.respectcraft.relic.RelicCooldowns;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicRules;
import com.respectcraft.relic.RelicRuntime;
import com.respectcraft.relic.RelicService;
import com.respectcraft.relic.RelicStatDef;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/**
 * O que um handler ve de uma habilidade em execucao (Etapa 4.14): o portador, o tipo, as copias equipadas desse tipo
 * (mais de uma so com empilhamento permitido) e a copia "principal" (a melhor para a habilidade; e nela que recarga,
 * cargas, modo e estado ficam gravados). Os valores de stats ja vem efetivos e agregados pela politica de empilhamento.
 */
public final class RelicAbilityContext {
    public final ServerPlayer player;
    public final RelicDefinition def;
    public final RelicAbilityDef ability;
    public final List<RelicRules.Equipped> copies;
    public final RelicRules.Equipped primary;
    private final RelicService.Evaluation eval;

    public RelicAbilityContext(ServerPlayer player, RelicDefinition def, RelicAbilityDef ability, List<RelicRules.Equipped> copies,
                               RelicRules.Equipped primary, RelicService.Evaluation eval) {
        this.player = player;
        this.def = def;
        this.ability = ability;
        this.copies = copies;
        this.primary = primary;
        this.eval = eval;
    }

    /** Valor efetivo do stat (todas as camadas) agregado entre as copias equipadas. NaN se o stat nao existe. */
    public double stat(String id) {
        RelicStatDef stat = def.stat(id).orElse(null);
        if (stat == null) return Double.NaN;
        List<Double> values = new ArrayList<>(copies.size());
        for (RelicRules.Equipped e : copies) values.add(eval.effective(def, current(e.slot()), stat).total());
        // Etapa 4.18.4 (correcao): as copias de um grupo sao da mesma categoria; vale o empilhamento DELA (override do
        // equip da 4.18.0), nao o geral
        return def.stacking(primary.category()).aggregate(stat, values);
    }

    public int intStat(String id) { return (int) Math.round(stat(id)); }

    /** Copia principal como esta gravada agora (depois de mudancas de estado nesta mesma chamada). */
    public RelicInstance instance() { return current(primary.slot()); }

    private RelicInstance current(int slot) {
        RelicInstance r = RelicService.equippedInstance(player, slot);
        return r != null ? r : primary.instance();
    }

    public long now() { return player.level().getGameTime(); }

    public int level() { return eval.level(def, instance()); }

    public int mode() { return (int) Math.round(instance().stateOr(ability.modeKey(), 0)); }

    public String modeId() { return ability.modes().isEmpty() ? "" : ability.modes().get(Math.floorMod(mode(), ability.modes().size())); }

    public double state(String key, double fallback) { return instance().stateOr(key, fallback); }

    /** Grava estado persistente na copia principal (sincronizado com o dono no fim do despacho). */
    public void setState(String key, double value) {
        RelicService.updateEquipped(player, primary.slot(), instance().withState(key, value));
    }

    /** Estado transitorio do jogador (combos, protecoes): nao e salvo. */
    public RelicRuntime runtime() { return RelicService.runtime(player); }

    /** Chave de estado transitorio exclusiva desta habilidade. */
    public String key(String name) { return def.id() + "/" + ability.id() + "/" + name; }

    public boolean onCooldown() {
        return ability.cooldownStat().isPresent() && !RelicCooldowns.ready(instance().state().get(ability.cooldownKey()), now());
    }

    /** Inicia a recarga simples da habilidade (reativas; as ativas o framework inicia). */
    public void startCooldown() {
        ability.cooldownStat().ifPresent(s -> setState(ability.cooldownKey(), now() + RelicCooldowns.ticks(stat(s))));
    }

    /** XP de progresso para a copia principal (com anti-farm; reliquia sem progresso ignora). */
    public int awardXp(String source, double amount) { return RelicService.awardXp(player, primary.slot(), source, amount); }

    /** Estado animado "ativada" no visual da copia, visto por quem esta perto. */
    public void pulse(int kind) { RelicService.pulse(player, primary.slot(), kind); }
}
