package com.respectcraft.relic.synergy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/**
 * Gerador deterministico (semente fixa) de reliquias, conjuntos equipados e catalogos SINTETICOS para os testes de
 * propriedade e a simulacao (Etapa 4.18.4). Os ids sao {@code fuzz:*}: nada aqui e conteudo de jogo.
 */
public final class SynergyFuzz {
    public static final List<String> ATTRIBUTES = List.of("strength", "dexterity", "constitution", "intelligence", "wisdom", "charisma");
    public static final List<String> STATS = List.of("damage", "range", "cooldown", "cost", "chance", "duration");
    public static final List<String> PLAYER_ATTRIBUTES = List.of("minecraft:generic.armor", "minecraft:generic.attack_damage",
            "minecraft:generic.movement_speed", "minecraft:generic.max_health");
    static final List<String> TAGS = List.of("fire", "ice", "storm", "earth", "void", "light", "beast", "arcane");
    static final List<String> CLASSES = List.of("offense", "defense", "utility", "mobility");
    static final List<String> ELEMENTS = List.of("", "fuzz:fire", "fuzz:ice", "fuzz:storm");

    private final Random rng;
    private final int relicPool;
    private final int externals;

    public SynergyFuzz(long seed, int relicPool, int externals) {
        this.rng = new Random(seed);
        this.relicPool = Math.max(1, relicPool);
        this.externals = Math.max(0, externals);
    }

    public Random random() { return rng; }

    String relicId(int i) { return "fuzz:relic_" + i; }

    /** Propriedades fixas por id (mesma reliquia = mesmas tags), derivadas do indice. */
    SynergyMember member(int slot, int relic, String instance, int level, int stage, boolean dev) {
        Set<String> tags = Set.of(TAGS.get(relic % TAGS.size()), TAGS.get((relic * 7 + 3) % TAGS.size()));
        return new SynergyMember(slot, slot < 2 ? SlotRole.PRIMARY : SlotRole.SECONDARY, relicId(relic), instance,
                CLASSES.get(relic % CLASSES.size()), tags, relic % 5, level, stage, level >= 5 ? Set.of("path_a") : Set.of(), dev);
    }

    public SynergySnapshot snapshot() {
        int n = rng.nextInt(9); // 0..8 encaixes ocupados
        List<SynergyMember> ms = new ArrayList<>();
        List<Integer> slots = new ArrayList<>(List.of(0, 1, 2, 3, 4, 5, 6, 7));
        java.util.Collections.shuffle(slots, rng);
        for (int i = 0; i < n; i++) {
            int relic = rng.nextInt(relicPool);
            ms.add(member(slots.get(i), relic, "i" + rng.nextInt(1 << 20), 1 + rng.nextInt(10), rng.nextInt(4), rng.nextInt(4) == 0));
        }
        Map<String, Integer> attrs = new TreeMap<>();
        for (String a : ATTRIBUTES) attrs.put(a, 1 + rng.nextInt(10));
        return new SynergySnapshot(ms, attrs, ELEMENTS.get(rng.nextInt(ELEMENTS.size())));
    }

    MemberSelector selector() {
        return switch (rng.nextInt(4)) {
            case 0 -> MemberSelector.relic(relicId(rng.nextInt(relicPool)));
            case 1 -> MemberSelector.tag(TAGS.get(rng.nextInt(TAGS.size())));
            case 2 -> MemberSelector.classification(CLASSES.get(rng.nextInt(CLASSES.size())));
            default -> new MemberSelector(List.of(), List.of(), List.of(TAGS.get(rng.nextInt(TAGS.size()))),
                    rng.nextBoolean() ? Optional.of(SlotRole.PRIMARY) : Optional.empty(), rng.nextInt(3) - 1, rng.nextInt(4), rng.nextInt(2), Optional.empty());
        };
    }

