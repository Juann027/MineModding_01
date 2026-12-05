package com.respectcraft.relic;

import com.respectcraft.RespectCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

/**
 * Tipos de dano das reliquias (Etapa 4.14), em dados ({@code data/respectcraft/damage_type/}). Dano comum do Minecraft:
 * morte normal, matador, armadura e protecoes como sempre. Ids estaveis (mensagens de morte).
 */
public final class RelicDamageTypes {
    public static final ResourceKey<DamageType> RESONANCE = ResourceKey.create(Registries.DAMAGE_TYPE, RespectCraft.id("relic_resonance"));

    private RelicDamageTypes() {}

    public static DamageSource resonance(ServerPlayer player) {
        return new DamageSource(player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(RESONANCE), player);
    }
}
