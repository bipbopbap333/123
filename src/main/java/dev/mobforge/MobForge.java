package dev.mobforge;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MobForge implements ModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger("MobForge");

	@Override
	public void onInitialize() {
		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			SpawnHandler.clear();
			try {
				Config.load();
			} catch (Exception e) {
				LOGGER.error("No se pudo leer la configuracion de MobForge", e);
			}
		});
		ServerEntityEvents.ENTITY_LOAD.register(SpawnHandler::onLoad);
		ServerTickEvents.END_SERVER_TICK.register(SpawnHandler::onEndTick);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				ModCommands.register(dispatcher, registryAccess));
	}
}
