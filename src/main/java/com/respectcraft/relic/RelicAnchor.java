package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Locale;

/**
 * Onde um elemento visual de reliquia se prende no jogador (Etapa 4.14; ancoras novos na 4.17). Os tres slots logicos
 * NAO decidem o lugar: cada reliquia declara os proprios ancoras. {@link #SOCKET} = socket customizado registrado no
 * cliente ({@code client.relic.RelicAnchors.registerSocket}); {@link #FLOAT}, {@link #ORBIT} e os {@code FLOAT_*} seguem
 * o jogador (referencial do corpo), nunca ficam parados no mundo.
 *
 * <p>Ponto de cada ancora = tabela abaixo (fonte unica: o cliente desenha a partir dela e o importador de pacotes
 * {@code tools/relic/import_pack.py} le estas linhas para converter as coordenadas dos artistas). {@code part} = parte
 * vanilla do {@code PlayerModel} ({@code ""} = referencial do corpo inteiro, sem seguir um osso); posicao em pixels no
 * espaco local da parte, a partir do pivo dela (Y para baixo, -Z para a frente, +X para a ESQUERDA de quem usa). Nao
 * mude o formato das linhas sem atualizar o importador.
 */
public enum RelicAnchor {
    HEAD("head", 0F, -8F, 0F),
    FACE("head", 0F, -4F, -4F),
    NECK("body", 0F, 0.6F, -2.2F),
    CHEST("body", 0F, 4F, -2.2F),
    BACK("body", 0F, 4F, 2.2F),
    WAIST("body", 0F, 11F, 0F),
    LEFT_WAIST("body", 2.5F, 12F, 0F),
    RIGHT_WAIST("body", -2.5F, 12F, 0F),
    LEFT_SHOULDER("left_arm", 1F, -2.2F, 0F),
    RIGHT_SHOULDER("right_arm", -1F, -2.2F, 0F),
    LEFT_ARM("left_arm", 1F, 3F, 0F),
    RIGHT_ARM("right_arm", -1F, 3F, 0F),
    LEFT_WRIST("left_arm", 1F, 8F, 0F),
    RIGHT_WRIST("right_arm", -1F, 8F, 0F),
    LEFT_LEG("left_leg", 0F, 6F, 0F),
    RIGHT_LEG("right_leg", 0F, 6F, 0F),
    FLOAT("", -10F, -4F, 2F),
    FLOAT_LEFT("", 8F, 5F, 0F),
    FLOAT_RIGHT("", -8F, 5F, 0F),
    FLOAT_LEFT_SHOULDER("", 6F, -4.5F, 0F),
    FLOAT_RIGHT_SHOULDER("", -6F, -4.5F, 0F),
    ORBIT("", 0F, 5F, 0F),
    SOCKET("", 0F, 0F, 0F);

    public static final Codec<RelicAnchor> CODEC = Codec.STRING.comapFlatMap(s -> {
        for (RelicAnchor a : values()) if (a.name().equalsIgnoreCase(s)) return DataResult.success(a);
        return DataResult.error(() -> "unknown relic anchor '" + s + "'");
    }, a -> a.name().toLowerCase(Locale.ROOT));

    private final String part;
    private final float x, y, z;

    RelicAnchor(String part, float x, float y, float z) {
        this.part = part;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /** Parte vanilla ({@code head}, {@code body}, {@code left_arm}...), ou {@code ""} = referencial do corpo inteiro. */
    public String part() { return part; }
    public float x() { return x; }
    public float y() { return y; }
    public float z() { return z; }

    /** Ancoras que seguem o corpo sem um osso especifico: varias reliquias se espalham em vez de colidir. */
    public boolean free() { return this == FLOAT || this == ORBIT; }
}
