package com.respectcraft.client.holo;

import com.respectcraft.client.relic.RelicClient;
import com.respectcraft.client.relic.RelicLooks;
import com.respectcraft.client.ui.Ui;
import com.respectcraft.network.RelicClientCache;
import com.respectcraft.network.RelicNetworking;
import com.respectcraft.network.RelicNetworking.AbilityView;
import com.respectcraft.network.RelicNetworking.Action;
import com.respectcraft.network.RelicNetworking.RelicView;
import com.respectcraft.network.RelicNetworking.StatView;
import com.respectcraft.relic.RelicAbilityDef;
import com.respectcraft.relic.RelicCosmeticDef;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicItem;
import com.respectcraft.relic.RelicItems;
import com.respectcraft.relic.RelicProgression;
import com.respectcraft.relic.RelicQuality;
import com.respectcraft.relic.RelicRarity;
import com.respectcraft.relic.RelicRules;
import com.respectcraft.relic.RelicStatDef;
import com.respectcraft.relic.Relics;
import com.respectcraft.skill.SkillDef;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Secao 08 "Relics" (Etapa 4.14): os tres slots equipados (tecla, recarga/cargas, visibilidade, desequipar), a coleção
 * guardada (ordenar, filtrar, favoritas; duplicatas aparecem como copias diferentes) e os detalhes da copia escolhida:
 * raridade, realidade de origem, qualidade intrinseca, cada stat (rolagem e valor efetivo com as camadas na dica),
 * habilidades com o estado, progressao (so se o tipo tiver), aparencia da copia e comparacao com outra copia do mesmo
 * tipo.
 *
 * <p>So apresentacao: le {@link RelicClientCache} e pede tudo por {@link RelicNetworking.ActionRequest} (pelo id unico
 * da copia); o servidor ({@code RelicService}) decide e devolve o estado real.
 */
final class RelicsView extends HoloView {
    static final ResourceLocation ICON = SkillDef.iconTexture("reliquia");

    private enum Sort { RARITY, QUALITY, NAME, NEWEST }
    private enum Filter { ALL, FAVORITES, SAME_TYPE }

    private UUID selected;
    private UUID compareWith;
    private Sort sort = Sort.RARITY;
    private Filter filter = Filter.ALL;

    RelicsView(HoloMenu menu) { super(menu, HoloCharacterScreen.Section.RELICS); }

    @Override
    void onEnter() {
        super.onEnter();
        send(Action.REFRESH, null, -1);
    }

    private static void send(Action action, UUID id, int slot) {
        PacketDistributor.sendToServer(new RelicNetworking.ActionRequest(action, Optional.ofNullable(id), slot));
    }

    @Override
    float headerRight(HoloCanvas c, float w) {
        RelicNetworking.LoadoutSync l = RelicClientCache.loadout();
        int eq = 0;
        if (l != null) for (Optional<RelicView> v : l.equipped()) if (v.isPresent()) eq++;
        String s = tr("gui.respectcraft.holo.relics.count", eq, RelicRules.EQUIP_SLOTS, l == null ? 0 : l.storage().size(), l == null ? 0 : l.capacity());
        float pw = c.font.width(s) + 8F;
        c.pill(s, w - 10F - pw, 7F, eq > 0 ? accent() : 0xFF3A4654);
        return w - 14F - pw;
    }

