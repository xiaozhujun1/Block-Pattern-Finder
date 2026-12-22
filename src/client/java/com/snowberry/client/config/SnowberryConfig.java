package com.snowberry.client.config;

import java.util.ArrayList;
import java.util.List;

/**
 * On-disk configuration model. Keep field names stable: they are the JSON keys.
 */
public final class SnowberryConfig {
	public static final int CURRENT_SCHEMA_VERSION = 1;

	public int schemaVersion = CURRENT_SCHEMA_VERSION;
	public Settings settings = new Settings();
	public List<Preset> presets = new ArrayList<>();
	/** Most recently picked block ids, newest first. */
	public List<String> recentBlocks = new ArrayList<>();

	public static final class Settings {
		/** Master switch for scanning and highlighting. */
		public boolean enabled = true;
		/** Draw boxes on top of everything (through walls). */
		public boolean throughWalls = true;
		/** Show the compact match-count HUD in the top-left corner. */
		public boolean showHud = true;
		/** Time budget spent scanning chunks per client tick. */
		public double scanBudgetMs = 2.0;
		/** Upper bound of matches kept for a single preset. */
		public int maxMatchesPerPreset = 256;
		/** Matches farther than this from the camera are not drawn. */
		public double renderRange = 256.0;
		/** Line width used by the box gizmos. */
		public double lineWidth = 2.0;
		/** Color used for the 3D editor's placeable block-face/ground overlay (#RRGGBB or #AARRGGBB). */
		public String faceOverlayColor = "#55FF99";
	}

	public static final class Preset {
		/** Unique preset id, also used as the match group key. */
		public String id;
		public String name;
		public boolean enabled = true;
		/** Hex color, "#RRGGBB" or "#AARRGGBB". */
		public String color = "#FFD24A";
		/** Index into {@link #entries} that is treated as the anchor block. */
		public int anchorEntry = 0;
		public List<Entry> entries = new ArrayList<>();
	}

	public static final class Entry {
		/** Offset relative to the pattern's anchor block. */
		public int x;
		public int y;
		public int z;
		/** Block id, for example "minecraft:obsidian". */
		public String block;
	}
}
