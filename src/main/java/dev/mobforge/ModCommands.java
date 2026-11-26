package dev.mobforge;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.PermissionLevel;

/** Comando raiz /mobforge (alias /mf) y utilidades compartidas. */
public final class ModCommands {
	private ModCommands() {
	}

	@FunctionalInterface
	interface Action {
		String run(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException;
	}

	static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registryAccess) {
		Identifier permission = Identifier.fromNamespaceAndPath("mobforge", "admin");

		LiteralCommandNode<CommandSourceStack> root = dispatcher.register(literal("mobforge")
				.requires(PermissionPredicates.require(permission, PermissionLevel.GAMEMASTERS))
				.then(MobCommands.build(registryAccess))
				.then(ItemCommands.build(registryAccess))
				.then(literal("reload").executes(ctx -> run(ctx, c -> {
					try {
						Config.load();
					} catch (Exception e) {
						throw new IllegalStateException("Error al leer mobforge.json: " + e.getMessage(), e);
					}

					return "Configuracion recargada.";
				}))));

		dispatcher.register(literal("mf")
				.requires(PermissionPredicates.require(permission, PermissionLevel.GAMEMASTERS))
				.redirect(root));
	}

	static LiteralArgumentBuilder<CommandSourceStack> literal(String name) {
		return Commands.literal(name);
	}

	static <T> RequiredArgumentBuilder<CommandSourceStack, T> arg(String name, ArgumentType<T> type) {
		return Commands.argument(name, type);
	}

	/** Ejecuta una accion y muestra su resultado o su error en el chat. */
	static int run(CommandContext<CommandSourceStack> ctx, Action action) throws CommandSyntaxException {
		try {
			String message = action.run(ctx);
			ctx.getSource().sendSuccess(() -> Component.literal(message), false);
			return 1;
		} catch (RuntimeException e) {
			MobForge.LOGGER.warn("Comando de MobForge fallido", e);
			ctx.getSource().sendFailure(Component.literal(String.valueOf(e.getMessage())));
			return 0;
		}
	}
}
