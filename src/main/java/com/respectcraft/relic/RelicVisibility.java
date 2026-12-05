package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Locale;

/**
 * Visibilidade cosmetica das reliquias equipadas (Etapa 4.18.0), escolha do DONO, gravada no acervo e respeitada por
 * todos os clientes (o servidor so publica o que esta visivel). Quatro niveis: global, por categoria (primarias /
 * secundarias) e por slot ({@code hidden}). Regra permanente: visibilidade NUNCA muda stats, efeitos, gatilhos nem
 * recargas — so o que e desenhado. Feedback essencial de combate (pulso de ativacao/reacao) continua aparecendo como
 * uma faisca no jogador mesmo com a reliquia escondida.
 */
public final class RelicVisibility {
    /** Bits de {@code visibility}: tudo escondido, primarias escondidas, secundarias escondidas. */
    public static final int HIDE_ALL = 1, HIDE_PRIMARY = 2, HIDE_SECONDARY = 4, MASK = 7;

    private RelicVisibility() {}

    /** O slot e desenhado? {@code flags} = bits acima; {@code hiddenMask} = bit por slot. */
    public static boolean visible(int slot, int flags, int hiddenMask) {
        if (slot < 0 || slot >= RelicRules.EQUIP_SLOTS) return false;
        if ((flags & HIDE_ALL) != 0) return false;
        RelicSlotCategory c = RelicSlotCategory.of(slot);
        if (c == RelicSlotCategory.PRIMARY && (flags & HIDE_PRIMARY) != 0) return false;
        if (c == RelicSlotCategory.SECONDARY && (flags & HIDE_SECONDARY) != 0) return false;
        return (hiddenMask & (1 << slot)) == 0;
    }

    /** Bit de categoria para {@link #HIDE_PRIMARY}/{@link #HIDE_SECONDARY}. */
    public static int categoryBit(RelicSlotCategory c) { return c == RelicSlotCategory.PRIMARY ? HIDE_PRIMARY : HIDE_SECONDARY; }

    /**
     * Resolucao de conflito de ancora escolhida pelo dono (varias reliquias pedindo o mesmo lugar do corpo). Ordem de
     * prioridade fixa: primarias antes das secundarias, depois a ordem dos slots. Novos valores so no FIM.
     */
    public enum ConflictMode {
        /** Cada definicao decide ({@code visual.conflict}: shift, hide, fallback). Padrao. */
        PER_RELIC,
        /** Todas se deslocam um pouco para o lado (nenhuma some). */
        SHIFT,
        /** A de menor prioridade some do lugar disputado. */
        HIDE,
        /** A de menor prioridade vai para o ancora alternativo da definicao (sem ele, desloca). */
        FALLBACK;

        public static final Codec<ConflictMode> CODEC = Codec.STRING.comapFlatMap(s -> {
            for (ConflictMode m : values()) if (m.name().equalsIgnoreCase(s)) return DataResult.success(m);
            return DataResult.error(() -> "unknown conflict mode '" + s + "'");
        }, m -> m.name().toLowerCase(Locale.ROOT));

        public static ConflictMode byOrdinal(int i) {
            ConflictMode[] all = values();
            return i >= 0 && i < all.length ? all[i] : PER_RELIC;
        }

        public String translationKey() { return "relic.respectcraft.conflict." + name().toLowerCase(Locale.ROOT); }

        /** O modo efetivo para uma definicao. */
        public RelicVisualDef.Conflict apply(RelicVisualDef.Conflict perRelic) {
            return switch (this) {
                case PER_RELIC -> perRelic;
                case SHIFT -> RelicVisualDef.Conflict.SHIFT;
                case HIDE -> RelicVisualDef.Conflict.HIDE;
                case FALLBACK -> RelicVisualDef.Conflict.FALLBACK;
            };
        }
    }
}
