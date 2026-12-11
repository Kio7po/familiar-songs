package io.github.kio7po.familiarsongs.network;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → client: a summon session started; open the ocarina screen. */
public record OpenOcarinaPayload() implements CustomPacketPayload {
    public static final OpenOcarinaPayload INSTANCE = new OpenOcarinaPayload();
    public static final Type<OpenOcarinaPayload> TYPE = new Type<>(FamiliarSongs.id("open_ocarina"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenOcarinaPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<OpenOcarinaPayload> type() {
        return TYPE;
    }
}
