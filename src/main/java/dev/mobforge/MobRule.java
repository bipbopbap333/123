package dev.mobforge;

import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.Map;

/** Lo que se le aplica a un tipo de mob cuando aparece. Se guarda tal cual en el JSON. */
public class MobRule {
	/** Probabilidad de 0 a 100. */
	public double chance = 100;
	public String name;
	public Map<String, Boolean> flags = new LinkedHashMap<>();
	public Map<String, Double> attributes = new LinkedHashMap<>();
	public Map<String, Equip> equipment = new LinkedHashMap<>();
	public Map<String, Effect> effects = new LinkedHashMap<>();

	public static class Equip {
		/** Nombre de un item personalizado, o null si se usa "stack". */
		public String custom;
		/** Item vanilla completo (id y componentes). */
		public JsonObject stack;
		/** Probabilidad de soltarlo al morir, de 0 a 1. */
		public float dropChance = 0.085f;
	}

	public static class Effect {
		/** -1 significa infinito. */
		public int seconds = -1;
		/** 0 es nivel I. */
		public int amplifier = 0;
		public boolean particles = true;
	}
}
