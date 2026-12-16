package com.respectcraft.relic.forge;

import java.util.List;
import java.util.Locale;

/**
 * Regras puras da fusao cinematografica da Arcane Forge (Etapa 4.18.3): familias de apresentacao, duracoes por porte,
 * batidas (beats) da sequencia e a resolucao do perfil de uma receita. Sem Minecraft, sem estado: servidor (efeitos
 * Calamidade, avanco de fase), cliente (modelos flutuantes) e self-test leem as MESMAS contas.
 *
 * <p><b>Mapeamento para as fases existentes</b> (nenhuma maquina de estados nova; {@link ForgePhase} continua sendo a
 * unica): 1 Preparacao = {@code PREPARING}/{@code RESONATING} (antes do commit; so ambiente, cancelavel) · 2 Convergencia,
 * 3 Ressonancia magica e 4 Acumulo = batidas de {@code FUSING} · 5 Impacto = inicio de {@code REVEALING} · 6 Materializacao
 * e 7 Revelacao = batidas de {@code REVEALING} · 8 Conclusao = {@code COMPLETED}. Tudo a partir de {@code FUSING} mostra um
 * resultado JA gravado: a apresentacao nunca decide nada.
 */
public final class ForgeFusion {
    private ForgeFusion() {}

    /** Como os ingredientes chegam ao centro (modelos no cliente e particulas). Coreografia, nao so cor. */
    public enum Motion {
        /** Orbita larga que fecha em espiral (arcano). */
        SPIRAL,
        /** Linhas retas, sem orbita, com pausas (tecnologico). */
        DIRECT,
        /** Sobem do chao como seiva/folhas (natural). */
        RISE,
        /** Descem do alto como luz (divino). */
        DESCEND,
        /** Afundam e sao puxados para dentro (abissal). */
        SINK,
        /** Passos de relogio: giram em saltos discretos (temporal). */
        STEP,
        /** Orbita lenta e larga, como corpos celestes (cosmico). */
        DRIFT,
        /** Tremem e sao arrastados com violencia (demoniaco). */
        WRENCH,
        /** Pulinhos elasticos com exagero (comico). */
        BOUNCE
    }

    /** Assinatura do impacto (passo 5). */
    public enum Impact {
        /** Anel de choque horizontal + clarao curto. */
        NOVA,
        /** Coluna vertical de luz que desce/sobe pelo centro. */
        COLUMN,
        /** Fragmentos para fora, rachaduras no chao. */
        SHATTER,
        /** Desabrocha devagar, sem clarao. */
        BLOOM,
        /** Tudo e puxado para dentro antes de abrir (implosao). */
        IMPLODE,
        /** Estalo com confete. */
        POP
    }

    /**
     * Familia visual de uma receita. {@code sigil} = nome de {@code Decal.Pattern} do Calamidade (lido so na ponte de
     * efeitos); cores ARGB; {@code light} 0..1 = luminosidade relativa (abissal e escuro de proposito).
     */
    public enum Family {
        ARCANE(0xFFB07CFF, 0xFF6A3FD8, 0xFFE9DDFF, "RUNES", Motion.SPIRAL, Impact.NOVA, 1.0F),
        COSMIC(0xFF7FB8FF, 0xFF2B3A8F, 0xFFF4F8FF, "RING", Motion.DRIFT, Impact.NOVA, 0.9F),
        TEMPORAL(0xFFE8C46A, 0xFF2F8F8A, 0xFFFFF3D0, "RING", Motion.STEP, Impact.IMPLODE, 0.85F),
        DIVINE(0xFFFFE6A0, 0xFFFFB347, 0xFFFFFFFF, "RUNES", Motion.DESCEND, Impact.COLUMN, 1.0F),
        DEMONIC(0xFFFF4A2E, 0xFF4A0A12, 0xFFFFB070, "CRACKS", Motion.WRENCH, Impact.SHATTER, 0.8F),
        TECHNOLOGICAL(0xFF4FE3FF, 0xFF1C5A8F, 0xFFE0FCFF, "SOLID", Motion.DIRECT, Impact.COLUMN, 0.9F),
        NATURAL(0xFF6BE3A0, 0xFF2E6B3A, 0xFFE6FFD0, "FROST", Motion.RISE, Impact.BLOOM, 0.8F),
        ABYSSAL(0xFF3FD0C0, 0xFF1A0A3A, 0xFF9FFFF0, "CONTAMINATION", Motion.SINK, Impact.IMPLODE, 0.5F),
        COMEDIC(0xFFFF7AD9, 0xFFFFD24A, 0xFF7AF0FF, "RING", Motion.BOUNCE, Impact.POP, 0.9F);

        private final int primary, secondary, accent;
        private final String sigil;
        private final Motion motion;
        private final Impact impact;
        private final float light;

