package com.respectcraft.relic.forge;

import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicProgression;
import com.respectcraft.relic.RelicProgressionDef;
import com.respectcraft.relic.RelicRequirement;
import com.respectcraft.relic.RelicRng;
import com.respectcraft.relic.RelicSpecializationDef;
import com.respectcraft.relic.RelicStatDef;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;

/**
 * Plano da Arcane Forge (Etapa 4.18.2) — <b>puro e deterministico</b>. A previa e o commit chamam a mesma funcao com os
 * mesmos dados; mesma receita + mesmas copias (na mesma ordem) + mesmo {@code serial} do diario do jogador = mesmo
 * resultado, mesmo id e mesmo {@link Plan#digest}. Nada aqui consome, grava ou sorteia de verdade: rolagens novas (so
 * quando a receita pede) vem da semente do plano ({@link RelicRng}), nunca de um gerador do servidor.
 *
 * <p>Regras fixas de seguranca: copia protegida nunca e consumida; equipada nunca e consumida sem
 * {@code allow_equipped}; a mesma copia nao entra duas vezes; definicao desconhecida (pacote desligado) recusa; o
 * primario do {@code evolve} mantem identidade, origem, sementes, flags, estado e (por padrao) rolagens e XP.
 */
public final class ForgePlanner {
    private ForgePlanner() {}

    /** Uma copia escolhida para um ingrediente (na ordem da receita). {@code def} nula = definicao desconhecida. */
    public record Slot(RelicDefinition def, RelicInstance instance, boolean equipped) {}

    /** Motivos de recusa. O ordinal vai pela rede: novos so no fim. */
    public enum Refusal {
        OK, UNKNOWN_RECIPE, WRONG_COUNT, MISSING_INPUT, UNKNOWN_DEFINITION, REQUIREMENT, DUPLICATE_INPUT, PROTECTED, EQUIPPED,
        OUTPUT_UNKNOWN, CROSS_DEFINITION, NO_EFFECT, DEV_ONLY;
        public boolean ok() { return this == OK; }
        public String translationKey() { return "forge.respectcraft.refusal." + name().toLowerCase(Locale.ROOT); }
        public static Refusal byOrdinal(int o) { Refusal[] v = values(); return o >= 0 && o < v.length ? v[o] : UNKNOWN_RECIPE; }
    }

    /**
     * @param input       indice do ingrediente que recusou (-1 = nenhum/geral)
     * @param detail      motivo do {@link RelicRequirement} quando {@code REQUIREMENT}
     * @param result      copia resultante (evolve: o primario depois; create: a nova copia), nula se recusado
     * @param newIdentity create (copia nova) x evolve (mesma identidade)
     */
    public record Plan(Refusal refusal, int input, RelicRequirement.Result detail, RelicInstance result, boolean newIdentity,
                       List<UUID> consumed, List<UUID> retained, int xpGained, int levelBefore, int levelAfter, long overflow, long digest) {
        public boolean ok() { return refusal.ok(); }

        static Plan refuse(Refusal r, int input) { return refuse(r, input, RelicRequirement.Result.OK); }

        static Plan refuse(Refusal r, int input, RelicRequirement.Result detail) {
            return new Plan(r, input, detail, null, false, List.of(), List.of(), 0, 0, 0, 0, 0L);
        }
    }

