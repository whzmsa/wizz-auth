package me.whzmsa.mc.wizz.auth;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import me.whzmsa.mc.wizz.core.LegacyText;
import me.whzmsa.mc.wizz.auth.hold.HoldManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Login/register system for offline-mode (online-mode=false) servers.
 *
 * <p>Players must register or log in before they can move, chat, or interact.
 * While waiting they are held by {@link HoldManager}, surrounded by end portal
 * blocks so they appear to be in the End. No player is teleported anywhere.
 */
public final class AuthManager {
	private static final Map<UUID, Session> SESSIONS = new HashMap<>();

	private static AuthConfig config = new AuthConfig();
	private static boolean active;
	private static PasswordWorker passwordWorker;

	private AuthManager() {
	}

	public static void init() {
		config = AuthConfig.load(FabricLoader.getInstance().getConfigDir().resolve("auth.json"));
		AccountStore.load();

		AuthCommands.register();

		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			// Offline-mode servers only; singleplayer/LAN worlds never need this.
			active = server.isDedicatedServer() && config.isEnabled(server);

			if (active) {
				passwordWorker = new PasswordWorker(server::execute);
				WizzAuth.LOGGER.info("Offline-mode login system enabled");
			}
		});

		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			active = false;
			SESSIONS.clear();
			if (passwordWorker != null) {
				passwordWorker.close();
				passwordWorker = null;
			}
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> beginAuth(handler.getPlayer()));

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> SESSIONS.remove(handler.getPlayer().getUUID()));
		ServerTickEvents.END_SERVER_TICK.register(AuthManager::onTick);
	}

	public static boolean isActive() {
		return active;
	}

	/**
	 * Starts the login hold for a player if auth is active.
	 *
	 * @return true if the player is now held for authentication
	 */
	public static boolean beginAuth(ServerPlayer player) {
		if (!active) {
			return false;
		}

		Session session = new Session(System.currentTimeMillis());
		SESSIONS.put(player.getUUID(), session);
		HoldManager.hold(player);

		info(player, "This server uses offline-mode accounts.");
		promptLogin(player);
		return true;
	}

	/** Tells the player which auth command they need to run. */
	public static void promptLogin(ServerPlayer player) {
		if (AccountStore.has(player.getUUID())) {
			info(player, "Please log in with /login <password>.");
		} else {
			info(player, "Please register with /register <password> <password>.");
		}
	}

	private static void onTick(MinecraftServer server) {
		if (!active || SESSIONS.isEmpty() || config.timeoutSeconds <= 0) {
			return;
		}

		long now = System.currentTimeMillis();

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Session session = SESSIONS.get(player.getUUID());

			if (session == null) {
				continue;
			}

			if (now - session.joinedAt > config.timeoutMillis()) {
				SESSIONS.remove(player.getUUID());
				player.connection.disconnect(errorText("Login timed out."));
			}
		}
	}

	public static boolean login(ServerPlayer player, String password) {
		if (!active) {
			error(player, "The login system is disabled.");
			return false;
		}

		Session session = SESSIONS.get(player.getUUID());
		if (session == null) {
			info(player, "You are already logged in.");
			return true;
		}
		if (session.pending) {
			error(player, "An authentication request is already in progress.");
			return false;
		}

		AccountStore.Account account = AccountStore.get(player.getUUID());
		if (account == null) {
			error(player, "You are not registered. Use /register <password> <password>.");
			return false;
		}

		String hash = account.hash;
		return submit(player, session, () -> PasswordHasher.verify(password, hash), (valid, failure) -> {
			if (failure != null) {
				passwordFailure(player, failure);
			} else if (valid) {
				authenticate(player);
			} else {
				session.attempts++;
				if (config.maxLoginAttempts > 0 && session.attempts >= config.maxLoginAttempts) {
					SESSIONS.remove(player.getUUID());
					player.connection.disconnect(errorText("Too many failed login attempts."));
				} else if (config.maxLoginAttempts > 0) {
					error(player, "Wrong password. Attempts left: " + (config.maxLoginAttempts - session.attempts) + ".");
				} else {
					error(player, "Wrong password.");
				}
			}
		});
	}

	public static boolean register(ServerPlayer player, String password, String confirmation) {
		if (!active) {
			error(player, "The login system is disabled.");
			return false;
		}

		Session session = SESSIONS.get(player.getUUID());
		if (session == null) {
			info(player, "You are already logged in.");
			return true;
		}
		if (session.pending) {
			error(player, "An authentication request is already in progress.");
			return false;
		}

		if (AccountStore.has(player.getUUID())) {
			error(player, "This account is already registered. Use /login <password>.");
			return false;
		}

		if (password.length() < config.minPasswordLength) {
			error(player, "Password must be at least " + config.minPasswordLength + " characters long.");
			return false;
		}

		if (password.length() > config.maxPasswordLength) {
			error(player, "Password must be at most " + config.maxPasswordLength + " characters long.");
			return false;
		}

		if (!password.equals(confirmation)) {
			error(player, "The passwords do not match.");
			return false;
		}

		return submit(player, session, () -> PasswordHasher.hash(password), (hash, failure) -> {
			if (failure != null) {
				passwordFailure(player, failure);
			} else if (AccountStore.has(player.getUUID())) {
				error(player, "This account is already registered. Use /login <password>.");
			} else {
				AccountStore.put(player.getUUID(), new AccountStore.Account(
					player.getGameProfile().name(), hash, System.currentTimeMillis()));
				authenticate(player);
				info(player, "Account registered and logged in.");
			}
		});
	}

	private static <T> boolean submit(ServerPlayer player, Session session, java.util.function.Supplier<T> operation,
			java.util.function.BiConsumer<T, RuntimeException> completion) {
		MinecraftServer server = player.level().getServer();
		session.pending = true;
		boolean accepted = passwordWorker != null && passwordWorker.submit(operation, (result, failure) -> {
			// Only the original, still-connected session can consume this result.
			if (!active || SESSIONS.get(player.getUUID()) != session
					|| server.getPlayerList().getPlayer(player.getUUID()) != player) {
				return;
			}
			session.pending = false;
			if (config.timeoutSeconds > 0 && System.currentTimeMillis() - session.joinedAt > config.timeoutMillis()) {
				SESSIONS.remove(player.getUUID());
				player.connection.disconnect(errorText("Login timed out."));
				return;
			}
			completion.accept(result, failure);
		});
		if (!accepted) {
			session.pending = false;
			error(player, "Authentication is busy. Please try again.");
		}
		return accepted;
	}

	private static void passwordFailure(ServerPlayer player, RuntimeException failure) {
		WizzAuth.LOGGER.error("Password operation failed for {} ({})", player.getGameProfile().name(), failure.getClass().getSimpleName());
		error(player, "Authentication failed. Please try again.");
	}

	/** Used by the packet mixin to reject everything except /login and /register. */
	public static boolean isAuthCommand(String command) {
		String normalized = command.trim().toLowerCase(Locale.ROOT);

		if (normalized.startsWith("/")) {
			normalized = normalized.substring(1);
		}

		return normalized.equals("login") || normalized.startsWith("login ")
			|| normalized.equals("register") || normalized.startsWith("register ");
	}

	/** Reminder when a held player tries to chat or run commands. */
	public static void warnLoginRequired(ServerPlayer player) {
		if (AccountStore.has(player.getUUID())) {
			error(player, "Log in first with /login <password>.");
		} else {
			error(player, "Register first with /register <password> <password>.");
		}
	}

	private static void authenticate(ServerPlayer player) {
		SESSIONS.remove(player.getUUID());
		HoldManager.release(player);
		info(player, "Logged in successfully.");
	}

	private static void info(ServerPlayer player, String text) {
		player.sendSystemMessage(prefix().append(Component.literal(text).withStyle(ChatFormatting.GRAY)));
	}

	private static void error(ServerPlayer player, String text) {
		player.sendSystemMessage(errorText(text));
	}

	private static MutableComponent prefix() {
		return LegacyText.parse("&b[Wizz] ");
	}

	private static Component errorText(String text) {
		return prefix().append(Component.literal(text).withStyle(ChatFormatting.RED));
	}

	private static final class Session {
		private final long joinedAt;
		private int attempts;
		private boolean pending;

		private Session(long joinedAt) {
			this.joinedAt = joinedAt;
		}
	}
}
