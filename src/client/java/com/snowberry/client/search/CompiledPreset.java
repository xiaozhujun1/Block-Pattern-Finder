package com.snowberry.client.search;

import java.util.List;

import net.minecraft.world.level.block.Block;

/**
 * A validated, runtime-friendly form of a configured preset.
 */
public final class CompiledPreset {
	public static final int DEFAULT_COLOR = 0xFFFFD24A;

	public final String id;
	public final String name;
	public final boolean enabled;
	public final int color;
	public final List<Rule> entries;
	public final int anchorIndex;
	public final int anchorX;
	public final int anchorY;
	public final int anchorZ;
	public final Block anchorBlock;
	public final int minX;
	public final int minY;
	public final int minZ;
	public final int maxX;
	public final int maxY;
	public final int maxZ;

	public record Rule(int x, int y, int z, Block block, String blockId) {
		public boolean matches(net.minecraft.world.level.block.state.BlockState state) {
			return state.getBlock() == block;
		}
	}

	private CompiledPreset(String id, String name, boolean enabled, int color, List<Rule> entries, int anchorIndex) {
		this.id = id;
		this.name = name;
		this.enabled = enabled;
		this.color = color;
		this.entries = List.copyOf(entries);
		this.anchorIndex = anchorIndex;
		Rule anchor = entries.get(anchorIndex);
		this.anchorX = anchor.x();
		this.anchorY = anchor.y();
		this.anchorZ = anchor.z();
		this.anchorBlock = anchor.block();

		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		int maxZ = Integer.MIN_VALUE;
		for (Rule rule : entries) {
			minX = Math.min(minX, rule.x());
			minY = Math.min(minY, rule.y());
			minZ = Math.min(minZ, rule.z());
			maxX = Math.max(maxX, rule.x());
			maxY = Math.max(maxY, rule.y());
			maxZ = Math.max(maxZ, rule.z());
		}
		this.minX = minX;
		this.minY = minY;
		this.minZ = minZ;
		this.maxX = maxX;
		this.maxY = maxY;
		this.maxZ = maxZ;
	}

	public static CompiledPreset create(String id, String name, boolean enabled, int color, int anchorIndex, List<Rule> entries) {
		if (entries == null || entries.isEmpty()) {
			throw new IllegalArgumentException("preset has no entries");
		}
		int clampedAnchor = Math.max(0, Math.min(entries.size() - 1, anchorIndex));
		if (entries.get(clampedAnchor).block().defaultBlockState().isAir()) {
			for (int i = 0; i < entries.size(); i++) {
				if (!entries.get(i).block().defaultBlockState().isAir()) {
					clampedAnchor = i;
					break;
				}
			}
		}
		return new CompiledPreset(id, name, enabled, color, entries, clampedAnchor);
	}
}