    public static Plan plan(ForgeRecipe recipe, List<Slot> slots, long serial, boolean allowDevOnly,
                            Function<net.minecraft.resources.ResourceLocation, RelicDefinition> defs, String finder) {
        if (recipe == null) return Plan.refuse(Refusal.UNKNOWN_RECIPE, -1);
        if (recipe.devOnly() && !allowDevOnly) return Plan.refuse(Refusal.DEV_ONLY, -1);
        List<ForgeRecipe.Input> inputs = recipe.inputs();
        if (slots == null || slots.size() != inputs.size()) return Plan.refuse(Refusal.WRONG_COUNT, -1);
        Set<UUID> seen = new HashSet<>();
        for (int k = 0; k < slots.size(); k++) {
            Slot s = slots.get(k);
            if (s == null || s.instance() == null) return Plan.refuse(Refusal.MISSING_INPUT, k);
            if (!seen.add(s.instance().instanceId())) return Plan.refuse(Refusal.DUPLICATE_INPUT, k);
            if (s.def() == null) return Plan.refuse(Refusal.UNKNOWN_DEFINITION, k);
        }
        for (int k = 0; k < slots.size(); k++) {
            Slot s = slots.get(k);
            ForgeRecipe.Input in = inputs.get(k);
            RelicRequirement.Result r = in.requirement().test(s.def(), s.instance());
            if (!r.ok()) return Plan.refuse(Refusal.REQUIREMENT, k, r);
            if (in.consume() && s.instance().protectedFlag()) return Plan.refuse(Refusal.PROTECTED, k);
            if (in.consume() && s.equipped() && !recipe.allowEquipped()) return Plan.refuse(Refusal.EQUIPPED, k);
        }
        ForgeRecipe.Output out = recipe.output();
        boolean evolve = recipe.mode() == ForgeRecipe.Mode.EVOLVE;
        int pi = recipe.primaryIndex();
        Slot primary = pi >= 0 ? slots.get(pi) : null;
        RelicDefinition resultDef = out.relic().map(defs).orElse(evolve ? primary.def() : null);
        if (resultDef == null) return Plan.refuse(Refusal.OUTPUT_UNKNOWN, -1);

        long seed = seed(recipe, slots, serial);

        // ---- XP (por receita: razao, definicao cruzada, manter a do primario)
        long contributed = 0;
        for (int k = 0; k < slots.size(); k++) {
            ForgeRecipe.Input in = inputs.get(k);
            if (!in.xp() || (evolve && k == pi)) continue;
            Slot s = slots.get(k);
            if (!out.crossDefinition() && !s.def().id().equals(resultDef.id())) return Plan.refuse(Refusal.CROSS_DEFINITION, k);
            contributed += (long) Math.floor(s.instance().xp() * out.xpRatio());
        }
        RelicProgressionDef prog = resultDef.progression().orElse(null);
        int baseXp = evolve && out.keepXp() ? primary.instance().xp() : 0;
        int levelBefore = evolve ? RelicProgression.level(primary.def(), primary.instance()) : 1;
        int xp;
        long overflow;
        if (prog == null) {
            xp = 0;
            overflow = contributed;
        } else if (baseXp >= RelicProgression.maxXp(prog)) {
            // Ja no teto (ou acima, por curva reduzida): nunca tira XP; tudo que chegaria e excesso.
            xp = baseXp;
            overflow = contributed;
        } else {
            xp = RelicProgression.addXp(prog, baseXp, contributed);
            overflow = (long) baseXp + contributed - xp;
        }
        int levelAfter = prog == null ? 1 : RelicProgression.level(prog, xp);

        // ---- identidade
        RelicInstance base;
        if (evolve) {
            base = primary.instance();
        } else {
            UUID id = new UUID(RelicRng.mix(seed, "identity:hi"), RelicRng.mix(seed, "identity:lo"));
            String origin = resultDef.origin().generate(new SplittableRandom(RelicRng.mix(seed, "origin")));
            base = new RelicInstance(id, resultDef.id(), resultDef.version(), origin, RelicRng.mix(seed, "seed"),
                    RelicRng.mix(seed, "cosmetic"), Map.of(), 0, Map.of(), new RelicInstance.Acquisition("arcane_forge", 0L, finder), 0);
        }
        boolean sameDef = evolve && resultDef.id().equals(primary.def().id());

        // ---- rolagens intrinsecas
        Map<String, RelicInstance.Roll> rolls = rolls(recipe, slots, resultDef, evolve ? primary : null, sameDef, seed);

        // ---- especializacoes
        List<String> specs = specializations(recipe, slots, resultDef, primary, levelAfter);

        RelicInstance result = new RelicInstance(base.instanceId(), resultDef.id(), sameDef ? base.defVersion() : resultDef.version(),
                base.origin(), base.seed(), base.cosmeticSeed(), rolls, xp, evolve ? base.state() : Map.of(), base.acquired(),
                evolve ? base.flags() : 0, specs);

        List<UUID> consumed = new ArrayList<>(), retained = new ArrayList<>();
        for (int k = 0; k < slots.size(); k++) (inputs.get(k).consume() ? consumed : retained).add(slots.get(k).instance().instanceId());
        if (evolve && consumed.isEmpty() && result.equals(primary.instance())) return Plan.refuse(Refusal.NO_EFFECT, -1);
        int gained = xp - Math.min(baseXp, xp);
        long digest = digest(recipe, serial, slots, result, consumed);
        return new Plan(Refusal.OK, -1, RelicRequirement.Result.OK, result, !evolve, List.copyOf(consumed), List.copyOf(retained),
                gained, levelBefore, levelAfter, overflow, digest);
    }

    /** Semente do plano: serial do diario, receita e as copias na ordem (id + semente mecanica). */
    public static long seed(ForgeRecipe recipe, List<Slot> slots, long serial) {
        long s = RelicRng.mix(serial, "arcane_forge:" + recipe.id());
        for (Slot slot : slots) {
            s = RelicRng.mix(s, slot.instance().instanceId().toString());
            s = RelicRng.mix(s, Long.toString(slot.instance().seed()));
        }
        return s;
    }

