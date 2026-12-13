package io.github.kio7po.familiarsongs.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.link.Note;
import io.github.kio7po.familiarsongs.minigame.MinigameSounds;
import io.github.kio7po.familiarsongs.network.NotePlayedPayload;
import io.github.kio7po.familiarsongs.network.StopPlayingPayload;
import io.github.kio7po.familiarsongs.platform.Services;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

/**
 * The ocarina while it is being played: a five-line staff, one line per note (D5 at the bottom, D6 at the top),
 * with the notes played so far. Each note is shown and heard at once, then sent to the server, which decides
 * what it means, sends status messages and closes this screen when the minigame ends.
 */
public class OcarinaScreen extends Screen {
    private static final int NOTE_SPACING = 14;
    private static final int MAX_SHOWN = 16;
    private static final int CLEF_X = 38;
    /** The clef sprite (12x29) drawn at twice its size. */
    private static final int CLEF_WIDTH = 24;
    private static final int CLEF_HEIGHT = 58;
    private static final int FIRST_NOTE_X = CLEF_X + CLEF_WIDTH + 8;
    private static final int STAFF_WIDTH = FIRST_NOTE_X - 4 + MAX_SHOWN * NOTE_SPACING;
    private static final Staff STAFF = new Staff(12, 11, 10, 0xFFE0E0E0);
    /** Guide notes and the notes of a finished attempt are drawn half transparent. */
    private static final float GUIDE_ALPHA = 0.5F;
    /** The grey of the button sprite's face; the button is tinted so that its face gets the note's colour. */
    private static final float BUTTON_FACE_GREY = 111.0F / 255.0F;
    private static final ResourceLocation CLEF_SPRITE = FamiliarSongs.id("ocarina/clef");
    private static final ResourceLocation BUTTON_SPRITE = FamiliarSongs.id("ocarina/note_button");
    /** The symbol drawn over the button for each note. */
    private static final Map<Note, ResourceLocation> NOTE_SPRITES = new EnumMap<>(Note.class);

    static {
        for (Note note : Note.values()) {
            NOTE_SPRITES.put(note, FamiliarSongs.id("ocarina/note_" + note.name().toLowerCase(Locale.ROOT)));
        }
    }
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
        int top = height / 2 - 2 * STAFF.lineSpacing();
        graphics.drawCenteredString(font, title, width / 2, top - 24, 0xFFFFFFFF);
        STAFF.drawLines(graphics, left + 36, left + STAFF_WIDTH, top);
        int staffMiddle = (top + STAFF.bottom(top)) / 2;
        graphics.blitSprite(CLEF_SPRITE, left + CLEF_X, staffMiddle - CLEF_HEIGHT / 2, CLEF_WIDTH, CLEF_HEIGHT);
        for (Note note : Note.values()) {
            Component key = FsKeyMappings.forNote(note).getTranslatedKeyMessage();
            graphics.drawString(font, key, left + 32 - font.width(key), STAFF.lineY(top, note) - 4, 0xFFFFFFFF);
        }
        for (int i = 0; i < Math.min(guide.size(), MAX_SHOWN); i++) {
            drawNote(graphics, left, top, i, guide.get(i), true);
        }
        int first = Math.max(0, played.size() - MAX_SHOWN);
        for (int i = first; i < played.size(); i++) {
            drawNote(graphics, left, top, i - first, played.get(i), attemptFinished());
        }
        graphics.drawCenteredString(font, status, width / 2, STAFF.bottom(top) + 20, STATUS_COLOR);
    }

    /** The staff holds a full attempt: its notes are drawn like guide notes until the next note starts a new one. */
    private boolean attemptFinished() {
        return attemptLength > 0 && played.size() >= attemptLength;
    }

    private static void drawNote(GuiGraphics graphics, int left, int top, int slot, Note note, boolean asGuide) {
        int x = left + FIRST_NOTE_X + slot * NOTE_SPACING;
        float alpha = asGuide ? GUIDE_ALPHA : 1.0F;
        int color = NoteColors.of(note);
        RenderSystem.enableBlend();
        // Factors above 1 brighten: the shader multiplies the texture by them and clamps the result.
        graphics.setColor(FastColor.ARGB32.red(color) / 255.0F / BUTTON_FACE_GREY, FastColor.ARGB32.green(color) / 255.0F / BUTTON_FACE_GREY,
                FastColor.ARGB32.blue(color) / 255.0F / BUTTON_FACE_GREY, alpha);
        STAFF.drawNote(graphics, x, top, note, BUTTON_SPRITE);
        graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
        STAFF.drawNote(graphics, x, top, note, NOTE_SPRITES.get(note));
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    public boolean isPauseScreen() {
        // A pausing screen would stop the integrated server, and with it the note delay and the summon.
        return false;
    }
}