    SynergyCondition condition(int depth) {
        int pick = rng.nextInt(depth >= 3 ? 6 : 9);
        return switch (pick) {
            case 0 -> new SynergyCondition.Count(selector(), 1 + rng.nextInt(2), rng.nextBoolean() ? -1 : 3);
            case 1 -> new SynergyCondition.Distinct(selector(), 1 + rng.nextInt(2));
            case 2 -> new SynergyCondition.Pair(selector(), selector());
            case 3 -> new SynergyCondition.Attribute(ATTRIBUTES.get(rng.nextInt(ATTRIBUTES.size())), 1 + rng.nextInt(5), 5 + rng.nextInt(6));
            case 4 -> new SynergyCondition.Element(List.of(ELEMENTS.get(1 + rng.nextInt(ELEMENTS.size() - 1))));
            case 5 -> externals == 0 ? SynergyCondition.TRUE : new SynergyCondition.External(rng.nextInt(externals), "ext");
            case 6 -> new SynergyCondition.All(List.of(condition(depth + 1), condition(depth + 1)));
            case 7 -> new SynergyCondition.Any(List.of(condition(depth + 1), condition(depth + 1)));
            default -> new SynergyCondition.Not(condition(depth + 1));
        };
    }

    StackingRule stacking() {
        StackingRule.Policy p = StackingRule.Policy.values()[rng.nextInt(StackingRule.Policy.values().length)];
        StackingRule r = StackingRule.of(p).withFalloff(rng.nextDouble());
        if (rng.nextBoolean()) r = r.withSoftCap(0.2, 0.5).withBounds(-0.5, 0.6);
        return r;
    }

    SynergyEffect effect(SynergyLimits limits, String group) {
        SynergyEffect.Kind kind = SynergyEffect.Kind.values()[rng.nextInt(3)];
        List<AttributeScale> scaling = rng.nextBoolean() ? List.of() : List.of(new AttributeScale(ATTRIBUTES.get(rng.nextInt(ATTRIBUTES.size())), rng.nextDouble() * 0.2 - 0.05, 3));
        return switch (kind) {
            case STAT -> new SynergyEffect(kind, selector(), STATS.get(rng.nextInt(STATS.size())), null,
                    (rng.nextDouble() * 2 - 0.5) * limits.maxStatBonus(), scaling, group, stacking());
            case ATTRIBUTE -> {
                SynergyEffect.Operation op = SynergyEffect.Operation.values()[rng.nextInt(3)];
                double cap = op == SynergyEffect.Operation.ADD ? limits.maxAttributeAdd() : limits.maxAttributeMultiply();
                yield new SynergyEffect(kind, null, PLAYER_ATTRIBUTES.get(rng.nextInt(PLAYER_ATTRIBUTES.size())), op,
                        (rng.nextDouble() * 2 - 1) * cap, scaling, group, stacking());
            }
            case FLAG -> new SynergyEffect(kind, null, "fuzz:flag_" + rng.nextInt(4), null, 0, List.of(), "", null);
        };
    }

    /** Catalogo aleatorio; parte das definicoes compartilha grupos (que o catalogo pode recusar por conflito). */
    public SynergyCatalog catalog(int definitions, SynergyLimits limits) {
        List<SynergyDefinition> defs = new ArrayList<>();
        for (int i = 0; i < definitions; i++) {
            int n = 1 + rng.nextInt(3);
            List<SynergyEffect> effects = new ArrayList<>();
            for (int k = 0; k < n; k++) effects.add(effect(limits, rng.nextInt(4) == 0 ? "fuzz:group_" + rng.nextInt(3) : ""));
            defs.add(new SynergyDefinition("fuzz:syn_" + i, rng.nextInt(5) == 0, condition(0), effects));
        }
        return SynergyCatalog.build(defs, limits, true, Set.of(), List.of());
    }

    /** Respostas externas aleatorias porem fixas por chamada desta funcao. */
    public SynergyCondition.Externals externals() {
        boolean[] v = new boolean[externals];
        for (int i = 0; i < externals; i++) v[i] = rng.nextBoolean();
        return i -> i >= 0 && i < v.length && v[i];
    }
}
