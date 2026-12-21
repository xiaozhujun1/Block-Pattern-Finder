package com.snowberry.client.render.preview;

import net.minecraft.world.level.block.state.BlockState;

/**
 * One block placed at a preset-relative coordinate for the 3D preview.
 */
public record PreviewBlock(BlockState state, int x, int y, int z) {
}
