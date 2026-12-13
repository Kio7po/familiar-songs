package io.github.kio7po.familiarsongs.network;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.link.Melody;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: the player confirmed removing their link with this melody in the book. */
public record RemoveLinkPayload(Melody melody) implements CustomPacketPayload {
    public static final Type<RemoveLinkPayload> TYPE = new Type<>(FamiliarSongs.id("remove_link"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RemoveLinkPayload> CODEC = FsCodecs.MELODY
            .<RegistryFriendlyByteBuf>cast()
            .map(RemoveLinkPayload::new, RemoveLinkPayload::melody);

    @Override
    public Type<RemoveLinkPayload> type() {
        return TYPE;
    }
}
