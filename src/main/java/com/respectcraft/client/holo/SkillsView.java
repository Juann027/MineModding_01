package com.respectcraft.client.holo;

import com.respectcraft.RespectCraft;
import com.respectcraft.client.skill.ActiveSkillKeybinds;
import com.respectcraft.client.ui.Ui;
import com.respectcraft.network.ActiveSkillClientCache;
import com.respectcraft.network.GameplayNetworking;
import com.respectcraft.network.ProfileClientCache;
import com.respectcraft.profile.CharacterProfile;
import com.respectcraft.profile.Element;
import com.respectcraft.profile.ElementLoadout;
import com.respectcraft.profile.ElementSlot;
import com.respectcraft.scaling.ScalingContext;
import com.respectcraft.scaling.ScalingRegistry;
import com.respectcraft.scaling.ScalingText;
import com.respectcraft.skill.SkillBranch;
import com.respectcraft.skill.SkillDef;
import com.respectcraft.skill.SkillEffect;
import com.respectcraft.skill.SkillKind;
import com.respectcraft.skill.Skills;
import com.respectcraft.skill.active.ActiveSkillDef;
import com.respectcraft.skill.active.ActiveSkills;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Secao 05 "Skills": arvores convencionais (3 ramos) e arvores elementais (Etapa 4.16) dentro do painel projetado
 * da Arcane Interface (4.15.1). Arrastar move a arvore; clicar num no disponivel pede compra ao servidor
 * ({@code SkillPurchaseRequest}); clicar num no ativo/finalizacao ja comprado equipa ou seleciona.
 * O espaco secundario so aparece quando ja estiver liberado (nenhum controle de fim de jogo bloqueado e exibido).
 */
final class SkillsView extends HoloView {
    private static final ResourceLocation NODE = RespectCraft.id("textures/gui/skilltree/node.png");
    private static final ResourceLocation ELEMENT_BG = RespectCraft.id("textures/gui/skilltree/bg_combate.png");
    private static final ResourceLocation ELEMENT_SIGIL = RespectCraft.id("textures/gui/holo/sigil_element.png");
    private static final String KEY = "gui.respectcraft.skills.";
    private static final float NODE_SIZE = 26F;
    private static String lastTabId = "element:primary";

    private record TreeTab(String id, String label, int accent, ResourceLocation icon, ResourceLocation background,
                           SkillBranch branch, ElementSlot slot, Element element) {
        boolean isElemental() { return slot != null; }

        List<SkillDef> skills() {
            return isElemental()
                    ? (element == null ? List.of() : Skills.ofElement(element.id()))
                    : Skills.of(branch);
        }
    }

    private String selectedTabId = lastTabId;
    private float panX, panY, pressPanX, pressPanY, pressX, pressY;
    private boolean panning;
    private ResourceLocation pending;
    private Set<String> knownOwned;
    private long knownRevision = -1;
    private float canvasX, canvasY, canvasW, canvasH, gridX, gridY, originY;
    private float branchFlash;
    private boolean centerPending = true;

    SkillsView(HoloMenu menu) { super(menu, HoloCharacterScreen.Section.SKILLS); }

    /** Aba da arvore elemental: emblema 32 do Element (kit de onboarding), senao o sigilo de antes. */
    private static ResourceLocation elementIcon(Element e) {
        ResourceLocation t = ArcaneDraw.emblemTexture(e, 32);
        return t != null ? t : ELEMENT_SIGIL;
    }

    private List<TreeTab> buildTabs(CharacterProfile p) {
        List<TreeTab> tabs = new ArrayList<>();
        Element primary = p.elementOrNull();
        if (primary != null) {
            tabs.add(new TreeTab("element:primary", tr(primary.translationKey()), primary.color(),
                    elementIcon(primary), ELEMENT_BG, null, ElementSlot.PRIMARY, primary));
        }
        // Espaco secundario so entra na interface quando ja estiver liberado e preenchido.
        if (p.elemental().secondaryUnlocked()) {
            Element secondary = p.secondaryElementOrNull();
            if (secondary != null) {
                tabs.add(new TreeTab("element:secondary", tr(secondary.translationKey()), secondary.color(),
                        elementIcon(secondary), ELEMENT_BG, null, ElementSlot.SECONDARY, secondary));
            }
        }
        for (SkillBranch b : SkillBranch.values()) {
            tabs.add(new TreeTab("branch:" + b.id(), tr("skillbranch.respectcraft." + b.id()), b.accent(),
                    b.icon(), b.background(), b, null, null));
        }
        return tabs;
    }

