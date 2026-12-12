package com.respectcraft.client.forge;

import com.respectcraft.client.ui.ArcaneGui;
import com.respectcraft.client.ui.RespectButton;
import com.respectcraft.client.ui.RespectScreen;
import com.respectcraft.client.ui.Ui;
import com.respectcraft.network.ForgeClientCache;
import com.respectcraft.network.ForgeNetworking;
import com.respectcraft.network.RelicClientCache;
import com.respectcraft.network.RelicNetworking;
import com.respectcraft.network.RelicNetworking.RelicView;
import com.respectcraft.relic.RelicDefinition;
import com.respectcraft.relic.RelicInstance;
import com.respectcraft.relic.RelicItems;
import com.respectcraft.relic.RelicQuality;
import com.respectcraft.relic.RelicRequirement;
import com.respectcraft.relic.Relics;
import com.respectcraft.relic.forge.ForgePhase;
import com.respectcraft.relic.forge.ForgePlanner;
import com.respectcraft.relic.forge.ForgeRecipe;
import com.respectcraft.relic.forge.ForgeRecipes;
import com.respectcraft.relic.forge.block.ArcaneForgeMenu;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tela da Arcane Forge (Etapa 4.18.2), aberta so pelo clique na bancada fisica. Tres colunas: receitas, ingredientes da
 * receita escolhida (referencias a copias do acervo) e candidatos do acervo; embaixo, a previa calculada pelo servidor.
 * A tela so pede: os candidatos sao filtrados com o mesmo {@link RelicRequirement} para conforto, mas quem decide e o
 * servidor ({@code ForgeService}). Confirmar exige segundo clique e devolve a impressao da previa recebida.
 * Molduras pelo kit Arcane ({@link ArcaneGui}, com reserva procedural); textos sempre ajustados a coluna com dica.
 */
public final class ArcaneForgeScreen extends RespectScreen implements MenuAccess<ArcaneForgeMenu> {
    private static final int ROW = 20, CAND = 22, SLOT = 30;
    private static final int GOLD = 0xFFE7C77A, TEXT = Ui.TEXT, MUTED = Ui.MUTED, DIM = 0xFF6F7A86, VIOLET = 0xFFB9A6FF;

    private final ArcaneForgeMenu menu;
    private final List<ForgeRecipe> recipes = new ArrayList<>();
    private int recipeIndex = -1;
    private UUID[] selection = new UUID[0];
    private int activeSlot;
    private int scroll, recipeScroll;
    private long armedUntil;
    private Component banner = Component.empty();
    private boolean bannerOk;
    private long bannerUntil;
    private int lastRelicVersion = -1;

    private RespectButton confirm, clear, close, skip;
    private int colRecipesX, colSlotsX, colCandX, colTop, colBottom, colRecipesW, colSlotsW, colCandW, previewTop;

    public ArcaneForgeScreen(ArcaneForgeMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
    }

    @Override public ArcaneForgeMenu getMenu() { return menu; }

    @Override
    protected void init() {
        super.init();
        recipes.clear();
        recipes.addAll(ForgeRecipes.all());
        layoutPanel(440, 262);
        colTop = top + 27;
        previewTop = top + panelHeight - 66;
        colBottom = previewTop - 6;
        colRecipesX = left + 8;
        colRecipesW = Math.max(90, panelWidth * 26 / 100);
        colSlotsX = colRecipesX + colRecipesW + 6;
        colSlotsW = Math.max(100, panelWidth * 34 / 100);
        colCandX = colSlotsX + colSlotsW + 6;
        colCandW = left + panelWidth - 8 - colCandX;
        int by = top + panelHeight - 24;
        close = addRenderableWidget(new RespectButton(left + panelWidth - 8 - 60, by, 60, 18, Component.translatable("forge.respectcraft.ui.close"),
                b -> onClose()));
        confirm = addRenderableWidget(new RespectButton(left + panelWidth - 8 - 60 - 6 - 96, by, 96, 18,
                Component.translatable("forge.respectcraft.ui.confirm"), b -> pressConfirm()));
        clear = addRenderableWidget(new RespectButton(left + panelWidth - 8 - 60 - 6 - 96 - 6 - 60, by, 60, 18,
                Component.translatable("forge.respectcraft.ui.clear"), b -> clearSelection(true)));
        // Etapa 4.18.3: pular a cinematica (so quem confirmou; o servidor confere). O resultado ja esta no acervo.
        skip = addRenderableWidget(new RespectButton(left + 8, by, 72, 18, Component.translatable("forge.respectcraft.ui.skip"),
                b -> send(ForgeNetworking.ACTION_SKIP, 0L)));
        skip.active = false;
        skip.visible = false;
        if (recipeIndex < 0 && !recipes.isEmpty()) selectRecipe(0);
        send(ForgeNetworking.ACTION_REFRESH, 0L);
    }

