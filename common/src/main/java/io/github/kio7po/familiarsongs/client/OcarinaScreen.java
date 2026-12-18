package io.github.kio7po.familiarsongs.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.link.Note;
import io.github.kio7po.familiarsongs.minigame.MinigameSounds;
import io.github.kio7po.familiarsongs.network.NotePlayedPayload;
import io.github.kio7po.familiarsongs.network.OcarinaEffectPayload;
import io.github.kio7po.familiarsongs.network.StopPlayingPayload;
import io.github.kio7po.familiarsongs.platform.Services;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * The ocarina while it is being played: a five-line staff, one line per note (D5 at the bottom, D6 at the top),
 * with the notes played so far. Each note is shown and heard at once, then sent to the server, which decides
 * what it means, sends status messages and closes this screen when the minigame ends.
 * <p>
 * Animations: each played note pops and leaves a ripple; a melody played correctly to the end makes its notes beat
 * inwards and flash white (a quick shrink while turning white, then back to their size and colour); an error shakes
 * the staff. The screen stays open until the last animation ends.
 * <p>
 * F1 hides the screen (staff and background blur) and shows it again, as vanilla's F1 does with the HUD; the notes
 * still play while it is hidden.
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
    private static final Staff STAFF = new Staff(12, 11, 11, 0xFFE0E0E0);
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
    private static final long POP_MILLIS = 200;
    /** How much bigger a note is right when it is played. */
    private static final float POP_SCALE = 0.3F;
    private static final long RIPPLE_MILLIS = 350;
    private static final float RIPPLE_ALPHA = 0.5F;
    private static final long SUCCESS_MILLIS = 500;
    /** Part of the success animation spent shrinking, before growing back to the note's size. */
    private static final float SUCCESS_SHRINK_PART = 0.3F;
    /** How much smaller a note is at the bottom of the success beat, where it is fully white. */
    private static final float SUCCESS_SCALE = 0.25F;
    private static final long SHAKE_MILLIS = 350;
    private static final float SHAKE_PIXELS = 4.0F;
    private static final int SHAKE_SWINGS = 3;

    private final List<Note> played = new ArrayList<>();
    /** When each note of {@link #played} was played ({@link Util#getMillis()}), for its pop and ripple. */
    private final List<Long> playedAt = new ArrayList<>();
    /** See {@link io.github.kio7po.familiarsongs.network.OpenOcarinaPayload#attemptLength()}. */
    private final int attemptLength;
    private Component status = Component.empty();
    private List<Note> guide = List.of();
    /** Notes whose key is held down, so that key repeat does not play them again. */
    private final Set<Note> held = EnumSet.noneOf(Note.class);
    private boolean closedByServer;
    /**
     * The server ended the minigame. The screen stays open, ignoring notes, until its animation ends and the note keys
     * that were held when the minigame ended ({@link #heldSinceEnd}) are released: closing a screen marks every
     * physically held key as pressed in the game ({@code KeyMapping.setAll()}), so a note held at the end would make
     * the player jump (Space) or walk (W).
     */
    private boolean waitingForRelease;
    /**
     * Note keys held down since the minigame ended. A key released after the end leaves this set for good: pressing it
     * again (to walk right after the animation, say) does not keep the screen open, and the game then gets it as held.
     */
    private final Set<Note> heldSinceEnd = EnumSet.noneOf(Note.class);
    /** The last effect the server sent, and when it started; null for none. */
    private OcarinaEffectPayload.Effect effect;
    private long effectStart;
    /** Toggled with F1: nothing is drawn, not even the background blur. */
    private boolean hidden;

    public OcarinaScreen(Component title, int attemptLength) {
        super(title);
        this.attemptLength = attemptLength;
    }

    /** Whether F1 has hidden the screen. */
    public boolean isHidden() {
        return hidden;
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
        if (keyCode == GLFW.GLFW_KEY_F1) {
            hidden = !hidden;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        for (Note note : Note.values()) {
            if (FsKeyMappings.forNote(note).matches(keyCode, scanCode)) {
                held.remove(note);
                heldSinceEnd.remove(note);
                if (waitingForRelease) {
                    closeWhenReady();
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
            playedAt.clear();
        }
        played.add(note);
        playedAt.add(Util.getMillis());
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(MinigameSounds.NOTE.value(), note.pitch(), MinigameSounds.VOLUME));
        Services.NETWORK.sendToServer(new NotePlayedPayload(note));
    }

    /** Starts the animation for the effect, replacing any running one. */
    public void playEffect(OcarinaEffectPayload.Effect effect) {
        this.effect = effect;
        this.effectStart = Util.getMillis();
    }

    /**
     * The server ended the minigame: close without telling it back, once the animation has ended and the note keys
     * held at this moment have been released.
     */
    public void closeFromServer() {
        closedByServer = true;
        waitingForRelease = true;
        for (Note note : Note.values()) {
            if (isKeyDown(note)) {
                heldSinceEnd.add(note);
            }
        }
        closeWhenReady();
    }

    @Override
    public void tick() {
        // Also checked every tick, in case a key release never reaches the screen (e.g. the window lost focus).
        if (waitingForRelease) {
            closeWhenReady();
        }
    }

    private void closeWhenReady() {
        heldSinceEnd.removeIf(note -> !isKeyDown(note));
        if (effect != null && Util.getMillis() - effectStart < effectMillis(effect)) {
            return;
        }
        if (heldSinceEnd.isEmpty()) {
            onClose();
        }
    }

    /** Whether the note's key is physically down (keyboard keys only). */
    private boolean isKeyDown(Note note) {
        // KeyMapping has no public getter for its current key in vanilla; its saved name is public.
        InputConstants.Key key = InputConstants.getKey(FsKeyMappings.forNote(note).saveString());
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() != InputConstants.UNKNOWN.getValue()
                && InputConstants.isKeyDown(minecraft.getWindow().getWindow(), key.getValue());
    }

    @Override
    public void removed() {
        if (!closedByServer) {
            Services.NETWORK.sendToServer(StopPlayingPayload.INSTANCE);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (hidden) {
            return;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        long now = Util.getMillis();
        int left = (width - STAFF_WIDTH) / 2 + Math.round(shakeOffset(now));
        int top = height / 2 - 2 * STAFF.lineSpacing();
        graphics.drawCenteredString(font, title, width / 2, top - 24, 0xFFFFFFFF);
        STAFF.drawLines(graphics, left + 36, left + STAFF_WIDTH, top);
        int staffMiddle = (top + STAFF.bottom(top)) / 2;
        graphics.blitSprite(CLEF_SPRITE, left + CLEF_X, staffMiddle - CLEF_HEIGHT / 2, CLEF_WIDTH, CLEF_HEIGHT);
        for (Note note : Note.values()) {
            Component key = FsKeyMappings.forNote(note).getTranslatedKeyMessage();
            graphics.drawString(font, key, left + 32 - font.width(key), STAFF.lineY(top, note) - 4, 0xFFFFFFFF);
        }
        float success = progress(now, OcarinaEffectPayload.Effect.SUCCESS);
        if (success < 0) {
            for (int i = 0; i < Math.min(guide.size(), MAX_SHOWN); i++) {
                drawNote(graphics, left, top, i, guide.get(i), GUIDE_ALPHA, 1.0F, 0.0F);
            }
        }
        int first = Math.max(0, played.size() - MAX_SHOWN);
        for (int i = first; i < played.size(); i++) {
            int slot = i - first;
            Note note = played.get(i);
            if (success >= 0) {
                drawSuccessNote(graphics, left, top, slot, note, success);
                continue;
            }
            long age = now - playedAt.get(i);
            if (age < RIPPLE_MILLIS) {
                float t = age / (float) RIPPLE_MILLIS;
                drawButton(graphics, left, top, slot, note, RIPPLE_ALPHA * (1 - t), 1 + t, 0.0F);
            }
            float pop = age < POP_MILLIS ? POP_SCALE * Mth.square(1 - age / (float) POP_MILLIS) : 0;
            drawNote(graphics, left, top, slot, note, attemptFinished() ? GUIDE_ALPHA : 1.0F, 1 + pop, 0.0F);
        }
        graphics.drawCenteredString(font, status, width / 2, STAFF.bottom(top) + 20, STATUS_COLOR);
    }

    /** The staff holds a full attempt: its notes are drawn like guide notes until the next note starts a new one. */
    private boolean attemptFinished() {
        return attemptLength > 0 && played.size() >= attemptLength;
    }

    /**
     * The success animation: the note quickly shrinks while turning white, then grows back to its size and colour.
     * {@code t} goes from 0 to 1.
     */
    private static void drawSuccessNote(GuiGraphics graphics, int left, int top, int slot, Note note, float t) {
        float beat = t < SUCCESS_SHRINK_PART
                ? t / SUCCESS_SHRINK_PART
                : Mth.square(1 - (t - SUCCESS_SHRINK_PART) / (1 - SUCCESS_SHRINK_PART));
        drawNote(graphics, left, top, slot, note, 1.0F, 1 - SUCCESS_SCALE * beat, beat);
    }

    /** Draws a note: its button in the note's colour, mixed with white by {@code whiteness} (0 to 1), with its symbol on top. */
    private static void drawNote(GuiGraphics graphics, int left, int top, int slot, Note note, float alpha, float scale, float whiteness) {
        drawButton(graphics, left, top, slot, note, alpha, scale, whiteness);
        if (scale <= 0) {
            return;
        }
        withScale(graphics, left, top, slot, note, scale, () -> {
            graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
            STAFF.drawNote(graphics, noteX(left, slot), top, note, NOTE_SPRITES.get(note));
        });
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Draws only a note's button, tinted with the note's colour mixed with white by {@code whiteness}. Also used alone for the ripple. */
    private static void drawButton(GuiGraphics graphics, int left, int top, int slot, Note note, float alpha, float scale, float whiteness) {
        if (scale <= 0) {
            return;
        }
        int color = FastColor.ARGB32.lerp(whiteness, NoteColors.of(note), 0xFFFFFFFF);
        RenderSystem.enableBlend();
        withScale(graphics, left, top, slot, note, scale, () -> {
            // Factors above 1 brighten: the shader multiplies the texture by them and clamps the result.
            graphics.setColor(FastColor.ARGB32.red(color) / 255.0F / BUTTON_FACE_GREY, FastColor.ARGB32.green(color) / 255.0F / BUTTON_FACE_GREY,
                    FastColor.ARGB32.blue(color) / 255.0F / BUTTON_FACE_GREY, alpha);
            STAFF.drawNote(graphics, noteX(left, slot), top, note, BUTTON_SPRITE);
        });
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Runs the drawing scaled around the note's centre. */
    private static void withScale(GuiGraphics graphics, int left, int top, int slot, Note note, float scale, Runnable draw) {
        float x = noteX(left, slot);
        float y = STAFF.lineY(top, note);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.pose().translate(-x, -y, 0);
        draw.run();
        graphics.pose().popPose();
    }

    private static int noteX(int left, int slot) {
        return left + FIRST_NOTE_X + slot * NOTE_SPACING;
    }

    /** How far the running effect is, from 0 to 1, if it is the given one and has not ended; otherwise -1. */
    private float progress(long now, OcarinaEffectPayload.Effect wanted) {
        if (effect != wanted) {
            return -1;
        }
        long age = now - effectStart;
        long length = effectMillis(effect);
        return age < length ? age / (float) length : (wanted == OcarinaEffectPayload.Effect.SUCCESS ? 1 : -1);
    }

    /** The staff's sideways offset while an error shakes it: a few swings that fade out. */
    private float shakeOffset(long now) {
        float t = progress(now, OcarinaEffectPayload.Effect.ERROR);
        return t < 0 ? 0 : SHAKE_PIXELS * (1 - t) * Mth.sin(t * SHAKE_SWINGS * Mth.TWO_PI);
    }

    private static long effectMillis(OcarinaEffectPayload.Effect effect) {
        return switch (effect) {
            case SUCCESS -> SUCCESS_MILLIS;
            case ERROR -> SHAKE_MILLIS;
        };
    }

    @Override
    public boolean isPauseScreen() {
        // A pausing screen would stop the integrated server, and with it the note delay and the summon.
        return false;
    }
}
