package io.github.kio7po.familiarsongs.client;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.book.BookEntry;
import io.github.kio7po.familiarsongs.link.Note;
import io.github.kio7po.familiarsongs.network.RemoveLinkPayload;
import io.github.kio7po.familiarsongs.platform.Services;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * The music sheet book (spec §8): one page per link, with the vanilla book look. Each page shows the entity
 * (name, type, picture, where it was last seen) and its melody (a staff and the keys to press), and has a button
 * to remove the link after a confirmation. The pages come from the server ({@code OpenBookPayload}).
 */
public class MusicSheetBookScreen extends Screen {
    // Layout of the vanilla book (BookViewScreen), relative to the top of the book texture. Vanilla draws the book
    // at the top of the screen; here the book and its "Done" button are centered vertically.
    private static final int IMAGE_WIDTH = 192;
    private static final int TEXT_X = 36;
    private static final int TEXT_Y = 30;
    private static final int PAGE_INDICATOR_Y = 16;
    private static final int TEXT_WIDTH = 114;
    private static final int PAGE_BUTTONS_Y = 157;
    private static final int DONE_BUTTON_Y = 194;
    private static final int TOTAL_HEIGHT = DONE_BUTTON_Y + 20;

    private static final int PICTURE_HEIGHT = 32;
    private static final int STAFF_LINE_SPACING = 5;
    private static final int MAX_NOTE_SPACING = 14;
    private static final int REMOVE_SIZE = 11;
    private static final int TEXT_COLOR = 0xFF000000;
    private static final int SECONDARY_COLOR = 0xFF555555;
    private static final int STAFF_COLOR = 0xFF8B7355;
    private static final int NOTE_COLOR = 0xFF2B4C7E;
    private static final WidgetSprites REMOVE_SPRITES = new WidgetSprites(
            FamiliarSongs.id("book/remove"), FamiliarSongs.id("book/remove_highlighted"));

    private final List<BookEntry> entries;
    /** Picture of each page's entity, created on first use; an absent value means it cannot be drawn. */
    private final Map<Integer, Optional<LivingEntity>> pictures = new HashMap<>();
    private int page;
    /** Top of the book texture on the screen. */
    private int top;
    private PageButton forwardButton;
    private PageButton backButton;
    private ImageButton removeButton;

    public MusicSheetBookScreen(List<BookEntry> entries, int page) {
        super(Component.translatable("item.familiarsongs.ocarina"));
        this.entries = List.copyOf(entries);
        this.page = Math.max(0, Math.min(page, entries.size() - 1));
    }

    public int page() {
        return page;
    }

