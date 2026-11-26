package dev.mobforge;

import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class SpawnHandler {
	/** Marca guardada en el mob para no aplicarle la regla dos veces. */
	private static final String TAG = "mobforge.applied";
	private static final List<Mob> PENDING = new ArrayList<>();

	private SpawnHandler() {
	}

	static void clear() {
		PENDING.clear();
	}

	static void onLoad(Entity entity, ServerLevel level) {
		if (!(entity instanceof Mob mob) || entity.isLoadedFromDisk()) return;

		// Un mob que cruza un portal no es un mob nuevo.
		if (entity.spawnReason() != null && entity.spawnReason().name().equals("DIMENSION_TRAVEL")) return;

		if (Config.get().mobs.containsKey(idOf(mob))) {
			// Se aplica al final del tick, cuando la entidad ya termino de cargarse.
			PENDING.add(mob);
		}
	}

	static void onEndTick(MinecraftServer server) {
		if (PENDING.isEmpty()) return;

		List<Mob> batch = new ArrayList<>(PENDING);
		PENDING.clear();

		for (Mob mob : batch) {
			if (mob.isRemoved()) continue;

			MobRule rule = Config.get().mobs.get(idOf(mob));
			// addTag devuelve false si el mob ya tenia la marca.
			if (rule == null || !mob.addTag(TAG)) continue;
			if (mob.getRandom().nextDouble() * 100 >= rule.chance) continue;

			try {
				apply(server, mob, rule);
			} catch (RuntimeException e) {
				MobForge.LOGGER.error("Error al aplicar la regla de {}", idOf(mob), e);
			}
		}
	}

	private static String idOf(Mob mob) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
	}

	private static void apply(MinecraftServer server, Mob mob, MobRule rule) {
		if (rule.name != null) {
			mob.setCustomName(Component.literal(rule.name));
		}

		for (Map.Entry<String, Boolean> flag : rule.flags.entrySet()) {
			boolean on = Boolean.TRUE.equals(flag.getValue());

			switch (flag.getKey()) {
				case "name_visible" -> mob.setCustomNameVisible(on);
				case "silent" -> mob.setSilent(on);
				case "glowing" -> mob.setGlowingTag(on);
				case "invulnerable" -> mob.setPermanentlyInvulnerable(on);
				case "no_ai" -> mob.setNoAi(on);
				case "no_gravity" -> mob.setNoGravity(on);
				case "can_pick_up_loot" -> mob.setCanPickUpLoot(on);
				case "persistent" -> {
					if (on) mob.setPersistenceRequired();
				}
				default -> MobForge.LOGGER.warn("Propiedad desconocida: {}", flag.getKey());
			}
		}

		rule.attributes.forEach((id, value) -> BuiltInRegistries.ATTRIBUTE.get(Identifier.parse(id)).ifPresent(attribute -> {
			AttributeInstance instance = mob.getAttribute(attribute);

			if (instance != null) {
				instance.setBaseValue(value);
			} else {
				MobForge.LOGGER.warn("{} no admite el atributo {}", idOf(mob), id);
			}
		}));

		rule.equipment.forEach((slotName, equip) -> {
			EquipmentSlot slot = slotByName(slotName);
			JsonObject json = equip.custom != null ? Config.get().items.get(equip.custom) : equip.stack;

			if (slot == null || json == null) {
				MobForge.LOGGER.warn("Equipamiento no valido en la ranura {} de {}", slotName, idOf(mob));
				return;
			}

			ItemStack stack = Stacks.fromJson(server, json);
			mob.setItemSlot(slot, stack);
			mob.setDropChance(slot, equip.dropChance);
		});

		rule.effects.forEach((id, effect) -> BuiltInRegistries.MOB_EFFECT.get(Identifier.parse(id)).ifPresent(type -> {
			int ticks = effect.seconds < 0 ? -1 : effect.seconds * 20;
			mob.addEffect(new MobEffectInstance(type, ticks, effect.amplifier, false, effect.particles));
		}));

		// Al final, para que cuente la vida maxima nueva.
		mob.setHealth(mob.getMaxHealth());
	}

	static EquipmentSlot slotByName(String name) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (slot.getName().equals(name)) return slot;
		}

		return null;
	}
}
