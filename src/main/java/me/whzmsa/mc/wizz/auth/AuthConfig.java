package me.whzmsa.mc.wizz.auth;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import me.whzmsa.mc.wizz.auth.WizzAuth;
import net.minecraft.server.MinecraftServer;

/** Contents of {@code config/auth.json}. */
public final class AuthConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/**
	 * {@code "auto"} only enables the system when the server runs in offline mode
	 * (online-mode=false). {@code "on"} / {@code "off"} force it, booleans work too.
	 */
	public JsonElement enabled = new JsonPrimitive("auto");
	public int timeoutSeconds = 60;
	public int minPasswordLength = 6;
	public int maxPasswordLength = 64;
	public int maxLoginAttempts = 5;

	public static AuthConfig load(Path path) {
		try {
			if (!Files.exists(path)) {
				AuthConfig defaults = new AuthConfig();
				Files.createDirectories(path.getParent());
				Files.writeString(path, GSON.toJson(defaults));
				WizzAuth.LOGGER.info("Created default auth config at {}", path);
				return defaults;
			}

			AuthConfig loaded = GSON.fromJson(Files.readString(path), AuthConfig.class);
			return loaded != null ? loaded : new AuthConfig();
		} catch (Exception e) {
			WizzAuth.LOGGER.error("Could not load auth config from {}: {}", path, e.getMessage());
			return new AuthConfig();
		}
	}

	public boolean isEnabled(MinecraftServer server) {
		boolean offlineMode = !server.usesAuthentication();

		if (enabled == null || !enabled.isJsonPrimitive()) {
			return offlineMode;
		}

		JsonPrimitive primitive = enabled.getAsJsonPrimitive();

		if (primitive.isBoolean()) {
			return primitive.getAsBoolean();
		}

		if (primitive.isString()) {
			return switch (primitive.getAsString().toLowerCase(Locale.ROOT)) {
				case "on", "true", "yes" -> true;
				case "off", "false", "no" -> false;
				default -> offlineMode;
			};
		}

		return offlineMode;
	}

	public long timeoutMillis() {
		return Math.max(0, timeoutSeconds) * 1000L;
	}
}
