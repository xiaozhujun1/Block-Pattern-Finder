package com.snowberry.client.gui;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * Process-local storage for per-preset 3D editor camera state.
 * Nothing here is written to the config file.
 */
public final class PreviewViewStore {
	private static final Map<String, PreviewViewState> STATES = new HashMap<>();

	private PreviewViewStore() {
	}

	public static @Nullable PreviewViewState get(final @Nullable String presetId) {
		if (presetId == null || presetId.isBlank()) {
			return null;
		}
		return STATES.get(presetId);
	}

	public static void put(final String presetId, final PreviewViewState state) {
		if (presetId == null || presetId.isBlank()) {
			return;
		}
		STATES.put(presetId, state);
	}

	public static void rename(final @Nullable String previousId, final @Nullable String newId) {
		if (previousId == null || previousId.isBlank() || newId == null || newId.isBlank()
				|| previousId.equals(newId)) {
			return;
		}
		PreviewViewState state = STATES.remove(previousId);
		if (state != null) {
			STATES.put(newId, state);
		}
	}

	/** Clears all retained states. Intended for tests and client resets. */
	public static void clear() {
		STATES.clear();
	}
}
