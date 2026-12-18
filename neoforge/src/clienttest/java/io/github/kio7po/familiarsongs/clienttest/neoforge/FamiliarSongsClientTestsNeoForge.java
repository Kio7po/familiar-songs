package io.github.kio7po.familiarsongs.clienttest.neoforge;

import io.github.kio7po.familiarsongs.FamiliarSongs;
import io.github.kio7po.familiarsongs.clienttest.FamiliarSongsClientTests;
import io.github.kio7po.familiarsongs.clienttest.harness.ClientTestRunner;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Runs the client tests on NeoForge, at the end of each client tick. The config screen is opened through the mod's {@link IConfigScreenFactory}, as the mod list does. */
@Mod(value = "familiarsongs_clienttest", dist = Dist.CLIENT)
public final class FamiliarSongsClientTestsNeoForge {
    public FamiliarSongsClientTestsNeoForge() {
        ClientTestRunner runner = FamiliarSongsClientTests.runner(parent -> {
            var mod = ModList.get().getModContainerById(FamiliarSongs.MOD_ID).orElseThrow();
            return IConfigScreenFactory.getForMod(mod.getModInfo()).map(f -> f.createScreen(mod, parent)).orElse(null);
        });
        if (runner != null) {
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> runner.tick(Minecraft.getInstance()));
        }
    }
}
