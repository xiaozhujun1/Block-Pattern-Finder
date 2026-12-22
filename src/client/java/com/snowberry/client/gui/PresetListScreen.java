package com.snowberry.client.gui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.snowberry.client.SnowberryClient;
import com.snowberry.client.config.ConfigManager;
import com.snowberry.client.config.SnowberryConfig;
import com.snowberry.client.search.Match;
import com.snowberry.client.search.SearchManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class PresetListScreen extends Screen {
	private static final int ROW_HEIGHT = 30;
	private static final int ROWS_START_Y = 58;
	private static final int SEARCH_Y = 22;
	private static final int SMALL_BUTTON_WIDTH = 50;
	private static final int BUTTON_GAP = 4;

	private final List<Row> rows = new ArrayList<>();
	private String searchQuery;
	private boolean searchDirty;
	private EditBox searchBox;
	private int page;
	private int rowsPerPage;
	private int pages = 1;
	private int contentLeft;

	private record Row(int configIndex, SnowberryConfig.Preset preset, int rowY) {
	}

	public PresetListScreen() {
		this(0, "");
	}

	public PresetListScreen(int page) {
		this(page, "");
	}

	public PresetListScreen(int page, String searchQuery) {
		super(Component.translatable("snowberry.screen.presets.title"));
		this.page = page;
		this.searchQuery = searchQuery == null ? "" : searchQuery;
	}

	@Override
	protected void init() {
		rows.clear();
		List<SnowberryConfig.Preset> presets = SnowberryClient.config.presets;
		int centerX = width / 2;
		int contentWidth = Math.min(360, Math.max(240, width - 24));
		contentLeft = (width - contentWidth) / 2;
		int labelWidth = Math.max(60, contentWidth - SMALL_BUTTON_WIDTH * 3 - BUTTON_GAP * 3);
		rowsPerPage = Math.max(1, (height - ROWS_START_Y - 60) / ROW_HEIGHT);

		List<Integer> filtered = new ArrayList<>();
		for (int i = 0; i < presets.size(); i++) {
			if (matchesQuery(presets.get(i), searchQuery)) {
				filtered.add(i);
			}
		}
		pages = Math.max(1, (filtered.size() + rowsPerPage - 1) / rowsPerPage);
		page = Math.max(0, Math.min(page, pages - 1));

		searchBox = new EditBox(font, contentLeft, SEARCH_Y, contentWidth, 18, Component.empty());
		searchBox.setMaxLength(80);
		searchBox.setValue(searchQuery);
		searchBox.setHint(Component.translatable("snowberry.screen.search_hint"));
		searchBox.setResponder(value -> {
			if (!value.equals(this.searchQuery)) {
				this.searchQuery = value;
				this.searchDirty = true;
			}
		});
		addRenderableWidget(searchBox);

		for (int i = 0; i < rowsPerPage; i++) {
			int filteredIndex = page * rowsPerPage + i;
			if (filteredIndex >= filtered.size()) {
				break;
			}
			int configIndex = filtered.get(filteredIndex);
			SnowberryConfig.Preset preset = presets.get(configIndex);
			String name = displayName(preset);
			int rowY = ROWS_START_Y + i * ROW_HEIGHT;
			int finalConfigIndex = configIndex;
			rows.add(new Row(configIndex, preset, rowY));

			addRenderableWidget(Button.builder(
					Component.translatable(preset.enabled ? "snowberry.preset.on" : "snowberry.preset.off",
							Component.literal(truncate(name, 18))),
					button -> {
						preset.enabled = !preset.enabled;
						ConfigManager.save(SnowberryClient.config);
						SnowberryClient.applyConfig();
						this.minecraft.gui.setScreen(new PresetListScreen(this.page, this.searchQuery));
					}
			).bounds(contentLeft, rowY, labelWidth, 20).build());

			int buttonX = contentLeft + labelWidth + BUTTON_GAP;
			addRenderableWidget(Button.builder(Component.translatable("snowberry.button.edit"), button ->
					this.minecraft.gui.setScreen(new BlockPreviewScreen(PresetEditSession.openExisting(finalConfigIndex)))
			).bounds(buttonX, rowY, SMALL_BUTTON_WIDTH, 20).build());
			buttonX += SMALL_BUTTON_WIDTH + BUTTON_GAP;

			addRenderableWidget(Button.builder(Component.translatable("snowberry.button.copy"), button ->
					duplicatePreset(finalConfigIndex)
			).bounds(buttonX, rowY, SMALL_BUTTON_WIDTH, 20).build());
			buttonX += SMALL_BUTTON_WIDTH + BUTTON_GAP;

			addRenderableWidget(Button.builder(Component.translatable("snowberry.button.delete"), button ->
					this.minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
						if (confirmed) {
							SnowberryClient.config.presets.remove(finalConfigIndex);
							ConfigManager.save(SnowberryClient.config);
							SnowberryClient.applyConfig();
						}
						this.minecraft.gui.setScreen(new PresetListScreen(this.page, this.searchQuery));
					},
							Component.translatable("snowberry.confirm.delete.title"),
							Component.translatable("snowberry.confirm.delete.message", Component.literal(name))))
			).bounds(buttonX, rowY, SMALL_BUTTON_WIDTH, 20).build());
		}

		int rowA = height - 56;
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.new_preset"), button ->
				this.minecraft.gui.setScreen(new BlockPreviewScreen(PresetEditSession.createNew()))
		).bounds(centerX - 156, rowA, 100, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.reload"), button -> {
			SnowberryClient.config = ConfigManager.loadOrCreate();
			SnowberryClient.applyConfig();
			this.minecraft.gui.setScreen(new PresetListScreen());
		}).bounds(centerX - 50, rowA, 100, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.settings"), button ->
				this.minecraft.gui.setScreen(new SettingsScreen())
		).bounds(centerX + 56, rowA, 100, 20).build());

		int rowB = height - 30;
		int gap = 4;
		int pageWidth = 45;
		int resultsWidth = 70;
		int doneWidth = 60;
		int rowWidth = (pages > 1 ? pageWidth * 2 + gap * 2 : 0) + resultsWidth + gap + doneWidth;
		int rowX = centerX - rowWidth / 2;
		if (pages > 1) {
			int prevX = rowX;
			addRenderableWidget(Button.builder(Component.translatable("snowberry.button.prev"), button -> {
				this.page = (this.page - 1 + this.pages) % this.pages;
				this.rebuildWidgets();
			}).bounds(prevX, rowB, pageWidth, 20).build());
			rowX += pageWidth + gap;
			int nextX = rowX;
			addRenderableWidget(Button.builder(Component.translatable("snowberry.button.next"), button -> {
				this.page = (this.page + 1) % this.pages;
				this.rebuildWidgets();
			}).bounds(nextX, rowB, pageWidth, 20).build());
			rowX += pageWidth + gap;
		}
		int resultsX = rowX;
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.results"), button ->
				this.minecraft.gui.setScreen(new ResultListScreen()))
				.bounds(resultsX, rowB, resultsWidth, 20).build());
		rowX += resultsWidth + gap;
		int doneX = rowX;
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.done"), button -> this.onClose())
				.bounds(doneX, rowB, doneWidth, 20).build());
		setInitialFocus(searchBox);
	}

	@Override
	public void tick() {
		super.tick();
		if (searchDirty) {
			searchDirty = false;
			page = 0;
			this.rebuildWidgets();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
		Component pageText = Component.translatable("snowberry.screen.page", page + 1, pages);
		graphics.text(font, pageText, width - font.width(pageText) - 8, 8, 0xFFAAAAAA);

		List<SnowberryConfig.Preset> presets = SnowberryClient.config.presets;
		int enabled = 0;
		for (SnowberryConfig.Preset preset : presets) {
			if (preset.enabled) {
				enabled++;
			}
		}
		graphics.centeredText(font, Component.translatable("snowberry.screen.presets.hint", presets.size(), enabled),
				width / 2, 43, 0xFFAAAAAA);

		SearchManager.RenderData renderData = SnowberryClient.searchManager().renderData();
		Map<String, Integer> matchCounts = new HashMap<>();
		for (Match match : renderData.matches()) {
			matchCounts.merge(match.preset().id, 1, Integer::sum);
		}
		for (Row row : rows) {
			SnowberryConfig.Preset preset = row.preset();
			int matchCount = matchCounts.getOrDefault(preset.id, 0);
			boolean truncated = renderData.truncatedPresets().contains(preset.id);
			Component info = Component.translatable("snowberry.preset.info",
					preset.entries.size(), matchCount, truncated ? "*" : "");
			graphics.text(font, info, contentLeft + 4, row.rowY() + 20, 0xFFAAAAAA);
		}

		if (presets.isEmpty()) {
			graphics.centeredText(font, Component.translatable("snowberry.screen.presets.empty"), width / 2, 90, 0xFFCCCCCC);
		} else if (rows.isEmpty() && !searchQuery.isBlank()) {
			graphics.centeredText(font, Component.translatable("snowberry.screen.presets.no_match"), width / 2, 90, 0xFFCCCCCC);
		}
	}

	private void duplicatePreset(int configIndex) {
		List<SnowberryConfig.Preset> presets = SnowberryClient.config.presets;
		if (configIndex < 0 || configIndex >= presets.size()) {
			return;
		}
		SnowberryConfig.Preset source = presets.get(configIndex);
		SnowberryConfig.Preset copy = copyPreset(source);
		copy.id = uniqueCopyId(source.id == null || source.id.isBlank() ? "preset" : source.id);
		String baseName = source.name == null || source.name.isBlank() ? copy.id : source.name;
		copy.name = baseName + " (copy)";
		presets.add(configIndex + 1, copy);
		ConfigManager.save(SnowberryClient.config);
		SnowberryClient.applyConfig();
		this.minecraft.gui.setScreen(new PresetListScreen(this.page, this.searchQuery));
	}

	private static SnowberryConfig.Preset copyPreset(SnowberryConfig.Preset source) {
		SnowberryConfig.Preset preset = new SnowberryConfig.Preset();
		preset.id = source.id;
		preset.name = source.name;
		preset.enabled = source.enabled;
		preset.color = source.color;
		preset.anchorEntry = source.anchorEntry;
		preset.entries = new ArrayList<>();
		for (SnowberryConfig.Entry sourceEntry : source.entries) {
			SnowberryConfig.Entry entry = new SnowberryConfig.Entry();
			entry.x = sourceEntry.x;
			entry.y = sourceEntry.y;
			entry.z = sourceEntry.z;
			entry.block = sourceEntry.block;
			preset.entries.add(entry);
		}
		return preset;
	}

	private static String uniqueCopyId(String base) {
		String candidate = base + "_copy";
		int suffix = 2;
		while (idExists(candidate)) {
			candidate = base + "_copy_" + suffix++;
		}
		return candidate;
	}

	private static boolean idExists(String id) {
		for (SnowberryConfig.Preset preset : SnowberryClient.config.presets) {
			if (id.equals(preset.id)) {
				return true;
			}
		}
		return false;
	}

	private static boolean matchesQuery(SnowberryConfig.Preset preset, String query) {
		if (query == null || query.isBlank()) {
			return true;
		}
		String needle = query.trim().toLowerCase(Locale.ROOT);
		if (preset.id != null && preset.id.toLowerCase(Locale.ROOT).contains(needle)) {
			return true;
		}
		if (preset.name != null && preset.name.toLowerCase(Locale.ROOT).contains(needle)) {
			return true;
		}
		for (SnowberryConfig.Entry entry : preset.entries) {
			if (entry != null && entry.block != null && entry.block.toLowerCase(Locale.ROOT).contains(needle)) {
				return true;
			}
		}
		return false;
	}

	private static String displayName(SnowberryConfig.Preset preset) {
		return preset.name == null || preset.name.isBlank() ? String.valueOf(preset.id) : preset.name;
	}

	private static String truncate(String text, int maxChars) {
		return text.length() <= maxChars ? text : text.substring(0, maxChars - 1) + "…";
	}
}
