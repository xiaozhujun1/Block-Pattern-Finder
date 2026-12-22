package com.snowberry.client.render.preview;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelSet;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;

/**
 * Renders the preview blocks to the picture-in-picture target using the
 * vanilla block models (including stairs, slabs, glass, tinted blocks, etc.)
 * with a perspective camera.
 */
public final class BlockPreviewRenderer extends PictureInPictureRenderer<BlockPreviewRenderState> {
	private static final int FULL_BRIGHT = 15728880;
	private static final int ANCHOR_COLOR = 0xFFFFFFFF;
	private static final int SELECTED_COLOR = 0xFF55FFFF;
	private static final int GROUND_GRID_COLOR = 0xFF53606E;
	private static final int GROUND_GRID_BORDER_COLOR = 0xFF8292A3;
	private static final int BLOCKED_FACE_COLOR = 0x7FFF5555;
	private static final BlockDisplayContext DISPLAY_CONTEXT = BlockDisplayContext.create();
	/**
	 * Model parts and tint layers depend only on the block state. The cached
	 * states are treated as immutable; resource reloads clear the cache.
	 */
	private static final Map<BlockState, BlockModelRenderState> MODEL_CACHE = new ConcurrentHashMap<>();

	private final Projection perspectiveProjection = new Projection();
	private final ProjectionMatrixBuffer perspectiveProjectionBuffer = new ProjectionMatrixBuffer("snowberry block preview");

	public static void clearModelCache() {
		MODEL_CACHE.clear();
	}

	@Override
	public Class<BlockPreviewRenderState> getRenderStateClass() {
		return BlockPreviewRenderState.class;
	}

