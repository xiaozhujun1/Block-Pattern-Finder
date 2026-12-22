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
		this.extractDefaultSprite(graphics);
		int x = this.getX();
		int y = this.getY();
		int width = this.getWidth();
		int height = this.getHeight();

		if (selected) {
			graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0x40FFD24A);
			graphics.fill(x, y, x + width, y + 2, 0xFFFFE466);
			graphics.fill(x, y + height - 2, x + width, y + height, 0xFFFFE466);
			graphics.fill(x, y, x + 2, y + height, 0xFFFFE466);
			graphics.fill(x + width - 2, y, x + width, y + height, 0xFFFFE466);
		}

		Font font = Minecraft.getInstance().font;
		int color = this.active ? 0xFFFFFFFF : 0xFFA0A0A0;
		if (this.gridStyle) {
			BlockIconRenderer.draw(graphics, font, this.blockId,
					x + (width - GRID_ICON_SIZE) / 2, y + 1, GRID_ICON_SIZE, this.label);
			String text = trimToWidth(font, this.label, Math.max(0, width - 6));
			graphics.text(font, Component.literal(text),
					x + (width - font.width(text)) / 2, y + height - 11, color);
		} else {
			int iconX = x + 4;
			int iconY = y + (height - SIDEBAR_ICON_SIZE) / 2;
			BlockIconRenderer.draw(graphics, font, this.blockId, iconX, iconY,
					SIDEBAR_ICON_SIZE, this.label);
			int textX = iconX + SIDEBAR_ICON_SIZE + 3;
			int maxWidth = Math.max(0, x + width - 4 - textX);
			String text = trimToWidth(font, this.label, maxWidth);
			graphics.text(font, Component.literal(text), textX, y + (height - font.lineHeight) / 2, color);
		}
	}

	private static String trimToWidth(final Font font, final String text, final int maxWidth) {
		if (maxWidth <= 0) {
			return "";
		}
		if (font.width(text) <= maxWidth) {
			return text;
		}
		String ellipsis = "…";
		int end = text.length();
		while (end > 0 && font.width(text.substring(0, end) + ellipsis) > maxWidth) {
			end--;
		}
		return end <= 0 ? ellipsis : text.substring(0, end) + ellipsis;
	}
}
