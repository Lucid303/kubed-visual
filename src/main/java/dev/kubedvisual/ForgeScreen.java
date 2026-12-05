package dev.kubedvisual;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleConsumer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Base for all Kubed Visual screens: creative-only guard, Esc goes back one screen,
 * scroll wheel changes pages, shared page buttons and word-wrapped status text.
 */
public abstract class ForgeScreen extends Screen implements ServerFeedbackListener {
    /** Width of the forge icon rail on the left; every screen's own layout starts to the right of it. */
    public static final int OFFSET = 52;
    private static final int RAIL_X = 8;
    private static final int RAIL_W = 36;
    protected final Screen parent;
    protected String status = "";
    private final List<AbstractWidget> dynamicWidgets = new ArrayList<>();
    private final Map<AbstractWidget, String> fullNames = new IdentityHashMap<>();
    private boolean lastShift = false;

    // ---- smooth scrolling lists
    protected final Scroller scroll = new Scroller();
    private boolean smooth = false;
    private int areaL;
    private int areaT;
    private int areaR;
    private int areaB;
    private int lastFirst = 0;
    private final Map<AbstractWidget, int[]> dynBase = new IdentityHashMap<>();

    protected ForgeScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    /** Screens build their widgets in forgeInit(); this.width is already the width to the right of the rail. */
    protected void forgeInit() {}

    @Override
    protected void init() {
        // always measure from the real window, so rebuilding the widgets never shrinks the width twice
        this.width = Math.max(150, this.minecraft.getWindow().getGuiScaledWidth() - OFFSET);
        this.height = this.minecraft.getWindow().getGuiScaledHeight();
        forgeInit();
    }