    @Override
    float body(HoloCanvas c, float w, float viewportHeight, float since) {
        float x = 10F, iw = w - 20F, y = 3F;
        RelicNetworking.LoadoutSync l = RelicClientCache.loadout();
        if (l == null) {
            c.text(tr("gui.respectcraft.holo.relics.loading"), x, y, c.dim(), false);
            return y + 14F;
        }
        int stage = 1;
        // ---- slots equipados
        c.stage(since, stage++);
        c.caption(tr("gui.respectcraft.holo.relics.equipped"), x, y + 1F, c.muted());
        y += 13F;
        boolean row = iw >= 300F;
        float gap = 4F, cw = row ? (iw - 2F * gap) / 3F : iw, ch = 44F;
        for (int s = 0; s < RelicRules.EQUIP_SLOTS; s++) {
            Optional<RelicView> v = s < l.equipped().size() ? l.equipped().get(s) : Optional.empty();
            float cx = row ? x + s * (cw + gap) : x, cy = row ? y : y + s * (ch + gap);
            slotCard(c, s, v.orElse(null), (l.hiddenMask() & (1 << s)) != 0, cx, cy, cw, ch);
        }
        y += row ? ch + 8F : 3F * (ch + gap) + 4F;
        y += c.wrap(Component.translatable("gui.respectcraft.holo.relics.keys_hint"), x, y, iw, 4, c.dim()) + 6F;

        // ---- depositar o que esta na mao
        if (c.mc.player != null && RelicItems.isRelic(c.mc.player.getMainHandItem())) {
            c.stage(since, stage++);
            c.button("relics.deposit", tr("gui.respectcraft.holo.relics.deposit", c.mc.player.getMainHandItem().getHoverName().getString()),
                    x, y, Math.min(iw, 220F), 15F, ICON, HoloStyle.GOLD, true, false, "", () -> send(Action.DEPOSIT_HAND, null, -1));
            y += 21F;
        }

        // ---- colecao
        c.stage(since, stage++);
        c.divider(x, y, iw, accent());
        y += 6F;
        c.caption(tr("gui.respectcraft.holo.relics.collection", l.storage().size(), l.capacity()), x, y + 1F, c.muted());
        y += 14F;
        float half = (iw - 6F) / 2F;
        selector(c, "relics.sort", x, y, half, tr("gui.respectcraft.holo.relics.sort." + sort.name().toLowerCase(Locale.ROOT)),
                dir -> sort = Sort.values()[Math.floorMod(sort.ordinal() + dir, Sort.values().length)]);
        selector(c, "relics.filter", x + half + 6F, y, half, tr("gui.respectcraft.holo.relics.filter." + filter.name().toLowerCase(Locale.ROOT)),
                dir -> filter = Filter.values()[Math.floorMod(filter.ordinal() + dir, Filter.values().length)]);
        y += 18F;
        List<RelicView> list = collection(l);
        if (l.storage().isEmpty()) {
            y += c.wrap(Component.translatable("gui.respectcraft.holo.relics.empty"), x, y, iw, 3, c.dim()) + 6F;
        } else if (list.isEmpty()) {
            c.text(tr("gui.respectcraft.holo.relics.filtered_out"), x, y, c.dim(), false);
            y += 14F;
        }
        for (RelicView v : list) {
            c.stage(since, Math.min(stage++, 8));
            y = row(c, v, x, y, iw) + 2F;
        }

        // ---- detalhes
        RelicView sel = find(l, selected);
        if (sel == null) {
            selected = null;
            return y + 4F;
        }
        y += 6F;
        c.stage(since, Math.min(stage, 9));
        c.divider(x, y, iw, accent());
        y += 6F;
        return details(c, l, sel, x, y, iw) + 4F;
    }

    // ------------------------------------------------------------------------------------------------ slots

