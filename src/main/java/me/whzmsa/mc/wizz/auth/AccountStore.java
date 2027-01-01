package me.whzmsa.mc.wizz.auth;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import me.whzmsa.mc.wizz.auth.WizzAuth;
import net.fabricmc.loader.api.FabricLoader;

/** Persistent account storage, kept in {@code config/auth-users.json}. */
public final class AccountStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("auth-users.json");

	private static final Map<String, Account> ACCOUNTS = new LinkedHashMap<>();

	private AccountStore() {
	}

	public static synchronized void load() {
		ACCOUNTS.clear();

		if (!Files.exists(PATH)) {
			return;
		}

		try {
			Data data = GSON.fromJson(Files.readString(PATH), Data.class);
			if (data != null && data.accounts != null) {
				ACCOUNTS.putAll(data.accounts);
			}
		} catch (Exception e) {
			WizzAuth.LOGGER.error("Could not read account file {}: {}", PATH, e.getMessage());
		}
	}

	public static synchronized boolean has(UUID uuid) {
		return ACCOUNTS.containsKey(uuid.toString());
	}

	public static synchronized Account get(UUID uuid) {
		return ACCOUNTS.get(uuid.toString());
	}

	public static synchronized void put(UUID uuid, Account account) {
		ACCOUNTS.put(uuid.toString(), account);
		save();
	}

	private static void save() {
		try {
			Files.createDirectories(PATH.getParent());
			Data data = new Data();
			data.accounts = new LinkedHashMap<>(ACCOUNTS);
			Files.writeString(PATH, GSON.toJson(data));
		} catch (Exception e) {
			WizzAuth.LOGGER.error("Could not save account file {}: {}", PATH, e.getMessage());
		}
	}

	private static final class Data {
		Map<String, Account> accounts;
	}

	public static final class Account {
		public String name;
		public String hash;
		public long createdAt;

		@SuppressWarnings("unused")
		public Account() {
			// Gson
		}

		public Account(String name, String hash, long createdAt) {
			this.name = name;
			this.hash = hash;
			this.createdAt = createdAt;
		}
	}
}
