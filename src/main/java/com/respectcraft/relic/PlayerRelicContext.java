package com.respectcraft.relic;

import com.respectcraft.profile.CharacterAttribute;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.ProfileService;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

/** {@link RelicContext} do jogador real no servidor (Etapa 4.14). Criado por avaliacao; nao guarda nada. */
final class PlayerRelicContext implements RelicContext {
    private final ServerPlayer player;
    private final List<RelicRules.Equipped> equipped;
    private final RelicInstance self;
    private final CharacterProfile profile;
    private final boolean moving;
    /** Sinergias do portador (Etapa 4.18.4); {@code null} quando quem pergunta e a propria avaliacao de sinergia. */
    private final java.util.function.Supplier<com.respectcraft.relic.synergy.SynergyResult> synergy;

    PlayerRelicContext(ServerPlayer player, List<RelicRules.Equipped> equipped, RelicInstance self, boolean moving,
                       java.util.function.Supplier<com.respectcraft.relic.synergy.SynergyResult> synergy) {
        this.player = player;
        this.equipped = equipped;
        this.self = self;
        this.profile = ProfileService.get(player);
        this.moving = moving;
        this.synergy = synergy;
    }

    @Override
    public boolean synergy(ResourceLocation id, String flag) {
        if (synergy == null) return false; // sinergias nunca dependem de sinergias
        var r = synergy.get();
        return (id != null && r.isActive(id.toString())) || (flag != null && r.hasFlag(flag));
    }

    @Override public float healthFraction() { return player.getMaxHealth() <= 0 ? 0F : player.getHealth() / player.getMaxHealth(); }
    @Override public boolean sneaking() { return player.isShiftKeyDown(); }
    @Override public boolean sprinting() { return player.isSprinting(); }
    @Override public boolean moving() { return moving; }
    @Override public boolean airborne() { return !player.onGround() && !player.isInWater() && !player.onClimbable(); }
    @Override public boolean inWater() { return player.isInWater(); }
    @Override public ResourceLocation dimension() { return player.level().dimension().location(); }

    @Override
    public ResourceLocation biome() {
        return player.level().getBiome(player.blockPosition()).unwrapKey().map(k -> k.location()).orElse(null);
    }

    @Override
    public boolean biomeIn(ResourceLocation tag) {
        return player.level().getBiome(player.blockPosition()).is(TagKey.create(Registries.BIOME, tag));
    }

    @Override public boolean daytime() { return player.level().isDay(); }

    @Override
    public int nearbyEntities(double radius, boolean hostileOnly) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
                e -> e != player && e.isAlive() && (!hostileOnly || e instanceof Enemy)).size();
    }

    @Override
    public String element() {
        var e = profile.born() ? profile.elementOrNull() : null;
        return e == null ? "" : e.id().toString();
    }

    @Override
    public int attribute(CharacterAttribute attribute) {
        return profile.born() ? profile.attribute(attribute) : CharacterAttribute.BASE;
    }

    @Override
    public boolean equippedWith(ResourceLocation relic, String classification) {
        for (RelicRules.Equipped e : equipped) {
            if (e.def() == null || (self != null && e.instance().instanceId().equals(self.instanceId()))) continue;
            if (relic != null && e.def().id().equals(relic)) return true;
            if (classification != null && e.def().classification().equals(classification)) return true;
        }
        return false;
    }
}
