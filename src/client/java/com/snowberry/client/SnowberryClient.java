package com.snowberry.client;

import java.util.ArrayList;

import com.mojang.blaze3d.platform.InputConstants;
import com.snowberry.client.config.ConfigManager;
import com.snowberry.client.config.SnowberryConfig;
import com.snowberry.client.gui.PresetEditSession;
import com.snowberry.client.gui.PresetListScreen;
import com.snowberry.client.interaction.WorldPickManager;
import com.snowberry.client.render.SnowberryHud;
import com.snowberry.client.render.StructureRenderer;
import com.snowberry.client.render.preview.BlockPreviewRenderer;
import com.snowberry.client.search.SearchManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SnowberryClient implements ClientModInitializer {
	public static final String MOD_ID = "snowberry";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static SnowberryConfig config;
	private static SearchManager searchManager;
	private static KeyMapping openMenuKey;
	private static KeyMapping pickTargetKey;
	private static WorldPickManager worldPickManager;

	@Override
	public void onInitializeClient() {
		config = ConfigManager.loadOrCreate();
		searchManager = new SearchManager();
		searchManager.reloadPresets();
		openMenuKey = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.snowberry.open_menu", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, KeyMapping.Category.MISC),
				KeyMappingContext.IN_GAME);
		pickTargetKey = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.snowberry.pick_target", InputConstants.Type.KEYBOARD, InputConstants.KEY_H, KeyMapping.Category.MISC),
				KeyMappingContext.IN_GAME);
		worldPickManager = new WorldPickManager(pickTargetKey);

		ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> searchManager.onChunkLoad(level, chunk));
		ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> searchManager.onChunkUnload(level, chunk));
		StructureRenderer.register(searchManager);
		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath(MOD_ID, "hud"), new SnowberryHud(searchManager));
		PictureInPictureRendererRegistry.register(context -> new BlockPreviewRenderer());
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(
				Identifier.fromNamespaceAndPath(MOD_ID, "preview_model_cache"),
				(ResourceManagerReloadListener) manager -> BlockPreviewRenderer.clearModelCache());

		LOGGER.info("Snowberry initialized with {} configured preset(s)", config.presets.size());
	}

	private void onEndTick(Minecraft client) {
		if (worldPickManager != null && worldPickManager.isActive()) {
			worldPickManager.tick(client);
		} else {
			while (openMenuKey.consumeClick()) {
				if (client.gui.screen() == null) {
					client.gui.setScreen(new PresetListScreen());
				}
			}
		}
		searchManager.tick(client);
	}

	public static SearchManager searchManager() {
		return searchManager;
	}

	public static KeyMapping pickTargetKey() {
		return pickTargetKey;
	}

	public static void startBlockWorldPick(int presetIndex, SnowberryConfig.Preset working, int editorPage, int entryIndex) {
		if (worldPickManager != null) {
			worldPickManager.startBlockPick(presetIndex, working, editorPage, entryIndex);
		}
	}

	public static void startBlockWorldPick(PresetEditSession session, int editorPage, int entryIndex) {
		if (worldPickManager != null) {
			worldPickManager.startBlockPick(session, editorPage, entryIndex);
		}
	}

	public static void startRegionWorldPick(int presetIndex, SnowberryConfig.Preset working, int editorPage) {
		if (worldPickManager != null) {
			worldPickManager.startRegionPick(presetIndex, working, editorPage);
		}
	}

	public static void startRegionWorldPick(PresetEditSession session, int editorPage) {
		if (worldPickManager != null) {
			worldPickManager.startRegionPick(session, editorPage);
		}
	}

	public static void rememberRecentBlock(String blockId) {
		if (config == null || blockId == null) {
			return;
		}
		if (config.recentBlocks == null) {
			config.recentBlocks = new ArrayList<>();
		}
		config.recentBlocks.remove(blockId);
		config.recentBlocks.add(0, blockId);
		while (config.recentBlocks.size() > 16) {
			config.recentBlocks.remove(config.recentBlocks.size() - 1);
		}
	}

	public static void onBlockChanged(ClientLevel level, BlockPos pos, Block oldBlock, Block newBlock) {
		if (searchManager != null) {
			searchManager.onBlockChanged(level, pos, oldBlock, newBlock);
		}
	}

	/**
	 * Recompiles presets from the in-memory config and rescans loaded chunks.
	 * Call after editing {@link #config} (for example from the settings screen) and saving it.
	 */
	public static void applyConfig() {
		if (searchManager != null) {
			searchManager.reloadPresets();
		}
	}

	/**
	 * Refreshes visual settings (through-wall, render range, line width) without rescanning.
	 */
	public static void applyRenderSettings() {
		if (searchManager != null) {
			searchManager.onSettingsChanged();
		}
	}
}