        Family(int primary, int secondary, int accent, String sigil, Motion motion, Impact impact, float light) {
            this.primary = primary;
            this.secondary = secondary;
            this.accent = accent;
            this.sigil = sigil;
            this.motion = motion;
            this.impact = impact;
            this.light = light;
        }

        public String id() { return name().toLowerCase(Locale.ROOT); }
        public int primary() { return primary; }
        public int secondary() { return secondary; }
        public int accent() { return accent; }
        public String sigil() { return sigil; }
        public Motion motion() { return motion; }
        public Impact impact() { return impact; }
        public float light() { return light; }

        public static Family byId(String id) {
            if (id == null) return null;
            for (Family f : values()) if (f.id().equals(id.toLowerCase(Locale.ROOT))) return f;
            return null;
        }

        public static Family byOrdinal(int ordinal) {
            Family[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : ARCANE;
        }
    }

    /**
     * Porte da apresentacao: receitas simples sao curtas, as excepcionais longas. Ticks das fases que mostram o commit
     * ({@code FUSING}, {@code REVEALING}, {@code COMPLETED}). {@code SHORT} = exatamente as duracoes da 4.18.2 (nada muda
     * para quem nao declara nada). Nenhum porte passa de 10 s, e todos podem ser pulados.
     */
    public enum Tier {
        SHORT(40, 40, 30, 1.0F),
        STANDARD(64, 48, 30, 1.35F),
        GRAND(100, 60, 40, 1.8F);

        private final int fusing, revealing, completed;
        private final float scale;

        Tier(int fusing, int revealing, int completed, float scale) {
            this.fusing = fusing;
            this.revealing = revealing;
            this.completed = completed;
            this.scale = scale;
        }

        public String id() { return name().toLowerCase(Locale.ROOT); }
        public int fusing() { return fusing; }
        public int revealing() { return revealing; }
        public int completed() { return completed; }
        /** Escala de intensidade/densidade (particulas, raio) do porte. */
        public float scale() { return scale; }
        /** Duracao total da cinematica (do commit ao fim de {@code COMPLETED}). */
        public int total() { return fusing + revealing + completed; }

        public static Tier byId(String id) {
            if (id == null) return null;
            for (Tier t : values()) if (t.id().equals(id.toLowerCase(Locale.ROOT))) return t;
            return null;
        }

        public static Tier byOrdinal(int ordinal) {
            Tier[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : SHORT;
        }
    }

    /** Duracao de uma fase de apresentacao no porte dado ({@code ForgePhase.ticks()} nas demais). */
    public static int ticks(ForgePhase phase, Tier tier) {
        return switch (phase) {
            case FUSING -> tier.fusing();
            case REVEALING -> tier.revealing();
            case COMPLETED -> tier.completed();
            default -> phase.ticks();
        };
    }

    // ------------------------------------------------------------------------------------------------ batidas

    /** Os oito passos da apresentacao (os quatro ultimos sao do commit ja aplicado). */
    public enum Beat {
        PREPARATION, CONVERGENCE, RESONANCE, ACCUMULATION, IMPACT, MATERIALIZATION, REVELATION, COMPLETION
    }

    /** Fracoes de {@code FUSING} onde a convergencia termina e o acumulo comeca. */
    public static final float CONVERGENCE_END = 0.35F, ACCUMULATION_START = 0.65F;
    /** Fracao de {@code REVEALING} em que a materializacao vira revelacao. */
    public static final float MATERIALIZED = 0.5F;
    /** Ticks do clarao de impacto no inicio de {@code REVEALING}. */
    public static final int IMPACT_TICKS = 6;

    /**
     * Marcas (ticks desde o commit) de uma cinematica: inicio da ressonancia, do acumulo, o impacto, a revelacao, a
     * conclusao e o fim. Estritamente crescentes; o impacto e exatamente o fim de {@code FUSING}.
     */
    public record Marks(int resonance, int accumulation, int impact, int revelation, int completion, int end) {
        public static Marks of(Tier tier) {
            int f = tier.fusing(), r = tier.revealing();
            int res = Math.round(f * CONVERGENCE_END), acc = Math.round(f * ACCUMULATION_START);
            return new Marks(res, acc, f, f + Math.round(r * MATERIALIZED), f + r, tier.total());
        }
    }

    /** Passo da sequencia na fase dada, {@code age} ticks depois do inicio da fase. */
    public static Beat beat(ForgePhase phase, Tier tier, float age) {
        return switch (phase) {
            case PREPARING, RESONATING -> Beat.PREPARATION;
            case FUSING -> {
                float t = age / Math.max(1, tier.fusing());
                yield t < CONVERGENCE_END ? Beat.CONVERGENCE : t < ACCUMULATION_START ? Beat.RESONANCE : Beat.ACCUMULATION;
            }
            case REVEALING -> age < IMPACT_TICKS ? Beat.IMPACT
                    : age / Math.max(1, tier.revealing()) < MATERIALIZED ? Beat.MATERIALIZATION : Beat.REVELATION;
            case COMPLETED -> Beat.COMPLETION;
            default -> null;
        };
    }

