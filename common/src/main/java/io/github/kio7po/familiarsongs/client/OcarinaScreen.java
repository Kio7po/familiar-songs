package io.github.kio7po.familiarsongs.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.kio7po.familiarsongs.link.Note;
import io.github.kio7po.familiarsongs.minigame.MinigameSounds;
import io.github.kio7po.familiarsongs.network.NotePlayedPayload;
import io.github.kio7po.familiarsongs.network.StopPlayingPayload;
import io.github.kio7po.familiarsongs.platform.Services;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;

/**
 * The ocarina while it is being played: a five-line staff, one line per note (D5 at the bottom, D6 at the top),
 * with the notes played so far. Each note is shown and heard at once, then sent to the server, which decides
 * what it means, sends status messages and closes this screen when the minigame ends.
 */
public class OcarinaScreen extends Screen {
    private static final int LINE_SPACING = 12;
    private static final int NOTE_SPACING = 14;
    private static final int MAX_SHOWN = 16;
    private static final int STAFF_WIDTH = 40 + MAX_SHOWN * NOTE_SPACING;
    private static final int LINE_COLOR = 0xFFE0E0E0;
    private static final int NOTE_COLOR = 0xFF55AAFF;
    /** {@link #NOTE_COLOR} lighter and less saturated, like placeholder text. */
    private static final int GUIDE_COLOR = 0xFFB0CCE8;
    private static final int STATUS_COLOR = 0xFFFFFF80;

    private final List<Note> played = new ArrayList<>();
    /** See {@link io.github.kio7po.familiarsongs.network.OpenOcarinaPayload#attemptLength()}. */
    private final int attemptLength;
    private Component status = Component.empty();
    private List<Note> guide = List.of();
    /** Notes whose key is held down, so that key repeat does not play them again. */
    private final Set<Note> held = EnumSet.noneOf(Note.class);
    private boolean closedByServer;
    /**
     * The server ended the minigame while a note key was still held. The screen stays open, ignoring notes,
     * until the keys are released: closing a screen marks every physically held key as pressed in the game
     * ({@code KeyMapping.setAll()}), so a held Space would make the player jump and a held W walk.
     */
    private boolean waitingForRelease;

    public OcarinaScreen(Component title, int attemptLength) {
        super(title);
        this.attemptLength = attemptLength;
    }

    /** The server's latest message for the player, and the notes to show as a guide (empty for none). */
    public void setStatus(Component status, List<Note> guide) {
        this.status = status;
        this.guide = List.copyOf(guide);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        for (Note note : Note.values()) {
            if (FsKeyMappings.forNote(note).matches(keyCode, scanCode)) {
                if (held.add(note) && !waitingForRelease) {
                    play(note);
                }
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        for (Note note : Note.values()) {
            if (FsKeyMappings.forNote(note).matches(keyCode, scanCode)) {
                held.remove(note);
                if (waitingForRelease) {
                    closeIfNoNoteKeyIsDown();
                }
                return true;
            }
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (Note note : Note.values()) {
            if (FsKeyMappings.forNote(note).matchesMouse(button)) {
                if (!waitingForRelease) {
                    play(note);
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void play(Note note) {
        // Cleared here rather than when the server answers, so a fast next note is never wiped out by a late reply.
        if (attemptFinished()) {
            played.clear();
        }
        played.add(note);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(MinigameSounds.NOTE.value(), note.pitch(), MinigameSounds.VOLUME));
        Services.NETWORK.sendToServer(new NotePlayedPayload(note));
    }

    /** The server ended the minigame: close without telling it back, once no note key is held. */
    public void closeFromServer() {
        closedByServer = true;
        waitingForRelease = true;
        closeIfNoNoteKeyIsDown();
    }

    @Override
    public void tick() {
        // Also checked every tick, in case a key release never reaches the screen (e.g. the window lost focus).
        if (waitingForRelease) {
            closeIfNoNoteKeyIsDown();
        }
    }

    private void closeIfNoNoteKeyIsDown() {
        long window = minecraft.getWindow().getWindow();
        for (Note note : Note.values()) {
            // KeyMapping has no public getter for its current key in vanilla; its saved name is public.
            InputConstants.Key key = InputConstants.getKey(FsKeyMappings.forNote(note).saveString());
            if (key.getType() == InputConstants.Type.KEYSYM && key.getValue() != InputConstants.UNKNOWN.getValue()
                    && InputConstants.isKeyDown(window, key.getValue())) {
                return;
            }
        }
        onClose();
    }

    @Override
    public void removed() {
        if (!closedByServer) {
            Services.NETWORK.sendToServer(StopPlayingPayload.INSTANCE);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int left = (width - STAFF_WIDTH) / 2;
        int top = height / 2 - 2 * LINE_SPACING;
        graphics.drawCenteredString(font, title, width / 2, top - 24, 0xFFFFFFFF);
        Note[] notes = Note.values();
        for (int i = 0; i < notes.length; i++) {
            int y = lineY(top, notes[i]);
            graphics.fill(left + 36, y, left + STAFF_WIDTH, y + 1, LINE_COLOR);
            Component key = FsKeyMappings.forNote(notes[i]).getTranslatedKeyMessage();
            graphics.drawString(font, key, left + 32 - font.width(key), y - 4, 0xFFFFFFFF);
        }
        for (int i = 0; i < Math.min(guide.size(), MAX_SHOWN); i++) {
            drawNote(graphics, left, top, i, guide.get(i), GUIDE_COLOR);
        }
        int first = Math.max(0, played.size() - MAX_SHOWN);
        for (int i = first; i < played.size(); i++) {
            drawNote(graphics, left, top, i - first, played.get(i), attemptFinished() ? GUIDE_COLOR : NOTE_COLOR);
        }
        graphics.drawCenteredString(font, status, width / 2, lineY(top, Note.values()[0]) + 20, STATUS_COLOR);
    }

    /** The staff holds a full attempt: its notes turn grey until the next note starts a new one. */
    private boolean attemptFinished() {
        return attemptLength > 0 && played.size() >= attemptLength;
    }

    private static void drawNote(GuiGraphics graphics, int left, int top, int slot, Note note, int color) {
        int x = left + 44 + slot * NOTE_SPACING;
        int y = lineY(top, note);
        graphics.fill(x - 3, y - 3, x + 4, y + 4, color);
    }

    private static int lineY(int top, Note note) {
        return top + (Note.values().length - 1 - note.ordinal()) * LINE_SPACING;
    }

    @Override
    public boolean isPauseScreen() {
        // A pausing screen would stop the integrated server, and with it the note delay and the summon.
        return false;
    }
}
