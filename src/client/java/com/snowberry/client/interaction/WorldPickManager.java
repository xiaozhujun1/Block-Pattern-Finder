package com.snowberry.client.interaction;

import java.util.ArrayList;
import java.util.List;

import com.snowberry.client.SnowberryClient;
import com.snowberry.client.config.ConfigManager;
import com.snowberry.client.config.SnowberryConfig;
import com.snowberry.client.gui.PresetEditorScreen;
import com.snowberry.client.gui.PresetEditSession;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Handles temporary in-world interaction modes that need the crosshair (no screen open).
 */
public final class WorldPickManager {
	public static final int MAX_REGION_VOLUME = 32768;
	public static final int MAX_REGION_ENTRIES = 2048;

	private final KeyMapping confirmKey;
	private Mode mode;
	private int presetIndex;
	private SnowberryConfig.Preset working;
	private int editorPage;
	private int entryIndex;
	private PresetEditSession session;
	private BlockPos firstCorner;
	private Component notice;
	private int noticeTicks;

	private enum Mode {
		BLOCK,
		REGION
	}

	public WorldPickManager(KeyMapping confirmKey) {
		this.confirmKey = confirmKey;
	}

	public boolean isActive() {
		return mode != null;
	}

	public void startBlockPick(int presetIndex, SnowberryConfig.Preset working, int editorPage, int entryIndex) {
		start(Mode.BLOCK, presetIndex, working, editorPage, entryIndex, null);
	}

	public void startRegionPick(int presetIndex, SnowberryConfig.Preset working, int editorPage) {
		start(Mode.REGION, presetIndex, working, editorPage, -1, null);
	}

	public void startBlockPick(PresetEditSession session, int editorPage, int entryIndex) {
		start(Mode.BLOCK, session.presetIndex(), session.working(), editorPage, entryIndex, session);
	}

	public void startRegionPick(PresetEditSession session, int editorPage) {
		start(Mode.REGION, session.presetIndex(), session.working(), editorPage, -1, session);
	}

	private void start(
			Mode mode,
			int presetIndex,
			SnowberryConfig.Preset working,
			int editorPage,
			int entryIndex,
			PresetEditSession session) {
		this.mode = mode;
		this.presetIndex = presetIndex;
		this.working = working;
		this.editorPage = editorPage;
		this.entryIndex = entryIndex;
		this.session = session;
		this.firstCorner = null;
		this.notice = null;
		this.noticeTicks = 0;
	}

	public void tick(Minecraft client) {
		if (mode == null) {
			return;
		}
		if (client.level == null || client.player == null) {
			clear();
			return;
		}
		if (client.gui.screen() != null) {
			returnToEditor(client, null);
			return;
		}

		while (mode != null && confirmKey.consumeClick()) {
			if (mode == Mode.BLOCK) {
				confirmBlock(client);
			} else {
				confirmRegionCorner(client);
			}
		}
		if (mode != null) {
			showHint(client);
		}
	}

	private void confirmBlock(Minecraft client) {
		BlockPos target = targetedBlock(client);
		if (target == null) {
			showNoTarget();
			return;
		}
		if (entryIndex >= 0 && entryIndex < working.entries.size()) {
			Identifier blockId = BuiltInRegistries.BLOCK.getKey(client.level.getBlockState(target).getBlock());
			working.entries.get(entryIndex).block = blockId.toString();
			SnowberryClient.rememberRecentBlock(blockId.toString());
			ConfigManager.save(SnowberryClient.config);
		}
		returnToEditor(client, null);
	}

	private void confirmRegionCorner(Minecraft client) {
		BlockPos target = targetedBlock(client);
		if (target == null) {
			showNoTarget();
			return;
		}
		if (firstCorner == null) {
			firstCorner = target.immutable();
			return;
		}
		captureRegion(client, firstCorner, target);
	}

	private void captureRegion(Minecraft client, BlockPos a, BlockPos b) {
		int minX = Math.min(a.getX(), b.getX());
		int minY = Math.min(a.getY(), b.getY());
		int minZ = Math.min(a.getZ(), b.getZ());
		int maxX = Math.max(a.getX(), b.getX());
		int maxY = Math.max(a.getY(), b.getY());
		int maxZ = Math.max(a.getZ(), b.getZ());

		long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
		if (volume > MAX_REGION_VOLUME) {
			returnToEditor(client, Component.translatable("snowberry.error.region_too_large", volume, MAX_REGION_VOLUME));
			return;
		}
		for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
			for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
				if (client.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false) == null) {
					returnToEditor(client, Component.translatable("snowberry.error.region_unloaded"));
					return;
				}
			}
		}

		List<SnowberryConfig.Entry> entries = new ArrayList<>();
		for (int y = minY; y <= maxY; y++) {
			for (int z = minZ; z <= maxZ; z++) {
				for (int x = minX; x <= maxX; x++) {
					BlockState state = client.level.getBlockState(new BlockPos(x, y, z));
					if (state.isAir()) {
						continue;
					}
					if (entries.size() >= MAX_REGION_ENTRIES) {
						returnToEditor(client, Component.translatable("snowberry.error.region_too_many", MAX_REGION_ENTRIES));
						return;
					}
					SnowberryConfig.Entry entry = new SnowberryConfig.Entry();
					entry.x = x - minX;
					entry.y = y - minY;
					entry.z = z - minZ;
					entry.block = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
					entries.add(entry);
				}
			}
		}
		if (entries.isEmpty()) {
			returnToEditor(client, Component.translatable("snowberry.error.region_empty"));
			return;
		}
		working.entries = entries;
		working.anchorEntry = 0;
		returnToEditor(client, null);
	}

	private void showHint(Minecraft client) {
		Component message;
		if (noticeTicks > 0 && notice != null) {
			message = notice;
			noticeTicks--;
		} else {
			Component key = confirmKey.getTranslatedKeyMessage();
			if (mode == Mode.BLOCK) {
				message = Component.translatable("snowberry.worldpick.block_hint", key);
			} else if (firstCorner == null) {
				message = Component.translatable("snowberry.worldpick.region_first_hint", key);
			} else {
				message = Component.translatable("snowberry.worldpick.region_second_hint",
						firstCorner.getX(), firstCorner.getY(), firstCorner.getZ(), key);
			}
		}
		client.player.sendOverlayMessage(message);
	}

	private void showNoTarget() {
		notice = Component.translatable("snowberry.worldpick.no_target");
		noticeTicks = 20;
	}

	private void returnToEditor(Minecraft client, Component error) {
		int presetIndex = this.presetIndex;
		SnowberryConfig.Preset working = this.working;
		int editorPage = this.editorPage;
		PresetEditSession session = this.session;
		clear();
		if (client.player != null) {
			client.player.sendOverlayMessage(Component.empty());
		}
		if (session != null) {
			client.gui.setScreen(new PresetEditorScreen(session, editorPage, error));
		} else {
			client.gui.setScreen(new PresetEditorScreen(presetIndex, working, editorPage, error));
		}
	}

	private void clear() {
		mode = null;
		working = null;
		session = null;
		firstCorner = null;
		notice = null;
		noticeTicks = 0;
	}

	private static BlockPos targetedBlock(Minecraft client) {
		HitResult hitResult = client.hitResult;
		if (hitResult instanceof BlockHitResult blockHit && hitResult.getType() == HitResult.Type.BLOCK) {
			return blockHit.getBlockPos();
		}
		return null;
	}
}