    protected void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width + OFFSET, this.height, Theme.BG);
        drawRail(g, mouseX, mouseY);
        g.pose().pushPose();
        g.pose().translate(OFFSET, 0, 0);
        Ui.scissorShift = OFFSET;
        try {
            forgeRender(g, mouseX - OFFSET, mouseY, partialTick);
        } finally {
            Ui.scissorShift = 0;
            g.pose().popPose();
        }
        List<Modules.Tile> tiles = Modules.tiles();
        for (int i = 0; i < railCount(tiles); i++) {
            if (Ui.inside(mouseX, mouseY, RAIL_X + 3, railY(i) - 2, RAIL_W - 6, 20)) {
                g.renderTooltip(this.font, Component.literal(tiles.get(i).label()), mouseX, mouseY);
            }
        }
    }

    private int railCount(List<Modules.Tile> tiles) {
        return Math.max(0, Math.min(tiles.size(), (this.height - 16 - 48 - 8) / 22));
    }

    private int railY(int i) {
        return 48 + i * 22;
    }

    private void drawRail(GuiGraphics g, int mx, int my) {
        Theme.panel(g, RAIL_X, 8, RAIL_W, this.height - 16);
        boolean logoHot = Ui.inside(mx, my, RAIL_X + 6, 14, 24, 24);
        Theme.round(g, RAIL_X + 6, 14, 24, 24, 6, logoHot ? Theme.mix(Theme.ACCENT, 0xFFFFFFFF, 0.25f) : Theme.ACCENT);
        g.drawCenteredString(this.font, "K", RAIL_X + 18, 22, 0xFFFFFFFF);
        List<Modules.Tile> tiles = Modules.tiles();
        for (int i = 0; i < railCount(tiles); i++) {
            int y = railY(i);
            if (Ui.inside(mx, my, RAIL_X + 3, y - 2, RAIL_W - 6, 20)) {
                Theme.round(g, RAIL_X + 3, y - 2, RAIL_W - 6, 20, 4, Theme.CARD_HOVER);
            }
            g.renderItem(new net.minecraft.world.item.ItemStack(tiles.get(i).icon()), RAIL_X + 10, y);
        }
    }

    private boolean railClick(double mx, double my) {
        if (Ui.inside(mx, my, RAIL_X + 6, 14, 24, 24)) {
            this.minecraft.setScreen(new KubedVisualScreen());
            return true;
        }
        List<Modules.Tile> tiles = Modules.tiles();
        for (int i = 0; i < railCount(tiles); i++) {
            if (Ui.inside(mx, my, RAIL_X + 3, railY(i) - 2, RAIL_W - 6, 20)) {
                this.minecraft.setScreen(tiles.get(i).opener().apply(new KubedVisualScreen()));
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (mouseX < OFFSET) {
            return button == 0 && railClick(mouseX, mouseY);
        }
        return forgeMouseClicked(mouseX - OFFSET, mouseY, button);
    }

    protected boolean forgeMouseClicked(double mouseX, double mouseY, int button) {
        if (smooth) {
            if (button == 0 && scroll.click(mouseX, mouseY)) {
                return true;
            }
            if (mouseY < areaT || mouseY >= areaB) {
                for (AbstractWidget w : dynamicWidgets) {
                    w.active = false;   // rows scrolled out of the box must not react
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return forgeMouseReleased(mouseX - OFFSET, mouseY, button);
    }

    protected boolean forgeMouseReleased(double mouseX, double mouseY, int button) {
        scroll.release();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return forgeMouseDragged(mouseX - OFFSET, mouseY, button, dragX, dragY);
    }

    protected boolean forgeMouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (smooth && scroll.drag(mouseY)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.minecraft == null) {
            return;
        }
        if (this.minecraft.player == null || !this.minecraft.player.isCreative()) {
            this.minecraft.setScreen(null);
            return;
        }
        boolean shift = Screen.hasShiftDown();
        if (shift != lastShift) {
            lastShift = shift;
            for (Map.Entry<AbstractWidget, String> e : fullNames.entrySet()) {
                e.getKey().setTooltip(shift ? Tooltip.create(Component.literal(e.getValue())) : null);
            }
        }
        onForgeTick();
    }

    protected void onForgeTick() {}

    /**
     * List buttons are added with addDynamic and thrown away with clearDynamic, so a list can change
     * while the player types in the search box without the search box being re-created (which loses focus).
     */
    protected <T extends AbstractWidget> T addDynamic(T widget) {
        if (smooth) {
            this.addWidget(widget);   // drawn by the scrolling list itself, inside its clip box
        } else {
            this.addRenderableWidget(widget);
        }
        dynamicWidgets.add(widget);
        dynBase.put(widget, new int[] {widget.getY(), widget.active ? 1 : 0});
        return widget;
    }

    /** Like addDynamic, and holding Shift while the mouse is over the row shows the full technical name. */
    protected <T extends AbstractWidget> T addDynamic(T widget, String fullName) {
        addDynamic(widget);
        fullNames.put(widget, fullName);
        widget.setTooltip(lastShift ? Tooltip.create(Component.literal(fullName)) : null);
        return widget;
    }

    protected void clearDynamic() {
        for (AbstractWidget w : dynamicWidgets) {
            this.removeWidget(w);
            fullNames.remove(w);
            dynBase.remove(w);
        }
        dynamicWidgets.clear();
    }

    /** Call at the start of init(): the screen just threw all its widgets away. */
    protected void forgetDynamic() {
        dynamicWidgets.clear();
        fullNames.clear();
        dynBase.clear();
        smooth = false;
    }

    /**
     * A box you click and type a number into (instead of + and - buttons).
     * The new value is passed on while you type; empty or half-typed text is ignored.
     */
    protected EditBox numberBox(int x, int y, int width, String initial, boolean decimal, boolean negative, DoubleConsumer onChange) {
        EditBox box = new dev.kubedvisual.KEditBox(this.font, x, y, width, 16, Component.empty());
        box.setMaxLength(10);
        String pattern = (negative ? "-?" : "") + "\\d{0,9}" + (decimal ? "(\\.\\d{0,3})?" : "");
        box.setFilter(s -> s.matches(pattern));
        box.setValue(initial);
        box.setResponder(text -> {
            try {
                onChange.accept(Double.parseDouble(text));
            } catch (NumberFormatException ignored) {
                // still typing
            }
        });
        box.setTooltip(Tooltip.create(Component.literal("Click and type a number.")));
        this.addRenderableWidget(box);
        return box;
    }

    /** Draw row backgrounds etc. here: it runs BEFORE the buttons, so buttons keep their normal colours. */
    protected void drawUnderWidgets(GuiGraphics g, int mouseX, int mouseY) {}

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, Theme.BG);
        drawUnderWidgets(g, mouseX, mouseY);
        if (smooth) {
            renderSmoothList(g, mouseX, mouseY, partialTick);
        }
    }

    /**
     * Turns on smooth scrolling for the list inside this box (screen coordinates). The screen sets scroll.set(...)
     * with its row count, builds its rows from scroll.first() (one extra row below), and implements rebuildList().
     * The scroll bar is drawn just right of the box.
     */
    protected void enableSmoothList(int left, int top, int right, int bottom) {
        smooth = true;
        areaL = left;
        areaT = top;
        areaR = right;
        areaB = bottom;
        lastFirst = scroll.first();
    }

    private boolean collectRows = false;

    /** Everything added between startRows() and endRows() becomes part of the scrolling list. */
    protected void startRows() {
        collectRows = true;
    }

    protected void endRows() {
        collectRows = false;
    }

    @Override
    protected <T extends GuiEventListener & Renderable & NarratableEntry> T addRenderableWidget(T widget) {
        if (collectRows && smooth && widget instanceof AbstractWidget aw) {
            addDynamic(aw);
            return widget;
        }
        return super.addRenderableWidget(widget);
    }

    /** Called when the list has scrolled far enough that other rows must be built. */
    protected void rebuildList() {}

    private void renderSmoothList(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        scroll.update();
        int first = scroll.first();
        if (first != lastFirst) {
            lastFirst = first;
            rebuildList();
        }
        int off = scroll.pixelOffset();
        for (AbstractWidget w : dynamicWidgets) {
            int[] base = dynBase.get(w);
            if (base == null) {
                continue;
            }
            w.setY(base[0] - off);
            int mid = w.getY() + w.getHeight() / 2;
            w.active = base[1] == 1 && mid >= areaT && mid <= areaB;
        }
        if (!dynamicWidgets.isEmpty()) {
            Ui.scissor(g, areaL, areaT, areaR, areaB);
            for (AbstractWidget w : new ArrayList<>(dynamicWidgets)) {
                w.render(g, mouseX, mouseY, partialTick);
            }
            Ui.scissorOff(g);
        }
        scroll.drawBar(g, areaR + 3, areaT, areaB - areaT, mouseX, mouseY);
    }

    /** Called when the mouse wheel moves over a screen with pages. -1 = previous page, +1 = next page. */
    protected void scrollPage(int delta) {}

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return forgeMouseScrolled(mouseX - OFFSET, mouseY, scrollX, scrollY);
    }

    protected boolean forgeMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) {
            return true;
        }
        if (smooth) {
            scroll.wheel(scrollY);
            return true;
        }
        if (scrollY != 0) {
            scrollPage(scrollY > 0 ? -1 : 1);
            return true;
        }
        return false;
    }

    /** "<" and ">" buttons with enough room between them for the page text. */
    protected void addPager(int centerX, int y, Runnable prev, Runnable next) {
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("<"), b -> prev.run())
                .bounds(centerX - 62, y, 22, 20).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal(">"), b -> next.run())
                .bounds(centerX + 40, y, 22, 20).build());
    }

    protected void drawPager(GuiGraphics g, int centerX, int y, int page, int pages) {
        g.drawCenteredString(this.font, "Page " + (page + 1) + " / " + Math.max(1, pages), centerX, y + 6, 0xAAAAAA);
    }

    /** Status text, wrapped over up to two lines so nothing is cut off. */
    protected void drawStatus(GuiGraphics g, int x, int y, int maxWidth) {
        if (status == null || status.isEmpty()) {
            return;
        }
        List<FormattedCharSequence> lines = this.font.split(Component.literal(status), Math.max(60, maxWidth));
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            g.drawString(this.font, lines.get(i), x, y + i * 10, 0xFFFF55);
        }
    }

    @Override
    public void onServerResult(boolean ok, String message) {
        status = message;
    }
}
