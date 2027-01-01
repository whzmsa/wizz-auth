package me.whzmsa.mc.wizz.auth;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import me.whzmsa.mc.wizz.auth.WizzAuth;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Registers {@code /login} and {@code /register}. */
public final class AuthCommands {
	private AuthCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			try {
				dispatcher.register(Commands.literal("login")
					.then(Commands.argument("password", StringArgumentType.word())
						.executes(AuthCommands::login)));

				dispatcher.register(Commands.literal("register")
					.then(Commands.argument("password", StringArgumentType.word())
						.then(Commands.argument("confirmation", StringArgumentType.word())
							.executes(AuthCommands::register))));
			} catch (Exception e) {
				WizzAuth.LOGGER.error("Could not register login/register commands: {}", e.getMessage());
			}
		});
	}

	private static int login(CommandContext<CommandSourceStack> context) {
		ServerPlayer player = context.getSource().getPlayer();

		if (player == null) {
			context.getSource().sendFailure(Component.literal("Only players can use this command."));
			return 0;
		}

		return AuthManager.login(player, StringArgumentType.getString(context, "password")) ? 1 : 0;
	}

	private static int register(CommandContext<CommandSourceStack> context) {
		ServerPlayer player = context.getSource().getPlayer();

		if (player == null) {
			context.getSource().sendFailure(Component.literal("Only players can use this command."));
			return 0;
		}

		return AuthManager.register(
			player,
			StringArgumentType.getString(context, "password"),
			StringArgumentType.getString(context, "confirmation")
		) ? 1 : 0;
	}
}
