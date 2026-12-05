package com.respectcraft.registry;

import com.respectcraft.RespectCraft;
import com.respectcraft.relic.RelicInstance;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Data Components do mod (Etapa 4.14). Ids estaveis: gravados nas pilhas de itens dos mundos. */
public final class ModDataComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, RespectCraft.MOD_ID);

    /** Copia individual de reliquia (identidade, origem, rolagens, progresso, estado). */
    public static final Supplier<DataComponentType<RelicInstance>> RELIC = COMPONENTS.registerComponentType("relic",
            b -> b.persistent(RelicInstance.CODEC).networkSynchronized(RelicInstance.STREAM_CODEC));

    /**
     * Reliquia ainda nao gerada: so o tipo. O servidor gera a copia (rolagens, origem, sementes) na primeira vez que a
     * pilha passa por um inventario de jogador ou pelo acervo. Para loot de dados ({@code set_components}) e estruturas
     * externas (WorldForge) sem codigo; com codigo, prefira a funcao de loot {@code respectcraft:roll_relic}.
     */
    public static final Supplier<DataComponentType<ResourceLocation>> RELIC_TEMPLATE = COMPONENTS.registerComponentType("relic_template",
            b -> b.persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));

    private ModDataComponents() {}

}
