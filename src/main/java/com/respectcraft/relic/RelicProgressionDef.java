package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Progresso opcional de uma copia (Etapa 4.14; ampliado na Etapa 4.18.1 — Relic Mastery & Progression): experiencia
 * propria, curva de niveis, patentes (ranks), fontes de XP, portoes de progresso, modificadores de propriedades por
 * nivel/patente/especializacao, caminhos de especializacao e estagios visuais. Reliquia sem este bloco e completa desde
 * a descoberta (nivel 1, a interface nao mostra barra) e nada abaixo vale para ela.
 *
 * <p>Anti-farm: cada fonte tem minimo por evento, intervalo minimo entre premios, teto por minuto e (4.18.1) teto por
 * hora, teto por alvo, recusa de criaturas de spawner e de jogador parado ({@link RelicProgression#award}); XP causada
 * por efeitos de reliquias nunca gera XP (guarda de recursao no servico). Transferencia de XP e uso de duplicatas sao
 * so contratos de planejamento ({@link RelicTransfer}); nada e consumido.
 *
 * @param maxLevel        nivel maximo (1..100)
 * @param baseXp          XP do nivel 1 para o 2 (curvas {@code geometric} e {@code linear})
 * @param growth          crescimento por nivel da curva {@code geometric} (XP do nivel k = base * growth^(k-1))
 * @param curve           forma da curva: {@code geometric} (padrao), {@code linear} (base + step*(k-1)) ou {@code table}
 * @param step            acrescimo por nivel da curva {@code linear}
 * @param table           XP de cada degrau (nivel k -> k+1) da curva {@code table} (ao menos max_level-1 valores)
 * @param xpMultiplier    multiplicador de toda XP premiada por fonte (0..10)
 * @param ranks           patentes por nivel (rotulo {@code relic.respectcraft.rank.<id>}, {@code name} = texto reserva)
 * @param sources         fontes de XP por id (ver {@link RelicXpSources}); so as listadas premiam esta reliquia
 * @param gates           portoes: o nivel {@code level} so e alcancado com as condicoes valendo
 * @param modifiers       modificadores de stats pelo progresso ({@link RelicProgressModifier})
 * @param specializations caminhos de especializacao ({@link RelicSpecializationDef})
 * @param visualStages    estagios visuais por progresso ({@link RelicVisualStage}); so visual
 */
public record RelicProgressionDef(int maxLevel, double baseXp, double growth, String curve, double step, List<Integer> table,
                                  double xpMultiplier, List<Rank> ranks, Map<String, Source> sources, List<Gate> gates,
                                  List<RelicProgressModifier> modifiers, Optional<RelicSpecializationDef> specializations,
                                  List<RelicVisualStage> visualStages) {
    /** Teto absoluto da XP total de uma copia (protege o {@code int} gravado e os calculos). */
    public static final int MAX_TOTAL_XP = 1_000_000_000;
    public static final int MAX_LEVEL = 100, MAX_SOURCES = 16, MAX_MODIFIERS = 64, MAX_STAGES = 16, MAX_GATES = 16;
    public static final Set<String> CURVES = Set.of("geometric", "linear", "table");

    /** Construtor curto (formato da Etapa 4.14: curva geometrica, sem portoes, modificadores nem especializacoes). */
    public RelicProgressionDef(int maxLevel, double baseXp, double growth, List<Rank> ranks, Map<String, Source> sources) {
        this(maxLevel, baseXp, growth, "geometric", 0.0, List.of(), 1.0, ranks, sources, List.of(), List.of(), Optional.empty(), List.of());
    }

    public record Rank(String id, int level, String name) {
        public Rank(String id, int level) { this(id, level, ""); }
        public static final Codec<Rank> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Rank::id),
                Codec.INT.fieldOf("level").forGetter(Rank::level),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Rank::name)).apply(i, Rank::new));
        public String translationKey() { return "relic.respectcraft.rank." + id; }
    }

    /**
     * Fonte de XP: {@code perUnit} por unidade do evento (dano, uso...), so com pelo menos {@code minAmount}, no maximo um
     * premio a cada {@code cooldownTicks}, no maximo {@code capPerMinute} XP por minuto de jogo e (4.18.1)
     * {@code capPerHour} por hora de jogo (0 = sem teto horario), {@code perTargetCap} XP por alvo ainda guardado na
     * memoria curta de alvos (0 = sem teto), {@code allowSpawner} (criaturas de spawner contam) e {@code allowIdle}
     * (jogador parado ha mais que o limite de inatividade conta).
     */
    public record Source(double perUnit, double minAmount, int cooldownTicks, int capPerMinute, int capPerHour, int perTargetCap,
                         boolean allowSpawner, boolean allowIdle) {
        public Source(double perUnit, double minAmount, int cooldownTicks, int capPerMinute) {
            this(perUnit, minAmount, cooldownTicks, capPerMinute, 0, 0, false, false);
        }

        public static final Codec<Source> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("xp_per_unit", 1.0).forGetter(Source::perUnit),
                Codec.DOUBLE.optionalFieldOf("min_amount", 0.0).forGetter(Source::minAmount),
                Codec.INT.optionalFieldOf("cooldown_ticks", 20).forGetter(Source::cooldownTicks),
                Codec.INT.optionalFieldOf("cap_per_minute", 60).forGetter(Source::capPerMinute),
                Codec.INT.optionalFieldOf("cap_per_hour", 0).forGetter(Source::capPerHour),
                Codec.INT.optionalFieldOf("per_target_cap", 0).forGetter(Source::perTargetCap),
                Codec.BOOL.optionalFieldOf("allow_spawner", false).forGetter(Source::allowSpawner),
                Codec.BOOL.optionalFieldOf("allow_idle", false).forGetter(Source::allowIdle)).apply(i, Source::new));

        String problem(String id) {
            if (!Double.isFinite(perUnit) || !Double.isFinite(minAmount)) return "progression source " + id + ": values must be finite";
            if (perUnit < 0 || minAmount < 0 || cooldownTicks < 0 || capPerMinute < 0 || capPerHour < 0 || perTargetCap < 0) {
                return "progression source " + id + ": negative values";
            }
            if (perUnit > 10_000 || cooldownTicks > 72_000 || capPerMinute > 100_000 || capPerHour > 1_000_000) {
                return "progression source " + id + ": unreasonable values (xp_per_unit <= 10000, cooldown_ticks <= 72000, caps <= 100000/1000000)";
            }
            return null;
        }
    }

    /**
     * Portao de progresso: o nivel {@code level} (e os acima dele) so e alcancado com as {@code conditions} valendo no
     * portador e, com {@code requiresSpecialization}, com ao menos uma especializacao escolhida. Fechado, a XP que
     * passaria do portao nao e premiada (nunca e ganha e depois apagada).
     */
    public record Gate(int level, List<RelicCondition> conditions, boolean requiresSpecialization) {
        public static final Codec<Gate> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("level").forGetter(Gate::level),
                RelicCondition.CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(Gate::conditions),
                Codec.BOOL.optionalFieldOf("requires_specialization", false).forGetter(Gate::requiresSpecialization)
        ).apply(i, Gate::new));

        public Gate {
            conditions = List.copyOf(conditions);
        }
    }

    private static final Codec<String> CURVE_CODEC = Codec.STRING.comapFlatMap(s -> {
        String k = s.toLowerCase(Locale.ROOT);
        return CURVES.contains(k) ? DataResult.success(k) : DataResult.error(() -> "unknown progression curve '" + s + "' (geometric, linear, table)");
    }, s -> s);

    public static final Codec<RelicProgressionDef> CODEC = RecordCodecBuilder.<RelicProgressionDef>create(i -> i.group(
            Codec.INT.optionalFieldOf("max_level", 10).forGetter(RelicProgressionDef::maxLevel),
            Codec.DOUBLE.optionalFieldOf("base_xp", 50.0).forGetter(RelicProgressionDef::baseXp),
            Codec.DOUBLE.optionalFieldOf("growth", 1.3).forGetter(RelicProgressionDef::growth),
            CURVE_CODEC.optionalFieldOf("curve", "geometric").forGetter(RelicProgressionDef::curve),
            Codec.DOUBLE.optionalFieldOf("step", 0.0).forGetter(RelicProgressionDef::step),
            Codec.INT.listOf().optionalFieldOf("table", List.of()).forGetter(RelicProgressionDef::table),
            Codec.DOUBLE.optionalFieldOf("xp_multiplier", 1.0).forGetter(RelicProgressionDef::xpMultiplier),
            Rank.CODEC.listOf().optionalFieldOf("ranks", List.of()).forGetter(RelicProgressionDef::ranks),
            Codec.unboundedMap(Codec.STRING, Source.CODEC).optionalFieldOf("sources", Map.of()).forGetter(RelicProgressionDef::sources),
            Gate.CODEC.listOf().optionalFieldOf("gates", List.of()).forGetter(RelicProgressionDef::gates),
            RelicProgressModifier.CODEC.listOf().optionalFieldOf("modifiers", List.of()).forGetter(RelicProgressionDef::modifiers),
            RelicSpecializationDef.CODEC.optionalFieldOf("specializations").forGetter(RelicProgressionDef::specializations),
            RelicVisualStage.CODEC.listOf().optionalFieldOf("visual_stages", List.of()).forGetter(RelicProgressionDef::visualStages)
    ).apply(i, RelicProgressionDef::new)).validate(p -> p.problem() == null ? DataResult.success(p) : DataResult.error(p::problem));

    public RelicProgressionDef {
        if (curve == null) curve = "geometric";
        table = List.copyOf(table);
        ranks = List.copyOf(ranks);
        sources = Collections.unmodifiableMap(new LinkedHashMap<>(sources)); // ordem declarada (Map.copyOf embaralha por JVM)
        gates = List.copyOf(gates);
        modifiers = List.copyOf(modifiers);
        if (specializations == null) specializations = Optional.empty();
        visualStages = List.copyOf(visualStages);
    }

    /** Coerencia interna (os stats referenciados pelos modificadores sao conferidos pela definicao). {@code null} = ok. */
    public String problem() {
        if (maxLevel < 1 || maxLevel > MAX_LEVEL) return "progression.max_level must be in [1, " + MAX_LEVEL + "]";
        if (!Double.isFinite(baseXp) || !Double.isFinite(growth) || !Double.isFinite(step)) return "progression: base_xp/growth/step must be finite";
        if (!(baseXp > 0) || growth < 1 || growth > 3) return "progression: base_xp > 0 and growth in [1, 3]";
        if (step < 0 || step > 1_000_000) return "progression: step must be in [0, 1000000]";
        if ("table".equals(curve)) {
            if (table.size() < maxLevel - 1) return "progression: table needs at least max_level - 1 (" + (maxLevel - 1) + ") values";
            for (int v : table) if (v < 1) return "progression: table values must be >= 1";
        } else if (!table.isEmpty()) return "progression: 'table' is only used with \"curve\": \"table\"";
        if (!Double.isFinite(xpMultiplier) || xpMultiplier < 0 || xpMultiplier > 10) return "progression: xp_multiplier must be in [0, 10]";
        long total = 0;
        for (int k = 1; k < maxLevel; k++) {
            total += RelicProgression.stepXp(this, k);
            if (total > MAX_TOTAL_XP) return "progression: total XP to max_level exceeds " + MAX_TOTAL_XP;
        }
        Set<String> rankIds = new HashSet<>();
        for (Rank r : ranks) {
            if (!r.id().matches("[a-z0-9_]+")) return "progression: rank id '" + r.id() + "' must be [a-z0-9_]+";
            if (!rankIds.add(r.id())) return "progression: duplicate rank " + r.id();
            if (r.level() < 1 || r.level() > maxLevel) return "progression: rank " + r.id() + " outside [1, max_level]";
        }
        if (sources.size() > MAX_SOURCES) return "progression: at most " + MAX_SOURCES + " sources";
        for (var e : sources.entrySet()) {
            if (!e.getKey().matches("[a-z0-9_]+")) return "progression source '" + e.getKey() + "' must be [a-z0-9_]+";
            String s = e.getValue().problem(e.getKey());
            if (s != null) return s;
        }
        if (gates.size() > MAX_GATES) return "progression: at most " + MAX_GATES + " gates";
        for (Gate g : gates) if (g.level() < 2 || g.level() > maxLevel) return "progression: gate level must be in [2, max_level]";
        if (modifiers.size() > MAX_MODIFIERS) return "progression: at most " + MAX_MODIFIERS + " modifiers";
        Set<String> specIds = specializations.map(RelicSpecializationDef::ids).orElse(Set.of());
        if (specializations.isPresent()) {
            String s = specializations.get().problem(maxLevel, rankIds);
            if (s != null) return s;
        }
        for (RelicProgressModifier m : modifiers) {
            String s = m.problem(maxLevel, rankIds, specIds);
            if (s != null) return s;
        }
        if (visualStages.size() > MAX_STAGES) return "progression: at most " + MAX_STAGES + " visual stages";
        Set<String> stageIds = new HashSet<>();
        for (RelicVisualStage v : visualStages) {
            if (!stageIds.add(v.id())) return "progression: duplicate visual stage " + v.id();
            String s = v.problem(maxLevel, rankIds, specIds);
            if (s != null) return s;
        }
        return null;
    }

    public Optional<Rank> rankById(String id) {
        for (Rank r : ranks) if (r.id().equals(id)) return Optional.of(r);
        return Optional.empty();
    }

    /** Nivel em que a patente comeca ({@code Integer.MAX_VALUE} = patente desconhecida: nunca alcancada). */
    public int rankLevel(String id) { return rankById(id).map(Rank::level).orElse(Integer.MAX_VALUE); }
}
