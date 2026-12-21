package com.snowberry.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.snowberry.client.SnowberryClient;
import com.snowberry.client.search.Match;
import com.snowberry.client.search.MatchKey;
import com.snowberry.client.search.SearchManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.Vec3;

public final class ResultListScreen extends Screen {
	private static final int ROW_HEIGHT = 22;
	private static final int ROWS_START_Y = 46;
	private static final int HIDE_BUTTON_WIDTH = 48;
	private static final int COPY_BUTTON_WIDTH = 52;

	private final List<Row> rows = new ArrayList<>();
	private int page;
	private int pages = 1;
	private int rowsPerPage;
	private int contentLeft;
	private int contentWidth;
	private boolean paused;
	private int totalMatches;
	private int hiddenMatches;
	private Set<MatchKey> hiddenKeys = Set.of();

	private record Row(
			SearchManager.PresetInfo preset,
			Match match,
			int groupTotal,
			int groupHidden,
			boolean truncated,
			double distance) {
		boolean isHeader() {
			return match == null;
		}
	}

	public ResultListScreen() {
		super(Component.translatable("snowberry.results.title"));
	}

	@Override
	protected void init() {
		rows.clear();
		contentWidth = Math.min(380, Math.max(240, width - 24));
		contentLeft = (width - contentWidth) / 2;
		rowsPerPage = Math.max(1, (height - ROWS_START_Y - 34) / ROW_HEIGHT);

		SearchManager.RenderData data = SnowberryClient.searchManager().renderData();
		paused = data.paused();
		totalMatches = data.matches().size();
		hiddenKeys = data.hiddenMatches();
		hiddenMatches = 0;
		Map<String, List<Match>> byPreset = new HashMap<>();
		for (Match match : data.matches()) {
			byPreset.computeIfAbsent(match.preset().id, id -> new ArrayList<>()).add(match);
			if (hiddenKeys.contains(MatchKey.of(match))) {
				hiddenMatches++;
			}
		}

		if (paused) {
			page = 0;
			pages = 1;
		} else {
			Minecraft client = Minecraft.getInstance();
			Vec3 eye = client.player == null ? Vec3.ZERO : client.player.getEyePosition();
			for (SearchManager.PresetInfo preset : data.presets()) {
				List<Match> group = byPreset.getOrDefault(preset.id(), List.of());
				List<Match> sorted = new ArrayList<>(group);
				int groupHidden = 0;
				for (Match match : sorted) {
					if (hiddenKeys.contains(MatchKey.of(match))) {
						groupHidden++;
					}
				}
				sorted.sort(Comparator.comparingDouble(match -> match.box().distanceToSqr(eye)));
				boolean truncated = data.truncatedPresets().contains(preset.id());
				rows.add(new Row(preset, null, group.size(), groupHidden, truncated, -1.0));
				for (Match match : sorted) {
					double distance = Math.sqrt(match.box().distanceToSqr(eye));
					rows.add(new Row(preset, match, group.size(), groupHidden, truncated, distance));
				}
			}
			pages = Math.max(1, (rows.size() + rowsPerPage - 1) / rowsPerPage);
			page = Math.max(0, Math.min(page, pages - 1));
			for (int i = 0; i < rowsPerPage; i++) {
				int index = page * rowsPerPage + i;
				if (index >= rows.size()) {
					break;
				}
				Row row = rows.get(index);
				if (row.isHeader()) {
					continue;
				}
				Match match = row.match();
				MatchKey key = MatchKey.of(match);
				int rowY = ROWS_START_Y + i * ROW_HEIGHT + 2;
				boolean hidden = hiddenKeys.contains(key);
				addRenderableWidget(Button.builder(
						Component.translatable(hidden ? "snowberry.results.show" : "snowberry.results.hide"),
						button -> {
							SnowberryClient.searchManager().toggleMatchVisibility(key);
							this.rebuildWidgets();
						}
				).bounds(contentLeft, rowY, HIDE_BUTTON_WIDTH, 18).build());
				addRenderableWidget(Button.builder(Component.translatable("snowberry.button.copy"), button -> {
					String coords = match.anchor().getX() + ", " + match.anchor().getY() + ", " + match.anchor().getZ();
					this.minecraft.keyboardHandler.setClipboard(coords);
					button.setMessage(Component.translatable("snowberry.results.copied"));
				}).bounds(contentLeft + contentWidth - COPY_BUTTON_WIDTH, rowY, COPY_BUTTON_WIDTH, 18).build());
			}
		}

		int footerY = height - 28;
		addRenderableWidget(Button.builder(
				Component.translatable(paused ? "snowberry.button.search_again" : "snowberry.button.clear_results"),
				button -> {
					if (paused) {
						SnowberryClient.searchManager().resumeScanning();
						this.minecraft.gui.setScreen(null);
					} else {
						SnowberryClient.searchManager().clearResultsAndPause();
						this.page = 0;
						this.rebuildWidgets();
					}
				}
		).bounds(contentLeft, footerY, 110, 20).build());
		if (pages > 1) {
			addRenderableWidget(Button.builder(Component.translatable("snowberry.button.prev_short"), button -> {
				this.page = (this.page - 1 + this.pages) % this.pages;
				this.rebuildWidgets();
			}).bounds(contentLeft + 112, footerY, 26, 20).build());
			addRenderableWidget(Button.builder(Component.translatable("snowberry.button.next_short"), button -> {
				this.page = (this.page + 1) % this.pages;
				this.rebuildWidgets();
			}).bounds(contentLeft + 140, footerY, 26, 20).build());
		}
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.done"), button ->
				this.minecraft.gui.setScreen(new PresetListScreen()))
				.bounds(contentLeft + contentWidth - 70, footerY, 70, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
		Component pageText = Component.translatable("snowberry.screen.page", page + 1, pages);
		graphics.text(font, pageText, width - font.width(pageText) - 8, 8, 0xFFAAAAAA);

		if (paused) {
			graphics.centeredText(font, Component.translatable("snowberry.results.paused"), width / 2, 90, 0xFFCCCCCC);
			return;
		}
		graphics.centeredText(font, Component.translatable("snowberry.results.summary", totalMatches, hiddenMatches),
				width / 2, 28, 0xFFAAAAAA);
		if (rows.isEmpty()) {
			graphics.centeredText(font, Component.translatable("snowberry.results.empty"), width / 2, 90, 0xFFCCCCCC);
			return;
		}

		for (int i = 0; i < rowsPerPage; i++) {
			int index = page * rowsPerPage + i;
			if (index >= rows.size()) {
				break;
			}
			Row row = rows.get(index);
			int rowY = ROWS_START_Y + i * ROW_HEIGHT;
			if (row.isHeader()) {
				String name = row.preset().name() == null || row.preset().name().isBlank()
						? row.preset().id() : row.preset().name();
				MutableComponent text = Component.empty()
						.append(Component.translatable("snowberry.results.group", name, row.groupTotal()));
				if (row.truncated()) {
					text.append(Component.literal("*"));
				}
				if (row.groupHidden() > 0) {
					text.append(Component.translatable("snowberry.results.hidden_part", row.groupHidden()));
				}
				graphics.text(font, text, contentLeft, rowY + 6, 0xFFFFFFFF);
			} else {
				Match match = row.match();
				boolean hidden = hiddenKeys.contains(MatchKey.of(match));
				String coords = match.anchor().getX() + ", " + match.anchor().getY() + ", " + match.anchor().getZ();
				String distance = String.format(Locale.ROOT, "%.1f m", row.distance());
				Component info = Component.literal(coords + "   " + distance);
				graphics.text(font, info, contentLeft + HIDE_BUTTON_WIDTH + 6, rowY + 6,
						hidden ? 0xFF888888 : 0xFFFFFFFF);
			}
		}
	}
}
