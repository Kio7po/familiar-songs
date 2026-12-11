package io.github.kio7po.familiarsongs.network;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.link.Note;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server → client: news about the open minigame.
 *
 * @param status message shown under the staff
 * @param guide  notes shown greyed on the staff as a guide; empty for none
 */
public record OcarinaStatusPayload(Component status, List<Note> guide) implements CustomPacketPayload {
    public static final Type<OcarinaStatusPayload> TYPE = new Type<>(FamiliarSongs.id("ocarina_status"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OcarinaStatusPayload> CODEC = StreamCodec.composite(
            ComponentSerialization.TRUSTED_STREAM_CODEC, OcarinaStatusPayload::status,
            FsCodecs.NOTE.apply(ByteBufCodecs.list()).cast(), OcarinaStatusPayload::guide,
            OcarinaStatusPayload::new);

    public OcarinaStatusPayload {
        guide = List.copyOf(guide);
    }

    @Override
    public Type<OcarinaStatusPayload> type() {
        return TYPE;
    }
}
