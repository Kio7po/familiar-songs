package io.github.kio7po.familiarsongs.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

/** The list index: one line per link, its name on the left and its page number on the right. */
final class ListIndexLayout implements BookIndexLayout {
    static final ListIndexLayout INSTANCE = new ListIndexLayout();
    private static final int ROW_HEIGHT = 10;

    private ListIndexLayout() {
    }

    @Override
    public int capacity(int width, int height) {
        return Math.max(1, height / ROW_HEIGHT);
    }

    @Override
    public AbstractWidget entry(Link link, int slot, int x, int y, int width) {
        return new Row(x, y + slot * ROW_HEIGHT, width, link);
    }

    private static final class Row extends PageTurnButton {
        private final int pageNumber;

        Row(int x, int y, int width, Link link) {
            super(x, y, width, ROW_HEIGHT, link.name(), link.open());
            this.pageNumber = link.pageNumber();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            Font font = Minecraft.getInstance().font;
            boolean hovered = isHoveredOrFocused();
            int color = hovered ? BookDrawing.LINK_HOVER_COLOR : BookDrawing.TEXT_COLOR;
            String number = Integer.toString(pageNumber);
            int numberWidth = font.width(number);
            Component name = Component.literal(BookDrawing.fit(font, getMessage().getString(), getWidth() - numberWidth - 6));
            if (hovered) {
                name = name.copy().withStyle(ChatFormatting.UNDERLINE);
            }
            graphics.drawString(font, name, getX(), getY() + 1, color, false);
            graphics.drawString(font, number, getX() + getWidth() - numberWidth, getY() + 1, color, false);
        }
    }
}
