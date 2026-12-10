package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Caminhos de especializacao de um tipo de reliquia (Etapa 4.18.1): a mesma definicao evolui para estilos de jogo
 * diferentes sem virar outra reliquia. Por dados: nenhum nome de caminho e fixo no Core (ofensivo/defensivo/utilitario
 * sao so exemplos dos fixtures).
 *
 * <p>Regras ({@link #check}): um caminho por {@code tier} (caminhos do mesmo tier sao mutuamente exclusivos), nivel e
 * patente minimos, caminhos exigidos ({@code requires}, todos), caminhos que excluem ({@code excludes}). A escolha e
 * explicita, no servidor, gravada na copia ({@link RelicInstance#specializations}) e nunca sorteia nada de novo. Trocar
 * de caminho ({@code respec}) so existe para desenvolvimento ({@code reset: "admin"}, padrao): uma economia de troca
 * aguarda decisao do dono.
 *
 * @param unlockLevel nivel minimo padrao dos caminhos
 * @param reset       quem pode desfazer a escolha: {@code admin} (so comando de desenvolvimento) ou {@code none}
 * @param paths       caminhos (no maximo {@link #MAX_PATHS})
 */
public record RelicSpecializationDef(int unlockLevel, String reset, List<Path> paths) {
    public static final int MAX_PATHS = 12, MAX_TIERS = 4;

    /**
     * Um caminho. Textos: {@code <chave da reliquia>.spec.<id>} e {@code .desc} ({@code name} = texto reserva).
     *
     * @param tier     grupo de escolha exclusiva (1..4)
     * @param level    nivel minimo (0 = o {@code unlock_level} do bloco)
     * @param rank     patente minima, opcional
     * @param requires caminhos que precisam estar escolhidos antes
     * @param excludes caminhos incompativeis (de outros tiers)
     */
    public record Path(String id, int tier, int level, Optional<String> rank, List<String> requires, List<String> excludes, String name) {
        public static final Codec<Path> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Path::id),
                Codec.INT.optionalFieldOf("tier", 1).forGetter(Path::tier),
                Codec.INT.optionalFieldOf("level", 0).forGetter(Path::level),
                Codec.STRING.optionalFieldOf("rank").forGetter(Path::rank),
                Codec.STRING.listOf().optionalFieldOf("requires", List.of()).forGetter(Path::requires),
                Codec.STRING.listOf().optionalFieldOf("excludes", List.of()).forGetter(Path::excludes),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Path::name)).apply(i, Path::new));

        public Path {
            if (rank == null) rank = Optional.empty();
            requires = List.copyOf(requires);
            excludes = List.copyOf(excludes);
        }
    }

    private static final Codec<String> RESET_CODEC = Codec.STRING.comapFlatMap(s -> {
        String k = s.toLowerCase(Locale.ROOT);
        return k.equals("admin") || k.equals("none") ? DataResult.success(k) : DataResult.error(() -> "unknown specialization reset '" + s + "' (admin, none)");
    }, s -> s);

    public static final Codec<RelicSpecializationDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("unlock_level", 1).forGetter(RelicSpecializationDef::unlockLevel),
            RESET_CODEC.optionalFieldOf("reset", "admin").forGetter(RelicSpecializationDef::reset),
            Path.CODEC.listOf().fieldOf("paths").forGetter(RelicSpecializationDef::paths)).apply(i, RelicSpecializationDef::new));

    public RelicSpecializationDef {
        if (reset == null) reset = "admin";
        paths = List.copyOf(paths);
    }

    public Set<String> ids() {
        Set<String> out = new LinkedHashSet<>();
        for (Path p : paths) out.add(p.id());
        return out;
    }

    public Optional<Path> path(String id) {
        for (Path p : paths) if (p.id().equals(id)) return Optional.of(p);
        return Optional.empty();
    }

    /** Nivel minimo efetivo de um caminho. */
    public int levelOf(Path p) { return Math.max(1, p.level() > 0 ? p.level() : unlockLevel); }

    String problem(int maxLevel, Set<String> ranks) {
        if (paths.isEmpty()) return "specializations: at least one path";
        if (paths.size() > MAX_PATHS) return "specializations: at most " + MAX_PATHS + " paths";
        if (unlockLevel < 1 || unlockLevel > maxLevel) return "specializations: unlock_level must be in [1, max_level]";
        Set<String> ids = new HashSet<>();
        for (Path p : paths) {
            if (!p.id().matches("[a-z0-9_]+")) return "specialization id '" + p.id() + "' must be [a-z0-9_]+";
            if (!ids.add(p.id())) return "duplicate specialization " + p.id();
        }
        for (Path p : paths) {
            if (p.tier() < 1 || p.tier() > MAX_TIERS) return "specialization " + p.id() + ": tier must be in [1, " + MAX_TIERS + "]";
            if (levelOf(p) > maxLevel) return "specialization " + p.id() + ": level above max_level";
            if (p.rank().isPresent() && !ranks.contains(p.rank().get())) return "specialization " + p.id() + ": unknown rank " + p.rank().get();
            for (String r : p.requires()) {
                if (!ids.contains(r) || r.equals(p.id())) return "specialization " + p.id() + ": unknown/self requirement " + r;
                Path req = path(r).orElseThrow();
                if (req.tier() >= p.tier()) return "specialization " + p.id() + ": requires " + r + " from the same or a later tier";
            }
            for (String x : p.excludes()) if (!ids.contains(x) || x.equals(p.id())) return "specialization " + p.id() + ": unknown/self exclusion " + x;
        }
        return null;
    }

    /** Por que um caminho (nao) pode ser escolhido agora. */
    public enum Check {
        OK, UNKNOWN, ALREADY_CHOSEN, TIER_TAKEN, LEVEL, RANK, REQUIRES, EXCLUDED;
        public boolean ok() { return this == OK; }
        public String translationKey() { return "msg.respectcraft.relic.spec." + name().toLowerCase(Locale.ROOT); }
    }

    /**
     * Pode escolher {@code id} com {@code chosen} ja escolhidos, no nivel {@code level}? Puro (o servidor chama antes de
     * gravar; a interface usa para os rotulos). Mesmo pedido repetido = {@code ALREADY_CHOSEN} (idempotente).
     */
    public Check check(RelicProgressionDef prog, Collection<String> chosen, String id, int level) {
        Path p = path(id).orElse(null);
        if (p == null) return Check.UNKNOWN;
        if (chosen.contains(id)) return Check.ALREADY_CHOSEN;
        for (String c : chosen) {
            Path other = path(c).orElse(null);
            if (other != null && other.tier() == p.tier()) return Check.TIER_TAKEN;
            if (other != null && (other.excludes().contains(id) || p.excludes().contains(c))) return Check.EXCLUDED;
        }
        if (level < levelOf(p)) return Check.LEVEL;
        if (p.rank().isPresent() && level < prog.rankLevel(p.rank().get())) return Check.RANK;
        for (String r : p.requires()) if (!chosen.contains(r)) return Check.REQUIRES;
        return Check.OK;
    }

    /**
     * Escolhas gravadas que ainda valem para esta definicao (caminho que sumiu dos dados fica gravado mas nao age; nada e
     * apagado). Mantem a ordem e no maximo uma por tier.
     */
    public List<String> effective(List<String> stored) {
        List<String> out = new ArrayList<>();
        Map<Integer, String> tiers = new HashMap<>();
        for (String s : stored) {
            Path p = path(s).orElse(null);
            if (p == null || tiers.putIfAbsent(p.tier(), s) != null) continue;
            out.add(s);
        }
        return out;
    }
}
