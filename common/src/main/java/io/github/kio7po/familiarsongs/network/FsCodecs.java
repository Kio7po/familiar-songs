package io.github.kio7po.familiarsongs.network;

import io.github.kio7po.familiarsongs.link.Melody;
import io.github.kio7po.familiarsongs.link.Note;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Stream codecs shared by several payloads. */
final class FsCodecs {
    static final StreamCodec<ByteBuf, Note> NOTE = ByteBufCodecs.idMapper(i -> Note.values()[i], Note::ordinal);
    static final StreamCodec<ByteBuf, Melody> MELODY = NOTE.apply(ByteBufCodecs.list()).map(Melody::new, Melody::notes);

    private FsCodecs() {
    }
}
