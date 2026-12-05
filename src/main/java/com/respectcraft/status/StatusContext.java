package com.respectcraft.status;

import com.respectcraft.consumable.ConsumableEffect;
import com.respectcraft.profile.CharacterProfile;
import java.util.List;
import net.minecraft.world.entity.LivingEntity;

/**
 * O que os provedores de status leem (Etapa 4.16.1). No cliente: a ficha sincronizada, o jogador local e os efeitos
 * de consumiveis do cache; no servidor (comando {@code /respectcraft status}): os mesmos dados do jogador.
 *
 * @param profile ficha do personagem
 * @param entity  o jogador (atributos vivos e efeitos vanilla); null = so a ficha (ex.: autoteste)
 * @param pending consumiveis com estagio atrasado ainda por vir
 */
public record StatusContext(CharacterProfile profile, LivingEntity entity, List<Pending> pending) {
    /** Um consumivel ainda ativo e os segundos ate ele acabar. */
    public record Pending(ConsumableEffect effect, int secondsLeft) {}

    public StatusContext {
        pending = pending == null ? List.of() : List.copyOf(pending);
    }

    public static StatusContext ofProfile(CharacterProfile profile) { return new StatusContext(profile, null, List.of()); }

    /** No cliente so atributos sincronizados tem valor real; os outros ficam no valor base e sao ignorados. */
    public boolean clientSide() { return entity != null && entity.level().isClientSide(); }
}
