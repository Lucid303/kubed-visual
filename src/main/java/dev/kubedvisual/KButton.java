package dev.kubedvisual;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** A flat, rounded button in the Kubed Visual style. Used like dev.kubedvisual.KButton.builder(...). */
public class KButton extends Button {

    protected KButton(int x, int y, int w, int h, Component message, Button.OnPress onPress) {
        super(x, y, w, h, message, onPress, Button.DEFAULT_NARRATION);
    }

    public static Builder builder(Component message, Button.OnPress onPress) {
        return new Builder(message, onPress);
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean hot = this.active && this.isHoveredOrFocused();
        int fill = !this.active ? 0xFF171A20 : hot ? Theme.CARD_HOVER : Theme.CARD;
        int border = !this.active ? 0xFF22262E : hot ? Theme.ACCENT : Theme.BORDER;
        Theme.box(g, this.getX(), this.getY(), this.getWidth(), this.getHeight(), 4, fill, border);
        Font font = Minecraft.getInstance().font;
        String text = this.getMessage().getString().trim();
        int color = this.active ? Theme.TEXT : 0xFF6B7280;
        int max = this.getWidth() - 8;
        int ty = this.getY() + (this.getHeight() - 8) / 2;
        int tw = font.width(text);
        if (tw <= max) {
            g.drawString(font, text, this.getX() + (this.getWidth() - tw) / 2, ty, color, false);
        } else {
            Ui.scrollText(g, font, text, this.getX() + 4, ty, max, color, hot);
        }
    }

    public static final class Builder {
        private final Component message;
        private final Button.OnPress onPress;
        private int x;
        private int y;
        private int w = 150;
        private int h = 20;
        private Tooltip tooltip;

        private Builder(Component message, Button.OnPress onPress) {
            this.message = message;
            this.onPress = onPress;
        }

        public Builder bounds(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            return this;
        }

        public Builder pos(int x, int y) {
            this.x = x;
            this.y = y;
            return this;
        }

        public Builder size(int w, int h) {
            this.w = w;
            this.h = h;
            return this;
        }

        public Builder width(int w) {
            this.w = w;
            return this;
        }

        public Builder tooltip(Tooltip tooltip) {
            this.tooltip = tooltip;
            return this;
        }

        public KButton build() {
            KButton b = new KButton(x, y, w, h, message, onPress);
            if (tooltip != null) {
                b.setTooltip(tooltip);
            }
            return b;
        }
    }
}
