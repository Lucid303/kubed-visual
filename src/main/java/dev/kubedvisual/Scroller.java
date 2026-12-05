package dev.kubedvisual;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Smooth scrolling, like the creative mode item list: the mouse wheel moves a few rows at a time, the list
 * glides there, and a thin scroll bar on the side can be clicked or dragged. Positions are counted in rows.
 */
public final class Scroller {
    private double target;
    private double pos;
    private int total;
    private int visible = 1;
    private int rowH = 18;
    private long last = System.nanoTime();
    private boolean dragging;
    private double grab;
    private int barX;
    private int barY;
    private int barH;

    /** totalRows = how many rows the whole list has, visibleRows = how many fit on screen at once. */
    public void set(int totalRows, int visibleRows, int rowHeight) {
        this.total = Math.max(0, totalRows);
        this.visible = Math.max(1, visibleRows);
        this.rowH = Math.max(1, rowHeight);
        target = clamp(target);
        pos = clamp(pos);
    }

    public double max() {
        return Math.max(0, total - visible);
    }

    private double clamp(double v) {
        return Math.max(0, Math.min(max(), v));
    }

    public void reset() {
        target = 0;
        pos = 0;
    }

    /** Scrolls so that this row is at the top of the list (smoothly). */
    public void scrollTo(double row) {
        target = clamp(row);
    }

    /** Jumps (without gliding) so that this row is at the top of the list. */
    public void snapTo(double row) {
        target = clamp(row);
        pos = target;
    }

    public void wheel(double scrollY) {
        target = clamp(target - scrollY * 2.0);
    }

    /** Call once per frame. */
    public void update() {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - last) / 1.0e9);
        last = now;
        double diff = target - pos;
        if (Math.abs(diff) < 0.002) {
            pos = target;
        } else {
            pos += diff * (1 - Math.exp(-dt * 16));
        }
    }

    public int first() {
        return (int) Math.floor(pos + 1.0e-6);
    }

    /** How many pixels the list is shifted up, between 0 and one row. */
    public int pixelOffset() {
        return (int) Math.round((pos - Math.floor(pos + 1.0e-6)) * rowH);
    }

    public int total() {
        return total;
    }

    public int visible() {
        return visible;
    }

    private int thumbH() {
        return Math.max(14, (int) (barH * (double) visible / Math.max(1, total)));
    }

    private int thumbY() {
        double m = max();
        return barY + (m <= 0 ? 0 : (int) ((barH - thumbH()) * (pos / m)));
    }

    public void drawBar(GuiGraphics g, int x, int y, int h, int mouseX, int mouseY) {
        barX = x;
        barY = y;
        barH = h;
        if (total <= visible) {
            barH = 0;
            return;
        }
        Theme.round(g, x, y, 5, h, 2, Theme.PANEL);
        boolean hot = dragging || Ui.inside(mouseX, mouseY, x - 2, y, 9, h);
        Theme.round(g, x, thumbY(), 5, thumbH(), 2, hot ? Theme.ACCENT : 0xFF3A4150);
    }

    public boolean click(double mx, double my) {
        if (barH == 0 || !Ui.inside(mx, my, barX - 3, barY, 11, barH)) {
            return false;
        }
        int ty = thumbY();
        if (my >= ty && my <= ty + thumbH()) {
            dragging = true;
            grab = my - ty;
        } else {
            dragging = true;
            grab = thumbH() / 2.0;
            drag(my);
        }
        return true;
    }

    public boolean drag(double my) {
        if (!dragging || barH == 0) {
            return false;
        }
        double room = Math.max(1, barH - thumbH());
        double frac = Math.max(0, Math.min(1, (my - grab - barY) / room));
        target = clamp(frac * max());
        pos = target;
        return true;
    }

    public void release() {
        dragging = false;
    }
}
