package com.snowberry.client.gui;

import com.snowberry.client.SnowberryClient;
import com.snowberry.client.config.ConfigManager;
import com.snowberry.client.config.SnowberryConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class SettingsScreen extends Screen {
	private boolean enabled;
	private boolean throughWalls;
	private boolean showHud;
	private EditBox scanBudgetBox;
	private EditBox maxMatchesBox;
	private EditBox renderRangeBox;
	private EditBox lineWidthBox;
	private EditBox faceOverlayBox;
	private int faceOverlayY;
	private int contentLeft;
	private int contentWidth;
	private Component error;

	public SettingsScreen() {
		super(Component.translatable("snowberry.settings.title"));
		SnowberryConfig.Settings settings = SnowberryClient.config.settings;
		this.enabled = settings.enabled;
		this.throughWalls = settings.throughWalls;
		this.showHud = settings.showHud;
	}

	@Override
	protected void init() {
		SnowberryConfig.Settings settings = SnowberryClient.config.settings;
		contentWidth = Math.min(360, Math.max(220, width - 24));
		contentLeft = (width - contentWidth) / 2;
		int half = (contentWidth - 6) / 2;

		addRenderableWidget(Button.builder(toggleLabel("snowberry.settings.enabled", enabled), button -> {
			enabled = !enabled;
			button.setMessage(toggleLabel("snowberry.settings.enabled", enabled));
		}).bounds(contentLeft, 32, half, 20).build());
		addRenderableWidget(Button.builder(toggleLabel("snowberry.settings.through_walls", throughWalls), button -> {
			throughWalls = !throughWalls;
			button.setMessage(toggleLabel("snowberry.settings.through_walls", throughWalls));
		}).bounds(contentLeft + half + 6, 32, half, 20).build());
		addRenderableWidget(Button.builder(toggleLabel("snowberry.settings.show_hud", showHud), button -> {
			showHud = !showHud;
			button.setMessage(toggleLabel("snowberry.settings.show_hud", showHud));
		}).bounds(contentLeft, 56, half, 20).build());

		int secondColumn = contentLeft + half + 6;
		scanBudgetBox = addField(contentLeft, 96, half, Double.toString(settings.scanBudgetMs));
		maxMatchesBox = addField(secondColumn, 96, half, Integer.toString(settings.maxMatchesPerPreset));
		renderRangeBox = addField(contentLeft, 134, half, Double.toString(settings.renderRange));
		lineWidthBox = addField(secondColumn, 134, half, Double.toString(settings.lineWidth));
		faceOverlayY = 172;
		faceOverlayBox = addField(contentLeft, faceOverlayY, half - 22,
				settings.faceOverlayColor == null ? "#55FF99" : settings.faceOverlayColor);

		int buttonY = height - 28;
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.save"), button -> save())
				.bounds(contentLeft, buttonY, half, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.cancel"), button ->
				this.minecraft.gui.setScreen(new PresetListScreen()))
				.bounds(secondColumn, buttonY, half, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, 10, 0xFFFFFFFF);
		if (scanBudgetBox != null) {
			graphics.text(font, Component.translatable("snowberry.settings.scan_budget"), scanBudgetBox.getX(), 84, 0xFFAAAAAA);
			graphics.text(font, Component.translatable("snowberry.settings.max_matches"), maxMatchesBox.getX(), 84, 0xFFAAAAAA);
			graphics.text(font, Component.translatable("snowberry.settings.render_range"), renderRangeBox.getX(), 122, 0xFFAAAAAA);
			graphics.text(font, Component.translatable("snowberry.settings.line_width"), lineWidthBox.getX(), 122, 0xFFAAAAAA);
			graphics.text(font, Component.translatable("snowberry.settings.face_overlay_color"),
					faceOverlayBox.getX(), faceOverlayY - 12, 0xFFAAAAAA);
			int overlayColor = ConfigManager.parseFaceOverlayColor(faceOverlayBox.getValue());
			SnowberryTheme.roundedPanel(graphics,
					faceOverlayBox.getX() + faceOverlayBox.getWidth() + 4,
					faceOverlayBox.getY(), 18, 18, 3,
					0xFF000000 | (overlayColor & 0xFFFFFF), SnowberryTheme.CARD_BORDER);
		}
		Component status = error != null ? error : Component.translatable("snowberry.settings.hint");
		graphics.centeredText(font, status, width / 2, faceOverlayY + 24, error != null ? 0xFFFF5555 : 0xFFAAAAAA);
	}

	private EditBox addField(int x, int y, int width, String value) {
		EditBox box = new EditBox(font, x, y, width, 18, Component.empty());
		box.setMaxLength(16);
		box.setValue(value);
		addRenderableWidget(box);
		return box;
	}

	private void save() {
		error = null;
		double scanBudget;
		int maxMatches;
		double renderRange;
		double lineWidth;
		String faceOverlayColor;
		try {
			scanBudget = Double.parseDouble(scanBudgetBox.getValue().trim());
			maxMatches = Integer.parseInt(maxMatchesBox.getValue().trim());
			renderRange = Double.parseDouble(renderRangeBox.getValue().trim());
			lineWidth = Double.parseDouble(lineWidthBox.getValue().trim());
			faceOverlayColor = faceOverlayBox.getValue().trim();
		} catch (NumberFormatException e) {
			error = Component.translatable("snowberry.error.invalid_number", "settings");
			return;
		}
		if (!(scanBudget >= 0.5 && scanBudget <= 20.0)) {
			error = Component.translatable("snowberry.error.out_of_range", "scan budget", "0.5", "20");
			return;
		}
		if (!(maxMatches >= 1 && maxMatches <= 10000)) {
			error = Component.translatable("snowberry.error.out_of_range", "max matches", "1", "10000");
			return;
		}
		if (!(renderRange >= 16.0 && renderRange <= 2048.0)) {
			error = Component.translatable("snowberry.error.out_of_range", "render range", "16", "2048");
			return;
		}
		if (!(lineWidth >= 1.0 && lineWidth <= 10.0)) {
			error = Component.translatable("snowberry.error.out_of_range", "line width", "1", "10");
			return;
		}
		if (!ConfigManager.isValidColor(faceOverlayColor)) {
			error = Component.translatable("snowberry.error.invalid_color");
			return;
		}

		SnowberryConfig.Settings settings = SnowberryClient.config.settings;
		boolean oldEnabled = settings.enabled;
		int oldMaxMatches = settings.maxMatchesPerPreset;
		settings.enabled = enabled;
		settings.throughWalls = throughWalls;
		settings.showHud = showHud;
		settings.scanBudgetMs = scanBudget;
		settings.maxMatchesPerPreset = maxMatches;
		settings.renderRange = renderRange;
		settings.lineWidth = lineWidth;
		settings.faceOverlayColor = faceOverlayColor;
		ConfigManager.save(SnowberryClient.config);
		if (oldEnabled != enabled || oldMaxMatches != maxMatches) {
			SnowberryClient.applyConfig();
		} else {
			SnowberryClient.applyRenderSettings();
		}
		this.minecraft.gui.setScreen(new PresetListScreen());
	}

	private static Component toggleLabel(String key, boolean value) {
		return Component.translatable(key, Component.translatable(value ? "snowberry.on" : "snowberry.off"));
	}
}
