package dev.catgirlclaude.scs;

import dev.catgirlclaude.scs.command.MobScanCommands;
import dev.catgirlclaude.scs.hud.HudOverlay;
import dev.catgirlclaude.scs.session.SessionManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entrypoint for MobScanner. Strictly passive and read-only:
 * observes client world state only when recording is manually started via /mobscan start.
 */
public final class MobScannerClient implements ClientModInitializer {
	public static final String MOD_ID = "mobscanner";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitializeClient() {
		SessionManager sessionManager = new SessionManager();
		MobScanCommands commands = new MobScanCommands(sessionManager);
		HudOverlay hudOverlay = new HudOverlay(sessionManager);

		ClientCommandRegistrationCallback.EVENT.register(commands::register);

		ClientEntityEvents.ENTITY_LOAD.register((entity, level) ->
				sessionManager.onEntityLoad(entity, level, Minecraft.getInstance()));
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) ->
				sessionManager.onEntityUnload(entity, level, Minecraft.getInstance()));

		ClientTickEvents.END_CLIENT_TICK.register(sessionManager::onClientTick);

		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) ->
				sessionManager.onDisconnect(client));
		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register(sessionManager::onWorldChange);
		ClientLifecycleEvents.CLIENT_STOPPING.register(sessionManager::onClientStopping);

		HudElementRegistry.attachElementBefore(
				VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
				hudOverlay::render
		);

		LOGGER.info("MobScanner client initialized (passive, OFF by default).");
	}
}
