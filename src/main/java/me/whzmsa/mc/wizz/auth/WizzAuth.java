package me.whzmsa.mc.wizz.auth;
import me.whzmsa.mc.wizz.auth.hold.HoldManager;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
public final class WizzAuth implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("wizz_auth");
    @Override public void onInitialize() { HoldManager.init(); AuthManager.init(); }
}
