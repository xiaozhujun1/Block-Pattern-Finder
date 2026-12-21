package com.snowberry.client.search;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/**
 * One matched translation of a preset. The box is the minimal bounding box of the preset's entries.
 */
public record Match(CompiledPreset preset, BlockPos anchor, AABB box) {
}
