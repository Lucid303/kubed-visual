package dev.kubedvisual;

import java.util.function.BooleanSupplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * A list row: the same look as a normal button, but the text always starts on the left (after an optional
 * icon or check box), and long text scrolls while the mouse is over it.
 */
public class RowButton extends Button {
    private final String text;
    private final ItemStack icon;
    private final BooleanSupplier checked;

    public RowButton(int x, int y, int width, int height, String text, ItemStack icon, BooleanSupplier checked, OnPress onPress) {
        super(x, y, width, height, Component.empty(), onPress, DEFAULT_NARRATION);
        this.text = text;
        this.icon = icon;
        this.checked = checked;
    }

    public RowButton(int x, int y, int width, int height, String text, OnPress onPress) {
        this(x, y, width, height, text, null, null, onPress);
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean hot = this.active && isHoveredOrFocused();
        Theme.box(g, getX(), getY(), getWidth(), getHeight(), 4, hot ? Theme.CARD_HOVER : Theme.CARD,
                hot ? Theme.ACCENT : Theme.BORDER);
        Font font = Minecraft.getInstance().font;
        int textX = getX() + 6;
        int midY = getY() + (getHeight() - 8) / 2;
        if (checked != null) {
            int bx = getX() + 6;
            int by = getY() + (getHeight() - 11) / 2;
            boolean on = checked.getAsBoolean();
            Theme.box(g, bx, by, 11, 11, 3, on ? Theme.ACCENT : Theme.BG, on ? Theme.ACCENT : 0xFF4A5263);
            if (on) {
                g.fill(bx + 3, by + 5, bx + 5, by + 8, 0xFFFFFFFF);
                g.fill(bx + 5, by + 3, bx + 8, by + 6, 0xFFFFFFFF);
            }
            textX = getX() + 22;
        } else if (icon != null && !icon.isEmpty()) {
            g.renderItem(icon, getX() + 3, getY() + (getHeight() - 16) / 2);
            textX = getX() + 22;
        }
        int maxW = getX() + getWidth() - 4 - textX;
        Ui.scrollText(g, font, text, textX, midY, maxW, 0xFFFFFFFF, isHoveredOrFocused());
    }
}
