package dev.mobforge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/** Conversion entre ItemStack y JSON usando los codecs del propio juego. */
public final class Stacks {
	private Stacks() {
	}

	private static DynamicOps<JsonElement> ops(MinecraftServer server) {
		return server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
	}

	public static JsonObject toJson(MinecraftServer server, ItemStack stack) {
		return ItemStack.CODEC.encodeStart(ops(server), stack).getOrThrow().getAsJsonObject();
	}

	/** Lanza una excepcion si el item o alguno de sus componentes no es valido. */
	public static ItemStack fromJson(MinecraftServer server, JsonObject json) {
		return ItemStack.CODEC.parse(ops(server), json).getOrThrow();
	}

	/** Valor actual (incluido el de fabrica) de un componente, en JSON. Null si no lo tiene. */
	public static <T> JsonElement component(MinecraftServer server, ItemStack stack, DataComponentType<T> type) {
		T value = stack.get(type);
		return value == null ? null : type.codecOrThrow().encodeStart(ops(server), value).getOrThrow();
	}
}
