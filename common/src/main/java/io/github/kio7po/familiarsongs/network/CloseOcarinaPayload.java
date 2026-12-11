package io.github.kio7po.familiarsongs.network;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → client: the session ended; close the ocarina screen if it is open. */
public record CloseOcarinaPayload() implements CustomPacketPayload {
    public static final CloseOcarinaPayload INSTANCE = new CloseOcarinaPayload();
    public static final Type<CloseOcarinaPayload> TYPE = new Type<>(FamiliarSongs.id("close_ocarina"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CloseOcarinaPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<CloseOcarinaPayload> type() {
        return TYPE;
    }
}
