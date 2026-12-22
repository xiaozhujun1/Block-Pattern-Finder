package com.snowberry.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Button with a block inventory icon. Two layouts are supported: a compact
 * sidebar row and a larger picker grid tile.
 */
public final class BlockIconButton extends Button {
	private static final int SIDEBAR_ICON_SIZE = 16;
	private static final int GRID_ICON_SIZE = 32;

	private final @Nullable Identifier blockId;
	private final String label;
	private final boolean gridStyle;
	private final boolean selected;

	public BlockIconButton(
			final int x,
			final int y,
			final int width,
			final int height,
			final @Nullable Identifier blockId,
			final Component message,
			final String label,
			final @Nullable Component tooltip,
			final Button.OnPress onPress,
			final boolean gridStyle,
			final boolean selected) {
		super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
		this.blockId = blockId;
		this.label = label == null ? "" : label;
		this.gridStyle = gridStyle;
		this.selected = selected;
		if (tooltip != null) {
			setTooltip(Tooltip.create(tooltip));
		}
	}

	@Override
	protected void extractContents(final GuiGraphicsExtractor graphics) {
		int x = this.getX();
		int y = this.getY();
		int width = this.getWidth();
		int height = this.getHeight();
		Font font = Minecraft.getInstance().font;
		boolean enabled = this.active;
		boolean hovered = enabled && this.isHovered();
		int radius = this.gridStyle ? 5 : 4;

		if (this.gridStyle && this.selected) {
			SnowberryTheme.roundedRect(graphics, x, y, width, height, radius, SnowberryTheme.ACCENT);
			SnowberryTheme.roundedRect(graphics, x + 1, y + 1, width - 2, height - 2,
					Math.max(0, radius - 1), SnowberryTheme.ACCENT);
			int fill = hovered ? SnowberryTheme.TILE_SELECTED_HOVER_BG : SnowberryTheme.TILE_SELECTED_BG;
			SnowberryTheme.roundedRect(graphics, x + 2, y + 2, width - 4, height - 4,
					Math.max(0, radius - 2), fill);
		} else {
			int fill;
			int border;
			if (!enabled) {
				fill = SnowberryTheme.CARD_DISABLED_BG;
				border = SnowberryTheme.CARD_DISABLED_BORDER;
			} else {
				fill = hovered ? SnowberryTheme.CARD_HOVER_BG : SnowberryTheme.CARD_BG;
				border = hovered ? SnowberryTheme.CARD_HOVER_BORDER : SnowberryTheme.CARD_BORDER;
			}
			SnowberryTheme.roundedPanel(graphics, x, y, width, height, radius, fill, border);
		}

		int color;
		if (!enabled) {
			color = SnowberryTheme.TEXT_MUTED;
		} else if (this.gridStyle && this.selected) {
			color = SnowberryTheme.ACCENT_TEXT;
		} else {
			color = SnowberryTheme.TEXT_PRIMARY;
		}
		if (this.gridStyle) {
			BlockIconRenderer.draw(graphics, font, this.blockId,
					x + (width - GRID_ICON_SIZE) / 2, y + 1, GRID_ICON_SIZE, this.label);
			String text = SnowberryTheme.trimToWidth(font, this.label, Math.max(0, width - 6));
			graphics.text(font, Component.literal(text),
					x + (width - font.width(text)) / 2, y + height - 11, color);
		} else {
			int iconX = x + 4;
			int iconY = y + (height - SIDEBAR_ICON_SIZE) / 2;
			BlockIconRenderer.draw(graphics, font, this.blockId, iconX, iconY,
					SIDEBAR_ICON_SIZE, this.label);
			int textX = iconX + SIDEBAR_ICON_SIZE + 3;
			int maxWidth = Math.max(0, x + width - 4 - textX);
			String text = SnowberryTheme.trimToWidth(font, this.label, maxWidth);
			graphics.text(font, Component.literal(text), textX, y + (height - font.lineHeight) / 2, color);
		}
	}
}
