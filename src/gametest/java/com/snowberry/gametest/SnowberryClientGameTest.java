package com.snowberry.gametest;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import com.mojang.blaze3d.platform.InputConstants;
import com.snowberry.client.SnowberryClient;
import com.snowberry.client.config.ConfigManager;
import com.snowberry.client.config.SnowberryConfig;
import com.snowberry.client.gui.BlockPickerScreen;
import com.snowberry.client.gui.BlockIconButton;
import com.snowberry.client.gui.BlockIconRenderer;
import com.snowberry.client.gui.BlockPreviewScreen;
import com.snowberry.client.gui.BlockQuickButton;
import com.snowberry.client.gui.PresetEditSession;
import com.snowberry.client.gui.PresetEditorScreen;
import com.snowberry.client.gui.PresetInfoScreen;
import com.snowberry.client.gui.PresetListScreen;
import com.snowberry.client.gui.PreviewViewStore;
import com.snowberry.client.gui.ResultListScreen;
import com.snowberry.client.gui.SettingsScreen;
import com.snowberry.client.gui.UnsavedChangesScreen;
import com.snowberry.client.render.preview.PreviewFaceOverlay;
import com.snowberry.client.search.Match;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

public class SnowberryClientGameTest implements FabricClientGameTest {
	private static int previewPresetCounter;

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> {
			SnowberryConfig config = SnowberryClient.config;
			config.presets.clear();
			PreviewViewStore.clear();
			SnowberryConfig.Preset preset = new SnowberryConfig.Preset();
			preset.id = "gold_l";
			preset.name = "Gold L";
			preset.enabled = true;
			preset.color = "#FFFF00";
			preset.anchorEntry = 0;
			preset.entries.add(entry(0, 0, 0, "minecraft:gold_block"));
			preset.entries.add(entry(1, 0, 0, "minecraft:gold_block"));
			preset.entries.add(entry(0, 1, 0, "minecraft:gold_block"));
			config.presets.add(preset);
			SnowberryConfig.Preset crossChunk = new SnowberryConfig.Preset();
			crossChunk.id = "diamond_pair";
			crossChunk.name = "Diamond pair";
			crossChunk.enabled = true;
			crossChunk.color = "#00FFFF";
			crossChunk.anchorEntry = 0;
			crossChunk.entries.add(entry(0, 0, 0, "minecraft:diamond_block"));
			crossChunk.entries.add(entry(1, 0, 0, "minecraft:diamond_block"));
			config.presets.add(crossChunk);
			config.settings.scanBudgetMs = 20.0;
			config.settings.maxMatchesPerPreset = 256;
			config.settings.renderRange = 512.0;
			config.settings.faceOverlayColor = "#55FF99";
			SnowberryClient.applyConfig();
		});

		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			singleplayer.getConnection().waitForChunksRender();

			// Place an occluding wall between the spawn point and the test patterns.
			singleplayer.getServer().runCommand("fill -10 -60 2 20 -40 2 minecraft:stone");
			context.waitTick();
			singleplayer.getConnection().waitForClientboundPackets();

			// Auto anchor: stone is present in the wall while gold is absent, so the scanner
			// should use the gold entry as its anchor even though entry 0 is stone.
			context.runOnClient(client -> {
				SnowberryConfig.Preset preset = new SnowberryConfig.Preset();
				preset.id = "stone_gold";
				preset.name = "Stone + Gold";
				preset.enabled = true;
				preset.color = "#00FFFF";
				preset.anchorEntry = 0;
				preset.entries.add(entry(0, 0, 0, "minecraft:stone"));
				preset.entries.add(entry(1, 0, 0, "minecraft:gold_block"));
				SnowberryClient.config.presets.add(preset);
				SnowberryClient.applyConfig();
			});
			Block anchor = context.computeOnClient(client -> SnowberryClient.searchManager().activeAnchorBlock("stone_gold"));
			if (anchor != Blocks.GOLD_BLOCK) {
				throw new AssertionError("Expected automatic anchor gold_block, got " + anchor);
			}
			singleplayer.getServer().runCommand("setblock 20 -50 20 minecraft:stone");
			singleplayer.getServer().runCommand("setblock 21 -50 20 minecraft:gold_block");
			context.waitTick();
			singleplayer.getConnection().waitForClientboundPackets();
			context.waitFor(client -> presetMatchCount(client, "stone_gold") == 1, 200);
			singleplayer.getServer().runCommand("setblock 20 -50 20 minecraft:air");
			singleplayer.getServer().runCommand("setblock 21 -50 20 minecraft:air");
			context.waitTick();
			singleplayer.getConnection().waitForClientboundPackets();
			context.waitFor(client -> presetMatchCount(client, "stone_gold") == 0, 200);

			// A pattern crossing a chunk border must still be matched from its anchor section.
			singleplayer.getServer().runCommand("setblock 15 -50 5 minecraft:diamond_block");
			singleplayer.getServer().runCommand("setblock 16 -50 5 minecraft:diamond_block");
			context.waitTick();
			singleplayer.getConnection().waitForClientboundPackets();
			context.waitFor(client -> presetMatchCount(client, "diamond_pair") == 1, 200);
			singleplayer.getServer().runCommand("setblock 16 -50 5 minecraft:air");
			context.waitTick();
			singleplayer.getConnection().waitForClientboundPackets();
			context.waitFor(client -> presetMatchCount(client, "diamond_pair") == 0, 200);

			// Main pattern, placed behind the wall.
			singleplayer.getServer().runCommand("setblock 5 -50 5 minecraft:gold_block");
			singleplayer.getServer().runCommand("setblock 6 -50 5 minecraft:gold_block");
			singleplayer.getServer().runCommand("setblock 5 -49 5 minecraft:gold_block");
			context.waitTick();
			singleplayer.getConnection().waitForClientboundPackets();

			context.waitFor(client -> presetMatchCount(client, "gold_l") == 1, 200);
			context.runOnClient(client -> {
				List<Match> matches = SnowberryClient.searchManager().renderData().matches();
				Match found = null;
				for (Match match : matches) {
					if (match.preset().id.equals("gold_l")) {
						found = match;
						break;
					}
				}
				if (found == null) {
					throw new AssertionError("No gold_l match found");
				}
				if (!found.anchor().equals(new BlockPos(5, -50, 5))) {
					throw new AssertionError("Unexpected anchor: " + found.anchor());
				}
				if (found.box().minX != 5 || found.box().minY != -50 || found.box().minZ != 5
						|| found.box().maxX != 7 || found.box().maxY != -48 || found.box().maxZ != 6) {
					throw new AssertionError("Unexpected bounding box: " + found.box());
				}
			});

			// The boxes are drawn in the always-on-top gizmo pass; this also checks the render path runs.
			context.getInput().lookAt(new BlockPos(5, -50, 5));
			context.waitTicks(2);
			context.takeScreenshot("snowberry_highlight");

			singleplayer.getServer().runCommand("setblock 5 -49 5 minecraft:air");
			context.waitTick();
			singleplayer.getConnection().waitForClientboundPackets();
			context.waitFor(client -> presetMatchCount(client, "gold_l") == 0, 200);

			// Cap the matches to one and place two patterns; the cap must be reported as truncation.
			context.runOnClient(client -> {
				SnowberryClient.config.settings.maxMatchesPerPreset = 1;
				SnowberryClient.applyConfig();
			});
			singleplayer.getServer().runCommand("setblock 5 -50 5 minecraft:gold_block");
			singleplayer.getServer().runCommand("setblock 6 -50 5 minecraft:gold_block");
			singleplayer.getServer().runCommand("setblock 5 -49 5 minecraft:gold_block");
			singleplayer.getServer().runCommand("setblock 10 -50 10 minecraft:gold_block");
			singleplayer.getServer().runCommand("setblock 11 -50 10 minecraft:gold_block");
			singleplayer.getServer().runCommand("setblock 10 -49 10 minecraft:gold_block");
			context.waitTick();
			singleplayer.getConnection().waitForClientboundPackets();
			context.waitFor(client -> presetMatchCount(client, "gold_l") == 1
					&& SnowberryClient.searchManager().renderData().truncatedPresets().contains("gold_l"), 200);

			// Raising the cap and rescanning clears the flag and finds both patterns again.
			context.runOnClient(client -> {
				SnowberryClient.config.settings.maxMatchesPerPreset = 256;
				SnowberryClient.applyConfig();
			});
			context.waitFor(client -> presetMatchCount(client, "gold_l") == 2
					&& !SnowberryClient.searchManager().renderData().truncatedPresets().contains("gold_l"), 200);

			context.setScreen(PresetListScreen::new);
			context.waitForScreen(PresetListScreen.class);
			context.takeScreenshot("snowberry_preset_list");

			// The search field receives initial focus and filters by name/id/block id.
			context.getInput().typeChars("gold");
			context.waitTicks(2);
			context.takeScreenshot("snowberry_preset_search");

			context.clickScreenButton("snowberry.button.new_preset");
			context.waitForScreen(BlockPreviewScreen.class);
			if (context.computeOnClient(SnowberryClientGameTest::countBlockIconButtons) == 0) {
				throw new AssertionError("3D sidebar has no block icon button");
			}
			context.takeScreenshot("snowberry_preset_new_3d");
			context.clickScreenButton("snowberry.button.classic_editor");
			context.waitForScreen(PresetEditorScreen.class);
			context.takeScreenshot("snowberry_preset_editor");

			// Open the block picker, filter it, then return to the same working preset.
			context.clickScreenButton("snowberry.button.pick");
			context.waitForScreen(BlockPickerScreen.class);
			if (context.computeOnClient(SnowberryClientGameTest::countBlockIconButtons) == 0) {
				throw new AssertionError("Block picker has no icon tiles");
			}
			context.runOnClient(client -> {
				if (BlockIconRenderer.iconFor(Identifier.fromNamespaceAndPath("minecraft", "gold_block")) == null) {
					throw new AssertionError("Gold block has no inventory icon");
				}
			});
			context.takeScreenshot("snowberry_block_picker");
			double[] pickerCenter = context.computeOnClient(SnowberryClientGameTest::screenCenterPhysical);
			context.getInput().setCursorPos(pickerCenter[0], pickerCenter[1]);
			context.waitTicks(1);
			context.getInput().scroll(-1.0);
			context.waitTicks(2);
			if (context.computeOnClient(SnowberryClientGameTest::pickerScrollRow) <= 0) {
				throw new AssertionError("Scrolling down should advance the block picker grid");
			}
			context.getInput().typeChars("gold_block");
			context.waitTicks(2);
			if (context.computeOnClient(SnowberryClientGameTest::pickerScrollRow) != 0) {
				throw new AssertionError("Changing the picker query should reset scrolling");
			}
			context.takeScreenshot("snowberry_block_picker_search");
			context.clickScreenButton("snowberry.button.cancel");
			context.waitForScreen(PresetEditorScreen.class);

			// Select a block from a filtered picker and verify the working preset is updated.
			context.clickScreenButton("snowberry.button.pick");
			context.waitForScreen(BlockPickerScreen.class);
			context.getInput().typeChars("gold_block");
			context.waitTicks(2);
			clickButtonWithText(context, "Block of Gold (minecraft)");
			context.waitForScreen(PresetEditorScreen.class);
			context.takeScreenshot("snowberry_preset_editor_picked");

			context.clickScreenButton("snowberry.button.save");
			context.waitForScreen(PresetListScreen.class);
			int presetCount = context.computeOnClient(client -> SnowberryClient.config.presets.size());
			if (presetCount != 4) {
				throw new AssertionError("Expected 4 presets after saving a new one, got " + presetCount);
			}
			context.runOnClient(client -> {
				SnowberryConfig.Preset saved = null;
				for (SnowberryConfig.Preset preset : SnowberryClient.config.presets) {
					if ("preset_1".equals(preset.id)) {
						saved = preset;
						break;
					}
				}
				if (saved == null || saved.entries.isEmpty()
						|| !"minecraft:gold_block".equals(saved.entries.get(0).block)) {
					throw new AssertionError("Block picker selection was not applied to the saved preset");
				}
				if (SnowberryClient.config.recentBlocks.isEmpty()
						|| !"minecraft:gold_block".equals(SnowberryClient.config.recentBlocks.get(0))) {
					throw new AssertionError("Recent blocks were not updated");
				}
			});

			context.clickScreenButton("snowberry.button.copy");
			context.waitFor(client -> SnowberryClient.config.presets.size() == 5, 20);
			context.waitForScreen(PresetListScreen.class);

			// A distinct block in the wall is used as the in-world pick target.
			singleplayer.getServer().runCommand("setblock 0 -58 2 minecraft:diamond_block");
			context.waitTick();
			singleplayer.getConnection().waitForClientboundPackets();

			// P2-3: pick a block from the world into a new preset.
			context.clickScreenButton("snowberry.button.new_preset");
			context.waitForScreen(BlockPreviewScreen.class);
			context.clickScreenButton("snowberry.button.classic_editor");
			context.waitForScreen(PresetEditorScreen.class);
			context.clickScreenButton("snowberry.button.pick");
			context.waitForScreen(BlockPickerScreen.class);
			context.clickScreenButton("snowberry.button.pick_world");
			context.waitForScreen(null);
			// With no screen open the server runs again; wait until the client has the diamond update.
			context.waitFor(client -> client.level.getBlockState(new BlockPos(0, -58, 2)).getBlock() == Blocks.DIAMOND_BLOCK, 100);
			context.takeScreenshot("snowberry_world_pick_hint");
			aimAndPress(context, new BlockPos(0, -58, 2));
			context.waitForScreen(PresetEditorScreen.class);
			context.takeScreenshot("snowberry_preset_editor_worldpick");
			context.clickScreenButton("snowberry.button.save");
			context.waitForScreen(PresetListScreen.class);
			context.runOnClient(client -> {
				SnowberryConfig.Preset saved = findPreset("preset_2");
				if (saved == null || saved.entries.isEmpty()
						|| !"minecraft:diamond_block".equals(saved.entries.get(0).block)) {
					throw new AssertionError("World block pick was not applied to the saved preset");
				}
				if (!"minecraft:diamond_block".equals(SnowberryClient.config.recentBlocks.get(0))) {
					throw new AssertionError("World block pick did not update recent blocks");
				}
			});

			// P2-4: capture a small region from the world into another new preset.
			context.clickScreenButton("snowberry.button.new_preset");
			context.waitForScreen(BlockPreviewScreen.class);
			context.clickScreenButton("snowberry.button.classic_editor");
			context.waitForScreen(PresetEditorScreen.class);
			context.clickScreenButton("snowberry.button.select_region");
			context.waitForScreen(null);
			aimAndPress(context, new BlockPos(1, -58, 2));
			context.waitTicks(1);
			context.takeScreenshot("snowberry_region_corner1_hint");
			aimAndPress(context, new BlockPos(1, -57, 2));
			context.waitForScreen(PresetEditorScreen.class);
			context.takeScreenshot("snowberry_preset_editor_region");
			context.clickScreenButton("snowberry.button.save");
			context.waitForScreen(PresetListScreen.class);
			context.runOnClient(client -> {
				SnowberryConfig.Preset saved = findPreset("preset_3");
				if (saved == null || saved.entries.size() != 2) {
					throw new AssertionError("Region capture did not create two entries");
				}
				if (!"minecraft:stone".equals(saved.entries.get(0).block)
						|| !"minecraft:stone".equals(saved.entries.get(1).block)
						|| saved.entries.get(0).x != 0 || saved.entries.get(0).y != 0 || saved.entries.get(0).z != 0
						|| saved.entries.get(1).x != 0 || saved.entries.get(1).y != 1 || saved.entries.get(1).z != 0) {
					throw new AssertionError("Region capture produced unexpected entries");
				}
			});

			context.clickScreenButton("snowberry.button.settings");
			context.waitForScreen(SettingsScreen.class);
			context.takeScreenshot("snowberry_settings");
			context.clickScreenButton("snowberry.button.cancel");
			context.waitForScreen(PresetListScreen.class);

			// P2-5: result list, per-match hide/copy, clear + pause, resume, and HUD.
			context.clickScreenButton("snowberry.button.results");
			context.waitForScreen(ResultListScreen.class);
			context.takeScreenshot("snowberry_results");
			context.clickScreenButton("snowberry.button.next_short");
			context.waitForScreen(ResultListScreen.class);
			context.takeScreenshot("snowberry_results_page2");
			context.clickScreenButton("snowberry.button.prev_short");
			context.waitForScreen(ResultListScreen.class);
			context.clickScreenButton("snowberry.results.hide");
			context.waitFor(client -> !SnowberryClient.searchManager().renderData().hiddenMatches().isEmpty(), 20);
			context.takeScreenshot("snowberry_results_hidden");
			context.clickScreenButton("snowberry.button.copy");
			String clipboard = context.computeOnClient(client -> client.keyboardHandler.getClipboard());
			if (!"5, -50, 5".equals(clipboard)) {
				throw new AssertionError("Unexpected clipboard after Copy: " + clipboard);
			}
			context.clickScreenButton("snowberry.button.clear_results");
			context.waitFor(client -> SnowberryClient.searchManager().renderData().paused()
					&& SnowberryClient.searchManager().renderData().matches().isEmpty(), 20);
			context.takeScreenshot("snowberry_results_paused");
			context.clickScreenButton("snowberry.button.search_again");
			context.waitForScreen(null);
			context.waitFor(client -> SnowberryClient.searchManager().renderData().matches().size() > 0, 200);
			context.waitTicks(2);
			context.takeScreenshot("snowberry_hud");

			// HUD can be disabled from Settings without rescanning.
			context.setScreen(PresetListScreen::new);
			context.waitForScreen(PresetListScreen.class);
			context.clickScreenButton("snowberry.button.settings");
			context.waitForScreen(SettingsScreen.class);
			clickButtonWithText(context, "Show HUD: ON");
			context.clickScreenButton("snowberry.button.save");
			context.waitForScreen(PresetListScreen.class);
			context.waitFor(client -> !SnowberryClient.config.settings.showHud
					&& !SnowberryClient.searchManager().renderData().showHud(), 20);

			// Preset Edit now opens the 3D editor first; the classic editor is reachable
			// from inside 3D, and its 3D Preview button returns to the 3D view.
			context.clickScreenButton("snowberry.button.edit");
			context.waitForScreen(BlockPreviewScreen.class);
			context.takeScreenshot("snowberry_preset_edit_3d");
			context.clickScreenButton("snowberry.button.classic_editor");
			context.waitForScreen(PresetEditorScreen.class);
			context.clickScreenButton("snowberry.button.preview_3d");
			context.waitForScreen(BlockPreviewScreen.class);
			context.waitTicks(2);
			context.takeScreenshot("snowberry_preset_model_preview");
			context.clickScreenButton("snowberry.button.done");
			context.waitForScreen(PresetListScreen.class);

			// M0: real block models rendered in a picture-in-picture GUI target.
			List<SnowberryConfig.Entry> previewEntries = List.of(
					entry(-1, 0, -1, "minecraft:stone"),
					entry(0, 0, -1, "minecraft:stone_bricks"),
					entry(1, 0, -1, "minecraft:stone"),
					entry(-1, 0, 0, "minecraft:stone_bricks"),
					entry(0, 0, 0, "minecraft:gold_block"),
					entry(1, 0, 0, "minecraft:stone_bricks"),
					entry(-1, 0, 1, "minecraft:stone"),
					entry(0, 0, 1, "minecraft:stone_bricks"),
					entry(1, 0, 1, "minecraft:stone"),
					entry(0, 1, 0, "minecraft:diamond_block"),
					entry(-1, 1, 0, "minecraft:oak_stairs"),
					entry(1, 1, 0, "minecraft:glass"),
					entry(0, 1, -1, "minecraft:oak_slab"),
					entry(0, 1, 1, "minecraft:oak_planks"));
			SnowberryConfig.Preset demoPreset = previewPreset(previewEntries, 9);
			context.setScreen(() -> new BlockPreviewScreen(demoPreset, selected -> null));
			context.waitForScreen(BlockPreviewScreen.class);
			context.waitTicks(2);
			if (!"PLACE".equals(context.computeOnClient(SnowberryClientGameTest::previewMouseMode))) {
				throw new AssertionError("The 3D editor should open in Place mode");
			}
			context.takeScreenshot("snowberry_model_preview");
			clickButtonWithText(context, "Layer: All");
			context.waitTicks(1);
			context.takeScreenshot("snowberry_model_preview_layer0");
			clickButtonWithText(context, "Layer: 0");
			context.waitTicks(1);
			context.takeScreenshot("snowberry_model_preview_layer1");
			clickButtonWithText(context, "Layer: 1");
			context.waitTicks(1);
			float yawBefore = context.computeOnClient(SnowberryClientGameTest::previewYaw);
			double[] center = context.computeOnClient(SnowberryClientGameTest::previewViewportCenter);
			context.getInput().setCursorPos(center[0], center[1]);
			context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.getInput().moveCursor(50.0, 0.0);
			context.waitTicks(1);
			context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(1);
			float yawAfter = context.computeOnClient(SnowberryClientGameTest::previewYaw);
			if (yawAfter <= yawBefore) {
				throw new AssertionError("Dragging right should increase preview yaw (was "
						+ yawBefore + ", now " + yawAfter + ")");
			}
			context.getInput().scroll(2.0);
			context.waitTicks(1);
			float zoomBeforeClose = context.computeOnClient(SnowberryClientGameTest::previewZoom);
			context.takeScreenshot("snowberry_model_preview_rotated");
			int[] windowSize = context.computeOnClient(client -> new int[] {
					client.getWindow().getWidth(), client.getWindow().getHeight()
			});
			context.getInput().resizeWindow(960, 540);
			context.waitTicks(2);
			context.takeScreenshot("snowberry_model_preview_resized");
			context.getInput().resizeWindow(windowSize[0], windowSize[1]);
			context.waitTicks(2);
			rightDragPreview(context, 25.0, 12.0);
			float[] panBeforeClose = context.computeOnClient(SnowberryClientGameTest::previewPan);
			float[] viewBeforeClose = context.computeOnClient(SnowberryClientGameTest::previewViewReference);
			context.clickScreenButton("snowberry.button.done");
			context.waitForScreen(null);

			// Reopening the same preset keeps its last camera view, even after blocks are added.
			context.runOnClient(client -> demoPreset.entries.add(entry(4, 2, 4, "minecraft:stone")));
			context.setScreen(() -> new BlockPreviewScreen(demoPreset, selected -> null));
			context.waitForScreen(BlockPreviewScreen.class);
			context.waitTicks(2);
			float reopenedYaw = context.computeOnClient(SnowberryClientGameTest::previewYaw);
			float reopenedZoom = context.computeOnClient(SnowberryClientGameTest::previewZoom);
			float[] reopenedPan = context.computeOnClient(SnowberryClientGameTest::previewPan);
			float[] viewAfterReopen = context.computeOnClient(SnowberryClientGameTest::previewViewReference);
			if (Math.abs(reopenedYaw - yawAfter) > 0.001F
					|| Math.abs(reopenedZoom - zoomBeforeClose) > 0.001F) {
				throw new AssertionError("Preview yaw/zoom was not retained across reopening");
			}
			for (int i = 0; i < reopenedPan.length; i++) {
				if (Math.abs(reopenedPan[i] - panBeforeClose[i]) > 0.001F) {
					throw new AssertionError("Preview pan was not retained across reopening");
				}
			}
			for (int i = 0; i < viewBeforeClose.length; i++) {
				if (Math.abs(viewBeforeClose[i] - viewAfterReopen[i]) > 0.0001F) {
					throw new AssertionError("Preview framing reference was not retained across reopening");
				}
			}
			if (!"PLACE".equals(context.computeOnClient(SnowberryClientGameTest::previewMouseMode))) {
				throw new AssertionError("The reopened 3D editor should still open in Place mode");
			}
			context.clickScreenButton("snowberry.button.done");
			context.waitForScreen(null);

			// Resource reloads clear the preview model cache and the preview can be reopened.
			CompletableFuture<Void> reload = context.computeOnClient(client -> client.reloadResourcePacks());
			context.waitFor(client -> reload.isDone() && client.gui.overlay() == null, 400);
			reload.join();
			context.waitTicks(2);
			context.setScreen(() -> new BlockPreviewScreen(previewPreset(previewEntries, 9), selected -> null));
			context.waitForScreen(BlockPreviewScreen.class);
			context.waitTicks(2);
			context.takeScreenshot("snowberry_model_preview_after_reload");
			context.clickScreenButton("snowberry.button.done");
			context.waitForScreen(null);

			// A single cube makes the perspective convergence easy to inspect.
			context.setScreen(() -> new BlockPreviewScreen(
					previewPreset(List.of(entry(0, 0, 0, "minecraft:stone")), -1), selected -> null));
			context.waitForScreen(BlockPreviewScreen.class);
			context.waitTicks(2);
			context.takeScreenshot("snowberry_model_preview_single_block");
			context.clickScreenButton("snowberry.button.done");
			context.waitForScreen(null);

			// M2: right-drag pan, ray picking, replacement, place-mode editing, anchor
			// selection, removal and undo/redo.
			AtomicInteger returnedSelection = new AtomicInteger(-2);
			SnowberryConfig.Preset editPreset = previewPreset(
					List.of(entry(0, 0, 0, "minecraft:stone")), 0);
			context.setScreen(() -> new BlockPreviewScreen(editPreset, selected -> {
				returnedSelection.set(selected);
				return null;
			}));
			context.waitForScreen(BlockPreviewScreen.class);
			context.waitTicks(2);
			context.takeScreenshot("snowberry_model_preview_edit");

			// Right-dragging pans the camera without rotating it or editing the preset.
			float yawBeforePan = context.computeOnClient(SnowberryClientGameTest::previewYaw);
			rightDragPreview(context, 40.0, 20.0);
			float[] panAfter = context.computeOnClient(SnowberryClientGameTest::previewPan);
			if (Math.abs(panAfter[0]) + Math.abs(panAfter[1]) + Math.abs(panAfter[2]) < 0.01F) {
				throw new AssertionError("Right-dragging should pan the preview camera");
			}
			float yawAfterPan = context.computeOnClient(SnowberryClientGameTest::previewYaw);
			if (Math.abs(yawAfterPan - yawBeforePan) > 0.001F) {
				throw new AssertionError("Right-dragging should not rotate the preview camera");
			}
			if (!context.computeOnClient(client -> editPreset.entries.size() == 1)) {
				throw new AssertionError("Right-dragging should not edit the preview");
			}
			context.takeScreenshot("snowberry_model_preview_panned");
			context.clickScreenButton("snowberry.button.reset_view");
			context.waitTicks(1);
			float[] panReset = context.computeOnClient(SnowberryClientGameTest::previewPan);
			if (Math.abs(panReset[0]) + Math.abs(panReset[1]) + Math.abs(panReset[2]) > 0.001F) {
				throw new AssertionError("Reset view should clear the pan offset");
			}

			// The editor opens in Place mode; switch to Select for ray picking.
			clickButtonStartingWith(context, "Mode: ");
			context.waitTicks(1);
			clickPreviewViewportCenter(context);
			int pickedEntry = context.computeOnClient(SnowberryClientGameTest::previewSelectedEntry);
			if (pickedEntry != 0) {
				throw new AssertionError("Expected ray picking to select entry 0, got " + pickedEntry);
			}
			context.takeScreenshot("snowberry_model_preview_edit_selected");

			// Cancelling the block picker returns to the same preview without changing anything.
			context.clickScreenButton("snowberry.button.replace");
			context.waitForScreen(BlockPickerScreen.class);
			context.clickScreenButton("snowberry.button.cancel");
			context.waitForScreen(BlockPreviewScreen.class);
			context.waitTicks(1);
			context.runOnClient(client -> {
				if (!"minecraft:stone".equals(editPreset.entries.get(0).block)
						|| previewSelectedEntry(client) != 0) {
					throw new AssertionError("Cancelling the replace picker changed the preview");
				}
			});

			context.clickScreenButton("snowberry.button.replace");
			context.waitForScreen(BlockPickerScreen.class);
			choosePreviewBlock(context, "gold_block", "Block of Gold (minecraft)");
			context.waitFor(client -> "minecraft:gold_block".equals(editPreset.entries.get(0).block), 20);
			context.takeScreenshot("snowberry_model_preview_edit_replaced");
			context.clickScreenButton("snowberry.button.undo");
			context.waitFor(client -> "minecraft:stone".equals(editPreset.entries.get(0).block), 20);
			context.clickScreenButton("snowberry.button.redo");
			context.waitFor(client -> "minecraft:gold_block".equals(editPreset.entries.get(0).block), 20);

			// Place mode: hovering a face shows a preview overlay, left-click deletes it,
			// and a chosen placement block is used by right-click without reopening the picker.
			clickButtonStartingWith(context, "Mode: ");
			context.waitTicks(1);
			movePreviewCursorToViewportCenter(context);
			context.runOnClient(client -> {
				if (previewHoveredFace(client) == null) {
					throw new AssertionError("Place mode did not highlight the hovered block face");
				}
			});
			context.takeScreenshot("snowberry_model_preview_place_overlay");
			clickPreviewViewportCenter(context);
			context.waitFor(client -> editPreset.entries.isEmpty(), 20);
			context.clickScreenButton("snowberry.button.undo");
			context.waitFor(client -> editPreset.entries.size() == 1
					&& "minecraft:gold_block".equals(editPreset.entries.get(0).block), 20);
			if (context.computeOnClient(SnowberryClientGameTest::previewSelectedEntry) != 0) {
				throw new AssertionError("Undo did not restore the block deleted in place mode");
			}

			clickButtonStartingWith(context, "Block: ");
			context.waitForScreen(BlockPickerScreen.class);
			context.takeScreenshot("snowberry_block_picker_current_place");
			choosePreviewBlock(context, "diamond_block", "Block of Diamond (minecraft)");
			if (!"minecraft:diamond_block".equals(context.computeOnClient(SnowberryClientGameTest::previewPlacementBlock))) {
				throw new AssertionError("The placement block picker did not set the current block");
			}
			float[] viewBeforePlace = context.computeOnClient(SnowberryClientGameTest::previewViewReference);
			float[] centerBeforePlace = context.computeOnClient(SnowberryClientGameTest::previewSceneCenter);
			rightClickPreviewViewportCenter(context);
			context.waitFor(client -> editPreset.entries.size() == 2
					&& client.gui.screen() instanceof BlockPreviewScreen, 20);
			float[] viewAfterPlace = context.computeOnClient(SnowberryClientGameTest::previewViewReference);
			for (int i = 0; i < viewBeforePlace.length; i++) {
				if (Math.abs(viewBeforePlace[i] - viewAfterPlace[i]) > 0.0001F) {
					throw new AssertionError("Placing a block moved the preview camera view");
				}
			}
			float[] centerAfterPlace = context.computeOnClient(SnowberryClientGameTest::previewSceneCenter);
			if (Math.abs(centerAfterPlace[0] - centerBeforePlace[0])
					+ Math.abs(centerAfterPlace[1] - centerBeforePlace[1])
					+ Math.abs(centerAfterPlace[2] - centerBeforePlace[2]) < 0.0001F) {
				throw new AssertionError("Placement did not change the scene bounds; camera lock was not exercised");
			}
			context.runOnClient(client -> {
				SnowberryConfig.Entry first = editPreset.entries.get(0);
				SnowberryConfig.Entry second = editPreset.entries.get(1);
				if (!"minecraft:gold_block".equals(first.block)
						|| first.x != 0 || first.y != 0 || first.z != 0) {
					throw new AssertionError("Replace changed more than the selected block");
				}
				if (!"minecraft:diamond_block".equals(second.block)) {
					throw new AssertionError("Added entry used unexpected block: " + second.block);
				}
				int distance = Math.abs(second.x - first.x) + Math.abs(second.y - first.y)
						+ Math.abs(second.z - first.z);
				if (distance != 1) {
					throw new AssertionError("Added entry is not on the clicked face: "
							+ second.x + "," + second.y + "," + second.z);
				}
				if (previewSelectedEntry(client) != 1) {
					throw new AssertionError("Added entry was not selected");
				}
			});
			context.takeScreenshot("snowberry_model_preview_edit_placed");
			context.clickScreenButton("snowberry.button.undo");
			context.waitFor(client -> editPreset.entries.size() == 1, 20);
			context.clickScreenButton("snowberry.button.redo");
			context.waitFor(client -> editPreset.entries.size() == 2, 20);

			context.clickScreenButton("snowberry.button.set_anchor");
			context.waitFor(client -> editPreset.anchorEntry == 1, 20);
			context.clickScreenButton("snowberry.button.remove");
			context.waitFor(client -> editPreset.entries.size() == 1 && editPreset.anchorEntry == 0, 20);
			if (context.computeOnClient(SnowberryClientGameTest::previewSelectedEntry) != -1) {
				throw new AssertionError("Removing the selected entry should clear the selection");
			}
			context.takeScreenshot("snowberry_model_preview_edit_removed");
			context.clickScreenButton("snowberry.button.undo");
			context.waitFor(client -> editPreset.entries.size() == 2 && editPreset.anchorEntry == 1, 20);
			if (context.computeOnClient(SnowberryClientGameTest::previewSelectedEntry) != 1) {
				throw new AssertionError("Undo did not restore the previous selection");
			}
			context.clickScreenButton("snowberry.button.redo");
			context.waitFor(client -> editPreset.entries.size() == 1 && editPreset.anchorEntry == 0, 20);
			clickRecentBlock(context, "minecraft:gold_block");
			context.waitFor(client -> "minecraft:gold_block".equals(previewPlacementBlock(client)), 20);
			context.clickScreenButton("snowberry.button.done");
			context.waitForScreen(null);
			if (context.computeOnClient(client -> returnedSelection.get()) != -1) {
				throw new AssertionError("Preview returned an unexpected selection");
			}

			// An empty preview can create its first block from the place-mode ground grid;
			// Delete/Backspace plus Ctrl+Z/Ctrl+Y still drive the editing shortcuts.
			SnowberryConfig.Preset emptyPreset = previewPreset(List.of(), 0);
			int[] emptyWindowSize = context.computeOnClient(client -> new int[] {
					client.getWindow().getWidth(), client.getWindow().getHeight()
			});
			context.setScreen(() -> new BlockPreviewScreen(emptyPreset, selected -> null));
			context.waitForScreen(BlockPreviewScreen.class);
			context.waitTicks(2);
			context.takeScreenshot("snowberry_model_preview_empty");
			context.takeScreenshot("snowberry_model_preview_ground_grid");
			movePreviewCursorToViewportCenter(context);
			context.runOnClient(client -> {
				PreviewFaceOverlay overlay = previewHoveredFace(client);
				if (overlay == null || overlay.normalY() != 1) {
					throw new AssertionError("Place mode did not highlight the hovered ground cell");
				}
			});
			context.takeScreenshot("snowberry_model_preview_ground_overlay");
			clickButtonStartingWith(context, "Block: ");
			context.waitForScreen(BlockPickerScreen.class);
			context.takeScreenshot("snowberry_block_picker_current_empty");
			context.getInput().resizeWindow(960, 540);
			context.waitTicks(2);
			context.clickScreenButton("snowberry.button.cancel");
			context.waitForScreen(BlockPreviewScreen.class);
			context.waitTicks(1);
			context.takeScreenshot("snowberry_model_preview_after_picker_resize");
			context.getInput().resizeWindow(emptyWindowSize[0], emptyWindowSize[1]);
			context.waitTicks(2);
			if (!context.computeOnClient(client -> emptyPreset.entries.isEmpty())) {
				throw new AssertionError("Cancelling the block picker changed the preset");
			}

			clickButtonStartingWith(context, "Block: ");
			context.waitForScreen(BlockPickerScreen.class);
			choosePreviewBlock(context, "gold_block", "Block of Gold (minecraft)");
			if (!"minecraft:gold_block".equals(context.computeOnClient(SnowberryClientGameTest::previewPlacementBlock))) {
				throw new AssertionError("The block picker did not retain the placement block");
			}
			rightClickPreviewViewportCenter(context);
			context.waitFor(client -> emptyPreset.entries.size() == 1, 20);
			context.runOnClient(client -> {
				SnowberryConfig.Entry added = emptyPreset.entries.get(0);
				if ((added.x != 0 && added.x != -1) || added.y != 0
						|| (added.z != 0 && added.z != -1)
						|| !"minecraft:gold_block".equals(added.block)) {
					throw new AssertionError("Ground click added the wrong entry: "
							+ added.x + "," + added.y + "," + added.z + " " + added.block);
				}
				if (previewSelectedEntry(client) != 0) {
					throw new AssertionError("The ground-added block was not selected");
				}
			});
			context.takeScreenshot("snowberry_model_preview_ground_added");
			CompletableFuture<Void> previewReload = context.computeOnClient(client -> client.reloadResourcePacks());
			context.waitFor(client -> previewReload.isDone() && client.gui.overlay() == null, 400);
			previewReload.join();
			context.waitTicks(2);
			if (!context.computeOnClient(client -> client.gui.screen() instanceof BlockPreviewScreen
					&& emptyPreset.entries.size() == 1)) {
				throw new AssertionError("A resource reload while editing did not preserve the preview");
			}
			pressPreviewKey(context, new KeyEvent(
					InputConstants.KEY_DELETE, InputConstants.KEYCODE_DELETE, 0, false));
			context.waitFor(client -> emptyPreset.entries.isEmpty(), 20);
			if (context.computeOnClient(SnowberryClientGameTest::previewSelectedEntry) != -1) {
				throw new AssertionError("Delete did not clear the selection");
			}
			pressPreviewKey(context, new KeyEvent(
					InputConstants.KEY_Z, InputConstants.KEYCODE_Z, InputConstants.MOD_CONTROL, false));
			context.waitFor(client -> emptyPreset.entries.size() == 1, 20);
			if (context.computeOnClient(SnowberryClientGameTest::previewSelectedEntry) != 0) {
				throw new AssertionError("Ctrl+Z did not restore the selection");
			}
			pressPreviewKey(context, new KeyEvent(
					InputConstants.KEY_Y, InputConstants.KEYCODE_Y, InputConstants.MOD_CONTROL, false));
			context.waitFor(client -> emptyPreset.entries.isEmpty(), 20);
			pressPreviewKey(context, new KeyEvent(
					InputConstants.KEY_Z, InputConstants.KEYCODE_Z, InputConstants.MOD_CONTROL, false));
			context.waitFor(client -> emptyPreset.entries.size() == 1, 20);
			pressPreviewKey(context, new KeyEvent(
					InputConstants.KEY_BACKSPACE, InputConstants.KEYCODE_BACKSPACE, 0, false));
			context.waitFor(client -> emptyPreset.entries.isEmpty(), 20);
			// The chosen placement block is still used without reopening the picker.
			rightClickPreviewViewportCenter(context);
			context.waitFor(client -> emptyPreset.entries.size() == 1
					&& "minecraft:gold_block".equals(emptyPreset.entries.get(0).block), 20);
			context.clickScreenButton("snowberry.button.done");
			context.waitForScreen(null);

			// Switching to a layer that does not contain the selected entry clears the selection.
			SnowberryConfig.Preset layerPreset = previewPreset(List.of(
					entry(0, 0, 0, "minecraft:stone"),
					entry(0, 1, 0, "minecraft:gold_block")), 0);
			context.setScreen(() -> new BlockPreviewScreen(layerPreset, selected -> null));
			context.waitForScreen(BlockPreviewScreen.class);
			context.runOnClient(client -> setPreviewInt(client, "selectedEntryIndex", 1));
			clickButtonWithText(context, "Layer: All");
			context.waitTicks(1);
			if (context.computeOnClient(SnowberryClientGameTest::previewSelectedEntry) != -1) {
				throw new AssertionError("Switching layers should clear a hidden selection");
			}
			context.takeScreenshot("snowberry_model_preview_layer_clear");
			context.clickScreenButton("snowberry.button.done");
			context.waitForScreen(null);

			// Returning from the preview opens the editor on the selected entry's page and marks it.
			List<SnowberryConfig.Entry> syncEntries = new ArrayList<>();
			for (int i = 0; i < 6; i++) {
				syncEntries.add(entry(i, 0, 0, "minecraft:stone"));
			}
			SnowberryConfig.Preset syncPreset = previewPreset(syncEntries, 0);
			context.setScreen(() -> new PresetEditorScreen(-1, syncPreset, 0, null, 5));
			context.waitForScreen(PresetEditorScreen.class);
			int syncPage = context.computeOnClient(SnowberryClientGameTest::editorPage);
			if (syncPage != 1) {
				throw new AssertionError("Expected the editor to open on page 1 for entry 5, got " + syncPage);
			}
			context.takeScreenshot("snowberry_preset_editor_selection_sync");
			context.clickScreenButton("snowberry.button.cancel");
			context.waitForScreen(PresetListScreen.class);

			// Unsaved changes in the default 3D editor: Escape prompts, Done saves directly.
			int presetCountBeforeDoneSave = context.computeOnClient(client -> SnowberryClient.config.presets.size());
			context.clickScreenButton("snowberry.button.new_preset");
			context.waitForScreen(BlockPreviewScreen.class);
			rightClickPreviewViewportCenter(context);
			context.waitFor(client -> previewSessionEntryCount(client) == 2, 20);
			pressPreviewKey(context, new KeyEvent(InputConstants.KEY_ESCAPE, 27, 0, false));
			context.waitForScreen(UnsavedChangesScreen.class);
			context.takeScreenshot("snowberry_unsaved_prompt_3d");
			context.clickScreenButton("snowberry.button.cancel");
			context.waitForScreen(BlockPreviewScreen.class);
			if (context.computeOnClient(SnowberryClientGameTest::previewSessionEntryCount) != 2) {
				throw new AssertionError("Cancelling the unsaved prompt lost 3D edits");
			}
			context.clickScreenButton("snowberry.button.done");
			context.waitForScreen(PresetListScreen.class);
			int presetCountAfterDoneSave = context.computeOnClient(client -> SnowberryClient.config.presets.size());
			if (presetCountAfterDoneSave != presetCountBeforeDoneSave + 1) {
				throw new AssertionError("3D Done did not save the new preset");
			}
			context.runOnClient(client -> {
				SnowberryConfig.Preset saved = SnowberryClient.config.presets.get(
						SnowberryClient.config.presets.size() - 1);
				if (saved.entries.size() != 2) {
					throw new AssertionError("Saved 3D preset has unexpected entries");
				}
			});

			// Unsaved changes in the classic editor: Cancel returns to the editor, Discard drops it.
			int presetCountBeforePromptDiscard = context.computeOnClient(client -> SnowberryClient.config.presets.size());
			context.clickScreenButton("snowberry.button.new_preset");
			context.waitForScreen(BlockPreviewScreen.class);
			context.clickScreenButton("snowberry.button.classic_editor");
			context.waitForScreen(PresetEditorScreen.class);
			context.clickScreenButton("snowberry.button.add_entry");
			context.waitFor(client -> editorSessionEntryCount(client) == 2, 20);
			context.clickScreenButton("snowberry.button.cancel");
			context.waitForScreen(UnsavedChangesScreen.class);
			context.takeScreenshot("snowberry_unsaved_prompt_editor");
			context.clickScreenButton("snowberry.button.cancel");
			context.waitForScreen(PresetEditorScreen.class);
			if (context.computeOnClient(SnowberryClientGameTest::editorSessionEntryCount) != 2) {
				throw new AssertionError("Cancelling the unsaved prompt lost classic editor edits");
			}
			context.clickScreenButton("snowberry.button.cancel");
			context.waitForScreen(UnsavedChangesScreen.class);
			context.clickScreenButton("snowberry.button.discard");
			context.waitForScreen(PresetListScreen.class);
			if (context.computeOnClient(client -> SnowberryClient.config.presets.size()) != presetCountBeforePromptDiscard) {
				throw new AssertionError("Discarding unsaved changes unexpectedly created a preset");
			}

			// Preset Info in 3D edits the display name and bounding-box color; Done saves both.
			context.clickScreenButton("snowberry.button.new_preset");
			context.waitForScreen(BlockPreviewScreen.class);
			context.clickScreenButton("snowberry.button.preset_info");
			context.waitForScreen(PresetInfoScreen.class);
			setPresetInfoFields(context, "Signal Blue", "#3399FF");
			context.waitTicks(1);
			context.takeScreenshot("snowberry_preset_info");
			context.clickScreenButton("snowberry.button.save");
			context.waitForScreen(BlockPreviewScreen.class);
			context.clickScreenButton("snowberry.button.done");
			context.waitForScreen(PresetListScreen.class);
			context.runOnClient(client -> {
				SnowberryConfig.Preset saved = SnowberryClient.config.presets.get(
						SnowberryClient.config.presets.size() - 1);
				if (!"Signal Blue".equals(saved.name) || !"#3399FF".equals(saved.color)) {
					throw new AssertionError("Preset Info did not save name/color: "
							+ saved.name + ", " + saved.color);
				}
			});

			// The face overlay color is saved from Settings and converted with the editor alpha.
			context.clickScreenButton("snowberry.button.settings");
			context.waitForScreen(SettingsScreen.class);
			setSettingsFaceOverlayColor(context, "#33CCFF");
			context.clickScreenButton("snowberry.button.save");
			context.waitForScreen(PresetListScreen.class);
			context.runOnClient(client -> {
				if (!"#33CCFF".equals(SnowberryClient.config.settings.faceOverlayColor)) {
					throw new AssertionError("Face overlay color was not saved");
				}
				if (ConfigManager.parseFaceOverlayColor("#33CCFF") != 0x7F33CCFF) {
					throw new AssertionError("Face overlay color did not get the default alpha");
				}
			});

			context.setScreen(() -> null);
			context.waitForScreen(null);
		}
	}

	private static SnowberryConfig.Entry entry(int x, int y, int z, String block) {
		SnowberryConfig.Entry entry = new SnowberryConfig.Entry();
		entry.x = x;
		entry.y = y;
		entry.z = z;
		entry.block = block;
		return entry;
	}

	private static SnowberryConfig.Preset previewPreset(List<SnowberryConfig.Entry> entries, int anchorEntry) {
		SnowberryConfig.Preset preset = new SnowberryConfig.Preset();
		preset.id = "preview_test_" + (++previewPresetCounter);
		preset.name = "Preview test";
		preset.enabled = true;
		preset.color = "#FFD24A";
		preset.anchorEntry = anchorEntry;
		preset.entries = new ArrayList<>(entries);
		return preset;
	}

	private static int presetMatchCount(Minecraft client, String presetId) {
		int count = 0;
		for (Match match : SnowberryClient.searchManager().renderData().matches()) {
			if (match.preset().id.equals(presetId)) {
				count++;
			}
		}
		return count;
	}

	private static SnowberryConfig.Preset findPreset(String id) {
		for (SnowberryConfig.Preset preset : SnowberryClient.config.presets) {
			if (id.equals(preset.id)) {
				return preset;
			}
		}
		return null;
	}

	private static void aimAndPress(ClientGameTestContext context, BlockPos target) {
		context.getInput().lookAt(target);
		context.waitFor(client -> client.hitResult instanceof BlockHitResult hit
				&& hit.getBlockPos().equals(target), 60);
		context.getInput().pressKey(SnowberryClient.pickTargetKey());
	}

	private static void clickButtonWithText(ClientGameTestContext context, String text) {
		context.runOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				throw new AssertionError("No screen open");
			}
			for (GuiEventListener child : screen.children()) {
				if (child instanceof Button button && button.getMessage().getString().equals(text)) {
					button.onPress(new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
					return;
				}
			}
			throw new AssertionError("Could not find button with text: " + text);
		});
	}

	private static void clickButtonStartingWith(ClientGameTestContext context, String prefix) {
		context.runOnClient(client -> {
			Screen screen = client.gui.screen();
			if (screen == null) {
				throw new AssertionError("No screen open");
			}
			for (GuiEventListener child : screen.children()) {
				if (child instanceof Button button && button.getMessage().getString().startsWith(prefix)) {
					button.onPress(new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
					return;
				}
			}
			throw new AssertionError("Could not find button starting with: " + prefix);
		});
	}

	private static int countBlockIconButtons(Minecraft client) {
		Screen screen = client.gui.screen();
		if (screen == null) {
			return 0;
		}
		int count = 0;
		for (GuiEventListener child : screen.children()) {
			if (child instanceof BlockIconButton) {
				count++;
			}
		}
		return count;
	}

	private static double[] screenCenterPhysical(Minecraft client) {
		Screen screen = client.gui.screen();
		if (screen == null) {
			throw new AssertionError("No screen open");
		}
		double scale = client.getWindow().getGuiScale();
		return new double[] { screen.width * 0.5 * scale, screen.height * 0.5 * scale };
	}

	private static int pickerScrollRow(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPickerScreen)) {
			throw new AssertionError("Block picker is not open");
		}
		try {
			Field field = BlockPickerScreen.class.getDeclaredField("scrollRow");
			field.setAccessible(true);
			return field.getInt(screen);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Unable to read picker scroll row", e);
		}
	}

	private static void clickRecentBlock(ClientGameTestContext context, String blockId) {
		context.runOnClient(client -> {
			Screen screen = client.gui.screen();
			if (!(screen instanceof BlockPreviewScreen)) {
				throw new AssertionError("Preview screen is not open");
			}
			for (GuiEventListener child : screen.children()) {
				if (child instanceof BlockQuickButton quick
						&& quick.blockId().toString().equals(blockId)) {
					quick.onPress(new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
					return;
				}
			}
			throw new AssertionError("Could not find recent block button: " + blockId);
		});
	}

	private static void setPresetInfoFields(ClientGameTestContext context, String name, String color) {
		context.runOnClient(client -> {
			Screen screen = client.gui.screen();
			if (!(screen instanceof PresetInfoScreen)) {
				throw new AssertionError("Preset info screen is not open");
			}
			try {
				Field nameField = PresetInfoScreen.class.getDeclaredField("nameBox");
				nameField.setAccessible(true);
				((EditBox) nameField.get(screen)).setValue(name);
				Field colorField = PresetInfoScreen.class.getDeclaredField("colorBox");
				colorField.setAccessible(true);
				((EditBox) colorField.get(screen)).setValue(color);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("Unable to write preset info fields", e);
			}
		});
	}

	private static void setSettingsFaceOverlayColor(ClientGameTestContext context, String color) {
		context.runOnClient(client -> {
			Screen screen = client.gui.screen();
			if (!(screen instanceof SettingsScreen)) {
				throw new AssertionError("Settings screen is not open");
			}
			try {
				Field field = SettingsScreen.class.getDeclaredField("faceOverlayBox");
				field.setAccessible(true);
				((EditBox) field.get(screen)).setValue(color);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("Unable to write face overlay color", e);
			}
		});
	}

	private static float previewYaw(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		try {
			Field field = BlockPreviewScreen.class.getDeclaredField("yaw");
			field.setAccessible(true);
			return field.getFloat(screen);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Unable to read preview yaw", e);
		}
	}

	private static float previewZoom(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		return readPreviewFloat(screen, "zoom");
	}

	private static String previewMouseMode(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		try {
			Field field = BlockPreviewScreen.class.getDeclaredField("mouseMode");
			field.setAccessible(true);
			return String.valueOf(field.get(screen));
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Unable to read preview mouse mode", e);
		}
	}

	private static int previewSelectedEntry(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		return readPreviewInt(screen, "selectedEntryIndex");
	}

	private static int previewSessionEntryCount(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		try {
			Field field = BlockPreviewScreen.class.getDeclaredField("session");
			field.setAccessible(true);
			PresetEditSession session = (PresetEditSession) field.get(screen);
			if (session == null) {
				throw new AssertionError("Preview screen has no edit session");
			}
			return session.working().entries.size();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Unable to read preview edit session", e);
		}
	}

	private static int editorSessionEntryCount(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof PresetEditorScreen)) {
			throw new AssertionError("Preset editor is not open");
		}
		try {
			Field field = PresetEditorScreen.class.getDeclaredField("session");
			field.setAccessible(true);
			PresetEditSession session = (PresetEditSession) field.get(screen);
			if (session == null) {
				throw new AssertionError("Preset editor has no edit session");
			}
			return session.working().entries.size();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Unable to read editor edit session", e);
		}
	}

	private static float[] previewPan(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		return new float[] {
				readPreviewFloat(screen, "panX"),
				readPreviewFloat(screen, "panY"),
				readPreviewFloat(screen, "panZ")
		};
	}

	private static float[] previewViewReference(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		return new float[] {
				readPreviewFloat(screen, "viewCenterX"),
				readPreviewFloat(screen, "viewCenterY"),
				readPreviewFloat(screen, "viewCenterZ"),
				readPreviewInt(screen, "viewSizeX"),
				readPreviewInt(screen, "viewSizeY"),
				readPreviewInt(screen, "viewSizeZ")
		};
	}

	private static float[] previewSceneCenter(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		return new float[] {
				readPreviewFloat(screen, "centerX"),
				readPreviewFloat(screen, "centerY"),
				readPreviewFloat(screen, "centerZ")
		};
	}

	private static PreviewFaceOverlay previewHoveredFace(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		try {
			Field field = BlockPreviewScreen.class.getDeclaredField("hoveredFace");
			field.setAccessible(true);
			return (PreviewFaceOverlay) field.get(screen);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Unable to read hovered preview face", e);
		}
	}

	private static String previewPlacementBlock(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		try {
			Field field = BlockPreviewScreen.class.getDeclaredField("currentPlacementBlockId");
			field.setAccessible(true);
			return (String) field.get(screen);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Unable to read placement block", e);
		}
	}

	private static int editorPage(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof PresetEditorScreen)) {
			throw new AssertionError("Preset editor is not open");
		}
		try {
			Field field = PresetEditorScreen.class.getDeclaredField("page");
			field.setAccessible(true);
			return field.getInt(screen);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Unable to read editor page", e);
		}
	}

	private static double[] previewViewportCenter(Minecraft client) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		int x0 = readPreviewInt(screen, "viewportX0");
		int x1 = readPreviewInt(screen, "viewportX1");
		int y0 = readPreviewInt(screen, "viewportY0");
		int y1 = readPreviewInt(screen, "viewportY1");
		double scale = client.getWindow().getGuiScale();
		return new double[] { (x0 + x1) * 0.5 * scale, (y0 + y1) * 0.5 * scale };
	}

	private static int readPreviewInt(Screen screen, String fieldName) {
		try {
			Field field = BlockPreviewScreen.class.getDeclaredField(fieldName);
			field.setAccessible(true);
			return field.getInt(screen);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Unable to read preview field " + fieldName, e);
		}
	}

	private static float readPreviewFloat(Screen screen, String fieldName) {
		try {
			Field field = BlockPreviewScreen.class.getDeclaredField(fieldName);
			field.setAccessible(true);
			return field.getFloat(screen);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Unable to read preview field " + fieldName, e);
		}
	}

	private static void setPreviewInt(Minecraft client, String fieldName, int value) {
		Screen screen = client.gui.screen();
		if (!(screen instanceof BlockPreviewScreen)) {
			throw new AssertionError("Preview screen is not open");
		}
		try {
			Field field = BlockPreviewScreen.class.getDeclaredField(fieldName);
			field.setAccessible(true);
			field.setInt(screen, value);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Unable to write preview field " + fieldName, e);
		}
	}

	private static void clickPreviewViewportCenter(ClientGameTestContext context) {
		double[] center = context.computeOnClient(SnowberryClientGameTest::previewViewportCenter);
		context.getInput().setCursorPos(center[0], center[1]);
		context.waitTicks(1);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(1);
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(1);
	}

	private static void movePreviewCursorToViewportCenter(ClientGameTestContext context) {
		double[] center = context.computeOnClient(SnowberryClientGameTest::previewViewportCenter);
		context.getInput().setCursorPos(center[0], center[1]);
		context.waitTicks(2);
	}

	private static void rightDragPreview(ClientGameTestContext context, double dx, double dy) {
		movePreviewCursorToViewportCenter(context);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(1);
		context.getInput().moveCursor(dx, dy);
		context.waitTicks(1);
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(1);
	}

	private static void rightClickPreviewViewportCenter(ClientGameTestContext context) {
		movePreviewCursorToViewportCenter(context);
		context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(1);
		context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(1);
	}

	private static void pressPreviewKey(ClientGameTestContext context, KeyEvent event) {
		context.runOnClient(client -> {
			Screen screen = client.gui.screen();
			if (!(screen instanceof BlockPreviewScreen)) {
				throw new AssertionError("Preview screen is not open");
			}
			screen.keyPressed(event);
		});
		context.waitTicks(1);
	}

	private static void choosePreviewBlock(ClientGameTestContext context, String query, String label) {
		context.getInput().typeChars(query);
		context.waitTicks(2);
		clickButtonWithText(context, label);
		context.waitForScreen(BlockPreviewScreen.class);
		context.waitTicks(1);
	}
}
