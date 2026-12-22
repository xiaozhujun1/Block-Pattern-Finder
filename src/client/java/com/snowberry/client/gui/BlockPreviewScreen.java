package com.snowberry.client.gui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.IntFunction;

import com.snowberry.client.SnowberryClient;
import com.snowberry.client.config.ConfigManager;
import com.snowberry.client.config.SnowberryConfig;
import com.snowberry.client.render.preview.BlockPreviewRenderState;
import com.snowberry.client.render.preview.PreviewBlock;
import com.snowberry.client.render.preview.PreviewCamera;
import com.snowberry.client.render.preview.PreviewFaceOverlay;
import com.snowberry.client.render.preview.PreviewGroundGrid;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Interactive 3D preview/editor of a working preset. The preset's entries are
 * edited in memory here and are returned to the preset editor when the screen
 * closes; nothing is written to disk until the editor saves.
 */
public final class BlockPreviewScreen extends Screen implements BlockPickerScreen.PreviewTarget {
	private static final float DEFAULT_YAW = 35.0F;
	private static final float DEFAULT_PITCH = 25.0F;
	private static final float MIN_ZOOM = 0.4F;
	private static final float MAX_ZOOM = 3.0F;
	private static final float ROTATE_SPEED = 0.6F;
	private static final double CLICK_DRAG_THRESHOLD = 3.0;
	private static final int MAX_HISTORY = 64;

	private final SnowberryConfig.Preset working;
	private final @Nullable IntFunction<Screen> returnScreen;
	private final @Nullable PresetEditSession session;

	private List<PreviewBlock> blocks = List.of();
	private Map<Integer, List<PreviewBlock>> blocksByLayer = Map.of();
	private List<Integer> layerYs = List.of();
	private Map<Long, Integer> entryIndexByPos = Map.of();
	private @Nullable BlockPos anchor;
	private int sizeX = 1;
	private int sizeY = 1;
	private int sizeZ = 1;
	private int minBlockY;
	private float centerX;
	private float centerY;
	private float centerZ;
	private float viewCenterX;
	private float viewCenterY;
	private float viewCenterZ;
	private int viewSizeX = 1;
	private int viewSizeY = 1;
	private int viewSizeZ = 1;

	private float yaw = DEFAULT_YAW;
	private float pitch = DEFAULT_PITCH;
	private float zoom = 1.0F;
	private float panX;
	private float panY;
	private float panZ;
	private boolean rotating;
	private boolean dragged;
	private double pressX;
	private double pressY;
	private boolean panning;
	private boolean panDragged;
	private double panPressX;
	private double panPressY;
	private double mouseX = -1.0;
	private double mouseY = -1.0;
	private @Nullable PreviewFaceOverlay hoveredFace;
	private @Nullable Integer selectedY;
	private int selectedEntryIndex = -1;
	private MouseMode mouseMode = MouseMode.PLACE;
	private String currentPlacementBlockId;
	private @Nullable PickerAction pendingPickerAction;
	private final Deque<HistoryState> undoStack = new ArrayDeque<>();
	private final Deque<HistoryState> redoStack = new ArrayDeque<>();

	private int contentLeft;
	private int contentWidth;
	private int panelX0;
	private int panelY0;
	private int panelX1;
	private int panelY1;
	private int viewportX0;
	private int viewportY0;
	private int viewportX1;
	private int viewportY1;
	private int sidebarX;
	private int sidebarWidth;
	private int recentRowY = -1;

	private @Nullable Button layerButton;
	private @Nullable Button modeButton;
	private @Nullable Button blockButton;
	private @Nullable Button replaceButton;
	private @Nullable Button removeButton;
	private @Nullable Button anchorButton;
	private @Nullable Button undoButton;
	private @Nullable Button redoButton;

	private enum MouseMode {
		SELECT,
		PLACE
	}

	private enum PickerAction {
		CHOOSE_BLOCK,
		REPLACE
	}

	private record HistoryState(
			List<SnowberryConfig.Entry> entries,
			int anchorEntry,
			int selectedEntryIndex) {
	}

	private record PickResult(PreviewBlock block, double t, int normalX, int normalY, int normalZ) {
		BlockPos blockPos() {
			return new BlockPos(block.x(), block.y(), block.z());
		}

		BlockPos targetPos() {
			return new BlockPos(block.x() + normalX, block.y() + normalY, block.z() + normalZ);
		}
	}

	public BlockPreviewScreen(
			final SnowberryConfig.Preset working,
			final @Nullable IntFunction<Screen> returnScreen) {
		this(working, returnScreen, null);
	}

	public BlockPreviewScreen(final PresetEditSession session) {
		this(session.working(), null, session);
	}

	private BlockPreviewScreen(
			final SnowberryConfig.Preset working,
			final @Nullable IntFunction<Screen> returnScreen,
			final @Nullable PresetEditSession session) {
		super(Component.translatable("snowberry.preview.title"));
		this.working = working;
		if (this.working.entries == null) {
			this.working.entries = new ArrayList<>();
		}
		this.returnScreen = returnScreen;
		this.session = session;
		this.currentPlacementBlockId = defaultPlacementBlockId();
		this.rebuildScene();
		this.loadViewState();
	}

