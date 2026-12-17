package io.github.kio7po.familiarsongs.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** The grid index: a picture of each creature with its name below; the tooltip gives the full name and the page. */
final class GridIndexLayout implements BookIndexLayout {
    static final GridIndexLayout INSTANCE = new GridIndexLayout();
    private static final int COLUMNS = 3;
    private static final int CELL_HEIGHT = 37;
    private static final int PICTURE_HEIGHT = 26;
    private static final int HOVER_COLOR = 0x30000000;

    private GridIndexLayout() {
    }

    @Override
    public int capacity(int width, int height) {
        return COLUMNS * Math.max(1, height / CELL_HEIGHT);
    }

    @Override
    public AbstractWidget entry(Link link, int slot, int x, int y, int width) {
        int cellWidth = width / COLUMNS;
        Cell cell = new Cell(x + (slot % COLUMNS) * cellWidth, y + (slot / COLUMNS) * CELL_HEIGHT, cellWidth, link);
        cell.setTooltip(Tooltip.create(Component.translatable("familiarsongs.book.index.entry", link.name(), link.pageNumber())));
        return cell;
    }

    private static final class Cell extends PageTurnButton {
        private final Link link;

        Cell(int x, int y, int width, Link link) {
            super(x, y, width, CELL_HEIGHT, link.name(), link.open());
            this.link = link;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean hovered = isHoveredOrFocused();
            if (hovered) {
                graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), HOVER_COLOR);
            }
            int pictureTop = getY() + 1;
            // Still pictures, turned slightly sideways; the hovered one follows the mouse, as on the link's page.
            int lookX = hovered ? mouseX : getX() + getWidth() / 2 + 20;
            int lookY = hovered ? mouseY : pictureTop + PICTURE_HEIGHT / 3;
            link.picture().get().ifPresent(entity -> BookDrawing.drawPicture(graphics, entity,
                    getX(), pictureTop, getX() + getWidth(), pictureTop + PICTURE_HEIGHT, lookX, lookY));
            Font font = Minecraft.getInstance().font;
            String name = BookDrawing.fit(font, getMessage().getString(), getWidth() - 2);
            int color = hovered ? BookDrawing.LINK_HOVER_COLOR : BookDrawing.TEXT_COLOR;
            graphics.drawString(font, name, getX() + (getWidth() - font.width(name)) / 2, pictureTop + PICTURE_HEIGHT + 1,
                    color, false);
        }
    }
}
