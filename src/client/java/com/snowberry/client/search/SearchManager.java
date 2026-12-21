package com.snowberry.client.search;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.snowberry.client.SnowberryClient;
import com.snowberry.client.config.SnowberryConfig;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Scans client-loaded sections for configured block patterns.
 * All mutations happen on the client thread; the render thread only reads immutable snapshots.
 */
public final class SearchManager {
	private static final Logger LOGGER = LoggerFactory.getLogger("snowberry");
	/** Radius in chunks used to sample block frequencies for automatic anchor selection. */
	private static final int AUTO_ANCHOR_SAMPLE_RADIUS = 4;

	private final ArrayDeque<Long> queue = new ArrayDeque<>();
	private final Set<Long> queuedSections = new HashSet<>();
	private final List<Match> matches = new ArrayList<>();
	private final Map<String, Integer> matchCounts = new HashMap<>();
	private final Map<Block, List<CompiledPreset>> anchorIndex = new HashMap<>();
	private final Map<Block, List<BlockRule>> blockEntries = new HashMap<>();
	private final Set<String> truncatedPresets = new HashSet<>();
	private final Set<MatchKey> hiddenMatches = new HashSet<>();
	private List<CompiledPreset> baseEnabledPresets = List.of();
	private List<CompiledPreset> enabledPresets = List.of();
	private ClientLevel level;
	private boolean initialized;
	private boolean paused;
	private volatile RenderData renderData = new RenderData(false, true, true, 0.0, 2.0f, List.of(), Set.of(), false, Set.of(), List.of());

	public record RenderData(
			boolean enabled,
			boolean throughWalls,
			boolean showHud,
			double renderRange,
			float lineWidth,
			List<Match> matches,
			Set<String> truncatedPresets,
			boolean paused,
			Set<MatchKey> hiddenMatches,
			List<PresetInfo> presets) {
	}

	public record PresetInfo(String id, String name, int color) {
	}

	private record BlockRule(CompiledPreset preset, CompiledPreset.Rule rule) {
	}

	public RenderData renderData() {
		return renderData;
	}

	/**
	 * The block currently used as the scan anchor for a preset, or {@code null} if it is not active.
	 */
	public Block activeAnchorBlock(String presetId) {
		for (CompiledPreset preset : enabledPresets) {
			if (preset.id.equals(presetId)) {
				return preset.anchorBlock;
			}
		}
		return null;
	}

	public void reloadPresets() {
		List<CompiledPreset> compiled = PresetCompiler.compile(SnowberryClient.config);
		List<CompiledPreset> enabled = new ArrayList<>();
		for (CompiledPreset preset : compiled) {
			if (preset.enabled) {
				enabled.add(preset);
			}
		}
		baseEnabledPresets = List.copyOf(enabled);
		clearScanState();

		if (level != null && initialized) {
			Minecraft client = Minecraft.getInstance();
			if (client.level == level && client.player != null) {
				prepareActivePresets(client);
				enqueueAllLoadedSections(client);
			} else {
				initialized = false;
				enabledPresets = baseEnabledPresets;
				rebuildAnchorIndex();
			}
		} else {
			enabledPresets = baseEnabledPresets;
			rebuildAnchorIndex();
		}
		publish();
	}

	/**
	 * Refreshes the render snapshot without rescanning (color/line-width/render-range changes).
	 */
	public void onSettingsChanged() {
		publish();
	}

	/**
	 * Clears all current matches and pauses scanning until {@link #resumeScanning()} is called.
	 */
	public void clearResultsAndPause() {
		paused = true;
		initialized = false;
		clearScanState();
		publish();
	}

	/**
	 * Resumes scanning and schedules a fresh scan of all loaded sections.
	 */
	public void resumeScanning() {
		paused = false;
		initialized = false;
		clearScanState();
		publish();
	}

	/**
	 * Toggles whether a specific match is drawn/list-counted; the match itself stays in the store.
	 */
	public boolean toggleMatchVisibility(MatchKey key) {
		boolean hidden;
		if (!hiddenMatches.remove(key)) {
			hiddenMatches.add(key);
			hidden = true;
		} else {
			hidden = false;
		}
		publish();
		return hidden;
	}

