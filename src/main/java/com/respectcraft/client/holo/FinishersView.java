package com.respectcraft.client.holo;

import com.respectcraft.client.finisher.FinisherChoiceClient;
import com.respectcraft.client.ui.Ui;
import com.respectcraft.finisher.loadout.FinisherLoadout;
import com.respectcraft.network.FinisherLoadoutClientCache;
import com.respectcraft.network.FinisherLoadoutNetworking;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Section 10 "Finishers" (roadmap item 4, Finisher Selection &amp; Loadout): the selection mode (Random / Preset /
 * Manual) and the preset (up to four common finishers), with each finisher's status for this player (available, locked,
 * needs its skill or Element). Reads only {@link FinisherLoadoutClientCache}; every click is a request the server checks
 * ({@code FinisherLoadoutService}). Entering the section asks the server for a fresh status once.
 */
final class FinishersView extends HoloView {
    FinishersView(HoloMenu menu) { super(menu, HoloCharacterScreen.Section.FINISHERS); }

    // the statuses depend on unlocks, skills and the Element: when one of those changes while the section is shown, the
    // server is asked again (once per change, never per frame)
    private int unlockRevision = -1;
    private long profileRevision = -1;

    @Override
    void onEnter() {
        super.onEnter();
        refresh();
    }

    private void refresh() {
        unlockRevision = com.respectcraft.network.UnlockClientCache.revision();
        profileRevision = com.respectcraft.network.ProfileClientCache.revision();
        send(FinisherLoadoutNetworking.ACTION_REFRESH, 0, "");
    }

    private static void send(int action, int mode, String id) {
        PacketDistributor.sendToServer(new FinisherLoadoutNetworking.Request(action, mode, id));
    }

