package io.github.kio7po.familiarsongs.client;

import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

/**
 * How the index pages of the music sheet book lay out their links. The book decides which links go on each index page
 * from {@link #capacity}, and asks the layout for one widget per link.
 */
interface BookIndexLayout {
    /** How many links fit in an area of this size (at least one). */
    int capacity(int width, int height);

    /** The widget for the link in {@code slot} (0 for the first one on the page) of an area starting at (x, y). */
    AbstractWidget entry(Link link, int slot, int x, int y, int width);

    /**
     * What a layout needs to show one link.
     *
     * @param pageNumber the link's page, counted from 1 as the page indicator does
     * @param picture    the creature's picture, created on first use; empty if it cannot be drawn
     * @param open       opens the link's page
     */
    record Link(Component name, int pageNumber, Supplier<Optional<LivingEntity>> picture, Button.OnPress open) {
    }
}
