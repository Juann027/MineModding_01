package com.respectcraft.client.holo;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

/**
 * Tema visual do menu da tecla K (Etapa 4.15, "Arcane Interface"): um sistema sobrenatural de uma civilizacao
 * medieval fantastica. Unico lugar com a paleta, as medidas dos ornamentos e os simbolos; as primitivas que os usam
 * ficam em {@link HoloCanvas} e as views so escolhem cores por papel (acento, sucesso, perigo...).
 *
 * <p>Base em grafite e preto com metais escuros; filetes em ouro envelhecido, bronze e prata; a energia magica e um
 * violeta palido usado com parcimonia. Elements e raridades continuam com as proprias cores (contexto).
 *
 * <p>Nomes historicos mantidos para as views (o papel nao mudou): {@link #CYAN} e o metal principal (ouro
 * envelhecido), {@link #CYAN_SOFT} a prata, {@link #VIOLET} a energia arcana, {@link #GOLD} o ouro aceso
 * (pontos/destaques), {@link #GREEN} o verdete, {@link #RED} a granada e {@link #MAGENTA} a ametista.
 */
final class HoloStyle {
    private HoloStyle() {}

    // ------------------------------------------------------------------ metais e energia (papeis)
    /** Ouro envelhecido: acento principal, molduras e titulos. */
    static final int AGED_GOLD = 0xFFC9A45E;
    /** Ouro aceso: pontos, destaques e o que pede atencao positiva. */
    static final int BRIGHT_GOLD = 0xFFF1D58E;
    static final int BRONZE = 0xFFA8733F;
    static final int SILVER = 0xFFC3C7CF;
    /** Ferro escuro: filete externo das molduras e trilhos vazios. */
    static final int IRON = 0xFF4A4650;
    /** Energia arcana (violeta palido, nunca neon). */
    static final int ARCANE = 0xFFA996F2;
    static final int AMETHYST = 0xFFD58CD0;
    static final int VERDIGRIS = 0xFF7DC4A0;
    static final int GARNET = 0xFFD9596A;
    static final int EMBER = 0xFFE08A45;

    // Papeis com os nomes antigos (as views continuam iguais).
    static final int CYAN = AGED_GOLD;
    static final int CYAN_SOFT = SILVER;
    static final int ICE = 0xFFF4EEDF;
    static final int VIOLET = ARCANE;
    static final int MAGENTA = AMETHYST;
    static final int GOLD = BRIGHT_GOLD;
    static final int GREEN = VERDIGRIS;
    static final int RED = GARNET;

    // ------------------------------------------------------------------ placas (grafite)
    static final int GLASS_TOP = 0xFF1B1920;
    static final int GLASS_BOTTOM = 0xFF0B0A0E;
    static final int GLASS_HC = 0xFF050406;
    /** Fundo dos pocos (barras, trilhos, molduras de retrato). */
    static final int WELL = 0xFF07060A;
    /** Selo neutro (nada a mostrar: zero pontos, lista vazia) e o mais escuro (chance ao lado da raridade). */
    static final int PLAQUE = 0xFF3F3A45;
    static final int PLAQUE_DARK = 0xFF2C2832;

    /** Texto principal (marfim), secundario e apagado (mais claros no alto contraste). */
    static int text(boolean hc) { return hc ? 0xFFFFFFFF : 0xFFEFE7D6; }
    static int muted(boolean hc) { return hc ? 0xFFE2DACB : 0xFFB2A78F; }
    static int dim(boolean hc) { return hc ? 0xFFBDB4A4 : 0xFF746B5B; }

    // ------------------------------------------------------------------ medidas dos ornamentos
    /** Recuo do filete interno de ouro em relacao a borda de ferro. */
    static final float INNER_INSET = 3F;
    /** Corte dos cantos (chanfro) de botoes, pilulas e chips. */
    static final float CHAMFER = 2F;

    // ------------------------------------------------------------------ runas
    /** Fonte vanilla das runas da mesa de encantamento (sem asset novo). */
    static final ResourceLocation RUNE_FONT = ResourceLocation.withDefaultNamespace("alt");
    /** Sequencia decorativa (so letras: a fonte {@code alt} desenha cada uma como runa). */
    static final String RUNES = "respectcraftarcanumsigilvox";

    /** Texto em runas (decorativo; nunca carrega informacao). */
    static MutableComponent runes(String s) {
        return Component.literal(s).withStyle(Style.EMPTY.withFont(RUNE_FONT));
    }

    /** Fatia ciclica de {@link #RUNES} com {@code n} letras a partir de {@code seed} (cada placa ganha a sua). */
    static String runeSlice(int seed, int n) {
        StringBuilder sb = new StringBuilder(n);
        int len = RUNES.length();
        for (int i = 0; i < n; i++) sb.append(RUNES.charAt(Math.floorMod(seed + i * 7, len)));
        return sb.toString();
    }

    /** Numeral romano das secoes (1..39); o menu tem sete. */
    static String roman(int n) {
        String[] tens = {"", "X", "XX", "XXX"};
        String[] ones = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX"};
        n = Math.max(1, Math.min(39, n));
        return tens[n / 10] + ones[n % 10];
    }
}
