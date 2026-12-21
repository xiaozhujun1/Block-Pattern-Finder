package com.snowberry.gametest;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import com.snowberry.client.SnowberryClient;
import com.snowberry.client.config.SnowberryConfig;
import com.snowberry.client.gui.BlockPickerScreen;
import com.snowberry.client.gui.PresetEditorScreen;
import com.snowberry.client.gui.PresetListScreen;
import com.snowberry.client.gui.ResultListScreen;
import com.snowberry.client.gui.SettingsScreen;
import com.snowberry.client.search.Match;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

public class SnowberryClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> {
			SnowberryConfig config = SnowberryClient.config;
			config.presets.clear();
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
			context.waitForScreen(PresetEditorScreen.class);
			context.takeScreenshot("snowberry_preset_editor");

			// Open the block picker, filter it, then return to the same working preset.
			context.clickScreenButton("snowberry.button.pick");
			context.waitForScreen(BlockPickerScreen.class);
			context.takeScreenshot("snowberry_block_picker");
			context.getInput().typeChars("gold_block");
			context.waitTicks(2);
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
}
