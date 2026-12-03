package dev.kubedvisual;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** A text box in the Kubed Visual style (dark rounded box, blue border while typing). */
public class KEditBox extends EditBox {

    public KEditBox(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = this.getX();
        int w = this.getWidth();
        Theme.box(g, x, this.getY(), w, this.getHeight(), 4, Theme.BG, this.isFocused() ? Theme.ACCENT : Theme.BORDER);
        // let the normal text box draw only its text, a little inside our box
        this.setBordered(false);
        this.setX(x + 5);
        this.setWidth(w - 10);
        super.renderWidget(g, mouseX, mouseY, partialTick);
        this.setX(x);
        this.setWidth(w);
        this.setBordered(true);
    }
}
