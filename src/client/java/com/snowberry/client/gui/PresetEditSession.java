package com.snowberry.client.gui;

import java.util.ArrayList;
import java.util.List;

import com.snowberry.client.SnowberryClient;
import com.snowberry.client.config.ConfigManager;
import com.snowberry.client.config.SnowberryConfig;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Shared editing state for the 3D editor and the classic editor screen.
 * The session owns the editable working copy and the last saved snapshot used
 * for unsaved-change detection.
 */
public final class PresetEditSession {
	private int presetIndex;
	private final SnowberryConfig.Preset working;
	private SnowberryConfig.Preset baseline;

	private PresetEditSession(
			final int presetIndex,
			final SnowberryConfig.Preset working,
			final SnowberryConfig.Preset baseline) {
		this.presetIndex = presetIndex;
		this.working = working;
		if (this.working.entries == null) {
			this.working.entries = new ArrayList<>();
		}
		this.baseline = baseline;
	}

	public static PresetEditSession openByIndex(final int presetIndex) {
		if (presetIndex >= 0 && presetIndex < SnowberryClient.config.presets.size()) {
			return openExisting(presetIndex);
		}
		return createNew();
	}

	public static PresetEditSession openExisting(final int presetIndex) {
		SnowberryConfig.Preset original = SnowberryClient.config.presets.get(presetIndex);
		return new PresetEditSession(presetIndex, copy(original), copy(original));
	}

	public static PresetEditSession createNew() {
		SnowberryConfig.Preset working = newPreset();
		return new PresetEditSession(-1, working, copy(working));
	}

	/**
	 * Adopts an already-created working copy for legacy screen constructors.
	 * For existing presets the current config entry is the saved baseline.
	 */
	public static PresetEditSession adopt(final int presetIndex, final SnowberryConfig.Preset working) {
		SnowberryConfig.Preset baseline = presetIndex >= 0
				&& presetIndex < SnowberryClient.config.presets.size()
				? copy(SnowberryClient.config.presets.get(presetIndex))
				: copy(working);
		return new PresetEditSession(presetIndex, working, baseline);
	}

	public int presetIndex() {
		return presetIndex;
	}

	public SnowberryConfig.Preset working() {
		return working;
	}

	public boolean isNew() {
		return presetIndex < 0;
	}

	public boolean hasUnsavedChanges() {
		return !presetsEqual(working, baseline);
	}

	/**
	 * Validates and persists the working copy. Returns the validation error, or
	 * {@code null} on success.
	 */
	public @Nullable Component saveChanges() {
		if (working.id == null || working.id.isBlank()) {
			return Component.translatable("snowberry.error.invalid_id");
		}
		for (int i = 0; i < SnowberryClient.config.presets.size(); i++) {
			if (i != presetIndex && working.id.equals(SnowberryClient.config.presets.get(i).id)) {
				return Component.translatable("snowberry.error.duplicate_id", working.id);
			}
		}
		if (working.entries == null || working.entries.isEmpty()) {
			return Component.translatable("snowberry.error.empty_entries");
		}
		if (working.anchorEntry < 0 || working.anchorEntry >= working.entries.size()) {
			return Component.translatable("snowberry.error.invalid_anchor");
		}
		if (!isValidColor(working.color)) {
			return Component.translatable("snowberry.error.invalid_color");
		}
		boolean hasSolidBlock = false;
		for (SnowberryConfig.Entry entry : working.entries) {
			if (entry == null) {
				continue;
			}
			Identifier blockId = Identifier.tryParse(entry.block == null ? "" : entry.block);
			if (blockId == null || !BuiltInRegistries.BLOCK.containsKey(blockId)) {
				return Component.translatable("snowberry.error.invalid_block", String.valueOf(entry.block));
			}
			if (!BuiltInRegistries.BLOCK.getValue(blockId).defaultBlockState().isAir()) {
				hasSolidBlock = true;
			}
		}
		if (!hasSolidBlock) {
			return Component.translatable("snowberry.error.no_solid_block");
		}

		String previousId = presetIndex >= 0 && presetIndex < SnowberryClient.config.presets.size()
				? SnowberryClient.config.presets.get(presetIndex).id
				: working.id;
		SnowberryConfig.Preset saved = copy(working);
		if (presetIndex >= 0 && presetIndex < SnowberryClient.config.presets.size()) {
			SnowberryClient.config.presets.set(presetIndex, saved);
		} else {
			SnowberryClient.config.presets.add(saved);
			presetIndex = SnowberryClient.config.presets.size() - 1;
		}
		if (previousId != null && !previousId.equals(saved.id)
				&& SnowberryClient.config.previewViews != null) {
			SnowberryConfig.PreviewView view = SnowberryClient.config.previewViews.remove(previousId);
			if (view != null) {
				SnowberryClient.config.previewViews.put(saved.id, view);
			}
		}
		ConfigManager.save(SnowberryClient.config);
		SnowberryClient.applyConfig();
		baseline = copy(saved);
		return null;
	}

