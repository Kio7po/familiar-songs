package io.github.kio7po.familiarsongs.network;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server → client: play an animation on the open ocarina screen. Sent before {@link CloseOcarinaPayload}. */
public record OcarinaEffectPayload(Effect effect) implements CustomPacketPayload {
    public static final Type<OcarinaEffectPayload> TYPE = new Type<>(FamiliarSongs.id("ocarina_effect"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OcarinaEffectPayload> CODEC = ByteBufCodecs.idMapper(
            i -> Effect.values()[i], Effect::ordinal).<RegistryFriendlyByteBuf>cast().map(OcarinaEffectPayload::new, OcarinaEffectPayload::effect);

    public enum Effect {
        /** The melody was played correctly to the end. */
        SUCCESS,
        /** The melody was wrong, or what it should do failed. */
        ERROR
    }

    @Override
    public Type<OcarinaEffectPayload> type() {
        return TYPE;
    }
}
