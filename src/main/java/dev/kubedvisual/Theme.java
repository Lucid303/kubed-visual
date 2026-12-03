package dev.kubedvisual;

import net.minecraft.client.gui.GuiGraphics;

/** Colours and rounded-box drawing for the Kubed Visual look (dark panels, blue accent). */
public final class Theme {
    private Theme() {}

    public static final int BG = 0xFF0E1015;
    public static final int PANEL = 0xFF161920;
    public static final int CARD = 0xFF1C2029;
    public static final int CARD_HOVER = 0xFF252A36;
    public static final int BORDER = 0xFF2B313D;
    public static final int ACCENT = 0xFF4C8DFF;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int MUTED = 0xFF8A92A3;

    /** Filled rounded rectangle (corner radius r, up to about 6). */
    public static void round(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (r == 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(Math.max(0, (double) r * r - dy * dy)));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
    }

    /** Rounded box with a 1 pixel border. */
    public static void box(GuiGraphics g, int x, int y, int w, int h, int r, int fill, int border) {
        round(g, x, y, w, h, r, border);
        round(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), fill);
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        box(g, x, y, w, h, 6, PANEL, BORDER);
    }

    public static void card(GuiGraphics g, int x, int y, int w, int h, boolean hovered) {
        box(g, x, y, w, h, 5, hovered ? CARD_HOVER : CARD, hovered ? ACCENT : BORDER);
    }

    /** Blends two ARGB colours (t = 0 gives a, t = 1 gives b). */
    public static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int gr = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (gr << 8) | bl;
    }
}