	@Override
	protected void renderToTexture(
			final BlockPreviewRenderState state,
			final PoseStack poseStack,
			final SubmitNodeCollector submitNodeCollector) {
		Minecraft minecraft = Minecraft.getInstance();
		int guiScale = minecraft.gameRenderer.gameRenderState().windowRenderState.guiScale;
		float aspect = (state.x1() - state.x0()) / (float) Math.max(1, state.y1() - state.y0());
		float cameraDistance = cameraDistance(state, aspect);
		applyPerspectiveCamera(state, guiScale, cameraDistance);

		minecraft.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
		BlockModelSet modelSet = minecraft.getModelManager().getBlockModelSet();

		// The picture-in-picture base already applies (s, s, -s). W maps model
		// coordinates to a proper camera view, then S*W places it in front of
		// the camera at -cameraDistance. The extra Z reflection cancels S's
		// reflection so the preview is not mirrored.
		float yawRadians = (float) Math.toRadians(state.yaw());
		float pitchRadians = (float) Math.toRadians(state.pitch());
		// The base translates to the center of the texture in pixel units (an
		// orthographic convention). Cancel that translation in the camera view
		// so perspective projection keeps the model at the screen center.
		float centerCorrectionX = -(state.x1() - state.x0()) / (2.0F * state.scale());
		float centerCorrectionY = -(state.y1() - state.y0()) / (2.0F * state.scale());
		Matrix4f viewTransform = new Matrix4f()
				.translation(centerCorrectionX, centerCorrectionY, cameraDistance)
				.mul(new Matrix4f().scaling(1.0F, 1.0F, -1.0F))
				.mul(new Matrix4f().rotationX(pitchRadians))
				.mul(new Matrix4f().rotationY(yawRadians))
				.mul(new Matrix4f().translation(
						-state.centerX() - state.panX(),
						-state.centerY() - state.panY(),
						-state.centerZ() - state.panZ()));
		poseStack.mulPose(viewTransform);

		PreviewGroundGrid groundGrid = state.groundGrid();
		if (groundGrid != null) {
			float gridY = groundGrid.y() + 0.003F;
			submitNodeCollector.submitCustomGeometry(poseStack, RenderTypes.lines(), (pose, buffer) -> {
				for (int x = groundGrid.minX(); x <= groundGrid.maxX(); x++) {
					addLine(buffer, pose, x, gridY, groundGrid.minZ(), x, gridY, groundGrid.maxZ(),
							GROUND_GRID_COLOR, 2.0F);
				}
				for (int z = groundGrid.minZ(); z <= groundGrid.maxZ(); z++) {
					addLine(buffer, pose, groundGrid.minX(), gridY, z, groundGrid.maxX(), gridY, z,
							GROUND_GRID_COLOR, 2.0F);
				}
				addLine(buffer, pose, groundGrid.minX(), gridY, groundGrid.minZ(),
						groundGrid.maxX(), gridY, groundGrid.minZ(), GROUND_GRID_BORDER_COLOR, 4.0F);
				addLine(buffer, pose, groundGrid.minX(), gridY, groundGrid.maxZ(),
						groundGrid.maxX(), gridY, groundGrid.maxZ(), GROUND_GRID_BORDER_COLOR, 4.0F);
				addLine(buffer, pose, groundGrid.minX(), gridY, groundGrid.minZ(),
						groundGrid.minX(), gridY, groundGrid.maxZ(), GROUND_GRID_BORDER_COLOR, 4.0F);
				addLine(buffer, pose, groundGrid.maxX(), gridY, groundGrid.minZ(),
						groundGrid.maxX(), gridY, groundGrid.maxZ(), GROUND_GRID_BORDER_COLOR, 4.0F);
			});
		}

		for (PreviewBlock block : state.blocks()) {
			BlockState blockState = block.state();
			BlockModelRenderState renderState = cachedRenderState(modelSet, blockState);

			poseStack.pushPose();
			poseStack.translate(block.x(), block.y(), block.z());
			renderState.submit(poseStack, submitNodeCollector, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
			poseStack.popPose();
		}

		BlockPos anchor = state.anchor();
		if (anchor != null) {
			poseStack.pushPose();
			poseStack.translate(anchor.getX(), anchor.getY(), anchor.getZ());
			VoxelShape anchorBounds = Shapes.box(-0.02, -0.02, -0.02, 1.02, 1.02, 1.02);
			submitNodeCollector.submitShapeOutline(poseStack, anchorBounds, RenderTypes.linesDepthBias(),
					ANCHOR_COLOR, 2.0F, false);
			poseStack.popPose();
		}

		BlockPos selected = state.selected();
		if (selected != null) {
			poseStack.pushPose();
			poseStack.translate(selected.getX(), selected.getY(), selected.getZ());
			VoxelShape selectedBounds = Shapes.box(-0.04, -0.04, -0.04, 1.04, 1.04, 1.04);
			submitNodeCollector.submitShapeOutline(poseStack, selectedBounds, RenderTypes.linesDepthBias(),
					SELECTED_COLOR, 2.0F, false);
			poseStack.popPose();
		}

		PreviewFaceOverlay faceOverlay = state.faceOverlay();
		if (faceOverlay != null) {
			submitFaceOverlay(poseStack, submitNodeCollector, faceOverlay, state.faceOverlayColor());
		}
	}

	private static void submitFaceOverlay(
			final PoseStack poseStack,
			final SubmitNodeCollector submitNodeCollector,
			final PreviewFaceOverlay overlay,
			final int faceOverlayColor) {
		float x0 = overlay.x();
		float x1 = overlay.x() + 1.0F;
		float y0 = overlay.y();
		float y1 = overlay.y() + 1.0F;
		float z0 = overlay.z();
		float z1 = overlay.z() + 1.0F;
		float offset = 0.004F;
		if (overlay.normalX() > 0) {
			x0 = x1 + offset;
			x1 = x0;
		} else if (overlay.normalX() < 0) {
			x0 -= offset;
			x1 = x0;
		} else if (overlay.normalY() > 0) {
			y0 = y1 + offset;
			y1 = y0;
		} else if (overlay.normalY() < 0) {
			y0 -= offset;
			y1 = y0;
		} else if (overlay.normalZ() > 0) {
			z0 = z1 + offset;
			z1 = z0;
		} else if (overlay.normalZ() < 0) {
			z0 -= offset;
			z1 = z0;
		}
		final float fx0 = x0;
		final float fx1 = x1;
		final float fy0 = y0;
		final float fy1 = y1;
		final float fz0 = z0;
		final float fz1 = z1;
		submitNodeCollector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			int color = overlay.placeable() ? faceOverlayColor : BLOCKED_FACE_COLOR;
			if (overlay.normalX() != 0) {
				quadVertex(buffer, pose, fx0, fy0, fz0, color);
				quadVertex(buffer, pose, fx0, fy0, fz1, color);
				quadVertex(buffer, pose, fx0, fy1, fz1, color);
				quadVertex(buffer, pose, fx0, fy1, fz0, color);
			} else if (overlay.normalY() != 0) {
				quadVertex(buffer, pose, fx0, fy0, fz0, color);
				quadVertex(buffer, pose, fx1, fy0, fz0, color);
				quadVertex(buffer, pose, fx1, fy0, fz1, color);
				quadVertex(buffer, pose, fx0, fy0, fz1, color);
			} else {
				quadVertex(buffer, pose, fx0, fy0, fz0, color);
				quadVertex(buffer, pose, fx1, fy0, fz0, color);
				quadVertex(buffer, pose, fx1, fy1, fz0, color);
				quadVertex(buffer, pose, fx0, fy1, fz0, color);
			}
		});
	}

	private static void quadVertex(
			final VertexConsumer buffer,
			final PoseStack.Pose pose,
			final float x,
			final float y,
			final float z,
			final int color) {
		buffer.addVertex(pose, x, y, z).setColor(color);
	}

	private static float cameraDistance(final BlockPreviewRenderState state, final float aspect) {
		return PreviewCamera.cameraDistance(state.sizeX(), state.sizeY(), state.sizeZ(), aspect, state.zoom());
	}

	private void applyPerspectiveCamera(
			final BlockPreviewRenderState state, final int guiScale, final float cameraDistance) {
		float width = (state.x1() - state.x0()) * (float) guiScale;
		float height = (state.y1() - state.y0()) * (float) guiScale;
		float radius = PreviewCamera.boundingRadius(state.sizeX(), state.sizeY(), state.sizeZ());
		float pixelScale = guiScale * state.scale();
		float radiusPixels = pixelScale * radius;
		float distancePixels = pixelScale * cameraDistance;
		float panDistance = (float) Math.sqrt(
				state.panX() * state.panX() + state.panY() * state.panY() + state.panZ() * state.panZ());
		float near = Math.max(0.01F, (distancePixels - radiusPixels) * 0.5F);
		float far = Math.max(near + 1.0F,
				distancePixels + (panDistance + radius * 2.0F) * pixelScale + 100.0F);

		this.perspectiveProjection.setupPerspective(near, far, PreviewCamera.FOV_DEGREES, width, height);
		RenderSystem.setProjectionMatrix(this.perspectiveProjectionBuffer.getBuffer(this.perspectiveProjection),
				ProjectionType.PERSPECTIVE);
	}

	private static BlockModelRenderState cachedRenderState(final BlockModelSet modelSet, final BlockState blockState) {
		BlockModelRenderState existing = MODEL_CACHE.get(blockState);
		if (existing != null) {
			return existing;
		}
		BlockModelRenderState created = new BlockModelRenderState();
		modelSet.get(blockState).update(created, blockState, DISPLAY_CONTEXT, 42L);
		created.blockLightCoords = blockState.emissiveRendering()
				? FULL_BRIGHT : LightCoordsUtil.pack(blockState.getLightEmission(), 0);
		BlockModelRenderState previous = MODEL_CACHE.putIfAbsent(blockState, created);
		return previous == null ? created : previous;
	}

	private static void addLine(
			final VertexConsumer buffer,
			final PoseStack.Pose pose,
			final float x0,
			final float y0,
			final float z0,
			final float x1,
			final float y1,
			final float z1,
			final int color,
			final float width) {
		addLineVertex(buffer, pose, x0, y0, z0, color, width);
		addLineVertex(buffer, pose, x1, y1, z1, color, width);
	}

	private static void addLineVertex(
			final VertexConsumer buffer,
			final PoseStack.Pose pose,
			final float x,
			final float y,
			final float z,
			final int color,
			final float width) {
		buffer.addVertex(pose, x, y, z)
				.setColor(color)
				.setNormal(pose, 0.0F, 1.0F, 0.0F)
				.setLineWidth(width);
	}

	@Override
	public void close() {
		try {
			super.close();
		} finally {
			this.perspectiveProjectionBuffer.close();
		}
	}

	@Override
	protected float getTranslateY(final int height, final int guiScale) {
		return height / 2.0F;
	}

	@Override
	protected String getTextureLabel() {
		return "snowberry block preview";
	}
}
