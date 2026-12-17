package io.github.kio7po.familiarsongs.neoforge;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.ServerEvents;
import io.github.kio7po.familiarsongs.book.MusicSheetBook;
import io.github.kio7po.familiarsongs.client.OcarinaClient;
import io.github.kio7po.familiarsongs.config.FsClientConfig;
import io.github.kio7po.familiarsongs.config.FsConfig;
import io.github.kio7po.familiarsongs.item.FsItems;
import io.github.kio7po.familiarsongs.particle.FsParticles;
import io.github.kio7po.familiarsongs.item.OcarinaEntityUse;
import io.github.kio7po.familiarsongs.minigame.Minigames;
import io.github.kio7po.familiarsongs.network.CloseOcarinaPayload;
import io.github.kio7po.familiarsongs.network.OcarinaEffectPayload;
import io.github.kio7po.familiarsongs.network.NotePlayedPayload;
import io.github.kio7po.familiarsongs.network.OcarinaStatusPayload;
import io.github.kio7po.familiarsongs.network.OpenBookPayload;
import io.github.kio7po.familiarsongs.network.OpenOcarinaPayload;
import io.github.kio7po.familiarsongs.network.RemoveLinkPayload;
import io.github.kio7po.familiarsongs.network.StopPlayingPayload;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * NeoForge entry point: registers the server and client configs (natively), items, particle types and payloads,
 * and forwards NeoForge events to {@link ServerEvents}.
 */
@Mod(FamiliarSongs.MOD_ID)
public final class FamiliarSongsNeoForge {
    public FamiliarSongsNeoForge(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, FsConfig.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, FsClientConfig.SPEC);

        modBus.addListener((RegisterEvent e) -> e.register(Registries.ITEM, helper -> FsItems.register(helper::register)));
        modBus.addListener((RegisterEvent e) -> e.register(Registries.PARTICLE_TYPE, helper -> FsParticles.register(helper::register)));
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                e.accept(FsItems.ocarina());
                e.accept(FsItems.unfiredOcarina());
            }
        });
        modBus.addListener(FamiliarSongsNeoForge::registerPayloads);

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
        // Fired on both client and server, before the entity's own action.
        bus.addListener((PlayerInteractEvent.EntityInteract e) -> {
            InteractionResult result = OcarinaEntityUse.onUseEntity(e.getEntity(), e.getHand(), e.getTarget());
            if (result != InteractionResult.PASS) {
                e.setCancellationResult(result);
                e.setCanceled(true);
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
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                ServerEvents.onPlayerLeave(player);
            }
        });
        bus.addListener((RegisterCommandsEvent e) -> ServerEvents.registerCommands(e.getDispatcher()));
    }

    /** Client handlers only run on the client, so their classes are never loaded on a dedicated server. */
    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(NotePlayedPayload.TYPE, NotePlayedPayload.CODEC,
                (payload, context) -> Minigames.onNote((ServerPlayer) context.player(), payload.note()));
        registrar.playToServer(StopPlayingPayload.TYPE, StopPlayingPayload.CODEC,
                (payload, context) -> Minigames.onStopPlaying((ServerPlayer) context.player()));
        registrar.playToServer(RemoveLinkPayload.TYPE, RemoveLinkPayload.CODEC,
                (payload, context) -> MusicSheetBook.onRemove((ServerPlayer) context.player(), payload.melody()));
        registrar.playToClient(OpenOcarinaPayload.TYPE, OpenOcarinaPayload.CODEC, (payload, context) -> OcarinaClient.onOpen(payload.title(), payload.attemptLength()));
        registrar.playToClient(OcarinaStatusPayload.TYPE, OcarinaStatusPayload.CODEC,
                (payload, context) -> OcarinaClient.onStatus(payload.status(), payload.guide()));
        registrar.playToClient(OpenBookPayload.TYPE, OpenBookPayload.CODEC, (payload, context) -> OcarinaClient.onOpenBook(payload.entries()));
        registrar.playToClient(OcarinaEffectPayload.TYPE, OcarinaEffectPayload.CODEC, (payload, context) -> OcarinaClient.onEffect(payload.effect()));
        registrar.playToClient(CloseOcarinaPayload.TYPE, CloseOcarinaPayload.CODEC, (payload, context) -> OcarinaClient.onClose());
    }
}