	private void rebuildScene() {
		List<SnowberryConfig.Entry> entries = working.entries;
		Map<Long, PreviewBlock> unique = new LinkedHashMap<>();
		Map<Long, Integer> indices = new LinkedHashMap<>();
		for (int i = 0; i < entries.size(); i++) {
			SnowberryConfig.Entry entry = entries.get(i);
			if (entry == null) {
				continue;
			}
			Identifier blockId = Identifier.tryParse(entry.block == null ? "" : entry.block);
			if (blockId == null || !BuiltInRegistries.BLOCK.containsKey(blockId)) {
				continue;
			}
			BlockState state = BuiltInRegistries.BLOCK.getValue(blockId).defaultBlockState();
			if (state.isAir()) {
				continue;
			}
			long key = BlockPos.asLong(entry.x, entry.y, entry.z);
			unique.put(key, new PreviewBlock(state, entry.x, entry.y, entry.z));
			indices.put(key, i);
		}
		blocks = List.copyOf(unique.values());
		entryIndexByPos = Map.copyOf(indices);

		Map<Integer, List<PreviewBlock>> grouped = new TreeMap<>();
		for (PreviewBlock block : blocks) {
			grouped.computeIfAbsent(block.y(), y -> new ArrayList<>()).add(block);
		}
		Map<Integer, List<PreviewBlock>> immutableGroups = new HashMap<>();
		for (Map.Entry<Integer, List<PreviewBlock>> entry : grouped.entrySet()) {
			immutableGroups.put(entry.getKey(), List.copyOf(entry.getValue()));
		}
		blocksByLayer = Map.copyOf(immutableGroups);
		layerYs = List.copyOf(grouped.keySet());
		if (selectedY != null && !layerYs.contains(selectedY)) {
			selectedY = null;
		}

		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		int maxZ = Integer.MIN_VALUE;
		for (PreviewBlock block : blocks) {
			minX = Math.min(minX, block.x());
			minY = Math.min(minY, block.y());
			minZ = Math.min(minZ, block.z());
			maxX = Math.max(maxX, block.x());
			maxY = Math.max(maxY, block.y());
			maxZ = Math.max(maxZ, block.z());
		}
		if (blocks.isEmpty()) {
			sizeX = 1;
			sizeY = 1;
			sizeZ = 1;
			minBlockY = 0;
			centerX = 0.0F;
			centerY = 0.0F;
			centerZ = 0.0F;
		} else {
			sizeX = maxX - minX + 1;
			sizeY = maxY - minY + 1;
			sizeZ = maxZ - minZ + 1;
			minBlockY = minY;
			centerX = (minX + maxX + 1) * 0.5F;
			centerY = (minY + maxY + 1) * 0.5F;
			centerZ = (minZ + maxZ + 1) * 0.5F;
		}

		BlockPos foundAnchor = null;
		int anchorIndex = working.anchorEntry;
		if (anchorIndex >= 0 && anchorIndex < entries.size()) {
			SnowberryConfig.Entry anchorEntry = entries.get(anchorIndex);
			if (anchorEntry != null) {
				Identifier anchorBlockId = Identifier.tryParse(anchorEntry.block == null ? "" : anchorEntry.block);
				if (anchorBlockId != null && BuiltInRegistries.BLOCK.containsKey(anchorBlockId)
						&& !BuiltInRegistries.BLOCK.getValue(anchorBlockId).defaultBlockState().isAir()) {
					long anchorKey = BlockPos.asLong(anchorEntry.x, anchorEntry.y, anchorEntry.z);
					if (entryIndexByPos.containsKey(anchorKey)) {
						foundAnchor = new BlockPos(anchorEntry.x, anchorEntry.y, anchorEntry.z);
					}
				}
			}
		}
		anchor = foundAnchor;

		if (selectedEntryIndex >= 0) {
			if (!hasSelection()) {
				selectedEntryIndex = -1;
			} else {
				SnowberryConfig.Entry selected = entries.get(selectedEntryIndex);
				if (!entryIndexByPos.containsKey(BlockPos.asLong(selected.x, selected.y, selected.z))) {
					selectedEntryIndex = -1;
				}
			}
		}
	}

	private List<PreviewBlock> visibleBlocks() {
		return selectedY == null ? blocks : blocksByLayer.getOrDefault(selectedY, List.of());
	}

	private boolean anchorVisible() {
		return anchor != null && (selectedY == null || selectedY == anchor.getY());
	}

	private boolean hasSelection() {
		return selectedEntryIndex >= 0
				&& selectedEntryIndex < working.entries.size()
				&& working.entries.get(selectedEntryIndex) != null;
	}

	private @Nullable BlockPos selectedBlockPosForRender() {
		if (!hasSelection()) {
			return null;
		}
		SnowberryConfig.Entry entry = working.entries.get(selectedEntryIndex);
		BlockPos pos = new BlockPos(entry.x, entry.y, entry.z);
		if (selectedY != null && selectedY != entry.y) {
			return null;
		}
		if (!entryIndexByPos.containsKey(pos.asLong())) {
			return null;
		}
		return pos;
	}

