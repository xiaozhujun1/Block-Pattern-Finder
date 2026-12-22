package com.snowberry.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Shared dark card styling for the Snowberry editor and block picker.
 * Shapes are drawn with stacked fills so no additional texture assets are needed.
 */
public final class SnowberryTheme {
	public static final int TEXT_PRIMARY = 0xFFF2F5F8;
	public static final int TEXT_SECONDARY = 0xFF98A6B8;
	public static final int TEXT_MUTED = 0xFF6F7B8A;
	public static final int ACCENT = 0xFFFFD24A;
	public static final int ACCENT_TEXT = 0xFFFFE7A0;

	public static final int PANEL_BG = 0xFF121821;
	public static final int PANEL_BORDER = 0xFF2C3643;
	public static final int PANEL_SHADOW = 0x66000000;

	public static final int CARD_BG = 0xFF1B222C;
	public static final int CARD_HOVER_BG = 0xFF273140;
	public static final int CARD_BORDER = 0xFF344151;
	public static final int CARD_HOVER_BORDER = 0xFF4C5B6D;
	public static final int CARD_DISABLED_BG = 0xFF151B23;
	public static final int CARD_DISABLED_BORDER = 0xFF232C36;

	public static final int PRIMARY_BG = 0xFF352B17;
	public static final int PRIMARY_HOVER_BG = 0xFF45371B;
	public static final int PRIMARY_BORDER = 0xFFFFD24A;

	public static final int SEARCH_BG = 0xFF0D1218;
	public static final int SEARCH_BORDER = 0xFF34404F;
	public static final int SEARCH_FOCUS_BORDER = 0xFFFFD24A;

	public static final int TILE_SELECTED_BG = 0xFF2B2717;
	public static final int TILE_SELECTED_HOVER_BG = 0xFF3A341D;

	private SnowberryTheme() {
	}

	public static void roundedRect(
			final GuiGraphicsExtractor graphics,
			final int x,
			final int y,
			final int width,
			final int height,
			final int radius,
			final int color) {
		if (width <= 0 || height <= 0) {
			return;
		}
		int r = Math.max(0, Math.min(radius, Math.min(width / 2, height / 2)));
		if (r == 0) {
			graphics.fill(x, y, x + width, y + height, color);
			return;
		}
		for (int i = 0; i < r; i++) {
			int inset = Math.max(0, r - 1 - i);
			graphics.fill(x + inset, y + i, x + width - inset, y + i + 1, color);
			graphics.fill(x + inset, y + height - 1 - i, x + width - inset, y + height - i, color);
		}
		if (height > r * 2) {
			graphics.fill(x, y + r, x + width, y + height - r, color);
		}
	}

	public static void roundedPanel(
			final GuiGraphicsExtractor graphics,
			final int x,
			final int y,
			final int width,
			final int height,
			final int radius,
			final int fill,
			final int border) {
		roundedRect(graphics, x, y, width, height, radius, border);
		roundedRect(graphics, x + 1, y + 1, width - 2, height - 2, Math.max(0, radius - 1), fill);
	}

	public static void shadowedPanel(
			final GuiGraphicsExtractor graphics,
			final int x,
			final int y,
			final int width,
			final int height,
			final int radius,
			final int fill,
			final int border) {
		roundedRect(graphics, x, y + 2, width, height, radius, PANEL_SHADOW);
		roundedPanel(graphics, x, y, width, height, radius, fill, border);
	}

	public static void drawSearchIcon(
			final GuiGraphicsExtractor graphics,
			final int x,
			final int y,
			final int color) {
		// Tiny pixel magnifier: a 7x7 ring plus a diagonal handle.
		graphics.fill(x + 2, y, x + 5, y + 1, color);
		graphics.fill(x + 1, y + 1, x + 2, y + 2, color);
		graphics.fill(x + 5, y + 1, x + 6, y + 2, color);
		graphics.fill(x, y + 2, x + 1, y + 5, color);
		graphics.fill(x + 6, y + 2, x + 7, y + 5, color);
		graphics.fill(x + 1, y + 5, x + 2, y + 6, color);
		graphics.fill(x + 5, y + 5, x + 6, y + 6, color);
		graphics.fill(x + 2, y + 6, x + 5, y + 7, color);
		graphics.fill(x + 6, y + 6, x + 7, y + 7, color);
		graphics.fill(x + 7, y + 7, x + 8, y + 8, color);
		graphics.fill(x + 8, y + 8, x + 9, y + 9, color);
	}

	public static void drawSearchField(
			final GuiGraphicsExtractor graphics,
			final Font font,
			final int x,
			final int y,
			final int width,
			final int height,
			final boolean focused,
			final @Nullable String hint) {
		roundedPanel(graphics, x, y, width, height, 5, SEARCH_BG,
				focused ? SEARCH_FOCUS_BORDER : SEARCH_BORDER);
		drawSearchIcon(graphics, x + 8, y + 5, focused ? ACCENT : TEXT_MUTED);
		if (hint != null && !hint.isEmpty()) {
			graphics.text(font, Component.literal(hint), x + 24 + (focused ? 2 : 0),
					y + 5, TEXT_MUTED);
		}
	}

	public static String trimToWidth(final Font font, final String text, final int maxWidth) {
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
