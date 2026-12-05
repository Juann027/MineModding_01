package com.respectcraft.scaling;

import com.respectcraft.RespectCraft;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Condicoes padrao (flags) e quem as calcula no servidor (Etapa 4.16.2). As flags transformam o estado do mundo
 * (alvo aliado, em chamas, vida baixa) em dados puros para a avaliacao. Addons acrescentam flags proprias com
 * {@link #registerProvider} e usam {@link ScalingCondition#flag} nos termos.
 */
public final class ScalingConditions {
    /** O outro participante (alvo da ativa, atacante do dano recebido) e aliado: mesmo time ou animal domado proprio. */
    public static final ResourceLocation TARGET_ALLY = RespectCraft.id("target_ally");
    /** O outro participante e um jogador. */
    public static final ResourceLocation TARGET_PLAYER = RespectCraft.id("target_player");
    /** O dono da habilidade esta pegando fogo. */
    public static final ResourceLocation SELF_BURNING = RespectCraft.id("self_burning");
    /** O dono da habilidade esta com 35% da vida ou menos. */
    public static final ResourceLocation SELF_LOW_HEALTH = RespectCraft.id("self_low_health");

    public static final ScalingCondition ALLY = ScalingCondition.flag(TARGET_ALLY);
    public static final ScalingCondition PLAYER = ScalingCondition.flag(TARGET_PLAYER);
    public static final ScalingCondition BURNING = ScalingCondition.flag(SELF_BURNING);
    public static final ScalingCondition LOW_HEALTH = ScalingCondition.flag(SELF_LOW_HEALTH);

    /** Calcula flags extras para um par (dono, outro). So servidor; deve ser barato e sem efeitos colaterais. */
    @FunctionalInterface
    public interface FlagProvider {
        void collect(LivingEntity self, Entity other, Set<ResourceLocation> out);
    }

    private static final List<FlagProvider> PROVIDERS = new CopyOnWriteArrayList<>();

    private ScalingConditions() {}

    public static void registerProvider(FlagProvider provider) { PROVIDERS.add(provider); }

    /** Flags de {@code self} contra {@code other} (null = sem outro participante). */
    public static Set<ResourceLocation> flagsFor(LivingEntity self, Entity other) {
        Set<ResourceLocation> out = new TreeSet<>();
        if (self != null) {
            if (self.isOnFire()) out.add(SELF_BURNING);
            if (self.getMaxHealth() > 0F && self.getHealth() <= self.getMaxHealth() * 0.35F) out.add(SELF_LOW_HEALTH);
        }
        if (self != null && other != null && other != self) {
            if (isAlly(self, other)) out.add(TARGET_ALLY);
            if (other instanceof Player) out.add(TARGET_PLAYER);
        }
        for (FlagProvider provider : PROVIDERS) {
            try {
                provider.collect(self, other, out);
            } catch (RuntimeException e) {
                RespectCraft.LOGGER.error("Provedor de condicao de escala falhou", e);
            }
        }
        return out;
    }

    /** Aliado: mesmo time do scoreboard ou animal domado de quem pergunta (ou vice-versa). */
    public static boolean isAlly(LivingEntity self, Entity other) {
        if (self == null || other == null || self == other) return false;
        if (self.isAlliedTo(other)) return true;
        if (other instanceof OwnableEntity pet && self.getUUID().equals(pet.getOwnerUUID())) return true;
        return self instanceof OwnableEntity pet && other.getUUID().equals(pet.getOwnerUUID());
    }
}
