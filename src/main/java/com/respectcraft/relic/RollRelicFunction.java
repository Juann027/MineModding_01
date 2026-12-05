package com.respectcraft.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.registry.ModLootFunctions;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * Funcao de loot {@code respectcraft:roll_relic} (Etapa 4.14): troca a pilha por uma copia NOVA de reliquia, de um tipo
 * fixo ({@code "relic": "<id>"}) ou sorteado num pool ({@code "pool": "<id>"}, pesos das definicoes). Ponto de extensao
 * para tabelas de loot de estruturas, masmorras e chefes (inclusive estruturas geradas pelo WorldForge). Reliquias
 * {@code dev_only} so saem com {@code "allow_dev": true}. Nenhuma tabela do mod usa esta funcao ainda.
 */
public final class RollRelicFunction extends LootItemConditionalFunction {
    public static final MapCodec<RollRelicFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            ResourceLocation.CODEC.optionalFieldOf("relic").forGetter(f -> f.relic),
            ResourceLocation.CODEC.optionalFieldOf("pool").forGetter(f -> f.pool),
            Codec.BOOL.optionalFieldOf("allow_dev", false).forGetter(f -> f.allowDev))).apply(i, RollRelicFunction::new));

    private final Optional<ResourceLocation> relic, pool;
    private final boolean allowDev;

    private RollRelicFunction(List<LootItemCondition> predicates, Optional<ResourceLocation> relic, Optional<ResourceLocation> pool, boolean allowDev) {
        super(predicates);
        this.relic = relic;
        this.pool = pool;
        this.allowDev = allowDev;
    }

    @Override
    public LootItemFunctionType<RollRelicFunction> getType() { return ModLootFunctions.ROLL_RELIC.get(); }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        Optional<RelicDefinition> def = relic.map(Relics::get).or(() -> pool.flatMap(p -> RelicAcquisition.pick(p, context.getRandom(), allowDev)));
        if (def.isEmpty() || (def.get().acquisition().devOnly() && !allowDev)) return ItemStack.EMPTY;
        Entity looter = context.getParamOrNull(LootContextParams.THIS_ENTITY);
        return RelicAcquisition.create(context.getLevel(), def.get(), "loot", looter instanceof Player p ? p : null);
    }
}
