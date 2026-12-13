package io.github.kio7po.familiarsongs.client;

import io.github.kio7po.familiarsongs.link.Note;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * A five-line staff, one line per note (D5 at the bottom, D6 at the top), with notes drawn as filled squares or
 * sprites centered on their line.
 *
 * @param lineSpacing pixels between two lines
 * @param noteWidth   width of a note's square or sprite, in pixels
 * @param noteHeight  height of a note's square or sprite, in pixels
 * @param lineColor   ARGB colour of the lines
 */
public record Staff(int lineSpacing, int noteWidth, int noteHeight, int lineColor) {
    /** The y of the note's line, for a staff whose top line is at {@code top}. */
    public int lineY(int top, Note note) {
        return top + (Note.values().length - 1 - note.ordinal()) * lineSpacing;
    }

    /** The y of the bottom line, for a staff whose top line is at {@code top}. */
    public int bottom(int top) {
        return top + (Note.values().length - 1) * lineSpacing;
    }

    /** Draws the five lines from {@code x1} to {@code x2}. */
    public void drawLines(GuiGraphics graphics, int x1, int x2, int top) {
        for (Note note : Note.values()) {
            int y = lineY(top, note);
            graphics.fill(x1, y, x2, y + 1, lineColor);
        }
    }

    /** Draws a note centered on {@code x} and on its line. */
    public void drawNote(GuiGraphics graphics, int x, int top, Note note, int color) {
        int left = x - noteWidth / 2;
        int y = lineY(top, note) - noteHeight / 2;
        graphics.fill(left, y, left + noteWidth, y + noteHeight, color);
    }

    /** Draws a note's sprite centered on {@code x} and on its line. */
    public void drawNote(GuiGraphics graphics, int x, int top, Note note, ResourceLocation sprite) {
        int left = x - noteWidth / 2;
        int y = lineY(top, note) - noteHeight / 2;
        graphics.blitSprite(sprite, left, y, noteWidth, noteHeight);
    }
}