    private TreeTab currentTab(CharacterProfile p) {
        List<TreeTab> tabs = buildTabs(p);
        for (TreeTab t : tabs) if (t.id().equals(selectedTabId)) return t;
        TreeTab fallback = tabs.get(0);
        selectedTabId = fallback.id();
        lastTabId = selectedTabId;
        return fallback;
    }

    @Override
    int accent() { return currentTab(ProfileClientCache.profile()).accent(); }

    @Override
    boolean fitsContent() { return false; }

    @Override
    void onEnter() {
        super.onEnter();
        centerPending = true;
    }

    @Override
    void arrow(int dir) {
        CharacterProfile p = ProfileClientCache.profile();
        List<TreeTab> tabs = buildTabs(p);
        int idx = 0;
        for (int i = 0; i < tabs.size(); i++) if (tabs.get(i).id().equals(selectedTabId)) { idx = i; break; }
        select(tabs.get(Math.floorMod(idx + dir, tabs.size())));
    }

    private void select(TreeTab tab) {
        if (tab.id().equals(selectedTabId)) return;
        selectedTabId = tab.id();
        lastTabId = tab.id();
        centerPending = true;
        branchFlash = 1F;
        Ui.playClick(1.05F);
    }

    private void centerTree(TreeTab tab) {
        List<SkillDef> defs = tab.skills();
        int minX = defs.stream().mapToInt(SkillDef::x).min().orElse(0);
        int maxX = defs.stream().mapToInt(SkillDef::x).max().orElse(0);
        panX = -((minX + maxX) / 2F) * gridX;
        panY = 0F;
    }

    /** Ficha nova do servidor: comemora as habilidades que apareceram nela (a compra foi confirmada). */
    @Override
    void tick() {
        CharacterProfile p = ProfileClientCache.profile();
        if (knownOwned == null) {
            knownOwned = p.skillSet();
            knownRevision = ProfileClientCache.revision();
            return;
        }
        if (ProfileClientCache.revision() != knownRevision) {
            knownRevision = ProfileClientCache.revision();
            for (String id : p.allSkills()) if (!knownOwned.contains(id)) celebrate(Skills.get(id), p);
            knownOwned = p.skillSet();
            pending = null;
        }
    }

    private void celebrate(SkillDef def, CharacterProfile p) {
        if (def == null || menu.section() != HoloCharacterScreen.Section.SKILLS) return;
        for (TreeTab tab : buildTabs(p)) {
            if (tab.skills().contains(def)) {
                if (!tab.id().equals(selectedTabId)) select(tab);
                break;
            }
        }
        float x = nodeX(def), y = nodeY(def) + originY;
        menu.burstOnMain(x, y, def.accent(), 34, 90F);
        menu.burstOnMain(x, y, 0xFFFFFFFF, 10, 50F);
    }

    private float nodeX(SkillDef def) { return canvasX + canvasW / 2F + panX + def.x() * gridX; }
    private float nodeY(SkillDef def) { return canvasY + canvasH / 2F + panY + def.y() * gridY; }

    private enum State { LOCKED, AVAILABLE, OWNED }

    private static State state(SkillDef def, CharacterProfile p) {
        if (p.hasSkill(def.id().toString())) return State.OWNED;
        if (def.isElemental() && !p.hasElement(def.elementId())) return State.LOCKED;
        for (ResourceLocation parent : def.parents()) if (!p.hasSkill(parent.toString())) return State.LOCKED;
        return State.AVAILABLE;
    }