    @Override
    float body(HoloCanvas c, float w, float viewportHeight, float since) {
        if (unlockRevision != com.respectcraft.network.UnlockClientCache.revision()
                || profileRevision != com.respectcraft.network.ProfileClientCache.revision()) {
            refresh();
        }
        float x = 10F, iw = w - 20F, y = 3F;
        int stage = 1;
        FinisherLoadout.Mode mode = FinisherLoadoutClientCache.mode();
        List<String> preset = FinisherLoadoutClientCache.preset();

        // ---- mode
        c.stage(since, stage++);
        c.caption(tr("gui.respectcraft.holo.finishers.mode").toUpperCase(Locale.ROOT), x, y + 2F, c.muted());
        y += 12F;
        FinisherLoadout.Mode[] modes = FinisherLoadout.Mode.values();
        float gap = 4F, bw = (iw - gap * (modes.length - 1)) / modes.length;
        for (int i = 0; i < modes.length; i++) {
            FinisherLoadout.Mode m = modes[i];
            c.button("finishers.mode." + m.id(), tr("gui.respectcraft.holo.finishers.mode." + m.id()), x + i * (bw + gap), y, bw, 14F,
                    null, accent(), true, m == mode, "", () -> {
                        if (FinisherLoadoutClientCache.mode() != m) send(FinisherLoadoutNetworking.ACTION_MODE, m.ordinal(), "");
                        Ui.playClick(1F);
                    });
        }
        y += 18F;
        c.stage(since, stage++);
        y += c.wrap(Component.translatable("gui.respectcraft.holo.finishers.mode." + mode.id() + ".desc"), x, y, iw, 3, c.text()) + 3F;
        y += c.wrap(Component.translatable("gui.respectcraft.holo.finishers.scope"), x, y, iw, 3, c.dim()) + 6F;

        // ---- preset header
        c.stage(since, stage++);
        String title = tr("gui.respectcraft.holo.finishers.preset", preset.size(), FinisherLoadout.MAX_PRESET).toUpperCase(Locale.ROOT);
        c.caption(title, x, y + 2F, mode == FinisherLoadout.Mode.PRESET ? accent() : c.muted());
        float cw = 40F;
        c.button("finishers.clear", tr("gui.respectcraft.holo.finishers.clear"), x + iw - cw, y, cw, 12F, null, HoloStyle.RED,
                !preset.isEmpty(), false, "", () -> {
                    send(FinisherLoadoutNetworking.ACTION_CLEAR, 0, "");
                    Ui.playClick(0.8F);
                });
        y += 16F;

        // ---- finishers (catalog order) + preset ids the catalog lost
        List<FinisherLoadoutNetworking.Entry> entries = new ArrayList<>(FinisherLoadoutClientCache.entries());
        List<String> known = entries.stream().map(FinisherLoadoutNetworking.Entry::id).toList();
        for (String id : preset) if (!known.contains(id)) entries.add(new FinisherLoadoutNetworking.Entry(id, -1));
        if (entries.isEmpty()) {
            c.stage(since, stage);
            return y + c.wrap(Component.translatable("gui.respectcraft.holo.finishers.empty"), x, y, iw, 3, c.muted()) + 6F;
        }
        for (FinisherLoadoutNetworking.Entry e : entries) {
            c.stage(since, Math.min(stage++, 9));
            boolean in = preset.contains(e.id());
            int col = statusColor(e.status());
            float rowH = 22F;
            c.card(com.respectcraft.ui.HoloSilhouette.Kind.WARRANT, x, y, iw, rowH, Ui.alpha(col, in ? 0.16F : 0.06F), Ui.alpha(col, 0.02F),
                    Ui.alpha(in ? accent() : col, in ? 0.75F : 0.3F), Ui.alpha(col, 0.8F));
            if (in) c.rhombus(x + 7F, y + rowH / 2F, 2.5F, 3.5F, Ui.alpha(accent(), 0.95F), 0);
            String name = FinisherChoiceClient.name(e.id()).getString();
            float bw2 = 44F;
            // text column: from the marker to the button, with a small gap (the tooltip has the whole name)
            int textW = (int) (iw - bw2 - 26F);
            c.text(Ui.fit(c.font, name, textW), x + 14F, y + 4F, in ? c.text() : c.muted(), true);
            c.text(Ui.fit(c.font, statusLabel(e.status()), textW), x + 14F, y + 13F, Ui.alpha(col, 0.95F), false);
            // Same rule as the server (FinisherLoadoutRules.toggle): any loadout finisher may wait in the preset; the
            // pick only ever uses the ones allowed at that moment. Ids the catalog lost can only be removed.
            boolean canAdd = e.status() >= 0 && preset.size() < FinisherLoadout.MAX_PRESET;
            c.button("finishers.toggle." + e.id(), tr(in ? "gui.respectcraft.holo.finishers.remove" : "gui.respectcraft.holo.finishers.add"),
                    x + iw - bw2 - 4F, y + 4F, bw2, 14F, null, in ? HoloStyle.RED : HoloStyle.GREEN, in || canAdd, false, "", () -> {
                        send(FinisherLoadoutNetworking.ACTION_TOGGLE, 0, e.id());
                        Ui.playClick(in ? 0.85F : 1.15F);
                    });
            if (c.over(x, y, iw - bw2 - 8F, rowH)) {
                List<Component> tip = new ArrayList<>();
                tip.add(Component.literal(name).withStyle(s -> s.withColor(col & 0xFFFFFF).withBold(true)));
                tip.add(Component.literal(e.id()).withStyle(ChatFormatting.DARK_GRAY));
                Component desc = FinisherChoiceClient.description(e.id());
                if (!desc.getString().isEmpty()) tip.add(desc.copy().withStyle(ChatFormatting.GRAY));
                if (e.status() > FinisherLoadoutNetworking.STATUS_AVAILABLE) {
                    tip.add(Component.translatable("gui.respectcraft.holo.finishers.later").withStyle(ChatFormatting.DARK_AQUA));
                }
                c.tooltip(tip);
            }
            y += rowH + 3F;
        }
        return y + 4F;
    }

    private static int statusColor(int status) {
        return switch (status) {
            case FinisherLoadoutNetworking.STATUS_AVAILABLE -> HoloStyle.GREEN;
            case FinisherLoadoutNetworking.STATUS_LOCKED -> HoloStyle.RED;
            case FinisherLoadoutNetworking.STATUS_NEEDS_SKILL, FinisherLoadoutNetworking.STATUS_NEEDS_ELEMENT -> HoloStyle.EMBER;
            default -> HoloStyle.IRON;
        };
    }

    private static String statusLabel(int status) {
        return tr(switch (status) {
            case FinisherLoadoutNetworking.STATUS_AVAILABLE -> "gui.respectcraft.holo.finishers.status.available";
            case FinisherLoadoutNetworking.STATUS_LOCKED -> "gui.respectcraft.holo.finishers.status.locked";
            case FinisherLoadoutNetworking.STATUS_NEEDS_SKILL -> "gui.respectcraft.holo.finishers.status.skill";
            case FinisherLoadoutNetworking.STATUS_NEEDS_ELEMENT -> "gui.respectcraft.holo.finishers.status.element";
            default -> "gui.respectcraft.holo.finishers.missing";
        });
    }
}