    // ------------------------------------------------------------------ estado

    private ForgeRecipe recipe() { return recipeIndex >= 0 && recipeIndex < recipes.size() ? recipes.get(recipeIndex) : null; }

    private void selectRecipe(int index) {
        if (index == recipeIndex) return;
        recipeIndex = index;
        ForgeRecipe r = recipe();
        selection = new UUID[r == null ? 0 : r.inputs().size()];
        activeSlot = 0;
        scroll = 0;
        ForgeClientCache.clearPreview();
        send(ForgeNetworking.ACTION_CANCEL, 0L);
    }

    private void clearSelection(boolean cancel) {
        Arrays.fill(selection, null);
        activeSlot = 0;
        armedUntil = 0;
        ForgeClientCache.clearPreview();
        if (cancel) send(ForgeNetworking.ACTION_CANCEL, 0L);
    }

    private boolean complete() {
        if (selection.length == 0) return false;
        for (UUID id : selection) if (id == null) return false;
        return true;
    }

    private List<UUID> ids() {
        List<UUID> out = new ArrayList<>();
        for (UUID id : selection) if (id != null) out.add(id);
        return out;
    }

    private void send(int action, long digest) {
        ForgeRecipe r = recipe();
        PacketDistributor.sendToServer(new ForgeNetworking.Request(menu.pos(), action, r == null ? "" : r.id().toString(),
                action == ForgeNetworking.ACTION_PREVIEW || action == ForgeNetworking.ACTION_CONFIRM ? ids() : List.of(), digest));
    }

    private void selectionChanged() {
        armedUntil = 0;
        ForgeClientCache.clearPreview();
        if (complete()) send(ForgeNetworking.ACTION_PREVIEW, 0L);
        else send(ForgeNetworking.ACTION_CANCEL, 0L);
    }

    private Optional<ForgeNetworking.Preview> currentPreview() {
        ForgeRecipe r = recipe();
        return ForgeClientCache.preview(menu.pos()).filter(p -> r != null && p.recipe().equals(r.id().toString()) && p.inputs().equals(ids()));
    }

    private void pressConfirm() {
        Optional<ForgeNetworking.Preview> p = currentPreview();
        if (p.isEmpty() || ForgePlanner.Refusal.byOrdinal(p.get().refusal()) != ForgePlanner.Refusal.OK) return;
        long now = System.currentTimeMillis();
        if (armedUntil < now) {
            armedUntil = now + 3500;
            Ui.playClick(1.3F);
            return;
        }
        armedUntil = 0;
        send(ForgeNetworking.ACTION_CONFIRM, p.get().digest());
    }

    @Override
    public void tick() {
        super.tick();
        ForgeClientCache.takeResult(menu.pos()).ifPresent(r -> {
            banner = r.message();
            bannerOk = r.ok();
            bannerUntil = System.currentTimeMillis() + 5000;
            if (r.ok()) {
                clearSelection(false);
                // Etapa 4.18.3: opcoes de cliente. Pular vai antes de fechar (o pedido exige o menu aberto).
                if (com.respectcraft.client.relic.RelicClientConfig.forgeAutoSkip()) send(ForgeNetworking.ACTION_SKIP, 0L);
                if (com.respectcraft.client.relic.RelicClientConfig.forgeCloseOnFusion()) closeAfterTick = true;
            }
        });
        if (closeAfterTick) {
            closeAfterTick = false;
            onClose();
            return;
        }
        // Acervo mudou (outra acao, XP): ids que sumiram saem da selecao e a previa e refeita.
        int v = RelicClientCache.version();
        if (v != lastRelicVersion) {
            lastRelicVersion = v;
            boolean changed = false;
            for (int k = 0; k < selection.length; k++) {
                if (selection[k] != null && find(selection[k]) == null) {
                    selection[k] = null;
                    changed = true;
                }
            }
            if (changed) selectionChanged();
        }
        Optional<ForgeNetworking.Preview> p = currentPreview();
        boolean ok = p.isPresent() && ForgePlanner.Refusal.byOrdinal(p.get().refusal()).ok();
        int status = ForgeClientCache.status(menu.pos()).map(ForgeNetworking.Status::status).orElse(0);
        confirm.active = ok && status != 2 && status != 3;
        confirm.setMessage(Component.translatable(armedUntil > System.currentTimeMillis() ? "forge.respectcraft.ui.confirm_again"
                : "forge.respectcraft.ui.confirm"));
        clear.active = selection.length > 0 && Arrays.stream(selection).anyMatch(id -> id != null);
        // So aparece durante a cena e so fica ativo para quem confirmou (o servidor confere de novo).
        Optional<ForgeNetworking.Status> st = ForgeClientCache.status(menu.pos());
        int phaseOrdinal = st.map(ForgeNetworking.Status::phase).orElse(-1);
        skip.visible = status == 3 && (phaseOrdinal == ForgePhase.FUSING.ordinal() || phaseOrdinal == ForgePhase.REVEALING.ordinal());
        skip.active = skip.visible && st.map(ForgeNetworking.Status::skippable).orElse(false);
    }