    @Override
    protected void init() {
        int left = left();
        top = Math.max(2, (height - TOTAL_HEIGHT) / 2);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(width / 2 - 100, top + DONE_BUTTON_Y, 200, 20).build());
        forwardButton = addRenderableWidget(new PageButton(left + 116, top + PAGE_BUTTONS_Y, true, b -> turnPage(1), true));
        backButton = addRenderableWidget(new PageButton(left + 43, top + PAGE_BUTTONS_Y, false, b -> turnPage(-1), true));
        removeButton = addRenderableWidget(new ImageButton(left + TEXT_X + TEXT_WIDTH - REMOVE_SIZE, top + TEXT_Y - 1,
                REMOVE_SIZE, REMOVE_SIZE, REMOVE_SPRITES, b -> confirmRemove()));
        removeButton.setTooltip(Tooltip.create(Component.translatable("familiarsongs.book.remove")));
        updateButtons();
    }

    private int left() {
        return (width - IMAGE_WIDTH) / 2;
    }

    private void turnPage(int delta) {
        page = Math.max(0, Math.min(page + delta, entries.size() - 1));
        updateButtons();
    }

    private void updateButtons() {
        forwardButton.visible = page < entries.size() - 1;
        backButton.visible = page > 0;
        removeButton.visible = !entries.isEmpty();
    }

    private void confirmRemove() {
        BookEntry entry = entries.get(page);
        minecraft.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                // The server removes it and sends the book again; this screen shows until then.
                Services.NETWORK.sendToServer(new RemoveLinkPayload(entry.melody()));
            }
            minecraft.setScreen(this);
        }, Component.translatable("familiarsongs.book.remove.title", entry.name()),
                Component.translatable("familiarsongs.book.remove.message")));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(BookViewScreen.BOOK_LOCATION, left(), top, 0, 0, IMAGE_WIDTH, IMAGE_WIDTH);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int x = left() + TEXT_X;
        int y = top + TEXT_Y;
        if (entries.isEmpty()) {
            drawWrapped(graphics, Component.translatable("familiarsongs.book.empty"), x, y, TEXT_COLOR);
            return;
        }
        Component indicator = Component.translatable("book.pageIndicator", page + 1, entries.size());
        graphics.drawString(font, indicator, left() + 148 - font.width(indicator), top + PAGE_INDICATOR_Y, TEXT_COLOR, false);

        BookEntry entry = entries.get(page);
        FormattedText name = font.substrByWidth(entry.name(), TEXT_WIDTH - REMOVE_SIZE - 3);
        graphics.drawString(font, Language.getInstance().getVisualOrder(name), x, y, TEXT_COLOR, false);
        y += 10;
        Component typeName = typeName(entry);
        if (!typeName.getString().equals(entry.name().getString())) {
            graphics.drawString(font, typeName, x, y, SECONDARY_COLOR, false);
            y += 10;
        }
        int pictureTop = y;
        picture(entry).ifPresent(entity -> renderPicture(graphics, entity, x, pictureTop, mouseX, mouseY));
        y += PICTURE_HEIGHT + 2;

        y = drawWrapped(graphics, Component.translatable("familiarsongs.book.last_seen", dimensionName(entry.dimension())),
                x, y, SECONDARY_COLOR);
        if (entry.pos().isPresent()) {
            BlockPos pos = entry.pos().get();
            graphics.drawString(font, Component.translatable("familiarsongs.book.position", pos.getX(), pos.getY(), pos.getZ()),
                    x, y, SECONDARY_COLOR, false);
            y += 10;
        }
        y += 4;
        y = drawStaff(graphics, entry, x, y);
        drawWrapped(graphics, keys(entry), x, y + 3, TEXT_COLOR);
    }

    private void renderPicture(GuiGraphics graphics, LivingEntity entity, int x, int top, int mouseX, int mouseY) {
        float size = Math.max(entity.getBbHeight(), entity.getBbWidth());
        int scale = Math.max(1, (int) (PICTURE_HEIGHT * 0.8F / size));
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x, top, x + TEXT_WIDTH, top + PICTURE_HEIGHT,
                scale, 0.0625F, mouseX, mouseY, entity);
    }

    /** Draws the melody on a five-line staff (D5 at the bottom). Returns the y below it. */
    private int drawStaff(GuiGraphics graphics, BookEntry entry, int x, int y) {
        Note[] notes = Note.values();
        for (int i = 0; i < notes.length; i++) {
            int lineY = y + i * STAFF_LINE_SPACING;
            graphics.fill(x, lineY, x + TEXT_WIDTH, lineY + 1, STAFF_COLOR);
        }
        List<Note> melody = entry.melody().notes();
        int spacing = Math.min(MAX_NOTE_SPACING, (TEXT_WIDTH - 8) / Math.max(1, melody.size()));
        for (int i = 0; i < melody.size(); i++) {
            int noteX = x + 6 + i * spacing;
            int noteY = y + (notes.length - 1 - melody.get(i).ordinal()) * STAFF_LINE_SPACING;
            graphics.fill(noteX - 2, noteY - 2, noteX + 3, noteY + 3, NOTE_COLOR);
        }
        return y + (notes.length - 1) * STAFF_LINE_SPACING + 3;
    }

    /** The keys to press, in order, as the player has them bound. */
    private static Component keys(BookEntry entry) {
        String keys = entry.melody().notes().stream()
                .map(note -> FsKeyMappings.forNote(note).getTranslatedKeyMessage().getString())
                .collect(Collectors.joining(" · "));
        return Component.literal(keys).withStyle(ChatFormatting.BOLD);
    }

    /** Draws text wrapped to the page width. Returns the y below it. */
    private int drawWrapped(GuiGraphics graphics, Component text, int x, int y, int color) {
        for (FormattedCharSequence line : font.split(text, TEXT_WIDTH)) {
            graphics.drawString(font, line, x, y, color, false);
            y += 9;
        }
        return y;
    }

    private static Component typeName(BookEntry entry) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(entry.type()).map(EntityType::getDescription)
                .orElseGet(() -> Component.literal(entry.type().toString()));
    }

    /** Our own translation for the vanilla dimensions (1.21.1 has none); the dimension id for others. */
    private static Component dimensionName(ResourceKey<Level> dimension) {
        String id = dimension.location().toString();
        return Component.translatableWithFallback(
                "familiarsongs.dimension." + dimension.location().getNamespace() + "." + dimension.location().getPath(), id);
    }

    /** The page's entity, created from its saved look; empty if it cannot be drawn (unknown type, not living, error). */
    private Optional<LivingEntity> picture(BookEntry entry) {
        return pictures.computeIfAbsent(page, p -> createPicture(entry));
    }

    private Optional<LivingEntity> createPicture(BookEntry entry) {
        Optional<EntityType<?>> type = BuiltInRegistries.ENTITY_TYPE.getOptional(entry.type());
        if (type.isEmpty() || minecraft.level == null) {
            return Optional.empty();
        }
        try {
            Entity entity = type.get().create(minecraft.level);
            if (!(entity instanceof LivingEntity living)) {
                return Optional.empty();
            }
            if (!entry.appearance().isEmpty()) {
                living.load(entry.appearance());
            }
            return Optional.of(living);
        } catch (RuntimeException e) {
            FamiliarSongs.LOGGER.warn("Cannot draw {} in the music sheet book", entry.type(), e);
            return Optional.empty();
        }
    }
}
