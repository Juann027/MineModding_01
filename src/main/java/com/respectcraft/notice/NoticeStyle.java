package com.respectcraft.notice;

/**
 * Estilo visual de um aviso (Etapa 4.14.1, Notification HUD V2): cor tematica, glifo, prioridade na fila e o som de
 * entrada da janela cinematografica. Estilos sao so apresentacao e nao sabem de nenhuma mecanica: quests, chefes,
 * portais e eventos futuros escolhem o estilo que combina ao chamar {@link HoloNotices}.
 *
 * <p>O pacote usa o ordinal: estilos novos entram no <b>fim</b>.
 */
/* Cores na paleta arcana do menu K (Etapa 4.15): ouro envelhecido, prata, violeta palido, verdete, granada, brasa. */
public enum NoticeStyle {
    SYSTEM_INFO("system_info", 0xFFC9A45E, "i", 1, Sound.SOFT),
    QUEST_DISCOVERED("quest_discovered", 0xFFA996F2, "!", 2, Sound.REVEAL),
    SECRET_DISCOVERED("secret_discovered", 0xFFD58CD0, "?", 3, Sound.REVEAL),
    OBJECTIVE_UPDATED("objective_updated", 0xFFC3C7CF, "»", 0, Sound.TICK),
    QUEST_COMPLETED("quest_completed", 0xFF7DC4A0, "✔", 3, Sound.TRIUMPH),
    QUEST_FAILED("quest_failed", 0xFFD9596A, "✖", 3, Sound.ALARM),
    REWARD_AVAILABLE("reward_available", 0xFFF1D58E, "✦", 2, Sound.TRIUMPH),
    WARNING("warning", 0xFFE08A45, "⚠", 4, Sound.ALARM),
    DANGER("danger", 0xFFE04A5A, "☠", 5, Sound.ALARM),
    PORTAL_AVAILABLE("portal_available", 0xFFB98AE0, "◎", 3, Sound.REVEAL),
    MYSTERIOUS("mysterious", 0xFFB4AEBC, "∴", 2, Sound.SOFT),
    /** Etapa 4.15: "SYSTEM ERROR" (falha sem explicacao; Time Warp e fenomenos futuros). */
    SYSTEM_ERROR("system_error", 0xFFC94E5E, "×", 4, Sound.SOFT);

    /** Familia do som de entrada (o cliente escolhe o arquivo, o volume vem da config). */
    public enum Sound { NONE, TICK, SOFT, REVEAL, TRIUMPH, ALARM }

    private final String id;
    private final int color;
    private final String glyph;
    private final int priority;
    private final Sound sound;

    NoticeStyle(String id, int color, String glyph, int priority, Sound sound) {
        this.id = id;
        this.color = color;
        this.glyph = glyph;
        this.priority = priority;
        this.sound = sound;
    }

    public String id() { return id; }
    public int color() { return color; }
    public String glyph() { return glyph; }
    /** 0 = mais baixa (atualizacao de objetivo), 5 = perigo. */
    public int priority() { return priority; }
    public Sound sound() { return sound; }
    public String translationKey() { return "notice.respectcraft.style." + id; }

    public static NoticeStyle byId(String id) {
        for (NoticeStyle s : values()) if (s.id.equals(id)) return s;
        return null;
    }

    public static NoticeStyle byOrdinal(int ordinal) {
        NoticeStyle[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : SYSTEM_INFO;
    }
}