    /** Progresso 0..1 dentro da fase (idade / duracao), limitado. */
    public static float progress(ForgePhase phase, Tier tier, float age) {
        int len = ticks(phase, tier);
        if (len <= 0) return 0F;
        return Math.max(0F, Math.min(1F, age / len));
    }

    // ------------------------------------------------------------------------------------------------ resolucao

    /**
     * Perfil da receita: o que ela declara ({@code presentation.family}/{@code tier}) vence; sem declaracao, a familia
     * sai das {@code material.tags} do resultado e dos ingredientes (tag igual ao id da familia ou que comeca com
     * {@code "<familia>_"}, ex.: {@code cosmic_gem}; mais votos vence, empate fica com a primeira citada) e, sem nenhuma,
     * {@link Family#ARCANE} (a bancada e arcana); o porte sai da raridade do resultado.
     *
     * @param tags tags de material: resultado primeiro, depois os ingredientes na ordem da receita
     */
    public static Family family(String declared, List<List<String>> tags) {
        Family f = Family.byId(declared);
        if (f != null) return f;
        int[] votes = new int[Family.values().length];
        int[] first = new int[Family.values().length];
        java.util.Arrays.fill(first, Integer.MAX_VALUE);
        int order = 0;
        for (List<String> list : tags) {
            if (list == null) continue;
            for (String tag : list) {
                Family match = fromTag(tag);
                if (match != null) {
                    votes[match.ordinal()]++;
                    first[match.ordinal()] = Math.min(first[match.ordinal()], order);
                }
                order++;
            }
        }
        Family best = null;
        for (Family c : Family.values()) {
            int k = c.ordinal();
            if (votes[k] == 0) continue;
            if (best == null || votes[k] > votes[best.ordinal()] || (votes[k] == votes[best.ordinal()] && first[k] < first[best.ordinal()])) best = c;
        }
        return best == null ? Family.ARCANE : best;
    }

    static Family fromTag(String tag) {
        if (tag == null) return null;
        String t = tag.toLowerCase(Locale.ROOT);
        for (Family f : Family.values()) if (t.equals(f.id()) || t.startsWith(f.id() + "_")) return f;
        return null;
    }

    /** Porte: o declarado vence; senao comum/incomum = curto, raro/epico = padrao, lendario/mitico = grandioso. */
    public static Tier tier(String declared, String rarity) {
        Tier t = Tier.byId(declared);
        if (t != null) return t;
        String r = rarity == null ? "" : rarity.toLowerCase(Locale.ROOT);
        return switch (r) {
            case "rare", "epic" -> Tier.STANDARD;
            case "legendary", "mythic" -> Tier.GRAND;
            default -> Tier.SHORT;
        };
    }

    // ------------------------------------------------------------------------------------------------ pulo

    /**
     * Pode pular? So quem confirmou o commit, so enquanto a sequencia longa corre ({@code FUSING}/{@code REVEALING}).
     * Pular so encurta a apresentacao: o resultado ja esta no acervo.
     */
    public static boolean canSkip(ForgePhase phase, boolean presenter) {
        return presenter && (phase == ForgePhase.FUSING || phase == ForgePhase.REVEALING);
    }

    /**
     * Pulo pelo clique na bancada (revisao de QA da 4.18.3): so com Shift (agachado; mao vazia, porque o vanilla nao
     * entrega o clique agachado com item na mao ao bloco). O clique comum de quem confirmou abre o menu, como o de
     * qualquer um. Decisao reversivel: trocar aqui muda o comportamento inteiro.
     */
    public static boolean clickSkips(ForgePhase phase, boolean presenter, boolean sneaking) {
        return sneaking && canSkip(phase, presenter);
    }

    // ------------------------------------------------------------------------------------------------ recarga

    /**
     * Fase depois de recarga do chunk ou reinicio do servidor ({@code null} = mantem): previa sem operador (nunca salvo)
     * vira {@code CANCELLED}; apresentacao em curso vai direto a {@code COMPLETED} (o commit ja estava no acervo antes da
     * cena; o efeito nunca recomeca).
     */
    public static ForgePhase afterLoad(ForgePhase saved) {
        if (saved == null) return null;
        if (saved.needsOwner()) return ForgePhase.CANCELLED;
        if (saved == ForgePhase.FUSING || saved == ForgePhase.REVEALING) return ForgePhase.COMPLETED;
        return null;
    }
}