    private void slotCard(HoloCanvas c, int slot, RelicView v, boolean hidden, float x, float y, float w, float h) {
        RelicDefinition def = v == null ? null : Relics.get(v.instance().definition());
        int col = def == null ? 0xFF55657A : def.rarity().color() | 0xFF000000;
        boolean isSel = v != null && v.instance().instanceId().equals(selected);
        c.fill(x, y, w, h, Ui.alpha(col, isSel ? 0.16F : 0.07F));
        c.frame(x, y, w, h, Ui.alpha(col, isSel ? 0.85F : 0.4F));
        String key = RelicClient.keyBound(slot) ? RelicClient.keyName(slot).getString() : "—";
        c.text(tr("gui.respectcraft.holo.relics.slot", slot + 1), x + 5F, y + 4F, c.muted(), false);
        c.textRight(Ui.fit(c.font, "[" + key + "]", (int) (w * 0.45F)), x + w - 5F, y + 4F, c.dim(), false);
        if (v == null) {
            c.textCentered(tr("gui.respectcraft.holo.relics.slot_empty"), x + w / 2F, y + 20F, c.dim(), false);
            return;
        }
        // gema na cor da copia
        int gem = gem(def, v);
        c.glow(x + 10F, y + 20F, 8F, Ui.alpha(gem, 0.5F));
        c.fill(x + 7F, y + 17F, 6F, 6F, gem);
        String name = def == null ? v.instance().definition().toString() : Component.translatable(def.translationKey()).getString();
        c.text(Ui.fit(c.font, name, (int) (w - 22F)), x + 17F, y + 16F, col, true);
        c.text(Ui.fit(c.font, status(v), (int) (w - 10F)), x + 5F, y + 31F, HoloStyle.CYAN_SOFT, false);
        HoloZone z = c.zone(x, y, w, 28F);
        z.click = () -> { selected = v.instance().instanceId(); compareWith = null; };
        // rotulos em texto (glifos como "◉"/"✕" ficam cortados num botao estreito); largura pela fonte
        String eye = tr(hidden ? "gui.respectcraft.holo.relics.show_short" : "gui.respectcraft.holo.relics.hide_short");
        String off = tr("gui.respectcraft.holo.relics.unequip");
        float room = (w - 11F) / 2F;
        float ew = Math.min(room, c.font.width(eye) + 12F), ow = Math.min(room, c.font.width(off) + 12F);
        float ox = x + w - ow - 3F, ex = ox - ew - 3F;
        c.button("relics.slot" + slot + ".eye", eye, ex, y + h - 15F, ew, 12F, null, accent(), true, !hidden, "",
                () -> send(Action.TOGGLE_VISUAL, null, slot));
        c.button("relics.slot" + slot + ".off", off, ox, y + h - 15F, ow, 12F, null, HoloStyle.RED, true, false, "",
                () -> send(Action.UNEQUIP, null, slot));
        if (c.over(ex, y + h - 15F, ew, 12F)) c.tooltip(List.of(Component.translatable(
                hidden ? "gui.respectcraft.holo.relics.show" : "gui.respectcraft.holo.relics.hide")));
    }

    /** Estado curto da principal habilidade de tecla/reacao: pronta, recarga em s, cargas, ligada. */
    private String status(RelicView v) {
        long now = clientTime();
        for (AbilityView a : v.abilities()) {
            if (!a.unlocked()) continue;
            if (a.maxCharges() > 0) {
                String s = tr("gui.respectcraft.holo.relics.charges", a.charges(), a.maxCharges());
                if (a.charges() < a.maxCharges() && a.cooldownUntil() > now) s += " · " + seconds(a.cooldownUntil() - now);
                return s;
            }
            if (a.cooldownUntil() > now) return tr("gui.respectcraft.holo.relics.cooldown", seconds(a.cooldownUntil() - now));
            if (a.toggled()) return tr("gui.respectcraft.holo.relics.toggled_on");
        }
        return tr("gui.respectcraft.holo.relics.ready");
    }

    // ------------------------------------------------------------------------------------------------ colecao

    private List<RelicView> collection(RelicNetworking.LoadoutSync l) {
        List<RelicView> list = new ArrayList<>();
        RelicView sel = find(l, selected);
        for (RelicView v : l.storage()) {
            if (filter == Filter.FAVORITES && !v.instance().favorite()) continue;
            if (filter == Filter.SAME_TYPE && (sel == null || !sel.instance().definition().equals(v.instance().definition()))) continue;
            list.add(v);
        }
        Comparator<RelicView> cmp = switch (sort) {
            case RARITY -> Comparator.<RelicView>comparingInt(v -> -rarity(v).ordinal()).thenComparing(v -> -v.quality());
            case QUALITY -> Comparator.comparingDouble(v -> -v.quality());
            case NAME -> Comparator.comparing(RelicsView::name, String.CASE_INSENSITIVE_ORDER).thenComparing(v -> -v.quality());
            case NEWEST -> Comparator.comparingLong(v -> -v.instance().acquired().gameTime());
        };
        list.sort(Comparator.<RelicView>comparingInt(v -> v.instance().favorite() ? 0 : 1).thenComparing(cmp));
        return list;
    }

