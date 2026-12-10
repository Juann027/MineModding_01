package com.respectcraft.client.rifter;

import com.mojang.blaze3d.platform.InputConstants;
import com.respectcraft.client.holo.HoloConfig;
import com.respectcraft.client.rifter.RifterUiKit.Element;
import com.respectcraft.client.rifter.RifterUiKit.Layout;
import com.respectcraft.client.ui.RespectScreen;
import com.respectcraft.network.RifterClientCache;
import com.respectcraft.network.RifterNetworking;
import com.respectcraft.network.RifterNetworking.Snapshot;
import com.respectcraft.network.RifterNetworking.View;
import com.respectcraft.rifter.RiftSession;
import com.respectcraft.rifter.RifterService;
import com.respectcraft.rifter.destination.DestinationCodes;
import com.respectcraft.rifter.destination.RifterDestination;
import com.respectcraft.rifter.menu.DimensionRifterMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client only: the Dimension Rifter's own screen (Dimension Rifter Phase 1), opened by right-clicking the workstation.
 * It is <b>not</b> part of the K menu. Four sections (Navigation, Discovery, Journal, Authorization) drawn entirely from
 * the Arcane Dimensional UI kit ({@link RifterUiKit}: layouts at 384×240, compact 320×240 below the standard width,
 * centred at integer logical pixels, so every GUI scale gets crisp nearest sampling).
 *
 * <p>The screen only presents the server's per-player {@link Snapshot} and sends intents; it never decides travel,
 * discovery or authorization. Unknown data is written as "Unknown" (never invented). Keyboard: Tab/Shift+Tab focus,
 * Enter/Space activate, 1–4 sections, ←/→ destinations, ↑/↓ journal, F favourite, Ctrl+V paste in the code field,
 * Esc/inventory closes. Reduced motion (K menu Display setting) swaps loops for their still sprites. No shaders.
 */
public class DimensionRifterScreen extends RespectScreen implements MenuAccess<DimensionRifterMenu> {
    enum Section {
        NAVIGATION("navigation"), DISCOVERY("discovery"), JOURNAL("journal"), AUTHORIZATION("authorization");
        final String id;
        Section(String id) { this.id = id; }
    }

    enum Filter { ALL, FAVORITES, VISITED, AVAILABLE, LOCKED }

    /** A focusable/clickable control of the current frame (layout coordinates). */
    record Control(Element e, Runnable action, boolean enabled, Component name, @Nullable EditBox box) {}

    record Tip(int x, int y, int w, int h, List<Component> lines) {}

    private static final int CARD_STEP = 33;
    private static final int REFRESH_TICKS = 100;
    private static final int OK_COLOR = 0xFF8CECE5, BAD_COLOR = 0xFFFF85A9, MUTED = 0xFFAABBCC, GOLD = 0xFFE2BD80, VIOLET = 0xFFC4A1F2;

    private final DimensionRifterMenu menu;
    private Section section = Section.NAVIGATION;
    private String selected = "";
    private Filter filter = Filter.ALL;
    private double scroll;
    private boolean draggingThumb;
    private int focus = -1;
    private Layout layout;
    private boolean compact;
    private int ox, oy;
    private EditBox search, code, seedBox;
    // Material Resonance (Phase 2): virtual selection over the player's inventory; nothing ever moves into the Rifter.
    private boolean resonanceMode;
    private final java.util.LinkedHashMap<Item, Integer> picks = new java.util.LinkedHashMap<>();
    private double materialScroll;
    private int previewDue = -1, previewSentRevision = -1;
    private long confirmUntil;
    private Component resonanceMessage;
    private boolean resonanceOk;
    private String lastResonanceId = "";
    private static final int ROW = 18, LIST_TOP = 96, LIST_BOTTOM = 186, LINE_TOP = 112, LINE_H = 10, LINES = 5;
    private final List<Control> controls = new ArrayList<>();
    private final List<Tip> tips = new ArrayList<>();
    private Component message = Component.empty();
    private boolean messageOk = true;
    private Component scanMessage, authMessage;
    @Nullable private Boolean authOk;
    private String lastScanId = "";
    private String lastAuthId = "";
    private long scanAt, authAt, openedAt;
    private int lastRefresh;
    private int pressedFrame = -1;
    private String pressedKey = "";

    public DimensionRifterScreen(DimensionRifterMenu menu, Inventory inventory, Component title) {
        super(title);
        this.menu = menu;
    }

    @Override public DimensionRifterMenu getMenu() { return menu; }

    @Override
    protected void init() {
        super.init();
        openedAt = System.currentTimeMillis();
        String keepSearch = search == null ? "" : search.getValue();
        String keepCode = code == null ? "" : code.getValue();
        search = new EditBox(font, 0, 0, 10, 10, Component.translatable("rifter.ui.search"));
        search.setBordered(false);
        search.setMaxLength(32);
        search.setTextColor(0xF4E6CF);
        search.setHint(Component.translatable("rifter.ui.search_hint").withStyle(ChatFormatting.DARK_GRAY));
        search.setValue(keepSearch);
        search.setResponder(s -> scroll = 0);
        code = new EditBox(font, 0, 0, 10, 10, Component.translatable("rifter.ui.code"));
        code.setBordered(false);
        code.setMaxLength(DestinationCodes.MAX_INPUT);
        code.setTextColor(0xF4E6CF);
        code.setHint(Component.literal("XXXX–XXXX").withStyle(ChatFormatting.DARK_GRAY));
        code.setFilter(s -> s.chars().allMatch(c -> c < 128 && (Character.isLetterOrDigit(c) || "-_. /".indexOf(c) >= 0)));
        code.setValue(keepCode);
        String keepSeed = seedBox == null ? "" : seedBox.getValue();
        seedBox = new EditBox(font, 0, 0, 10, 10, Component.translatable("rifter.resonance.gui.seed"));
        seedBox.setBordered(false);
        seedBox.setMaxLength(DestinationCodes.MAX_INPUT);
        seedBox.setTextColor(0xF4E6CF);
        seedBox.setHint(Component.translatable("rifter.resonance.gui.seed.hint").withStyle(ChatFormatting.DARK_GRAY));
        seedBox.setFilter(s -> s.chars().allMatch(c -> c < 128 && (Character.isLetterOrDigit(c) || "-_. /".indexOf(c) >= 0)));
        seedBox.setValue(keepSeed);
        seedBox.setResponder(s -> schedulePreview());
        addWidget(search);
        addWidget(code);
        addWidget(seedBox);
        relayout();
    }

    private void relayout() {
        compact = width < 384;
        layout = RifterUiKit.layout(section.id, compact);
        int lw = layout == null ? 320 : layout.width(), lh = layout == null ? 240 : layout.height();
        ox = Math.max(0, (width - lw) / 2);
        oy = Math.max(0, (height - lh) / 2);
        placeBox(search, section == Section.JOURNAL ? el("search_text") : null);
        placeBox(code, section == Section.AUTHORIZATION ? el("code_value") : null);
        placeBox(seedBox, section == Section.DISCOVERY && resonanceMode ? seedRect(true) : null);
    }

    private void placeBox(EditBox box, @Nullable Element e) {
        box.visible = e != null;
        box.active = e != null;
        if (e == null) {
            if (getFocused() == box) setFocused(null);
            return;
        }
        box.setX(ox + e.x());
        box.setY(oy + e.y() + Math.max(0, (e.h() - 8) / 2));
        box.setWidth(e.w());
        box.setHeight(e.h());
    }

    @Nullable private Element el(String key) { return layout == null ? null : layout.get(key); }

    // ---- data -----------------------------------------------------------------------------------------------------

    @Nullable private Snapshot snap() {
        Snapshot s = RifterClientCache.snapshot();
        return s != null && s.pos().equals(menu.pos()) ? s : null;
    }

    private List<View> navigable(Snapshot s) {
        List<View> out = new ArrayList<>();
        for (View v : s.entries()) if (!v.has(RifterNetworking.F_MASKED)) out.add(v);
        return out;
    }

    @Nullable private View selectedView(Snapshot s) {
        List<View> nav = navigable(s);
        for (View v : s.entries()) if (v.id().equals(selected)) return v;
        View pick = null;
        for (View v : nav) {
            if (v.availability() == RifterService.Availability.AVAILABLE.ordinal()) { pick = v; break; }
            if (pick == null && !v.has(RifterNetworking.F_HERE)) pick = v;
        }
        if (pick == null && !nav.isEmpty()) pick = nav.get(0);
        if (pick != null) selected = pick.id();
        return pick;
    }

    @Nullable private View find(Snapshot s, String id) {
        for (View v : s.entries()) if (v.id().equals(id)) return v;
        return null;
    }

    private List<View> journalList(Snapshot s) {
        String q = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        List<View> out = new ArrayList<>();
        for (View v : s.entries()) {
            boolean masked = v.has(RifterNetworking.F_MASKED);
            boolean ok = switch (filter) {
                case ALL -> true;
                case FAVORITES -> v.has(RifterNetworking.F_FAVORITE);
                case VISITED -> v.has(RifterNetworking.F_VISITED);
                case AVAILABLE -> v.availability() == RifterService.Availability.AVAILABLE.ordinal();
                case LOCKED -> !masked && v.availability() == RifterService.Availability.LOCKED.ordinal();
            };
            if (!ok) continue;
            if (!q.isEmpty() && !v.name().getString().toLowerCase(Locale.ROOT).contains(q)
                    && !v.code().toLowerCase(Locale.ROOT).replace("-", "").contains(q.replace("-", ""))) continue;
            out.add(v);
        }
        return out;
    }

    private boolean own(Snapshot s) { return s.status() == 1; }

    private RiftSession.Kind kind(Snapshot s) {
        RiftSession.Kind[] all = RiftSession.Kind.values();
        return own(s) || s.session() != 0 ? all[Mth.clamp(s.session(), 0, all.length - 1)] : RiftSession.Kind.NONE;
    }

    private RiftSession.Stage stage(Snapshot s) {
        RiftSession.Stage[] all = RiftSession.Stage.values();
        return all[Mth.clamp(s.stage(), 0, all.length - 1)];
    }

