package dev.mobforge;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.List;

import static dev.mobforge.ModCommands.arg;
import static dev.mobforge.ModCommands.literal;
import static dev.mobforge.ModCommands.run;

/** /mf mob ... */
final class MobCommands {
	private static final List<String> FLAGS = List.of("name_visible", "silent", "glowing", "invulnerable",
			"no_ai", "no_gravity", "can_pick_up_loot", "persistent");

	private MobCommands() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> build(CommandBuildContext registryAccess) {
		LiteralArgumentBuilder<CommandSourceStack> mob = literal("mob");

		mob.then(literal("list").executes(ctx -> run(ctx, c -> Config.get().mobs.isEmpty()
				? "No hay mobs configurados."
				: "Mobs configurados: " + String.join(", ", Config.get().mobs.keySet()))));

		mob.then(literal("show").then(mobArg().executes(ctx -> run(ctx, c -> {
			String id = mobId(c);
			return id + ": " + Config.pretty(existing(id));
		}))));

		mob.then(literal("clear").then(mobArg().executes(ctx -> run(ctx, c -> {
			String id = mobId(c);
			existing(id);
			Config.get().mobs.remove(id);
			Config.save();
			return "Regla eliminada: " + id;
		}))));

		mob.then(literal("chance").then(mobArg().then(arg("percent", DoubleArgumentType.doubleArg(0, 100))
				.executes(ctx -> run(ctx, c -> {
					String id = mobId(c);
					rule(id).chance = DoubleArgumentType.getDouble(c, "percent");
					return saved(id);
				})))));

		mob.then(literal("name").then(mobArg().then(arg("text", StringArgumentType.greedyString())
				.executes(ctx -> run(ctx, c -> {
					String id = mobId(c);
					MobRule rule = rule(id);
					rule.name = StringArgumentType.getString(c, "text").replace('&', '§');
					rule.flags.putIfAbsent("name_visible", true);
					return saved(id);
				})))));

		mob.then(literal("flag").then(mobArg().then(arg("flag", StringArgumentType.word())
				.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(FLAGS, builder))
				.then(arg("value", BoolArgumentType.bool()).executes(ctx -> run(ctx, c -> {
					String flag = StringArgumentType.getString(c, "flag");
					if (!FLAGS.contains(flag)) throw new IllegalArgumentException("Propiedades validas: " + FLAGS);
					String id = mobId(c);
					rule(id).flags.put(flag, BoolArgumentType.getBool(c, "value"));
					return saved(id);
				}))))));

		mob.then(literal("attribute")
				.then(literal("set").then(mobArg().then(attributeArg()
						.then(arg("value", DoubleArgumentType.doubleArg()).executes(ctx -> run(ctx, c -> {
							Identifier attribute = IdentifierArgument.getId(c, "attribute");
							if (!BuiltInRegistries.ATTRIBUTE.containsKey(attribute)) {
								throw new IllegalArgumentException("Atributo desconocido: " + attribute);
							}

							String id = mobId(c);
							rule(id).attributes.put(attribute.toString(), DoubleArgumentType.getDouble(c, "value"));
							return saved(id);
						}))))))
				.then(literal("remove").then(mobArg().then(attributeArg().executes(ctx -> run(ctx, c -> {
					String id = mobId(c);
					existing(id).attributes.remove(IdentifierArgument.getId(c, "attribute").toString());
					return saved(id);
				}))))));

