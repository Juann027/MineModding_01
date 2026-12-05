package com.respectcraft.client.holo;

import com.mojang.math.Axis;
import com.respectcraft.client.relic.RelicClient;
import com.respectcraft.client.relic.RelicIcons;
import com.respectcraft.client.relic.RelicLooks;
import com.respectcraft.client.relic.RelicModelPainter;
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
import com.respectcraft.relic.RelicVisualDef;
import com.respectcraft.relic.Relics;
import com.respectcraft.skill.SkillDef;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import software.bernie.geckolib.cache.object.BakedGeoModel;

/**
 * Secao 08 "Relics" (Etapa 4.14; refeita na 4.17 como relicario): tres sockets de equipamento sempre visiveis, o cofre
 * em grade (celulas vazias visiveis ate a capacidade, sprites 16x16 animados, ornamento por raridade, favorita,
 * protegida, equipada; ordenar/filtrar em cache; rolagem propria; so as linhas visiveis sao desenhadas), a vitrine
 * persistente da copia escolhida (modelo 3D com a animacao de repouso, girado pelo mouse ou devagar sozinho, ou o sprite
 * ampliado) e as informacoes em camadas (principal sempre; abas Stats, Abilities, Progress, Origin e a comparacao lado a
 * lado de duplicatas). Equipar: clicar no socket com uma copia escolhida, o botao Equip ou arrastar a celula ate o
 * socket; arrastar o socket de volta ao cofre desequipa. Placa larga quando ha espaco; estreita = sub-vistas.
 *
 * <p>Nada aqui conhece uma reliquia especifica: tudo vem da definicao (icone, modelo, vitrine, textos). So apresentacao:
 * le {@link RelicClientCache} e pede tudo por {@link RelicNetworking.ActionRequest} (id unico da copia); o servidor
 * decide.
 */
final class RelicsView extends HoloView {
    static final ResourceLocation ICON = SkillDef.iconTexture("reliquia");

    private enum Sort { RARITY, QUALITY, NAME, NEWEST }
    private enum Filter { ALL, FAVORITES, SAME_TYPE, WORKING }
    private enum Tab { OVERVIEW, STATS, ABILITIES, PROGRESS, ORIGIN }
    private enum Pane { VAULT, INSPECT }

    private static final float CELL = 22F, CELL_GAP = 3F;

    private UUID selected;
    private UUID compareWith;
    private boolean comparing;
    private Sort sort = Sort.RARITY;
    private Filter filter = Filter.ALL;
    private int rarityFilter = -1;
    private Tab tab = Tab.OVERVIEW;
    private Pane pane = Pane.VAULT;
    private float selectedAt = -1e9F, equipFlash[] = {-1e9F, -1e9F, -1e9F};
    private int pendingReplace = -1;
    private float pendingAt;

    // rolagens proprias
    private float gridScroll, gridTarget, gridMax;
    private float infoScroll, infoTarget, infoMax;

    // vitrine: retangulo (local do painel) e rotacao do usuario
    private float sx, sy, ss;
    private boolean showcase3D;
    private float yaw = -25F, pitch = 12F, lastTouch = -1e9F;
    private float dragX, dragY;

    // arrasto de copia (cofre -> socket, socket -> cofre)
    private UUID dragId;
    private int dragFromSlot = -1;
    private boolean dragging;
    private float dragPX, dragPY, dragStartX, dragStartY;
    private final float[][] sockets = new float[RelicRules.EQUIP_SLOTS][4];
    private final float[] vaultRect = new float[4];

    // cache do cofre filtrado/ordenado
    private Object cacheSync;
    private String cacheKey = "";
    private List<RelicView> cache = List.of();

    RelicsView(HoloMenu menu) { super(menu, HoloCharacterScreen.Section.RELICS); }

    @Override
    boolean wide() { return true; }

    @Override
    boolean fitsContent() { return false; }

    @Override
    void onEnter() {
        super.onEnter();
        gridScroll = gridTarget = infoScroll = infoTarget = 0F;
        send(Action.REFRESH, null, -1);
    }

    @Override
    boolean scrollBy(double amount) { return false; }

    /** Altura da informacao principal (nome, selos, origem/qualidade, habilidade, acoes, abas) acima da area da aba. */
    private static final float PRIMARY_INFO_H = 84F;

