package com.snowberry.client.render.preview;

/**
 * A clickable horizontal ground plane shown while adding blocks in the preview.
 * {@code minX}/{@code maxX} and {@code minZ}/{@code maxZ} are the boundary lines of
 * the grid; the cells are {@code minX..maxX-1} by {@code minZ..maxZ-1}.
 */
public record PreviewGroundGrid(int y, int minX, int maxX, int minZ, int maxZ) {
}
