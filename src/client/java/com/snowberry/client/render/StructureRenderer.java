package com.snowberry.client.render;

import com.snowberry.client.search.Match;
import com.snowberry.client.search.MatchKey;
import com.snowberry.client.search.SearchManager;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

public final class StructureRenderer {
	private StructureRenderer() {
	}

	public static void register(SearchManager search) {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
			SearchManager.RenderData data = search.renderData();
			if (!data.enabled() || data.matches().isEmpty()) {
				return;
			}
			Vec3 camera = context.levelState().cameraRenderState.pos;
			if (camera == null) {
				return;
			}
			double maxDistanceSquared = data.renderRange() * data.renderRange();
			var hidden = data.hiddenMatches();
			try (Gizmos.TemporaryCollection ignored = context.levelRenderer().collectPerFrameRenderThreadGizmos()) {
				for (Match match : data.matches()) {
					if (hidden.contains(MatchKey.of(match))) {
						continue;
					}
					if (match.box().getCenter().distanceToSqr(camera) > maxDistanceSquared) {
						continue;
					}
					GizmoProperties properties = Gizmos.cuboid(match.box(), GizmoStyle.stroke(match.preset().color, data.lineWidth()));
					if (data.throughWalls()) {
						properties.setAlwaysOnTop();
					}
				}
			}
		});
	}
}
