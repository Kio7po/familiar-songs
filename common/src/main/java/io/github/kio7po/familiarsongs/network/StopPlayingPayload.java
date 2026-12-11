package io.github.kio7po.familiarsongs.network;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: the player closed the ocarina (Esc). */
public record StopPlayingPayload() implements CustomPacketPayload {
    public static final StopPlayingPayload INSTANCE = new StopPlayingPayload();
    public static final Type<StopPlayingPayload> TYPE = new Type<>(FamiliarSongs.id("stop_playing"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StopPlayingPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<StopPlayingPayload> type() {
        return TYPE;
    }
}