    private float row(HoloCanvas c, RelicView v, float x, float y, float w) {
        RelicDefinition def = Relics.get(v.instance().definition());
        int col = def == null ? 0xFF8090A0 : def.rarity().color() | 0xFF000000;
        boolean isSel = v.instance().instanceId().equals(selected);
        float h = 15F;
        boolean hot = c.over(x, y, w, h);
        c.fill(x, y, w, h, Ui.alpha(col, isSel ? 0.18F : hot ? 0.1F : 0.04F));
        if (isSel) c.fill(x, y, 2F, h, col);
        c.fill(x + 5F, y + 5F, 5F, 5F, gem(def, v));
        String q = RelicQuality.percent(v.quality()) + "%";
        String origin = "#" + shortOrigin(v.instance().origin());
        float right = w - 6F - c.font.width(q) - 6F - c.font.width(origin);
        String star = v.instance().favorite() ? "★ " : "";
        c.text(Ui.fit(c.font, star + name(v), (int) (right - 18F)), x + 14F, y + 4F, col, false);
        c.textRight(origin, x + w - 10F - c.font.width(q), y + 4F, c.dim(), false);
        c.textRight(q, x + w - 4F, y + 4F, qualityColor(def, v), false);
        HoloZone z = c.zone(x, y, w, h);
        z.click = () -> {
            if (selected != null && !selected.equals(v.instance().instanceId()) && find(RelicClientCache.loadout(), selected) != null
                    && sameType(find(RelicClientCache.loadout(), selected), v)) {
                compareWith = selected;
            }
            selected = v.instance().instanceId();
        };
        if (hot) c.tooltip(List.of(Component.literal(name(v)).withStyle(s -> s.withColor(col & 0xFFFFFF)),
                Component.translatable("gui.respectcraft.holo.relics.select_hint").withStyle(ChatFormatting.GRAY)));
        return y + h;
    }

    // ------------------------------------------------------------------------------------------------ detalhes

