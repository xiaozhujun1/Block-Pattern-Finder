package com.snowberry.client.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Objects;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ConfigManager {
	private static final Logger LOGGER = LoggerFactory.getLogger("snowberry");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final String FILE_NAME = "snowberry.json";
	private static final double DEFAULT_SCAN_BUDGET_MS = 2.0;
	private static final int DEFAULT_MAX_MATCHES = 256;
	private static final double DEFAULT_RENDER_RANGE = 256.0;
	private static final double DEFAULT_LINE_WIDTH = 2.0;
	private static final String DEFAULT_FACE_OVERLAY_COLOR = "#55FF99";
	private static final int RECENT_BLOCK_LIMIT = 16;

	private ConfigManager() {
	}

	public static Path configPath() {
		return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
	}

	public static SnowberryConfig loadOrCreate() {
		Path path = configPath();
		if (!Files.exists(path)) {
			SnowberryConfig config = new SnowberryConfig();
			save(config);
			return config;
		}

		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			SnowberryConfig config = GSON.fromJson(reader, SnowberryConfig.class);
			if (config == null) {
				config = new SnowberryConfig();
			}
			sanitize(config);
			return config;
		} catch (Exception e) {
			LOGGER.error("Failed to read Snowberry config {}, using defaults", path, e);
			backupBrokenFile(path);
			SnowberryConfig config = new SnowberryConfig();
			save(config);
			return config;
		}
	}

	public static void save(SnowberryConfig config) {
		Path path = configPath();
		try {
			Path parent = path.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			Path temp = path.resolveSibling(path.getFileName() + ".tmp");
			Files.writeString(temp, GSON.toJson(config), StandardCharsets.UTF_8);
			try {
				Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			LOGGER.error("Failed to save Snowberry config to {}", path, e);
		}
	}

	public static int parseColor(String value, int fallback) {
		if (value == null) {
			return fallback;
		}
		String text = value.trim();
		if (text.startsWith("#")) {
			text = text.substring(1);
		}
		try {
			if (text.length() == 6) {
				return 0xFF000000 | Integer.parseInt(text, 16);
			}
			if (text.length() == 8) {
				return (int) Long.parseLong(text, 16);
			}
		} catch (NumberFormatException ignored) {
			// fall through
		}
		return fallback;
	}

	public static boolean isValidColor(final String value) {
		if (value == null) {
			return false;
		}
		String text = value.trim();
		if (text.startsWith("#")) {
			text = text.substring(1);
		}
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

	/**
	 * Converts the configured face overlay color to ARGB. Six-digit colors use
	 * the editor's default translucent alpha; eight-digit colors keep their alpha.
	 */
	public static int parseFaceOverlayColor(final String value) {
		if (!isValidColor(value)) {
			return 0x7F55FF99;
		}
		String text = value.trim();
		if (text.startsWith("#")) {
			text = text.substring(1);
		}
		int parsed = parseColor(value, 0x55FF99);
		if (text.length() == 8) {
			return parsed;
		}
		return 0x7F000000 | (parsed & 0xFFFFFF);
	}

	private static void sanitize(SnowberryConfig config) {
		config.schemaVersion = SnowberryConfig.CURRENT_SCHEMA_VERSION;
		if (config.settings == null) {
			config.settings = new SnowberryConfig.Settings();
		}
		SnowberryConfig.Settings settings = config.settings;
		settings.scanBudgetMs = clamp(settings.scanBudgetMs, 0.5, 20.0, DEFAULT_SCAN_BUDGET_MS);
		settings.maxMatchesPerPreset = clamp(settings.maxMatchesPerPreset, 1, 10000, DEFAULT_MAX_MATCHES);
		settings.renderRange = clamp(settings.renderRange, 16.0, 2048.0, DEFAULT_RENDER_RANGE);
		settings.lineWidth = clamp(settings.lineWidth, 1.0, 10.0, DEFAULT_LINE_WIDTH);
		settings.faceOverlayColor = isValidColor(settings.faceOverlayColor)
				? settings.faceOverlayColor.trim()
				: DEFAULT_FACE_OVERLAY_COLOR;

		if (config.presets == null) {
			config.presets = new java.util.ArrayList<>();
		}
		config.presets.removeIf(Objects::isNull);
		for (SnowberryConfig.Preset preset : config.presets) {
			if (preset.entries == null) {
				preset.entries = new java.util.ArrayList<>();
			}
			preset.entries.removeIf(Objects::isNull);
			if (preset.name == null) {
				preset.name = "";
			}
			if (preset.color == null || preset.color.isBlank()) {
				preset.color = "#FFD24A";
			}
		}

		if (config.recentBlocks == null) {
			config.recentBlocks = new ArrayList<>();
		}
		LinkedHashSet<String> uniqueRecents = new LinkedHashSet<>();
		for (String blockId : config.recentBlocks) {
			if (blockId != null && !blockId.isBlank() && uniqueRecents.size() < RECENT_BLOCK_LIMIT) {
				uniqueRecents.add(blockId);
			}
		}
		config.recentBlocks = new ArrayList<>(uniqueRecents);
	}

	private static double clamp(double value, double min, double max, double fallback) {
		if (Double.isNaN(value) || value < min || value > max) {
			return fallback;
		}
		return value;
	}

	private static int clamp(int value, int min, int max, int fallback) {
		if (value < min || value > max) {
			return fallback;
		}
		return value;
	}

	private static void backupBrokenFile(Path path) {
		try {
			Path backup = path.resolveSibling(path.getFileName() + ".broken-" + System.currentTimeMillis());
			Files.copy(path, backup, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			LOGGER.warn("Could not back up broken Snowberry config {}", path, e);
		}
	}
}
