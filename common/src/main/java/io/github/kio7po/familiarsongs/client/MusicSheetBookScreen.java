package io.github.kio7po.familiarsongs.client;

import com.mojang.math.Axis;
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
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * The music sheet book (spec §8), with the vanilla book look: index pages listing every link, then one page per link.
 * Each link page shows the entity (name, type, picture, where it was last seen) and its melody (a staff and the keys
 * to press), and has a button to remove the link after a confirmation. Every page but the first has a button back to
 * the first index page. The pages come from the server ({@code OpenBookPayload}).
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
    private static final int MAX_NOTE_SPACING = 14;
    private static final int REMOVE_SIZE = 12;
    private static final int INDEX_ROW_HEIGHT = 10;
    /** Top of the first row on the first index page, below its title. */
    private static final int INDEX_FIRST_ROWS_Y = TEXT_Y + 14;
    /** Bottom of the last row: above the page arrows. */
    private static final int INDEX_BOTTOM = PAGE_BUTTONS_Y - 2;
    private static final int FIRST_INDEX_ROWS = (INDEX_BOTTOM - INDEX_FIRST_ROWS_Y) / INDEX_ROW_HEIGHT;
    private static final int INDEX_ROWS = (INDEX_BOTTOM - TEXT_Y) / INDEX_ROW_HEIGHT;
    /** The "back to index" button: vanilla's page-turn arrow (23 x 13) turned to point up. */
    private static final int TO_INDEX_WIDTH = 13;
    private static final int TO_INDEX_HEIGHT = 23;
    private static final int TO_INDEX_Y = 6;
    private static final ResourceLocation PAGE_ARROW = ResourceLocation.withDefaultNamespace("widget/page_backward");
    private static final ResourceLocation PAGE_ARROW_HIGHLIGHTED =
            ResourceLocation.withDefaultNamespace("widget/page_backward_highlighted");
    private static final int LINK_HOVER_COLOR = 0xFF2A4BA8;
    private static final int TEXT_COLOR = 0xFF000000;
    private static final int SECONDARY_COLOR = 0xFF555555;
    private static final Staff STAFF = new Staff(5, 5, 5, 0xFF8B7355);
    private static final WidgetSprites REMOVE_SPRITES = new WidgetSprites(
            FamiliarSongs.id("book/remove"), FamiliarSongs.id("book/remove_highlighted"));

    private final List<BookEntry> entries;
    /** Picture of each link's entity (by its position in {@link #entries}), created on first use; an absent value means it cannot be drawn. */
    private final Map<Integer, Optional<LivingEntity>> pictures = new HashMap<>();
    /** Index pages first, then one page per link. */
    private final int indexPages;
    private int page;
    /** Top of the book texture on the screen. */
    private int top;
    private PageButton forwardButton;
    private PageButton backButton;
    private ImageButton removeButton;

    public MusicSheetBookScreen(List<BookEntry> entries, int page) {
        super(Component.translatable("item.familiarsongs.ocarina"));
        this.entries = List.copyOf(entries);
        this.indexPages = indexPages(entries.size());
        this.page = Math.max(0, Math.min(page, pageCount() - 1));
    }

    /** Index pages needed for this many links: none without links. */
    static int indexPages(int links) {
        if (links == 0) {
            return 0;
        }
        return 1 + Math.max(0, (links - FIRST_INDEX_ROWS + INDEX_ROWS - 1) / INDEX_ROWS);
    }

    private int pageCount() {
        return indexPages + entries.size();
    }

    /** The link shown on the current page, or -1 on an index page. */
    private int entryIndex() {
        return page < indexPages ? -1 : page - indexPages;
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
        removeButton = addRenderableWidget(new ImageButton(left + TEXT_X + TEXT_WIDTH - REMOVE_SIZE, top + TEXT_Y - 2,
                REMOVE_SIZE, REMOVE_SIZE, REMOVE_SPRITES, b -> confirmRemove()));
        removeButton.setTooltip(Tooltip.create(Component.translatable("familiarsongs.book.remove")));
        if (page > 0) {
            Button toIndex = addRenderableWidget(new ToIndexButton(left + TEXT_X, top + TO_INDEX_Y, b -> goTo(0)));
            toIndex.setTooltip(Tooltip.create(toIndex.getMessage()));
        }
        if (page < indexPages) {
            addIndexRows(left + TEXT_X);
        }
        updateButtons();
    }

    /** One clickable row per link listed on the current index page. */
    private void addIndexRows(int x) {
        int first = page == 0 ? 0 : FIRST_INDEX_ROWS + (page - 1) * INDEX_ROWS;
        int rows = page == 0 ? FIRST_INDEX_ROWS : INDEX_ROWS;
        int y = top + (page == 0 ? INDEX_FIRST_ROWS_Y : TEXT_Y);
        for (int i = first; i < Math.min(entries.size(), first + rows); i++) {
            int target = indexPages + i;
            addRenderableWidget(new IndexRow(x, y, entries.get(i).name(), target + 1, b -> goTo(target)));
            y += INDEX_ROW_HEIGHT;
        }
    }

    private int left() {
        return (width - IMAGE_WIDTH) / 2;
    }

    private void turnPage(int delta) {
        goTo(page + delta);
    }

    private void goTo(int target) {
        page = Math.max(0, Math.min(target, pageCount() - 1));
        rebuildWidgets();
    }

    private void updateButtons() {
        forwardButton.visible = page < pageCount() - 1;
        backButton.visible = page > 0;
        removeButton.visible = entryIndex() >= 0;
    }

    private void confirmRemove() {
        BookEntry entry = entries.get(entryIndex());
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
        Component indicator = Component.translatable("book.pageIndicator", page + 1, pageCount());
        graphics.drawString(font, indicator, left() + 148 - font.width(indicator), top + PAGE_INDICATOR_Y, TEXT_COLOR, false);
        if (page == 0) {
            graphics.drawString(font, Component.translatable("familiarsongs.book.index").withStyle(ChatFormatting.BOLD),
                    x, y, TEXT_COLOR, false);
        }
        int entryIndex = entryIndex();
        if (entryIndex < 0) {
            return;
        }

        BookEntry entry = entries.get(entryIndex);
        FormattedText name = font.substrByWidth(entry.name(), TEXT_WIDTH - REMOVE_SIZE - 3);
        graphics.drawString(font, Language.getInstance().getVisualOrder(name), x, y, TEXT_COLOR, false);
        y += 10;
        Component typeName = typeName(entry);
        if (!typeName.getString().equals(entry.name().getString())) {
            graphics.drawString(font, typeName, x, y, SECONDARY_COLOR, false);
            y += 10;
        }
        int pictureTop = y;
        picture(entryIndex, entry).ifPresent(entity -> renderPicture(graphics, entity, x, pictureTop, mouseX, mouseY));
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
        STAFF.drawLines(graphics, x, x + TEXT_WIDTH, y);
        List<Note> melody = entry.melody().notes();
        int spacing = Math.min(MAX_NOTE_SPACING, (TEXT_WIDTH - 8) / Math.max(1, melody.size()));
        for (int i = 0; i < melody.size(); i++) {
            STAFF.drawNote(graphics, x + 6 + i * spacing, y, melody.get(i), NoteColors.of(melody.get(i)));
        }
        return STAFF.bottom(y) + 3;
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

    /** The link's entity, created from its saved look; empty if it cannot be drawn (unknown type, not living, error). */
    private Optional<LivingEntity> picture(int entryIndex, BookEntry entry) {
        return pictures.computeIfAbsent(entryIndex, i -> createPicture(entry));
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

    /** A row of the index: the link's name and its page number; clicking it opens that page. */
    private final class IndexRow extends Button {
        private final int pageNumber;

        IndexRow(int x, int y, Component name, int pageNumber, OnPress onPress) {
            super(x, y, TEXT_WIDTH, INDEX_ROW_HEIGHT, name, onPress, DEFAULT_NARRATION);
            this.pageNumber = pageNumber;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int color = isHoveredOrFocused() ? LINK_HOVER_COLOR : TEXT_COLOR;
            String number = Integer.toString(pageNumber);
            int numberWidth = font.width(number);
            // Plain text: the whole index is drawn in one colour.
            String name = getMessage().getString();
            int room = getWidth() - numberWidth - 6;
            if (font.width(name) > room) {
                name = font.plainSubstrByWidth(name, room - font.width("…")).stripTrailing() + "…";
            }
            Component shown = Component.literal(name);
            if (isHoveredOrFocused()) {
                shown = shown.copy().withStyle(ChatFormatting.UNDERLINE);
            }
            graphics.drawString(font, shown, getX(), getY() + 1, color, false);
            graphics.drawString(font, number, getX() + getWidth() - numberWidth, getY() + 1, color, false);
        }

        @Override
        public void playDownSound(SoundManager sounds) {
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F));
        }
    }

    /** Back to the first index page: vanilla's page-turn arrow, turned to point up. */
    private static final class ToIndexButton extends Button {
        ToIndexButton(int x, int y, OnPress onPress) {
            super(x, y, TO_INDEX_WIDTH, TO_INDEX_HEIGHT, Component.translatable("familiarsongs.book.to_index"), onPress,
                    DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.pose().pushPose();
            // The backward arrow points left; a quarter turn clockwise makes it point up.
            graphics.pose().translate(getX() + TO_INDEX_WIDTH, getY(), 0);
            graphics.pose().mulPose(Axis.ZP.rotationDegrees(90));
            graphics.blitSprite(isHoveredOrFocused() ? PAGE_ARROW_HIGHLIGHTED : PAGE_ARROW, 0, 0, TO_INDEX_HEIGHT, TO_INDEX_WIDTH);
            graphics.pose().popPose();
        }

        @Override
        public void playDownSound(SoundManager sounds) {
            sounds.play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F));
        }
    }
}
