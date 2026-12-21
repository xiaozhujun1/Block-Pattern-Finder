package com.snowberry.client.render.preview;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Shared camera math for the perspective preview and for mouse ray picking.
 * The renderer and the screen must use identical formulas so a click lands on
 * the block that is actually drawn under the cursor.
 */
public final class PreviewCamera {
	public static final float FOV_DEGREES = 35.0F;
	public static final float FIT_MARGIN = 0.9F;

	private PreviewCamera() {
	}

	public static float boundingRadius(final int sizeX, final int sizeY, final int sizeZ) {
		return (float) (0.5 * Math.sqrt(
				(double) sizeX * sizeX + (double) sizeY * sizeY + (double) sizeZ * sizeZ));
	}

	public static float cameraDistance(
			final int sizeX, final int sizeY, final int sizeZ, final float aspect, final float zoom) {
		float radius = boundingRadius(sizeX, sizeY, sizeZ);
		float focal = 1.0F / (float) Math.tan(Math.toRadians(FOV_DEGREES) / 2.0F);
		float margin = FIT_MARGIN * Math.min(1.0F, aspect);
		return radius * (float) Math.sqrt(focal * focal + margin * margin) / margin
				/ Math.max(zoom, 0.05F);
	}

	public static float worldUnitsPerPixel(
			final int sizeX,
			final int sizeY,
			final int sizeZ,
			final float aspect,
			final float zoom,
			final float viewportHeight) {
		float distance = cameraDistance(sizeX, sizeY, sizeZ, aspect, zoom);
		float focal = 1.0F / (float) Math.tan(Math.toRadians(FOV_DEGREES) / 2.0F);
		return 2.0F * distance / (focal * Math.max(1.0F, viewportHeight));
	}

	public record Ray(Vec3 origin, Vec3 direction) {
	}

	public record Basis(Vec3 right, Vec3 up) {
	}

	/**
	 * World-space right/up vectors of the current orbit orientation. Panning
	 * moves the view target along these vectors, keeping the orientation fixed.
	 */
	public static Basis cameraBasis(final float yawDegrees, final float pitchDegrees) {
		Matrix4f viewRotation = new Matrix4f().rotationX((float) Math.toRadians(pitchDegrees));
		viewRotation.mul(new Matrix4f().rotationY((float) Math.toRadians(yawDegrees)));
		Matrix4f inverse = viewRotation.invert();
		Vector3f right = inverse.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F));
		Vector3f up = inverse.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F));
		return new Basis(
				new Vec3(right.x, right.y, right.z),
				new Vec3(up.x, up.y, up.z));
	}

	/**
	 * Creates a world-space ray from a GUI position inside the preview viewport.
	 */
	public static Ray rayFromViewport(
			final float centerX,
			final float centerY,
			final float centerZ,
			final int sizeX,
			final int sizeY,
			final int sizeZ,
			final float yawDegrees,
			final float pitchDegrees,
			final float zoom,
			final float viewportX0,
			final float viewportY0,
			final float viewportX1,
			final float viewportY1,
			final double mouseX,
			final double mouseY) {
		float width = Math.max(1.0F, viewportX1 - viewportX0);
		float height = Math.max(1.0F, viewportY1 - viewportY0);
		float aspect = width / height;
		float focal = 1.0F / (float) Math.tan(Math.toRadians(FOV_DEGREES) / 2.0F);
		float ndcX = 2.0F * (float) (mouseX - viewportX0) / width - 1.0F;
		// The preview camera uses the standard Y-up perspective projection.
		float ndcY = 1.0F - 2.0F * (float) (mouseY - viewportY0) / height;
		float distance = cameraDistance(sizeX, sizeY, sizeZ, aspect, zoom);

		Matrix4f viewRotation = new Matrix4f().rotationX((float) Math.toRadians(pitchDegrees));
		viewRotation.mul(new Matrix4f().rotationY((float) Math.toRadians(yawDegrees)));
		Matrix4f inverse = viewRotation.invert();

		Vector3f originOffset = new Vector3f(0.0F, 0.0F, distance);
		inverse.transformDirection(originOffset);
		Vector3f viewDirection = new Vector3f(ndcX * aspect / focal, ndcY / focal, -1.0F);
		inverse.transformDirection(viewDirection);
		viewDirection.normalize();

		Vec3 origin = new Vec3(
				centerX + originOffset.x,
				centerY + originOffset.y,
				centerZ + originOffset.z);
		Vec3 direction = new Vec3(viewDirection.x, viewDirection.y, viewDirection.z);
		return new Ray(origin, direction);
	}
}