    private boolean closeAfterTick;

    @Override
    public void onClose() {
        if (minecraft != null && minecraft.player != null) minecraft.player.closeContainer();
        else super.onClose();
    }

    // ------------------------------------------------------------------ dados do acervo (cliente)

    private record Candidate(RelicView view, boolean equipped) {}

    private List<Candidate> vault() {
        RelicNetworking.LoadoutSync l = RelicClientCache.loadout();
        List<Candidate> out = new ArrayList<>();
        if (l == null) return out;
        for (Optional<RelicView> e : l.equipped()) e.ifPresent(v -> out.add(new Candidate(v, true)));
        for (RelicView v : l.storage()) out.add(new Candidate(v, false));
        return out;
    }

    private Candidate find(UUID id) {
        for (Candidate c : vault()) if (c.view().instance().instanceId().equals(id)) return c;
        return null;
    }

    private List<Candidate> candidates() {
        ForgeRecipe r = recipe();
        List<Candidate> out = new ArrayList<>();
        if (r == null || activeSlot < 0 || activeSlot >= r.inputs().size()) return out;
        ForgeRecipe.Input in = r.inputs().get(activeSlot);
        for (Candidate c : vault()) {
            UUID id = c.view().instance().instanceId();
            boolean taken = false;
            for (int k = 0; k < selection.length; k++) if (k != activeSlot && id.equals(selection[k])) taken = true;
            if (taken) continue;
            RelicDefinition def = Relics.get(c.view().instance().definition());
            if (def == null || !in.requirement().test(def, c.view().instance()).ok()) continue;
            out.add(c);
        }
        return out;
    }

    private static Component relicName(RelicInstance inst) {
        RelicDefinition def = Relics.get(inst.definition());
        return def == null ? Component.translatable("item.respectcraft.relic.unknown") : Component.translatable(def.translationKey());
    }

    private static Component requirementText(RelicRequirement req) {
        MutableComponent c = req.relic().map(id -> {
            RelicDefinition def = Relics.get(id);
            return (MutableComponent) (def == null ? Component.literal(id.toString()) : Component.translatable(def.translationKey()));
        }).orElseGet(() -> req.kind().map(k -> Component.translatable(k.translationKey()))
                .orElse(Component.translatable("forge.respectcraft.ui.any_relic")));
        if (req.minLevel() > 1) c = c.append(Component.translatable("forge.respectcraft.ui.min_level", req.minLevel()));
        if (req.minQuality() > 0) c = c.append(Component.translatable("forge.respectcraft.ui.min_quality", RelicQuality.percent(req.minQuality())));
        return c;
    }

