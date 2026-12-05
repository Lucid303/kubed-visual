package dev.kubedvisual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraft.world.item.ItemStack;

/** Small drawing helpers shared by the screens. */
public final class Ui {
    private Ui() {}

    public static void slot(GuiGraphics g, int x, int y, int size) {
        g.fill(x, y, x + size, y + size, 0xFF3A4150);
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0xFF0F1218);
    }

    public static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Draws text; if it is too long it is cut with "..." and scrolls back and forth while the mouse is over it. */
    /** Extra x that scissor boxes need while a screen is drawn shifted to the right of the sidebar. */
    public static int scissorShift = 0;

    /** Clips drawing to this box (in the screen's own coordinates). Finish with scissorOff. */
    public static void scissor(GuiGraphics g, int x1, int y1, int x2, int y2) {
        g.enableScissor(x1 + scissorShift, y1, x2 + scissorShift, y2);
    }

    public static void scissorOff(GuiGraphics g) {
        g.disableScissor();
    }

    private static String marqueeKey = "";
    private static long marqueeStart;
    private static long marqueeLast;

    /**
     * Text that does not fit is cut with "...". While hovered it glides left, rests at the end, and glides back,
     * so the whole name can be read.
     */
    public static void scrollText(GuiGraphics g, net.minecraft.client.gui.Font font, String text, int x, int y,
                                  int maxWidth, int color, boolean hovered) {
        int width = font.width(text);
        if (width <= maxWidth) {
            g.drawString(font, text, x, y, color);
            return;
        }
        if (!hovered) {
            String cut = font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("..."))) + "...";
            g.drawString(font, cut, x, y, color);
            return;
        }
        long now = System.currentTimeMillis();
        String key = x + "," + y + text;
        if (!key.equals(marqueeKey) || now - marqueeLast > 250) {
            marqueeKey = key;
            marqueeStart = now;
        }
        marqueeLast = now;
        double overflow = width - maxWidth;
        double speed = 32.0;                       // pixels per second
        double pause = 0.8;                        // seconds of rest at each end
        double travel = overflow / speed;
        double cycle = 2 * (pause + travel);
        double t = ((now - marqueeStart) / 1000.0) % cycle;
        double offset;
        if (t < pause) {
            offset = 0;
        } else if (t < pause + travel) {
            offset = (t - pause) * speed;
        } else if (t < 2 * pause + travel) {
            offset = overflow;
        } else {
            offset = overflow - (t - 2 * pause - travel) * speed;
        }
        scissor(g, x, y - 1, x + maxWidth, y + 10);
        g.pose().pushPose();
        g.pose().translate((float) -offset, 0, 0);
        g.drawString(font, text, x, y, color);
        g.pose().popPose();
        scissorOff(g);
    }

    /** Picks one of several items, switching once per second (for tags with many items). */
    public static ItemStack cycle(ItemStack[] items) {
        if (items == null || items.length == 0) {
            return ItemStack.EMPTY;
        }
        int index = (int) ((System.currentTimeMillis() / 1000L) % items.length);
        return items[index];
    }

    /** Draws a fluid as a 16 x 16 picture of its own texture (for fluids that have no bucket item). */
    public static void fluid(GuiGraphics g, Fluid fluid, int x, int y) {
        if (fluid == null) {
            return;
        }
        try {
            IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(fluid);
            ResourceLocation texture = ext.getStillTexture();
            if (texture == null) {
                return;
            }
            TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
            int tint = ext.getTintColor();
            g.blit(x, y, 0, 16, 16, sprite, ((tint >> 16) & 255) / 255f, ((tint >> 8) & 255) / 255f, (tint & 255) / 255f, 1f);
        } catch (Exception ignored) {
            // no picture available
        }
    }
}
