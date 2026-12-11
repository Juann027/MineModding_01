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
import com.respectcraft.relic.RelicKind;
import com.respectcraft.relic.RelicProgressText;
import com.respectcraft.relic.RelicProgression;
import com.respectcraft.relic.RelicProgressionDef;
import com.respectcraft.relic.RelicSpecializationDef;
import com.respectcraft.relic.RelicUnlocks;
import com.respectcraft.relic.RelicVisualStage;
import com.respectcraft.relic.RelicXpSources;
import com.respectcraft.relic.RelicQuality;
import com.respectcraft.relic.RelicRarity;
import com.respectcraft.relic.RelicRules;
import com.respectcraft.relic.RelicSlotCategory;
import com.respectcraft.relic.RelicVisibility;
import com.respectcraft.relic.RelicStatDef;
import com.respectcraft.relic.RelicVisualDef;
import com.respectcraft.relic.Relics;
import com.respectcraft.skill.SkillDef;
import com.respectcraft.ui.arcane.AbilityCardState;
import com.respectcraft.ui.arcane.ArcaneCatalog;
import com.respectcraft.ui.arcane.ArcaneState;
import com.respectcraft.ui.arcane.ArcaneTheme;
import com.respectcraft.ui.arcane.RelicLayout;
import com.respectcraft.ui.arcane.RelicSearch;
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
import org.lwjgl.glfw.GLFW;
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
 * <p>Etapa 4.17.1 (Arcane UI): layout pelo {@link RelicLayout} (vitrine a esquerda no mundo, a direita na tela), sockets
 * do kit (primario = os tres encaixes do framework, secundario = prateleira das favoritas, colecao = cofre) com estados,
 * busca por texto ({@link RelicSearch}), vitrine com o painel/pedestal/plataforma do tema, cartoes de habilidade
 * ({@link AbilityCardState}) e barra de progresso do tema. Com o kit desligado tudo volta ao desenho procedural da 4.17.
 *
 * <p>Etapa 4.18.0: tres placas primarias grandes (I-III) e uma faixa gravada com cinco encaixes secundarios menores (i-v,
 * numerais minusculos: os grupos se distinguem por tamanho, forma e numeral, nunca so pela cor), olho de visibilidade por
 * grupo (fim de cada fileira), olho global e modo de conflito no cabecalho, olho por slot nas acoes. Arrastar de um
 * encaixe a outro move/troca (o servidor valida as duas categorias). Seletor de classificacao (elegibilidade e tipo de
 * material); material so de criacao e inspecionavel sem acoes de equipamento nem aba de habilidades. Sem deposito nem
 * retirada: o cofre e exclusivo.
 *
 * <p>Nada aqui conhece uma reliquia especifica: tudo vem da definicao (icone, modelo, vitrine, textos). So apresentacao:
 * le {@link RelicClientCache} e pede tudo por {@link RelicNetworking.ActionRequest} (id unico da copia); o servidor
 * decide.
 */
final class RelicsView extends HoloView {
    static final ResourceLocation ICON = SkillDef.iconTexture("relic");

    private enum Sort { RARITY, QUALITY, NAME, NEWEST }
    private enum Filter { ALL, FAVORITES, SAME_TYPE, WORKING }
    private enum Tab { OVERVIEW, STATS, ABILITIES, PROGRESS, ORIGIN }
    private enum Pane { VAULT, INSPECT }
    /** Etapa 4.18.0: filtro por elegibilidade de encaixe e por tipo de material. */
    private enum Classify {
        ALL, PRIMARY, SECONDARY, COMPLETE, FUNCTIONAL_MATERIAL, FRAGMENT, CRAFTING_MATERIAL, FUSION_CATALYST;

        boolean accepts(RelicDefinition def) {
            if (this == ALL) return true;
            if (def == null) return false;
            return switch (this) {
                case PRIMARY -> def.allows(RelicSlotCategory.PRIMARY);
                case SECONDARY -> def.allows(RelicSlotCategory.SECONDARY);
                default -> def.kind().name().equals(name());
            };
        }

        String label() {
            return switch (this) {
                case ALL -> tr("gui.respectcraft.holo.relics.classify.all");
                case PRIMARY, SECONDARY -> tr("gui.respectcraft.holo.relics.classify.fits", tr(RelicSlotCategory.valueOf(name()).translationKey()));
                default -> tr(RelicKind.valueOf(name()).translationKey());
            };
        }
    }

    private static final float CELL = 22F, CELL_GAP = 3F;

    private UUID selected;
    private UUID compareWith;
    private boolean comparing;
    private Sort sort = Sort.RARITY;
    private Filter filter = Filter.ALL;
    private int rarityFilter = -1;
    private Classify classify = Classify.ALL;
    private Tab tab = Tab.OVERVIEW;
    private Pane pane = Pane.VAULT;
    private float selectedAt = -1e9F, equipFlash[] = new float[RelicRules.EQUIP_SLOTS];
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

    // Etapa 4.17.1: busca (texto), prateleira e XP
    private String query = "";
    private boolean searchFocus;
    private float xpFlowAt = -1e9F;
    private UUID xpId;
    private long xpKey = Long.MIN_VALUE;
    private final List<RelicView> shelfCache = new ArrayList<>();

    // cache do cofre filtrado/ordenado
    private Object cacheSync;
    private String cacheKey = "";
    private List<RelicView> cache = List.of();

    RelicsView(HoloMenu menu) {
        super(menu, HoloCharacterScreen.Section.RELICS);
        java.util.Arrays.fill(equipFlash, -1e9F);
    }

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

    // ------------------------------------------------------------------------------------------------ busca (texto)

    @Override
    boolean typing() { return searchFocus; }

    @Override
    String typingText() { return query; }

    @Override
    void typingChar(char ch) {
        String next = RelicSearch.sanitize(query + ch);
        if (!next.equals(query)) {
            query = next;
            gridTarget = 0F;
        }
    }

