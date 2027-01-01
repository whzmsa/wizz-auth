package me.whzmsa.mc.wizz.auth;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;


/** Persistent account storage, kept in {@code config/auth-users.json}. */
public final class AccountStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static Path path;

	private static final Map<String, Account> ACCOUNTS = new LinkedHashMap<>();

	private AccountStore() {
	}

	public static synchronized void load(Path configDir) {
		path = configDir.resolve("auth-users.json");
		ACCOUNTS.clear();

		if (!Files.exists(path)) {
			return;
		}

		try {
			Data data = GSON.fromJson(Files.readString(path), Data.class);
			if (data != null && data.accounts != null) {
				ACCOUNTS.putAll(data.accounts);
			}
		} catch (Exception e) {
			AuthLog.LOGGER.error("Could not read account file {}: {}", path, e.getMessage());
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
			Files.createDirectories(path.getParent());
			Data data = new Data();
			data.accounts = new LinkedHashMap<>(ACCOUNTS);
			Files.writeString(path, GSON.toJson(data));
		} catch (Exception e) {
			AuthLog.LOGGER.error("Could not save account file {}: {}", path, e.getMessage());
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