    private static int playerLevel() {
        var player = Minecraft.getInstance().player;
        return player == null ? 0 : player.experienceLevel;
    }

    private static int equippedSlotOf(SkillDef def, CharacterProfile p) {
        String id = def.id().toString();
        List<String> eq = p.elemental().equipped();
        for (int i = 0; i < eq.size(); i++) if (id.equals(eq.get(i))) return i;
        return -1;
    }

    @Override
    float headerRight(HoloCanvas c, float w) {
        CharacterProfile p = ProfileClientCache.profile();
        String pts = tr(KEY + "points", p.skillPoints());
        float pw = c.font.width(pts) + 10F;
        c.pill(pts, w - 10F - pw, 7F, p.skillPoints() > 0 ? HoloStyle.GOLD : HoloStyle.PLAQUE);
        return w - 14F - pw;
    }

    @Override
    float body(HoloCanvas c, float w, float viewportHeight, float since) {
        CharacterProfile p = ProfileClientCache.profile();
        List<TreeTab> tabs = buildTabs(p);
        TreeTab tab = currentTab(p);
        float x = 8F, iw = w - 16F;
        originY = c.panelY(0F);
        branchFlash = Math.max(0F, branchFlash - c.dt * 3F);

        // ---- abas (Element(s) equipado(s) + 3 ramos convencionais)
        c.stage(since, 1);
        float tabW = (iw - (tabs.size() - 1) * 3F) / tabs.size();
        for (int i = 0; i < tabs.size(); i++) {
            TreeTab t = tabs.get(i);
            c.button("tab." + t.id(), t.label(), x + i * (tabW + 3F), 1F, tabW, 15F,
                    t.icon(), t.accent(), true, t.id().equals(tab.id()), "", () -> select(t));
        }

        // ---- quadro da arvore
        c.stage(since, 2);
        canvasX = x;
        canvasY = 20F;
        canvasW = iw;
        canvasH = viewportHeight - canvasY - 14F;
        gridX = Mth.clamp((canvasW - 44F) / 3F, 46F, 76F);
        gridY = Mth.clamp((canvasH - 34F) / 2F, 30F, 50F);
        if (centerPending) {
            centerTree(tab);
            centerPending = false;
        }
        c.fill(canvasX, canvasY, canvasW, canvasH, 0x9007060A);
        c.surface.scissor(c.panelX(canvasX), c.panelY(canvasY), canvasW, canvasH);
        tile(c, tab.background(), canvasX, canvasY, canvasW, canvasH, 64, -panX * 0.5F, -panY * 0.5F);
        c.gradient(canvasX, canvasY, canvasW, 18F, 0xB007060A, 0x0007060A);
        c.gradient(canvasX, canvasY + canvasH - 18F, canvasW, 18F, 0x0007060A, 0xB007060A);
        if (branchFlash > 0F) c.glow(canvasX + canvasW / 2F, canvasY + canvasH / 2F, canvasW * 0.45F, Ui.alpha(tab.accent(), 0.35F * branchFlash));

        List<SkillDef> defs = tab.skills();
        if (defs.isEmpty() && tab.isElemental()) {
            // Arvore elemental ainda sem nos registrados (ex.: outros 17 Elements nesta etapa).
            // a manifestacao do proprio Element (perfil visual de dados) no lugar do sigilo generico
            if (tab.element() != null) ArcaneDraw.manifest(c, tab.element(), canvasX + canvasW / 2F, canvasY + canvasH * 0.42F, 40F, 0.8F);
            else c.sprite(ELEMENT_SIGIL, canvasX + canvasW / 2F, canvasY + canvasH * 0.42F, 42F,
                    HoloConfig.motion() > 0F ? c.time * 10F : 0F, Ui.alpha(tab.accent(), 0.28F), true);
            String emptyMsg = tr(KEY + "element_empty", tab.label());
            c.textCentered(Ui.fit(c.font, emptyMsg, (int) (canvasW - 20F)),
                    canvasX + canvasW / 2F, canvasY + canvasH * 0.62F, c.muted(), false);
        }

        float time = c.time;
        // ligacoes em cotovelo, com pulso caminhando ate os nos disponiveis
        for (SkillDef def : defs) {
            State s = state(def, p);
            for (ResourceLocation parentId : def.parents()) {
                SkillDef parent = Skills.get(parentId);
                if (parent == null) continue;
                boolean parentOwned = p.hasSkill(parentId.toString());
                int color = s == State.OWNED ? tab.accent() : parentOwned ? 0xFFD8CFBE : 0xFF3B4048;
                float x1 = nodeX(parent), y1 = nodeY(parent), x2 = nodeX(def), y2 = nodeY(def);
                float mx = (x1 + x2) / 2F;
                line(c, x1, y1, mx, y1, 4, 0xFF06080A);
                line(c, mx, y1, mx, y2, 4, 0xFF06080A);
                line(c, mx, y2, x2, y2, 4, 0xFF06080A);
                line(c, x1, y1, mx + 1, y1, 2, color);
                line(c, mx, y1 - 1, mx, y2 + 1, 2, color);
                line(c, mx - 1, y2, x2, y2, 2, color);
                if (parentOwned && s != State.OWNED) {
                    float total = Math.abs(mx - x1) + Math.abs(y2 - y1) + Math.abs(x2 - mx);
                    float d = (time * 32F) % Math.max(1F, total);
                    float px, py;
                    if (d < Math.abs(mx - x1)) { px = x1 + Math.signum(mx - x1) * d; py = y1; }
                    else if (d < Math.abs(mx - x1) + Math.abs(y2 - y1)) { px = mx; py = y1 + Math.signum(y2 - y1) * (d - Math.abs(mx - x1)); }
                    else { px = mx + Math.signum(x2 - mx) * (d - Math.abs(mx - x1) - Math.abs(y2 - y1)); py = y2; }
                    c.glow(px, py, 6F, Ui.alpha(tab.accent(), 0.9F));
                }
            }
        }
        // nos (diferenciacao visual entre PASSIVE, ACTIVE e FINISHER)
        SkillDef hovered = panning ? null : hovered(c, defs);
        int level = playerLevel();
        for (SkillDef def : defs) {
            State s = state(def, p);
            boolean superseded = s == State.OWNED && Skills.replacedBy(def, p) != null;
            int equippedSlot = s == State.OWNED && def.kind() == SkillKind.ACTIVE ? equippedSlotOf(def, p) : -1;
            boolean chosenFinisher = s == State.OWNED && def.kind() == SkillKind.FINISHER
                    && def.id().toString().equals(p.elemental().finisher());
            float k = c.hoverAnim("node." + def.id(), def == hovered);
            float scale = 1F + 0.14F * k;
            float nx = nodeX(def), ny = nodeY(def);
            int kindTint = switch (def.kind()) {
                case PASSIVE -> tab.accent();
                case ACTIVE -> HoloStyle.BRIGHT_GOLD;
                case FINISHER -> HoloStyle.AMETHYST;
            };
            if (s == State.AVAILABLE) {
                boolean affordable = p.skillPoints() >= def.cost() && p.born();
                float pulse = 0.5F + 0.5F * Mth.sin(time * 3F);
                c.glow(nx, ny, 20F + pulse * 6F, Ui.alpha(affordable ? kindTint : 0xFFD8CFBE, 0.3F + 0.3F * pulse));
            } else if (s == State.OWNED && !superseded) {
                c.glow(nx, ny, 22F, Ui.alpha(kindTint, 0.48F));
            }
            if (def.id().equals(pending)) c.glow(nx, ny, 28F, Ui.alpha(0xFFFFFFFF, 0.4F + 0.3F * Mth.sin(time * 12F)));

            // Moldura diferencial por categoria (4.16): ativa = losango dourado; finalizacao = duplo losango ametista.
            if (def.kind() == SkillKind.ACTIVE) {
                c.rhombus(nx, ny, 16F * scale, 16F * scale, Ui.alpha(HoloStyle.GLASS_BOTTOM, 0.45F),
                        Ui.alpha(equippedSlot >= 0 ? HoloStyle.BRIGHT_GOLD : kindTint, s == State.LOCKED ? 0.35F : 0.9F));
            } else if (def.kind() == SkillKind.FINISHER) {
                c.rhombus(nx, ny, 18F * scale, 18F * scale, Ui.alpha(HoloStyle.GLASS_BOTTOM, 0.5F),
                        Ui.alpha(chosenFinisher ? HoloStyle.BRIGHT_GOLD : HoloStyle.AMETHYST, s == State.LOCKED ? 0.35F : 0.95F));
                c.rhombus(nx, ny, 14.5F * scale, 14.5F * scale, 0,
                        Ui.alpha(tab.accent(), s == State.LOCKED ? 0.25F : 0.75F));
            }

            c.g.pose().pushPose();
            c.g.pose().translate(nx, ny, 0F);
            c.g.pose().scale(scale, scale, 1F);
            int frame = s == State.OWNED ? 2 : s == State.AVAILABLE ? 1 : 0;
            // Etapa 4.17.1: base do no = encaixe secundario do kit pelo estado (bloqueada, disponivel, comprada, escolhida)
            com.respectcraft.ui.arcane.ArcaneState ks = com.respectcraft.ui.arcane.ArcaneState.of(true, s == State.LOCKED, false,
                    def.id().equals(pending) || equippedSlot >= 0 || chosenFinisher, def == hovered, s == State.OWNED, false);
            if (!ArcaneDraw.on() || !ArcaneDraw.socket(c, ArcaneDraw.Tier.SECONDARY, ks, -12F, -12F, superseded ? 0.55F : 1F)) {
                HoloSurface.accumulate();
                c.g.setColor(1F, 1F, 1F, superseded ? 0.55F * c.alpha : c.alpha);
                c.g.blit(NODE, -13, -13, frame * 26, 0, 26, 26, 78, 26);
                c.g.setColor(1F, 1F, 1F, 1F);
            }
            c.icon(def.icon(), -8F, -8F, 16F, s == State.LOCKED ? 0.38F : superseded ? 0.55F : 1F);
            c.g.pose().popPose();

            // Selo de custo ou de estado (equipada / selecionada / evoluida).
            if (s != State.OWNED) {
                String cost = String.valueOf(def.cost());
                float cx = nx + 9F, cy = ny + 7F;
                c.fill(cx - 1F, cy - 1F, c.font.width(cost) + 4F, 10F, 0xFF06080A);
                c.text(cost, cx + 1F, cy, p.skillPoints() >= def.cost() ? Ui.GOLD : Ui.RED, false);
            } else if (equippedSlot >= 0) {
                String tag = String.valueOf(equippedSlot + 1);
                float cx = nx + 8F, cy = ny - 15F;
                c.fill(cx - 1F, cy - 1F, c.font.width(tag) + 4F, 10F, 0xFF06080A);
                c.text(tag, cx + 1F, cy, HoloStyle.BRIGHT_GOLD, false);
            } else if (chosenFinisher) {
                String tag = "F";
                float cx = nx + 8F, cy = ny - 15F;
                c.fill(cx - 1F, cy - 1F, c.font.width(tag) + 4F, 10F, 0xFF06080A);
                c.text(tag, cx + 1F, cy, HoloStyle.AMETHYST, false);
            } else if (superseded) {
                String tag = "↑";
                float cx = nx + 8F, cy = ny - 15F;
                c.fill(cx - 1F, cy - 1F, c.font.width(tag) + 4F, 10F, 0xFF06080A);
                c.text(tag, cx + 1F, cy, c.muted(), false);
            }
        }
        c.surface.unscissor();
        c.surface.scissor(1F, HEADER + 3F, w - 2F, viewportHeight);
        // quadro da arvore em selo octogonal (Etapa 4.15.1): so o contorno, o fundo ja foi desenhado
        c.card(com.respectcraft.ui.HoloSilhouette.Kind.SEAL, canvasX, canvasY, canvasW, canvasH, 0, 0, Ui.alpha(tab.accent(), 0.45F), tab.accent());

        // regiao do quadro: arrastar move, clicar compra ou equipa/seleciona
        HoloZone zone = c.zone(canvasX, canvasY, canvasW, canvasH);
        float zoneX = c.panelX(0F), zoneY = c.panelY(0F);
        zone.drag = new HoloZone.Drag() {
            @Override public void press(float px, float py) {
                panning = false;
                pressX = px;
                pressY = py;
                pressPanX = panX;
                pressPanY = panY;
            }
            @Override public void move(float px, float py) {
                if (Math.abs(px - pressX) + Math.abs(py - pressY) > 3F) panning = true;
                if (panning) {
                    panX = Mth.clamp(pressPanX + (px - pressX), -gridX * 5F, gridX * 5F);
                    panY = Mth.clamp(pressPanY + (py - pressY), -gridY * 4F, gridY * 4F);
                }
            }
            @Override public void release(float px, float py, boolean click) {
                boolean wasPanning = panning;
                panning = false;
                if (click && !wasPanning) onNodeClick(nodeAt(px - zoneX, py - zoneY, defs), tab, level);
            }
        };

        if (hovered != null) c.tooltip(tooltip(hovered, p, level));

        // dica
        c.stage(since, 3);
        String hint = tr(p.born() ? KEY + "hint" : KEY + "unborn");
        c.text(Ui.fit(c.font, hint, (int) iw), x + 2F, canvasY + canvasH + 4F, p.born() ? c.muted() : HoloStyle.RED, false);
        return viewportHeight;
    }

