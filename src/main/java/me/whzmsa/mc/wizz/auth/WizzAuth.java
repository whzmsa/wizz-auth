package me.whzmsa.mc.wizz.auth;

import me.whzmsa.mc.wizz.auth.hold.HoldManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

public final class WizzAuth implements ModInitializer {
    @Override public void onInitialize() {
        AuthManager.init(FabricLoader.getInstance().getConfigDir());
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> AuthCommands.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTED.register(AuthManager::serverStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> AuthManager.serverStopping());
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> AuthManager.beginAuth(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            HoldManager.disconnect(handler.getPlayer());
            AuthManager.disconnect(handler.getPlayer());
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> { HoldManager.onTick(server); AuthManager.onTick(server); });
    }
}
