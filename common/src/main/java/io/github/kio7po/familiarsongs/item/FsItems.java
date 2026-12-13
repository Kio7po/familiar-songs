package io.github.kio7po.familiarsongs.item;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import java.util.function.BiConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** The mod's items. Each loader calls {@link #register} at its item registration time. */
public final class FsItems {
    public static final ResourceLocation OCARINA_ID = FamiliarSongs.id("ocarina");
    public static final ResourceLocation UNFIRED_OCARINA_ID = FamiliarSongs.id("unfired_ocarina");

    private static Item ocarina;
    private static Item unfiredOcarina;

    private FsItems() {
    }

    /** Creates the items and passes each one to the loader's registry. */
    public static void register(BiConsumer<ResourceLocation, Item> registry) {
        ocarina = new OcarinaItem(new Item.Properties().stacksTo(1));
        registry.accept(OCARINA_ID, ocarina);
        unfiredOcarina = new Item(new Item.Properties().stacksTo(1));
        registry.accept(UNFIRED_OCARINA_ID, unfiredOcarina);
    }

    public static Item ocarina() {
        if (ocarina == null) {
            throw new IllegalStateException("Items are not registered yet");
        }
        return ocarina;
    }

    /** The crafted ocarina before it is cooked in a furnace. */
    public static Item unfiredOcarina() {
        if (unfiredOcarina == null) {
            throw new IllegalStateException("Items are not registered yet");
        }
        return unfiredOcarina;
    }
}
