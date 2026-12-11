package io.github.kio7po.familiarsongs.network;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.link.Note;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: the player played a note on the open ocarina. */
public record NotePlayedPayload(Note note) implements CustomPacketPayload {
    public static final Type<NotePlayedPayload> TYPE = new Type<>(FamiliarSongs.id("note_played"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NotePlayedPayload> CODEC = ByteBufCodecs.idMapper(
                    i -> Note.values()[i], Note::ordinal)
            .<RegistryFriendlyByteBuf>cast()
            .map(NotePlayedPayload::new, NotePlayedPayload::note);

    @Override
    public Type<NotePlayedPayload> type() {
        return TYPE;
    }
}
