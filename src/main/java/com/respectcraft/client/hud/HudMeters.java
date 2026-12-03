package com.respectcraft.client.hud;

import com.respectcraft.needs.Need;
import com.respectcraft.needs.Needs;

/** Instantaneo visual das necessidades (0 a 100), lido da copia sincronizada pelo servidor. */
public record HudMeters(int emotion) {
    public HudMeters {
        emotion = clamp(emotion);
    }

    public static HudMeters of(Needs needs) {
        return new HudMeters(needs.percent(Need.MOOD));
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }
}
