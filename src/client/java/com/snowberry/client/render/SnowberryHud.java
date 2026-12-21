package com.snowberry.client.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.snowberry.client.search.Match;
import com.snowberry.client.search.MatchKey;
import com.snowberry.client.search.SearchManager;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Compact in-game overlay showing visible match counts and truncation state per preset.
 */
public final class SnowberryHud implements HudElement {
	private static final int MAX_PRESET_ROWS = 5;
	private static final int LINE_HEIGHT = 10;

	private final SearchManager search;

	public SnowberryHud(SearchManager search) {
		this.search = search;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.level == null || client.gui.screen() != null) {
			return;
		}
		SearchManager.RenderData data = search.renderData();
		if (!data.enabled()) {
			return;
		}
		if (!data.showHud()) {
			return;
		}
		if (data.presets().isEmpty() && !data.paused()) {
			return;
		}

		Font font = client.font;
		Set<MatchKey> hidden = data.hiddenMatches();
		Map<String, Integer> visibleCounts = new HashMap<>();
		int hiddenTotal = 0;
		double nearestSq = Double.MAX_VALUE;
		var eye = client.player.getEyePosition();
		for (Match match : data.matches()) {
			if (hidden.contains(MatchKey.of(match))) {
				hiddenTotal++;
				continue;
			}
			visibleCounts.merge(match.preset().id, 1, Integer::sum);
			double distanceSq = match.box().distanceToSqr(eye);
			if (distanceSq < nearestSq) {
				nearestSq = distanceSq;
			}
		}
		int totalVisible = 0;
		for (int count : visibleCounts.values()) {
			totalVisible += count;
		}

		MutableComponent header = Component.empty();
		if (data.paused()) {
			header.append(Component.translatable("snowberry.hud.paused"));
		} else {
			header.append(Component.translatable("snowberry.hud.header", totalVisible));
			if (hiddenTotal > 0) {
				header.append(Component.translatable("snowberry.hud.hidden", hiddenTotal));
			}
			if (nearestSq < Double.MAX_VALUE) {
				header.append(Component.translatable("snowberry.hud.nearest",
						String.format(Locale.ROOT, "%.1f", Math.sqrt(nearestSq))));
			}
			if (!data.truncatedPresets().isEmpty()) {
				header.append(Component.translatable("snowberry.hud.truncated"));
			}
		}

		List<PresetLine> lines = new ArrayList<>();
		if (!data.paused()) {
			int shown = 0;
			for (SearchManager.PresetInfo preset : data.presets()) {
				if (shown >= MAX_PRESET_ROWS) {
					break;
				}
				String name = preset.name() == null || preset.name().isBlank() ? preset.id() : preset.name();
				if (name.length() > 18) {
					name = name.substring(0, 17) + "…";
				}
				int count = visibleCounts.getOrDefault(preset.id(), 0);
				MutableComponent row = Component.empty()
						.append(Component.translatable("snowberry.hud.row", name, count));
				if (data.truncatedPresets().contains(preset.id())) {
					row.append(Component.literal("*"));
				}
				lines.add(new PresetLine(preset.color(), row));
				shown++;
			}
			if (data.presets().size() > shown) {
				lines.add(new PresetLine(0xFFFFFFFF,
						Component.translatable("snowberry.hud.more", data.presets().size() - shown)));
			}
		}

		int markerWidth = 8;
		int maxWidth = font.width(header);
		for (PresetLine line : lines) {
			maxWidth = Math.max(maxWidth, markerWidth + font.width(line.text()));
		}
		int contentHeight = LINE_HEIGHT * (1 + lines.size());
		int left = 4;
		int top = 4;
		graphics.fill(left - 3, top - 3, left + maxWidth + 3, top + contentHeight + 2, 0x80000000);
		graphics.text(font, header, left, top, 0xFFFFFFFF, true);
		int y = top + LINE_HEIGHT;
		for (PresetLine line : lines) {
			graphics.fill(left, y + 2, left + 5, y + 7, line.color() | 0xFF000000);
			graphics.text(font, line.text(), left + markerWidth, y, 0xFFDDDDDD, true);
			y += LINE_HEIGHT;
		}
	}

	private record PresetLine(int color, Component text) {
	}
}