	public void tick(Minecraft client) {
		SnowberryConfig.Settings settings = SnowberryClient.config.settings;
		if (!settings.enabled) {
			if (level != null || initialized || !matches.isEmpty() || renderData.enabled()) {
				level = null;
				initialized = false;
				paused = false;
				clearScanState();
				publish();
			}
			return;
		}

		if (client.level != level) {
			level = client.level;
			initialized = false;
			paused = false;
			clearScanState();
			publish();
		}
		if (level == null) {
			return;
		}
		if (paused) {
			return;
		}
		if (!initialized) {
			if (client.player == null) {
				return;
			}
			initialized = true;
			prepareActivePresets(client);
			enqueueAllLoadedSections(client);
		}
		processQueue(settings);
	}

	public void onChunkLoad(ClientLevel chunkLevel, LevelChunk chunk) {
		if (chunkLevel != level || !initialized || level == null || !SnowberryClient.config.settings.enabled) {
			return;
		}
		enqueueChunkSections(chunk);
		markAnchorSectionsReferencingChunk(chunk.getPos());
	}

	public void onChunkUnload(ClientLevel chunkLevel, LevelChunk chunk) {
		if (chunkLevel != level || !initialized || level == null || !SnowberryClient.config.settings.enabled) {
			return;
		}
		ChunkPos pos = chunk.getPos();
		if (removeMatchesAnchoredInChunk(pos)) {
			publish();
		}
		markAnchorSectionsReferencingChunk(pos);
	}

	public void onBlockChanged(ClientLevel changedLevel, BlockPos pos, Block oldBlock, Block newBlock) {
		if (changedLevel != level || level == null || !initialized || !SnowberryClient.config.settings.enabled) {
			return;
		}
		if (oldBlock == null || newBlock == null || oldBlock == newBlock) {
			return;
		}
		List<BlockRule> oldRules = blockEntries.get(oldBlock);
		if (oldRules != null) {
			for (BlockRule blockRule : oldRules) {
				enqueueAnchorSectionFor(blockRule, pos);
			}
		}
		List<BlockRule> newRules = blockEntries.get(newBlock);
		if (newRules != null) {
			for (BlockRule blockRule : newRules) {
				enqueueAnchorSectionFor(blockRule, pos);
			}
		}
	}

	private void enqueueAnchorSectionFor(BlockRule blockRule, BlockPos pos) {
		CompiledPreset preset = blockRule.preset();
		CompiledPreset.Rule rule = blockRule.rule();
		int anchorX = pos.getX() + (preset.anchorX - rule.x());
		int anchorY = pos.getY() + (preset.anchorY - rule.y());
		int anchorZ = pos.getZ() + (preset.anchorZ - rule.z());
		enqueueSection(anchorX >> 4, anchorY >> 4, anchorZ >> 4);
	}

	private void processQueue(SnowberryConfig.Settings settings) {
		if (anchorIndex.isEmpty()) {
			return;
		}
		long budgetNanos = (long) (settings.scanBudgetMs * 1_000_000L);
		long start = System.nanoTime();
		boolean changed = false;
		while (!queue.isEmpty()) {
			long key = queue.pollFirst();
			queuedSections.remove(key);
			int sx = SectionPos.x(key);
			int sy = SectionPos.y(key);
			int sz = SectionPos.z(key);
			changed |= scanSection(sx, sy, sz);
			if (System.nanoTime() - start >= budgetNanos) {
				break;
			}
		}
		if (changed) {
			publish();
		}
	}

