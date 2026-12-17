package io.github.kio7po.familiarsongs.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;

/** Colours and drawing helpers shared by the music sheet book and its index layouts. */
final class BookDrawing {
    static final int TEXT_COLOR = 0xFF000000;
    static final int SECONDARY_COLOR = 0xFF555555;
    /** A link under the mouse or with keyboard focus. */
    static final int LINK_HOVER_COLOR = 0xFF2A4BA8;

    private BookDrawing() {
    }

    /** Draws a creature in a box, sized to fill most of its height, looking towards (lookX, lookY). */
    static void drawPicture(GuiGraphics graphics, LivingEntity entity, int x1, int y1, int x2, int y2, int lookX, int lookY) {
        float size = Math.max(entity.getBbHeight(), entity.getBbWidth());
        int scale = Math.max(1, (int) ((y2 - y1) * 0.8F / size));
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x1, y1, x2, y2, scale, 0.0625F, lookX, lookY, entity);
    }

    /** The text, cut to fit the width with "…" at the end if it is too wide. */
    static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) {
            return text;
        }
        return font.plainSubstrByWidth(text, width - font.width("…")).stripTrailing() + "…";
    }
}
