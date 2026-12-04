package com.respectcraft.scaling;

import com.respectcraft.RespectCraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Ids padrao de propriedades escalaveis (Etapa 4.16.2). Sao so nomes (com texto em {@code en_us.json}): nenhuma
 * relacao com atributos e fixa aqui. Addons usam estes ids ou os proprios ({@code meuaddon:freeze_chance}); o texto
 * vem de {@code scaling.property.<ns>.<path>} (com o caminho como reserva).
 *
 * <p>O motor de ativas le, quando a habilidade os escala: {@link #COOLDOWN} (ticks), {@link #RANGE} e
 * {@link #RADIUS} (alvos) e {@link #MAX_TARGETS}. O resto e lido pelo proprio gancho da habilidade.
 */
public final class SkillProperties {
    public static final ResourceLocation DAMAGE = RespectCraft.id("damage");
    public static final ResourceLocation HEALING = RespectCraft.id("healing");
    public static final ResourceLocation DAMAGE_REDUCTION = RespectCraft.id("damage_reduction");
    public static final ResourceLocation ABSORPTION = RespectCraft.id("absorption");
    public static final ResourceLocation COOLDOWN = RespectCraft.id("cooldown");
    public static final ResourceLocation DURATION = RespectCraft.id("duration");
    public static final ResourceLocation RANGE = RespectCraft.id("range");
    public static final ResourceLocation RADIUS = RespectCraft.id("radius");
    public static final ResourceLocation PROJECTILE_SPEED = RespectCraft.id("projectile_speed");
    public static final ResourceLocation MAX_TARGETS = RespectCraft.id("max_targets");
    public static final ResourceLocation PROJECTILE_COUNT = RespectCraft.id("projectile_count");
    public static final ResourceLocation REPEAT_COUNT = RespectCraft.id("repeat_count");
    public static final ResourceLocation INTENSITY = RespectCraft.id("intensity");
    public static final ResourceLocation CHANCE = RespectCraft.id("chance");
    public static final ResourceLocation KNOCKBACK = RespectCraft.id("knockback");
    public static final ResourceLocation CROWD_CONTROL = RespectCraft.id("crowd_control");
    public static final ResourceLocation ALLY_DAMAGE_REDUCTION = RespectCraft.id("ally_damage_reduction");
    public static final ResourceLocation ALLY_BUFF = RespectCraft.id("ally_buff");
    public static final ResourceLocation SUMMON_COUNT = RespectCraft.id("summon_count");
    public static final ResourceLocation BURN_DURATION = RespectCraft.id("burn_duration");

    private SkillProperties() {}

    /**
     * Propriedade do valor do efeito {@code index} de um {@code SkillDef} (modificadores de atributo de habilidades
     * convencionais e elementais): quando a habilidade escala esta propriedade, {@code SkillService} usa o valor
     * escalado no lugar do {@code amount} fixo do efeito.
     */
    public static ResourceLocation effect(int index) { return RespectCraft.id("effect/" + index); }

    public static String translationKey(ResourceLocation id) {
        return "scaling.property." + id.getNamespace() + "." + id.getPath().replace('/', '.');
    }

    public static Component label(ResourceLocation id) {
        return Component.translatableWithFallback(translationKey(id), id.getPath());
    }
}
