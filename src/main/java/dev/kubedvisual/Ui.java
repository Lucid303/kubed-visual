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
        double overflow = width - maxWidth;
        double t = (System.currentTimeMillis() % 6000L) / 6000.0;
        double phase = t < 0.5 ? t * 2 : (1 - t) * 2;
        int skip = (int) (overflow * phase);
        int start = 0;
        while (start < text.length() - 1 && font.width(text.substring(0, start + 1)) <= skip) {
            start++;
        }
        g.drawString(font, font.plainSubstrByWidth(text.substring(start), maxWidth), x, y, color);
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