	@Override
	protected void init() {
		contentWidth = Math.min(460, Math.max(240, width - 24));
		contentLeft = (width - contentWidth) / 2;
		if (session != null) {
			addRenderableWidget(new SnowberryButton(contentLeft, 4, 100, 20,
					Component.translatable("snowberry.button.classic_editor"), button -> openClassicEditor()));
			addRenderableWidget(new SnowberryButton(contentLeft + contentWidth - 100, 4, 100, 20,
					Component.translatable("snowberry.button.preset_info"), button -> openPresetInfo()));
		}
		panelX0 = contentLeft;
		panelX1 = contentLeft + contentWidth;
		panelY0 = 34;
		panelY1 = Math.max(panelY0 + 40, height - 34);

		sidebarWidth = Math.min(120, Math.max(84, contentWidth / 3));
		sidebarX = panelX1 - 2 - sidebarWidth;
		int margin = 2;
		int gap = 6;
		viewportX0 = panelX0 + margin;
		viewportX1 = sidebarX - gap;
		viewportY0 = panelY0 + margin;
		viewportY1 = panelY1 - margin;

		int buttonY = panelY0 + 4;
		modeButton = addSidebarButton(modeButtonLabel(), buttonY, button -> toggleMouseMode());
		buttonY += 20;
		BlockIconButton placementButton = new BlockIconButton(
				sidebarX, buttonY, sidebarWidth, 18,
				Identifier.tryParse(currentPlacementBlockId),
				blockButtonLabel(),
				currentPlacementBlockName(),
				Component.literal(currentPlacementBlockName() + "\n" + currentPlacementBlockId),
				button -> openBlockPicker(),
				false,
				false);
		addRenderableWidget(placementButton);
		blockButton = placementButton;
		buttonY += 20;
		recentRowY = -1;
		List<Identifier> recentBlocks = recentPlacementBlocks();
		if (!recentBlocks.isEmpty() && addRecentButtons(recentBlocks, buttonY)) {
			recentRowY = buttonY;
			buttonY += 20;
		}
		replaceButton = addSidebarButton(Component.translatable("snowberry.button.replace"),
				buttonY, button -> openReplacePicker());
		buttonY += 20;
		removeButton = addSidebarButton(Component.translatable("snowberry.button.remove"),
				buttonY, button -> removeSelected());
		buttonY += 20;
		anchorButton = addSidebarButton(Component.translatable("snowberry.button.set_anchor"),
				buttonY, button -> setAnchorSelected());
		buttonY += 20;
		undoButton = addSidebarButton(Component.translatable("snowberry.button.undo"),
				buttonY, button -> undo());
		buttonY += 20;
		redoButton = addSidebarButton(Component.translatable("snowberry.button.redo"),
				buttonY, button -> redo());

		int bottomY = height - 28;
		int resetWidth = 78;
		int doneWidth = 62;
		int bottomGap = 4;
		addRenderableWidget(new SnowberryButton(contentLeft, bottomY, resetWidth, 20,
				Component.translatable("snowberry.button.reset_view"), button -> resetView()));
		layerButton = null;
		if (!layerYs.isEmpty()) {
			int available = contentWidth - resetWidth - doneWidth - bottomGap * 2;
			int layerWidth = Math.min(140, Math.max(60, available));
			int layerX = contentLeft + resetWidth + bottomGap + Math.max(0, (available - layerWidth) / 2);
			layerButton = new SnowberryButton(layerX, bottomY, layerWidth, 20,
					layerLabel(), button -> cycleLayer());
			addRenderableWidget(layerButton);
		}
		addRenderableWidget(new SnowberryButton(contentLeft + contentWidth - doneWidth, bottomY, doneWidth, 20,
				Component.translatable("snowberry.button.done"), button -> this.saveAndExit(),
				SnowberryButton.Style.PRIMARY));
		refreshEditButtons();
	}

	private Button addSidebarButton(final Component label, final int y, final Button.OnPress press) {
		return addSidebarButton(label, y, press, null);
	}

	private Button addSidebarButton(
			final Component label,
			final int y,
			final Button.OnPress press,
			final @Nullable Component tooltip) {
		Button button = new SnowberryButton(sidebarX, y, sidebarWidth, 18, label, press,
				SnowberryButton.Style.NORMAL, tooltip);
		addRenderableWidget(button);
		return button;
	}

	private List<Identifier> recentPlacementBlocks() {
		List<Identifier> result = new ArrayList<>();
		if (SnowberryClient.config == null || SnowberryClient.config.recentBlocks == null) {
			return result;
		}
		Set<Identifier> seen = new HashSet<>();
		for (String recent : SnowberryClient.config.recentBlocks) {
			Identifier id = Identifier.tryParse(recent);
			if (id != null && isPlaceableBlock(id) && seen.add(id)) {
				result.add(id);
			}
		}
		return result;
	}

	private boolean addRecentButtons(final List<Identifier> recentBlocks, final int rowY) {
		Component label = Component.translatable("snowberry.preview.recent");
		int labelWidth = font.width(label);
		int buttonSize = 18;
		int gap = 2;
		int originX = sidebarX + labelWidth + 4;
		int available = sidebarX + sidebarWidth - originX;
		int count = Math.min(4, Math.min(recentBlocks.size(),
				Math.max(0, (available + gap) / (buttonSize + gap))));
		if (count <= 0) {
			return false;
		}
		for (int i = 0; i < count; i++) {
			Identifier blockId = recentBlocks.get(i);
			Block block = BuiltInRegistries.BLOCK.getValue(blockId);
			String name = block == null ? blockId.toString() : block.getName().getString();
			int x = originX + i * (buttonSize + gap);
			boolean selected = blockId.toString().equals(currentPlacementBlockId);
			addRenderableWidget(new BlockQuickButton(x, rowY, buttonSize, blockId,
					Component.translatable("snowberry.preview.recent_block", name),
					name,
					Component.literal(name + "\n" + blockId),
					button -> selectRecentPlacementBlock(blockId),
					selected));
		}
		return true;
	}