    private double stageProgress(Snapshot s) {
        if (s.stageTicks() <= 0) return -1;
        return Mth.clamp((System.currentTimeMillis() - RifterClientCache.snapshotAt()) / (s.stageTicks() * 50.0), 0, 1);
    }

    private static RifterService.Availability availability(View v) {
        RifterService.Availability[] all = RifterService.Availability.values();
        return all[Mth.clamp(v.availability(), 0, all.length - 1)];
    }

    private static Component kindLabel(View v) {
        RifterDestination.Kind[] all = RifterDestination.Kind.values();
        String k = all[Mth.clamp(v.kind(), 0, all.length - 1)].name().toLowerCase(Locale.ROOT);
        Component c = Component.translatable("rifter.kind." + k);
        if (v.has(RifterNetworking.F_DEV)) c = Component.translatable("rifter.ui.dev_suffix", c);
        return c;
    }

    private static Component orUnknown(Component c) { return c.getString().isEmpty() ? Component.translatable("rifter.unknown") : c; }

    private int count(Item item) {
        Player p = minecraft == null ? null : minecraft.player;
        if (p == null) return 0;
        int n = 0;
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(item)) n += st.getCount();
        }
        return n;
    }

    // ---- lifecycle --------------------------------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        if (ticks - lastRefresh >= REFRESH_TICKS) {
            lastRefresh = ticks;
            send(RifterNetworking.ACTION_REFRESH, "");
        }
        RifterNetworking.Result r;
        while ((r = RifterClientCache.pollResult()) != null) {
            message = r.message();
            messageOk = r.ok();
            long now = System.currentTimeMillis();
            switch (r.kind()) {
                case RifterNetworking.RESULT_SCAN -> {
                    scanMessage = r.message();
                    if (r.ok()) lastScanId = r.destination();
                    scanAt = now;
                }
                case RifterNetworking.RESULT_RESONANCE -> {
                    resonanceMessage = r.message();
                    resonanceOk = r.ok();
                    if (r.ok()) {
                        lastResonanceId = r.destination();
                        picks.clear();
                        schedulePreview();
                    }
                }
                case RifterNetworking.RESULT_AUTHORIZE -> {
                    authMessage = r.message();
                    authOk = r.ok();
                    authAt = now;
                    if (!r.destination().isEmpty()) lastAuthId = r.destination();
                }
                default -> { }
            }
            narrate(r.message());
        }
        tickResonance();
    }

    private void tickResonance() {
        if (previewDue >= 0 && ticks >= previewDue) {
            previewDue = -1;
            List<RifterNetworking.Pick> list = new ArrayList<>();
            for (var e : picks.entrySet()) list.add(new RifterNetworking.Pick(BuiltInRegistries.ITEM.getKey(e.getKey()).toString(), e.getValue()));
            PacketDistributor.sendToServer(new RifterNetworking.ResonanceRequest(menu.pos(), RifterNetworking.RESONANCE_PREVIEW,
                    seedBox == null ? "" : seedBox.getValue(), list));
            previewSentRevision = RifterClientCache.previewRevision();
        }
    }

    private void schedulePreview() {
        previewDue = ticks + 6;
        confirmUntil = 0;
    }

    @Override
    public void onClose() {
        if (minecraft != null && minecraft.player != null) minecraft.player.closeContainer();
        else super.onClose();
    }

    private void send(int action, String arg) {
        PacketDistributor.sendToServer(new RifterNetworking.Request(menu.pos(), action, arg.length() > RifterNetworking.MAX_ARG
                ? arg.substring(0, RifterNetworking.MAX_ARG) : arg));
    }

    private void click() {
        if (minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private void narrate(Component c) {
        if (minecraft != null && minecraft.getNarrator().isActive() && !c.getString().isEmpty()) minecraft.getNarrator().sayNow(c);
    }

    private void setSection(Section s) {
        if (section == s) return;
        section = s;
        focus = -1;
        relayout();
        narrate(Component.translatable("rifter.tab." + s.id));
    }

    private boolean reduced() { return HoloConfig.reducedMotion(); }

    // ---- render -----------------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        relayout();
        controls.clear();
        tips.clear();
        Snapshot s = snap();
        if (layout == null || !RifterUiKit.ready()) {
            renderFallback(g, s);
            return;
        }
        int lx = mouseX - ox, ly = mouseY - oy;
        g.pose().pushPose();
        g.pose().translate(ox, oy, 0);
        drawShell(g, s, lx, ly);
        if (s == null) {
            Element d = el("details") != null ? el("details") : el("list_panel");
            RifterDraw.text(g, font, d, Component.translatable("rifter.ui.connecting"), MUTED);
        } else {
            switch (section) {
                case NAVIGATION -> drawNavigation(g, s, lx, ly);
                case DISCOVERY -> drawDiscovery(g, s, lx, ly);
                case JOURNAL -> drawJournal(g, s, lx, ly);
                case AUTHORIZATION -> drawAuthorization(g, s, lx, ly);
            }
        }
        drawFocus(g);
        g.pose().popPose();
        search.render(g, mouseX, mouseY, partialTick);
        code.render(g, mouseX, mouseY, partialTick);
        seedBox.render(g, mouseX, mouseY, partialTick);
        drawTooltip(g, lx, ly, mouseX, mouseY);
    }

    @Override
    protected void renderContent(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    private void renderFallback(GuiGraphics g, @Nullable Snapshot s) {
        int w = 320, h = 120, x = (width - w) / 2, y = (height - h) / 2;
        g.fill(x, y, x + w, y + h, 0xF0141018);
        g.renderOutline(x, y, w, h, 0xFFB08D57);
        g.drawCenteredString(font, title, width / 2, y + 10, 0xF4E6CF);
        g.drawCenteredString(font, Component.translatable("rifter.ui.kit_missing"), width / 2, y + 40, 0xFF85A9);
        if (s == null) g.drawCenteredString(font, Component.translatable("rifter.ui.connecting"), width / 2, y + 60, 0xAABBCC);
    }

    /** Button-like element: sprite variant by state, registers the control and its tooltip. */
    private void button(GuiGraphics g, String key, String assetBase, boolean enabled, boolean selected, int lx, int ly,
                        Component name, @Nullable Component tip, Runnable action) {
        Element e = el(key);
        if (e == null) return;
        int index = controls.size();
        boolean hover = e.contains(lx, ly);
        boolean pressed = enabled && hover && pressedKey.equals(key) && pressedFrame >= 0;
        boolean focused = focus == index;
        String variant = !enabled ? "disabled" : pressed ? "pressed" : selected ? "selected" : hover || focused ? "hovered" : "normal";
        if (!RifterDraw.element(g, e, assetBase + "_" + variant)) RifterDraw.element(g, e);
        controls.add(new Control(e, action, enabled, name, null));
        List<Component> lines = new ArrayList<>();
        lines.add(name);
        if (tip != null && !tip.getString().isEmpty()) lines.add(tip.copy().withStyle(ChatFormatting.GRAY));
        tips.add(new Tip(e.x(), e.y(), e.w(), e.h(), lines));
    }

    /** Text element with the full text offered as a tooltip when it had to be cut. */
    private void text(GuiGraphics g, String key, Component c) { text(g, key, c, null); }

    private void text(GuiGraphics g, String key, Component c, @Nullable Integer color) {
        Element e = el(key);
        if (e == null) return;
        boolean cut = RifterDraw.text(g, font, e, c, color == null ? e.color() : color);
        if (cut) tips.add(new Tip(e.x(), e.y(), e.w(), e.h(), List.of(c)));
    }

    private void tip(String key, Component... lines) {
        Element e = el(key);
        if (e != null) tips.add(new Tip(e.x(), e.y(), e.w(), e.h(), List.of(lines)));
    }

    private void drawShell(GuiGraphics g, @Nullable Snapshot s, int lx, int ly) {
        for (String k : new String[]{"window", "corner_0", "corner_1", "corner_2", "corner_3", "header", "crest"}) RifterDraw.element(g, el(k));
        text(g, "title", title);
        button(g, "close", "buttons/toggle", true, false, lx, ly, Component.translatable("rifter.ui.close"), null, this::onClose);
        RifterDraw.element(g, el("close_glyph"));
        RifterDraw.element(g, el("tabs_background"));
        for (Section sec : Section.values()) {
            Component name = Component.translatable("rifter.tab." + sec.id);
            button(g, "tab_" + sec.id, "tabs/navigation", true, sec == section, lx, ly, name,
                    Component.translatable("rifter.tab." + sec.id + ".tip"), () -> setSection(sec));
            RifterDraw.element(g, el("tab_icon_" + sec.id));
            text(g, "tab_text_" + sec.id, name);
        }
        RifterDraw.element(g, el("footer"));
        Element ri = el("return_icon"), rt = el("return_destination");
        if (ri != null && rt != null && s != null) {
            boolean can = s.canReturn() && s.session() == 0 && s.status() != 2 && !s.cooldown();
            Element region = new Element("return", ri.x() - 2, ri.y() - 1, rt.x() + rt.w() - ri.x() + 3, 19, null, false, "left",
                    0, false, false, false, null, true);
            int idx = controls.size();
            boolean hover = region.contains(lx, ly) && can;
            String variant = !s.canReturn() ? null : !can ? "disabled" : hover || focus == idx ? "hovered" : "normal";
            if (variant != null) RifterDraw.sprite(g, "buttons/return_" + variant, region.x(), region.y(), region.w(), region.h());
            controls.add(new Control(region, () -> send(RifterNetworking.ACTION_RETURN, ""), can, Component.translatable("rifter.ui.return"), null));
            Component label = s.canReturn() ? Component.translatable("rifter.ui.return_to", s.returnLabel())
                    : Component.translatable("rifter.ui.return_none");
            tips.add(new Tip(region.x(), region.y(), region.w(), region.h(), List.of(Component.translatable("rifter.ui.return"),
                    Component.translatable(s.canReturn() ? "rifter.ui.return.tip" : "rifter.ui.return_none.tip").withStyle(ChatFormatting.GRAY))));
            RifterDraw.element(g, ri);
            text(g, "return_destination", label);
        } else {
            RifterDraw.element(g, ri);
        }
        RifterDraw.element(g, el("current_icon"));
        text(g, "current_dimension", s == null ? Component.translatable("rifter.unknown") : Component.translatable("rifter.ui.current", s.current()));
    }

    private void scissor(GuiGraphics g, @Nullable Element e) {
        if (e != null) g.enableScissor(ox + e.x(), oy + e.y(), ox + e.x() + e.w(), oy + e.y() + e.h());
    }

    private String asset(String wanted, String fallback) { return RifterUiKit.sprite(wanted) != null ? wanted : fallback; }

    /** Viewport: sky, grid, orbit, subject, optional animation; everything clipped to the sky window. */
    private void viewport(GuiGraphics g, @Nullable String sky, @Nullable String subject, @Nullable String fx, long fxElapsed) {
        RifterDraw.element(g, el("viewport"));
        Element skyEl = el("sky");
        scissor(g, skyEl);
        if (skyEl != null) RifterDraw.element(g, skyEl, sky == null ? skyEl.asset() : asset(sky, skyEl.asset()));
        RifterDraw.element(g, el("grid"));
        RifterDraw.element(g, el("orbit"));
        Element sub = el("subject");
        if (sub != null) {
            int bob = reduced() ? 0 : Math.round((float) Math.sin((System.currentTimeMillis() - openedAt) / 900.0) * 1.5F);
            RifterDraw.sprite(g, subject == null ? sub.asset() : asset(subject, "destinations/unknown"), sub.x(), sub.y() + bob, sub.w(), sub.h());
            if (fx != null) {
                Element f = el("fx");
                int fx0 = f != null ? f.x() : sub.x() + (sub.w() - 64) / 2, fy0 = f != null ? f.y() : sub.y() + (sub.h() - 64) / 2;
                RifterDraw.animation(g, fx, fx0, fy0, 64, 64, fxElapsed, reduced());
            }
        }
        if (skyEl != null) g.disableScissor();
    }

    // ---- Navigation -------------------------------------------------------------------------------------------------

    private void cycle(Snapshot s, int dir) {
        List<View> nav = navigable(s);
        if (nav.isEmpty()) return;
        int i = 0;
        for (int k = 0; k < nav.size(); k++) if (nav.get(k).id().equals(selected)) i = k;
        selected = nav.get(Math.floorMod(i + dir, nav.size())).id();
        View v = find(s, selected);
        if (v != null) narrate(v.name());
    }

    private void drawNavigation(GuiGraphics g, Snapshot s, int lx, int ly) {
        View v = selectedView(s);
        boolean mine = own(s);
        RiftSession.Kind kind = kind(s);
        RiftSession.Stage stage = stage(s);
        boolean traveling = mine && (kind == RiftSession.Kind.TRAVEL || kind == RiftSession.Kind.RETURN);
        String fx = null;
        if (traveling) fx = switch (stage) {
            case PREPARING -> "travel_preparation";
            case GRANTED -> "dimensional_synchronization";
            case OPENING -> "pulsating_rift";
            default -> null;
        };
        else if (v != null && v.has(RifterNetworking.F_HERE)) fx = "active_connection";
        viewport(g, v == null ? null : v.sky(), v == null ? null : v.art(), fx, System.currentTimeMillis() - RifterClientCache.snapshotAt());
        Element sky = el("sky");
        if (sky != null) tips.add(new Tip(sky.x(), sky.y(), sky.w(), sky.h(), List.of(Component.translatable("rifter.ui.viewport.tip"))));
        text(g, "chart_label", Component.translatable("rifter.ui.chart_label"));
        Component status;
        int statusColor;
        if (traveling) {
            status = Component.translatable("rifter.stage." + stage.name().toLowerCase(Locale.ROOT));
            statusColor = VIOLET;
        } else if (s.status() == 2) {
            status = Component.translatable("rifter.error.in_use");
            statusColor = BAD_COLOR;
        } else if (!message.getString().isEmpty()) {
            status = message;
            statusColor = messageOk ? OK_COLOR : BAD_COLOR;
        } else if (v != null) {
            status = v.reason();
            statusColor = availability(v) == RifterService.Availability.AVAILABLE ? OK_COLOR : GOLD;
        } else {
            status = Component.translatable("rifter.ui.no_destinations");
            statusColor = MUTED;
        }
        text(g, "chart_status", status, statusColor);
        RifterDraw.element(g, el("details"));
        if (v == null) {
            text(g, "selected_destination", Component.translatable("rifter.ui.no_destinations"));
            return;
        }
        text(g, "selected_destination", v.name());
        text(g, "destination_category", kindLabel(v));
        if (!v.description().getString().isEmpty()) tip("selected_destination", v.name(), v.description().copy().withStyle(ChatFormatting.GRAY));
        RifterDraw.element(g, el("temperature_icon"));
        text(g, "temperature", orUnknown(v.temperature()));
        tip("temperature_icon", Component.translatable("rifter.env.temperature"));
        RifterDraw.element(g, el("gravity_icon"));
        text(g, "gravity", orUnknown(v.gravity()));
        tip("gravity_icon", Component.translatable("rifter.env.gravity"));
        RifterDraw.element(g, el("atmosphere_icon"));
        text(g, "atmosphere", orUnknown(v.atmosphere()));
        tip("atmosphere_icon", Component.translatable("rifter.env.atmosphere"));
        meter(g, "stability", v.stability(), "rifter.env.stability");
        meter(g, "danger", v.danger(), "rifter.env.danger");
        keySlot(g, v, "key_slot", "empty_key");
        Component req = v.requirements().isEmpty() ? Component.translatable("rifter.ui.no_requirements") : v.requirements().get(0).text();
        // The server's verdict first: an "any" requirement is met with some alternatives unmet (Phase 2.1 fix: it was red).
        RifterService.Availability av = availability(v);
        int reqColor = v.requirements().isEmpty() || av == RifterService.Availability.AVAILABLE
                || v.requirements().stream().allMatch(r -> r.state() == 1) ? OK_COLOR
                : v.requirements().stream().anyMatch(r -> r.state() == 2) ? GOLD : BAD_COLOR;
        text(g, "requirement", req, reqColor);
        if (v.requirements().size() > 1) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("rifter.ui.requirements"));
            for (RifterNetworking.Req r : v.requirements()) lines.add(reqLine(r));
            tip("requirement", lines.toArray(Component[]::new));
        }
        boolean cancel = traveling && stage != RiftSession.Stage.OPENING;
        boolean can = cancel || (availability(v) == RifterService.Availability.AVAILABLE && s.session() == 0 && s.status() != 2 && !s.cooldown());
        Component label = cancel ? Component.translatable("rifter.ui.abort") : traveling ? Component.translatable("rifter.stage.opening")
                : s.cooldown() && availability(v) == RifterService.Availability.AVAILABLE ? Component.translatable("rifter.ui.cooldown")
                : Component.translatable("rifter.availability.short." + availability(v).name().toLowerCase(Locale.ROOT));
        String id = v.id();
        button(g, "travel", "buttons/travel", can, false, lx, ly, cancel ? Component.translatable("rifter.ui.abort") : Component.translatable("rifter.ui.travel"),
                cancel ? Component.translatable("rifter.ui.abort.tip") : v.reason(),
                () -> send(cancel ? RifterNetworking.ACTION_CANCEL : RifterNetworking.ACTION_TRAVEL, cancel ? "" : id));
        RifterDraw.element(g, el("travel_icon"));
        text(g, "travel_text", label);
    }

    private static Component reqLine(RifterNetworking.Req r) {
        ChatFormatting f = r.state() == 1 ? ChatFormatting.AQUA : r.state() == 2 ? ChatFormatting.GOLD : ChatFormatting.RED;
        String mark = r.state() == 1 ? "✔ " : r.state() == 2 ? "? " : "✘ ";
        return Component.literal(mark).append(r.text()).withStyle(f);
    }

    private void meter(GuiGraphics g, String key, int value, String labelKey) {
        Component label = value < 0 ? Component.translatable("rifter.env.meter_unknown", Component.translatable(labelKey))
                : Component.translatable("rifter.env.meter", Component.translatable(labelKey), value);
        text(g, key, label);
        RifterDraw.element(g, el(key + "_track"));
        if (value >= 0) RifterDraw.fill(g, el(key + "_fill"), value / 100.0);
        Element t = el(key + "_track");
        if (t != null) tips.add(new Tip(t.x(), t.y(), t.w(), t.h(), List.of(label,
                Component.translatable(value < 0 ? "rifter.env.meter_unknown.tip" : labelKey + ".tip").withStyle(ChatFormatting.GRAY))));
    }

    /** Slot showing the destination's item requirement from the player's inventory (never moved into the Rifter). */
    private void keySlot(GuiGraphics g, View v, String slotKey, String emptyKey) {
        Element slot = el(slotKey);
        if (slot == null) return;
        Item item = Items.AIR;
        if (!v.keyItem().isEmpty()) {
            ResourceLocation id = ResourceLocation.tryParse(v.keyItem());
            if (id != null) item = BuiltInRegistries.ITEM.get(id);
        }
        int have = item == Items.AIR ? 0 : count(item);
        RifterDraw.element(g, slot, item != Items.AIR && have > 0 ? "slots/active" : slot.asset());
        Element empty = el(emptyKey);
        if (item != Items.AIR && have > 0) {
            ItemStack st = new ItemStack(item, Math.min(have, 99));
            int ix = slot.x() + (slot.w() - 16) / 2, iy = slot.y() + (slot.h() - 16) / 2;
            g.renderItem(st, ix, iy);
            g.renderItemDecorations(font, st, ix, iy);
        } else {
            RifterDraw.element(g, empty);
        }
        List<Component> lines = new ArrayList<>();
        if (item == Items.AIR) {
            lines.add(Component.translatable("rifter.ui.key_slot"));
            lines.add(Component.translatable("rifter.ui.key_slot.none").withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(new ItemStack(item).getHoverName());
            lines.add(Component.translatable(have > 0 ? "rifter.ui.key_slot.have" : "rifter.ui.key_slot.missing", have)
                    .withStyle(have > 0 ? ChatFormatting.AQUA : ChatFormatting.RED));
            lines.add(Component.translatable("rifter.ui.key_slot.inventory").withStyle(ChatFormatting.DARK_GRAY));
        }
        tips.add(new Tip(slot.x(), slot.y(), slot.w(), slot.h(), lines));
    }

    // ---- Discovery --------------------------------------------------------------------------------------------------

    private void drawDiscovery(GuiGraphics g, Snapshot s, int lx, int ly) {
        if (resonanceMode) {
            drawResonance(g, s, lx, ly);
            return;
        }
        boolean scanning = own(s) && kind(s) == RiftSession.Kind.SCAN;
        View found = lastScanId.isEmpty() ? null : find(s, lastScanId);
        long now = System.currentTimeMillis();
        String fx;
        long elapsed;
        if (scanning) {
            fx = "rotating_scanner";
            elapsed = now - RifterClientCache.snapshotAt();
        } else if (scanMessage != null && now - scanAt < 2000) {
            fx = found != null ? "destination_discovery" : "connection_interruption";
            elapsed = now - scanAt;
        } else {
            fx = "rotating_scanner";
            elapsed = 0;
        }
        // Idle scanner: still frame (no motion while nothing is happening).
        boolean idle = !scanning && (scanMessage == null || now - scanAt >= 2000);
        viewport(g, null, scanning || found == null ? "destinations/unknown" : found.art(), idle ? null : fx, elapsed);
        if (idle) {
            Element f = el("fx");
            RifterUiKit.Animation a = RifterUiKit.animation("rotating_scanner");
            if (f != null && a != null && a.still() != null) RifterDraw.sprite(g, a.still(), f.x(), f.y(), f.w(), f.h());
        }
        text(g, "scanner_label", Component.translatable("rifter.ui.scanner_label"));
        Component sig = scanning ? Component.translatable("rifter.ui.signal_resolving")
                : found != null ? found.name() : Component.translatable("rifter.ui.signal_none");
        text(g, "signature", sig);
        RifterDraw.element(g, el("details"));
        modeToggle(g, lx, ly);
        double p = scanning ? Math.max(0, stageProgress(s)) : found != null && scanMessage != null ? 1 : 0;
        text(g, "scan_progress_text", scanning ? Component.translatable("rifter.ui.scan_progress", (int) Math.round(p * 100))
                : found != null ? Component.translatable("rifter.ui.scan_resolved") : Component.translatable("rifter.ui.scan_idle"));
        RifterDraw.element(g, el("scan_progress_track"));
        RifterDraw.fill(g, el("scan_progress_fill"), p);
        if (found != null && !scanning) {
            text(g, "environment", Component.translatable("rifter.ui.labeled", Component.translatable("rifter.env.atmosphere"), orUnknown(found.atmosphere())));
            text(g, "stability", found.stability() < 0 ? Component.translatable("rifter.env.meter_unknown", Component.translatable("rifter.env.stability"))
                    : Component.translatable("rifter.env.meter", Component.translatable("rifter.env.stability"), found.stability()));
            text(g, "danger", found.danger() < 0 ? Component.translatable("rifter.env.meter_unknown", Component.translatable("rifter.env.danger"))
                    : Component.translatable("rifter.env.meter", Component.translatable("rifter.env.danger"), found.danger()));
            if (!found.summary().getString().isEmpty()) tip("environment", found.summary());
        } else {
            text(g, "environment", Component.translatable("rifter.ui.labeled", Component.translatable("rifter.env.atmosphere"), Component.translatable("rifter.unknown")));
            text(g, "stability", Component.translatable("rifter.env.meter_unknown", Component.translatable("rifter.env.stability")));
            text(g, "danger", Component.translatable("rifter.env.meter_unknown", Component.translatable("rifter.env.danger")));
        }
        Component result = scanMessage != null ? scanMessage : Component.translatable("rifter.ui.scans_done", s.scans());
        text(g, "result", result);
        boolean can = s.session() == 0 && s.status() != 2;
        button(g, "scan", "buttons/discovery", can, scanning, lx, ly, Component.translatable("rifter.ui.scan"),
                Component.translatable("rifter.ui.scan.tip"), () -> send(RifterNetworking.ACTION_SCAN, ""));
        RifterDraw.element(g, el("scan_icon"));
        text(g, "scan_text", Component.translatable(scanning ? "rifter.ui.scanning" : "rifter.ui.scan"));
    }

    // ---- Discovery: Material Resonance (Phase 2) ----------------------------------------------------------------------

    /** One material row: the item the player would insert, its definition and how many they carry. */
    record MaterialRow(Item item, RifterNetworking.MaterialView material, int have) {}

    private static Element rect(String key, int x, int y, int w, int h, String align) {
        return new Element(key, x, y, w, h, null, true, align, 0xFFF4E6CF, false, false, false, null, true);
    }

    /** Scan | Resonance switch drawn over the analysis title (kit toggle buttons). */
    private void modeToggle(GuiGraphics g, int lx, int ly) {
        Element t = el("scan_title");
        if (t == null) return;
        int half = (t.w() - 2) / 2;
        Element a = rect("mode_scan", t.x(), t.y(), half, t.h(), "center");
        Element b = rect("mode_resonance", t.x() + half + 2, t.y(), t.w() - half - 2, t.h(), "center");
        toggle(g, a, !resonanceMode, lx, ly, "rifter.resonance.gui.mode.scan", () -> setResonance(false));
        toggle(g, b, resonanceMode, lx, ly, "rifter.resonance.gui.mode.resonance", () -> setResonance(true));
    }

    private void toggle(GuiGraphics g, Element e, boolean selected, int lx, int ly, String key, Runnable action) {
        int index = controls.size();
        boolean hover = e.contains(lx, ly);
        String variant = selected ? "selected" : hover || focus == index ? "hovered" : "normal";
        if (!RifterDraw.element(g, e, "buttons/toggle_" + variant)) RifterDraw.element(g, e, "buttons/secondary_" + variant);
        Component name = Component.translatable(key);
        controls.add(new Control(e, action, true, name, null));
        tips.add(new Tip(e.x(), e.y(), e.w(), e.h(), List.of(name, Component.translatable(key + ".tip").withStyle(ChatFormatting.GRAY))));
        RifterDraw.text(g, font, rect(e.key() + "_text", e.x() + 2, e.y(), e.w() - 4, e.h(), "center"), name, selected ? GOLD : 0xFFF4E6CF);
    }

    private void setResonance(boolean on) {
        if (resonanceMode == on) return;
        resonanceMode = on;
        focus = -1;
        relayout();
        if (on) schedulePreview();
        narrate(Component.translatable(on ? "rifter.resonance.gui.mode.resonance" : "rifter.resonance.gui.mode.scan"));
    }

    /** Seed input frame (outer) or the EditBox inside it (inner). */
    @Nullable private Element seedRect(boolean inner) {
        Element t = el("scan_title");
        if (t == null) return null;
        Element frame = rect("seed", t.x(), t.y() + t.h() + 3, t.w(), 14, "left");
        return inner ? rect("seed_value", frame.x() + 4, frame.y() + 1, frame.w() - 8, 12, "left") : frame;
    }

    private List<MaterialRow> materialRows() {
        List<RifterNetworking.MaterialView> mats = RifterClientCache.materials();
        Player p = minecraft == null ? null : minecraft.player;
        java.util.LinkedHashMap<Item, MaterialRow> carried = new java.util.LinkedHashMap<>();
        java.util.Set<String> covered = new java.util.HashSet<>();
        if (p != null) {
            Inventory inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (st.isEmpty() || carried.containsKey(st.getItem())) continue;
                RifterNetworking.MaterialView m = matchMaterial(st, mats);
                if (m == null) continue;
                carried.put(st.getItem(), new MaterialRow(st.getItem(), m, count(st.getItem())));
                covered.add(m.id());
            }
        }
        List<MaterialRow> out = new ArrayList<>(carried.values());
        // Selected items stay listed even after they ran out (so they can be removed).
        for (Item it : picks.keySet()) {
            if (carried.containsKey(it)) continue;
            RifterNetworking.MaterialView m = matchMaterial(new ItemStack(it), mats);
            if (m != null) {
                out.add(new MaterialRow(it, m, 0));
                covered.add(m.id());
            }
        }
        out.sort(java.util.Comparator.comparing(r -> r.item().getDescription().getString()));
        // Materials the player does not carry: listed (greyed) so their influences can still be inspected.
        List<MaterialRow> missing = new ArrayList<>();
        for (RifterNetworking.MaterialView m : mats) {
            if (covered.contains(m.id()) || m.items().isEmpty()) continue;
            ResourceLocation rl = ResourceLocation.tryParse(m.items().get(0));
            Item it = rl == null ? null : BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
            if (it != null) missing.add(new MaterialRow(it, m, 0));
        }
        missing.sort(java.util.Comparator.comparing(r -> r.item().getDescription().getString()));
        out.addAll(missing);
        return out;
    }

    /** Same order as the server ({@code RifterResonance.match}): a direct item id beats a tag. */
    @Nullable private static RifterNetworking.MaterialView matchMaterial(ItemStack st, List<RifterNetworking.MaterialView> mats) {
        String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
        for (RifterNetworking.MaterialView m : mats) if (m.items().contains(id)) return m;
        for (RifterNetworking.MaterialView m : mats) {
            for (String t : m.tags()) {
                ResourceLocation rl = ResourceLocation.tryParse(t);
                if (rl != null && st.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, rl))) return m;
            }
        }
        return null;
    }

    private void adjust(MaterialRow r, int dir) {
        int step = hasShiftDown() ? 8 : 1;
        int cur = picks.getOrDefault(r.item(), 0);
        int next;
        if (dir > 0) {
            if (cur == 0 && picks.size() >= RifterNetworking.MAX_SELECTION) {
                resonanceMessage = Component.translatable("rifter.resonance.error.too_many_kinds", RifterNetworking.MAX_SELECTION);
                resonanceOk = false;
                return;
            }
            next = Math.min(Math.min(r.have(), r.material().max()), cur + step);
            if (cur == 0) next = Math.max(next, Math.min(r.have(), r.material().min()));
        } else {
            next = cur - step;
            if (next < r.material().min()) next = 0;
        }
        if (next == cur) return;
        if (next <= 0) picks.remove(r.item());
        else picks.put(r.item(), next);
        resonanceMessage = null;
        schedulePreview();
        narrate(Component.translatable("rifter.resonance.gui.selected", next).append(" ").append(r.item().getDescription()));
    }

    private int materialMaxScroll(int rows) { return Math.max(0, rows * ROW - (LIST_BOTTOM - LIST_TOP)); }

    private void drawResonance(GuiGraphics g, Snapshot s, int lx, int ly) {
        boolean resonating = own(s) && kind(s) == RiftSession.Kind.RESONANCE;
        // Left: material list inside the viewport bezel.
        RifterDraw.element(g, el("viewport"));
        Element sky = el("sky");
        if (sky != null) {
            scissor(g, sky);
            RifterDraw.element(g, sky, asset("backgrounds/violet_nebula", sky.asset()));
            // Darkened list well (no grid: text stays legible over the nebula).
            g.fill(sky.x(), sky.y(), sky.x() + sky.w(), sky.y() + sky.h(), 0x8C0C0814);
            g.disableScissor();
        }
        Element label = el("scanner_label");
        text(g, "scanner_label", Component.translatable("rifter.resonance.gui.materials"));
        List<MaterialRow> rows = materialRows();
        materialScroll = Mth.clamp(materialScroll, 0, materialMaxScroll(rows.size()));
        int x0 = sky == null ? 21 : sky.x() + 3, w = sky == null ? 177 : sky.w() - 6;
        g.enableScissor(ox + x0, oy + LIST_TOP, ox + x0 + w, oy + LIST_BOTTOM);
        int first = (int) (materialScroll / ROW);
        for (int i = first; i < rows.size() && i < first + 7; i++) {
            int y = LIST_TOP + i * ROW - (int) materialScroll;
            drawMaterialRow(g, rows.get(i), x0, y, w, lx, ly, y >= LIST_TOP && y + ROW <= LIST_BOTTOM + 1);
        }
        g.disableScissor();
        if (rows.isEmpty()) RifterDraw.text(g, font, rect("none", x0, LIST_TOP + 4, w, 12, "left"), Component.translatable("rifter.resonance.gui.materials.none"), MUTED);
        int total = 0;
        for (int c : picks.values()) total += c;
        text(g, "signature", Component.translatable("rifter.resonance.gui.summary", picks.size(), RifterNetworking.MAX_SELECTION, total),
                picks.isEmpty() ? MUTED : OK_COLOR);
        // Right: mode switch, seed, preview lines, result, Discover.
        RifterDraw.element(g, el("details"));
        modeToggle(g, lx, ly);
        Element frame = seedRect(false);
        if (frame != null) {
            int idx = controls.size();
            boolean focused = getFocused() == seedBox;
            RifterDraw.element(g, frame, "inputs/text_" + (focused ? "selected" : frame.contains(lx, ly) || focus == idx ? "hovered" : "normal"));
            controls.add(new Control(frame, () -> setFocused(seedBox), true, Component.translatable("rifter.resonance.gui.seed"), seedBox));
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("rifter.resonance.gui.seed"));
            lines.add(Component.translatable("rifter.resonance.gui.seed.tip").withStyle(ChatFormatting.GRAY));
            if (!seedBox.getValue().isBlank()) {
                DestinationCodes.Normalized n = DestinationCodes.normalize(seedBox.getValue());
                lines.add(n.ok() && DestinationCodes.proceduralSeed(n.code()) >= 0
                        ? Component.translatable("rifter.ui.code.normalized", DestinationCodes.display(n.code())).withStyle(ChatFormatting.AQUA)
                        : Component.translatable("rifter.resonance.error.bad_seed").withStyle(ChatFormatting.RED));
            }
            tips.add(new Tip(frame.x(), frame.y(), frame.w(), frame.h(), lines));
        }
        Element t = el("scan_title");
        int lineX = t == null ? 221 : t.x(), lineW = t == null ? 142 : t.w();
        if (resonating) {
            double p = Math.max(0, stageProgress(s));
            RifterDraw.text(g, font, rect("res_progress", lineX, LINE_TOP, lineW, LINE_H, "left"),
                    Component.translatable("rifter.resonance.gui.resolving", (int) Math.round(p * 100)), VIOLET);
            Element track = el("scan_progress_track"), fill = el("scan_progress_fill");
            if (track != null) RifterDraw.element(g, shift(track, LINE_TOP + LINE_H + 2 - track.y()));
            if (fill != null) RifterDraw.fill(g, shift(fill, LINE_TOP + LINE_H + 2 - (track == null ? fill.y() : track.y())), p);
        } else {
            drawPreviewLines(g, lineX, lineW);
        }
        Component result = resonanceMessage != null ? resonanceMessage : lastResonanceId.isEmpty()
                ? Component.translatable("rifter.resonance.gui.hint") : Component.translatable("rifter.resonance.gui.saved");
        text(g, "result", result, resonanceMessage == null ? MUTED : resonanceOk ? OK_COLOR : BAD_COLOR);
        if (resonanceMessage != null) tip("result", resonanceMessage);
        RifterNetworking.ResonancePreview pv = currentPreview();
        boolean seedOk = seedBox.getValue().isBlank() || seedValid();
        boolean ready = pv != null && pv.ok() && previewDue < 0 && seedOk && (!picks.isEmpty() || !seedBox.getValue().isBlank());
        boolean can = ready && s.session() == 0 && s.status() != 2;
        boolean confirming = can && System.currentTimeMillis() < confirmUntil;
        button(g, "scan", confirming ? "buttons/confirmation" : "buttons/discovery", can, resonating || confirming, lx, ly,
                Component.translatable(confirming ? "rifter.resonance.gui.discover.confirm" : "rifter.resonance.gui.discover"),
                Component.translatable("rifter.resonance.gui.discover.tip"), this::discoverPressed);
        RifterDraw.element(g, el("scan_icon"));
        text(g, "scan_text", Component.translatable(resonating ? "rifter.resonance.gui.resolving_short"
                : confirming ? "rifter.resonance.gui.discover.confirm" : "rifter.resonance.gui.discover"));
    }

    private boolean seedValid() {
        DestinationCodes.Normalized n = DestinationCodes.normalize(seedBox.getValue());
        return n.ok() && DestinationCodes.proceduralSeed(n.code()) >= 0;
    }

    @Nullable private RifterNetworking.ResonancePreview currentPreview() {
        RifterNetworking.ResonancePreview pv = RifterClientCache.preview();
        return pv != null && pv.pos().equals(menu.pos()) ? pv : null;
    }

    private void discoverPressed() {
        if (System.currentTimeMillis() >= confirmUntil) {
            // First click arms (materials are consumed once the profile is saved); the second click sends.
            confirmUntil = System.currentTimeMillis() + 4000;
            narrate(Component.translatable("rifter.resonance.gui.discover.confirm"));
            return;
        }
        confirmUntil = 0;
        List<RifterNetworking.Pick> list = new ArrayList<>();
        for (var e : picks.entrySet()) list.add(new RifterNetworking.Pick(BuiltInRegistries.ITEM.getKey(e.getKey()).toString(), e.getValue()));
        PacketDistributor.sendToServer(new RifterNetworking.ResonanceRequest(menu.pos(), RifterNetworking.RESONANCE_DISCOVER, seedBox.getValue(), list));
    }

    private void drawPreviewLines(GuiGraphics g, int x, int w) {
        RifterNetworking.ResonancePreview pv = currentPreview();
        List<Component> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        List<List<Component>> tipsFor = new ArrayList<>();
        Snapshot snap = snap();
        View last = snap == null || lastResonanceId.isEmpty() ? null : find(snap, lastResonanceId);
        if (picks.isEmpty() && seedBox.getValue().isBlank() && last != null) {
            // Last discovery stays readable (name, code, archetype) until a new selection starts.
            List<Component> dl = new ArrayList<>(last.details());
            dl.add(0, last.name());
            lines.add(Component.translatable("rifter.resonance.gui.last", last.name()));
            colors.add(OK_COLOR);
            tipsFor.add(dl);
            lines.add(Component.translatable("rifter.ui.code_line", codeText(last.code())));
            colors.add(0xFF8CECE5);
            tipsFor.add(List.of(Component.translatable("rifter.resonance.gui.code.tip")));
            lines.add(orUnknown(last.summary()));
            colors.add(GOLD);
            tipsFor.add(dl);
        } else if (picks.isEmpty() && seedBox.getValue().isBlank()) {
            lines.add(Component.translatable("rifter.resonance.empty"));
            colors.add(MUTED);
            tipsFor.add(List.of(Component.translatable("rifter.resonance.gui.howto")));
        } else if (pv == null || previewDue >= 0) {
            lines.add(Component.translatable("rifter.resonance.gui.previewing"));
            colors.add(VIOLET);
            tipsFor.add(List.of());
        } else if (!pv.ok() || pv.odds().isEmpty()) {
            lines.add(pv.error());
            colors.add(pv.ok() ? GOLD : BAD_COLOR);
            tipsFor.add(List.of(pv.error()));
            lines.add(pv.seed());
            colors.add(MUTED);
            tipsFor.add(List.of(pv.seed(), Component.translatable("rifter.resonance.gui.seed.tip").withStyle(ChatFormatting.GRAY)));
        } else {
            List<Component> all = new ArrayList<>();
            all.add(Component.translatable("rifter.resonance.gui.odds"));
            for (RifterNetworking.Odd o : pv.odds()) all.add(oddLine(o));
            for (int i = 0; i < Math.min(2, pv.odds().size()); i++) {
                lines.add(oddLine(pv.odds().get(i)));
                colors.add(pv.odds().get(i).available() ? OK_COLOR : GOLD);
                tipsFor.add(all);
            }
            List<Component> mods = new ArrayList<>();
            mods.add(Component.translatable("rifter.resonance.gui.modifiers"));
            mods.addAll(pv.modifiers());
            if (!pv.modifiers().isEmpty()) {
                lines.add(pv.modifiers().get(0));
                colors.add(VIOLET);
                tipsFor.add(mods);
            }
            lines.add(pv.seed());
            colors.add(MUTED);
            tipsFor.add(List.of(pv.seed(), Component.translatable("rifter.resonance.gui.seed.tip").withStyle(ChatFormatting.GRAY)));
            lines.add(pv.cost());
            colors.add(GOLD);
            tipsFor.add(List.of(pv.cost()));
        }
        for (int i = 0; i < Math.min(LINES, lines.size()); i++) {
            Element e = rect("preview_" + i, x, LINE_TOP + i * LINE_H, w, LINE_H, "left");
            boolean cut = RifterDraw.text(g, font, e, lines.get(i), colors.get(i));
            List<Component> tl = new ArrayList<>(tipsFor.get(i));
            if (cut && (tl.isEmpty() || !tl.contains(lines.get(i)))) tl.add(0, lines.get(i));
            if (!tl.isEmpty()) tips.add(new Tip(e.x(), e.y(), e.w(), e.h(), tl));
        }
    }

    /** Codes arrive normalized or already grouped; never group twice. */
    private static String codeText(String code) {
        if (code == null || code.isEmpty()) return "-";
        return code.indexOf('-') >= 0 ? code : DestinationCodes.display(code);
    }

    private static Component oddLine(RifterNetworking.Odd o) {
        Component pct = Component.literal(String.format(Locale.ROOT, "%.1f", o.permille() / 10.0));
        return Component.translatable("rifter.resonance.gui.odd", o.name(), pct).append(" ")
                .append(Component.translatable(o.available() ? "rifter.resonance.gui.native" : "rifter.resonance.gui.profile_only")
                        .withStyle(ChatFormatting.DARK_GRAY));
    }

    private void drawMaterialRow(GuiGraphics g, MaterialRow r, int x, int y, int w, int lx, int ly, boolean interactive) {
        int sel = picks.getOrDefault(r.item(), 0);
        boolean carried = r.have() > 0;
        Element row = rect("material_row", x, y, w, ROW - 1, "left");
        boolean hover = interactive && row.contains(lx, ly);
        if (sel > 0) g.fill(row.x(), row.y(), row.x() + row.w(), row.y() + row.h(), 0x5578C8C0);
        else if (hover) g.fill(row.x(), row.y(), row.x() + row.w(), row.y() + row.h(), 0x33C4A1F2);
        if (sel > 0) g.fill(row.x(), row.y(), row.x() + 1, row.y() + row.h(), OK_COLOR);
        String slot = sel > 0 ? "slots/active" : carried ? "slots/standard" : "slots/empty_standard";
        if (!RifterDraw.sprite(g, slot, x + 1, y, 18, 18)) RifterDraw.sprite(g, "slots/standard", x + 1, y, 18, 18);
        ItemStack st = new ItemStack(r.item());
        g.renderItem(st, x + 2, y + 1);
        int btn = 11;
        int bx = x + w - 2 * btn - 3;
        Component name = r.item().getDescription();
        RifterDraw.text(g, font, rect("material_name", x + 22, y + 1, bx - x - 26 - 34, 8, "left"), name, carried ? 0xFFF4E6CF : MUTED);
        Component counts = sel > 0 ? Component.translatable("rifter.resonance.gui.selected", sel) : Component.empty();
        RifterDraw.text(g, font, rect("material_sel", bx - 36, y + 1, 34, 8, "right"), counts, OK_COLOR);
        RifterDraw.text(g, font, rect("material_have", x + 22, y + 9, bx - x - 26, 8, "left"),
                Component.translatable("rifter.resonance.gui.have", r.have()).withStyle(ChatFormatting.ITALIC), carried ? MUTED : 0xFF6E6478);
        List<Component> tl = new ArrayList<>();
        tl.add(name);
        for (Component c : r.material().lines()) tl.add(c.copy().withStyle(ChatFormatting.GRAY));
        if (interactive) {
            Element minus = rect("material_minus", bx, y + 3, btn, btn, "center");
            Element plus = rect("material_plus", bx + btn + 2, y + 3, btn, btn, "center");
            boolean canMinus = sel > 0, canPlus = carried && sel < Math.min(r.have(), r.material().max());
            smallButton(g, minus, "-", canMinus, lx, ly, Component.translatable("rifter.resonance.gui.remove.tip"), () -> adjust(r, -1));
            smallButton(g, plus, "+", canPlus, lx, ly, Component.translatable("rifter.resonance.gui.add.tip"), () -> adjust(r, 1));
            tips.add(new Tip(x, y, bx - x - 2, ROW - 1, tl));
        }
    }

    private void smallButton(GuiGraphics g, Element e, String glyph, boolean enabled, int lx, int ly, Component tip, Runnable action) {
        int index = controls.size();
        boolean hover = e.contains(lx, ly);
        String variant = !enabled ? "disabled" : hover || focus == index ? "hovered" : "normal";
        RifterDraw.element(g, e, "buttons/toggle_" + variant);
        RifterDraw.text(g, font, rect(e.key() + "_glyph", e.x(), e.y() + 1, e.w(), e.h(), "center"), Component.literal(glyph), enabled ? GOLD : 0xFF6E6478);
        controls.add(new Control(e, action, enabled, tip, null));
        tips.add(new Tip(e.x(), e.y(), e.w(), e.h(), List.of(tip)));
    }

    // ---- Journal ----------------------------------------------------------------------------------------------------

    private int maxScroll(int n) {
        int[] clip = layout.scrollClip();
        int h = clip == null ? 99 : clip[3];
        return Math.max(0, n * CARD_STEP - 2 - h);
    }

    private void drawJournal(GuiGraphics g, Snapshot s, int lx, int ly) {
        RifterDraw.element(g, el("list_panel"));
        int searchIdx = controls.size();
        Element se = el("search");
        boolean searchFocused = getFocused() == search;
        if (se != null) {
            RifterDraw.element(g, se, "inputs/search_" + (searchFocused ? "selected" : se.contains(lx, ly) || focus == searchIdx ? "hovered" : "normal"));
            controls.add(new Control(se, () -> setFocused(search), true, Component.translatable("rifter.ui.search"), search));
            tips.add(new Tip(se.x(), se.y(), se.w(), se.h(), List.of(Component.translatable("rifter.ui.search"),
                    Component.translatable("rifter.ui.search.tip").withStyle(ChatFormatting.GRAY))));
        }
        RifterDraw.element(g, el("search_icon"));
        Element fe = el("filter");
        Component filterName = Component.translatable("rifter.filter." + filter.name().toLowerCase(Locale.ROOT));
        if (fe != null) {
            button(g, "filter", "inputs/dropdown", true, false, lx, ly, Component.translatable("rifter.ui.filter", filterName),
                    Component.translatable("rifter.ui.filter.tip"), () -> {
                        filter = Filter.values()[(filter.ordinal() + 1) % Filter.values().length];
                        scroll = 0;
                        narrate(Component.translatable("rifter.filter." + filter.name().toLowerCase(Locale.ROOT)));
                    });
        }
        text(g, "filter_text", filterName);
        List<View> list = journalList(s);
        scroll = Mth.clamp(scroll, 0, maxScroll(list.size()));
        Element card0 = el("card_0");
        int[] clip = layout.scrollClip();
        if (card0 != null && clip != null) {
            g.enableScissor(ox + clip[0], oy + clip[1], ox + clip[0] + clip[2], oy + clip[1] + clip[3]);
            int first = (int) (scroll / CARD_STEP);
            for (int i = first; i < list.size() && i < first + 5; i++) {
                int dy = i * CARD_STEP - (int) scroll;
                if (card0.y() + dy > clip[1] + clip[3]) break;
                drawCard(g, list.get(i), dy, lx, ly, clip);
            }
            g.disableScissor();
            if (list.isEmpty()) RifterDraw.text(g, font, card0, Component.translatable(filter == Filter.ALL && search.getValue().isBlank()
                    ? "rifter.ui.journal_empty" : "rifter.ui.journal_no_match"), MUTED);
        }
        Element track = el("scroll_track"), thumb = el("scroll_thumb");
        RifterDraw.element(g, track);
        if (track != null && thumb != null) {
            int max = maxScroll(list.size());
            int travel = track.h() - thumb.h();
            int ty = track.y() + (max == 0 ? 0 : (int) Math.round(travel * scroll / max));
            boolean hover = lx >= thumb.x() && lx < thumb.x() + thumb.w() && ly >= ty && ly < ty + thumb.h();
            String v = max == 0 ? "disabled" : draggingThumb ? "pressed" : hover ? "hovered" : "normal";
            RifterDraw.sprite(g, "scrollbars/thumb_" + v, thumb.x(), ty, thumb.w(), thumb.h());
        }
        RifterDraw.element(g, el("details"));
        View v = find(s, selected);
        if (v == null && !list.isEmpty()) {
            v = list.get(0);
            selected = v.id();
        }
        if (v == null) {
            text(g, "selected_destination", Component.translatable("rifter.ui.journal_empty"));
            return;
        }
        boolean masked = v.has(RifterNetworking.F_MASKED);
        text(g, "selected_destination", v.name());
        text(g, "category", masked ? Component.translatable("rifter.ui.unresolved") : kindLabel(v));
        List<Component> marks = new ArrayList<>();
        if (v.has(RifterNetworking.F_VISITED)) marks.add(Component.translatable("rifter.ui.visited_times", v.visits()));
        else if (!masked) marks.add(Component.translatable("rifter.ui.not_visited"));
        if (v.has(RifterNetworking.F_FAVORITE)) marks.add(Component.translatable("rifter.ui.favorite"));
        if (v.has(RifterNetworking.F_UNLOCKED)) marks.add(Component.translatable("rifter.ui.unlocked"));
        Component visited = Component.empty();
        for (int i = 0; i < marks.size(); i++) visited = i == 0 ? marks.get(0) : Component.translatable("rifter.ui.joined", visited, marks.get(i));
        text(g, "visited", visited);
        text(g, "environment", masked ? Component.translatable("rifter.unknown") : orUnknown(v.summary()));
        text(g, "notes", v.description().getString().isEmpty() ? (masked ? v.reason() : Component.translatable("rifter.ui.no_notes")) : v.description());
        if (!v.description().getString().isEmpty()) tip("notes", v.name(), v.description().copy().withStyle(ChatFormatting.GRAY));
        if (!v.details().isEmpty()) {
            // Generation profile (Phase 2): every value with its honest use (shapes the world / recorded only / reserved).
            List<Component> dl = new ArrayList<>();
            dl.add(v.name());
            dl.add(Component.translatable("rifter.ui.code_line", codeText(v.code())).withStyle(ChatFormatting.AQUA));
            for (Component c : v.details()) dl.add(c.copy().withStyle(ChatFormatting.GRAY));
            tip("environment", dl.toArray(Component[]::new));
            tip("notes", dl.toArray(Component[]::new));
        }
        String id = v.id();
        boolean canPlot = !masked;
        button(g, "plot", "buttons/primary", canPlot, false, lx, ly, Component.translatable("rifter.ui.plot"),
                Component.translatable(masked ? "rifter.ui.plot.masked" : "rifter.ui.plot.tip"), () -> {
                    selected = id;
                    setSection(Section.NAVIGATION);
                });
        RifterDraw.element(g, el("plot_icon"));
        text(g, "plot_text", Component.translatable("rifter.ui.plot"));
    }

    private void drawCard(GuiGraphics g, View v, int dy, int lx, int ly, int[] clip) {
        int slot = 0;
        Element c0 = el("card_0"), a0 = el("card_art_0"), n0 = el("card_name_0"), s0 = el("card_status_0"), i0 = el("card_icon_0");
        if (c0 == null) return;
        Element card = shift(c0, dy);
        boolean visible = ly >= clip[1] && ly < clip[1] + clip[3];
        boolean hover = visible && card.contains(lx, ly);
        int idx = controls.size();
        boolean sel = v.id().equals(selected);
        boolean masked = v.has(RifterNetworking.F_MASKED);
        String variant = sel ? "selected" : hover || focus == idx ? "hovered" : "normal";
        RifterDraw.element(g, card, "panels/card_" + variant);
        // Only cards fully inside the clip are focusable/clickable.
        if (card.y() >= clip[1] && card.y() + card.h() <= clip[1] + clip[3] + 2) {
            String id = v.id();
            controls.add(new Control(card, () -> {
                selected = id;
                narrate(v.name());
            }, true, v.name(), null));
        }
        if (a0 != null) RifterDraw.sprite(g, asset(v.art(), "destinations/unknown"), a0.x(), a0.y() + dy, a0.w(), a0.h());
        if (n0 != null) RifterDraw.text(g, font, shift(n0, dy), v.name());
        Component status = masked ? v.reason() : Component.translatable("rifter.availability.short." + availability(v).name().toLowerCase(Locale.ROOT));
        if (!masked && v.has(RifterNetworking.F_VISITED)) status = Component.translatable("rifter.ui.joined", status, Component.translatable("rifter.ui.visited"));
        int color = masked ? VIOLET : availability(v) == RifterService.Availability.AVAILABLE ? OK_COLOR : MUTED;
        if (s0 != null) RifterDraw.text(g, font, shift(s0, dy), status, color);
        if (i0 != null) {
            String icon = v.has(RifterNetworking.F_FAVORITE) ? "icons/favorite_16" : masked ? "icons/undiscovered_16"
                    : v.has(RifterNetworking.F_SECRET) ? "icons/secret_16" : v.has(RifterNetworking.F_PROCEDURAL) ? "icons/procedural_destination_16"
                    : availability(v) == RifterService.Availability.LOCKED ? "icons/locked_16"
                    : v.has(RifterNetworking.F_VISITED) ? "icons/visited_16" : "icons/discovered_16";
            RifterDraw.sprite(g, icon, i0.x(), i0.y() + dy, i0.w(), i0.h());
            if (visible && shift(i0, dy).contains(lx, ly)) {
                tips.add(new Tip(i0.x(), i0.y() + dy, i0.w(), i0.h(), List.of(Component.translatable(masked ? "rifter.ui.unresolved"
                        : "rifter.ui.favorite_toggle.tip"))));
            }
        }
    }

    private static Element shift(Element e, int dy) {
        return new Element(e.key(), e.x(), e.y() + dy, e.w(), e.h(), e.asset(), e.text(), e.align(), e.color(), e.flipX(), e.flipY(),
                e.tileClip(), e.animation(), e.interactive());
    }

    private void favoriteSelected(Snapshot s) {
        View v = find(s, selected);
        if (v != null && !v.has(RifterNetworking.F_MASKED)) {
            send(RifterNetworking.ACTION_FAVORITE, v.id());
            click();
        }
    }

    // ---- Authorization ----------------------------------------------------------------------------------------------

    private void drawAuthorization(GuiGraphics g, Snapshot s, int lx, int ly) {
        boolean authorizing = own(s) && kind(s) == RiftSession.Kind.AUTHORIZE;
        long now = System.currentTimeMillis();
        String state = authorizing || authOk == null ? null : authOk ? "granted" : "denied";
        View target = lastAuthId.isEmpty() ? null : find(s, lastAuthId);
        String fx;
        long elapsed;
        if (authorizing) {
            fx = "rotating_sigil";
            elapsed = now - RifterClientCache.snapshotAt();
        } else if (state != null && now - authAt < 700) {
            fx = state.equals("granted") ? "authorization_success" : "authorization_failure";
            elapsed = now - authAt;
        } else {
            fx = null;
            elapsed = 0;
        }
        viewport(g, null, state != null && state.equals("granted") && target != null ? target.art() : "destinations/secret", fx, elapsed);
        if (fx == null) {
            Element f = el("fx");
            RifterUiKit.Animation a = RifterUiKit.animation("rotating_sigil");
            if (f != null && a != null && a.still() != null) RifterDraw.sprite(g, a.still(), f.x(), f.y(), f.w(), f.h());
        }
        // A code can resolve a destination the Rifter cannot open (sealed Time Warp, procedural, not installed): it is
        // recorded, never shown as an authorized route (Phase 1.1).
        boolean granted = state != null && state.equals("granted");
        boolean travelCapable = target != null && switch (RifterService.Availability.values()[Mth.clamp(target.availability(), 0,
                RifterService.Availability.values().length - 1)]) {
            case SEALED, PROCEDURAL_PENDING, NOT_INSTALLED, REQUIREMENT_UNAVAILABLE -> false;
            default -> true;
        };
        text(g, "preview_label", Component.translatable(!granted ? "rifter.ui.preview_sealed"
                : travelCapable ? "rifter.ui.preview_open" : "rifter.ui.preview_recorded"));
        text(g, "preview_state", authorizing ? Component.translatable("rifter.ui.authorizing")
                : target != null && state != null ? target.name() : Component.translatable("rifter.ui.signature_masked"));
        RifterDraw.element(g, el("details"));
        text(g, "code_title", Component.translatable("rifter.ui.code_title"));
        int codeIdx = controls.size();
        Element ce = el("code");
        boolean codeFocused = getFocused() == code;
        if (ce != null) {
            RifterDraw.element(g, ce, "inputs/text_" + (codeFocused ? "selected" : ce.contains(lx, ly) || focus == codeIdx ? "hovered" : "normal"));
            controls.add(new Control(ce, () -> setFocused(code), true, Component.translatable("rifter.ui.code"), code));
            DestinationCodes.Normalized n = DestinationCodes.normalize(code.getValue());
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("rifter.ui.code"));
            lines.add(Component.translatable("rifter.ui.code.tip").withStyle(ChatFormatting.GRAY));
            if (!code.getValue().isBlank()) lines.add(n.ok() ? Component.translatable("rifter.ui.code.normalized", DestinationCodes.display(n.code())).withStyle(ChatFormatting.AQUA)
                    : Component.translatable("rifter.code." + n.failure().name().toLowerCase(Locale.ROOT)).withStyle(ChatFormatting.RED));
            tips.add(new Tip(ce.x(), ce.y(), ce.w(), ce.h(), lines));
        }
        button(g, "paste", "buttons/toggle", true, false, lx, ly, Component.translatable("rifter.ui.paste"),
                Component.translatable("rifter.ui.paste.tip"), this::paste);
        RifterDraw.element(g, el("paste_icon"));
        // Key slot: the Dimensional Key from the inventory (shown, never moved).
        Element ks = el("slot_dimensional_key");
        Item key = com.respectcraft.rifter.DimensionRifter.DIMENSIONAL_KEY.get();
        int keys = count(key);
        if (ks != null) {
            RifterDraw.element(g, ks, keys > 0 ? "slots/active" : ks.asset());
            if (keys > 0) {
                ItemStack st = new ItemStack(key, Math.min(keys, 99));
                int ix = ks.x() + (ks.w() - 16) / 2, iy = ks.y() + (ks.h() - 16) / 2;
                g.renderItem(st, ix, iy);
                g.renderItemDecorations(font, st, ix, iy);
            } else {
                RifterDraw.element(g, el("empty_dimensional_key"));
            }
            tips.add(new Tip(ks.x(), ks.y(), ks.w(), ks.h(), List.of(new ItemStack(key).getHoverName(),
                    Component.translatable(keys > 0 ? "rifter.ui.key_slot.have" : "rifter.ui.key_slot.missing", keys)
                            .withStyle(keys > 0 ? ChatFormatting.AQUA : ChatFormatting.RED),
                    Component.translatable("rifter.ui.key_slot.inventory").withStyle(ChatFormatting.DARK_GRAY))));
        }
        Element cs = el("slot_catalyst");
        if (cs != null) {
            RifterDraw.element(g, cs, "slots/locked");
            tips.add(new Tip(cs.x(), cs.y(), cs.w(), cs.h(), List.of(Component.translatable("rifter.ui.catalyst"),
                    Component.translatable("rifter.ui.catalyst.tip").withStyle(ChatFormatting.GRAY))));
        }
        text(g, "requirement_1", Component.translatable(keys > 0 ? "rifter.ui.key_present" : "rifter.ui.key_absent"), keys > 0 ? OK_COLOR : GOLD);
        text(g, "requirement_2", Component.translatable("rifter.ui.catalyst_future"), MUTED);
        if (state != null && layout.states().containsKey(state)) {
            RifterDraw.element(g, layout.get(state, "authorization_badge"));
            Element st = layout.get(state, "authorization_state");
            boolean cut = RifterDraw.text(g, font, st, authMessage == null ? Component.empty() : authMessage, st == null ? MUTED : st.color());
            if (st != null && cut && authMessage != null) tips.add(new Tip(st.x(), st.y(), st.w(), st.h(), List.of(authMessage)));
        } else {
            text(g, "authorization_state", authorizing ? Component.translatable("rifter.ui.authorizing")
                    : authMessage != null ? authMessage : Component.translatable("rifter.ui.awaiting"));
        }
        RifterDraw.element(g, el("authorization_progress_track"));
        double p = authorizing ? Math.max(0, stageProgress(s)) : "granted".equals(state) ? 1 : 0;
        RifterDraw.fill(g, el("authorization_progress_fill"), p);
        DestinationCodes.Normalized n = DestinationCodes.normalize(code.getValue());
        boolean can = n.ok() && s.session() == 0 && s.status() != 2;
        button(g, "validate", "buttons/confirmation", can, false, lx, ly, Component.translatable("rifter.ui.validate"),
                code.getValue().isBlank() ? Component.translatable("rifter.ui.validate.empty") : n.ok() ? Component.translatable("rifter.ui.validate.tip")
                        : Component.translatable("rifter.code." + n.failure().name().toLowerCase(Locale.ROOT)), this::validate);
        RifterDraw.element(g, el("validate_icon"));
        text(g, "validate_text", Component.translatable(authorizing ? "rifter.ui.authorizing" : "rifter.ui.validate"));
    }

    private void paste() {
        if (minecraft == null) return;
        String clip = minecraft.keyboardHandler.getClipboard();
        if (clip == null) return;
        clip = clip.strip();
        if (clip.length() > DestinationCodes.MAX_INPUT) clip = clip.substring(0, DestinationCodes.MAX_INPUT);
        String before = code.getValue();
        code.setValue(clip);
        if (code.getValue().equals(before) && !clip.equals(before)) message = Component.translatable("rifter.ui.paste_rejected");
        setFocused(code);
    }

    private void validate() {
        DestinationCodes.Normalized n = DestinationCodes.normalize(code.getValue());
        if (n.ok()) send(RifterNetworking.ACTION_AUTHORIZE, n.code());
    }

    // ---- focus, tooltip -----------------------------------------------------------------------------------------------

    private void drawFocus(GuiGraphics g) {
        if (focus < 0 || focus >= controls.size()) return;
        Element e = controls.get(focus).e();
        int c = 0xFFE2BD80;
        g.fill(e.x() - 1, e.y() - 1, e.x() + e.w() + 1, e.y(), c);
        g.fill(e.x() - 1, e.y() + e.h(), e.x() + e.w() + 1, e.y() + e.h() + 1, c);
        g.fill(e.x() - 1, e.y(), e.x(), e.y() + e.h(), c);
        g.fill(e.x() + e.w(), e.y(), e.x() + e.w() + 1, e.y() + e.h(), c);
    }

    private void drawTooltip(GuiGraphics g, int lx, int ly, int mx, int my) {
        Tip hit = null;
        for (int i = tips.size() - 1; i >= 0; i--) {
            Tip t = tips.get(i);
            if (lx >= t.x() && ly >= t.y() && lx < t.x() + t.w() && ly < t.y() + t.h()) { hit = t; break; }
        }
        if (hit == null && focus >= 0 && focus < controls.size()) {
            Element e = controls.get(focus).e();
            for (Tip t : tips) if (t.x() == e.x() && t.y() == e.y()) { hit = t; mx = ox + e.x() + e.w() / 2; my = oy + e.y() + e.h(); break; }
        }
        if (hit == null) return;
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Component c : hit.lines()) lines.addAll(font.split(c, 180));
        int w = 0;
        for (FormattedCharSequence l : lines) w = Math.max(w, font.width(l));
        int h = lines.size() * 10;
        int x = Math.min(mx + 10, width - w - 10), y = Math.min(my + 10, height - h - 10);
        x = Math.max(4, x);
        y = Math.max(4, y);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        if (!RifterDraw.sprite(g, "panels/tooltip", x - 6, y - 6, w + 12, h + 10)) g.fill(x - 4, y - 4, x + w + 4, y + h + 2, 0xF0100A18);
        int ty = y;
        boolean first = true;
        for (FormattedCharSequence l : lines) {
            g.drawString(font, l, x, ty, first ? 0xF4E6CF : 0xAABBCC, false);
            ty += 10;
            first = false;
        }
        g.pose().popPose();
    }

    // ---- input ------------------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double lx = mouseX - ox, ly = mouseY - oy;
        Snapshot s = snap();
        if (section == Section.JOURNAL && s != null && layout != null) {
            Element track = el("scroll_track");
            if (button == 0 && track != null && track.contains(lx, ly)) {
                draggingThumb = true;
                dragTo(s, ly);
                return true;
            }
            if (button == 1) {
                for (Control c : controls) {
                    if (c.box() == null && c.e().key().equals("card_0") && c.e().contains(lx, ly)) {
                        c.action().run();
                        favoriteSelected(s);
                        return true;
                    }
                }
            }
        }
        if (button == 0) {
            for (int i = controls.size() - 1; i >= 0; i--) {
                Control c = controls.get(i);
                if (!c.e().contains(lx, ly)) continue;
                if (c.box() != null) {
                    focus = i;
                    setFocused(c.box());
                    c.box().mouseClicked(mouseX, mouseY, button);
                    return true;
                }
                setFocused(null);
                if (c.enabled()) {
                    pressedKey = c.e().key();
                    pressedFrame = ticks;
                    focus = i;
                    click();
                    // Favourite toggle by clicking the card's icon.
                    Element icon = el("card_icon_0");
                    if (section == Section.JOURNAL && s != null && c.e().key().equals("card_0") && icon != null
                            && lx >= icon.x() && lx < icon.x() + icon.w() && ly >= c.e().y() + (icon.y() - el("card_0").y())
                            && ly < c.e().y() + (icon.y() - el("card_0").y()) + icon.h()) {
                        c.action().run();
                        send(RifterNetworking.ACTION_FAVORITE, selected);
                        return true;
                    }
                    c.action().run();
                }
                return true;
            }
            setFocused(null);
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingThumb = false;
        pressedFrame = -1;
        pressedKey = "";
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        Snapshot s = snap();
        if (draggingThumb && s != null) {
            dragTo(s, mouseY - oy);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    private void dragTo(Snapshot s, double ly) {
        Element track = el("scroll_track"), thumb = el("scroll_thumb");
        if (track == null || thumb == null) return;
        int max = maxScroll(journalList(s).size());
        double f = (ly - track.y() - thumb.h() / 2.0) / Math.max(1, track.h() - thumb.h());
        scroll = Mth.clamp(f, 0, 1) * max;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double lx = mouseX - ox, ly = mouseY - oy;
        Snapshot s = snap();
        if (s == null || layout == null) return false;
        if (section == Section.JOURNAL) {
            Element panel = el("list_panel");
            if (panel != null && panel.contains(lx, ly)) {
                scroll = Mth.clamp(scroll - scrollY * 16, 0, maxScroll(journalList(s).size()));
                return true;
            }
        } else if (section == Section.DISCOVERY && resonanceMode) {
            Element vp = el("viewport");
            if (vp != null && vp.contains(lx, ly)) {
                materialScroll = Mth.clamp(materialScroll - scrollY * ROW, 0, materialMaxScroll(materialRows().size()));
                return true;
            }
        } else if (section == Section.NAVIGATION) {
            Element vp = el("viewport");
            if (vp != null && vp.contains(lx, ly) && scrollY != 0) {
                cycle(s, scrollY > 0 ? -1 : 1);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        boolean typing = getFocused() instanceof EditBox box && box.isFocused();
        Snapshot s = snap();
        if (key == GLFW.GLFW_KEY_TAB) {
            moveFocus((mods & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1);
            return true;
        }
        if (typing) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                setFocused(null);
                return true;
            }
            if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && getFocused() == code) {
                validate();
                return true;
            }
            return super.keyPressed(key, scan, mods);
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_SPACE) {
            if (focus >= 0 && focus < controls.size()) {
                Control c = controls.get(focus);
                if (c.box() != null) setFocused(c.box());
                else if (c.enabled()) {
                    click();
                    c.action().run();
                }
                return true;
            }
        }
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_4) {
            setSection(Section.values()[key - GLFW.GLFW_KEY_1]);
            return true;
        }
        if (s != null && section == Section.NAVIGATION && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            cycle(s, key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        if (s != null && section == Section.JOURNAL && (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN)) {
            List<View> list = journalList(s);
            if (!list.isEmpty()) {
                int i = 0;
                for (int k = 0; k < list.size(); k++) if (list.get(k).id().equals(selected)) i = k;
                i = Mth.clamp(i + (key == GLFW.GLFW_KEY_UP ? -1 : 1), 0, list.size() - 1);
                selected = list.get(i).id();
                int[] clip = layout == null ? null : layout.scrollClip();
                int h = clip == null ? 99 : clip[3];
                if (i * CARD_STEP < scroll) scroll = i * CARD_STEP;
                if (i * CARD_STEP + 31 > scroll + h) scroll = i * CARD_STEP + 31 - h;
                narrate(list.get(i).name());
            }
            return true;
        }
        if (s != null && section == Section.JOURNAL && key == GLFW.GLFW_KEY_F) {
            favoriteSelected(s);
            return true;
        }
        if (minecraft != null && minecraft.options.keyInventory.isActiveAndMatches(InputConstants.getKey(key, scan))) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private void moveFocus(int dir) {
        if (controls.isEmpty()) return;
        int n = controls.size();
        for (int step = 1; step <= n; step++) {
            int i = Math.floorMod((focus < 0 ? (dir > 0 ? -1 : 0) : focus) + dir * step, n);
            Control c = controls.get(i);
            if (c.enabled()) {
                focus = i;
                setFocused(c.box());
                narrate(c.name());
                return;
            }
        }
    }

    @Override
    public boolean shouldCloseOnEsc() { return true; }
}
