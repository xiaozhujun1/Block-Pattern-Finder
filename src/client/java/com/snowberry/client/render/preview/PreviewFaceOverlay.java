package com.snowberry.client.render.preview;

/**
 * A hovered block face in placement mode. The face gets a translucent overlay
 * to show where a new block would be placed; {@code placeable} tells the
 * renderer whether the adjacent cell is still free.
 */
public record PreviewFaceOverlay(
		int x,
		int y,
		int z,
		int normalX,
		int normalY,
		int normalZ,
		boolean placeable) {
}