    private static Map<String, RelicInstance.Roll> rolls(ForgeRecipe recipe, List<Slot> slots, RelicDefinition resultDef, Slot primary,
                                                         boolean sameDef, long seed) {
        ForgeRecipe.Output out = recipe.output();
        Map<String, RelicInstance.Roll> rolls = new LinkedHashMap<>();
        Map<String, Double> groups = new HashMap<>();
        long rollSeed = RelicRng.mix(seed, "rolls");
        for (RelicStatDef stat : resultDef.stats()) {
            String id = stat.id();
            Double fixed = out.fixed().get(id);
            if (fixed != null) {
                rolls.put(id, fromQuality(stat, fixed));
                continue;
            }
            RelicInstance.Roll roll = switch (out.rolls()) {
                case KEEP -> {
                    if (primary != null) {
                        RelicInstance.Roll own = primary.instance().rolls().get(id);
                        yield own == null ? null : sameDef ? own : fromQuality(stat, own.q());
                    }
                    RelicInstance.Roll first = null;
                    for (int k = 0; k < slots.size() && first == null; k++) {
                        if (recipe.inputs().get(k).weight() > 0) first = slots.get(k).instance().rolls().get(id);
                    }
                    yield first == null ? null : fromQuality(stat, first.q());
                }
                case WEIGHTED, BEST -> {
                    double sum = 0, weights = 0, best = -1;
                    for (int k = 0; k < slots.size(); k++) {
                        double w = recipe.inputs().get(k).weight();
                        RelicInstance.Roll r = slots.get(k).instance().rolls().get(id);
                        if (w <= 0 || r == null) continue;
                        sum += r.q() * w;
                        weights += w;
                        best = Math.max(best, r.q());
                    }
                    if (weights <= 0) yield null;
                    yield fromQuality(stat, out.rolls() == ForgeRecipe.Rolls.BEST ? best : sum / weights);
                }
                case NEW -> RelicRng.roll(stat, rollSeed, groups);
            };
            if (roll == null) roll = out.missing() == ForgeRecipe.Missing.NEW ? RelicRng.roll(stat, rollSeed, groups) : fromQuality(stat, 0.0);
            rolls.put(id, roll);
        }
        return rolls;
    }

    private static RelicInstance.Roll fromQuality(RelicStatDef stat, double q) {
        if (stat.fixed()) return new RelicInstance.Roll(1.0, stat.min());
        double clamped = Math.max(0, Math.min(1, q));
        double value = stat.valueOf(clamped);
        return new RelicInstance.Roll(stat.qualityOf(value), value);
    }

    private static List<String> specializations(ForgeRecipe recipe, List<Slot> slots, RelicDefinition resultDef, Slot primary, int level) {
        ForgeRecipe.Specs mode = recipe.output().specializations();
        if (mode == ForgeRecipe.Specs.NONE) return List.of();
        List<String> list = new ArrayList<>(primary == null ? List.of() : primary.instance().specializations());
        if (mode == ForgeRecipe.Specs.KEEP) return list;
        RelicProgressionDef prog = resultDef.progression().orElse(null);
        RelicSpecializationDef spec = prog == null ? null : prog.specializations().orElse(null);
        if (spec == null) return list;
        for (int k = 0; k < slots.size(); k++) {
            if (!recipe.inputs().get(k).specializations() || slots.get(k) == primary) continue;
            Slot s = slots.get(k);
            for (String path : RelicProgression.specializations(s.def(), s.instance())) {
                if (list.size() >= RelicInstance.MAX_SPECIALIZATIONS) break;
                if (spec.check(prog, spec.effective(list), path, level).ok()) list.add(path);
            }
        }
        return list;
    }

    /** Impressao do plano (sem o instante de aquisicao): a confirmacao tem de trazer exatamente esta. */
    static long digest(ForgeRecipe recipe, long serial, List<Slot> slots, RelicInstance result, List<UUID> consumed) {
        StringBuilder b = new StringBuilder(256);
        b.append(recipe.id()).append('|').append(serial);
        for (Slot s : slots) b.append('|').append(s.instance().instanceId());
        b.append("|=").append(result.instanceId()).append('|').append(result.definition()).append('|').append(result.defVersion())
                .append('|').append(result.origin()).append('|').append(result.seed()).append('|').append(result.cosmeticSeed())
                .append('|').append(result.xp()).append('|').append(result.flags()).append('|').append(result.specializations());
        for (Map.Entry<String, RelicInstance.Roll> e : new TreeMap<>(result.rolls()).entrySet()) {
            b.append('|').append(e.getKey()).append(':').append(Double.doubleToLongBits(e.getValue().q()))
                    .append(':').append(Double.doubleToLongBits(e.getValue().value()));
        }
        b.append("|-").append(consumed);
        long h = 0x5EED_F0E6EL;
        String text = b.toString();
        for (int k = 0; k < text.length(); k += 48) h = RelicRng.mix(h, text.substring(k, Math.min(text.length(), k + 48)));
        return h;
    }
}