    private float details(HoloCanvas c, RelicNetworking.LoadoutSync l, RelicView v, float x, float y, float w) {
        RelicDefinition def = Relics.get(v.instance().definition());
        RelicInstance r = v.instance();
        if (def == null || !v.known()) {
            c.text(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.unknown", r.definition().toString()), (int) w), x, y, HoloStyle.RED, false);
            return y + 14F;
        }
        int col = def.rarity().color() | 0xFF000000;
        int equippedSlot = slotOf(l, r.instanceId());
        // titulo
        int gem = gem(def, v);
        c.glow(x + 8F, y + 8F, 12F, Ui.alpha(gem, 0.55F));
        c.fill(x + 4F, y + 4F, 8F, 8F, gem);
        String name = Component.translatable(def.translationKey()).getString();
        c.type(HoloCanvas.Type.LABEL, Ui.fit(c.font, name, (int) (w - 20F)), x + 18F, y + 2F, 1.1F, col);
        y += 16F;
        float px = x;
        px += c.pill(Component.translatable(def.rarity().translationKey()).getString(), px, y, col) + 4F;
        px += c.pill(tr("relic.respectcraft.class." + def.classification()), px, y, 0xFF3A4654) + 4F;
        if (equippedSlot >= 0) c.pill(tr("gui.respectcraft.holo.relics.in_slot", equippedSlot + 1), px, y, accent());
        y += 15F;
        y += c.wrap(Component.translatable(def.translationKey() + ".desc"), x, y, w, 4, c.muted()) + 4F;
        // origem e qualidade
        String originLabel = tr(def.origin().label());
        c.text(Ui.fit(c.font, originLabel + ": #" + r.origin(), (int) w), x, y, HoloStyle.VIOLET, false);
        if (c.over(x, y - 1F, w, 10F)) c.tooltip(List.of(Component.literal("#" + r.origin()),
                Component.translatable("gui.respectcraft.holo.relics.origin_hint").withStyle(ChatFormatting.GRAY)));
        y += 12F;
        RelicQuality.Band band = RelicQuality.band(def.qualityBands(), v.quality());
        String qs = tr("gui.respectcraft.holo.relics.quality", Component.translatable(band.translationKey()).getString(),
                RelicQuality.percent(v.quality()));
        c.text(Ui.fit(c.font, qs, (int) w), x, y, band.color() | 0xFF000000, false);
        y += 11F;
        c.bar(x, y, w, 4F, v.quality(), band.color() | 0xFF000000, 0, false);
        y += 9F;

        // comparacao com outra copia do mesmo tipo
        List<RelicView> dupes = duplicates(l, v);
        RelicView other = null;
        if (!dupes.isEmpty()) {
            other = dupes.stream().filter(d -> d.instance().instanceId().equals(compareWith)).findFirst().orElse(dupes.get(0));
            compareWith = other.instance().instanceId();
            RelicView o = other;
            selector(c, "relics.compare", x, y, w, tr("gui.respectcraft.holo.relics.compare", "#" + o.instance().shortId(),
                    RelicQuality.percent(o.quality())), dir -> {
                int i = dupes.indexOf(o);
                compareWith = dupes.get(Math.floorMod(i + dir, dupes.size())).instance().instanceId();
            });
            y += 17F;
        }

        // stats
        c.caption(tr("gui.respectcraft.holo.relics.stats"), x, y + 1F, c.muted());
        y += 13F;
        for (RelicStatDef stat : def.stats()) y = statRow(c, def, stat, v, other, x, y, w);

        // habilidades
        y += 4F;
        c.caption(tr("gui.respectcraft.holo.relics.abilities"), x, y + 1F, c.muted());
        y += 13F;
        for (RelicAbilityDef a : def.abilities()) y = abilityRow(c, def, a, v, x, y, w);

        // progressao (so se o tipo tiver)
        if (def.progression().isPresent()) {
            var prog = def.progression().get();
            y += 4F;
            String rank = RelicProgression.rank(prog, v.level()).map(rk -> Component.translatable(rk.translationKey()).getString()).orElse("");
            String lv = tr("gui.respectcraft.holo.relics.level", v.level(), prog.maxLevel()) + (rank.isEmpty() ? "" : " · " + rank);
            c.text(Ui.fit(c.font, lv, (int) w), x, y, HoloStyle.GOLD, false);
            y += 11F;
            boolean max = v.level() >= prog.maxLevel();
            float frac = max ? 1F : v.nextLevelXp() <= 0 ? 0F : Math.min(1F, v.levelXp() / (float) v.nextLevelXp());
            c.bar(x, y, w, 4F, frac, HoloStyle.GOLD, 0, false);
            y += 7F;
            c.text(max ? tr("gui.respectcraft.holo.relics.max_level") : tr("gui.respectcraft.holo.relics.xp", v.levelXp(), v.nextLevelXp()),
                    x, y, c.dim(), false);
            y += 12F;
        }

        // aparencia da copia
        RelicCosmeticDef.Look look = RelicLooks.of(def, r.cosmeticSeed(), v.quality());
        c.fill(x, y + 1F, 7F, 7F, look.gem());
        c.fill(x + 9F, y + 1F, 7F, 7F, look.secondary());
        String variant = look.variant().isEmpty() ? "" : tr("relic.respectcraft.variant." + look.variant()) + " · ";
        c.text(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.look", variant, String.format(Locale.ROOT, "%+.0f°", look.hueShift())),
                (int) (w - 20F)), x + 20F, y, c.muted(), false);
        y += 13F;

        // acoes
        float bw = (w - 9F) / 4F;
        UUID id = r.instanceId();
        if (equippedSlot >= 0) {
            c.button("relics.d.unequip", tr("gui.respectcraft.holo.relics.unequip"), x, y, bw, 14F, null, HoloStyle.RED, true, false, "",
                    () -> send(Action.UNEQUIP, null, equippedSlot));
        } else {
            c.button("relics.d.equip", tr("gui.respectcraft.holo.relics.equip"), x, y, bw, 14F, null, HoloStyle.GREEN, true, false, "",
                    () -> send(Action.EQUIP, id, -1));
        }
        c.button("relics.d.withdraw", tr("gui.respectcraft.holo.relics.withdraw"), x + bw + 3F, y, bw, 14F, null, accent(),
                equippedSlot < 0 && !r.protectedFlag(), false, "", () -> send(Action.WITHDRAW, id, -1));
        c.button("relics.d.fav", r.favorite() ? "★" : "☆", x + 2F * (bw + 3F), y, bw, 14F, null, HoloStyle.GOLD, true, r.favorite(), "",
                () -> send(Action.FAVORITE, id, -1));
        c.button("relics.d.lock", tr(r.protectedFlag() ? "gui.respectcraft.holo.relics.protected_short" : "gui.respectcraft.holo.relics.protect_short"), x + 3F * (bw + 3F), y, bw, 14F, null, HoloStyle.VIOLET, true,
                r.protectedFlag(), "", () -> send(Action.PROTECT, id, -1));
        if (c.over(x + 2F * (bw + 3F), y, bw, 14F)) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.favorite")));
        if (c.over(x + 3F * (bw + 3F), y, bw, 14F)) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.protect")));
        y += 19F;
        c.text(Ui.fit(c.font, "#" + r.shortId() + " · " + tr("gui.respectcraft.holo.relics.acquired", r.acquired().source()), (int) w),
                x, y, c.dim(), false);
        return y + 11F;
    }