	private static boolean isValidColor(final String value) {
		if (value == null) {
			return false;
		}
		String text = value.startsWith("#") ? value.substring(1) : value;
		if (text.length() != 6 && text.length() != 8) {
			return false;
		}
		try {
			Long.parseLong(text, 16);
			return true;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	private static boolean presetsEqual(final SnowberryConfig.Preset first, final SnowberryConfig.Preset second) {
		if (!equalsNullable(first.id, second.id)
				|| !equalsNullable(first.name, second.name)
				|| first.enabled != second.enabled
				|| !equalsNullable(first.color, second.color)
				|| first.anchorEntry != second.anchorEntry) {
			return false;
		}
		List<SnowberryConfig.Entry> firstEntries = first.entries == null ? List.of() : first.entries;
		List<SnowberryConfig.Entry> secondEntries = second.entries == null ? List.of() : second.entries;
		if (firstEntries.size() != secondEntries.size()) {
			return false;
		}
		for (int i = 0; i < firstEntries.size(); i++) {
			SnowberryConfig.Entry a = firstEntries.get(i);
			SnowberryConfig.Entry b = secondEntries.get(i);
			if (a == null || b == null) {
				if (a != b) {
					return false;
				}
				continue;
			}
			if (a.x != b.x || a.y != b.y || a.z != b.z || !equalsNullable(a.block, b.block)) {
				return false;
			}
		}
		return true;
	}

	private static boolean equalsNullable(final @Nullable Object first, final @Nullable Object second) {
		return first == null ? second == null : first.equals(second);
	}

	public static SnowberryConfig.Preset copy(final SnowberryConfig.Preset source) {
		SnowberryConfig.Preset preset = new SnowberryConfig.Preset();
		preset.id = source.id;
		preset.name = source.name;
		preset.enabled = source.enabled;
		preset.color = source.color;
		preset.anchorEntry = source.anchorEntry;
		preset.entries = new ArrayList<>();
		if (source.entries != null) {
			for (SnowberryConfig.Entry sourceEntry : source.entries) {
				if (sourceEntry == null) {
					continue;
				}
				SnowberryConfig.Entry entry = new SnowberryConfig.Entry();
				entry.x = sourceEntry.x;
				entry.y = sourceEntry.y;
				entry.z = sourceEntry.z;
				entry.block = sourceEntry.block;
				preset.entries.add(entry);
			}
		}
		return preset;
	}

	private static SnowberryConfig.Preset newPreset() {
		SnowberryConfig.Preset preset = new SnowberryConfig.Preset();
		int suffix = 1;
		while (idExists("preset_" + suffix)) {
			suffix++;
		}
		preset.id = "preset_" + suffix;
		preset.name = "New preset";
		preset.color = "#FFD24A";
		preset.anchorEntry = 0;
		preset.entries = new ArrayList<>();
		SnowberryConfig.Entry entry = new SnowberryConfig.Entry();
		entry.x = 0;
		entry.y = 0;
		entry.z = 0;
		entry.block = "minecraft:stone";
		preset.entries.add(entry);
		return preset;
	}

	private static boolean idExists(final String id) {
		for (SnowberryConfig.Preset preset : SnowberryClient.config.presets) {
			if (id.equals(preset.id)) {
				return true;
			}
		}
		return false;
	}
}