    private SkillDef hovered(HoloCanvas c, List<SkillDef> defs) {
        if (!c.over(canvasX, canvasY, canvasW, canvasH)) return null;
        for (SkillDef def : defs) {
            if (c.over(nodeX(def) - NODE_SIZE / 2F, nodeY(def) - NODE_SIZE / 2F, NODE_SIZE, NODE_SIZE)) return def;
        }
        return null;
    }

    private SkillDef nodeAt(float x, float y, List<SkillDef> defs) {
        if (x < canvasX || y < canvasY || x >= canvasX + canvasW || y >= canvasY + canvasH) return null;
        for (SkillDef def : defs) {
            if (Math.abs(x - nodeX(def)) <= NODE_SIZE / 2F && Math.abs(y - nodeY(def)) <= NODE_SIZE / 2F) return def;
        }
        return null;
    }

    /** Comprar no disponivel, ou equipar/selecionar no ativo/finalizacao ja comprado. */
    private void onNodeClick(SkillDef def, TreeTab tab, int level) {
        if (def == null) return;
        CharacterProfile p = ProfileClientCache.profile();
        if (p.hasSkill(def.id().toString())) {
            if (def.activeSkillId().isPresent()) {
                int cur = equippedSlotOf(def, p);
                if (cur >= 0) {
                    PacketDistributor.sendToServer(new GameplayNetworking.EquipActiveSkillRequest(cur, GameplayNetworking.EquipActiveSkillRequest.EMPTY));
                } else {
                    int target = 0;
                    List<String> eq = p.elemental().equipped();
                    for (int i = 0; i < ElementLoadout.ACTIVE_SLOTS; i++) {
                        if (eq.get(i).isEmpty()) { target = i; break; }
                    }
                    PacketDistributor.sendToServer(new GameplayNetworking.EquipActiveSkillRequest(target, def.id()));
                }
                Ui.playClick(1.15F);
                return;
            }
            if (def.finisherId().isPresent() && def.isElemental()) {
                boolean selected = def.id().toString().equals(p.elemental().finisher());
                PacketDistributor.sendToServer(new GameplayNetworking.SelectFinisherRequest(
                        selected ? GameplayNetworking.SelectFinisherRequest.EMPTY : def.id()));
                Ui.playClick(1.15F);
                return;
            }
            return;
        }
        String blocker = Skills.purchaseBlocker(def, p, level);
        if (blocker != null) {
            Ui.playClick(0.6F);
            menu.burstOnMain(nodeX(def), nodeY(def) + originY, HoloStyle.RED, 8, 40F);
            return;
        }
        Ui.playClick(1.2F);
        pending = def.id();
        menu.burstOnMain(nodeX(def), nodeY(def) + originY, tab.accent(), 10, 45F);
        PacketDistributor.sendToServer(new GameplayNetworking.SkillPurchaseRequest(def.id()));
    }

