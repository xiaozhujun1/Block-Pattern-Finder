package com.snowberry.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Themed button replacing the default vanilla button sprite.
 * The button's message is still used for narration and tests.
 */
public final class SnowberryButton extends Button {
	public enum Style {
		NORMAL,
		PRIMARY
	}

	private final Style style;

	public SnowberryButton(
			final int x,
			final int y,
			final int width,
			final int height,
			final Component message,
			final Button.OnPress onPress) {
		this(x, y, width, height, message, onPress, Style.NORMAL, null);
	}

	public SnowberryButton(
			final int x,
			final int y,
			final int width,
			final int height,
			final Component message,
			final Button.OnPress onPress,
			final Style style) {
		this(x, y, width, height, message, onPress, style, null);
	}

	public SnowberryButton(
			final int x,
			final int y,
			final int width,
			final int height,
			final Component message,
			final Button.OnPress onPress,
			final Style style,
			final @Nullable Component tooltip) {
		super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
		this.style = style;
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
		boolean enabled = this.isActive();
		boolean hovered = enabled && this.isHovered();
		boolean focused = enabled && this.isFocused();

		int fill;
		int border;
		int textColor;
		if (!enabled) {
			fill = SnowberryTheme.CARD_DISABLED_BG;
			border = SnowberryTheme.CARD_DISABLED_BORDER;
			textColor = SnowberryTheme.TEXT_MUTED;
		} else if (this.style == Style.PRIMARY) {
			fill = hovered ? SnowberryTheme.PRIMARY_HOVER_BG : SnowberryTheme.PRIMARY_BG;
			border = focused ? 0xFFFFF0B0 : SnowberryTheme.PRIMARY_BORDER;
			textColor = SnowberryTheme.ACCENT_TEXT;
		} else {
			fill = hovered ? SnowberryTheme.CARD_HOVER_BG : SnowberryTheme.CARD_BG;
			border = focused ? SnowberryTheme.ACCENT : hovered
					? SnowberryTheme.CARD_HOVER_BORDER : SnowberryTheme.CARD_BORDER;
			textColor = SnowberryTheme.TEXT_PRIMARY;
		}

		SnowberryTheme.roundedPanel(graphics, x, y, width, height, 4, fill, border);

		Font font = Minecraft.getInstance().font;
		String text = SnowberryTheme.trimToWidth(font, this.getMessage().getString(), Math.max(0, width - 8));
		graphics.centeredText(font, Component.literal(text), x + width / 2,
				y + (height - font.lineHeight) / 2, textColor);
	}
}