		RequiredArgumentBuilder<CommandSourceStack, String> itemSlot = slotArg();
		itemSlot.then(literal("item").then(withDropChance(arg("item", ItemArgument.item(registryAccess)), false)));
		itemSlot.then(literal("custom").then(withDropChance(arg("custom", StringArgumentType.word())
				.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(Config.get().items.keySet(), builder)), true)));
		mob.then(literal("equip").then(mobArg().then(itemSlot)));

		mob.then(literal("unequip").then(mobArg().then(slotArg().executes(ctx -> run(ctx, c -> {
			String id = mobId(c);
			existing(id).equipment.remove(slot(c));
			return saved(id);
		})))));

		mob.then(literal("effect")
				.then(literal("add").then(mobArg().then(effectArg()
						.executes(ctx -> run(ctx, c -> addEffect(c, -1, 0, true)))
						.then(arg("seconds", IntegerArgumentType.integer(-1, 1_000_000))
								.executes(ctx -> run(ctx, c -> addEffect(c, integer(c, "seconds"), 0, true)))
								.then(arg("amplifier", IntegerArgumentType.integer(0, 255))
										.executes(ctx -> run(ctx, c -> addEffect(c, integer(c, "seconds"), integer(c, "amplifier"), true)))
										.then(arg("particles", BoolArgumentType.bool())
												.executes(ctx -> run(ctx, c -> addEffect(c, integer(c, "seconds"), integer(c, "amplifier"),
														BoolArgumentType.getBool(c, "particles"))))))))))
				.then(literal("remove").then(mobArg().then(effectArg().executes(ctx -> run(ctx, c -> {
					String id = mobId(c);
					existing(id).effects.remove(IdentifierArgument.getId(c, "effect").toString());
					return saved(id);
				}))))));

		return mob;
	}

	private static <T> ArgumentBuilder<CommandSourceStack, ?> withDropChance(
			RequiredArgumentBuilder<CommandSourceStack, T> node, boolean custom) {
		return node
				.executes(ctx -> run(ctx, c -> equip(c, custom, 0.085f)))
				.then(arg("dropChance", FloatArgumentType.floatArg(0, 1))
						.executes(ctx -> run(ctx, c -> equip(c, custom, FloatArgumentType.getFloat(c, "dropChance")))));
	}

	private static String equip(CommandContext<CommandSourceStack> c, boolean custom, float dropChance)
			throws CommandSyntaxException {
		String slot = slot(c);
		MobRule.Equip equip = new MobRule.Equip();
		equip.dropChance = dropChance;

		if (custom) {
			equip.custom = StringArgumentType.getString(c, "custom");
			if (!Config.get().items.containsKey(equip.custom)) {
				throw new IllegalArgumentException("No existe el item personalizado: " + equip.custom);
			}
		} else {
			equip.stack = Stacks.toJson(c.getSource().getServer(),
					ItemArgument.getItem(c, "item").createItemStack(1));
		}

		String id = mobId(c);
		rule(id).equipment.put(slot, equip);
		return saved(id);
	}

	private static String addEffect(CommandContext<CommandSourceStack> c, int seconds, int amplifier, boolean particles) {
		Identifier effectId = IdentifierArgument.getId(c, "effect");
		if (!BuiltInRegistries.MOB_EFFECT.containsKey(effectId)) {
			throw new IllegalArgumentException("Efecto desconocido: " + effectId);
		}

		MobRule.Effect effect = new MobRule.Effect();
		effect.seconds = seconds == 0 ? -1 : seconds;
		effect.amplifier = amplifier;
		effect.particles = particles;

		String id = mobId(c);
		rule(id).effects.put(effectId.toString(), effect);
		return saved(id);
	}

	private static int integer(CommandContext<CommandSourceStack> c, String name) {
		return IntegerArgumentType.getInteger(c, name);
	}

	private static RequiredArgumentBuilder<CommandSourceStack, Identifier> mobArg() {
		return arg("mob", IdentifierArgument.id()).suggests((ctx, builder) ->
				SharedSuggestionProvider.suggestResource(BuiltInRegistries.ENTITY_TYPE.keySet(), builder));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, Identifier> attributeArg() {
		return arg("attribute", IdentifierArgument.id()).suggests((ctx, builder) ->
				SharedSuggestionProvider.suggestResource(BuiltInRegistries.ATTRIBUTE.keySet(), builder));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, Identifier> effectArg() {
		return arg("effect", IdentifierArgument.id()).suggests((ctx, builder) ->
				SharedSuggestionProvider.suggestResource(BuiltInRegistries.MOB_EFFECT.keySet(), builder));
	}

	private static RequiredArgumentBuilder<CommandSourceStack, String> slotArg() {
		return arg("slot", StringArgumentType.word()).suggests((ctx, builder) -> {
			for (EquipmentSlot slot : EquipmentSlot.values()) builder.suggest(slot.getName());
			return builder.buildFuture();
		});
	}

	private static String slot(CommandContext<CommandSourceStack> c) {
		String slot = StringArgumentType.getString(c, "slot");
		if (SpawnHandler.slotByName(slot) == null) {
			throw new IllegalArgumentException("Ranuras: mainhand, offhand, head, chest, legs, feet, body, saddle");
		}

		return slot;
	}

	private static String mobId(CommandContext<CommandSourceStack> c) {
		Identifier id = IdentifierArgument.getId(c, "mob");
		if (!BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
			throw new IllegalArgumentException("Mob desconocido: " + id);
		}

		return id.toString();
	}

	private static MobRule rule(String id) {
		return Config.get().mobs.computeIfAbsent(id, key -> new MobRule());
	}

	private static MobRule existing(String id) {
		MobRule rule = Config.get().mobs.get(id);
		if (rule == null) throw new IllegalArgumentException("No hay ninguna regla para " + id);
		return rule;
	}

	private static String saved(String id) {
		Config.save();
		return "Guardado: " + id + " (afecta a los mobs que aparezcan desde ahora)";
	}
}
