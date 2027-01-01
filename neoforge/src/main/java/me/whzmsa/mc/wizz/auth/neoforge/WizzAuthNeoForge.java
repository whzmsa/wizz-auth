package me.whzmsa.mc.wizz.auth.neoforge;

import me.whzmsa.mc.wizz.auth.AuthCommands;
import me.whzmsa.mc.wizz.auth.AuthManager;
import me.whzmsa.mc.wizz.auth.hold.HoldManager;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("wizz_auth")
public final class WizzAuthNeoForge {
    public WizzAuthNeoForge() {
        AuthManager.init(FMLPaths.CONFIGDIR.get());
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> AuthCommands.register(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> AuthManager.serverStarted(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> AuthManager.serverStopping());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> { HoldManager.onTick(e.getServer()); AuthManager.onTick(e.getServer()); });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) AuthManager.beginAuth(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) { HoldManager.disconnect(player); AuthManager.disconnect(player); }
        });
    }
}
