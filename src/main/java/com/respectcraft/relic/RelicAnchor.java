package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Locale;

/**
 * Onde um elemento visual de reliquia se prende no jogador (Etapa 4.14). Os tres slots logicos NAO decidem o lugar:
 * cada reliquia declara os proprios ancoras. {@link #SOCKET} = socket customizado registrado no cliente
 * ({@code client.relic.RelicAnchors.registerSocket}); {@link #FLOAT} e {@link #ORBIT} seguem o jogador (referencial do
 * corpo), nunca ficam parados no mundo. A traducao ancora -> parte do corpo do rig fica so no cliente.
 */
public enum RelicAnchor {
    HEAD, NECK, CHEST, BACK, WAIST,
    LEFT_SHOULDER, RIGHT_SHOULDER, LEFT_ARM, RIGHT_ARM, LEFT_WRIST, RIGHT_WRIST, LEFT_LEG, RIGHT_LEG,
    FLOAT, ORBIT, SOCKET;

    public static final Codec<RelicAnchor> CODEC = Codec.STRING.comapFlatMap(s -> {
        for (RelicAnchor a : values()) if (a.name().equalsIgnoreCase(s)) return DataResult.success(a);
        return DataResult.error(() -> "unknown relic anchor '" + s + "'");
    }, a -> a.name().toLowerCase(Locale.ROOT));

    /** Ancoras que seguem o corpo sem um osso especifico: varias reliquias se espalham em vez de colidir. */
    public boolean free() { return this == FLOAT || this == ORBIT; }
}
