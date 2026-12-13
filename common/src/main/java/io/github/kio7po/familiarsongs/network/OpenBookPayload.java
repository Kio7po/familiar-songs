package io.github.kio7po.familiarsongs.network;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.book.BookEntry;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** Server → client: open the music sheet book with these pages, or refresh it if it is open. */
public record OpenBookPayload(List<BookEntry> entries) implements CustomPacketPayload {
    public static final Type<OpenBookPayload> TYPE = new Type<>(FamiliarSongs.id("open_book"));
    private static final StreamCodec<RegistryFriendlyByteBuf, BookEntry> ENTRY_CODEC = StreamCodec.composite(
            FsCodecs.MELODY.cast(), BookEntry::melody,
            ComponentSerialization.TRUSTED_STREAM_CODEC, BookEntry::name,
            ResourceLocation.STREAM_CODEC.cast(), BookEntry::type,
            ResourceKey.streamCodec(Registries.DIMENSION).cast(), BookEntry::dimension,
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC).cast(), BookEntry::pos,
            ByteBufCodecs.COMPOUND_TAG.cast(), BookEntry::appearance,
            BookEntry::new);
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenBookPayload> CODEC = ENTRY_CODEC
            .apply(ByteBufCodecs.list())
            .map(OpenBookPayload::new, OpenBookPayload::entries);

    public OpenBookPayload {
        entries = List.copyOf(entries);
    }

    @Override
    public Type<OpenBookPayload> type() {
        return TYPE;
    }
}
