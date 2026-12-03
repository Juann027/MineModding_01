package com.respectcraft.skill.active;

import com.respectcraft.profile.CharacterProfile;

/**
 * Regras puras para habilidades ativas elementais (Etapa 4.16): cooldowns, elegibilidade de ativacao e geometria
 * de selecao de alvos. Testavel no {@code SelfTest} sem servidor.
 */
public final class ActiveSkillRules {
    private ActiveSkillRules() {}

    /** Ticks restantes de cooldown (0 = pronta). */
    public static int remainingCooldown(long readyAtTick, long nowTick) {
        long diff = readyAtTick - nowTick;
        return diff <= 0L ? 0 : (int) Math.min(Integer.MAX_VALUE, diff);
    }

    /**
     * Motivo puro de bloqueio antes de ativar uma habilidade, ou null se elegivel.
     *
     * @param def         definicao da habilidade ativa
     * @param profile     ficha do conjurador
     * @param inFinisher  jogador em sessao de finalizacao
     * @param casting     jogador ja conjurando outra habilidade
     * @param readyAtTick tick de jogo em que o cooldown termina (0 = pronta)
     * @param nowTick     tick atual do servidor
     */
    public static String castBlocker(ActiveSkillDef def, CharacterProfile profile, boolean inFinisher,
                                     boolean casting, long readyAtTick, long nowTick) {
        if (def == null) return "unknown";
        if (!profile.born()) return "unborn";
        if (inFinisher) return "in_finisher";
        if (casting) return "busy";
        if (def.requiredSkill() != null && !profile.hasSkill(def.requiredSkill().toString())) return "locked";
        if (!def.elementId().isEmpty() && !profile.hasElement(def.elementId())) return "element";
        if (remainingCooldown(readyAtTick, nowTick) > 0) return "cooldown";
        return null;
    }

    /** O ponto (tx, ty, tz) esta dentro de um raio {@code range} da origem (ox, oy, oz)? */
    public static boolean inRadius(double ox, double oy, double oz, double tx, double ty, double tz, double range) {
        double dx = tx - ox, dy = ty - oy, dz = tz - oz;
        return dx * dx + dy * dy + dz * dz <= range * range;
    }

    /**
     * O ponto alvo esta dentro de um cone frontal a partir da origem na direcao unitaria (fx, fy, fz),
     * com alcance {@code range} e cosseno minimo {@code minCosHalfAngle}?
     */
    public static boolean inCone(double ox, double oy, double oz, double fx, double fy, double fz,
                                 double tx, double ty, double tz, double range, double minCosHalfAngle) {
        double dx = tx - ox, dy = ty - oy, dz = tz - oz;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq <= 1e-6) return true;
        if (distSq > range * range) return false;
        double inv = 1.0 / Math.sqrt(distSq);
        double dot = (dx * fx + dy * fy + dz * fz) * inv;
        return dot >= minCosHalfAngle;
    }
}
