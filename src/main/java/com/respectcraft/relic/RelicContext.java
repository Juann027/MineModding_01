package com.respectcraft.relic;

import com.respectcraft.profile.CharacterAttribute;
import net.minecraft.resources.ResourceLocation;

/**
 * O que as condicoes de reliquia ({@link RelicCondition}) podem consultar sobre o portador (Etapa 4.14). Interface pura:
 * o servidor implementa com o jogador real ({@code RelicService}); o {@code SelfTest} com valores fixos. Sistemas
 * futuros (ex.: elemento do jogador) entram como metodos novos aqui + um tipo novo de condicao.
 */
public interface RelicContext {
    float healthFraction();
    boolean sneaking();
    boolean sprinting();
    boolean moving();
    boolean airborne();
    boolean inWater();
    ResourceLocation dimension();
    ResourceLocation biome();
    /** Tags de bioma presentes (ids sem '#'). */
    boolean biomeIn(ResourceLocation tag);
    boolean daytime();
    int nearbyEntities(double radius, boolean hostileOnly);
    int attribute(CharacterAttribute attribute);
    /** Outra reliquia equipada (nao conta a propria copia) com este id ou esta classificacao. */
    boolean equippedWith(ResourceLocation relic, String classification);
    /** Etapa 4.17: Element ativo da ficha ({@code respectcraft:fire}), ou "" sem Element. */
    default String element() { return ""; }
    /**
     * Etapa 4.18.4: uma sinergia ativa com este id ({@code relic_synergy}) ou uma marca ({@code flag}) ativa no portador.
     * Usado pelas habilidades (inclusive as reativas, por evento). As proprias sinergias NUNCA consultam isto (recusado
     * no carregamento): nao ha dependencia entre sinergias.
     */
    default boolean synergy(ResourceLocation id, String flag) { return false; }
}