    private float statRow(HoloCanvas c, RelicDefinition def, RelicStatDef stat, RelicView v, RelicView other, float x, float y, float w) {
        StatView sv = v.stat(stat.id());
        RelicInstance.Roll roll = v.instance().rolls().get(stat.id());
        double intrinsic = sv != null ? sv.intrinsic() : roll != null ? roll.value() : stat.min();
        double total = sv != null ? sv.total() : intrinsic;
        String label = Component.translatable(stat.translationKey()).getString();
        String eff = RelicItem.format(stat, total);
        float effW = c.font.width(eff);
        // valor efetivo a direita, rolagem (intrinseco) no meio
        c.text(Ui.fit(c.font, label, (int) (w * 0.45F)), x, y, c.text(), false);
        c.textRight(eff, x + w, y, Math.abs(total - intrinsic) > 1e-4 ? HoloStyle.GREEN : c.text(), false);
        String base = stat.fixed() ? "" : RelicItem.format(stat, intrinsic);
        float mid = x + w * 0.47F;
        c.text(Ui.fit(c.font, base, (int) (w - (mid - x) - effW - 26F)), mid, y, c.dim(), false);
        // comparacao: seta para cima = esta copia e melhor (respeita "menor e melhor")
        if (other != null && !stat.fixed()) {
            RelicInstance.Roll mine = v.instance().rolls().get(stat.id()), theirs = other.instance().rolls().get(stat.id());
            if (mine != null && theirs != null && Math.abs(mine.value() - theirs.value()) > 1e-6) {
                boolean better = stat.direction().better(mine.value(), theirs.value());
                c.textRight(better ? "▲" : "▼", x + w - effW - 4F, y, better ? HoloStyle.GREEN : HoloStyle.RED, false);
            }
        }
        y += 10F;
        if (!stat.fixed() && roll != null) {
            c.bar(x, y, w * 0.45F, 2F, (float) roll.q(), def.rarity().color() | 0xFF000000, 0, false);
        }
        if (c.over(x, y - 10F, w, 13F)) {
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal(label).withStyle(ChatFormatting.BOLD));
            tip.add(Component.translatable("gui.respectcraft.holo.relics.range", RelicItem.format(stat, stat.min()), RelicItem.format(stat, stat.max()),
                    Component.translatable(stat.direction() == RelicStatDef.Direction.LOWER_BETTER ? "gui.respectcraft.holo.relics.lower_better"
                            : "gui.respectcraft.holo.relics.higher_better")).withStyle(ChatFormatting.GRAY));
            if (roll != null && !stat.fixed()) tip.add(Component.translatable("gui.respectcraft.holo.relics.roll", RelicQuality.percent(roll.q()))
                    .withStyle(ChatFormatting.GRAY));
            if (sv != null) {
                tip.add(Component.translatable("gui.respectcraft.holo.relics.layer.intrinsic", RelicItem.format(stat, sv.intrinsic())));
                if (Math.abs(sv.progression() - sv.intrinsic()) > 1e-4)
                    tip.add(Component.translatable("gui.respectcraft.holo.relics.layer.progression", RelicItem.format(stat, sv.progression())));
                if (Math.abs(sv.scaling() - sv.progression()) > 1e-4)
                    tip.add(Component.translatable("gui.respectcraft.holo.relics.layer.scaling", RelicItem.format(stat, sv.scaling())));
                if (Math.abs(sv.conditional() - sv.scaling()) > 1e-4)
                    tip.add(Component.translatable("gui.respectcraft.holo.relics.layer.conditional", RelicItem.format(stat, sv.conditional())));
                if (Math.abs(sv.synergy() - sv.conditional()) > 1e-4)
                    tip.add(Component.translatable("gui.respectcraft.holo.relics.layer.synergy", RelicItem.format(stat, sv.synergy())));
                tip.add(Component.translatable("gui.respectcraft.holo.relics.layer.total", RelicItem.format(stat, sv.total()))
                        .withStyle(ChatFormatting.GREEN));
                if (sv.clamped()) tip.add(Component.translatable("gui.respectcraft.holo.relics.layer.clamped").withStyle(ChatFormatting.GOLD));
            }
            c.tooltip(tip);
        }
        return y + 4F;
    }

    private float abilityRow(HoloCanvas c, RelicDefinition def, RelicAbilityDef a, RelicView v, float x, float y, float w) {
        AbilityView av = v.ability(a.id());
        boolean unlocked = av == null || av.unlocked();
        String name = Component.translatable(def.abilityKey(a.id())).getString();
        String kind = tr("gui.respectcraft.holo.relics.activation." + a.activation().name().toLowerCase(Locale.ROOT));
        int col = !unlocked ? c.dim() : a.activation().keyed() ? HoloStyle.CYAN : HoloStyle.CYAN_SOFT;
        float kw = c.font.width(kind) + 8F;
        c.text(Ui.fit(c.font, name, (int) (w - kw - 6F)), x, y, col, true);
        c.pillRight(kind, x + w, y - 2F, unlocked ? accent() : 0xFF3A4654);
        y += 11F;
        y += c.wrap(Component.translatable(def.abilityKey(a.id()) + ".desc"), x + 4F, y, w - 4F, 4, c.muted()) + 1F;
        List<String> state = new ArrayList<>();
        if (!unlocked) state.add(tr("gui.respectcraft.holo.relics.unlocks_at", a.unlockLevel()));
        if (av != null && unlocked) {
            long now = clientTime();
            if (av.maxCharges() > 0) state.add(tr("gui.respectcraft.holo.relics.charges", av.charges(), av.maxCharges()));
            if (av.cooldownUntil() > now) state.add(tr("gui.respectcraft.holo.relics.cooldown", seconds(av.cooldownUntil() - now)));
            if (!a.modes().isEmpty()) {
                String mode = a.modes().get(Math.floorMod(av.mode(), a.modes().size()));
                state.add(tr("gui.respectcraft.holo.relics.mode", Component.translatable(def.abilityKey(a.id()) + ".mode." + mode).getString()));
            }
            if (a.activation() == RelicAbilityDef.Activation.TOGGLE)
                state.add(tr(av.toggled() ? "gui.respectcraft.holo.relics.toggled_on" : "gui.respectcraft.holo.relics.toggled_off"));
            if (!a.conditions().isEmpty() && !av.conditionsMet()) state.add(tr("gui.respectcraft.holo.relics.conditions_off"));
        }
        if (!state.isEmpty()) {
            c.text(Ui.fit(c.font, String.join(" · ", state), (int) (w - 4F)), x + 4F, y, unlocked ? HoloStyle.GOLD : c.dim(), false);
            y += 10F;
        }
        return y + 3F;
    }

    // ------------------------------------------------------------------------------------------------ apoio

    private static RelicView find(RelicNetworking.LoadoutSync l, UUID id) {
        if (l == null || id == null) return null;
        for (Optional<RelicView> v : l.equipped()) if (v.isPresent() && v.get().instance().instanceId().equals(id)) return v.get();
        for (RelicView v : l.storage()) if (v.instance().instanceId().equals(id)) return v;
        return null;
    }

    private static int slotOf(RelicNetworking.LoadoutSync l, UUID id) {
        for (int i = 0; i < l.equipped().size(); i++) {
            Optional<RelicView> v = l.equipped().get(i);
            if (v.isPresent() && v.get().instance().instanceId().equals(id)) return i;
        }
        return -1;
    }

    private static List<RelicView> duplicates(RelicNetworking.LoadoutSync l, RelicView v) {
        List<RelicView> out = new ArrayList<>();
        for (Optional<RelicView> e : l.equipped()) e.filter(o -> sameType(o, v) && !o.instance().instanceId().equals(v.instance().instanceId())).ifPresent(out::add);
        for (RelicView o : l.storage()) if (sameType(o, v) && !o.instance().instanceId().equals(v.instance().instanceId())) out.add(o);
        return out;
    }

    private static boolean sameType(RelicView a, RelicView b) {
        return a != null && b != null && a.instance().definition().equals(b.instance().definition());
    }

    private static String name(RelicView v) {
        RelicDefinition def = Relics.get(v.instance().definition());
        return def == null ? v.instance().definition().toString() : Component.translatable(def.translationKey()).getString();
    }

    private static RelicRarity rarity(RelicView v) {
        RelicDefinition def = Relics.get(v.instance().definition());
        return def == null ? RelicRarity.COMMON : def.rarity();
    }

    private static int gem(RelicDefinition def, RelicView v) {
        if (def == null) return 0xFF8090A0;
        return 0xFF000000 | RelicLooks.of(def, v.instance().cosmeticSeed(), v.quality()).gem();
    }

    private static int qualityColor(RelicDefinition def, RelicView v) {
        var bands = def == null ? RelicQuality.DEFAULT_BANDS : def.qualityBands();
        return RelicQuality.band(bands, v.quality()).color() | 0xFF000000;
    }

    private static String shortOrigin(String origin) {
        return origin.length() <= 8 ? origin : origin.substring(0, 4) + "…" + origin.substring(origin.length() - 3);
    }

    private static long clientTime() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.level == null ? 0L : mc.level.getGameTime();
    }

    private static String seconds(long ticks) {
        return String.format(Locale.ROOT, "%.1fs", Math.max(0L, ticks) / 20.0);
    }

    /** Seletor "◀ valor ▶" (como o da caca a recompensa). */
    private void selector(HoloCanvas c, String key, float x, float y, float w, String value, java.util.function.IntConsumer step) {
        float bw = 20F;
        c.button(key + ".prev", "◀", x, y, bw, 13F, null, accent(), true, false, "", () -> step.accept(-1));
        c.button(key + ".next", "▶", x + w - bw, y, bw, 13F, null, accent(), true, false, "", () -> step.accept(1));
        c.textCentered(Ui.fit(c.font, value, (int) (w - 2F * bw - 6F)), x + w / 2F, y + 3F, c.text(), false);
        HoloZone z = c.zone(x + bw, y, w - 2F * bw, 13F);
        z.scroll = amount -> step.accept(amount > 0 ? -1 : 1);
    }
}
