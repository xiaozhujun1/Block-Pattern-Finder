package com.snowberry.client.gui;

import com.snowberry.client.config.ConfigManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Small dialog for editing a preset's display name and bounding-box color
 * directly from the 3D editor.
 */
public final class PresetInfoScreen extends Screen {
	private final Screen returnScreen;
	private final PresetEditSession session;
	private EditBox nameBox;
	private EditBox colorBox;
	private @Nullable Component error;
	private int panelX0;
	private int panelY0;
	private int panelX1;
	private int panelY1;
	private int nameFieldX;
	private int nameFieldY;
	private int nameFieldWidth;
	private int colorFieldX;
	private int colorFieldY;
	private int colorFieldWidth;
	private int swatchX;
	private int swatchY;

	public PresetInfoScreen(final Screen returnScreen, final PresetEditSession session) {
		super(Component.translatable("snowberry.button.preset_info"));
		this.returnScreen = returnScreen;
		this.session = session;
	}

	@Override
	protected void init() {
		int panelWidth = Math.min(320, Math.max(220, width - 24));
		int panelHeight = 164;
		panelX0 = (width - panelWidth) / 2;
		panelX1 = panelX0 + panelWidth;
		panelY0 = Math.max(4, (height - panelHeight) / 2);
		panelY1 = panelY0 + panelHeight;

		nameFieldX = panelX0 + 16;
		nameFieldY = panelY0 + 42;
		nameFieldWidth = panelWidth - 32;
		colorFieldX = nameFieldX;
		colorFieldY = panelY0 + 82;
		colorFieldWidth = nameFieldWidth - 30;
		swatchX = colorFieldX + colorFieldWidth + 6;
		swatchY = colorFieldY;

		nameBox = addField(nameFieldX + 10, nameFieldY + 5, nameFieldWidth - 20,
				session.working().name, 64);
		colorBox = addField(colorFieldX + 10, colorFieldY + 5, colorFieldWidth - 20,
				session.working().color == null ? "#FFD24A" : session.working().color, 16);

		int buttonWidth = 80;
		int gap = 8;
		int totalWidth = buttonWidth * 2 + gap;
		int buttonX = panelX0 + (panelWidth - totalWidth) / 2;
		int buttonY = panelY0 + 132;
		addRenderableWidget(new SnowberryButton(buttonX, buttonY, buttonWidth, 20,
				Component.translatable("snowberry.button.save"), button -> save(),
				SnowberryButton.Style.PRIMARY));
		addRenderableWidget(new SnowberryButton(buttonX + buttonWidth + gap, buttonY, buttonWidth, 20,
				Component.translatable("snowberry.button.cancel"), button -> this.cancel()));
		setInitialFocus(nameBox);
	}

	private EditBox addField(final int x, final int y, final int width, final String value, final int maxLength) {
		EditBox box = new EditBox(font, x, y, width, 13, Component.empty());
		box.setBordered(false);
		box.setTextColor(SnowberryTheme.TEXT_PRIMARY);
		box.setTextColorUneditable(SnowberryTheme.TEXT_SECONDARY);
		box.setTextShadow(false);
		box.setMaxLength(maxLength);
		box.setValue(value == null ? "" : value);
		addRenderableWidget(box);
		return box;
	}

	@Override
	public void extractBackground(final GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.fill(0, 0, width, height, 0x99070B10);
	}

	@Override
	public void extractRenderState(final GuiGraphicsExtractor graphics) {
		SnowberryTheme.shadowedPanel(graphics, panelX0, panelY0, panelX1 - panelX0, panelY1 - panelY0,
				8, SnowberryTheme.PANEL_BG, SnowberryTheme.PANEL_BORDER);
		drawField(graphics, nameFieldX, nameFieldY, nameFieldWidth, nameBox.isFocused());
		drawField(graphics, colorFieldX, colorFieldY, colorFieldWidth, colorBox.isFocused());
		int swatchColor = ConfigManager.parseColor(colorBox.getValue().trim(), 0xFFD24A) | 0xFF000000;
		SnowberryTheme.roundedPanel(graphics, swatchX, swatchY, 19, 19, 4,
				swatchColor, SnowberryTheme.CARD_BORDER);

		graphics.centeredText(font, title, width / 2, panelY0 + 10, SnowberryTheme.TEXT_PRIMARY);
		graphics.text(font, Component.translatable("snowberry.editor.name"),
				nameFieldX, nameFieldY - 12, SnowberryTheme.TEXT_SECONDARY);
		graphics.text(font, Component.translatable("snowberry.preset_info.color"),
				colorFieldX, colorFieldY - 12, SnowberryTheme.TEXT_SECONDARY);
		super.extractRenderState(graphics);
		if (error != null) {
			graphics.centeredText(font, error, width / 2, panelY0 + 110, 0xFFFF5555);
		}
	}

	private static void drawField(
			final GuiGraphicsExtractor graphics,
			final int x,
			final int y,
			final int width,
			final boolean focused) {
		SnowberryTheme.roundedPanel(graphics, x, y, width, 19, 5,
				SnowberryTheme.SEARCH_BG,
				focused ? SnowberryTheme.SEARCH_FOCUS_BORDER : SnowberryTheme.SEARCH_BORDER);
	}

	private void save() {
		String color = colorBox.getValue().trim();
		if (!ConfigManager.isValidColor(color)) {
			error = Component.translatable("snowberry.error.invalid_color");
			return;
		}
		session.working().name = nameBox.getValue().trim();
		session.working().color = color;
		this.minecraft.gui.setScreen(returnScreen);
	}

	private void cancel() {
		this.minecraft.gui.setScreen(returnScreen);
	}

	@Override
	public void onClose() {
		this.cancel();
	}
}
