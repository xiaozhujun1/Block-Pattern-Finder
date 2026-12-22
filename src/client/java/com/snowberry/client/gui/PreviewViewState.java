package com.snowberry.client.gui;

/**
 * Camera state retained for one preset during the current client process.
 */
public record PreviewViewState(
		float yaw,
		float pitch,
		float zoom,
		float panX,
		float panY,
		float panZ,
		float viewCenterX,
		float viewCenterY,
		float viewCenterZ,
		int viewSizeX,
		int viewSizeY,
		int viewSizeZ) {
}
