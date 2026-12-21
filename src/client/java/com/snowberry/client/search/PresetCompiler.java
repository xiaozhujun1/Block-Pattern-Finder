package com.snowberry.client.search;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.snowberry.client.config.ConfigManager;
import com.snowberry.client.config.SnowberryConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PresetCompiler {
	private static final Logger LOGGER = LoggerFactory.getLogger("snowberry");

	private PresetCompiler() {
	}

	public static List<CompiledPreset> compile(SnowberryConfig config) {
		List<CompiledPreset> compiled = new ArrayList<>();
		Set<String> usedIds = new HashSet<>();

		if (config.presets == null) {
			return compiled;
		}

		for (SnowberryConfig.Preset raw : config.presets) {
			if (raw == null) {
				continue;
			}
			if (raw.id == null || raw.id.isBlank()) {
				LOGGER.warn("Skipping preset without an id");
				continue;
			}
			if (!usedIds.add(raw.id)) {
				LOGGER.warn("Skipping preset with duplicate id '{}'", raw.id);
				continue;
			}
			if (raw.entries == null || raw.entries.isEmpty()) {
				LOGGER.warn("Skipping preset '{}': it has no entries", raw.id);
				continue;
			}

			List<CompiledPreset.Rule> rules = new ArrayList<>();
			boolean valid = true;
			for (SnowberryConfig.Entry entry : raw.entries) {
				if (entry == null || entry.block == null || entry.block.isBlank()) {
					LOGGER.warn("Skipping preset '{}': an entry has no block id", raw.id);
					valid = false;
					break;
				}
				Identifier blockId = Identifier.tryParse(entry.block);
				if (blockId == null || !BuiltInRegistries.BLOCK.containsKey(blockId)) {
					LOGGER.warn("Skipping preset '{}': unknown block '{}'", raw.id, entry.block);
					valid = false;
					break;
				}
				Block block = BuiltInRegistries.BLOCK.getValue(blockId);
				rules.add(new CompiledPreset.Rule(entry.x, entry.y, entry.z, block, blockId.toString()));
			}
			if (!valid) {
				continue;
			}

			boolean hasSolidBlock = rules.stream().anyMatch(rule -> !rule.block().defaultBlockState().isAir());
			if (!hasSolidBlock) {
				LOGGER.warn("Skipping preset '{}': at least one entry must be a non-air block", raw.id);
				continue;
			}

			int color = ConfigManager.parseColor(raw.color, CompiledPreset.DEFAULT_COLOR);
			String name = raw.name != null && !raw.name.isBlank() ? raw.name : raw.id;
			compiled.add(CompiledPreset.create(raw.id, name, raw.enabled, color, raw.anchorEntry, rules));
		}

		return compiled;
	}
}