    /** Nao usado: {@link #draw} faz o layout fixo com rolagens proprias (cofre e abas). */
    @Override
    float body(HoloCanvas c, float w, float viewportHeight, float since) { return 0F; }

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
        c.pill(s, w - 10F - pw, 7F, eq > 0 ? accent() : HoloStyle.PLAQUE);
        return w - 14F - pw;
    }

    // ================================================================================================ desenho

    @Override
    void draw(HoloCanvas c, float w, float h, float since) {
        HoloStyle.Theme theme = HoloStyle.theme(section());
        c.body(theme.shape(), w, h, accent(), theme, motifColor());
        c.alpha = c.panel.contentAlpha;
        header(c, w, since);
        showcase3D = false;
        float top = HoloView.HEADER + 4F, bottom = h - 7F;
        RelicNetworking.LoadoutSync l = RelicClientCache.loadout();
        if (l == null) {
            c.text(tr("gui.respectcraft.holo.relics.loading"), 12F, top + 4F, c.dim(), false);
            return;
        }
        gridScroll = HoloAnim.approach(gridScroll, gridTarget, 16F, c.dt);
        infoScroll = HoloAnim.approach(infoScroll, infoTarget, 16F, c.dt);
        if (pendingReplace >= 0 && c.time - pendingAt > 3F) pendingReplace = -1;
        RelicView sel = find(l, selected);
        if (sel == null) selected = null;
        boolean wide = w >= 430F;
        float x0 = 9F, right = w - 9F;
        if (wide) {
            float lw = Math.max(170F, Math.min(232F, w * 0.42F));
            float rx = x0 + lw + 9F;
            // coluna esquerda: vitrine + informacoes
            c.stage(since, 1);
            // vitrine adaptavel: com uma reliquia selecionada a aba (stats, comparacao) fica com ~66 px no minimo;
            // em placas altas (modo tela) a vitrine volta a ocupar ate 42% da coluna
            float avail = bottom - top, maxShow = Math.min(lw * 0.78F, avail * 0.42F);
            float showH = sel == null ? maxShow : Mth.clamp(avail - PRIMARY_INFO_H - 66F, Math.min(60F, maxShow), maxShow);
            showcase(c, l, sel, x0, top, lw, showH);
            info(c, l, sel, x0, top + showH + 4F, lw, bottom - top - showH - 4F, since);
            // coluna direita: sockets, barra do cofre, grade
            c.stage(since, 2);
            float sh = socketRow(c, l, rx, top, right - rx);
            c.stage(since, 3);
            float ty = toolbar(c, l, rx, top + sh + 5F, right - rx);
            vault(c, l, rx, ty + 3F, right - rx, bottom - ty - 3F, since);
            // linha vertical gravada entre as colunas
            c.alpha = c.panel.contentAlpha;
            c.managed(() -> {
                for (float yy = top + 4F; yy < bottom - 4F; yy += 3F) c.fill(x0 + lw + 4F, yy, 1F, 1F, Ui.alpha(HoloStyle.BRONZE, 0.55F));
            });
        } else {
            c.stage(since, 1);
            float sh = socketRow(c, l, x0, top, right - x0);
            float y = top + sh + 4F;
            float half = (right - x0 - 4F) / 2F;
            c.button("relics.pane.vault", tr("gui.respectcraft.holo.relics.pane.vault"), x0, y, half, 13F, null, accent(), true,
                    pane == Pane.VAULT, "", () -> pane = Pane.VAULT);
            c.button("relics.pane.inspect", tr("gui.respectcraft.holo.relics.pane.inspect"), x0 + half + 4F, y, half, 13F, null, accent(),
                    sel != null, pane == Pane.INSPECT, "", () -> pane = Pane.INSPECT);
            y += 17F;
            c.stage(since, 2);
            if (pane == Pane.INSPECT && sel != null) {
                float showH = Math.min(96F, (bottom - y) * 0.42F);
                showcase(c, l, sel, x0, y, right - x0, showH);
                info(c, l, sel, x0, y + showH + 4F, right - x0, bottom - y - showH - 4F, since);
            } else {
                float ty = toolbar(c, l, x0, y, right - x0);
                vault(c, l, x0, ty + 3F, right - x0, bottom - ty - 3F, since);
            }
        }
        dragGhost(c, l);
    }

    // ------------------------------------------------------------------------------------------------ sockets

    /** Os tres sockets: icone, numeral, tecla, raridade, cargas/recarga, arte de vazio; alvo de clique e de soltar. */
    private float socketRow(HoloCanvas c, RelicNetworking.LoadoutSync l, float x, float y, float w) {
        float gap = 5F, sw = (w - 2F * gap) / 3F, h = 46F;
        RelicView sel = find(l, selected);
        boolean selStored = sel != null && slotOf(l, sel.instance().instanceId()) < 0;
        for (int s = 0; s < RelicRules.EQUIP_SLOTS; s++) {
            Optional<RelicView> v = s < l.equipped().size() ? l.equipped().get(s) : Optional.empty();
            float px = x + s * (sw + gap);
            sockets[s][0] = c.panelX(px);
            sockets[s][1] = c.panelY(y);
            sockets[s][2] = sw;
            sockets[s][3] = h;
            socket(c, l, s, v.orElse(null), (l.hiddenMask() & (1 << s)) != 0, px, y, sw, h, selStored ? sel : null);
        }
        return h;
    }

    private void socket(HoloCanvas c, RelicNetworking.LoadoutSync l, int slot, RelicView v, boolean hidden, float x, float y, float w, float h,
                        RelicView candidate) {
        RelicDefinition def = v == null ? null : Relics.get(v.instance().definition());
        int tone = def == null ? HoloStyle.IRON : tone(def.rarity());
        boolean isSel = v != null && v.instance().instanceId().equals(selected);
        boolean hot = c.over(x, y, w, h);
        boolean dropTarget = dragging && dragFromSlot < 0 && c.panel.cursorX >= c.panelX(x) && c.panel.cursorX < c.panelX(x + w)
                && c.panel.cursorY >= c.panelY(y) && c.panel.cursorY < c.panelY(y + h);
        float k = c.hoverAnim("relics.socket" + slot, hot || dropTarget);
        float flash = HoloAnim.flash(c.time, equipFlash[slot], 0.8F);
        // placa gravada: lamina escura com bordas em bronze/ouro e um encaixe circular para a reliquia
        int edge = Ui.lerpColor(HoloStyle.BRONZE, tone, 0.35F + 0.45F * Math.max(k, isSel ? 1F : 0F));
        c.blade(x, y, w, h, 4F, Ui.alpha(Ui.lerpColor(HoloStyle.GLASS_TOP, tone, 0.06F + 0.1F * k), 0.92F),
                Ui.alpha(HoloStyle.WELL, 0.95F), Ui.alpha(edge, 0.95F));
        float cx = x + 15F, cy = y + h / 2F, tx = x + 30F, tw = w - 30F - 4F;
        // encaixe: anel de runas girando devagar quando ocupado
        float ring = v == null ? 0F : HoloAnim.orbit(c.time, 14F, slot * 70F);
        c.sprite(HoloStyle.RUNE_RING, cx, cy, 27F, ring, Ui.alpha(v == null ? HoloStyle.IRON : tone, v == null ? 0.35F : 0.6F + 0.3F * k), false);
        c.rhombus(cx, cy, 11F, 11F, Ui.alpha(HoloStyle.WELL, 0.95F), Ui.alpha(Ui.lerpColor(HoloStyle.BRONZE, tone, 0.5F), 0.9F));
        if (flash > 0F) c.glow(cx, cy, 20F + 10F * (1F - flash), Ui.alpha(tone, 0.7F * flash));
        // numeral do slot e tecla
        String numeral = HoloStyle.roman(slot + 1);
        c.text(numeral, x + 3F, y + 3F, Ui.alpha(HoloStyle.AGED_GOLD, 0.9F), false);
        String key = RelicClient.keyBound(slot) ? RelicClient.keyName(slot).getString() : "\u2014";
        String keyFit = Ui.fit(c.font, key, (int) (w * 0.3F));
        c.textRight(keyFit, x + w - 4F, y + h - 11F, c.dim(), false);
        if (v == null) {
            // arte de vazio: losango apagado + convite
            c.rhombus(cx, cy, 4F, 6F, 0, Ui.alpha(HoloStyle.IRON, 0.8F));
            String label = candidate != null ? tr("gui.respectcraft.holo.relics.socket_place") : tr("gui.respectcraft.holo.relics.slot_empty");
            List<String> lines = wordLines(c, label, (int) tw, 2);
            for (int i = 0; i < lines.size(); i++)
                c.text(lines.get(i), tx, y + 6F + 10F * i, candidate != null ? HoloStyle.AGED_GOLD : c.dim(), false);
        } else {
            icon(c, def, v, cx - 8F, cy - 8F, 16F, 1F);
            String path = v.instance().definition().getPath();
            String name = def == null ? path.substring(path.lastIndexOf('/') + 1).replace('_', ' ') : Component.translatable(def.translationKey()).getString();
            // nome em ate duas linhas (a coluna e estreita: tres sockets lado a lado), estado abaixo
            float ny = y + 4F;
            for (String line : wordLines(c, name, (int) tw, 2)) {
                c.text(line, tx, ny, tone, false);
                ny += 9F;
            }
            c.text(Ui.fit(c.font, status(v), (int) (tw - c.font.width(keyFit) - 3F)), tx, Math.max(ny + 1F, y + h - 20F), HoloStyle.SILVER, false);
            // recarga/cargas como barra fina
            float frac = readiness(v);
            if (frac >= 0F) c.bar(tx, y + h - 6F, tw - c.font.width(keyFit) - 4F, 2F, frac, tone, 0, false);
            if (hidden) c.text("\u25cc", x + w - 14F, y + 16F, c.dim(), false);
        }
        if (pendingReplace == slot) {
            c.fill(x + 6F, y + h - 3F, w - 12F, 1F, Ui.alpha(HoloStyle.EMBER, 0.9F));
            c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.replace_confirm")));
        }
        HoloZone z = c.zone(x, y, w, h);
        final RelicView view = v;
        z.drag = new HoloZone.Drag() {
            @Override public void press(float px, float py) { beginDrag(view == null ? null : view.instance().instanceId(), slot, px, py); }
            @Override public void move(float px, float py) { moveDrag(px, py); }
            @Override public void release(float px, float py, boolean click) {
                if (click || !dragging) {
                    endDrag();
                    socketClick(l, slot, view, candidate);
                } else dropAt(px, py);
            }
        };
        if (hot && !dragging) {
            List<Component> tip = new ArrayList<>();
            tip.add(Component.translatable("gui.respectcraft.holo.relics.slot", slot + 1).withStyle(ChatFormatting.GOLD));
            if (pendingReplace == slot) tip.add(Component.translatable("gui.respectcraft.holo.relics.replace_confirm").withStyle(ChatFormatting.RED));
            if (view != null) {
                tip.add(Component.literal(name(view)));
                tip.add(Component.translatable("gui.respectcraft.holo.relics.socket_hint").withStyle(ChatFormatting.GRAY));
            } else if (candidate != null) {
                tip.add(Component.translatable("gui.respectcraft.holo.relics.socket_place_hint", name(candidate)).withStyle(ChatFormatting.GRAY));
            } else tip.add(Component.translatable("gui.respectcraft.holo.relics.socket_empty_hint").withStyle(ChatFormatting.GRAY));
            c.tooltip(tip);
        }
    }

    private void socketClick(RelicNetworking.LoadoutSync l, int slot, RelicView occupant, RelicView candidate) {
        if (candidate != null) {
            if (occupant != null && pendingReplace != slot) {
                // substituicao segura: segundo clique confirma
                pendingReplace = slot;
                pendingAt = menu.time();
                return;
            }
            pendingReplace = -1;
            equipFlash[slot] = menu.time();
            send(Action.EQUIP, candidate.instance().instanceId(), slot);
            return;
        }
        if (occupant != null) select(occupant.instance().instanceId());
    }

    // ------------------------------------------------------------------------------------------------ cofre

    private float toolbar(HoloCanvas c, RelicNetworking.LoadoutSync l, float x, float y, float w) {
        float gap = 4F, third = (w - 2F * gap) / 3F;
        selector(c, "relics.sort", x, y, third, tr("gui.respectcraft.holo.relics.sort." + sort.name().toLowerCase(Locale.ROOT)),
                dir -> sort = Sort.values()[Math.floorMod(sort.ordinal() + dir, Sort.values().length)]);
        selector(c, "relics.filter", x + third + gap, y, third, tr("gui.respectcraft.holo.relics.filter." + filter.name().toLowerCase(Locale.ROOT)),
                dir -> filter = Filter.values()[Math.floorMod(filter.ordinal() + dir, Filter.values().length)]);
        String rar = rarityFilter < 0 ? tr("gui.respectcraft.holo.relics.rarity_all")
                : Component.translatable(RelicRarity.values()[rarityFilter].translationKey()).getString();
        selector(c, "relics.rarity", x + 2F * (third + gap), y, third, rar,
                dir -> rarityFilter = Math.floorMod(rarityFilter + 1 + dir, RelicRarity.values().length + 1) - 1);
        y += 16F;
        if (c.mc.player != null && RelicItems.isRelic(c.mc.player.getMainHandItem())) {
            c.button("relics.deposit", tr("gui.respectcraft.holo.relics.deposit", c.mc.player.getMainHandItem().getHoverName().getString()),
                    x, y, w, 13F, ICON, HoloStyle.GOLD, true, false, "", () -> send(Action.DEPOSIT_HAND, null, -1));
            y += 16F;
        }
        return y;
    }

    private void vault(HoloCanvas c, RelicNetworking.LoadoutSync l, float x, float y, float w, float h, float since) {
        List<RelicView> list = filtered(l);
        int cols = Math.max(1, (int) ((w - 4F + CELL_GAP) / (CELL + CELL_GAP)));
        float gridW = cols * (CELL + CELL_GAP) - CELL_GAP;
        float gx = x + (w - gridW) / 2F;
        boolean showEmpty = filter == Filter.ALL && rarityFilter < 0;
        int total = showEmpty ? Math.max(list.size(), l.capacity()) : list.size();
        int rows = (total + cols - 1) / cols;
        float contentH = rows * (CELL + CELL_GAP);
        gridMax = Math.max(0F, contentH - h);
        if (gridTarget > gridMax) gridTarget = gridMax;
        vaultRect[0] = c.panelX(x);
        vaultRect[1] = c.panelY(y);
        vaultRect[2] = w;
        vaultRect[3] = h;
        // poco do cofre
        c.fill(x, y, w, h, Ui.alpha(HoloStyle.WELL, 0.55F));
        c.frame(x, y, w, h, Ui.alpha(HoloStyle.BRONZE, 0.5F));
        boolean dropHere = dragging && dragFromSlot >= 0 && over(c, vaultRect);
        if (dropHere) c.frame(x - 1F, y - 1F, w + 2F, h + 2F, Ui.alpha(HoloStyle.AGED_GOLD, 0.9F));
        HoloZone back = c.zone(x, y, w, h);
        back.scroll = amount -> gridTarget = Math.max(0F, Math.min(gridMax, gridTarget - (float) amount * (CELL + CELL_GAP)));
        if (l.storage().isEmpty() && !showEmpty) {
            c.wrap(Component.translatable("gui.respectcraft.holo.relics.empty"), x + 6F, y + 6F, w - 12F, 4, c.dim());
            return;
        }
        if (list.isEmpty() && !showEmpty) {
            c.text(tr("gui.respectcraft.holo.relics.filtered_out"), x + 6F, y + 6F, c.dim(), false);
            return;
        }
        c.surface.scissor(c.panelX(x) + 1F, c.panelY(y) + 1F, w - 2F, h - 2F);
        try {
            int firstRow = Math.max(0, (int) ((gridScroll - 2F) / (CELL + CELL_GAP)));
            int lastRow = Math.min(rows - 1, (int) ((gridScroll + h) / (CELL + CELL_GAP)));
            for (int r = firstRow; r <= lastRow; r++) {
                for (int col = 0; col < cols; col++) {
                    int i = r * cols + col;
                    if (i >= total) break;
                    float cx = gx + col * (CELL + CELL_GAP), cy = y + 2F + r * (CELL + CELL_GAP) - gridScroll;
                    if (i < list.size()) cell(c, list.get(i), cx, cy, y, y + h, i, since);
                    else emptyCell(c, cx, cy);
                }
            }
        } finally {
            c.surface.unscissor();
        }
        if (gridMax > 0F) {
            float barH = Math.max(12F, h * h / contentH);
            float barY = y + (h - barH) * (gridScroll / gridMax);
            c.blade(x + w - 4F, barY, 3F, barH, 1F, Ui.alpha(accent(), 0.7F), Ui.alpha(accent(), 0.3F), 0);
        }
    }

    private void emptyCell(HoloCanvas c, float x, float y) {
        c.fill(x, y, CELL, CELL, Ui.alpha(HoloStyle.WELL, 0.6F));
        c.frame(x, y, CELL, CELL, Ui.alpha(HoloStyle.IRON, 0.55F));
        c.fill(x + CELL / 2F - 0.5F, y + CELL / 2F - 0.5F, 1F, 1F, Ui.alpha(HoloStyle.IRON, 0.7F));
    }

    private void cell(HoloCanvas c, RelicView v, float x, float y, float clipTop, float clipBottom, int index, float since) {
        RelicDefinition def = Relics.get(v.instance().definition());
        UUID id = v.instance().instanceId();
        int tone = def == null ? HoloStyle.GARNET : tone(def.rarity());
        boolean isSel = id.equals(selected);
        boolean isCmp = comparing && id.equals(compareWith);
        boolean visible = y + CELL > clipTop && y < clipBottom;
        boolean hot = visible && c.over(x, y, CELL, CELL) && c.panel.cursorY >= c.panelY(clipTop) && c.panel.cursorY < c.panelY(clipBottom);
        float k = c.hoverAnim("relics.cell." + id, hot);
        float s = c.hoverAnim("relics.cell.sel." + id, isSel);
        float lift = 1F * k;
        // celula: poco escuro, moldura gravada na cor da raridade (envelhecida), cantoneira de raridade
        c.fill(x, y - lift, CELL, CELL, Ui.alpha(Ui.lerpColor(HoloStyle.WELL, tone, 0.08F + 0.1F * k + 0.12F * s), 0.95F));
        c.frame(x, y - lift, CELL, CELL, Ui.alpha(Ui.lerpColor(HoloStyle.BRONZE, tone, 0.4F + 0.5F * Math.max(k, s)), 0.95F));
        c.fill(x + 1F, y - lift + 1F, 3F, 1F, tone);
        c.fill(x + 1F, y - lift + 1F, 1F, 3F, tone);
        RelicRarity rar = def == null ? RelicRarity.COMMON : def.rarity();
        if (rar.ordinal() >= RelicRarity.EPIC.ordinal()) {
            // raras: brilho que respira (o sprite em si nao reinicia nada)
            float p = HoloAnim.pulse(c.time, 2.6F, (id.getLeastSignificantBits() & 255) / 255F);
            c.glow(x + CELL / 2F, y + CELL / 2F - lift, 13F, Ui.alpha(tone, 0.12F + 0.12F * p));
        }
        if (s > 0.01F) c.frame(x - 1F, y - 1F - lift, CELL + 2F, CELL + 2F, Ui.alpha(HoloStyle.BRIGHT_GOLD, s));
        if (isCmp) c.frame(x - 1F, y - 1F - lift, CELL + 2F, CELL + 2F, Ui.alpha(HoloStyle.ARCANE, 0.9F));
        icon(c, def, v, x + 3F, y + 3F - lift, 16F, def == null ? 0.45F : 1F);
        if (v.instance().favorite()) c.text("★", x + CELL - 6F, y - lift, HoloStyle.BRIGHT_GOLD, false);
        if (v.instance().protectedFlag()) c.rhombus(x + CELL - 3F, y + CELL - 3F - lift, 1.5F, 2F, HoloStyle.SILVER, 0);
        if (def == null) c.text("?", x + CELL - 6F, y + CELL - 9F, HoloStyle.EMBER, false);
        else if (!def.design().implemented()) c.fill(x + 2F, y + CELL - 3F - lift, 2F, 2F, Ui.alpha(HoloStyle.IRON, 0.9F));
        if (!visible) return;
        HoloZone z = c.zone(x, Math.max(y, clipTop), CELL, Math.min(y + CELL, clipBottom) - Math.max(y, clipTop));
        z.drag = new HoloZone.Drag() {
            @Override public void press(float px, float py) { beginDrag(id, -1, px, py); }
            @Override public void move(float px, float py) { moveDrag(px, py); }
            @Override public void release(float px, float py, boolean click) {
                if (click || !dragging) {
                    endDrag();
                    cellClick(v);
                } else dropAt(px, py);
            }
        };
        z.scroll = amount -> gridTarget = Math.max(0F, Math.min(gridMax, gridTarget - (float) amount * (CELL + CELL_GAP)));
        if (hot && !dragging) {
            List<Component> tip = new ArrayList<>();
            int col = def == null ? 0xAAAAAA : tone & 0xFFFFFF;
            tip.add(Component.literal(name(v)).withStyle(st -> st.withColor(col)));
            if (def != null) tip.add(Component.translatable(def.rarity().translationKey()).append(" · ")
                    .append(Component.translatable("gui.respectcraft.holo.relics.quality_short", RelicQuality.percent(v.quality())))
                    .withStyle(ChatFormatting.GRAY));
            else tip.add(Component.translatable("gui.respectcraft.holo.relics.unknown_short").withStyle(ChatFormatting.RED));
            tip.add(Component.literal("#" + shortOrigin(v.instance().origin())).withStyle(ChatFormatting.DARK_PURPLE));
            tip.add(Component.translatable("gui.respectcraft.holo.relics.cell_hint").withStyle(ChatFormatting.DARK_GRAY));
            c.tooltip(tip);
        }
    }

    private void cellClick(RelicView v) {
        UUID id = v.instance().instanceId();
        if (selected != null && !selected.equals(id) && comparing) {
            RelicView cur = find(RelicClientCache.loadout(), selected);
            if (sameType(cur, v)) {
                compareWith = id;
                return;
            }
        }
        select(id);
    }

    private void select(UUID id) {
        if (!Objects.equals(id, selected)) {
            selected = id;
            selectedAt = menu.time();
            compareWith = null;
            comparing = false;
            infoTarget = infoScroll = 0F;
            if (HoloConfig.motion() > 0F && lastTouch < menu.time() - 3F) yaw = -25F;
        }
    }

    // ------------------------------------------------------------------------------------------------ arrasto

    private void beginDrag(UUID id, int fromSlot, float px, float py) {
        dragId = id;
        dragFromSlot = fromSlot;
        dragging = false;
        dragStartX = dragPX = px;
        dragStartY = dragPY = py;
    }

    private void moveDrag(float px, float py) {
        dragPX = px;
        dragPY = py;
        if (dragId != null && !dragging && Math.abs(px - dragStartX) + Math.abs(py - dragStartY) > 5F) dragging = true;
    }

    private void endDrag() {
        dragging = false;
        dragId = null;
        dragFromSlot = -1;
    }

    private void dropAt(float px, float py) {
        UUID id = dragId;
        int from = dragFromSlot;
        endDrag();
        if (id == null) return;
        if (from < 0) {
            for (int s = 0; s < sockets.length; s++) {
                float[] r = sockets[s];
                if (px >= r[0] && px < r[0] + r[2] && py >= r[1] && py < r[1] + r[3]) {
                    equipFlash[s] = menu.time();
                    send(Action.EQUIP, id, s); // ocupado: o servidor troca com seguranca (o antigo volta ao cofre)
                    return;
                }
            }
        } else if (px >= vaultRect[0] && px < vaultRect[0] + vaultRect[2] && py >= vaultRect[1] && py < vaultRect[1] + vaultRect[3]) {
            send(Action.UNEQUIP, null, from);
        }
    }

    private void dragGhost(HoloCanvas c, RelicNetworking.LoadoutSync l) {
        if (!dragging || dragId == null) return;
        RelicView v = find(l, dragId);
        if (v == null) return;
        c.resetOrigin();
        c.alpha = c.panel.contentAlpha;
        RelicDefinition def = Relics.get(v.instance().definition());
        int tone = def == null ? HoloStyle.IRON : tone(def.rarity());
        c.glow(dragPX, dragPY, 14F, Ui.alpha(tone, 0.5F));
        icon(c, def, v, dragPX - 9F, dragPY - 9F, 18F, 0.9F);
    }

    private static boolean over(HoloCanvas c, float[] r) {
        return c.panel.cursorX >= r[0] && c.panel.cursorX < r[0] + r[2] && c.panel.cursorY >= r[1] && c.panel.cursorY < r[1] + r[3];
    }

    // ------------------------------------------------------------------------------------------------ vitrine

    private void showcase(HoloCanvas c, RelicNetworking.LoadoutSync l, RelicView v, float x, float y, float w, float h) {
        // palco: poco escuro, moldura gravada, aneis e runas (2D); o modelo vem na passada 3D (draw3D)
        c.fill(x, y, w, h, Ui.alpha(HoloStyle.WELL, 0.7F));
        c.frame(x, y, w, h, Ui.alpha(HoloStyle.BRONZE, 0.65F));
        float cx = x + w / 2F, cy = y + h * 0.52F, r = Math.min(w, h) * 0.46F;
        RelicDefinition def = v == null ? null : Relics.get(v.instance().definition());
        RelicVisualDef.Showcase sc = def == null ? RelicVisualDef.Showcase.DEFAULT : def.visual().showcase();
        RelicCosmeticDef.Look look = def == null ? null : RelicLooks.of(def, v.instance().cosmeticSeed(), v.quality());
        int tone = def == null ? HoloStyle.IRON : sc.accent() != 0 ? sc.accent() : Ui.lerpColor(look.gem() | 0xFF000000, HoloStyle.AGED_GOLD, 0.45F);
        float enter = def == null ? 1F : HoloAnim.enter(c.time, selectedAt, 0.45F);
        c.sprite(HoloStyle.RUNE_RING, cx, cy, r * 2.1F, HoloAnim.orbit(c.time, -6F, 0F), Ui.alpha(tone, 0.22F + 0.2F * enter), true);
        c.sprite(HoloStyle.RUNE_RING, cx, cy, r * 1.45F, HoloAnim.orbit(c.time, 9F, 40F), Ui.alpha(HoloStyle.BRONZE, 0.35F), true);
        c.glow(cx, cy, r * 1.1F, Ui.alpha(tone, 0.18F + 0.1F * HoloAnim.pulse(c.time, 3.2F, 0F)));
        if (sc.pedestal()) {
            float pw = w * 0.5F, py = y + h - 13F;
            c.blade(cx - pw / 2F, py, pw, 6F, 3F, Ui.alpha(HoloStyle.BRONZE, 0.75F), Ui.alpha(HoloStyle.WELL, 0.9F), Ui.alpha(HoloStyle.AGED_GOLD, 0.6F));
            c.runes(cx - pw / 2F + 4F, py + 7F, pw - 8F, def == null ? 7 : def.id().hashCode(), Ui.alpha(HoloStyle.AGED_GOLD, 0.45F));
        }
        // particulas orbitais (pontos), a cor do destaque
        if (def != null && HoloConfig.motion() > 0F) {
            for (int i = 0; i < 5; i++) {
                float a = (float) Math.toRadians(HoloAnim.orbit(c.time, 22F + i * 5F, i * 72F));
                float rr = r * (0.75F + 0.12F * (i % 2));
                c.fill(cx + (float) Math.cos(a) * rr, cy + (float) Math.sin(a) * rr * 0.35F, 1F, 1F, Ui.alpha(tone, 0.7F));
            }
        }
        if (def == null) {
            c.textCentered(v == null ? tr("gui.respectcraft.holo.relics.showcase_empty") : tr("gui.respectcraft.holo.relics.unknown_short"),
                    cx, cy - 4F, c.dim(), false);
            return;
        }
        ss = Math.min(w, h);
        sx = c.panelX(cx);
        sy = c.panelY(cy);
        BakedGeoModel geo = sc.model() ? def.visual().primary().map(e -> RelicModelPainter.model(def, e)).orElse(null) : null;
        if (geo != null) {
            showcase3D = true;
        } else {
            // vitrine em sprite (ou reserva sem modelo): sprite ampliado em pixels inteiros, animado pelo atlas
            float size = Math.max(16F, (float) Math.floor(Math.min(w, h) * 0.55F / 16F) * 16F);
            float bob = HoloConfig.motion() > 0F ? (float) Math.sin(c.time * 1.6F) * 1.5F : 0F;
            icon(c, def, v, cx - size / 2F, cy - size / 2F + bob, size, enter);
        }
        // giro pelo mouse (arrasto) dentro do palco
        HoloZone z = c.zone(x, y, w, h);
        z.drag = new HoloZone.Drag() {
            @Override public void press(float px, float py) { dragX = px; dragY = py; lastTouch = menu.time(); }
            @Override public void move(float px, float py) {
                yaw += (px - dragX) * 1.6F;
                pitch = Math.max(-40F, Math.min(55F, pitch + (py - dragY) * 1.1F));
                dragX = px;
                dragY = py;
                lastTouch = menu.time();
            }
            @Override public void release(float px, float py, boolean click) { lastTouch = menu.time(); }
        };
        if (showcase3D && c.over(x, y, w, h)) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.showcase_hint").withStyle(ChatFormatting.GRAY)));
        // giro automatico lento, 3 s depois do ultimo toque
        if (c.time - lastTouch > 3F && sc.spin() != 0F && HoloConfig.motion() > 0F) yaw += sc.spin() * HoloConfig.motion() * c.dt;
    }

    @Override
    void draw3D(Holo3D r3d, HoloPanel panel) {
        if (!showcase3D) return;
        RelicNetworking.LoadoutSync l = RelicClientCache.loadout();
        RelicView v = find(l, selected);
        RelicDefinition def = v == null ? null : Relics.get(v.instance().definition());
        if (def == null || def.visual().primary().isEmpty()) return;
        RelicVisualDef.Element e = def.visual().primary().get();
        BakedGeoModel geo = RelicModelPainter.model(def, e);
        if (geo == null) return;
        RelicVisualDef.Showcase sc = def.visual().showcase();
        float[] b = RelicModelPainter.bounds(geo, e.model());
        float ext = Math.max(0.05F, Math.max(b[3] - b[0], Math.max(b[4] - b[1], b[5] - b[2])));
        float enter = HoloAnim.enter(menu.time(), selectedAt, 0.45F);
        float scale = ss * 0.5F / ext * sc.scale() * (0.6F + 0.4F * enter);
        RelicCosmeticDef.Look look = RelicLooks.of(def, v.instance().cosmeticSeed(), v.quality());
        double seconds = menu.time() + (v.instance().cosmeticSeed() & 0xFFFF) / 997.0;
        float bob = HoloConfig.motion() > 0F ? (float) Math.sin(menu.time() * 1.6F) * ss * 0.012F : 0F;
        r3d.model(panel.modelView, sx, sy + bob, ss * 0.45F, scale, (stack, buffers) -> {
            stack.mulPose(Axis.XP.rotationDegrees(-pitch + sc.rotation().x()));
            stack.mulPose(Axis.YP.rotationDegrees(yaw + 180F + sc.rotation().y()));
            stack.mulPose(Axis.ZP.rotationDegrees(sc.rotation().z()));
            stack.translate(sc.offset().x() / 16F, sc.offset().y() / 16F, sc.offset().z() / 16F);
            stack.translate(-(b[0] + b[3]) / 2F, -(b[1] + b[4]) / 2F, -(b[2] + b[5]) / 2F);
            RelicModelPainter.paint(stack, buffers, def, e, look, 15728880, OverlayTexture.NO_OVERLAY, seconds, 1F);
        });
    }

    // ------------------------------------------------------------------------------------------------ informacoes

    private void info(HoloCanvas c, RelicNetworking.LoadoutSync l, RelicView v, float x, float y, float w, float h, float since) {
        if (v == null) {
            c.wrap(Component.translatable(l.storage().isEmpty() && l.equipped().stream().noneMatch(Optional::isPresent)
                    ? "gui.respectcraft.holo.relics.empty" : "gui.respectcraft.holo.relics.select_prompt"), x + 2F, y + 4F, w - 4F, 6, c.dim());
            return;
        }
        float limit = y + h;
        RelicDefinition def = Relics.get(v.instance().definition());
        RelicInstance r = v.instance();
        if (def == null || !v.known()) {
            // tipo sem definicao (pacote desligado/removido): mantido intacto, sem efeito
            c.text(Ui.fit(c.font, r.definition().toString(), (int) w), x, y + 2F, HoloStyle.EMBER, false);
            var pack = Relics.packOf(r.definition());
            String why = pack != null && !pack.enabled() ? tr("gui.respectcraft.holo.relics.pack_disabled", pack.name())
                    : tr("gui.respectcraft.holo.relics.definition_missing");
            c.wrap(Component.literal(why), x, y + 14F, w, 5, c.muted());
            return;
        }
        int tone = tone(def.rarity());
        int slot = slotOf(l, r.instanceId());
        // ---- principal (sempre visivel): nome, raridade, origem, qualidade, habilidade principal, acao
        String name = Component.translatable(def.translationKey()).getString();
        float size = c.fitSize(HoloCanvas.Type.LABEL, name, 1.05F, 0.75F, w);
        c.type(HoloCanvas.Type.LABEL, name, x, y + 1F, size, tone);
        y += 12F;
        float px = x;
        px += c.pill(Component.translatable(def.rarity().translationKey()).getString(), px, y, Ui.lerpColor(tone, HoloStyle.WELL, 0.45F)) + 3F;
        String status = def.design().status();
        if (!"functional".equals(status)) px += c.pill(tr("gui.respectcraft.holo.relics.design." + status), px, y,
                def.design().implemented() ? HoloStyle.PLAQUE : 0xFF4A3A3A) + 3F;
        if (slot >= 0) c.pill(tr("gui.respectcraft.holo.relics.in_slot", slot + 1), px, y, accent());
        y += 13F;
        RelicQuality.Band band = RelicQuality.band(def.qualityBands(), v.quality());
        c.text(Ui.fit(c.font, "#" + shortOrigin(r.origin()), (int) (w * 0.5F)), x, y, HoloStyle.ARCANE, false);
        if (c.over(x, y - 1F, w * 0.5F, 10F)) c.tooltip(List.of(Component.literal("#" + r.origin()),
                Component.translatable("gui.respectcraft.holo.relics.origin_hint").withStyle(ChatFormatting.GRAY)));
        String qs = Component.translatable(band.translationKey()).getString() + " " + RelicQuality.percent(v.quality()) + "%";
        c.textRight(Ui.fit(c.font, qs, (int) (w * 0.48F)), x + w, y, band.color() | 0xFF000000, false);
        y += 10F;
        c.bar(x, y, w, 3F, v.quality(), Ui.lerpColor(band.color() | 0xFF000000, HoloStyle.AGED_GOLD, 0.3F), 0, false);
        y += 6F;
        if (!def.abilities().isEmpty()) {
            RelicAbilityDef a = def.abilities().get(0);
            String kind = tr("gui.respectcraft.holo.relics.activation." + a.activation().name().toLowerCase(Locale.ROOT));
            c.text(Ui.fit(c.font, Component.translatable(def.abilityKey(a.id())).getString() + " · " + kind, (int) w), x, y,
                    HoloStyle.AGED_GOLD, false);
            y += 11F;
        }
        // acoes
        float bw = (w - 6F) / 3F;
        UUID id = r.instanceId();
        if (slot >= 0) c.button("relics.d.unequip", tr("gui.respectcraft.holo.relics.unequip"), x, y, bw, 13F, null, HoloStyle.GARNET, true, false, "",
                () -> send(Action.UNEQUIP, null, slot));
        else c.button("relics.d.equip", tr("gui.respectcraft.holo.relics.equip"), x, y, bw, 13F, null, HoloStyle.VERDIGRIS, true, false, "",
                () -> {
                    int target = firstFree(l);
                    if (target >= 0) equipFlash[target] = menu.time();
                    send(Action.EQUIP, id, -1);
                });
        c.button("relics.d.fav", r.favorite() ? "★" : "☆", x + bw + 3F, y, bw * 0.5F - 1.5F, 13F, null, HoloStyle.GOLD, true, r.favorite(), "",
                () -> send(Action.FAVORITE, id, -1));
        c.button("relics.d.lock", r.protectedFlag() ? "◆" : "◇", x + bw * 1.5F + 4.5F, y, bw * 0.5F - 1.5F, 13F, null, HoloStyle.SILVER, true,
                r.protectedFlag(), "", () -> send(Action.PROTECT, id, -1));
        if (c.over(x + bw + 3F, y, bw * 0.5F, 13F)) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.favorite")));
        if (c.over(x + bw * 1.5F + 4.5F, y, bw * 0.5F, 13F)) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.protect")));
        c.button("relics.d.withdraw", tr("gui.respectcraft.holo.relics.withdraw"), x + 2F * (bw + 3F), y, bw, 13F, null, accent(),
                slot < 0 && !r.protectedFlag(), false, "", () -> send(Action.WITHDRAW, id, -1));
        y += 17F;
        // ---- secundario: abas
        // larguras pelo rotulo (o rotulo e desenhado aqui, centrado: o HoloCanvas.button reserva a quina inclinada e
        // cortaria "Growth"); a aba ativa ganha espaco para o losango; a sobra e repartida
        Tab[] tabs = Tab.values();
        String[] labels = new String[tabs.length];
        float[] need = new float[tabs.length];
        float sum = 0F, avail = w - (tabs.length - 1) * 2F;
        for (int i = 0; i < tabs.length; i++) {
            labels[i] = tr("gui.respectcraft.holo.relics.tab." + tabs[i].name().toLowerCase(Locale.ROOT));
            need[i] = c.font.width(labels[i]) + (tab == tabs[i] ? 16F : 8F);
            sum += need[i];
        }
        float spare = (avail - sum) / tabs.length;
        float tx = x;
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            float tw = Math.max(12F, need[i] + spare);
            boolean hot = c.button("relics.tab." + t.name(), "", tx, y, tw, 12F, null, accent(), true, tab == t, "", () -> {
                tab = t;
                infoTarget = infoScroll = 0F;
            });
            String shown = Ui.fit(c.font, labels[i], (int) (tw - (tab == t ? 12F : 4F)));
            float textW = c.font.width(shown);
            c.text(shown, tx + (tw - (tab == t ? 8F : 0F) - textW) / 2F + 1F, y + 2F,
                    tab == t ? HoloStyle.ICE : hot ? c.text() : c.muted(), false);
            if (hot && !shown.equals(labels[i])) c.tooltip(List.of(Component.literal(labels[i])));
            tx += tw + 2F;
        }
        y += 15F;
        // area rolavel da aba (rolagem propria)
        tabArea(c, l, v, def, x, y, w, limit - y);
    }

    private void tabArea(HoloCanvas c, RelicNetworking.LoadoutSync l, RelicView v, RelicDefinition def, float x, float y, float w, float h) {
        if (h < 12F) return;
        c.surface.scissor(c.panelX(x) - 1F, c.panelY(y), w + 2F, h);
        float savedOy = c.panelY(0F), savedOx = c.panelX(0F);
        c.origin(savedOx, savedOy - infoScroll, c.panelY(y), c.panelY(y + h));
        c.g.pose().pushPose();
        c.g.pose().translate(0F, -infoScroll, 0F);
        float end;
        try {
            end = switch (tab) {
                case OVERVIEW -> overview(c, def, v, x, y, w);
                case STATS -> stats(c, l, def, v, x, y, w);
                case ABILITIES -> abilities(c, def, v, x, y, w);
                case PROGRESS -> progress(c, def, v, x, y, w);
                case ORIGIN -> origin(c, def, v, x, y, w);
            };
        } finally {
            c.g.pose().popPose();
            c.origin(savedOx, savedOy, -1e9F, 1e9F);
            c.surface.unscissor();
        }
        infoMax = Math.max(0F, end - y - h + 4F);
        if (infoTarget > infoMax) infoTarget = infoMax;
        HoloZone z = c.zone(x, y, w, h);
        z.scroll = amount -> infoTarget = Math.max(0F, Math.min(infoMax, infoTarget - (float) amount * 14F));
        if (infoMax > 0F) {
            float barH = Math.max(10F, h * h / (h + infoMax));
            float barY = y + (h - barH) * (infoScroll / infoMax);
            c.blade(x + w - 2F, barY, 3F, barH, 1F, Ui.alpha(accent(), 0.7F), Ui.alpha(accent(), 0.3F), 0);
        }
    }

    private float overview(HoloCanvas c, RelicDefinition def, RelicView v, float x, float y, float w) {
        y += c.wrap(Component.translatable(def.translationKey() + ".desc"), x, y, w - 4F, 6, c.muted()) + 4F;
        String effectKey = def.translationKey() + ".effect";
        if (net.minecraft.client.resources.language.I18n.exists(effectKey) && !tr(effectKey).isEmpty()) {
            c.caption(tr("gui.respectcraft.holo.relics.effect"), x, y, c.dim());
            y += 11F;
            y += c.wrap(Component.translatable(effectKey), x, y, w - 4F, 6, c.text()) + 4F;
        }
        if (!def.design().implemented()) {
            y += c.wrap(Component.translatable("gui.respectcraft.holo.relics.design_note." + def.design().status()), x, y, w - 4F, 4,
                    HoloStyle.EMBER) + 4F;
            String concept = def.translationKey() + ".concept";
            if (net.minecraft.client.resources.language.I18n.exists(concept)) {
                c.caption(tr("gui.respectcraft.holo.relics.concept"), x, y, c.dim());
                y += 11F;
                y += c.wrap(Component.translatable(concept), x, y, w - 4F, 6, c.dim()) + 4F;
            }
        }
        // destaque: ate tres stats principais
        int n = 0;
        for (RelicStatDef stat : def.stats()) {
            if (n++ >= 3) break;
            StatView sv = v.stat(stat.id());
            double total = sv != null ? sv.total() : stat.min();
            c.text(Ui.fit(c.font, Component.translatable(stat.translationKey()).getString(), (int) (w * 0.6F)), x, y, c.text(), false);
            c.textRight(RelicItem.format(stat, total), x + w - 4F, y, HoloStyle.BRIGHT_GOLD, false);
            y += 11F;
        }
        return y;
    }

    private float stats(HoloCanvas c, RelicNetworking.LoadoutSync l, RelicDefinition def, RelicView v, float x, float y, float w) {
        List<RelicView> dupes = duplicates(l, v);
        RelicView other = null;
        if (!dupes.isEmpty()) {
            if (comparing) {
                other = dupes.stream().filter(d -> d.instance().instanceId().equals(compareWith)).findFirst().orElse(dupes.get(0));
                compareWith = other.instance().instanceId();
                RelicView o = other;
                selector(c, "relics.compare", x, y, w - 4F, tr("gui.respectcraft.holo.relics.compare", "#" + o.instance().shortId(),
                        RelicQuality.percent(o.quality())), dir -> {
                    int i = dupes.indexOf(o);
                    compareWith = dupes.get(Math.floorMod(i + dir, dupes.size())).instance().instanceId();
                });
                y += 16F;
                c.button("relics.compare.off", tr("gui.respectcraft.holo.relics.compare_off"), x, y, w - 4F, 12F, null, HoloStyle.ARCANE, true,
                        true, "", () -> comparing = false);
            } else {
                c.button("relics.compare.on", tr("gui.respectcraft.holo.relics.compare_on", dupes.size()), x, y, w - 4F, 12F, null, HoloStyle.ARCANE,
                        true, false, "", () -> comparing = true);
            }
            y += 16F;
        }
        if (other != null) {
            // cabecalho lado a lado
            float colA = x + w * 0.52F, colB = x + w - 4F;
            c.text(tr("gui.respectcraft.holo.relics.this_copy"), colA - c.font.width(tr("gui.respectcraft.holo.relics.this_copy")) + 10F, y, c.dim(), false);
            c.textRight("#" + other.instance().shortId(), colB, y, HoloStyle.ARCANE, false);
            y += 11F;
        }
        if (def.stats().isEmpty()) {
            c.text(tr("gui.respectcraft.holo.relics.no_stats"), x, y, c.dim(), false);
            return y + 11F;
        }
        for (RelicStatDef stat : def.stats()) y = statRow(c, def, stat, v, other, x, y, w - 4F);
        return y;
    }

    private float abilities(HoloCanvas c, RelicDefinition def, RelicView v, float x, float y, float w) {
        if (def.abilities().isEmpty()) {
            c.text(tr("gui.respectcraft.holo.relics.no_abilities"), x, y, c.dim(), false);
            return y + 11F;
        }
        for (RelicAbilityDef a : def.abilities()) y = abilityRow(c, def, a, v, x, y, w - 4F);
        return y;
    }

    private float progress(HoloCanvas c, RelicDefinition def, RelicView v, float x, float y, float w) {
        if (def.progression().isEmpty()) {
            c.wrap(Component.translatable("gui.respectcraft.holo.relics.no_progression"), x, y, w - 4F, 3, c.dim());
            return y + 20F;
        }
        var prog = def.progression().get();
        String rank = RelicProgression.rank(prog, v.level()).map(rk -> Component.translatable(rk.translationKey()).getString()).orElse("");
        String lv = tr("gui.respectcraft.holo.relics.level", v.level(), prog.maxLevel()) + (rank.isEmpty() ? "" : " · " + rank);
        c.text(Ui.fit(c.font, lv, (int) w), x, y, HoloStyle.BRIGHT_GOLD, false);
        y += 11F;
        boolean max = v.level() >= prog.maxLevel();
        float frac = max ? 1F : v.nextLevelXp() <= 0 ? 0F : Math.min(1F, v.levelXp() / (float) v.nextLevelXp());
        c.bar(x, y, w - 4F, 4F, frac, HoloStyle.AGED_GOLD, prog.maxLevel() <= 12 ? prog.maxLevel() : 0, false);
        y += 8F;
        c.text(max ? tr("gui.respectcraft.holo.relics.max_level") : tr("gui.respectcraft.holo.relics.xp", v.levelXp(), v.nextLevelXp()),
                x, y, c.dim(), false);
        y += 13F;
        for (var src : prog.sources().keySet()) {
            c.text(Ui.fit(c.font, "◇ " + tr("gui.respectcraft.holo.relics.xp_source", src), (int) w), x, y, c.muted(), false);
            y += 10F;
        }
        return y;
    }

    private float origin(HoloCanvas c, RelicDefinition def, RelicView v, float x, float y, float w) {
        RelicInstance r = v.instance();
        c.caption(tr(def.origin().label()), x, y, c.dim());
        y += 11F;
        y += c.wrap(Component.literal("#" + r.origin()), x, y, w - 4F, 4, HoloStyle.ARCANE) + 4F;
        RelicCosmeticDef.Look look = RelicLooks.of(def, r.cosmeticSeed(), v.quality());
        c.fill(x, y + 1F, 7F, 7F, look.gem() | 0xFF000000);
        c.frame(x, y + 1F, 7F, 7F, HoloStyle.BRONZE);
        c.fill(x + 9F, y + 1F, 7F, 7F, look.secondary() | 0xFF000000);
        c.frame(x + 9F, y + 1F, 7F, 7F, HoloStyle.BRONZE);
        String variant = look.variant().isEmpty() ? "" : tr("relic.respectcraft.variant." + look.variant()) + " · ";
        c.text(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.look", variant, String.format(Locale.ROOT, "%+.0f°", look.hueShift())),
                (int) (w - 24F)), x + 20F, y, c.muted(), false);
        y += 13F;
        c.text(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.acquired", r.acquired().source()), (int) w), x, y, c.dim(), false);
        y += 11F;
        c.text(Ui.fit(c.font, "id #" + r.shortId(), (int) w), x, y, c.dim(), false);
        y += 11F;
        if (!def.design().pack().isEmpty()) {
            c.text(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.pack", def.design().pack()), (int) w), x, y, c.dim(), false);
            y += 11F;
        }
        return y;
    }

    private float statRow(HoloCanvas c, RelicDefinition def, RelicStatDef stat, RelicView v, RelicView other, float x, float y, float w) {
        StatView sv = v.stat(stat.id());
        RelicInstance.Roll roll = v.instance().rolls().get(stat.id());
        double intrinsic = sv != null ? sv.intrinsic() : roll != null ? roll.value() : stat.min();
        double total = sv != null ? sv.total() : intrinsic;
        String label = Component.translatable(stat.translationKey()).getString();
        String eff = RelicItem.format(stat, total);
        if (other != null) {
            // lado a lado: esta copia x a outra (rolagens intrinsecas), seta = melhor/pior respeitando "menor e melhor"
            RelicInstance.Roll theirs = other.instance().rolls().get(stat.id());
            double mine = roll != null ? roll.value() : intrinsic;
            double them = theirs != null ? theirs.value() : mine;
            c.text(Ui.fit(c.font, label, (int) (w * 0.45F)), x, y, c.text(), false);
            String a = RelicItem.format(stat, mine), b = RelicItem.format(stat, them);
            int ca = c.text(), cb = c.dim();
            String mark = "";
            if (!stat.fixed() && Math.abs(mine - them) > 1e-6) {
                boolean better = stat.direction().better(mine, them);
                ca = better ? HoloStyle.VERDIGRIS : HoloStyle.GARNET;
                mark = better ? "▲" : "▼";
            }
            c.textRight(a, x + w * 0.52F + 10F, y, ca, false);
            c.text(mark, x + w * 0.52F + 12F, y, ca, false);
            c.textRight(b, x + w, y, cb, false);
            return y + 11F;
        }
        float effW = c.font.width(eff);
        c.text(Ui.fit(c.font, label, (int) (w * 0.5F)), x, y, c.text(), false);
        c.textRight(eff, x + w, y, Math.abs(total - intrinsic) > 1e-4 ? HoloStyle.VERDIGRIS : c.text(), false);
        String base = stat.fixed() ? "" : RelicItem.format(stat, intrinsic);
        float mid = x + w * 0.52F;
        c.text(Ui.fit(c.font, base, (int) Math.max(0F, w - (mid - x) - effW - 6F)), mid, y, c.dim(), false);
        y += 10F;
        if (!stat.fixed() && roll != null) c.bar(x, y, w * 0.5F, 2F, (float) roll.q(), tone(def.rarity()), 0, false);
        if (c.over(x, y - 10F, w, 13F)) c.tooltip(statTip(stat, roll, sv, label));
        return y + 4F;
    }

    private static List<Component> statTip(RelicStatDef stat, RelicInstance.Roll roll, StatView sv, String label) {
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
            tip.add(Component.translatable("gui.respectcraft.holo.relics.layer.total", RelicItem.format(stat, sv.total())).withStyle(ChatFormatting.GREEN));
            if (sv.clamped()) tip.add(Component.translatable("gui.respectcraft.holo.relics.layer.clamped").withStyle(ChatFormatting.GOLD));
        }
        return tip;
    }

    private float abilityRow(HoloCanvas c, RelicDefinition def, RelicAbilityDef a, RelicView v, float x, float y, float w) {
        AbilityView av = v.ability(a.id());
        boolean unlocked = av == null || av.unlocked();
        String name = Component.translatable(def.abilityKey(a.id())).getString();
        String kind = tr("gui.respectcraft.holo.relics.activation." + a.activation().name().toLowerCase(Locale.ROOT));
        int col = !unlocked ? c.dim() : a.activation().keyed() ? HoloStyle.BRIGHT_GOLD : HoloStyle.AGED_GOLD;
        float kw = c.font.width(kind) + 8F;
        c.text(Ui.fit(c.font, name, (int) (w - kw - 6F)), x, y, col, false);
        c.pillRight(kind, x + w, y - 2F, unlocked ? HoloStyle.PLAQUE : 0xFF2A2A2E);
        y += 11F;
        y += c.wrap(Component.translatable(def.abilityKey(a.id()) + ".desc"), x + 4F, y, w - 4F, 6, c.muted()) + 1F;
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
            c.text(Ui.fit(c.font, String.join(" · ", state), (int) (w - 4F)), x + 4F, y, unlocked ? HoloStyle.BRIGHT_GOLD : c.dim(), false);
            y += 10F;
        }
        return y + 3F;
    }

    // ------------------------------------------------------------------------------------------------ apoio

    /** Icone da copia: sprite proprio do tipo (atlas, animado) ou, sem ele, o item renderizado. */
    private static void icon(HoloCanvas c, RelicDefinition def, RelicView v, float x, float y, float size, float a) {
        TextureAtlasSprite sprite = RelicIcons.sprite(def);
        if (sprite != null) {
            c.atlasSprite(sprite, x, y, size, a);
            return;
        }
        if (def == null) {
            c.rhombus(x + size / 2F, y + size / 2F, size * 0.25F, size * 0.35F, 0, Ui.alpha(HoloStyle.GARNET, 0.8F));
            return;
        }
        c.item(RelicItems.stack(v.instance()), x, y, size);
    }

    /** Cor de raridade envelhecida (o neon puro fica para o texto pequeno). */
    private static int tone(RelicRarity r) { return Ui.lerpColor(r.color() | 0xFF000000, HoloStyle.AGED_GOLD, 0.28F); }

    private List<RelicView> filtered(RelicNetworking.LoadoutSync l) {
        RelicView sel = find(l, selected);
        String key = sort + "|" + filter + "|" + rarityFilter + "|" + (filter == Filter.SAME_TYPE && sel != null ? sel.instance().definition() : "");
        if (l == cacheSync && key.equals(cacheKey)) return cache;
        List<RelicView> list = new ArrayList<>();
        for (RelicView v : l.storage()) {
            RelicDefinition def = Relics.get(v.instance().definition());
            if (filter == Filter.FAVORITES && !v.instance().favorite()) continue;
            if (filter == Filter.SAME_TYPE && (sel == null || !sel.instance().definition().equals(v.instance().definition()))) continue;
            if (filter == Filter.WORKING && (def == null || !def.design().implemented())) continue;
            if (rarityFilter >= 0 && (def == null || def.rarity().ordinal() != rarityFilter)) continue;
            list.add(v);
        }
        Comparator<RelicView> cmp = switch (sort) {
            case RARITY -> Comparator.<RelicView>comparingInt(v -> -rarity(v).ordinal()).thenComparing(RelicsView::name, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(v -> -v.quality());
            case QUALITY -> Comparator.comparingDouble(v -> -v.quality());
            case NAME -> Comparator.comparing(RelicsView::name, String.CASE_INSENSITIVE_ORDER).thenComparing(v -> -v.quality());
            case NEWEST -> Comparator.comparingLong(v -> -v.instance().acquired().gameTime());
        };
        list.sort(Comparator.<RelicView>comparingInt(v -> v.instance().favorite() ? 0 : 1).thenComparing(cmp));
        cacheSync = l;
        cacheKey = key;
        cache = List.copyOf(list);
        return cache;
    }

    /** Estado curto da principal habilidade de tecla/reacao: pronta, recarga em s, cargas, ligada. */
    private String status(RelicView v) {
        if (!v.known() || Relics.get(v.instance().definition()) == null) return tr("gui.respectcraft.holo.relics.inactive");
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

    /** 0..1 de prontidao (cargas, ou recarga), -1 = sem tempo para mostrar. */
    private static float readiness(RelicView v) {
        long now = clientTime();
        for (AbilityView a : v.abilities()) {
            if (!a.unlocked()) continue;
            if (a.maxCharges() > 0) return a.charges() / (float) a.maxCharges();
            if (a.cooldownUntil() > now) return 0.15F;
        }
        return -1F;
    }

    private static int firstFree(RelicNetworking.LoadoutSync l) {
        for (int i = 0; i < l.equipped().size(); i++) if (l.equipped().get(i).isEmpty()) return i;
        return -1;
    }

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

    private static String shortOrigin(String origin) {
        return origin.length() <= 10 ? origin : origin.substring(0, 5) + "…" + origin.substring(origin.length() - 4);
    }

    private static long clientTime() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc.level == null ? 0L : mc.level.getGameTime();
    }

    private static String seconds(long ticks) {
        return String.format(Locale.ROOT, "%.1fs", Math.max(0L, ticks) / 20.0);
    }

    /** Seletor "◀ valor ▶" compacto. */
    /**
     * Quebra por palavras em ate {@code max} linhas de {@code w} px: palavra maior que a linha e encurtada com reticencias
     * (nunca cortada no meio sem aviso), e o que sobra depois da ultima linha vira reticencias nela.
     */
    private static List<String> wordLines(HoloCanvas c, String text, int w, int max) {
        List<String> out = new ArrayList<>();
        String[] words = text.trim().split("\\s+");
        StringBuilder line = new StringBuilder();
        int i = 0;
        while (i < words.length && out.size() < max) {
            String candidate = line.isEmpty() ? words[i] : line + " " + words[i];
            if (c.font.width(candidate) <= w) {
                line = new StringBuilder(candidate);
                i++;
                continue;
            }
            if (line.isEmpty()) { // palavra sozinha maior que a linha
                out.add(Ui.fit(c.font, words[i], w));
                i++;
            } else {
                out.add(line.toString());
                line = new StringBuilder();
            }
        }
        if (!line.isEmpty() && out.size() < max) out.add(line.toString());
        if (i < words.length && !out.isEmpty()) {
            StringBuilder rest = new StringBuilder(out.remove(out.size() - 1));
            for (int k = i; k < words.length; k++) rest.append(' ').append(words[k]);
            out.add(Ui.fit(c.font, rest.toString(), w));
        }
        return out;
    }

    private void selector(HoloCanvas c, String key, float x, float y, float w, String value, java.util.function.IntConsumer step) {
        float bw = 12F;
        if (c.over(x, y, w, 12F) && !dragging) c.tooltip(List.of(
                Component.translatable("gui.respectcraft.holo." + key + ".title").withStyle(ChatFormatting.GOLD),
                Component.literal(value), Component.translatable("gui.respectcraft.holo.relics.selector_hint").withStyle(ChatFormatting.GRAY)));
        // botoes estreitos demais para o rotulo do HoloCanvas.button: a seta e desenhada por cima
        boolean hp = c.button(key + ".prev", "", x, y, bw, 12F, null, accent(), true, false, "", () -> step.accept(-1));
        boolean hn = c.button(key + ".next", "", x + w - bw, y, bw, 12F, null, accent(), true, false, "", () -> step.accept(1));
        c.textCentered("<", x + bw / 2F + 0.5F, y + 2F, hp ? HoloStyle.ICE : HoloStyle.AGED_GOLD, false);
        c.textCentered(">", x + w - bw / 2F + 0.5F, y + 2F, hn ? HoloStyle.ICE : HoloStyle.AGED_GOLD, false);
        c.textCentered(Ui.fit(c.font, value, (int) (w - 2F * bw - 4F)), x + w / 2F, y + 2F, c.text(), false);
        HoloZone z = c.zone(x + bw, y, w - 2F * bw, 12F);
        z.click = () -> step.accept(1);
        z.scroll = amount -> step.accept(amount > 0 ? -1 : 1);
    }
}