    // ------------------------------------------------------------------ desenho

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        ArcaneGui.frame(g, left, top, panelWidth, panelHeight, false);
        drawRecipes(g, mouseX, mouseY);
        drawSlots(g, mouseX, mouseY);
        drawCandidates(g, mouseX, mouseY);
        drawPreview(g, mouseX, mouseY);
    }

    private void header(GuiGraphics g, int x, int w, String key) {
        g.drawString(font, Ui.fit(font, Component.translatable(key).getString(), w), x, colTop, GOLD, false);
        g.fill(x, colTop + 10, x + w, colTop + 11, 0x55E7C77A);
    }

    private void drawRecipes(GuiGraphics g, int mx, int my) {
        header(g, colRecipesX, colRecipesW, "forge.respectcraft.ui.recipes");
        int y = colTop + 14;
        int visible = Math.max(1, (colBottom - y) / ROW);
        recipeScroll = Math.max(0, Math.min(recipeScroll, Math.max(0, recipes.size() - visible)));
        if (recipes.isEmpty()) g.drawString(font, Component.translatable("forge.respectcraft.ui.no_recipes"), colRecipesX, y + 4, MUTED, false);
        for (int i = recipeScroll; i < recipes.size() && i < recipeScroll + visible; i++) {
            ForgeRecipe r = recipes.get(i);
            int ry = y + (i - recipeScroll) * ROW;
            boolean hover = inside(mx, my, colRecipesX, ry, colRecipesW, ROW - 2);
            g.fill(colRecipesX, ry, colRecipesX + colRecipesW, ry + ROW - 2, i == recipeIndex ? 0x664A3B7A : hover ? 0x33FFFFFF : 0x22000000);
            String name = Component.translatable(r.translationKey()).getString();
            g.drawString(font, Ui.fit(font, name, colRecipesW - 6), colRecipesX + 3, ry + 2, i == recipeIndex ? TEXT : MUTED, false);
            String mode = Component.translatable("forge.respectcraft.mode." + r.mode().name().toLowerCase(java.util.Locale.ROOT)).getString()
                    + (r.devOnly() ? " · dev" : "");
            g.drawString(font, Ui.fit(font, mode, colRecipesW - 6), colRecipesX + 3, ry + 10, DIM, false);
            if (hover && font.width(name) > colRecipesW - 6) g.renderTooltip(font, Component.literal(name), mx, my);
        }
    }

    private void drawSlots(GuiGraphics g, int mx, int my) {
        header(g, colSlotsX, colSlotsW, "forge.respectcraft.ui.inputs");
        ForgeRecipe r = recipe();
        if (r == null) return;
        int y = colTop + 14;
        Optional<ForgeNetworking.Preview> preview = currentPreview();
        for (int k = 0; k < r.inputs().size(); k++) {
            ForgeRecipe.Input in = r.inputs().get(k);
            int sy = y + k * SLOT;
            if (sy + SLOT - 2 > colBottom) break;
            boolean refused = preview.isPresent() && preview.get().input() == k;
            int bg = k == activeSlot ? 0x664A3B7A : inside(mx, my, colSlotsX, sy, colSlotsW, SLOT - 2) ? 0x33FFFFFF : 0x22000000;
            g.fill(colSlotsX, sy, colSlotsX + colSlotsW, sy + SLOT - 2, bg);
            if (refused) g.renderOutline(colSlotsX, sy, colSlotsW, SLOT - 2, 0xFFFF7A7A);
            String role = Component.translatable("forge.respectcraft.role." + in.role().id()).getString()
                    + (in.consume() ? " · " + Component.translatable("forge.respectcraft.ui.consumed").getString()
                    : " · " + Component.translatable("forge.respectcraft.ui.kept").getString())
                    + (in.xp() ? " · XP" : "");
            g.drawString(font, Ui.fit(font, role, colSlotsW - 24), colSlotsX + 22, sy + 2, in.consume() ? 0xFFFFB27A : VIOLET, false);
            UUID id = k < selection.length ? selection[k] : null;
            Candidate c = id == null ? null : find(id);
            if (c != null) {
                g.renderItem(RelicItems.stack(c.view().instance()), colSlotsX + 3, sy + 6);
                String line = relicName(c.view().instance()).getString() + "  Lv " + c.view().level();
                g.drawString(font, Ui.fit(font, line, colSlotsW - 24), colSlotsX + 22, sy + 14, TEXT, false);
            } else {
                g.fill(colSlotsX + 3, sy + 6, colSlotsX + 19, sy + 22, 0x44000000);
                g.renderOutline(colSlotsX + 3, sy + 6, 16, 16, 0x66E7C77A);
                String req = requirementText(in.requirement()).getString();
                g.drawString(font, Ui.fit(font, req, colSlotsW - 24), colSlotsX + 22, sy + 14, DIM, false);
                if (inside(mx, my, colSlotsX, sy, colSlotsW, SLOT - 2) && font.width(req) > colSlotsW - 24) {
                    g.renderTooltip(font, Component.literal(req), mx, my);
                }
            }
        }
    }

    private void drawCandidates(GuiGraphics g, int mx, int my) {
        header(g, colCandX, colCandW, "forge.respectcraft.ui.vault");
        ForgeRecipe r = recipe();
        List<Candidate> list = candidates();
        int y = colTop + 14;
        int visible = Math.max(1, (colBottom - y) / CAND);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, list.size() - visible)));
        if (list.isEmpty()) {
            String empty = Component.translatable(RelicClientCache.loadout() == null ? "forge.respectcraft.ui.vault_loading"
                    : "forge.respectcraft.ui.no_candidates").getString();
            List<String> lines = Ui.wrap(font, empty, colCandW, 4);
            for (int k = 0; k < lines.size(); k++) g.drawString(font, lines.get(k), colCandX, y + 4 + k * 10, MUTED, false);
            return;
        }
        ForgeRecipe.Input in = r == null ? null : r.inputs().get(activeSlot);
        for (int i = scroll; i < list.size() && i < scroll + visible; i++) {
            Candidate c = list.get(i);
            int cy = y + (i - scroll) * CAND;
            RelicInstance inst = c.view().instance();
            boolean selected = activeSlot < selection.length && inst.instanceId().equals(selection[activeSlot]);
            boolean blocked = in != null && in.consume() && (inst.protectedFlag() || (c.equipped() && !r.allowEquipped()));
            boolean hover = inside(mx, my, colCandX, cy, colCandW, CAND - 2);
            g.fill(colCandX, cy, colCandX + colCandW, cy + CAND - 2, selected ? 0x664A3B7A : hover ? 0x33FFFFFF : 0x22000000);
            g.renderItem(RelicItems.stack(inst), colCandX + 2, cy + 2);
            String name = relicName(inst).getString();
            g.drawString(font, Ui.fit(font, name, colCandW - 24), colCandX + 21, cy + 2, blocked ? DIM : TEXT, false);
            String tags = "Lv " + c.view().level() + " · " + RelicQuality.percent(c.view().quality()) + "%"
                    + (c.equipped() ? " · " + Component.translatable("forge.respectcraft.ui.equipped").getString() : "")
                    + (inst.protectedFlag() ? " · " + Component.translatable("forge.respectcraft.ui.protected").getString() : "")
                    + (inst.favorite() ? " ★" : "");
            g.drawString(font, Ui.fit(font, tags, colCandW - 24), colCandX + 21, cy + 11, blocked ? 0xFFB06060 : DIM, false);
            if (hover) {
                List<Component> tip = new ArrayList<>();
                tip.add(Component.literal(name));
                tip.add(Component.literal("#" + inst.shortId()).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
                if (blocked) tip.add(Component.translatable(inst.protectedFlag() ? "forge.respectcraft.ui.blocked_protected"
                        : "forge.respectcraft.ui.blocked_equipped").withStyle(net.minecraft.ChatFormatting.RED));
                g.renderComponentTooltip(font, tip, mx, my);
            }
        }
    }

    private void drawPreview(GuiGraphics g, int mx, int my) {
        int x = left + 8, w = panelWidth - 16, y = previewTop;
        g.fill(x, y, x + w, y + 36, 0x33000000);
        g.renderOutline(x, y, w, 36, 0x55E7C77A);
        int textW = w - 8;
        Optional<ForgeNetworking.Preview> preview = currentPreview();
        int status = ForgeClientCache.status(menu.pos()).map(ForgeNetworking.Status::status).orElse(0);
        Component line1, line2 = Component.empty();
        int color1 = MUTED;
        if (status == 2) line1 = Component.translatable("forge.respectcraft.ui.busy_other");
        else if (status == 3) line1 = Component.translatable("forge.respectcraft.ui.busy_presenting");
        else if (!complete()) line1 = Component.translatable("forge.respectcraft.ui.select_all");
        else if (preview.isEmpty()) line1 = Component.translatable("forge.respectcraft.ui.calculating");
        else {
            ForgeNetworking.Preview p = preview.get();
            ForgePlanner.Refusal refusal = ForgePlanner.Refusal.byOrdinal(p.refusal());
            if (!refusal.ok()) {
                MutableComponent c = Component.translatable(refusal.translationKey());
                if (refusal == ForgePlanner.Refusal.REQUIREMENT) {
                    var detail = RelicRequirement.Result.values()[Math.max(0, Math.min(RelicRequirement.Result.values().length - 1, p.detail()))];
                    c = c.append(" (").append(Component.translatable("forge.respectcraft.requirement." + detail.id())).append(")");
                }
                line1 = c;
                color1 = 0xFFFF7A7A;
            } else {
                RelicView v = p.result().orElse(null);
                Component name = v == null ? Component.literal("?") : relicName(v.instance());
                line1 = Component.translatable(p.newIdentity() ? "forge.respectcraft.ui.result_new" : "forge.respectcraft.ui.result_same", name,
                        p.levelBefore(), p.levelAfter(), p.xpGained());
                color1 = 0xFF9FE3A8;
                line2 = Component.translatable("forge.respectcraft.ui.consumes", p.consumed().size(), p.retained().size())
                        .append(p.overflow() > 0 ? Component.translatable("forge.respectcraft.ui.overflow", p.overflow()) : Component.empty())
                        .append(v == null ? Component.empty() : Component.translatable("forge.respectcraft.ui.quality", RelicQuality.percent(v.quality())));
            }
        }
        g.drawString(font, Ui.fit(font, line1.getString(), textW), x + 4, y + 5, color1, false);
        g.drawString(font, Ui.fit(font, line2.getString(), textW), x + 4, y + 17, MUTED, false);
        if (System.currentTimeMillis() < bannerUntil) {
            int bx = skip != null && skip.visible ? x + 78 : x;
            g.drawString(font, Ui.fit(font, banner.getString(), left + panelWidth - 8 - 230 - bx), bx, top + panelHeight - 19,
                    bannerOk ? 0xFF9FE3A8 : 0xFFFF7A7A, false);
        }
        // Dica com os stats do resultado (efetivos, calculados pelo servidor).
        if (inside(mx, my, x, y, w, 36) && preview.isPresent() && preview.get().result().isPresent()) {
            RelicView v = preview.get().result().get();
            RelicDefinition def = Relics.get(v.instance().definition());
            List<Component> tip = new ArrayList<>();
            tip.add(relicName(v.instance()).copy().withStyle(net.minecraft.ChatFormatting.GOLD));
            for (RelicNetworking.StatView s : v.stats()) {
                Component label = def != null && def.stat(s.id()).isPresent() ? Component.translatable(def.stat(s.id()).get().translationKey())
                        : Component.literal(s.id());
                RelicInstance.Roll roll = v.instance().rolls().get(s.id());
                tip.add(Component.literal("").append(label).append(String.format(java.util.Locale.ROOT, ": %.2f", s.total()))
                        .append(roll == null ? "" : "  (" + RelicQuality.percent(roll.q()) + "%)"));
            }
            if (!v.instance().specializations().isEmpty()) {
                tip.add(Component.translatable("forge.respectcraft.ui.specializations", String.join(", ", v.instance().specializations())));
            }
            tip.add(Component.translatable(preview.get().newIdentity() ? "forge.respectcraft.ui.identity_new" : "forge.respectcraft.ui.identity_same")
                    .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            g.renderComponentTooltip(font, tip, mx, my);
        }
    }

    // ------------------------------------------------------------------ entrada

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int y = colTop + 14;
        if (inside(mx, my, colRecipesX, y, colRecipesW, colBottom - y)) {
            int i = recipeScroll + (int) ((my - y) / ROW);
            if (i >= 0 && i < recipes.size()) {
                selectRecipe(i);
                Ui.playClick(1.0F);
            }
            return true;
        }
        ForgeRecipe r = recipe();
        if (r != null && inside(mx, my, colSlotsX, y, colSlotsW, colBottom - y)) {
            int k = (int) ((my - y) / SLOT);
            if (k >= 0 && k < selection.length) {
                if (button == 1 && selection[k] != null) {
                    selection[k] = null;
                    selectionChanged();
                }
                activeSlot = k;
                scroll = 0;
                Ui.playClick(1.1F);
            }
            return true;
        }
        if (r != null && inside(mx, my, colCandX, y, colCandW, colBottom - y)) {
            List<Candidate> list = candidates();
            int i = scroll + (int) ((my - y) / CAND);
            if (i >= 0 && i < list.size() && activeSlot < selection.length) {
                UUID id = list.get(i).view().instance().instanceId();
                selection[activeSlot] = id.equals(selection[activeSlot]) ? null : id;
                // Avanca para o proximo ingrediente vazio.
                for (int k = 0; k < selection.length; k++) {
                    if (selection[k] == null) {
                        activeSlot = k;
                        break;
                    }
                }
                scroll = 0;
                selectionChanged();
                Ui.playClick(1.2F);
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int step = sy > 0 ? -1 : 1;
        if (inside(mx, my, colCandX, colTop, colCandW, colBottom - colTop)) scroll += step;
        else if (inside(mx, my, colRecipesX, colTop, colRecipesW, colBottom - colTop)) recipeScroll += step;
        else return super.mouseScrolled(mx, my, sx, sy);
        return true;
    }
}