	private void selectRecentPlacementBlock(final Identifier blockId) {
		if (!isPlaceableBlock(blockId)) {
			return;
		}
		currentPlacementBlockId = blockId.toString();
		SnowberryClient.rememberRecentBlock(currentPlacementBlockId);
		ConfigManager.save(SnowberryClient.config);
		this.rebuildWidgets();
	}

	private Component modeButtonLabel() {
		return Component.translatable(mouseMode == MouseMode.PLACE
				? "snowberry.button.mode_place" : "snowberry.button.mode_select");
	}

	private void refreshEditButtons() {
		boolean selected = hasSelection();
		if (replaceButton != null) {
			replaceButton.active = selected;
		}
		if (removeButton != null) {
			removeButton.active = selected;
		}
		if (anchorButton != null) {
			anchorButton.active = selected && working.anchorEntry != selectedEntryIndex;
		}
		if (modeButton != null) {
			modeButton.setMessage(modeButtonLabel());
		}
		if (blockButton != null) {
			blockButton.setMessage(blockButtonLabel());
		}
		if (undoButton != null) {
			undoButton.active = !undoStack.isEmpty();
		}
		if (redoButton != null) {
			redoButton.active = !redoStack.isEmpty();
		}
	}

	@Override
	public void extractRenderState(final GuiGraphicsExtractor graphics) {
		graphics.fill(panelX0 - 2, panelY0 - 2, panelX1 + 2, panelY1 + 2, SnowberryTheme.PANEL_BORDER);
		graphics.fill(panelX0, panelY0, panelX1, panelY1, 0xFF0F141A);
		graphics.fill(sidebarX - 3, panelY0 + 2, sidebarX - 2, panelY1 - 2, 0xFF2A333D);
		if (recentRowY >= 0) {
			graphics.text(font, Component.translatable("snowberry.preview.recent"), sidebarX,
					recentRowY + (18 - font.lineHeight) / 2, SnowberryTheme.TEXT_SECONDARY);
		}

		int titleMaxWidth = contentWidth - (session != null ? 220 : 0);
		String headerTitle = SnowberryTheme.trimToWidth(font, headerTitle().getString(),
				Math.max(40, titleMaxWidth));
		graphics.centeredText(font, Component.literal(headerTitle), width / 2, 8, SnowberryTheme.TEXT_PRIMARY);
		MutableComponent info = Component.empty()
				.append(Component.translatable("snowberry.preview.info", blocks.size(), sizeX, sizeY, sizeZ));
		if (anchor != null) {
			info.append(Component.translatable("snowberry.preview.anchor_info",
					anchor.getX(), anchor.getY(), anchor.getZ()));
		}
		graphics.centeredText(font, info, width / 2, 22, SnowberryTheme.TEXT_SECONDARY);

		super.extractRenderState(graphics);

		if (this.minecraft.mouseHandler != null) {
			mouseX = this.minecraft.mouseHandler.getScaledXPos(this.minecraft.getWindow());
			mouseY = this.minecraft.mouseHandler.getScaledYPos(this.minecraft.getWindow());
		}
		hoveredFace = computeHoveredFace();
		PreviewGroundGrid groundGrid = currentGroundGrid();
		if (blocks.isEmpty() && groundGrid == null) {
			graphics.centeredText(font, Component.translatable("snowberry.preview.empty"),
					(viewportX0 + viewportX1) / 2, (viewportY0 + viewportY1) / 2, 0xFFAAAAAA);
		} else {
			BlockPos visibleAnchor = anchorVisible() ? anchor : null;
			int faceOverlayColor = ConfigManager.parseFaceOverlayColor(
					SnowberryClient.config.settings.faceOverlayColor);
			graphics.guiRenderState.addPicturesInPictureState(new BlockPreviewRenderState(
					visibleBlocks(), viewSizeX, viewSizeY, viewSizeZ, visibleAnchor, selectedBlockPosForRender(),
					groundGrid, hoveredFace, faceOverlayColor, yaw, pitch, zoom,
					viewCenterX, viewCenterY, viewCenterZ, panX, panY, panZ,
					viewportX0, viewportY0, viewportX1, viewportY1, null));
		}
	}

	@Override
	protected void repositionElements() {
		this.rebuildWidgets();
	}

	@Override
	public void removed() {
		super.removed();
		rotating = false;
		dragged = false;
		panning = false;
		panDragged = false;
		saveViewState();
	}

	@Override
	public void mouseMoved(final double x, final double y) {
		mouseX = x;
		mouseY = y;
		super.mouseMoved(x, y);
	}