    @Override
    void typingKey(int keyCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
            query = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0 ? "" : query.substring(0, query.length() - 1);
            gridTarget = 0F;
        } else if (keyCode == GLFW.GLFW_KEY_DELETE) {
            query = "";
            gridTarget = 0F;
        }
    }

    @Override
    void endTyping() { searchFocus = false; }

    /** Nao usado: {@link #draw} faz o layout fixo com rolagens proprias (cofre e abas). */
    @Override
    float body(HoloCanvas c, float w, float viewportHeight, float since) { return 0F; }

    private static void send(Action action, UUID id, int slot) {
        PacketDistributor.sendToServer(new RelicNetworking.ActionRequest(action, Optional.ofNullable(id), slot));
    }

    private static void send(Action action, UUID id, int slot, int arg) {
        PacketDistributor.sendToServer(new RelicNetworking.ActionRequest(action, Optional.ofNullable(id), slot, arg));
    }

    @Override
    float headerRight(HoloCanvas c, float w) {
        RelicNetworking.LoadoutSync l = RelicClientCache.loadout();
        int eq = 0;
        if (l != null) for (Optional<RelicView> v : l.equipped()) if (v.isPresent()) eq++;
        String s = tr("gui.respectcraft.holo.relics.count", eq, RelicRules.EQUIP_SLOTS, l == null ? 0 : l.storage().size(), l == null ? 0 : l.capacity());
        float pw = c.font.width(s) + 8F;
        c.pill(s, w - 10F - pw, 7F, eq > 0 ? accent() : HoloStyle.PLAQUE);
        float right = w - 14F - pw;
        if (l == null) return right;
        // Etapa 4.18.0: fila pendente (acervo cheio; nada e apagado), olho global e modo de conflito de ancora
        if (!l.pending().isEmpty()) {
            String ps = tr("gui.respectcraft.holo.relics.pending", l.pending().size());
            float qw = c.font.width(ps) + 8F;
            right -= qw;
            c.pill(ps, right, 7F, 0xFF6A3A2A);
            if (c.over(right, 6F, qw, 12F)) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.pending_hint", l.pending().size())));
            right -= 4F;
        }
        float bs = 20F, by = 3F;
        RelicVisibility.ConflictMode mode = RelicVisibility.ConflictMode.byOrdinal(l.conflict());
        right -= bs;
        ArcaneDraw.iconButton(c, "relics.conflict", "toggle", "\u21c4", right, by, bs, true, mode != RelicVisibility.ConflictMode.PER_RELIC,
                List.of(Component.translatable("gui.respectcraft.holo.relics.conflict").withStyle(ChatFormatting.GOLD),
                        Component.translatable(mode.translationKey()),
                        Component.translatable("gui.respectcraft.holo.relics.conflict_hint").withStyle(ChatFormatting.GRAY)),
                HoloStyle.SILVER, () -> send(Action.CONFLICT, null, -1, (mode.ordinal() + 1) % RelicVisibility.ConflictMode.values().length));
        right -= bs + 3F;
        boolean allHidden = (l.visibility() & RelicVisibility.HIDE_ALL) != 0;
        ArcaneDraw.iconButton(c, "relics.vis.all", "eye", allHidden ? "\u25cc" : "\u25c9", right, by, bs, true, allHidden,
                visibilityTip("gui.respectcraft.holo.relics.vis.all", !allHidden), HoloStyle.SILVER,
                () -> send(Action.VISIBILITY, null, -1, RelicVisibility.HIDE_ALL));
        if (allHidden) c.fill(right + 2F, by + bs / 2F, bs - 4F, 1F, Ui.alpha(HoloStyle.EMBER, 0.9F));
        return right - 4F;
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
        trackXp(sel, c.time);
        boolean wide = RelicLayout.wide(w);
        float x0 = 9F, right = w - 9F;
        if (wide) {
            // vitrine a esquerda no mundo (a placa flutua ao lado do jogador), a direita na tela (conceitos do kit)
            RelicLayout lay = RelicLayout.compute(x0, top, right - x0, bottom - top, c.menu.world, 6, sel != null);
            float[] sc = lay.showcase(), in = lay.info(), pr = lay.primary(), se = lay.secondary(), sh = lay.shelf(), tb = lay.toolbar(), va = lay.vault();
            c.stage(since, 1);
            showcase(c, l, sel, sc[0], sc[1], sc[2], sc[3]);
            info(c, l, sel, in[0], in[1], in[2], in[3], since);
            c.stage(since, 2);
            socketRow(c, l, pr[0], pr[1], pr[2], pr[3]);
            secondaryRow(c, l, se[0], se[1], se[2], se[3]);
            shelf(c, l, sh[0], sh[1], sh[2], sh[3], lay.shelfCount());
            c.stage(since, 3);
            toolbar(c, l, tb[0], tb[1], tb[2]);
            vault(c, l, va[0], va[1], va[2], va[3], since);
            // linha vertical gravada entre as colunas
            c.alpha = c.panel.contentAlpha;
            float dx = lay.dividerX();
            c.managed(() -> {
                for (float yy = top + 4F; yy < bottom - 4F; yy += 3F) c.fill(dx, yy, 1F, 1F, Ui.alpha(HoloStyle.BRONZE, 0.55F));
            });
        } else {
            c.stage(since, 1);
            float sh = socketRow(c, l, x0, top, right - x0, RelicLayout.PRIMARY_H);
            float y = top + sh + 4F;
            secondaryRow(c, l, x0, y, Math.min(right - x0, RelicLayout.SECONDARY_W), RelicLayout.SECONDARY_ROW_H);
            y += RelicLayout.SECONDARY_ROW_H + 4F;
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

    /** XP da copia escolhida mudou (sincronizacao do servidor): a barra do tema toca o fluxo de carga na ponta. */
    private void trackXp(RelicView sel, float now) {
        if (sel == null) {
            xpId = null;
            return;
        }
        long key = sel.level() * 1_000_000_007L + sel.instance().xp();
        if (sel.instance().instanceId().equals(xpId) && key != xpKey) xpFlowAt = now;
        xpId = sel.instance().instanceId();
        xpKey = key;
    }

    private static List<Component> visibilityTip(String key, boolean visible) {
        return List.of(Component.translatable(key).withStyle(ChatFormatting.GOLD),
                Component.translatable(visible ? "gui.respectcraft.holo.relics.vis.shown" : "gui.respectcraft.holo.relics.vis.hidden"),
                Component.translatable("gui.respectcraft.holo.relics.vis.hint").withStyle(ChatFormatting.GRAY));
    }

    /** Olho de um grupo (fim da fileira): esconde so o visual das primarias ou das secundarias. */
    private void groupEye(HoloCanvas c, RelicNetworking.LoadoutSync l, RelicSlotCategory cat, float x, float y) {
        int bit = RelicVisibility.categoryBit(cat);
        boolean hidden = (l.visibility() & bit) != 0;
        ArcaneDraw.iconButton(c, "relics.vis." + cat.id(), "eye", hidden ? "\u25cc" : "\u25c9", x, y, 20F, true, hidden,
                visibilityTip("gui.respectcraft.holo.relics.vis." + cat.id(), !hidden), HoloStyle.SILVER,
                () -> send(Action.VISIBILITY, null, -1, bit));
        if (hidden) c.fill(x + 3F, y + 10F, 14F, 1F, Ui.alpha(HoloStyle.EMBER, 0.9F));
    }

    /** A copia escolhida (do cofre) pode entrar nesta categoria? */
    private static boolean fits(RelicView candidate, RelicSlotCategory cat) {
        if (candidate == null) return true;
        RelicDefinition def = Relics.get(candidate.instance().definition());
        return def != null && def.allows(cat);
    }

    /** Tema arcano da secao quando o kit esta ligado (null = desenho procedural). */
    private ArcaneTheme kit() { return ArcaneDraw.on() ? arcane() : null; }

    // ------------------------------------------------------------------------------------------------ sockets

    /**
     * As tres placas primarias (I-III): icone, numeral, tecla, raridade, cargas/recarga, arte de vazio; alvo de clique e
     * de soltar. O olho do grupo fica no fim da fileira.
     */
    private float socketRow(HoloCanvas c, RelicNetworking.LoadoutSync l, float x, float y, float w, float h) {
        float gap = 5F, sw = (w - RelicLayout.GROUP_TOGGLE_W - 3F * gap) / RelicRules.PRIMARY_SLOTS;
        RelicView sel = find(l, selected);
        boolean selStored = sel != null && slotOf(l, sel.instance().instanceId()) < 0;
        groupEye(c, l, RelicSlotCategory.PRIMARY, x + w - 20F, y + 2F);
        if (c.over(x + w - 20F, y + 23F, 20F, 16F)) c.tooltip(List.of(Component.translatable(RelicSlotCategory.PRIMARY.translationKey()).withStyle(ChatFormatting.GOLD),
                Component.translatable("gui.respectcraft.holo.relics.group.primary_hint").withStyle(ChatFormatting.GRAY)));
        c.textCentered("I", x + w - 10F, y + h - 13F, Ui.alpha(HoloStyle.AGED_GOLD, 0.8F), false);
        for (int s = 0; s < RelicRules.PRIMARY_SLOTS; s++) {
            Optional<RelicView> v = s < l.equipped().size() ? l.equipped().get(s) : Optional.empty();
            float px = x + s * (sw + gap);
            sockets[s][0] = c.panelX(px);
            sockets[s][1] = c.panelY(y);
            sockets[s][2] = sw;
            sockets[s][3] = h;
            socket(c, l, s, v.orElse(null), !l.drawn(s), px, y, sw, h, selStored ? sel : null);
        }
        return h;
    }

    /**
     * Faixa secundaria (Etapa 4.18.0): cinco encaixes menores (i-v) numa faixa gravada de borda pontilhada — forma, tamanho
     * e numeral minusculo diferentes das placas primarias. Olho do grupo no fim.
     */
    private void secondaryRow(HoloCanvas c, RelicNetworking.LoadoutSync l, float x, float y, float w, float h) {
        RelicView sel = find(l, selected);
        boolean selStored = sel != null && slotOf(l, sel.instance().instanceId()) < 0;
        ArcaneTheme t = kit();
        int line = Ui.alpha(t != null ? t.palette().dim() : HoloStyle.BRONZE, 0.75F);
        c.fill(x, y, w, h, Ui.alpha(t != null ? t.palette().surface() : HoloStyle.WELL, 0.35F));
        c.managed(() -> {
            for (float xx = x + 1F; xx < x + w - 1F; xx += 3F) {
                c.fill(xx, y, 1F, 1F, line);
                c.fill(xx, y + h - 1F, 1F, 1F, line);
            }
            for (float yy = y + 2F; yy < y + h - 1F; yy += 3F) {
                c.fill(x, yy, 1F, 1F, line);
                c.fill(x + w - 1F, yy, 1F, 1F, line);
            }
        });
        float s = RelicLayout.SECONDARY_SIZE, gap = RelicLayout.SECONDARY_GAP;
        for (int i = 0; i < RelicRules.SECONDARY_SLOTS; i++) {
            int slot = RelicSlotCategory.SECONDARY.first + i;
            Optional<RelicView> v = slot < l.equipped().size() ? l.equipped().get(slot) : Optional.empty();
            float px = x + 4F + i * (s + gap), py = y + 2F;
            sockets[slot][0] = c.panelX(px);
            sockets[slot][1] = c.panelY(py);
            sockets[slot][2] = s;
            sockets[slot][3] = s;
            secondarySocket(c, l, slot, v.orElse(null), !l.drawn(slot), px, py, selStored ? sel : null);
            c.textCentered(RelicSlotCategory.label(slot), px + s / 2F, py + s + 1F, Ui.alpha(HoloStyle.AGED_GOLD, 0.8F), false);
        }
        float ex = x + w - RelicLayout.GROUP_TOGGLE_W + 1F;
        groupEye(c, l, RelicSlotCategory.SECONDARY, ex, y + 2F);
        c.textCentered("i", ex + 10F, y + h - 10F, Ui.alpha(HoloStyle.AGED_GOLD, 0.8F), false);
        if (c.over(ex, y + 20F, 18F, 12F)) c.tooltip(List.of(Component.translatable(RelicSlotCategory.SECONDARY.translationKey()).withStyle(ChatFormatting.GOLD),
                Component.translatable("gui.respectcraft.holo.relics.group.secondary_hint").withStyle(ChatFormatting.GRAY)));
    }

    private void secondarySocket(HoloCanvas c, RelicNetworking.LoadoutSync l, int slot, RelicView v, boolean hidden, float x, float y,
                                 RelicView candidate) {
        float s = RelicLayout.SECONDARY_SIZE;
        RelicDefinition def = v == null ? null : Relics.get(v.instance().definition());
        int tone = def == null ? HoloStyle.IRON : tone(def.rarity());
        boolean allowed = fits(candidate, RelicSlotCategory.SECONDARY);
        boolean isSel = v != null && v.instance().instanceId().equals(selected);
        boolean hot = c.over(x, y, s, s);
        boolean dropTarget = dragging && dragFromSlot != slot && c.panel.cursorX >= c.panelX(x) && c.panel.cursorX < c.panelX(x + s)
                && c.panel.cursorY >= c.panelY(y) && c.panel.cursorY < c.panelY(y + s);
        float k = c.hoverAnim("relics.socket" + slot, hot || dropTarget);
        float flash = HoloAnim.flash(c.time, equipFlash[slot], 0.8F);
        ArcaneTheme t = kit();
        float alpha = candidate != null && !allowed ? 0.4F : 1F;
        ArcaneState st = ArcaneState.of(allowed || candidate == null, v != null && def == null, false, isSel, hot || dropTarget, v != null, v == null);
        if (t == null || !ArcaneDraw.socket(c, ArcaneDraw.Tier.SECONDARY, st, x, y, alpha)) {
            c.fill(x, y, s, s, Ui.alpha(Ui.lerpColor(HoloStyle.WELL, tone, 0.08F + 0.12F * k), 0.9F * alpha));
            // contorno em losango nos cantos (forma propria das secundarias, sem depender da cor)
            c.frame(x, y, s, s, Ui.alpha(Ui.lerpColor(HoloStyle.BRONZE, tone, 0.4F + 0.5F * k), 0.95F * alpha));
            c.rhombus(x + s / 2F, y + s / 2F, 4F, 4F, 0, Ui.alpha(HoloStyle.IRON, v == null ? 0.7F : 0F));
            if (isSel) c.frame(x - 1F, y - 1F, s + 2F, s + 2F, HoloStyle.BRIGHT_GOLD);
        }
        if (flash > 0F) c.glow(x + s / 2F, y + s / 2F, 14F + 8F * (1F - flash), Ui.alpha(tone, 0.6F * flash));
        if (v != null) {
            icon(c, def, v, x + 4F, y + 4F - k, 16F, def == null ? 0.45F : 1F);
            if (isSel && t != null) ArcaneDraw.anim(c, t, t.sprites().select(), x + 4F, y + 4F, 16F, 0F, 0.8F, true);
            float frac = readiness(v);
            if (frac >= 0F) c.bar(x + 2F, y + s - 2F, s - 4F, 1F, frac, tone, 0, false);
            if (hidden) c.text("\u25cc", x + s - 7F, y - 1F, c.dim(), false);
        } else if (candidate != null && allowed) c.glow(x + s / 2F, y + s / 2F, 9F, Ui.alpha(HoloStyle.AGED_GOLD, 0.25F + 0.15F * HoloAnim.pulse(c.time, 1.4F, slot * 0.2F)));
        if (pendingReplace == slot) c.fill(x + 2F, y + s, s - 4F, 1F, Ui.alpha(HoloStyle.EMBER, 0.9F));
        HoloZone z = c.zone(x, y, s, s);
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
        if (hot && !dragging) c.tooltip(socketTip(slot, view, candidate, allowed));
    }

    /** Dica comum de um encaixe (primario ou secundario). */
    private List<Component> socketTip(int slot, RelicView view, RelicView candidate, boolean allowed) {
        RelicSlotCategory cat = RelicSlotCategory.of(slot);
        List<Component> tip = new ArrayList<>();
        tip.add(Component.translatable("gui.respectcraft.holo.relics.slot_named", Component.translatable(cat.translationKey()), RelicSlotCategory.label(slot))
                .withStyle(ChatFormatting.GOLD));
        if (pendingReplace == slot) tip.add(Component.translatable("gui.respectcraft.holo.relics.replace_confirm").withStyle(ChatFormatting.RED));
        if (view != null && candidate != null && !allowed) tip.add(Component.translatable("gui.respectcraft.holo.relics.socket_wrong_category",
                name(candidate), Component.translatable(cat.translationKey())).withStyle(ChatFormatting.RED));
        if (view != null) {
            tip.add(Component.literal(name(view)));
            tip.add(Component.literal(status(view)).withStyle(ChatFormatting.GRAY));
            int key = RelicClient.keyForSlot(slot);
            if (key >= 0) tip.add(Component.translatable("gui.respectcraft.holo.relics.key", RelicClient.keyBound(key)
                    ? RelicClient.keyName(key) : Component.translatable("gui.respectcraft.holo.relics.key_unbound")).withStyle(ChatFormatting.DARK_AQUA));
            if (!RelicClientCache.loadout().drawn(slot)) tip.add(Component.translatable("gui.respectcraft.holo.relics.vis.hidden").withStyle(ChatFormatting.DARK_GRAY));
            tip.add(Component.translatable("gui.respectcraft.holo.relics.socket_hint").withStyle(ChatFormatting.GRAY));
        } else if (candidate != null) {
            if (!allowed) tip.add(Component.translatable("gui.respectcraft.holo.relics.socket_wrong_category", name(candidate),
                    Component.translatable(cat.translationKey())).withStyle(ChatFormatting.RED));
            else tip.add(Component.translatable("gui.respectcraft.holo.relics.socket_place_hint", name(candidate)).withStyle(ChatFormatting.GRAY));
        } else tip.add(Component.translatable("gui.respectcraft.holo.relics.socket_empty_hint").withStyle(ChatFormatting.GRAY));
        return tip;
    }

    private void socket(HoloCanvas c, RelicNetworking.LoadoutSync l, int slot, RelicView v, boolean hidden, float x, float y, float w, float h,
                        RelicView candidate) {
        RelicDefinition def = v == null ? null : Relics.get(v.instance().definition());
        int tone = def == null ? HoloStyle.IRON : tone(def.rarity());
        boolean isSel = v != null && v.instance().instanceId().equals(selected);
        boolean hot = c.over(x, y, w, h);
        boolean allowed = fits(candidate, RelicSlotCategory.PRIMARY);
        boolean dropTarget = dragging && dragFromSlot != slot && c.panel.cursorX >= c.panelX(x) && c.panel.cursorX < c.panelX(x + w)
                && c.panel.cursorY >= c.panelY(y) && c.panel.cursorY < c.panelY(y + h);
        float k = c.hoverAnim("relics.socket" + slot, hot || dropTarget);
        float flash = HoloAnim.flash(c.time, equipFlash[slot], 0.8F);
        // placa gravada: lamina escura com bordas em bronze/ouro e um encaixe circular para a reliquia
        int edge = Ui.lerpColor(HoloStyle.BRONZE, tone, 0.35F + 0.45F * Math.max(k, isSel ? 1F : 0F));
        c.blade(x, y, w, h, 4F, Ui.alpha(Ui.lerpColor(HoloStyle.GLASS_TOP, tone, 0.06F + 0.1F * k), 0.92F),
                Ui.alpha(HoloStyle.WELL, 0.95F), Ui.alpha(edge, 0.95F));
        ArcaneTheme t = kit();
        float cx, cy = y + h / 2F, tx, tw;
        float ring = v == null ? 0F : HoloAnim.orbit(c.time, 14F, slot * 70F);
        String numeral = HoloStyle.roman(slot + 1);
        if (t != null) {
            // Etapa 4.17.1: encaixe primario do kit (32 px nativos) com estado; anel de runas mantido por tras
            float px = x + 5F, py = (float) Math.floor(cy - 16F);
            cx = px + 16F;
            tx = px + 36F;
            tw = w - (tx - x) - 3F;
            if (v != null) c.sprite(HoloStyle.RUNE_RING, cx, cy, 36F, ring, Ui.alpha(tone, 0.25F + 0.2F * k), true);
            ArcaneState st = ArcaneState.of(true, v != null && def == null, false, isSel, hot || dropTarget, v != null, v == null);
            ArcaneDraw.socket(c, ArcaneDraw.Tier.PRIMARY, st, px, py, 1F);
            if (flash > 0F) c.glow(cx, cy, 20F + 10F * (1F - flash), Ui.alpha(tone, 0.5F * flash));
            ArcaneDraw.anim(c, t, t.sprites().awaken(), px, py, 32F, equipFlash[slot], 1F, true);
            if (isSel) ArcaneDraw.anim(c, t, t.sprites().select(), px + 8F, py + 8F, 16F, 0F, 0.8F, true);
            c.textRight(numeral, x + w - 4F, y + 3F, Ui.alpha(t.palette().accent(), 0.9F), false);
        } else {
            cx = x + 15F;
            tx = x + 30F;
            tw = w - 30F - 4F;
            // encaixe: anel de runas girando devagar quando ocupado
            c.sprite(HoloStyle.RUNE_RING, cx, cy, 27F, ring, Ui.alpha(v == null ? HoloStyle.IRON : tone, v == null ? 0.35F : 0.6F + 0.3F * k), false);
            c.rhombus(cx, cy, 11F, 11F, Ui.alpha(HoloStyle.WELL, 0.95F), Ui.alpha(Ui.lerpColor(HoloStyle.BRONZE, tone, 0.5F), 0.9F));
            if (flash > 0F) c.glow(cx, cy, 20F + 10F * (1F - flash), Ui.alpha(tone, 0.7F * flash));
            // numeral do slot
            c.text(numeral, x + 3F, y + 3F, Ui.alpha(HoloStyle.AGED_GOLD, 0.9F), false);
        }
        float nameW = t != null ? tw - c.font.width(numeral) - 3F : tw;
        int keyIndex = RelicClient.keyForSlot(slot);
        String key = keyIndex < 0 ? "" : RelicClient.keyBound(keyIndex) ? RelicClient.keyName(keyIndex).getString() : "\u2014";
        String keyFit = Ui.fit(c.font, key, (int) (w * 0.3F));
        c.textRight(keyFit, x + w - 4F, y + h - 11F, c.dim(), false);
        if (v == null) {
            // arte de vazio: losango apagado (o encaixe vazio do kit ja e a arte) + convite
            if (t == null) c.rhombus(cx, cy, 4F, 6F, 0, Ui.alpha(HoloStyle.IRON, 0.8F));
            String label = candidate == null ? tr("gui.respectcraft.holo.relics.slot_empty")
                    : allowed ? tr("gui.respectcraft.holo.relics.socket_place") : tr("gui.respectcraft.holo.relics.socket_not_here");
            List<String> lines = wordLines(c, label, (int) nameW, 2);
            for (int i = 0; i < lines.size(); i++)
                c.text(lines.get(i), tx, y + 6F + 10F * i, candidate == null ? c.dim() : allowed ? HoloStyle.AGED_GOLD : HoloStyle.EMBER, false);
        } else {
            icon(c, def, v, cx - 8F, cy - 8F, 16F, 1F);
            String path = v.instance().definition().getPath();
            String name = def == null ? path.substring(path.lastIndexOf('/') + 1).replace('_', ' ') : Component.translatable(def.translationKey()).getString();
            // nome em ate duas linhas (a coluna e estreita: tres sockets lado a lado), estado abaixo
            float ny = y + 4F;
            for (String line : wordLines(c, name, (int) nameW, nameW < 14F ? 0 : nameW < 30F ? 1 : 2)) {
                c.text(line, tx, ny, tone, false);
                ny += 9F;
            }
            c.text(Ui.fit(c.font, status(v), (int) (tw - c.font.width(keyFit) - 3F)), tx, Math.max(ny + 1F, y + h - 20F), HoloStyle.SILVER, false);
            // recarga/cargas como barra fina
            float frac = readiness(v);
            if (frac >= 0F) c.bar(tx, y + h - 6F, tw - c.font.width(keyFit) - 4F, 2F, frac, tone, 0, false);
            if (hidden) c.text("\u25cc", x + w - 14F, y + 14F, c.dim(), false);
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
        if (hot && !dragging) c.tooltip(socketTip(slot, view, candidate, allowed));
    }

    private void socketClick(RelicNetworking.LoadoutSync l, int slot, RelicView occupant, RelicView candidate) {
        if (candidate != null && !fits(candidate, RelicSlotCategory.of(slot))) return; // a dica ja explica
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

    /**
     * Prateleira secundaria (Etapa 4.17.1): as copias marcadas como favoritas no cofre, em encaixes secundarios do kit, para
     * escolher/arrastar ate um socket. Nao e um tipo de equipamento (os encaixes sao os oito do framework); encaixes vazios
     * convidam a marcar favoritas. Etapa 4.18.0: divide a segunda fileira com os encaixes secundarios.
     */
    private void shelf(HoloCanvas c, RelicNetworking.LoadoutSync l, float x, float y, float w, float h, int count) {
        if (count <= 0 || h < RelicLayout.SECONDARY_SIZE) return;
        y -= (h - RelicLayout.SECONDARY_SIZE) / 2F - 2F; // alinhada aos encaixes secundarios (topo da fileira)
        ArcaneTheme t = kit();
        shelfCache.clear();
        for (RelicView v : filteredAll(l)) {
            if (shelfCache.size() >= count) break;
            if (v.instance().favorite()) shelfCache.add(v);
        }
        float s = RelicLayout.SECONDARY_SIZE, gap = RelicLayout.SECONDARY_GAP;
        float sy = y + (h - s) / 2F;
        // rotulo: estrela do kit (ou o glifo) + contagem
        if (t == null || !ArcaneDraw.icon(c, "star", x + 2F, sy + 4F, 16F, 0.9F)) c.text("\u2605", x + 6F, sy + 8F, HoloStyle.BRIGHT_GOLD, false);
        if (c.over(x, sy, 20F, s)) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.shelf").withStyle(ChatFormatting.GOLD),
                Component.translatable("gui.respectcraft.holo.relics.shelf_hint").withStyle(ChatFormatting.GRAY)));
        float sx0 = x + 22F;
        for (int i = 0; i < count; i++) {
            float px = sx0 + i * (s + gap);
            RelicView v = i < shelfCache.size() ? shelfCache.get(i) : null;
            if (v == null) {
                if (t == null || !ArcaneDraw.socket(c, ArcaneDraw.Tier.SECONDARY, ArcaneState.EMPTY, px, sy, 0.55F)) {
                    c.fill(px, sy, s, s, Ui.alpha(HoloStyle.WELL, 0.45F));
                    c.frame(px, sy, s, s, Ui.alpha(HoloStyle.IRON, 0.45F));
                }
                continue;
            }
            RelicDefinition def = Relics.get(v.instance().definition());
            UUID id = v.instance().instanceId();
            boolean isSel = id.equals(selected);
            boolean hot = c.over(px, sy, s, s) && !dragging;
            float k = c.hoverAnim("relics.shelf." + id, hot);
            int tone = def == null ? HoloStyle.GARNET : tone(def.rarity());
            ArcaneState st = ArcaneState.of(true, def == null, false, isSel, hot, false, false);
            if (t == null || !ArcaneDraw.socket(c, ArcaneDraw.Tier.SECONDARY, st, px, sy, 1F)) {
                c.fill(px, sy, s, s, Ui.alpha(Ui.lerpColor(HoloStyle.WELL, tone, 0.1F + 0.1F * k), 0.9F));
                c.frame(px, sy, s, s, Ui.alpha(Ui.lerpColor(HoloStyle.BRONZE, tone, 0.4F + 0.5F * k), 0.95F));
                if (isSel) c.frame(px - 1F, sy - 1F, s + 2F, s + 2F, HoloStyle.BRIGHT_GOLD);
            }
            icon(c, def, v, px + 4F, sy + 4F - k, 16F, def == null ? 0.45F : 1F);
            if (isSel && t != null) ArcaneDraw.anim(c, t, t.sprites().select(), px + 4F, sy + 4F, 16F, 0F, 0.8F, true);
            HoloZone z = c.zone(px, sy, s, s);
            z.drag = new HoloZone.Drag() {
                @Override public void press(float qx, float qy) { beginDrag(id, -1, qx, qy); }
                @Override public void move(float qx, float qy) { moveDrag(qx, qy); }
                @Override public void release(float qx, float qy, boolean click) {
                    if (click || !dragging) {
                        endDrag();
                        select(id);
                    } else dropAt(qx, qy);
                }
            };
            if (hot) c.tooltip(List.of(Component.literal(name(v)).withStyle(st2 -> st2.withColor(tone & 0xFFFFFF)),
                    Component.translatable("gui.respectcraft.holo.relics.cell_hint").withStyle(ChatFormatting.DARK_GRAY)));
        }
    }

    /**
     * Busca (campo + seletor de classificacao, Etapa 4.18.0: sem deposito da mao, o cofre e exclusivo) e os tres seletores;
     * devolve o y logo abaixo ({@link RelicLayout#TOOLBAR_H}).
     */
    private float toolbar(HoloCanvas c, RelicNetworking.LoadoutSync l, float x, float y, float w) {
        ArcaneTheme t = kit();
        float rowH = 20F, fw = (float) Math.floor(w * 0.58F);
        // campo de busca
        boolean hot = c.over(x, y, fw, rowH);
        float k = c.hoverAnim("relics.search", hot || searchFocus);
        // poco escuro com a moldura na cor do tema (a pele de botao do kit tem colchetes que brigariam com o texto)
        int rim = t != null ? Ui.lerpColor(t.palette().dim(), t.palette().accent(), searchFocus ? 1F : k) : Ui.lerpColor(HoloStyle.BRONZE, HoloStyle.AGED_GOLD, searchFocus ? 1F : k);
        c.fill(x, y, fw, rowH, Ui.alpha(t != null ? t.palette().surface() : HoloStyle.WELL, 0.8F));
        c.frame(x, y, fw, rowH, Ui.alpha(rim, 0.95F));
        if (searchFocus) c.fill(x + 1F, y + rowH - 2F, fw - 2F, 1F, Ui.alpha(rim, 0.6F));
        float ix = x + 3F;
        if (t != null && ArcaneDraw.icon(c, "search", ix, y + 2F, 16F, searchFocus ? 1F : 0.75F)) ix += 18F;
        else {
            c.text("\u2315", ix + 1F, y + 6F, c.dim(), false);
            ix += 10F;
        }
        boolean hasQuery = !query.isEmpty();
        float clearW = hasQuery ? 12F : 0F;
        float textW = x + fw - ix - 4F - clearW;
        if (hasQuery || searchFocus) {
            String shown = query;
            while (!shown.isEmpty() && c.font.width(shown + "_") > textW) shown = shown.substring(1); // mostra o fim
            boolean caret = searchFocus && (HoloConfig.reducedMotion() || ((int) (c.time * 2F) & 1) == 0);
            c.text(shown + (caret ? "_" : ""), ix, y + 6F, ArcaneDraw.text(c, t), false);
        } else {
            c.text(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.search"), (int) textW), ix, y + 6F, ArcaneDraw.dim(c, t), false);
        }
        HoloZone field = c.zone(x, y, fw - clearW, rowH);
        field.click = () -> {
            searchFocus = !searchFocus || menu.world;
            if (searchFocus) menu.beginTyping(this);
        };
        if (hasQuery) {
            float cx = x + fw - clearW - 2F;
            boolean ch = c.over(cx, y, clearW, rowH);
            c.textCentered("\u00d7", cx + clearW / 2F, y + 6F, ch ? HoloStyle.ICE : ArcaneDraw.muted(c, t), false);
            HoloZone clear = c.zone(cx, y, clearW, rowH);
            clear.click = () -> {
                query = "";
                gridTarget = 0F;
            };
        }
        if (hot) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.search").withStyle(ChatFormatting.GOLD),
                Component.translatable(menu.world ? "gui.respectcraft.holo.relics.search_hint_world" : "gui.respectcraft.holo.relics.search_hint")
                        .withStyle(ChatFormatting.GRAY)));
        // Etapa 4.18.0: classificacao (elegibilidade de encaixe e tipo de material), icone de filtro do kit a esquerda
        float fx = x + fw + 3F, fwid = w - fw - 3F;
        if (t != null && ArcaneDraw.icon(c, "filter", fx, y + 2F, 16F, classify == Classify.ALL ? 0.6F : 1F)) {
            fx += 17F;
            fwid -= 17F;
        }
        selector(c, "relics.classify", fx, y + 4F, fwid, classify.label(),
                dir -> {
                    classify = Classify.values()[Math.floorMod(classify.ordinal() + dir, Classify.values().length)];
                    gridTarget = 0F;
                });
        y += rowH + 3F;
        float gap = 4F, third = (w - 2F * gap) / 3F;
        selector(c, "relics.sort", x, y, third, tr("gui.respectcraft.holo.relics.sort." + sort.name().toLowerCase(Locale.ROOT)),
                dir -> sort = Sort.values()[Math.floorMod(sort.ordinal() + dir, Sort.values().length)]);
        selector(c, "relics.filter", x + third + gap, y, third, tr("gui.respectcraft.holo.relics.filter." + filter.name().toLowerCase(Locale.ROOT)),
                dir -> filter = Filter.values()[Math.floorMod(filter.ordinal() + dir, Filter.values().length)]);
        String rar = rarityFilter < 0 ? tr("gui.respectcraft.holo.relics.rarity_all")
                : Component.translatable(RelicRarity.values()[rarityFilter].translationKey()).getString();
        selector(c, "relics.rarity", x + 2F * (third + gap), y, third, rar,
                dir -> rarityFilter = Math.floorMod(rarityFilter + 1 + dir, RelicRarity.values().length + 1) - 1);
        return y + 13F;
    }

    private void vault(HoloCanvas c, RelicNetworking.LoadoutSync l, float x, float y, float w, float h, float since) {
        List<RelicView> list = filtered(l);
        int cols = Math.max(1, (int) ((w - 4F + CELL_GAP) / (CELL + CELL_GAP)));
        float gridW = cols * (CELL + CELL_GAP) - CELL_GAP;
        float gx = x + (w - gridW) / 2F;
        boolean showEmpty = filter == Filter.ALL && rarityFilter < 0 && query.isEmpty() && classify == Classify.ALL;
        int total = showEmpty ? Math.max(list.size(), l.capacity()) : list.size();
        int rows = (total + cols - 1) / cols;
        float contentH = rows * (CELL + CELL_GAP);
        gridMax = Math.max(0F, contentH - h);
        if (gridTarget > gridMax) gridTarget = gridMax;
        vaultRect[0] = c.panelX(x);
        vaultRect[1] = c.panelY(y);
        vaultRect[2] = w;
        vaultRect[3] = h;
        // poco do cofre (kit: material de fundo do tema, mais leve no mundo)
        ArcaneTheme t = kit();
        if (t != null && !t.sprites().inset().isEmpty())
            ArcaneDraw.tile(c, t.sprites().inset(), x + 1F, y + 1F, w - 2F, h - 2F, t.presentation(c.menu.world).surfaceAlpha() * 0.45F, 0);
        else c.fill(x, y, w, h, Ui.alpha(HoloStyle.WELL, 0.55F));
        c.frame(x, y, w, h, Ui.alpha(t != null ? t.palette().dim() : HoloStyle.BRONZE, 0.5F));
        boolean dropHere = dragging && dragFromSlot >= 0 && over(c, vaultRect);
        if (dropHere) c.frame(x - 1F, y - 1F, w + 2F, h + 2F, Ui.alpha(HoloStyle.AGED_GOLD, 0.9F));
        HoloZone back = c.zone(x, y, w, h);
        back.scroll = amount -> gridTarget = Math.max(0F, Math.min(gridMax, gridTarget - (float) amount * (CELL + CELL_GAP)));
        if (l.storage().isEmpty() && !showEmpty) {
            c.wrap(Component.translatable("gui.respectcraft.holo.relics.empty"), x + 6F, y + 6F, w - 12F, 4, c.dim());
            return;
        }
        if (list.isEmpty() && !showEmpty) {
            c.text(Ui.fit(c.font, tr(query.isEmpty() ? "gui.respectcraft.holo.relics.filtered_out" : "gui.respectcraft.holo.relics.no_match"),
                    (int) (w - 12F)), x + 6F, y + 6F, c.dim(), false);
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
        if (kit() != null && ArcaneDraw.socket(c, ArcaneDraw.Tier.COLLECTION, ArcaneState.EMPTY, x, y, 0.7F)) return;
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
        ArcaneTheme t = kit();
        if (t != null && ArcaneDraw.socket(c, ArcaneDraw.Tier.COLLECTION,
                ArcaneState.of(true, def == null, false, isSel, hot, false, false), x, y - lift, 1F)) {
            // Etapa 4.17.1: encaixe de colecao do kit; a raridade fica no canto e no brilho das raras
            c.fill(x + 2F, y - lift + 2F, 3F, 1F, tone);
            c.fill(x + 2F, y - lift + 2F, 1F, 3F, tone);
        } else {
        // celula: poco escuro, moldura gravada na cor da raridade (envelhecida), cantoneira de raridade
        c.fill(x, y - lift, CELL, CELL, Ui.alpha(Ui.lerpColor(HoloStyle.WELL, tone, 0.08F + 0.1F * k + 0.12F * s), 0.95F));
        c.frame(x, y - lift, CELL, CELL, Ui.alpha(Ui.lerpColor(HoloStyle.BRONZE, tone, 0.4F + 0.5F * Math.max(k, s)), 0.95F));
        c.fill(x + 1F, y - lift + 1F, 3F, 1F, tone);
        c.fill(x + 1F, y - lift + 1F, 1F, 3F, tone);
        if (s > 0.01F) c.frame(x - 1F, y - 1F - lift, CELL + 2F, CELL + 2F, Ui.alpha(HoloStyle.BRIGHT_GOLD, s));
        }
        RelicRarity rar = def == null ? RelicRarity.COMMON : def.rarity();
        if (rar.ordinal() >= RelicRarity.EPIC.ordinal()) {
            // raras: brilho que respira (o sprite em si nao reinicia nada)
            float p = HoloAnim.pulse(c.time, 2.6F, (id.getLeastSignificantBits() & 255) / 255F);
            c.glow(x + CELL / 2F, y + CELL / 2F - lift, 13F, Ui.alpha(tone, 0.12F + 0.12F * p));
        }
        if (isCmp) c.frame(x - 1F, y - 1F - lift, CELL + 2F, CELL + 2F, Ui.alpha(HoloStyle.ARCANE, 0.9F));
        icon(c, def, v, x + 3F, y + 3F - lift, 16F, def == null ? 0.45F : 1F);
        if (isSel && t != null) ArcaneDraw.anim(c, t, t.sprites().select(), x + 3F, y + 3F - lift, 16F, 0F, 0.75F, true);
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
        int target = -1;
        for (int s = 0; s < sockets.length; s++) {
            float[] r = sockets[s];
            if (r[2] > 0F && px >= r[0] && px < r[0] + r[2] && py >= r[1] && py < r[1] + r[3]) target = s;
        }
        if (from < 0) {
            if (target >= 0 && fits(find(RelicClientCache.loadout(), id), RelicSlotCategory.of(target))) {
                equipFlash[target] = menu.time();
                send(Action.EQUIP, id, target); // ocupado: o servidor troca com seguranca (o antigo volta ao cofre)
            }
        } else if (target >= 0) {
            // Etapa 4.18.0: encaixe -> encaixe = mover/trocar (o servidor valida as duas categorias e as regras)
            if (target != from) {
                equipFlash[target] = menu.time();
                send(Action.MOVE, null, target, from);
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
        ArcaneTheme t = kit();
        if (t == null || !ArcaneDraw.panel(c, t, x, y, w, h)) {
            c.fill(x, y, w, h, Ui.alpha(HoloStyle.WELL, 0.7F));
            c.frame(x, y, w, h, Ui.alpha(HoloStyle.BRONZE, 0.65F));
        }
        float cx = x + w / 2F, cy = y + h * 0.5F, r = Math.min(w, h) * 0.42F;
        // Etapa 4.17.1: circulo ritual do tema por tras (estatico) e particulas do tema nos cantos
        if (t != null && h >= 56F) ArcaneDraw.ritual(c, t, cx, cy, 0.32F);
        RelicDefinition def = v == null ? null : Relics.get(v.instance().definition());
        RelicVisualDef.Showcase sc = def == null ? RelicVisualDef.Showcase.DEFAULT : def.visual().showcase();
        RelicCosmeticDef.Look look = def == null ? null : RelicLooks.of(def, v.instance().cosmeticSeed(), v.quality(), v.visualStage());
        int tone = def == null ? HoloStyle.IRON : sc.accent() != 0 ? sc.accent() : Ui.lerpColor(look.gem() | 0xFF000000, HoloStyle.AGED_GOLD, 0.45F);
        float enter = def == null ? 1F : HoloAnim.enter(c.time, selectedAt, 0.45F);
        c.sprite(HoloStyle.RUNE_RING, cx, cy, r * 2.1F, HoloAnim.orbit(c.time, -6F, 0F), Ui.alpha(tone, 0.22F + 0.2F * enter), true);
        c.sprite(HoloStyle.RUNE_RING, cx, cy, r * 1.45F, HoloAnim.orbit(c.time, 9F, 40F), Ui.alpha(HoloStyle.BRONZE, 0.35F), true);
        c.glow(cx, cy, r * 1.1F, Ui.alpha(tone, 0.18F + 0.1F * HoloAnim.pulse(c.time, 3.2F, 0F)));
        if (t != null && w >= 60F && h >= 48F) {
            ArcaneDraw.anim(c, t, t.sprites().ambient(), x + 6F, y + 6F, 16F, 0F, 0.45F * ArcaneDraw.decor(), true);
            ArcaneDraw.anim(c, t, t.sprites().ambient(), x + w - 22F, y + h - 22F, 16F, -0.9F, 0.45F * ArcaneDraw.decor(), true);
        }
        float plinth = 0F;
        if (sc.pedestal() && t != null && h >= 56F) plinth = ArcaneDraw.pedestal(c, t, cx, y + h - Math.max(16F, h * 0.2F), w - 12F, h * 0.42F);
        if (sc.pedestal() && plinth <= 0F) {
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
            // reserva 2D: encaixe ilustrado do kit atras do sprite (so onde a apresentacao permite a arte grande)
            if (t != null && t.presentation(c.menu.world).illustrated() && Math.min(w, h) >= 72F)
                ArcaneDraw.anchored(c, "sockets/illustrated_primary", cx, cy, 1F, 0.85F * enter, false, false);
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
        RelicCosmeticDef.Look look = RelicLooks.of(def, v.instance().cosmeticSeed(), v.quality(), v.visualStage());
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
        // Etapa 4.18.0: tipo de material (quando nao e reliquia completa) e o encaixe onde esta
        if (def.kind() != RelicKind.COMPLETE) px += c.pill(tr(def.kind().translationKey()), px, y, 0xFF3A4048) + 3F;
        if (slot >= 0) c.pill(tr("gui.respectcraft.holo.relics.in_slot_named", tr(RelicSlotCategory.of(slot).translationKey()),
                RelicSlotCategory.label(slot)), px, y, accent());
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
        if (!def.abilities().isEmpty() && def.kind().mayHaveAbilities()) {
            RelicAbilityDef a = def.abilities().get(0);
            String kind = tr("gui.respectcraft.holo.relics.activation." + a.activation().name().toLowerCase(Locale.ROOT));
            c.text(Ui.fit(c.font, Component.translatable(def.abilityKey(a.id())).getString() + " · " + kind, (int) w), x, y,
                    HoloStyle.AGED_GOLD, false);
            y += 11F;
        }
        // acoes (kit: botoes de acao e de icone com estados; sem o kit, os botoes procedurais da 4.17)
        UUID id = r.instanceId();
        ArcaneTheme th = kit();
        if (th != null) {
            // botoes de acao na altura nativa do kit (16: os colchetes nao esticam), de icone em 20
            float bh = 20F, aw = (w - 2F * bh - 9F) / 2F, ah = 16F, ay = y + 2F;
            if (slot >= 0) ArcaneDraw.actionButton(c, "relics.d.unequip", "action", tr("gui.respectcraft.holo.relics.unequip"), "unequip",
                    x, ay, aw, ah, true, false, HoloStyle.GARNET, () -> send(Action.UNEQUIP, null, slot));
            else if (def.equippable()) {
                ArcaneDraw.actionButton(c, "relics.d.equip", "action", equipLabel(def), "equip", x, ay, aw, ah,
                        firstFree(l, def) >= 0, false, HoloStyle.VERDIGRIS, () -> equipPreferred(l, def, id));
                if (c.over(x, ay, aw, ah)) c.tooltip(equipTip(def));
            }
            else craftingOnly(c, def, x, ay, aw, ah);
            ArcaneDraw.iconButton(c, "relics.d.fav", "star", r.favorite() ? "\u2605" : "\u2606", x + aw + 3F, y, bh, true, r.favorite(),
                    List.of(Component.translatable("gui.respectcraft.holo.relics.favorite")), HoloStyle.GOLD, () -> send(Action.FAVORITE, id, -1));
            ArcaneDraw.iconButton(c, "relics.d.lock", "lock", r.protectedFlag() ? "\u25c6" : "\u25c7", x + aw + bh + 6F, y, bh, true,
                    r.protectedFlag(), List.of(Component.translatable("gui.respectcraft.holo.relics.protect")), HoloStyle.SILVER,
                    () -> send(Action.PROTECT, id, -1));
            secondAction(c, l, def, id, slot, x + aw + 2F * bh + 9F, ay, aw, ah, true);
            y += bh + 4F;
        } else {
            float bw = (w - 6F) / 3F;
            if (slot >= 0) c.button("relics.d.unequip", tr("gui.respectcraft.holo.relics.unequip"), x, y, bw, 13F, null, HoloStyle.GARNET, true, false, "",
                    () -> send(Action.UNEQUIP, null, slot));
            else if (def.equippable()) c.button("relics.d.equip", equipLabel(def), x, y, bw, 13F, null, HoloStyle.VERDIGRIS,
                    firstFree(l, def) >= 0, false, "", () -> equipPreferred(l, def, id));
            else craftingOnly(c, def, x, y, bw, 13F);
            c.button("relics.d.fav", r.favorite() ? "\u2605" : "\u2606", x + bw + 3F, y, bw * 0.5F - 1.5F, 13F, null, HoloStyle.GOLD, true, r.favorite(), "",
                    () -> send(Action.FAVORITE, id, -1));
            c.button("relics.d.lock", r.protectedFlag() ? "\u25c6" : "\u25c7", x + bw * 1.5F + 4.5F, y, bw * 0.5F - 1.5F, 13F, null, HoloStyle.SILVER, true,
                    r.protectedFlag(), "", () -> send(Action.PROTECT, id, -1));
            if (c.over(x + bw + 3F, y, bw * 0.5F, 13F)) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.favorite")));
            if (c.over(x + bw * 1.5F + 4.5F, y, bw * 0.5F, 13F)) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.protect")));
            secondAction(c, l, def, id, slot, x + 2F * (bw + 3F), y, bw, 13F, false);
            y += 17F;
        }
        // ---- secundario: abas
        // larguras pelo rotulo (o rotulo e desenhado aqui, centrado: o HoloCanvas.button reserva a quina inclinada e
        // cortaria "Growth"); a aba ativa ganha espaco para o losango; a sobra e repartida
        // Etapa 4.18.0: sem aba de habilidades para material so de criacao (nada a ativar nem a mostrar)
        Tab[] tabs = def.kind().mayHaveAbilities() ? Tab.values()
                : java.util.Arrays.stream(Tab.values()).filter(tt -> tt != Tab.ABILITIES).toArray(Tab[]::new);
        if (tab == Tab.ABILITIES && !def.kind().mayHaveAbilities()) tab = Tab.OVERVIEW;
        boolean kitTabs = th != null && ArcaneDraw.sprite("buttons/action_normal").isPresent();
        String[] labels = new String[tabs.length];
        float[] need = new float[tabs.length];
        float sum = 0F, avail = w - (tabs.length - 1) * 2F;
        for (int i = 0; i < tabs.length; i++) {
            labels[i] = tr("gui.respectcraft.holo.relics.tab." + tabs[i].name().toLowerCase(Locale.ROOT));
            need[i] = c.font.width(labels[i]) + (kitTabs ? 8F : tab == tabs[i] ? 16F : 8F);
            sum += need[i];
        }
        float spare = (avail - sum) / tabs.length;
        float tx = x;
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            float tw = Math.max(12F, need[i] + spare);
            boolean hot;
            if (kitTabs) {
                // aba do kit: textura por estado; o rotulo e desenhado abaixo (mesmo encurtamento)
                HoloZone tz = c.zone(tx, y, tw, 16F);
                tz.click = () -> {
                    tab = t;
                    infoTarget = infoScroll = 0F;
                };
                hot = c.over(tx, y, tw, 16F);
                c.hoverAnim("relics.tab." + t.name(), hot);
                // aba leve nas cores do tema: as peles de botao do kit reservam 13 px de colchetes por lado e cinco abas
                // numa coluna de ~200 nao teriam onde escrever o rotulo
                float hk = c.hoverAnim("relics.tab.k." + t.name(), hot);
                int rim = Ui.lerpColor(th.palette().dim(), th.palette().accent(), tab == t ? 1F : 0.4F * hk);
                c.fill(tx, y, tw, 16F, Ui.alpha(tab == t ? th.palette().accentSoft() : th.palette().surface(), tab == t ? 0.55F : 0.45F + 0.2F * hk));
                c.frame(tx, y, tw, 16F, Ui.alpha(rim, tab == t ? 1F : 0.7F));
                if (tab == t) c.fill(tx + 2F, y + 14F, tw - 4F, 1F, Ui.alpha(th.palette().glow(), 0.8F));
            } else hot = c.button("relics.tab." + t.name(), "", tx, y, tw, 12F, null, accent(), true, tab == t, "", () -> {
                tab = t;
                infoTarget = infoScroll = 0F;
            });
            float inset = kitTabs ? 4F : tab == t ? 12F : 4F;
            String shown = Ui.fit(c.font, labels[i], (int) (tw - inset));
            float textW = c.font.width(shown);
            if (kitTabs) c.text(shown, tx + (tw - textW) / 2F, y + 4F, tab == t ? HoloStyle.ICE : hot ? c.text() : c.muted(), false);
            else c.text(shown, tx + (tw - (tab == t ? 8F : 0F) - textW) / 2F + 1F, y + 2F,
                    tab == t ? HoloStyle.ICE : hot ? c.text() : c.muted(), false);
            if (hot && !shown.equals(labels[i])) c.tooltip(List.of(Component.literal(labels[i])));
            tx += tw + 2F;
        }
        y += kitTabs ? 19F : 15F;
        // area rolavel da aba (rolagem propria)
        tabArea(c, l, v, def, x, y, w, limit - y);
    }

    /** "Equip" (com a categoria quando so uma e permitida): primeiro livre na ordem de preferencia da definicao. */
    private static String equipLabel(RelicDefinition def) { return tr("gui.respectcraft.holo.relics.equip"); }

    /** Dica do Equip: categorias aceitas, na ordem de preferencia. */
    private static List<Component> equipTip(RelicDefinition def) {
        return List.of(Component.translatable("gui.respectcraft.holo.relics.equip_tip",
                String.join(" · ", def.slots().stream().map(cat -> tr(cat.translationKey())).toList())).withStyle(ChatFormatting.GRAY));
    }

    private void equipPreferred(RelicNetworking.LoadoutSync l, RelicDefinition def, UUID id) {
        int target = firstFree(l, def);
        if (target < 0) return;
        equipFlash[target] = menu.time();
        send(Action.EQUIP, id, -1); // o servidor escolhe (pula a categoria que esta no limite de copias)
    }

    /** Material so de criacao: no lugar do Equip, um aviso inerte (inspecionavel, nunca equipavel). */
    private void craftingOnly(HoloCanvas c, RelicDefinition def, float x, float y, float w, float h) {
        c.fill(x, y, w, h, Ui.alpha(HoloStyle.WELL, 0.6F));
        c.frame(x, y, w, h, Ui.alpha(HoloStyle.IRON, 0.7F));
        c.textCentered(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.not_equippable"), (int) w - 6), x + w / 2F, y + (h - 8F) / 2F, c.dim(), false);
        if (c.over(x, y, w, h)) c.tooltip(List.of(Component.translatable(def.kind().translationKey()).withStyle(ChatFormatting.GOLD),
                Component.translatable("gui.respectcraft.holo.relics.not_equippable_hint." + def.kind().id()).withStyle(ChatFormatting.GRAY)));
    }

    /**
     * Segunda acao (Etapa 4.18.0, no lugar do antigo "Take out"): equipada = mostrar/esconder o visual deste slot; guardada
     * e aceita nas duas categorias = equipar na outra categoria; senao, inerte.
     */
    private void secondAction(HoloCanvas c, RelicNetworking.LoadoutSync l, RelicDefinition def, UUID id, int slot, float x, float y, float w,
                              float h, boolean kitButtons) {
        String label;
        String icon;
        boolean enabled;
        Runnable action;
        if (slot >= 0) {
            boolean hidden = (l.hiddenMask() & (1 << slot)) != 0;
            label = tr(hidden ? "gui.respectcraft.holo.relics.show_visual" : "gui.respectcraft.holo.relics.hide_visual");
            icon = "eye";
            enabled = true;
            action = () -> send(Action.TOGGLE_VISUAL, null, slot);
            if (c.over(x, y, w, h)) c.tooltip(visibilityTip("gui.respectcraft.holo.relics.vis.slot", !hidden));
        } else if (def.slots().size() > 1) {
            RelicSlotCategory other = def.slots().get(1);
            label = tr(other.translationKey());
            icon = "equip";
            int target = firstFree(l, other);
            if (c.over(x, y, w, h)) c.tooltip(List.of(Component.translatable("gui.respectcraft.holo.relics.equip_to", tr(other.translationKey()))));
            enabled = target >= 0;
            action = () -> {
                equipFlash[target] = menu.time();
                send(Action.EQUIP, id, target);
            };
        } else {
            return;
        }
        if (kitButtons) ArcaneDraw.actionButton(c, "relics.d.second", "action", label, icon, x, y, w, h, enabled, false, accent(), action);
        else c.button("relics.d.second", label, x, y, w, h, null, accent(), enabled, false, "", action);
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
        // Etapa 4.18.0: classificacao (tipo de material e encaixes permitidos) e o ponto de extensao de criacao/fusao
        c.caption(tr("gui.respectcraft.holo.relics.classification"), x, y, c.dim());
        y += 11F;
        String slots = def.slots().isEmpty() ? tr("relic.respectcraft.slot.none")
                : String.join(" · ", def.slots().stream().map(cat -> tr(cat.translationKey())).toList());
        c.text(Ui.fit(c.font, tr(def.kind().translationKey()) + " — " + slots, (int) (w - 4F)), x, y, c.text(), false);
        y += 11F;
        if (!def.material().tags().isEmpty() || def.material().set().isPresent()) {
            String mat = String.join(", ", def.material().tags()) + def.material().set().map(st -> (def.material().tags().isEmpty() ? "" : " · ")
                    + tr("gui.respectcraft.holo.relics.material_set", st)).orElse("");
            c.text(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.material_tags", mat), (int) (w - 4F)), x, y, c.muted(), false);
            y += 11F;
        }
        y += 3F;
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
        ArcaneTheme t = kit();
        for (RelicAbilityDef a : def.abilities())
            y = t != null && ArcaneDraw.sprite(t.sprites().card()).isPresent() && w >= 120F ? abilityCard(c, t, def, a, v, x, y, w - 4F)
                    : abilityRow(c, def, a, v, x, y, w - 4F);
        return y;
    }

    /**
     * Cartao de habilidade do tema (Etapa 4.17.1): moldura 40x54 do kit com o icone da habilidade (o {@code icon} da
     * definicao ou o do kit pelo tipo de ativacao), o nivel de desbloqueio no ancora de rank, fase pelo
     * {@link AbilityCardState} (bloqueada, adormecida, recarga, ligada, pronta) e o texto ao lado. Tudo vem do que o
     * servidor sincronizou: sem estado sincronizado nao ha recarga nem cargas inventadas.
     */
    private float abilityCard(HoloCanvas c, ArcaneTheme t, RelicDefinition def, RelicAbilityDef a, RelicView v, float x, float y, float w) {
        AbilityView av = v.ability(a.id());
        long now = clientTime();
        AbilityCardState st = AbilityCardState.of(av != null, av == null || av.unlocked(), av == null || av.conditionsMet(),
                av == null ? 0L : av.cooldownUntil(), now, av == null ? 0 : av.charges(), av == null ? 0 : av.maxCharges(),
                av != null && av.toggled());
        boolean locked = st.phase() == AbilityCardState.Phase.LOCKED;
        float cardA = locked ? 0.55F : st.phase() == AbilityCardState.Phase.DORMANT ? 0.75F : 1F;
        float top = y;
        if (st.glows() && t.motion().glow() > 0F)
            c.glow(x + 20F, y + 26F, 22F, Ui.alpha(t.palette().glow(), 0.18F * t.motion().glow() * (0.7F + 0.3F * HoloAnim.pulse(c.time, 3F, 0F))));
        ArcaneCatalog.Sprite card = ArcaneDraw.card(c, t, x, y, cardA);
        float ix = x + (card.iconAnchor() != null ? card.iconAnchor()[0] : 20) - 8F;
        float iy = y + (card.iconAnchor() != null ? card.iconAnchor()[1] : 26) - 8F;
        if (a.icon().isPresent()) ArcaneDraw.texture16(c, a.icon().get(), ix, iy, 16F, cardA);
        else ArcaneDraw.icon(c, kitIcon(a.activation()), ix, iy, 16F, cardA);
        if (locked) ArcaneDraw.icon(c, "lock", ix, iy, 16F, 0.9F);
        if (st.phase() == AbilityCardState.Phase.COOLDOWN) {
            c.fill(ix, iy, 16F, 16F, Ui.alpha(0xFF000000, 0.55F));
            c.textCentered(Ui.fit(c.font, seconds(st.cooldownTicks()), 38), x + 20F, iy + 4F, HoloStyle.ICE, false);
        }
        int minLevel = RelicUnlocks.minLevel(a);
        if (minLevel > 1) {
            float rx = x + (card.rankAnchor() != null ? card.rankAnchor()[0] : 20), ry = y + (card.rankAnchor() != null ? card.rankAnchor()[1] : 48);
            c.textCentered(HoloStyle.roman(minLevel), rx, ry - 4F, Ui.alpha(t.palette().text(), cardA), false);
        }
        // texto ao lado do cartao
        float tx = x + 44F, tw = w - 44F;
        String name = Component.translatable(def.abilityKey(a.id())).getString();
        String kind = tr("gui.respectcraft.holo.relics.activation." + a.activation().name().toLowerCase(Locale.ROOT));
        float kw = c.font.width(kind) + 8F;
        c.text(Ui.fit(c.font, name, (int) (tw - kw - 4F)), tx, y + 1F, locked ? c.dim() : t.palette().text(), false);
        c.pillRight(kind, x + w, y - 1F, locked ? 0xFF2A2A2E : HoloStyle.PLAQUE);
        y += 12F;
        y += c.wrap(Component.translatable(def.abilityKey(a.id()) + ".desc"), tx, y, tw, 4, t.palette().muted()) + 1F;
        List<String> state = new ArrayList<>();
        switch (st.phase()) {
            case LOCKED -> state.add(lockText(def, a, av));
            case DORMANT -> state.add(tr("gui.respectcraft.holo.relics.conditions_off"));
            case COOLDOWN -> state.add(tr("gui.respectcraft.holo.relics.cooldown", seconds(st.cooldownTicks())));
            case ACTIVE -> state.add(tr("gui.respectcraft.holo.relics.toggled_on"));
            case READY -> state.add(tr("gui.respectcraft.holo.relics.ready"));
            case UNKNOWN -> {}
        }
        if (av != null && av.unlocked() && !a.modes().isEmpty()) {
            String mode = a.modes().get(Math.floorMod(av.mode(), a.modes().size()));
            state.add(tr("gui.respectcraft.holo.relics.mode", Component.translatable(def.abilityKey(a.id()) + ".mode." + mode).getString()));
        }
        if (!state.isEmpty()) {
            c.text(Ui.fit(c.font, String.join(" \u00b7 ", state), (int) tw), tx, y, st.glows() ? t.palette().accent() : c.dim(), false);
            y += 10F;
        }
        if (st.maxCharges() > 0 && st.fill() >= 0F) {
            c.text(tr("gui.respectcraft.holo.relics.charges", st.charges(), st.maxCharges()), tx, y, t.palette().muted(), false);
            y += 9F;
            c.bar(tx, y, tw, 2F, st.fill(), t.palette().accent(), st.maxCharges() <= 12 ? st.maxCharges() : 0, false);
            y += 5F;
        }
        return Math.max(y, top + 54F) + 4F;
    }

    /** Por que a habilidade esta trancada, nas palavras dos requisitos da definicao (mesmo texto da recusa da tecla). */
    private static String lockText(RelicDefinition def, RelicAbilityDef a, AbilityView av) {
        String why = av == null ? "" : Component.translatable(av.lockStatus().translationKey()).getString();
        String req = RelicProgressText.requirements(def, a).getString();
        return why.isEmpty() ? req : why + ": " + req;
    }

    private static String kitIcon(RelicAbilityDef.Activation act) {
        return switch (act) {
            case ACTIVE -> "bolt";
            case TOGGLE -> "toggle";
            case PASSIVE -> "passive";
            case REACTIVE -> "trigger";
        };
    }

    /** Caminho armado pelo primeiro clique (escolha de especializacao pede segundo clique: e permanente nesta etapa). */
    private int specArmed = -1;
    private float specArmedAt;

    /**
     * Aba Progress (Etapa 4.18.1): nivel e patente, XP dentro do nivel, proxima patente, portao que segura a barra,
     * indicadores de maestria, fontes de XP com as regras, especializacao (escolha com segundo clique), desbloqueios
     * futuros, estagio visual e a previsao do proximo nivel. Tudo vem do servidor ({@link RelicView}); a definicao so da
     * textos e limiares.
     */
    private float progress(HoloCanvas c, RelicDefinition def, RelicView v, float x, float y, float w) {
        if (def.progression().isEmpty()) {
            c.wrap(Component.translatable("gui.respectcraft.holo.relics.no_progression"), x, y, w - 4F, 3, c.dim());
            return y + 20F;
        }
        RelicProgressionDef prog = def.progression().get();
        float iw = w - 4F;
        String rank = RelicProgression.rank(prog, v.level()).map(rk -> RelicProgressText.rank(rk).getString()).orElse("");
        String lv = tr("gui.respectcraft.holo.relics.level", v.level(), prog.maxLevel()) + (rank.isEmpty() ? "" : " · " + rank);
        c.text(Ui.fit(c.font, lv, (int) iw), x, y, HoloStyle.BRIGHT_GOLD, false);
        y += 11F;
        boolean max = v.level() >= prog.maxLevel();
        int into = Math.max(0, v.instance().xp() - v.levelXp()), span = Math.max(1, v.nextLevelXp() - v.levelXp());
        float frac = max ? 1F : Math.min(1F, into / (float) span);
        ArcaneTheme t = kit();
        if (ArcaneDraw.progress(c, t, x, y, iw, frac, c.time - xpFlowAt < 1.5F ? xpFlowAt : -1F)) y += ArcaneDraw.progressHeight(t) + 3F;
        else {
            c.bar(x, y, iw, 4F, frac, HoloStyle.AGED_GOLD, prog.maxLevel() <= 12 ? prog.maxLevel() : 0, false);
            y += 8F;
        }
        c.text(Ui.fit(c.font, max ? tr("gui.respectcraft.holo.relics.max_level")
                : tr("gui.respectcraft.holo.relics.xp_progress", into, span, v.instance().xp()), (int) iw), x, y, c.dim(), false);
        y += 11F;
        var next = RelicProgression.nextRank(prog, v.level());
        if (next.isPresent()) {
            c.text(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.next_rank", RelicProgressText.rank(next.get()).getString(), next.get().level()), (int) iw),
                    x, y, c.muted(), false);
            y += 10F;
        }
        if (v.gateLevel() > 0) {
            y += c.wrap(Component.translatable("gui.respectcraft.holo.relics.gate", v.gateLevel()), x, y, iw, 3, HoloStyle.EMBER) + 2F;
        }
        // indicadores de maestria: uma marca por patente, cheia quando alcancada
        if (!prog.ranks().isEmpty()) {
            y += 2F;
            c.caption(tr("gui.respectcraft.holo.relics.mastery"), x, y, c.dim());
            y += 11F;
            float px = x;
            for (RelicProgressionDef.Rank r : prog.ranks()) {
                boolean reached = v.level() >= r.level();
                String label = (reached ? "\u25c6 " : "\u25c7 ") + RelicProgressText.rank(r).getString();
                float lw = c.font.width(label) + 6F;
                if (px + lw > x + iw && px > x) {
                    px = x;
                    y += 10F;
                }
                c.text(label, px, y, reached ? HoloStyle.BRIGHT_GOLD : c.dim(), false);
                if (c.over(px, y - 1F, lw, 10F)) c.tooltip(List.of(RelicProgressText.rank(r),
                        Component.translatable("gui.respectcraft.holo.relics.rank_at", r.level())));
                px += lw;
            }
            y += 12F;
        }
        // especializacao
        RelicSpecializationDef spec = prog.specializations().orElse(null);
        if (spec != null) y = specializations(c, def, prog, spec, v, x, y, iw);
        // fontes de XP (so as declaradas por esta definicao) com as regras
        c.caption(tr("gui.respectcraft.holo.relics.xp_sources"), x, y, c.dim());
        y += 11F;
        for (var e : prog.sources().entrySet()) {
            var src = e.getValue();
            String rule = tr("gui.respectcraft.holo.relics.xp_rule", trimNum(src.perUnit() * prog.xpMultiplier()),
                    tr("gui.respectcraft.holo.relics.unit." + RelicXpSources.info(e.getKey()).unit()), src.capPerMinute());
            c.text(Ui.fit(c.font, "\u25c7 " + RelicProgressText.source(e.getKey()).getString(), (int) (iw * 0.5F)), x, y, c.muted(), false);
            c.textRight(Ui.fit(c.font, rule, (int) (iw * 0.5F)), x + iw, y, c.dim(), false);
            if (c.over(x, y - 1F, iw, 10F)) c.tooltip(sourceTip(e.getKey(), src));
            y += 10F;
        }
        y += 3F;
        // desbloqueios futuros (habilidades ainda trancadas, pelo nivel minimo)
        List<RelicAbilityDef> future = new ArrayList<>();
        for (RelicAbilityDef a : def.abilities()) {
            AbilityView av = v.ability(a.id());
            if (av != null && !av.unlocked()) future.add(a);
        }
        if (!future.isEmpty()) {
            c.caption(tr("gui.respectcraft.holo.relics.unlocks"), x, y, c.dim());
            y += 11F;
            for (RelicAbilityDef a : future) {
                String line = RelicProgressText.ability(def, a.id()).getString() + " — " + RelicProgressText.requirements(def, a).getString();
                y += c.wrap(Component.literal(line), x, y, iw, 2, c.muted()) + 1F;
            }
            y += 2F;
        }
        // estagio visual (so aparencia)
        if (!prog.visualStages().isEmpty()) {
            String now = v.visualStage() < 0 ? tr("gui.respectcraft.holo.relics.appearance.base")
                    : visualName(def, prog.visualStages().get(Math.min(v.visualStage(), prog.visualStages().size() - 1)));
            c.text(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.appearance", now), (int) iw), x, y, c.muted(), false);
            y += 10F;
            for (int i = v.visualStage() + 1; i < prog.visualStages().size(); i++) {
                RelicVisualStage st = prog.visualStages().get(i);
                if (st.level() <= v.level()) continue;
                c.text(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.appearance_next", visualName(def, st), st.level()), (int) iw), x, y, c.dim(), false);
                y += 10F;
                break;
            }
            y += 2F;
        }
        // previsao do proximo nivel (mesma formula do servidor)
        if (!max) {
            List<String> changes = new ArrayList<>();
            for (RelicStatDef stat : def.stats()) {
                StatView sv = v.stat(stat.id());
                if (sv == null || !sv.hasNext() || Math.abs(sv.next() - sv.total()) < 1e-4) continue;
                changes.add(Component.translatable(stat.translationKey()).getString() + ": " + RelicItem.format(stat, sv.total()) + " \u2192 "
                        + RelicItem.format(stat, sv.next()));
            }
            if (!changes.isEmpty()) {
                c.caption(tr("gui.respectcraft.holo.relics.next_level"), x, y, c.dim());
                y += 11F;
                for (String ch : changes) {
                    c.text(Ui.fit(c.font, ch, (int) iw), x, y, HoloStyle.ARCANE, false);
                    y += 10F;
                }
            }
        }
        return y;
    }

    private float specializations(HoloCanvas c, RelicDefinition def, RelicProgressionDef prog, RelicSpecializationDef spec, RelicView v,
                                  float x, float y, float w) {
        c.caption(tr("gui.respectcraft.holo.relics.specialization", spec.unlockLevel()), x, y, c.dim());
        y += 11F;
        if (specArmed >= 0 && c.time - specArmedAt > 3F) specArmed = -1;
        List<String> chosen = spec.effective(v.instance().specializations());
        UUID id = v.instance().instanceId();
        for (int i = 0; i < spec.paths().size(); i++) {
            RelicSpecializationDef.Path path = spec.paths().get(i);
            boolean taken = chosen.contains(path.id());
            RelicSpecializationDef.Check check = v.specCheck(i);
            boolean available = check.ok();
            String name = RelicProgressText.spec(def, path.id()).getString();
            String label = (taken ? "\u25c6 " : "") + name + "  " + HoloStyle.roman(path.tier());
            int index = i;
            boolean armed = specArmed == index;
            String text = armed ? tr("gui.respectcraft.holo.relics.spec_confirm", name) : label;
            int tone = taken ? HoloStyle.BRIGHT_GOLD : available ? HoloStyle.ARCANE : 0xFF4A4A50;
            c.button("relics.spec." + i, Ui.fit(c.font, text, (int) (w - 10F)), x, y, w, 13F, null, tone, available, taken || armed, "", () -> {
                if (specArmed == index) {
                    specArmed = -1;
                    send(Action.SPECIALIZE, id, -1, index);
                } else {
                    specArmed = index;
                    specArmedAt = menu.time();
                }
            });
            if (c.over(x, y, w, 13F)) {
                List<Component> tip = new ArrayList<>();
                tip.add(RelicProgressText.spec(def, path.id()).copy().withStyle(ChatFormatting.BOLD));
                String desc = RelicProgressText.specKey(def, path.id()) + ".desc";
                if (net.minecraft.client.resources.language.I18n.exists(desc)) tip.add(Component.translatable(desc).withStyle(ChatFormatting.GRAY));
                tip.add(Component.translatable("gui.respectcraft.holo.relics.spec_level", spec.levelOf(path), path.tier()).withStyle(ChatFormatting.GRAY));
                if (!taken && !available) tip.add(Component.translatable(check.translationKey()).withStyle(ChatFormatting.RED));
                if (available) tip.add(Component.translatable("gui.respectcraft.holo.relics.spec_permanent").withStyle(ChatFormatting.GOLD));
                c.tooltip(tip);
            }
            y += 15F;
        }
        return y + 3F;
    }

    private static String visualName(RelicDefinition def, RelicVisualStage st) {
        String key = def.translationKey() + ".visual." + st.id();
        return net.minecraft.client.resources.language.I18n.exists(key) ? tr(key) : st.id();
    }

    private static List<Component> sourceTip(String id, RelicProgressionDef.Source src) {
        List<Component> tip = new ArrayList<>();
        tip.add(RelicProgressText.source(id).copy().withStyle(ChatFormatting.BOLD));
        tip.add(Component.translatable("gui.respectcraft.holo.relics.source.min", trimNum(src.minAmount())).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("gui.respectcraft.holo.relics.source.cooldown", trimNum(src.cooldownTicks() / 20.0)).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("gui.respectcraft.holo.relics.source.cap_minute", src.capPerMinute()).withStyle(ChatFormatting.GRAY));
        if (src.capPerHour() > 0) tip.add(Component.translatable("gui.respectcraft.holo.relics.source.cap_hour", src.capPerHour()).withStyle(ChatFormatting.GRAY));
        if (src.perTargetCap() > 0) tip.add(Component.translatable("gui.respectcraft.holo.relics.source.cap_target", src.perTargetCap()).withStyle(ChatFormatting.GRAY));
        if (!src.allowSpawner()) tip.add(Component.translatable("gui.respectcraft.holo.relics.source.no_spawner").withStyle(ChatFormatting.DARK_GRAY));
        if (!src.allowIdle()) tip.add(Component.translatable("gui.respectcraft.holo.relics.source.no_idle").withStyle(ChatFormatting.DARK_GRAY));
        return tip;
    }

    private static String trimNum(double v) {
        return Math.abs(v - Math.rint(v)) < 1e-9 ? String.valueOf((long) Math.rint(v)) : String.format(Locale.ROOT, "%.2f", v);
    }

    private float origin(HoloCanvas c, RelicDefinition def, RelicView v, float x, float y, float w) {
        RelicInstance r = v.instance();
        c.caption(tr(def.origin().label()), x, y, c.dim());
        y += 11F;
        y += c.wrap(Component.literal("#" + r.origin()), x, y, w - 4F, 4, HoloStyle.ARCANE) + 4F;
        RelicCosmeticDef.Look look = RelicLooks.of(def, r.cosmeticSeed(), v.quality(), v.visualStage());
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
        y += 4F;
        // Etapa 4.18.1: as camadas do servidor numa linha (so as que mudam algo) e a previsao do proximo nivel
        String layers = sv == null ? "" : layerLine(stat, sv);
        if (!layers.isEmpty()) {
            c.text(Ui.fit(c.font, layers, (int) w), x + 2F, y, c.dim(), false);
            y += 9F;
        }
        if (sv != null && sv.hasNext() && Math.abs(sv.next() - sv.total()) > 1e-4) {
            c.text(Ui.fit(c.font, tr("gui.respectcraft.holo.relics.next_level_value", RelicItem.format(stat, sv.next())), (int) w), x + 2F, y,
                    HoloStyle.ARCANE, false);
            y += 9F;
        }
        return y;
    }

    /** Valor intermediario sem arredondar para inteiro (as camadas sao contas; so o total e arredondado pelo stat). */
    private static String layerValue(RelicStatDef stat, double v) {
        if (stat.unit().equals("%")) return String.format(Locale.ROOT, "%.1f%%", v * 100);
        String n = Math.abs(v - Math.rint(v)) < 1e-6 ? String.valueOf((long) Math.rint(v)) : String.format(Locale.ROOT, Math.abs(v) >= 10 ? "%.1f" : "%.2f", v);
        return stat.unit().isEmpty() ? n : n + " " + stat.unit();
    }

    private static String layerDelta(RelicStatDef stat, double from, double to) {
        double d = to - from;
        if (Math.abs(d) < 1e-6) return "";
        String v = layerValue(stat, Math.abs(d));
        return (d > 0 ? "+" : "-") + v;
    }

    /** "Rolled 12 · Level +3 · Attributes +2 · Conditions +1.2 = 18": so camadas que mudam o valor. */
    static String layerLine(RelicStatDef stat, StatView sv) {
        List<String> parts = new ArrayList<>();
        String p = layerDelta(stat, sv.intrinsic(), sv.progression());
        String a = layerDelta(stat, sv.progression(), sv.scaling());
        String cnd = layerDelta(stat, sv.scaling(), sv.conditional());
        String syn = layerDelta(stat, sv.conditional(), sv.synergy());
        if (p.isEmpty() && a.isEmpty() && cnd.isEmpty() && syn.isEmpty() && !sv.clamped()) return "";
        parts.add(tr("gui.respectcraft.holo.relics.layer_short.intrinsic", layerValue(stat, sv.intrinsic())));
        if (!p.isEmpty()) parts.add(tr("gui.respectcraft.holo.relics.layer_short.progression", p));
        if (!a.isEmpty()) parts.add(tr("gui.respectcraft.holo.relics.layer_short.scaling", a));
        if (!cnd.isEmpty()) parts.add(tr("gui.respectcraft.holo.relics.layer_short.conditional", cnd));
        if (!syn.isEmpty()) parts.add(tr("gui.respectcraft.holo.relics.layer_short.synergy", syn));
        return String.join(" \u00b7 ", parts) + " = " + RelicItem.format(stat, sv.total()) + (sv.clamped() ? " " + tr("gui.respectcraft.holo.relics.layer_short.capped") : "");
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
            if (sv.hasNext()) tip.add(Component.translatable("gui.respectcraft.holo.relics.next_level_value", RelicItem.format(stat, sv.next()))
                    .withStyle(ChatFormatting.AQUA));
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
        if (!unlocked) state.add(lockText(def, a, av));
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

    /** Cofre ordenado sem filtros (prateleira das favoritas). */
    private List<RelicView> filteredAll(RelicNetworking.LoadoutSync l) {
        if (l != allSync || sort != allSort) {
            List<RelicView> list = new ArrayList<>(l.storage());
            list.sort(order());
            all = List.copyOf(list);
            allSync = l;
            allSort = sort;
        }
        return all;
    }

    private Object allSync;
    private Sort allSort;
    private List<RelicView> all = List.of();

    private Comparator<RelicView> order() {
        return switch (sort) {
            case RARITY -> Comparator.<RelicView>comparingInt(v -> -rarity(v).ordinal()).thenComparing(RelicsView::name, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(v -> -v.quality());
            case QUALITY -> Comparator.comparingDouble(v -> -v.quality());
            case NAME -> Comparator.comparing(RelicsView::name, String.CASE_INSENSITIVE_ORDER).thenComparing(v -> -v.quality());
            case NEWEST -> Comparator.comparingLong(v -> -v.instance().acquired().gameTime());
        };
    }

    private List<RelicView> filtered(RelicNetworking.LoadoutSync l) {
        RelicView sel = find(l, selected);
        String key = sort + "|" + filter + "|" + classify + "|" + rarityFilter + "|" + (filter == Filter.SAME_TYPE && sel != null ? sel.instance().definition() : "")
                + "|" + query;
        if (l == cacheSync && key.equals(cacheKey)) return cache;
        List<RelicView> list = new ArrayList<>();
        for (RelicView v : l.storage()) {
            RelicDefinition def = Relics.get(v.instance().definition());
            if (filter == Filter.FAVORITES && !v.instance().favorite()) continue;
            if (filter == Filter.SAME_TYPE && (sel == null || !sel.instance().definition().equals(v.instance().definition()))) continue;
            if (filter == Filter.WORKING && (def == null || !def.design().implemented())) continue;
            if (rarityFilter >= 0 && (def == null || def.rarity().ordinal() != rarityFilter)) continue;
            if (!classify.accepts(def)) continue;
            if (!query.isEmpty() && !RelicSearch.matches(query, v.instance().origin(), name(v), v.instance().definition().toString(),
                    def == null ? "" : Component.translatable(def.rarity().translationKey()).getString())) continue;
            list.add(v);
        }
        list.sort(Comparator.<RelicView>comparingInt(v -> v.instance().favorite() ? 0 : 1).thenComparing(order()));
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

    /** Primeiro encaixe livre que a definicao aceita, na ordem de preferencia dela ({@code equip.slots}). */
    private static int firstFree(RelicNetworking.LoadoutSync l, RelicDefinition def) {
        if (def == null) return -1;
        for (RelicSlotCategory cat : def.slots()) {
            int free = firstFree(l, cat);
            if (free >= 0) return free;
        }
        return -1;
    }

    private static int firstFree(RelicNetworking.LoadoutSync l, RelicSlotCategory cat) {
        for (int i = cat.first; i < cat.first + cat.count && i < l.equipped().size(); i++) if (l.equipped().get(i).isEmpty()) return i;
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
