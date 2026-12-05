package com.respectcraft.registry;

import com.respectcraft.RespectCraft;
import com.respectcraft.relic.RollRelicFunction;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctionType;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Funcoes de loot do mod (Etapa 4.14). */
public final class ModLootFunctions {
    public static final DeferredRegister<LootItemFunctionType<?>> FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, RespectCraft.MOD_ID);

    public static final Supplier<LootItemFunctionType<RollRelicFunction>> ROLL_RELIC =
            FUNCTIONS.register("roll_relic", () -> new LootItemFunctionType<>(RollRelicFunction.CODEC));

    private ModLootFunctions() {}
}
