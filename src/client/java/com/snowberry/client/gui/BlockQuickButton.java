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
 * Compact icon-only block button used by the 3D editor's recent-block strip.
 */
public final class BlockQuickButton extends Button {
	private static final int ICON_SIZE = 16;

	private final Identifier blockId;
	private final String label;
	private final boolean selected;

	public BlockQuickButton(
			final int x,
			final int y,
			final int size,
			final Identifier blockId,
			final Component message,
			final String label,
			final @Nullable Component tooltip,
			final Button.OnPress onPress,
			final boolean selected) {
		super(x, y, size, size, message, onPress, DEFAULT_NARRATION);
		this.blockId = blockId;
		this.label = label == null ? "" : label;
		this.selected = selected;
		if (tooltip != null) {
			setTooltip(Tooltip.create(tooltip));
		}
	}

	public Identifier blockId() {
		return this.blockId;
	}

	@Override
	protected void extractContents(final GuiGraphicsExtractor graphics) {
		int x = this.getX();
		int y = this.getY();
		int width = this.getWidth();
		int height = this.getHeight();
		boolean hovered = this.isHovered();
		if (this.selected) {
			SnowberryTheme.roundedPanel(graphics, x, y, width, height, 4,
					hovered ? SnowberryTheme.TILE_SELECTED_HOVER_BG : SnowberryTheme.TILE_SELECTED_BG,
					SnowberryTheme.ACCENT);
		} else {
			SnowberryTheme.roundedPanel(graphics, x, y, width, height, 4,
					hovered ? SnowberryTheme.CARD_HOVER_BG : SnowberryTheme.CARD_BG,
					hovered ? SnowberryTheme.CARD_HOVER_BORDER : SnowberryTheme.CARD_BORDER);
		}
		Font font = Minecraft.getInstance().font;
		BlockIconRenderer.draw(graphics, font, this.blockId,
				x + (width - ICON_SIZE) / 2, y + (height - ICON_SIZE) / 2,
				ICON_SIZE, this.label);
	}
}
