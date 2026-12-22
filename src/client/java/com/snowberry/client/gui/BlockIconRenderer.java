package com.snowberry.client.gui;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/**
 * Resolves a block's inventory icon and draws it at GUI scale.
 * Blocks without an item form fall back to a simple placeholder tile.
 */
public final class BlockIconRenderer {
	private static final Map<Identifier, ItemStack> ITEM_CACHE = new ConcurrentHashMap<>();

	private BlockIconRenderer() {
	}

	public static @Nullable ItemStack iconFor(final @Nullable Identifier blockId) {
		if (blockId == null) {
			return null;
		}
		ItemStack cached = ITEM_CACHE.get(blockId);
		if (cached != null) {
			return cached.isEmpty() ? null : cached;
		}
		ItemStack created = createIconStack(blockId);
		ITEM_CACHE.put(blockId, created);
		return created.isEmpty() ? null : created;
	}

	private static ItemStack createIconStack(final Identifier blockId) {
		Block block = BuiltInRegistries.BLOCK.getValue(blockId);
		if (block == null) {
			return ItemStack.EMPTY;
		}
		Item item = block.asItem();
		if (item == null || item == Items.AIR) {
			return ItemStack.EMPTY;
		}
		return new ItemStack(item);
	}

	public static void draw(
			final GuiGraphicsExtractor graphics,
			final Font font,
			final @Nullable Identifier blockId,
			final int x,
			final int y,
			final int size,
			final @Nullable String fallbackLabel) {
		ItemStack icon = iconFor(blockId);
		if (icon != null) {
			float scale = size / 16.0F;
			graphics.pose().pushMatrix();
			graphics.pose().translate(x, y);
			graphics.pose().scale(scale, scale);
			graphics.item(icon, 0, 0);
			graphics.pose().popMatrix();
			return;
		}

		graphics.fill(x, y, x + size, y + size, SnowberryTheme.CARD_BORDER);
		graphics.fill(x + 1, y + 1, x + size - 1, y + size - 1, SnowberryTheme.CARD_DISABLED_BG);
		if (fallbackLabel != null && !fallbackLabel.isEmpty()) {
			String initial = fallbackLabel.substring(0, 1);
			graphics.text(font, Component.literal(initial),
					x + (size - font.width(initial)) / 2,
					y + (size - font.lineHeight) / 2,
					SnowberryTheme.TEXT_SECONDARY);
		}
	}
}
