package dev.mobforge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;

import static dev.mobforge.ModCommands.arg;
import static dev.mobforge.ModCommands.literal;
import static dev.mobforge.ModCommands.run;

/** /mf item ... Un item personalizado es un item base mas componentes de datos. */
final class ItemCommands {
	private static final List<String> OPERATIONS = List.of("add_value", "add_multiplied_base", "add_multiplied_total");
	private static final List<String> SLOTS = List.of("any", "mainhand", "offhand", "hand", "head", "chest",
			"legs", "feet", "armor", "body", "saddle");
	private static final List<String> RARITIES = List.of("common", "uncommon", "rare", "epic");

	private ItemCommands() {
	}

	/** Cambia los componentes de un item. "current" es el item tal como esta antes del cambio. */
	@FunctionalInterface
	private interface Edit {
		void apply(JsonObject components, ItemStack current);
	}

	static LiteralArgumentBuilder<CommandSourceStack> build(CommandBuildContext registryAccess) {
		LiteralArgumentBuilder<CommandSourceStack> item = literal("item");

		item.then(literal("create").then(arg("name", StringArgumentType.word())
				.then(arg("base", ItemArgument.item(registryAccess)).executes(ctx -> run(ctx, c -> {
					String name = StringArgumentType.getString(c, "name");
					if (Config.get().items.containsKey(name)) {
						throw new IllegalArgumentException("Ya existe un item llamado " + name);
					}

					Config.get().items.put(name, Stacks.toJson(c.getSource().getServer(),
							ItemArgument.getItem(c, "base").createItemStack(1)));
					Config.save();
					return "Item creado: " + name;
				})))));

		item.then(literal("delete").then(nameArg().executes(ctx -> run(ctx, c -> {
			String name = name(c);
			boolean inUse = Config.get().mobs.values().stream()
					.flatMap(rule -> rule.equipment.values().stream())
					.anyMatch(equip -> name.equals(equip.custom));
			if (inUse) throw new IllegalStateException("Un mob usa este item. Quitalo primero con /mf mob unequip.");
			Config.get().items.remove(name);
			Config.save();
			return "Item eliminado: " + name;
		}))));

		item.then(literal("list").executes(ctx -> run(ctx, c -> Config.get().items.isEmpty()
				? "No hay items personalizados."
				: "Items: " + String.join(", ", Config.get().items.keySet()))));

		item.then(literal("show").then(nameArg().executes(ctx -> run(ctx, c ->
				Config.pretty(Config.get().items.get(name(c)))))));

		item.then(literal("give").then(nameArg()
				.executes(ctx -> run(ctx, c -> give(c, List.of(c.getSource().getPlayerOrException()), 1)))
				.then(arg("players", EntityArgument.players())
						.executes(ctx -> run(ctx, c -> give(c, EntityArgument.getPlayers(c, "players"), 1)))
						.then(arg("count", IntegerArgumentType.integer(1, 640)).executes(ctx -> run(ctx, c ->
								give(c, EntityArgument.getPlayers(c, "players"), IntegerArgumentType.getInteger(c, "count"))))))));

		item.then(literal("displayname").then(nameArg().then(arg("text", StringArgumentType.greedyString())
				.executes(ctx -> run(ctx, c -> edit(c, (components, current) ->
						components.add("minecraft:custom_name", text(StringArgumentType.getString(c, "text")))))))));

		item.then(literal("lore")
				.then(literal("add").then(nameArg().then(arg("text", StringArgumentType.greedyString())
						.executes(ctx -> run(ctx, c -> edit(c, (components, current) -> {
							JsonElement old = components.get("minecraft:lore");
							JsonArray lore = old == null ? new JsonArray() : old.getAsJsonArray();
							lore.add(text(StringArgumentType.getString(c, "text")));
							components.add("minecraft:lore", lore);
						}))))))
				.then(literal("clear").then(nameArg().executes(ctx -> run(ctx, c ->
						edit(c, (components, current) -> components.remove("minecraft:lore")))))));

		item.then(literal("attribute")
				.then(literal("add").then(nameArg().then(attributeArg()
						.then(arg("amount", DoubleArgumentType.doubleArg())
								.then(choice("operation", OPERATIONS)
										.then(choice("slot", SLOTS).executes(ctx -> run(ctx, ItemCommands::addAttribute))))))))
				.then(literal("remove").then(nameArg().then(attributeArg().executes(ctx -> run(ctx, c -> {
					MinecraftServer server = c.getSource().getServer();
					String attribute = IdentifierArgument.getId(c, "attribute").toString();
					return edit(c, (components, current) -> {
						JsonArray kept = new JsonArray();

						for (JsonElement entry : modifiers(server, current)) {
							String type = Identifier.parse(entry.getAsJsonObject().get("type").getAsString()).toString();
							if (!type.equals(attribute)) kept.add(entry);
						}

						components.add("minecraft:attribute_modifiers", kept);
					});
				}))))));

		item.then(literal("enchant").then(nameArg().then(arg("enchantment", IdentifierArgument.id())
				.suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(ctx.getSource().getServer()
						.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).keySet(), builder))
				.then(arg("level", IntegerArgumentType.integer(0, 255)).executes(ctx -> run(ctx, c -> {
					MinecraftServer server = c.getSource().getServer();
					String enchantment = IdentifierArgument.getId(c, "enchantment").toString();
					int level = IntegerArgumentType.getInteger(c, "level");
					return edit(c, (components, current) -> {
						JsonElement old = Stacks.component(server, current, DataComponents.ENCHANTMENTS);
						JsonObject all = old == null ? new JsonObject() : old.getAsJsonObject();

						if (level == 0) {
							all.remove(enchantment);
						} else {
							all.addProperty(enchantment, level);
						}

						components.add("minecraft:enchantments", all);
					});
				}))))));

		item.then(literal("durability").then(nameArg().then(arg("max", IntegerArgumentType.integer(1))
				.executes(ctx -> run(ctx, c -> edit(c, (components, current) -> {
					components.addProperty("minecraft:max_damage", IntegerArgumentType.getInteger(c, "max"));
					components.addProperty("minecraft:max_stack_size", 1);
					components.addProperty("minecraft:damage", 0);
				}))))));

		item.then(literal("unbreakable").then(nameArg().then(arg("value", BoolArgumentType.bool())
				.executes(ctx -> run(ctx, c -> edit(c, (components, current) -> {
					if (BoolArgumentType.getBool(c, "value")) {
						components.add("minecraft:unbreakable", new JsonObject());
					} else {
						components.remove("minecraft:unbreakable");
					}
				}))))));

		item.then(literal("miningspeed").then(nameArg().then(arg("speed", FloatArgumentType.floatArg(0.1f, 10000))
				.executes(ctx -> run(ctx, c -> {
					MinecraftServer server = c.getSource().getServer();
					float speed = FloatArgumentType.getFloat(c, "speed");
					return edit(c, (components, current) -> {
						JsonElement tool = Stacks.component(server, current, DataComponents.TOOL);
						if (tool == null) {
							throw new IllegalStateException("El item base no es una herramienta (pico, hacha, pala, azada o espada).");
						}

						for (JsonElement entry : tool.getAsJsonObject().getAsJsonArray("rules")) {
							JsonObject rule = entry.getAsJsonObject();
							if (rule.has("speed")) rule.addProperty("speed", speed);
						}

						components.add("minecraft:tool", tool);
					});
				})))));

		item.then(literal("glint").then(nameArg().then(arg("value", BoolArgumentType.bool())
				.executes(ctx -> run(ctx, c -> edit(c, (components, current) -> components.addProperty(
						"minecraft:enchantment_glint_override", BoolArgumentType.getBool(c, "value"))))))));

		item.then(literal("rarity").then(nameArg().then(choice("rarity", RARITIES)
				.executes(ctx -> run(ctx, c -> edit(c, (components, current) -> components.addProperty(
						"minecraft:rarity", StringArgumentType.getString(c, "rarity"))))))));

		item.then(literal("color").then(nameArg().then(arg("hex", StringArgumentType.word())
				.executes(ctx -> run(ctx, c -> edit(c, (components, current) -> {
					String hex = StringArgumentType.getString(c, "hex");
					if (!hex.matches("[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Usa 6 digitos hex, ej: ff0000");
					components.addProperty("minecraft:dyed_color", Integer.parseInt(hex, 16));
				}))))));

		item.then(literal("model").then(nameArg().then(arg("model", IdentifierArgument.id())
				.executes(ctx -> run(ctx, c -> edit(c, (components, current) -> components.addProperty(
						"minecraft:item_model", IdentifierArgument.getId(c, "model").toString())))))));

		item.then(literal("armortexture").then(nameArg().then(arg("asset", IdentifierArgument.id())
				.executes(ctx -> run(ctx, c -> {
					MinecraftServer server = c.getSource().getServer();
					String asset = IdentifierArgument.getId(c, "asset").toString();
					return edit(c, (components, current) -> {
						JsonElement equippable = Stacks.component(server, current, DataComponents.EQUIPPABLE);
						if (equippable == null) throw new IllegalStateException("El item base no se puede equipar.");
						equippable.getAsJsonObject().addProperty("asset_id", asset);
						components.add("minecraft:equippable", equippable);
					});
				})))));

		item.then(literal("component")
				.then(literal("set").then(nameArg().then(arg("component", IdentifierArgument.id())
						.suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
								BuiltInRegistries.DATA_COMPONENT_TYPE.keySet(), builder))
						.then(arg("json", StringArgumentType.greedyString()).executes(ctx -> run(ctx, c ->
								edit(c, (components, current) -> components.add(
										IdentifierArgument.getId(c, "component").toString(),
										JsonParser.parseString(StringArgumentType.getString(c, "json"))))))))))
				.then(literal("remove").then(nameArg().then(arg("component", IdentifierArgument.id())
						.executes(ctx -> run(ctx, c -> edit(c, (components, current) ->
								components.remove(IdentifierArgument.getId(c, "component").toString()))))))));

		return item;
	}

	private static String addAttribute(CommandContext<CommandSourceStack> c) {
		MinecraftServer server = c.getSource().getServer();
		Identifier attribute = IdentifierArgument.getId(c, "attribute");
		String operation = StringArgumentType.getString(c, "operation");
		String slot = StringArgumentType.getString(c, "slot");
		double amount = DoubleArgumentType.getDouble(c, "amount");
		String modifierId = "mobforge:" + attribute.getPath().replace('.', '_') + "_" + slot + "_" + operation;

		return edit(c, (components, current) -> {
			// Se conservan los atributos de fabrica (dano de la espada, armadura del peto...).
			JsonArray result = new JsonArray();

			for (JsonElement entry : modifiers(server, current)) {
				if (!entry.getAsJsonObject().get("id").getAsString().equals(modifierId)) result.add(entry);
			}

			JsonObject added = new JsonObject();
			added.addProperty("type", attribute.toString());
			added.addProperty("id", modifierId);
			added.addProperty("amount", amount);
			added.addProperty("operation", operation);
			added.addProperty("slot", slot);
			result.add(added);
			components.add("minecraft:attribute_modifiers", result);
		});
	}

	private static JsonArray modifiers(MinecraftServer server, ItemStack stack) {
		JsonElement value = Stacks.component(server, stack, DataComponents.ATTRIBUTE_MODIFIERS);
		return value == null ? new JsonArray() : value.getAsJsonArray();
	}

	/** Aplica un cambio sobre una copia y solo lo guarda si el juego acepta el resultado. */
	private static String edit(CommandContext<CommandSourceStack> c, Edit change) {
		MinecraftServer server = c.getSource().getServer();
		String name = name(c);
		JsonObject copy = Config.get().items.get(name).deepCopy();
		ItemStack current = Stacks.fromJson(server, copy);

		if (!copy.has("components")) copy.add("components", new JsonObject());
		change.apply(copy.getAsJsonObject("components"), current);

		Stacks.fromJson(server, copy);
		Config.get().items.put(name, copy);
		Config.save();
		return "Item actualizado: " + name;
	}

	private static String give(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> players, int count)
			throws CommandSyntaxException {
		String name = name(c);
		ItemStack template = Stacks.fromJson(c.getSource().getServer(), Config.get().items.get(name));

		for (ServerPlayer player : players) {
			int left = count;

			while (left > 0) {
				ItemStack stack = template.copy();
				stack.setCount(Math.min(left, stack.getMaxStackSize()));
				left -= stack.getCount();
				player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
			}
		}

		return "Entregado " + count + " x " + name;
	}

	/** Texto sin la cursiva que Minecraft pone por defecto. Admite codigos de color con &. */
	private static JsonObject text(String value) {
		JsonObject json = new JsonObject();
		json.add("text", new JsonPrimitive(value.replace('&', '§')));
		json.addProperty("italic", false);
		return json;
	}

	private static RequiredArgumentBuilder<CommandSourceStack, String> nameArg() {
		return arg("name", StringArgumentType.word()).suggests((ctx, builder) ->
				SharedSuggestionProvider.suggest(Config.get().items.keySet(), builder));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, Identifier> attributeArg() {
		return arg("attribute", IdentifierArgument.id()).suggests((ctx, builder) ->
				SharedSuggestionProvider.suggestResource(BuiltInRegistries.ATTRIBUTE.keySet(), builder));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, String> choice(String name, List<String> values) {
		return arg(name, StringArgumentType.word()).suggests((ctx, builder) ->
				SharedSuggestionProvider.suggest(values, builder));
	}

	private static String name(CommandContext<CommandSourceStack> c) {
		String name = StringArgumentType.getString(c, "name");
		if (!Config.get().items.containsKey(name)) {
			throw new IllegalArgumentException("No existe el item personalizado: " + name);
		}

		return name;
	}
}
