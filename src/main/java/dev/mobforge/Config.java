package dev.mobforge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Config {
	public static class Data {
		public Map<String, MobRule> mobs = new LinkedHashMap<>();
		public Map<String, JsonObject> items = new LinkedHashMap<>();
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static Data data = new Data();
	/** Si el archivo esta roto no lo sobrescribimos. */
	private static boolean broken = false;

	private Config() {
	}

	public static Data get() {
		return data;
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("mobforge.json");
	}

	public static void load() throws IOException {
		if (!Files.exists(path())) {
			data = new Data();
			broken = false;
			return;
		}

		try {
			Data loaded = GSON.fromJson(Files.readString(path(), StandardCharsets.UTF_8), Data.class);
			if (loaded == null) loaded = new Data();
			if (loaded.mobs == null) loaded.mobs = new LinkedHashMap<>();
			if (loaded.items == null) loaded.items = new LinkedHashMap<>();

			for (MobRule rule : loaded.mobs.values()) {
				if (rule.flags == null) rule.flags = new LinkedHashMap<>();
				if (rule.attributes == null) rule.attributes = new LinkedHashMap<>();
				if (rule.equipment == null) rule.equipment = new LinkedHashMap<>();
				if (rule.effects == null) rule.effects = new LinkedHashMap<>();
			}

			data = loaded;
			broken = false;
		} catch (IOException | RuntimeException e) {
			data = new Data();
			broken = true;
			throw e;
		}
	}

	public static void save() {
		if (broken) {
			throw new IllegalStateException("mobforge.json tiene errores. Corrigelo y usa /mf reload.");
		}

		try {
			Files.createDirectories(path().getParent());
			Path temp = path().resolveSibling("mobforge.json.tmp");
			Files.writeString(temp, GSON.toJson(data), StandardCharsets.UTF_8);
			Files.move(temp, path(), StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new IllegalStateException("No se pudo guardar la configuracion: " + e.getMessage(), e);
		}
	}

	public static String pretty(Object value) {
		return GSON.toJson(value);
	}
}
