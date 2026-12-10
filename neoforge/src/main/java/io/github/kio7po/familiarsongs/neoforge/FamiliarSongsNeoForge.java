package io.github.kio7po.familiarsongs.neoforge;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.ServerEvents;
import io.github.kio7po.familiarsongs.config.FsConfig;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** NeoForge entry point: registers the config natively and forwards NeoForge events to {@link ServerEvents}. */
@Mod(FamiliarSongs.MOD_ID)
public final class FamiliarSongsNeoForge {
    public FamiliarSongsNeoForge(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, FsConfig.SPEC);

        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener((EntityJoinLevelEvent e) -> {
            if (!e.getLevel().isClientSide()) {
                ServerEvents.onEntityLoad(e.getEntity());
            }
        });
        bus.addListener((EntityLeaveLevelEvent e) -> {
            if (!e.getLevel().isClientSide()) {
                ServerEvents.onEntityUnload(e.getEntity());
            }
        });
        bus.addListener((ServerTickEvent.Post e) -> ServerEvents.onServerTick(e.getServer()));
        bus.addListener((ServerStoppingEvent e) -> ServerEvents.onServerStopping());
        // Lowest priority and not cancelled: the entity really died (Fabric's AFTER_DEATH equivalent).
        bus.addListener(EventPriority.LOWEST, (LivingDeathEvent e) -> {
            if (!e.getEntity().level().isClientSide()) {
                ServerEvents.onLivingDeath(e.getEntity());
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                ServerEvents.onPlayerJoin(player);
            }
        });
        bus.addListener((RegisterCommandsEvent e) -> ServerEvents.registerCommands(e.getDispatcher()));
    }
}
