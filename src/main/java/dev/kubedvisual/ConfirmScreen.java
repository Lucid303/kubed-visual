package dev.kubedvisual;

import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

/** "Are you sure?" for actions that cannot be undone with one click. */
public class ConfirmScreen extends ForgeScreen {
    private final String title;
    private final Item icon;
    private final int color;
    private final List<String> lines;
    private final String confirmLabel;
    private final String action;

    public ConfirmScreen(Screen parent, String title, Item icon, int color, List<String> lines, String confirmLabel, String action) {
        super(Component.literal(title), parent);
        this.title = title;
        this.icon = icon;
        this.color = color;
        this.lines = lines;
        this.confirmLabel = confirmLabel;
        this.action = action;
    }

    @Override
    protected void forgeInit() {
        int cx = this.width / 2;
        int y = 60 + lines.size() * 12 + 14;
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal(confirmLabel), b -> {
            PacketDistributor.sendToServer(new RecipeEditPayload(action, "", ""));
            status = "Working...";
        }).bounds(cx - 120, y, 240, 20).build());
        this.addRenderableWidget(dev.kubedvisual.KButton.of(Component.literal("Cancel"), b -> this.onClose())
                .bounds(cx - 120, y + 26, 240, 20).build());
    }

    @Override
    public void onServerResult(boolean ok, String message) {
        status = message;
        if (ok && this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }

    @Override
    public void forgeRender(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.forgeRender(g, mouseX, mouseY, partialTick);
        StationInfo.banner(g, this.font, this.width, new StationInfo.Info(title, icon == null ? Items.TNT : icon, color), null);
        int cx = this.width / 2;
        g.drawCenteredString(this.font, title + "?", cx, 40, 0xFFFFFF);
        for (int i = 0; i < lines.size(); i++) {
            g.drawCenteredString(this.font, lines.get(i), cx, 60 + i * 12, 0xAAAAAA);
        }
        drawStatus(g, cx - 120, 60 + lines.size() * 12 + 14 + 54, 240);
    }
}