    private List<Component> tooltip(SkillDef def, CharacterProfile p, int level) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(def.translationKey()).withStyle(s -> s.withColor(def.accent() & 0xFFFFFF).withBold(true)));
        ChatFormatting kindColor = switch (def.kind()) {
            case PASSIVE -> ChatFormatting.AQUA;
            case ACTIVE -> ChatFormatting.GOLD;
            case FINISHER -> ChatFormatting.LIGHT_PURPLE;
        };
        lines.add(Component.translatable(def.kind().translationKey()).withStyle(kindColor));
        lines.add(Component.translatable(def.translationKey() + ".desc").withStyle(ChatFormatting.GRAY));
        for (SkillEffect effect : def.effects()) lines.add(describe(effect, p));
        if (def.effects().isEmpty()) lines.add(Component.translatable("skilleffect.respectcraft.none").withStyle(ChatFormatting.DARK_GRAY));
        // Etapa 4.16.2: base, atributos, valor efetivo com os atributos atuais, teto, limiares e condicoes. Mesma
        // avaliacao do servidor (ScalingRegistry/ScalingText), sem conta so da interface.
        ScalingContext scaling = ScalingContext.of(p);
        for (ScalingRegistry.Owner owner : ScalingRegistry.linkedTo(def)) {
            lines.add(Component.translatable(owner.kind() == ScalingRegistry.OwnerKind.FINISHER ? KEY + "scaling_finisher"
                    : KEY + "scaling").withStyle(ChatFormatting.DARK_AQUA));
            lines.addAll(ScalingText.describe(owner.scaling(), scaling));
        }
        for (ResourceLocation repId : def.replaces()) {
            SkillDef rep = Skills.get(repId);
            if (rep != null) {
                lines.add(Component.translatable(KEY + "replaces", Component.translatable(rep.translationKey()))
                        .withStyle(ChatFormatting.GOLD));
            }
        }
        SkillDef replacedBy = Skills.replacedBy(def, p);
        if (replacedBy != null) {
            lines.add(Component.translatable(KEY + "replaced_by", Component.translatable(replacedBy.translationKey()))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        State s = state(def, p);
        String blocker = Skills.purchaseBlocker(def, p, level);
        if (s == State.OWNED) {
            lines.add(Component.translatable(KEY + "owned").withStyle(ChatFormatting.GREEN));
            if (def.activeSkillId().isPresent()) {
                int slot = equippedSlotOf(def, p);
                if (slot >= 0) {
                    int cd = ActiveSkillClientCache.remainingSeconds(def.activeSkillId().get());
                    String key = ActiveSkillKeybinds.keyName(slot);
                    lines.add(Component.translatable(KEY + "equipped_slot", slot + 1, key).withStyle(ChatFormatting.YELLOW));
                    if (cd > 0) lines.add(Component.translatable("msg.respectcraft.active_skill.cooldown", cd).withStyle(ChatFormatting.RED));
                } else {
                    lines.add(Component.translatable(KEY + "click_equip").withStyle(ChatFormatting.YELLOW));
                }
            } else if (def.finisherId().isPresent() && def.isElemental()) {
                boolean selected = def.id().toString().equals(p.elemental().finisher());
                lines.add(Component.translatable(selected ? KEY + "finisher_selected" : KEY + "click_select_finisher")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
        } else if (blocker == null) {
            lines.add(Component.translatable(KEY + "buy", def.cost()).withStyle(ChatFormatting.YELLOW));
        } else {
            lines.add(Component.translatable("msg.respectcraft.skill_blocked." + blocker).withStyle(ChatFormatting.RED));
        }
        return lines;
    }

    private static Component describe(SkillEffect e, CharacterProfile p) {
        return switch (e.kind()) {
            case ATTRIBUTE_ADD -> Component.translatable("skilleffect.respectcraft.add", fmt(e.amount()),
                    Component.translatable("attribute.name." + attributePath(e.target()))).withStyle(ChatFormatting.BLUE);
            case ATTRIBUTE_MULTIPLY -> Component.translatable("skilleffect.respectcraft.multiply", Math.round(e.amount() * 100),
                    Component.translatable("attribute.name." + attributePath(e.target()))).withStyle(ChatFormatting.BLUE);
            case FINISHER -> Component.translatable("skilleffect.respectcraft.finisher",
                    Component.translatable("finisher." + e.target().replace(':', '.'))).withStyle(ChatFormatting.LIGHT_PURPLE);
            case VISUAL_FX -> Component.translatable("skilleffect.respectcraft.visual_fx").withStyle(ChatFormatting.DARK_AQUA);
            case PASSIVE -> {
                Component name = Component.translatable("passive." + e.target().replace(':', '.').replace('/', '.'));
                // Passiva escalada: a intensidade e so um seletor; os numeros aparecem na secao de escala.
                boolean scaled = e.passiveId().map(id -> !ScalingRegistry.get(ScalingRegistry.OwnerKind.PASSIVE, id).isEmpty()).orElse(false);
                yield (scaled ? Component.translatable("skilleffect.respectcraft.passive_scaled", name)
                        : Component.translatable("skilleffect.respectcraft.passive", name, Math.round(e.amount() * 100)))
                        .withStyle(ChatFormatting.AQUA);
            }
            case ACTIVE_SKILL -> {
                ActiveSkillDef active = e.activeSkillId().map(ActiveSkills::get).orElse(null);
                int cdTicks = active == null ? 0 : active.cooldownTicks(ScalingRegistry.values(ScalingRegistry.OwnerKind.ACTIVE,
                        active.id(), ScalingContext.of(p)));
                int cdSec = active == null ? 0 : Math.max(1, (cdTicks + 19) / 20);
                yield Component.translatable("skilleffect.respectcraft.active_skill",
                        Component.translatable("activeskill." + e.target().replace(':', '.').replace('/', '.')),
                        cdSec).withStyle(ChatFormatting.GOLD);
            }
        };
    }

    private static String attributePath(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? id : rl.getPath();
    }

    private static String fmt(double value) {
        return value == Math.rint(value) ? String.valueOf((int) value) : String.valueOf(value);
    }

    /** Linha grossa (retangulo girado) com a opacidade da revelacao. */
    private static void line(HoloCanvas c, float x1, float y1, float x2, float y2, float thickness, int argb) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.01F) return;
        c.g.pose().pushPose();
        c.g.pose().translate(x1, y1, 0F);
        c.g.pose().mulPose(com.mojang.math.Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        c.fill(0F, -thickness / 2F, len, thickness, argb);
        c.g.pose().popPose();
    }

    /** Fundo do ramo repetido (o recorte ja foi feito na superficie). */
    private static void tile(HoloCanvas c, ResourceLocation tex, float x, float y, float w, float h, int size, float offX, float offY) {
        HoloSurface.accumulate();
        c.g.setColor(0.55F, 0.7F, 0.8F, 0.55F * c.alpha);
        float startX = x - Math.floorMod(Math.round(offX), size);
        float startY = y - Math.floorMod(Math.round(offY), size);
        for (float ty = startY; ty < y + h; ty += size) {
            for (float tx = startX; tx < x + w; tx += size) {
                c.g.blit(tex, Math.round(tx), Math.round(ty), 0, 0, size, size, size, size);
            }
        }
        c.g.setColor(1F, 1F, 1F, 1F);
    }
}
