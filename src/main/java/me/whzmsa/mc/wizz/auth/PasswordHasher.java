package me.whzmsa.mc.wizz.auth;

import org.mindrot.jbcrypt.BCrypt;

/** Hashes and checks account passwords with BCrypt. */
public final class PasswordHasher {
	private static final int COST = 12;

	private PasswordHasher() {
	}

	public static String hash(String password) {
		return BCrypt.hashpw(password, BCrypt.gensalt(COST));
	}

	public static boolean verify(String password, String storedHash) {
		try {
			return BCrypt.checkpw(password, storedHash);
		} catch (IllegalArgumentException e) {
			// Malformed hash in the account file - treat it as a failed login.
			return false;
		}
	}
}
