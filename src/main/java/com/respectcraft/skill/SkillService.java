package com.respectcraft.skill;

import com.respectcraft.RespectCraft;
import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ProfileService;
import com.respectcraft.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.joml.Vector3f;

/**
 * Compra de habilidades e modificadores de atributo (atributos de nascimento + habilidades). A compra e a
 * aplicacao sao so do servidor; a lista pura {@link #modifiers} tambem alimenta o painel de status do cliente.
 * Os modificadores sao transitorios ({@code respectcraft:stat/...}) e recolocados a partir da ficha no login,
 * respawn e a cada mudanca: nunca ficam presos no save.
 */
public final class SkillService {
    private static final String PREFIX = "stat/";
    private record Applied(Holder<Attribute> attribute, ResourceLocation id) {}
    /** Quem traz efeitos: uma habilidade ({@code path} forma o id do modificador). */
    private record Source(String path, List<SkillEffect> effects) {}

    private SkillService() {}

    public static boolean purchase(ServerPlayer player, ResourceLocation id) {
        SkillDef def = Skills.get(id);
        if (def == null) return false;
        CharacterProfile profile = ProfileService.get(player);
        String blocker = Skills.purchaseBlocker(def, profile, player.experienceLevel);
        if (blocker != null) {
            player.displayClientMessage(Component.translatable("msg.respectcraft.skill_blocked." + blocker), true);
            ProfileService.sync(player);
            return false;
        }
        CharacterProfile next;
        if (def.isElemental()) {
            var slot = profile.elemental().slotOfElement(def.elementId());
            if (slot == null) {
                player.displayClientMessage(Component.translatable("msg.respectcraft.skill_blocked.element"), true);
                ProfileService.sync(player);
                return false;
            }
            next = profile.withElementalSkill(slot, def.id().toString(), def.cost());
            // Qualidade de vida: equipa ativa no primeiro espaco livre e seleciona finalizacao se nenhuma estiver escolhida.
            if (def.activeSkillId().isPresent()) {
                var equipped = next.elemental().equipped();
                for (int i = 0; i < equipped.size(); i++) {
                    if (equipped.get(i).isEmpty()) {
                        next = next.withElementalLoadout(next.elemental().withEquipped(i, def.id().toString()));
                        break;
                    }
                }
            } else if (def.finisherId().isPresent() && next.elemental().finisher().isEmpty()) {
                next = next.withElementalLoadout(next.elemental().withFinisher(def.id().toString()));
            }
        } else {
            List<String> skills = new ArrayList<>(profile.skills());
            skills.add(def.id().toString());
            next = profile.withSkills(skills, profile.skillPoints() - def.cost());
        }
        ProfileService.set(player, next);
        // VFX no mundo, visto por todos por perto.
        int rgb = def.accent() & 0xFFFFFF;
        var dust = new DustParticleOptions(new Vector3f(((rgb >> 16) & 255) / 255F, ((rgb >> 8) & 255) / 255F,
                (rgb & 255) / 255F), 1.4F);
        var level = player.serverLevel();
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI * 2 / 24;
            level.sendParticles(dust, player.getX() + Math.cos(a) * 0.9, player.getY() + 0.1 + (i % 3) * 0.5,
                    player.getZ() + Math.sin(a) * 0.9, 1, 0, 0.05, 0, 0);
        }
        level.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.2, player.getZ(), 30, 0.4, 0.6, 0.4, 0.6);
        level.playSound(null, player.blockPosition(), ModSounds.SKILL_UNLOCK.get(), SoundSource.PLAYERS, 0.9F, 1F);
        player.displayClientMessage(Component.translatable("msg.respectcraft.skill_unlocked",
                Component.translatable(def.translationKey())), true);
        return true;
    }

    /**
     * Um modificador de atributo que a ficha aplica (Etapa 4.16.1: lista pura, a mesma usada por
     * {@link #refreshModifiers} e pelo painel de status, sem calculo paralelo).
     *
     * @param attribute id do atributo vanilla
     * @param path      sufixo do id do modificador ({@code respectcraft:stat/<path>})
     * @param amount    valor
     * @param operation operacao vanilla
     * @param source    quem traz: atributo de nascimento ({@code CharacterAttribute}) ou habilidade ({@code SkillDef})
     */
    public record Modifier(ResourceLocation attribute, String path, double amount, AttributeModifier.Operation operation,
                           Object source) {}

    /**
     * Modificadores efetivos da ficha: atributos de nascimento + efeitos de atributo das habilidades efetivamente
     * ativas (convencionais e elementais, respeitando evolucoes). Puro: servidor e cliente.
     */
    public static List<Modifier> modifiers(CharacterProfile profile) {
        List<Modifier> list = new ArrayList<>();
        if (profile.born()) {
            int f = profile.attribute(CharacterAttribute.FORCA) - CharacterAttribute.BASE;
            int a = profile.attribute(CharacterAttribute.AGILIDADE) - CharacterAttribute.BASE;
            int v = profile.attribute(CharacterAttribute.VIGOR) - CharacterAttribute.BASE;
            int s = profile.attribute(CharacterAttribute.SORTE) - CharacterAttribute.BASE;
            birth(list, Attributes.ATTACK_DAMAGE, "attr/forca", 0.25 * f, AttributeModifier.Operation.ADD_VALUE, CharacterAttribute.FORCA);
            birth(list, Attributes.MOVEMENT_SPEED, "attr/agilidade", 0.015 * a, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, CharacterAttribute.AGILIDADE);
            birth(list, Attributes.MAX_HEALTH, "attr/vigor", 1.0 * v, AttributeModifier.Operation.ADD_VALUE, CharacterAttribute.VIGOR);
            birth(list, Attributes.LUCK, "attr/sorte", 0.5 * s, AttributeModifier.Operation.ADD_VALUE, CharacterAttribute.SORTE);
        }
        com.respectcraft.scaling.ScalingContext scaling = com.respectcraft.scaling.ScalingContext.of(profile);
        for (SkillDef def : Skills.effectiveSkills(profile)) {
            String path = sourcePath(def);
            for (int i = 0; i < def.effects().size(); i++) {
                SkillEffect effect = def.effects().get(i);
                if (effect.kind() != SkillEffect.Kind.ATTRIBUTE_ADD && effect.kind() != SkillEffect.Kind.ATTRIBUTE_MULTIPLY) continue;
                double amount = effectAmount(def, i, scaling);
                if (amount == 0) continue;
                ResourceLocation attributeId = ResourceLocation.tryParse(effect.target());
                if (attributeId == null) continue;
                list.add(new Modifier(attributeId, path + "/" + i, amount,
                        effect.kind() == SkillEffect.Kind.ATTRIBUTE_ADD ? AttributeModifier.Operation.ADD_VALUE
                                : AttributeModifier.Operation.ADD_MULTIPLIED_BASE, def));
            }
        }
        return list;
    }

    /**
     * Valor efetivo do efeito {@code index} de uma habilidade (Etapa 4.16.2): o {@code amount} fixo, ou o valor
     * escalado quando a habilidade escala {@link com.respectcraft.scaling.SkillProperties#effect}. Avaliado a partir
     * dos atributos da ficha ({@link com.respectcraft.scaling.EvaluationPolicy#DYNAMIC}, memorizado): so muda quando
     * a ficha muda, e {@link #refreshModifiers} so roda nessas mudancas. Puro.
     */
    public static double effectAmount(SkillDef def, int index, com.respectcraft.scaling.ScalingContext ctx) {
        double base = def.effects().get(index).amount();
        var value = com.respectcraft.scaling.ScalingRegistry.values(com.respectcraft.scaling.ScalingRegistry.OwnerKind.SKILL,
                def.id(), ctx).get(com.respectcraft.scaling.SkillProperties.effect(index));
        return value == null || !value.applies() ? base : value.value();
    }

    /** Mesma regra com uma escala explicita (definicoes isoladas, autoteste). */
    public static double effectAmount(SkillDef def, int index, com.respectcraft.scaling.ScalingContext ctx,
                                      com.respectcraft.scaling.SkillScaling scaling) {
        double base = def.effects().get(index).amount();
        var value = scaling.evaluate(ctx).get(com.respectcraft.scaling.SkillProperties.effect(index));
        return value == null || !value.applies() ? base : value.value();
    }

    private static void birth(List<Modifier> list, Holder<Attribute> attribute, String path, double amount,
                              AttributeModifier.Operation operation, CharacterAttribute source) {
        if (amount == 0) return;
        attribute.unwrapKey().ifPresent(key -> list.add(new Modifier(key.location(), path, amount, operation, source)));
    }

    /** Remove os modificadores antigos e aplica os atuais (atributos + habilidades convencionais e elementais). */
    public static void refreshModifiers(ServerPlayer player) {
        // Sem estado estatico: remove todos os ids que o catalogo pode ter gerado e recoloca os atuais.
        for (Applied applied : possible()) {
            AttributeInstance instance = player.getAttribute(applied.attribute());
            if (instance != null) instance.removeModifier(applied.id());
        }
        List<Applied> now = new ArrayList<>();
        for (Modifier modifier : modifiers(ProfileService.get(player))) {
            Holder<Attribute> attribute = BuiltInRegistries.ATTRIBUTE.getHolder(modifier.attribute()).orElse(null);
            if (attribute == null) {
                RespectCraft.LOGGER.warn("Efeito {}: atributo desconhecido {}", modifier.path(), modifier.attribute());
                continue;
            }
            add(player, now, attribute, modifier.path(), modifier.amount(), modifier.operation());
        }
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    private static void add(ServerPlayer player, List<Applied> list, Holder<Attribute> attribute, String path,
                            double amount, AttributeModifier.Operation operation) {
        if (amount == 0) return;
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        ResourceLocation id = RespectCraft.id(PREFIX + path);
        // Uma mesma habilidade pode somar mais de uma vez no mesmo atributo (id diferente por efeito).
        instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
        list.add(new Applied(attribute, id));
    }

    private static String sourcePath(SkillDef def) {
        return "skill/" + def.id().getNamespace() + "/" + def.id().getPath();
    }

    /** Todas as fontes de efeito que esta versao conhece (para remover modificadores antigos). */
    private static List<Source> allSources() {
        List<Source> list = new ArrayList<>();
        for (SkillDef def : Skills.all()) list.add(new Source(sourcePath(def), def.effects()));
        return list;
    }

    /** Todos os modificadores que esta versao pode aplicar (atributos de nascimento + efeitos do catalogo). */
    private static List<Applied> possible() {
        List<Applied> all = new ArrayList<>();
        all.add(new Applied(Attributes.ATTACK_DAMAGE, RespectCraft.id(PREFIX + "attr/forca")));
        all.add(new Applied(Attributes.MOVEMENT_SPEED, RespectCraft.id(PREFIX + "attr/agilidade")));
        all.add(new Applied(Attributes.MAX_HEALTH, RespectCraft.id(PREFIX + "attr/vigor")));
        all.add(new Applied(Attributes.LUCK, RespectCraft.id(PREFIX + "attr/sorte")));
        for (Source source : allSources()) {
            for (int i = 0; i < source.effects().size(); i++) {
                SkillEffect effect = source.effects().get(i);
                if (effect.kind() != SkillEffect.Kind.ATTRIBUTE_ADD && effect.kind() != SkillEffect.Kind.ATTRIBUTE_MULTIPLY) continue;
                ResourceLocation attributeId = ResourceLocation.tryParse(effect.target());
                if (attributeId == null) continue;
                int index = i;
                BuiltInRegistries.ATTRIBUTE.getHolder(attributeId).ifPresent(holder -> all.add(
                        new Applied(holder, RespectCraft.id(PREFIX + source.path() + "/" + index))));
            }
        }
        return all;
    }
}
