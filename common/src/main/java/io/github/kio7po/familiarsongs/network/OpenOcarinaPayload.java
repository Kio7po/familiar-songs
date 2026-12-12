package io.github.kio7po.familiarsongs.network;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server → client: a minigame session started; open the ocarina screen.
 *
 * @param title         shown above the staff
 * @param attemptLength notes per attempt: once the staff holds this many, the next note starts a new attempt
 *                      on a clear staff. 0 means no attempts (the summon minigame).
 */
public record OpenOcarinaPayload(Component title, int attemptLength) implements CustomPacketPayload {
    public static final Type<OpenOcarinaPayload> TYPE = new Type<>(FamiliarSongs.id("open_ocarina"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenOcarinaPayload> CODEC = StreamCodec.composite(
            ComponentSerialization.TRUSTED_STREAM_CODEC, OpenOcarinaPayload::title,
            ByteBufCodecs.VAR_INT, OpenOcarinaPayload::attemptLength,
            OpenOcarinaPayload::new);

    @Override
    public Type<OpenOcarinaPayload> type() {
        return TYPE;
    }
}