	@Override
	public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
		mouseX = event.x();
		mouseY = event.y();
		if (isInsideViewport(event.x(), event.y())) {
			if (event.isLeftMouse()) {
				rotating = true;
				dragged = false;
				pressX = event.x();
				pressY = event.y();
				return true;
			}
			if (event.isRightMouse()) {
				panning = true;
				panDragged = false;
				panPressX = event.x();
				panPressY = event.y();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(final MouseButtonEvent event, final double dx, final double dy) {
		mouseX = event.x();
		mouseY = event.y();
		if (rotating && event.isLeftMouse()) {
			if (!dragged && (Math.abs(event.x() - pressX) > CLICK_DRAG_THRESHOLD
					|| Math.abs(event.y() - pressY) > CLICK_DRAG_THRESHOLD)) {
				dragged = true;
			}
			if (dragged) {
				yaw = normalize(yaw + (float) dx * ROTATE_SPEED);
				pitch = Math.max(-80.0F, Math.min(80.0F, pitch + (float) dy * ROTATE_SPEED));
			}
			return true;
		}
		if (panning && event.isRightMouse()) {
			if (!panDragged && (Math.abs(event.x() - panPressX) > CLICK_DRAG_THRESHOLD
					|| Math.abs(event.y() - panPressY) > CLICK_DRAG_THRESHOLD)) {
				panDragged = true;
			}
			if (panDragged) {
				panView(dx, dy);
			}
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(final MouseButtonEvent event) {
		mouseX = event.x();
		mouseY = event.y();
		if (rotating && event.isLeftMouse()) {
			boolean click = !dragged;
			rotating = false;
			dragged = false;
			if (click && isInsideViewport(event.x(), event.y())) {
				handleViewportLeftClick(event.x(), event.y());
			}
			return true;
		}
		if (panning && event.isRightMouse()) {
			boolean click = !panDragged;
			panning = false;
			panDragged = false;
			if (click && isInsideViewport(event.x(), event.y())) {
				handleViewportRightClick(event.x(), event.y());
			}
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(final double x, final double y, final double scrollX, final double scrollY) {
		mouseX = x;
		mouseY = y;
		if (isInsideViewport(x, y)) {
			zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * (float) Math.pow(1.1, scrollY)));
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(final KeyEvent event) {
		if (event.hasControlDownWithQuirk() && !event.hasAltDown()) {
			if (event.shortcutKey() == InputConstants.KEYCODE_Z) {
				if (event.hasShiftDown()) {
					redo();
				} else {
					undo();
				}
				return true;
			}
			if (event.shortcutKey() == InputConstants.KEYCODE_Y) {
				redo();
				return true;
			}
		}
		if (!event.hasAltDown()
				&& (event.input() == InputConstants.KEY_DELETE || event.input() == InputConstants.KEY_BACKSPACE)) {
			if (hasSelection()) {
				removeSelected();
				return true;
			}
		}
		return super.keyPressed(event);
	}

	private boolean isInsideViewport(final double x, final double y) {
		return x >= viewportX0 && x < viewportX1 && y >= viewportY0 && y < viewportY1;
	}

	private @Nullable PreviewGroundGrid currentGroundGrid() {
		if (mouseMode != MouseMode.PLACE) {
			return null;
		}
		int groundY = selectedY != null ? selectedY : (blocks.isEmpty() ? 0 : minBlockY);
		int centerCellX = (int) Math.floor(centerX);
		int centerCellZ = (int) Math.floor(centerZ);
		int half = Math.max(3, Math.min(24,
				Math.max((sizeX + 1) / 2 + 2, (sizeZ + 1) / 2 + 2)));
		return new PreviewGroundGrid(groundY,
				centerCellX - half, centerCellX + half,
				centerCellZ - half, centerCellZ + half);
	}

	private @Nullable PreviewFaceOverlay computeHoveredFace() {
		if (mouseMode != MouseMode.PLACE || !isInsideViewport(mouseX, mouseY)) {
			return null;
		}
		PreviewCamera.Ray ray = rayAt(mouseX, mouseY);
		PickResult hit = pickBlock(ray);
		if (hit != null) {
			boolean placeable = !entryIndexByPos.containsKey(hit.targetPos().asLong());
			return new PreviewFaceOverlay(
					hit.block.x(), hit.block.y(), hit.block.z(),
					hit.normalX(), hit.normalY(), hit.normalZ(), placeable);
		}
		BlockPos groundCell = pickGroundCell(ray);
		if (groundCell == null) {
			return null;
		}
		boolean placeable = !entryIndexByPos.containsKey(groundCell.asLong());
		// Render the ground cell overlay as the top face of the cell below it.
		return new PreviewFaceOverlay(
				groundCell.getX(), groundCell.getY() - 1, groundCell.getZ(),
				0, 1, 0, placeable);
	}

	private void panView(final double dx, final double dy) {
		float viewportHeight = Math.max(1.0F, viewportY1 - viewportY0);
		float aspect = Math.max(1.0F, viewportX1 - viewportX0) / viewportHeight;
		float worldPerPixel = PreviewCamera.worldUnitsPerPixel(
				viewSizeX, viewSizeY, viewSizeZ, aspect, zoom, viewportHeight);
		PreviewCamera.Basis basis = PreviewCamera.cameraBasis(yaw, pitch);
		panX += (float) ((-dx * basis.right().x() + dy * basis.up().x()) * worldPerPixel);
		panY += (float) ((-dx * basis.right().y() + dy * basis.up().y()) * worldPerPixel);
		panZ += (float) ((-dx * basis.right().z() + dy * basis.up().z()) * worldPerPixel);
	}

	private void handleViewportLeftClick(final double clickX, final double clickY) {
		PreviewCamera.Ray ray = rayAt(clickX, clickY);
		PickResult hit = pickBlock(ray);
		if (mouseMode == MouseMode.PLACE) {
			if (hit != null) {
				Integer entryIndex = entryIndexByPos.get(hit.blockPos().asLong());
				if (entryIndex != null) {
					removeEntry(entryIndex);
				}
			}
			return;
		}
		if (hit == null) {
			if (selectedEntryIndex != -1) {
				selectedEntryIndex = -1;
				refreshEditButtons();
			}
			return;
		}
		Integer entryIndex = entryIndexByPos.get(hit.blockPos().asLong());
		if (entryIndex != null) {
			selectedEntryIndex = entryIndex;
			refreshEditButtons();
		}
	}

	private void handleViewportRightClick(final double clickX, final double clickY) {
		if (mouseMode != MouseMode.PLACE) {
			return;
		}
		PreviewCamera.Ray ray = rayAt(clickX, clickY);
		PickResult hit = pickBlock(ray);
		BlockPos target = hit != null ? hit.targetPos() : pickGround(ray);
		if (target != null && !entryIndexByPos.containsKey(target.asLong())) {
			placeBlockAt(target);
		}
	}

	private void placeBlockAt(final BlockPos target) {
		Identifier blockId = Identifier.tryParse(currentPlacementBlockId);
		if (blockId == null || !isPlaceableBlock(blockId)) {
			return;
		}
		pushUndo();
		SnowberryConfig.Entry entry = new SnowberryConfig.Entry();
		entry.x = target.getX();
		entry.y = target.getY();
		entry.z = target.getZ();
		entry.block = blockId.toString();
		working.entries.add(entry);
		selectedEntryIndex = working.entries.size() - 1;
		if (selectedY != null && selectedY != target.getY()) {
			selectedY = null;
		}
		rebuildScene();
		this.rebuildWidgets();
	}

	private PreviewCamera.Ray rayAt(final double mouseX, final double mouseY) {
		return PreviewCamera.rayFromViewport(
				viewCenterX + panX, viewCenterY + panY, viewCenterZ + panZ,
				viewSizeX, viewSizeY, viewSizeZ, yaw, pitch, zoom,
				viewportX0, viewportY0, viewportX1, viewportY1, mouseX, mouseY);
	}

	private @Nullable PickResult pickBlock(final PreviewCamera.Ray ray) {
		Vec3 origin = ray.origin();
		Vec3 direction = ray.direction();
		PickResult best = null;
		double bestT = Double.POSITIVE_INFINITY;
		for (PreviewBlock block : visibleBlocks()) {
			PickResult hit = intersect(origin, direction, block);
			if (hit != null && hit.t() < bestT) {
				bestT = hit.t();
				best = hit;
			}
		}
		return best;
	}

	private @Nullable BlockPos pickGround(final PreviewCamera.Ray ray) {
		BlockPos target = pickGroundCell(ray);
		return target != null && !entryIndexByPos.containsKey(target.asLong()) ? target : null;
	}

	private @Nullable BlockPos pickGroundCell(final PreviewCamera.Ray ray) {
		PreviewGroundGrid grid = currentGroundGrid();
		if (grid == null) {
			return null;
		}
		Vec3 origin = ray.origin();
		Vec3 direction = ray.direction();
		if (Math.abs(direction.y) < 1.0E-9) {
			return null;
		}
		double t = (grid.y() - origin.y) / direction.y;
		if (t <= 0.0) {
			return null;
		}
		int cellX = (int) Math.floor(origin.x + direction.x * t);
		int cellZ = (int) Math.floor(origin.z + direction.z * t);
		if (cellX < grid.minX() || cellX >= grid.maxX()
				|| cellZ < grid.minZ() || cellZ >= grid.maxZ()) {
			return null;
		}
		return new BlockPos(cellX, grid.y(), cellZ);
	}

	private static @Nullable PickResult intersect(final Vec3 origin, final Vec3 direction, final PreviewBlock block) {
		double[] x = slab(origin.x, direction.x, block.x(), block.x() + 1.0);
		double[] y = slab(origin.y, direction.y, block.y(), block.y() + 1.0);
		double[] z = slab(origin.z, direction.z, block.z(), block.z() + 1.0);
		if (x == null || y == null || z == null) {
			return null;
		}
		double tNear = Math.max(x[0], Math.max(y[0], z[0]));
		double tFar = Math.min(x[1], Math.min(y[1], z[1]));
		if (tNear < 0.0 || tNear > tFar) {
			return null;
		}
		int normalX = 0;
		int normalY = 0;
		int normalZ = 0;
		if (x[0] >= y[0] && x[0] >= z[0]) {
			normalX = direction.x > 0.0 ? -1 : 1;
		} else if (y[0] >= z[0]) {
			normalY = direction.y > 0.0 ? -1 : 1;
		} else {
			normalZ = direction.z > 0.0 ? -1 : 1;
		}
		return new PickResult(block, tNear, normalX, normalY, normalZ);
	}

	private static @Nullable double[] slab(final double origin, final double direction, final double min, final double max) {
		if (Math.abs(direction) < 1.0E-9) {
			if (origin < min || origin > max) {
				return null;
			}
			return new double[] { Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY };
		}
		double t1 = (min - origin) / direction;
		double t2 = (max - origin) / direction;
		return t1 <= t2 ? new double[] { t1, t2 } : new double[] { t2, t1 };
	}

	private void openBlockPicker() {
		pendingPickerAction = PickerAction.CHOOSE_BLOCK;
		openPicker();
	}

	private void openReplacePicker() {
		if (!hasSelection()) {
			return;
		}
		pendingPickerAction = PickerAction.REPLACE;
		openPicker();
	}

	private void openPicker() {
		rotating = false;
		dragged = false;
		panning = false;
		panDragged = false;
		refreshEditButtons();
		this.minecraft.gui.setScreen(new BlockPickerScreen(this));
	}

	private void toggleMouseMode() {
		mouseMode = mouseMode == MouseMode.SELECT ? MouseMode.PLACE : MouseMode.SELECT;
		refreshEditButtons();
	}

	@Override
	public Screen returnToPreview() {
		pendingPickerAction = null;
		return this;
	}

	@Override
	public @Nullable Identifier currentBlock() {
		if (pendingPickerAction == PickerAction.REPLACE && hasSelection()) {
			SnowberryConfig.Entry entry = working.entries.get(selectedEntryIndex);
			return entry == null || entry.block == null ? null : Identifier.tryParse(entry.block);
		}
		if (pendingPickerAction == PickerAction.CHOOSE_BLOCK) {
			return Identifier.tryParse(currentPlacementBlockId);
		}
		return null;
	}

	@Override
	public void onBlockChosen(final Identifier blockId) {
		PickerAction action = pendingPickerAction;
		pendingPickerAction = null;
		String id = blockId.toString();
		if (action == PickerAction.CHOOSE_BLOCK) {
			if (isPlaceableBlock(blockId)) {
				currentPlacementBlockId = id;
			}
			return;
		}
		if (action == PickerAction.REPLACE && hasSelection()) {
			pushUndo();
			working.entries.get(selectedEntryIndex).block = id;
			rebuildScene();
		}
	}

	private void removeSelected() {
		if (hasSelection()) {
			removeEntry(selectedEntryIndex);
		}
	}

	private void removeEntry(final int removed) {
		if (removed < 0 || removed >= working.entries.size()) {
			return;
		}
		pushUndo();
		int oldSelection = selectedEntryIndex;
		working.entries.remove(removed);
		if (working.anchorEntry > removed) {
			working.anchorEntry--;
		} else if (working.anchorEntry == removed) {
			working.anchorEntry = Math.min(removed, working.entries.size() - 1);
		}
		if (working.anchorEntry < 0) {
			working.anchorEntry = 0;
		}
		if (oldSelection == removed) {
			selectedEntryIndex = -1;
		} else if (oldSelection > removed) {
			selectedEntryIndex = oldSelection - 1;
		}
		rebuildScene();
		this.rebuildWidgets();
	}

	private void setAnchorSelected() {
		if (!hasSelection() || working.anchorEntry == selectedEntryIndex) {
			return;
		}
		pushUndo();
		working.anchorEntry = selectedEntryIndex;
		rebuildScene();
		this.rebuildWidgets();
	}

	private void undo() {
		if (undoStack.isEmpty()) {
			return;
		}
		redoStack.push(snapshot());
		if (redoStack.size() > MAX_HISTORY) {
			redoStack.removeLast();
		}
		restoreState(undoStack.pop());
	}

	private void redo() {
		if (redoStack.isEmpty()) {
			return;
		}
		undoStack.push(snapshot());
		if (undoStack.size() > MAX_HISTORY) {
			undoStack.removeLast();
		}
		restoreState(redoStack.pop());
	}

	private void pushUndo() {
		undoStack.push(snapshot());
		if (undoStack.size() > MAX_HISTORY) {
			undoStack.removeLast();
		}
		redoStack.clear();
	}

	private HistoryState snapshot() {
		return new HistoryState(copyEntries(working.entries), working.anchorEntry,
				hasSelection() ? selectedEntryIndex : -1);
	}

	private void restoreState(final HistoryState state) {
		working.entries = new ArrayList<>(copyEntries(state.entries()));
		working.anchorEntry = state.anchorEntry();
		selectedEntryIndex = state.selectedEntryIndex();
		rebuildScene();
		this.rebuildWidgets();
	}

	private static List<SnowberryConfig.Entry> copyEntries(final List<SnowberryConfig.Entry> source) {
		List<SnowberryConfig.Entry> copy = new ArrayList<>(source.size());
		for (SnowberryConfig.Entry sourceEntry : source) {
			if (sourceEntry == null) {
				continue;
			}
			SnowberryConfig.Entry entry = new SnowberryConfig.Entry();
			entry.x = sourceEntry.x;
			entry.y = sourceEntry.y;
			entry.z = sourceEntry.z;
			entry.block = sourceEntry.block;
			copy.add(entry);
		}
		return copy;
	}

	@Override
	public void onClose() {
		int selection = hasSelection() ? selectedEntryIndex : -1;
		if (session != null) {
			if (session.hasUnsavedChanges()) {
				this.minecraft.gui.setScreen(new UnsavedChangesScreen(
						this,
						session::saveChanges,
						error -> this.minecraft.gui.setScreen(
								new PresetEditorScreen(session, 0, error, selection))));
			} else {
				this.minecraft.gui.setScreen(new PresetListScreen());
			}
			return;
		}
		Screen next = returnScreen == null ? null : returnScreen.apply(selection);
		this.minecraft.gui.setScreen(next);
	}

	private void saveAndExit() {
		if (session == null) {
			this.onClose();
			return;
		}
		int selection = hasSelection() ? selectedEntryIndex : -1;
		Component error = session.saveChanges();
		if (error == null) {
			this.minecraft.gui.setScreen(new PresetListScreen());
		} else {
			this.minecraft.gui.setScreen(new PresetEditorScreen(session, 0, error, selection));
		}
	}

	private void openClassicEditor() {
		if (session == null) {
			return;
		}
		int selection = hasSelection() ? selectedEntryIndex : -1;
		this.minecraft.gui.setScreen(new PresetEditorScreen(session, 0, null, selection));
	}

	private void openPresetInfo() {
		if (session == null) {
			return;
		}
		this.minecraft.gui.setScreen(new PresetInfoScreen(this, session));
	}

	private Component headerTitle() {
		String name = working.name == null ? "" : working.name.trim();
		return name.isEmpty() ? Component.translatable("snowberry.preview.title") : Component.literal(name);
	}

	private void cycleLayer() {
		if (layerYs.isEmpty()) {
			selectedY = null;
		} else if (selectedY == null) {
			selectedY = layerYs.getFirst();
		} else {
			int next = layerYs.indexOf(selectedY) + 1;
			selectedY = next >= layerYs.size() ? null : layerYs.get(next);
		}
		if (selectedY != null && hasSelection()
				&& working.entries.get(selectedEntryIndex).y != selectedY) {
			selectedEntryIndex = -1;
		}
		if (layerButton != null) {
			layerButton.setMessage(layerLabel());
		}
		refreshEditButtons();
	}

	private Component layerLabel() {
		return selectedY == null
				? Component.translatable("snowberry.preview.layer_all")
				: Component.translatable("snowberry.preview.layer_y", selectedY);
	}

	private String defaultPlacementBlockId() {
		if (working.entries != null) {
			for (SnowberryConfig.Entry entry : working.entries) {
				if (entry == null) {
					continue;
				}
				Identifier id = Identifier.tryParse(entry.block == null ? "" : entry.block);
				if (id != null && isPlaceableBlock(id)) {
					return id.toString();
				}
			}
		}
		if (SnowberryClient.config != null && SnowberryClient.config.recentBlocks != null) {
			for (String recent : SnowberryClient.config.recentBlocks) {
				Identifier id = Identifier.tryParse(recent);
				if (id != null && isPlaceableBlock(id)) {
					return id.toString();
				}
			}
		}
		return "minecraft:stone";
	}

	private static boolean isPlaceableBlock(final Identifier id) {
		Block block = BuiltInRegistries.BLOCK.getValue(id);
		return block != null && !block.defaultBlockState().isAir();
	}

	private String currentPlacementBlockName() {
		Identifier id = Identifier.tryParse(currentPlacementBlockId);
		if (id != null) {
			Block block = BuiltInRegistries.BLOCK.getValue(id);
			if (block != null) {
				return block.getName().getString();
			}
		}
		return currentPlacementBlockId;
	}

	private Component blockButtonLabel() {
		String name = currentPlacementBlockName();
		int maxWidth = Math.max(0, sidebarWidth - 12);
		Component label = Component.translatable("snowberry.button.choose_block", name);
		if (font != null && font.width(label) > maxWidth) {
			while (name.length() > 1
					&& font.width(Component.translatable("snowberry.button.choose_block", name + "…")) > maxWidth) {
				name = name.substring(0, name.length() - 1);
			}
			label = Component.translatable("snowberry.button.choose_block", name + "…");
		}
		return label;
	}

	private void resetView() {
		yaw = DEFAULT_YAW;
		pitch = DEFAULT_PITCH;
		zoom = 1.0F;
		panX = 0.0F;
		panY = 0.0F;
		panZ = 0.0F;
		captureViewReference();
	}

	private void loadViewState() {
		PreviewViewState view = PreviewViewStore.get(working.id);
		if (view != null) {
			if (Float.isFinite(view.yaw())) {
				yaw = normalize(view.yaw());
			}
			if (Float.isFinite(view.pitch())) {
				pitch = Math.max(-80.0F, Math.min(80.0F, view.pitch()));
			}
			if (Float.isFinite(view.zoom())) {
				zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, view.zoom()));
			}
			if (Float.isFinite(view.panX())) {
				panX = view.panX();
			}
			if (Float.isFinite(view.panY())) {
				panY = view.panY();
			}
			if (Float.isFinite(view.panZ())) {
				panZ = view.panZ();
			}
			if (view.viewSizeX() > 0 && view.viewSizeY() > 0 && view.viewSizeZ() > 0
					&& Float.isFinite(view.viewCenterX())
					&& Float.isFinite(view.viewCenterY())
					&& Float.isFinite(view.viewCenterZ())) {
				viewCenterX = view.viewCenterX();
				viewCenterY = view.viewCenterY();
				viewCenterZ = view.viewCenterZ();
				viewSizeX = view.viewSizeX();
				viewSizeY = view.viewSizeY();
				viewSizeZ = view.viewSizeZ();
				return;
			}
		}
		captureViewReference();
	}

	private void saveViewState() {
		if (working.id == null || working.id.isBlank()) {
			return;
		}
		PreviewViewStore.put(working.id, new PreviewViewState(
				yaw, pitch, zoom, panX, panY, panZ,
				viewCenterX, viewCenterY, viewCenterZ,
				viewSizeX, viewSizeY, viewSizeZ));
	}

	private void captureViewReference() {
		viewCenterX = centerX;
		viewCenterY = centerY;
		viewCenterZ = centerZ;
		viewSizeX = sizeX;
		viewSizeY = sizeY;
		viewSizeZ = sizeZ;
	}

	private static float normalize(final float degrees) {
		float value = degrees % 360.0F;
		return value < 0.0F ? value + 360.0F : value;
	}
}
