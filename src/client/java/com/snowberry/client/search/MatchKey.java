package com.snowberry.client.search;

import net.minecraft.core.BlockPos;

/**
 * Stable identity of one matched translation: its preset and anchor position.
 */
public record MatchKey(String presetId, BlockPos anchor) {
	public static MatchKey of(Match match) {
		return new MatchKey(match.preset().id, match.anchor());
	}
}