	private boolean scanSection(int sx, int sy, int sz) {
		boolean changed = removeMatchesAnchoredInSection(sx, sy, sz);
		LevelChunk chunk = level.getChunkSource().getChunk(sx, sz, ChunkStatus.FULL, false);
		if (chunk == null) {
			return changed;
		}
		int sectionIndex = sy - chunk.getMinSectionY();
		LevelChunkSection[] sections = chunk.getSections();
		if (sectionIndex < 0 || sectionIndex >= sections.length) {
			return changed;
		}
		LevelChunkSection section = sections[sectionIndex];
		if (section == null || section.hasOnlyAir()) {
			return changed;
		}
		if (!section.maybeHas(state -> anchorIndex.containsKey(state.getBlock()))) {
			return changed;
		}

		int baseX = sx << 4;
		int baseY = sy << 4;
		int baseZ = sz << 4;
		List<Match> found = new ArrayList<>();
		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					BlockState state = section.getBlockState(x, y, z);
					List<CompiledPreset> candidates = anchorIndex.get(state.getBlock());
					if (candidates == null) {
						continue;
					}
					BlockPos anchor = new BlockPos(baseX + x, baseY + y, baseZ + z);
					for (CompiledPreset preset : candidates) {
						Match match = tryMatch(preset, anchor);
						if (match != null) {
							found.add(match);
						}
					}
				}
			}
		}
		changed |= addMatches(found);
		return changed;
	}

	private Match tryMatch(CompiledPreset preset, BlockPos anchor) {
		if (preset.entries.size() == 1) {
			return new Match(preset, anchor, new AABB(anchor.getX(), anchor.getY(), anchor.getZ(),
					anchor.getX() + 1.0, anchor.getY() + 1.0, anchor.getZ() + 1.0));
		}
		int originX = anchor.getX() - preset.anchorX;
		int originY = anchor.getY() - preset.anchorY;
		int originZ = anchor.getZ() - preset.anchorZ;
		int minBlockX = originX + preset.minX;
		int minBlockY = originY + preset.minY;
		int minBlockZ = originZ + preset.minZ;
		int maxBlockX = originX + preset.maxX;
		int maxBlockY = originY + preset.maxY;
		int maxBlockZ = originZ + preset.maxZ;

		if (minBlockY < level.getMinY() || maxBlockY > level.getMaxY()) {
			return null;
		}

		for (int cx = minBlockX >> 4; cx <= maxBlockX >> 4; cx++) {
			for (int cz = minBlockZ >> 4; cz <= maxBlockZ >> 4; cz++) {
				if (level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false) == null) {
					return null;
				}
			}
		}

		for (int i = 0; i < preset.entries.size(); i++) {
			if (i == preset.anchorIndex) {
				continue;
			}
			CompiledPreset.Rule rule = preset.entries.get(i);
			BlockPos pos = new BlockPos(originX + rule.x(), originY + rule.y(), originZ + rule.z());
			if (!rule.matches(level.getBlockState(pos))) {
				return null;
			}
		}

		AABB box = new AABB(minBlockX, minBlockY, minBlockZ, maxBlockX + 1.0, maxBlockY + 1.0, maxBlockZ + 1.0);
		return new Match(preset, anchor, box);
	}

	private boolean addMatches(List<Match> found) {
		if (found.isEmpty()) {
			return false;
		}
		int cap = SnowberryClient.config.settings.maxMatchesPerPreset;
		boolean changed = false;
		for (Match match : found) {
			String presetId = match.preset().id;
			int count = matchCounts.getOrDefault(presetId, 0);
			if (count >= cap) {
				if (truncatedPresets.add(presetId)) {
					LOGGER.warn("Preset '{}' reached maxMatchesPerPreset ({}); additional matches are dropped until the next full rescan",
							presetId, cap);
					changed = true;
				}
				continue;
			}
			matches.add(match);
			matchCounts.put(presetId, count + 1);
			changed = true;
		}
		return changed;
	}

	private boolean removeMatchesAnchoredInSection(int sx, int sy, int sz) {
		boolean removed = matches.removeIf(match ->
				(match.anchor().getX() >> 4) == sx
						&& (match.anchor().getY() >> 4) == sy
						&& (match.anchor().getZ() >> 4) == sz);
		if (removed) {
			rebuildMatchCounts();
		}
		return removed;
	}

	private boolean removeMatchesAnchoredInChunk(ChunkPos pos) {
		boolean removed = matches.removeIf(match ->
				(match.anchor().getX() >> 4) == pos.x()
						&& (match.anchor().getZ() >> 4) == pos.z());
		if (removed) {
			rebuildMatchCounts();
		}
		return removed;
	}

	private void rebuildMatchCounts() {
		matchCounts.clear();
		for (Match match : matches) {
			matchCounts.merge(match.preset().id, 1, Integer::sum);
		}
	}

	private void enqueueAllLoadedSections(Minecraft client) {
		if (level == null || client.level != level || client.player == null || anchorIndex.isEmpty()) {
			return;
		}
		int radius = client.options.getEffectiveRenderDistance();
		int playerChunkX = client.player.blockPosition().getX() >> 4;
		int playerChunkZ = client.player.blockPosition().getZ() >> 4;
		for (int cx = playerChunkX - radius; cx <= playerChunkX + radius; cx++) {
			for (int cz = playerChunkZ - radius; cz <= playerChunkZ + radius; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
				if (chunk != null) {
					enqueueChunkSections(chunk);
				}
			}
		}
	}

	private void enqueueChunkSections(LevelChunk chunk) {
		if (anchorIndex.isEmpty()) {
			return;
		}
		ChunkPos pos = chunk.getPos();
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section == null || section.hasOnlyAir()) {
				continue;
			}
			if (!section.maybeHas(state -> anchorIndex.containsKey(state.getBlock()))) {
				continue;
			}
			enqueueSection(pos.x(), chunk.getSectionYFromSectionIndex(i), pos.z());
		}
	}

	/**
	 * Enqueues anchor sections whose pattern can touch any block of the given chunk.
	 * Used when a chunk loads or unloads to revalidate the anchors around it.
	 */
	private void markAnchorSectionsReferencingChunk(ChunkPos pos) {
		for (CompiledPreset preset : enabledPresets) {
			for (CompiledPreset.Rule rule : preset.entries) {
				int dx = preset.anchorX - rule.x();
				int dy = preset.anchorY - rule.y();
				int dz = preset.anchorZ - rule.z();
				int minAnchorX = pos.getMinBlockX() + dx;
				int maxAnchorX = pos.getMaxBlockX() + dx;
				int minAnchorZ = pos.getMinBlockZ() + dz;
				int maxAnchorZ = pos.getMaxBlockZ() + dz;
				int minAnchorY = level.getMinY() + dy;
				int maxAnchorY = level.getMaxY() + dy;
				int minSectionY = Math.max(level.getMinSectionY(), minAnchorY >> 4);
				int maxSectionY = Math.min(level.getMaxSectionY(), maxAnchorY >> 4);
				for (int sx = minAnchorX >> 4; sx <= maxAnchorX >> 4; sx++) {
					for (int sz = minAnchorZ >> 4; sz <= maxAnchorZ >> 4; sz++) {
						enqueueAnchorSectionsInColumn(sx, sz, minSectionY, maxSectionY);
					}
				}
			}
		}
	}

	private void enqueueAnchorSectionsInColumn(int sx, int sz, int minSectionY, int maxSectionY) {
		LevelChunk chunk = level.getChunkSource().getChunk(sx, sz, ChunkStatus.FULL, false);
		if (chunk == null || anchorIndex.isEmpty()) {
			return;
		}
		LevelChunkSection[] sections = chunk.getSections();
		int chunkMinSectionY = chunk.getMinSectionY();
		for (int sy = minSectionY; sy <= maxSectionY; sy++) {
			int index = sy - chunkMinSectionY;
			if (index < 0 || index >= sections.length) {
				continue;
			}
			LevelChunkSection section = sections[index];
			if (section == null || section.hasOnlyAir()) {
				continue;
			}
			boolean hasAnchor = section.maybeHas(state -> anchorIndex.containsKey(state.getBlock()));
			if (hasAnchor) {
				enqueueSection(sx, sy, sz);
			}
		}
	}

	private void enqueueSection(int sx, int sy, int sz) {
		if (level == null || sy < level.getMinSectionY() || sy > level.getMaxSectionY()) {
			return;
		}
		long key = SectionPos.asLong(sx, sy, sz);
		if (queuedSections.add(key)) {
			queue.addLast(key);
		}
	}

	private void prepareActivePresets(Minecraft client) {
		enabledPresets = selectAnchors(client);
		rebuildAnchorIndex();
	}

	private List<CompiledPreset> selectAnchors(Minecraft client) {
		if (baseEnabledPresets.isEmpty()) {
			return List.of();
		}
		Set<Block> relevantBlocks = new HashSet<>();
		for (CompiledPreset preset : baseEnabledPresets) {
			for (CompiledPreset.Rule rule : preset.entries) {
				if (!rule.block().defaultBlockState().isAir()) {
					relevantBlocks.add(rule.block());
				}
			}
		}
		if (relevantBlocks.isEmpty()) {
			return baseEnabledPresets;
		}

		Reference2IntOpenHashMap<Block> counts = new Reference2IntOpenHashMap<>();
		counts.defaultReturnValue(0);
		if (level != null && client.player != null) {
			int radius = Math.min(client.options.getEffectiveRenderDistance(), AUTO_ANCHOR_SAMPLE_RADIUS);
			int playerChunkX = client.player.blockPosition().getX() >> 4;
			int playerChunkZ = client.player.blockPosition().getZ() >> 4;
			for (int cx = playerChunkX - radius; cx <= playerChunkX + radius; cx++) {
				for (int cz = playerChunkZ - radius; cz <= playerChunkZ + radius; cz++) {
					LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
					if (chunk == null) {
						continue;
					}
					for (LevelChunkSection section : chunk.getSections()) {
						if (section == null || section.hasOnlyAir()) {
							continue;
						}
						if (!section.maybeHas(state -> relevantBlocks.contains(state.getBlock()))) {
							continue;
						}
						section.getStates().count((state, count) -> {
							Block block = state.getBlock();
							if (relevantBlocks.contains(block)) {
								counts.addTo(block, count);
							}
						});
					}
				}
			}
		}

		List<CompiledPreset> active = new ArrayList<>(baseEnabledPresets.size());
		for (CompiledPreset preset : baseEnabledPresets) {
			int bestIndex = -1;
			int bestCount = Integer.MAX_VALUE;
			for (int i = 0; i < preset.entries.size(); i++) {
				CompiledPreset.Rule rule = preset.entries.get(i);
				if (rule.block().defaultBlockState().isAir()) {
					continue;
				}
				int count = counts.getInt(rule.block());
				if (bestIndex < 0 || count < bestCount || (count == bestCount && preferAnchor(preset, i, bestIndex))) {
					bestIndex = i;
					bestCount = count;
				}
			}
			if (bestIndex < 0 || bestIndex == preset.anchorIndex) {
				active.add(preset);
			} else {
				active.add(CompiledPreset.create(preset.id, preset.name, preset.enabled, preset.color, bestIndex, preset.entries));
			}
		}
		return List.copyOf(active);
	}

	private static boolean preferAnchor(CompiledPreset preset, int candidateIndex, int currentIndex) {
		if (candidateIndex == preset.anchorIndex) {
			return currentIndex != preset.anchorIndex;
		}
		if (currentIndex == preset.anchorIndex) {
			return false;
		}
		return candidateIndex < currentIndex;
	}

	private void rebuildAnchorIndex() {
		anchorIndex.clear();
		blockEntries.clear();
		for (CompiledPreset preset : enabledPresets) {
			anchorIndex.computeIfAbsent(preset.anchorBlock, block -> new ArrayList<>()).add(preset);
			for (CompiledPreset.Rule rule : preset.entries) {
				blockEntries.computeIfAbsent(rule.block(), block -> new ArrayList<>()).add(new BlockRule(preset, rule));
			}
		}
	}

	private void clearScanState() {
		queue.clear();
		queuedSections.clear();
		matches.clear();
		matchCounts.clear();
		truncatedPresets.clear();
		hiddenMatches.clear();
	}

	private void publish() {
		SnowberryConfig.Settings settings = SnowberryClient.config.settings;
		boolean enabled = settings.enabled;
		List<Match> matchSnapshot = enabled ? List.copyOf(matches) : List.of();
		Set<String> truncatedSnapshot = enabled ? Set.copyOf(truncatedPresets) : Set.of();
		Set<MatchKey> hiddenSnapshot = enabled ? Set.copyOf(hiddenMatches) : Set.of();
		List<PresetInfo> presetSnapshot = new ArrayList<>(baseEnabledPresets.size());
		for (CompiledPreset preset : baseEnabledPresets) {
			presetSnapshot.add(new PresetInfo(preset.id, preset.name, preset.color));
		}
		renderData = new RenderData(enabled, settings.throughWalls, settings.showHud, settings.renderRange, (float) settings.lineWidth,
				matchSnapshot, truncatedSnapshot, enabled && paused, hiddenSnapshot, List.copyOf(presetSnapshot));
	}
}
