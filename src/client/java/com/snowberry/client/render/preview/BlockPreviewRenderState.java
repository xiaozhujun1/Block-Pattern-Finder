package com.snowberry.client.render.preview;

import java.util.List;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Immutable description of one 3D block preview panel. All world objects are
 * represented by immutable block states, so the render thread never touches
 * the editable preset.
 */
public record BlockPreviewRenderState(
		List<PreviewBlock> blocks,
		int sizeX,
		int sizeY,
		int sizeZ,
		@Nullable BlockPos anchor,
		@Nullable BlockPos selected,
		@Nullable PreviewGroundGrid groundGrid,
		@Nullable PreviewFaceOverlay faceOverlay,
		int faceOverlayColor,
		float yaw,
		float pitch,
		float zoom,
		float centerX,
		float centerY,
		float centerZ,
		float panX,
		float panY,
		float panZ,
		int x0,
		int y0,
		int x1,
		int y1,
		@Nullable ScreenRectangle scissorArea,
		@Nullable ScreenRectangle bounds) implements PictureInPictureRenderState {
	public static final float BASE_SCALE = 16.0F;

	@Override
	public float scale() {
		return BASE_SCALE;
	}

	public BlockPreviewRenderState(
			final List<PreviewBlock> blocks,
			final int sizeX,
			final int sizeY,
			final int sizeZ,
			final @Nullable BlockPos anchor,
			final @Nullable BlockPos selected,
			final @Nullable PreviewGroundGrid groundGrid,
			final @Nullable PreviewFaceOverlay faceOverlay,
			final int faceOverlayColor,
			final float yaw,
			final float pitch,
			final float zoom,
			final float centerX,
			final float centerY,
			final float centerZ,
			final float panX,
			final float panY,
			final float panZ,
			final int x0,
			final int y0,
			final int x1,
			final int y1,
			final @Nullable ScreenRectangle scissorArea) {
		this(blocks, sizeX, sizeY, sizeZ, anchor, selected, groundGrid, faceOverlay, faceOverlayColor,
				yaw, pitch, zoom,
				centerX, centerY, centerZ, panX, panY, panZ, x0, y0, x1, y1, scissorArea,
				PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea));
	}
}
