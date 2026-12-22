package com.snowberry.client.gui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.snowberry.client.SnowberryClient;
import com.snowberry.client.config.ConfigManager;
import com.snowberry.client.config.SnowberryConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

public final class BlockPickerScreen extends Screen {
	private static final int GRID_START_Y = 60;
	private static final int TILE_WIDTH = 68;
	private static final int TILE_HEIGHT = 44;
	private static final int TILE_GAP = 6;
	private static final int SEARCH_Y = 20;
	private static final int SEARCH_HEIGHT = 19;
	private static final int SEARCH_TEXT_OFFSET = 24;

	private final int presetIndex;
	private final SnowberryConfig.Preset working;
	private final int entryIndex;
	private final int editorPage;
	private final @Nullable PreviewTarget previewTarget;
	private final @Nullable PresetEditSession session;
	private final List<BlockChoice> allChoices = new ArrayList<>();
	private final Map<Identifier, BlockChoice> choiceById = new HashMap<>();
	private final List<BlockChoice> visibleChoices = new ArrayList<>();
	private int scrollRow;
	private int columns = 5;
	private int visibleRows = 3;
	private int totalRows;
	private int maxScrollRow;
	private boolean draggingScrollbar;
	private double scrollbarGrabOffset;
	private int contentLeft;
	private int contentWidth;
	private int panelX0;
	private int panelY0;
	private int panelX1;
	private int panelY1;
	private String query = "";
	private boolean searchDirty;
	private EditBox searchBox;

	private record BlockChoice(Identifier id, String name) {
		String label() {
			String namespace = id.getNamespace();
			String text = name + " (" + namespace + ")";
			return text.length() <= 28 ? text : text.substring(0, 27) + "…";
		}
	}

	public interface PreviewTarget {
		Screen returnToPreview();

		void onBlockChosen(Identifier blockId);

		default @Nullable Identifier currentBlock() {
			return null;
		}
	}

	public BlockPickerScreen(int presetIndex, SnowberryConfig.Preset working, int editorPage, int entryIndex) {
		super(Component.translatable("snowberry.picker.title"));
		this.presetIndex = presetIndex;
		this.working = working;
		this.editorPage = editorPage;
		this.entryIndex = entryIndex;
		this.previewTarget = null;
		this.session = null;
		loadChoices();
	}

	public BlockPickerScreen(final PresetEditSession session, final int editorPage, final int entryIndex) {
		super(Component.translatable("snowberry.picker.title"));
		this.presetIndex = session.presetIndex();
		this.working = session.working();
		this.editorPage = editorPage;
		this.entryIndex = entryIndex;
		this.previewTarget = null;
		this.session = session;
		loadChoices();
	}

	public BlockPickerScreen(PreviewTarget previewTarget) {
		super(Component.translatable("snowberry.picker.title"));
		this.presetIndex = -1;
		this.working = null;
		this.editorPage = 0;
		this.entryIndex = -1;
		this.previewTarget = previewTarget;
		this.session = null;
		loadChoices();
	}

	private void loadChoices() {
		for (Identifier id : BuiltInRegistries.BLOCK.keySet()) {
			Block block = BuiltInRegistries.BLOCK.getValue(id);
			if (block == null) {
				continue;
			}
			BlockChoice choice = new BlockChoice(id, block.getName().getString());
			allChoices.add(choice);
			choiceById.put(id, choice);
		}
		allChoices.sort(Comparator.comparing(BlockChoice::name, String.CASE_INSENSITIVE_ORDER)
				.thenComparing(choice -> choice.id().toString()));
	}

	@Override
	protected void init() {
		contentWidth = Math.min(380, Math.max(240, width - 24));
		contentLeft = (width - contentWidth) / 2;
		int horizontalPadding = Math.min(12, Math.max(0,
				Math.min(contentLeft, width - (contentLeft + contentWidth))));
		panelX0 = contentLeft - horizontalPadding;
		panelX1 = contentLeft + contentWidth + horizontalPadding;
		panelY0 = 4;
		panelY1 = height - 4;
		visibleChoices.clear();
		visibleChoices.addAll(buildVisibleChoices());
		columns = Math.max(3, Math.min(5, (contentWidth + TILE_GAP) / (TILE_WIDTH + TILE_GAP)));
		visibleRows = Math.max(1,
				(height - GRID_START_Y - 32 + TILE_GAP) / (TILE_HEIGHT + TILE_GAP));
		totalRows = visibleChoices.isEmpty() ? 0
				: (visibleChoices.size() + columns - 1) / columns;
		maxScrollRow = Math.max(0, totalRows - visibleRows);
		scrollRow = Math.max(0, Math.min(scrollRow, maxScrollRow));

		searchBox = new EditBox(font, contentLeft + SEARCH_TEXT_OFFSET, SEARCH_Y + 5,
				Math.max(1, contentWidth - SEARCH_TEXT_OFFSET - 8), 13, Component.empty());
		searchBox.setBordered(false);
		searchBox.setTextColor(SnowberryTheme.TEXT_PRIMARY);
		searchBox.setTextColorUneditable(SnowberryTheme.TEXT_SECONDARY);
		searchBox.setTextShadow(false);
		searchBox.setMaxLength(128);
		searchBox.setValue(query);
		searchBox.setResponder(value -> {
			if (!value.equals(this.query)) {
				this.query = value;
				this.searchDirty = true;
			}
		});
		addRenderableWidget(searchBox);

		int gridWidth = columns * TILE_WIDTH + (columns - 1) * TILE_GAP;
		int gridLeft = contentLeft + (contentWidth - gridWidth) / 2;
		Identifier currentBlock = currentBlockId();
		for (int rowIndex = 0; rowIndex < visibleRows; rowIndex++) {
			for (int column = 0; column < columns; column++) {
				int itemIndex = (scrollRow + rowIndex) * columns + column;
				if (itemIndex >= visibleChoices.size()) {
					break;
				}
				BlockChoice choice = visibleChoices.get(itemIndex);
				int x = gridLeft + column * (TILE_WIDTH + TILE_GAP);
				int y = GRID_START_Y + rowIndex * (TILE_HEIGHT + TILE_GAP);
				boolean selected = currentBlock != null && currentBlock.equals(choice.id());
				addRenderableWidget(new BlockIconButton(
						x, y, TILE_WIDTH, TILE_HEIGHT,
						choice.id(),
						Component.literal(choice.label()),
						choice.name(),
						Component.literal(choice.label() + "\n" + choice.id()),
						button -> selectBlock(choice.id()),
						true,
						selected));
			}
		}

		int buttonY = height - 28;
		int cancelWidth = 70;
		int worldWidth = previewTarget == null ? Math.min(92, Math.max(60, contentWidth - 200)) : 0;
		if (previewTarget == null) {
			int worldX = contentLeft + contentWidth - cancelWidth - 6 - worldWidth;
			addRenderableWidget(new SnowberryButton(worldX, buttonY, worldWidth, 20,
					Component.translatable("snowberry.button.pick_world"), button -> startWorldPick(),
					SnowberryButton.Style.PRIMARY));
		}
		addRenderableWidget(new SnowberryButton(contentLeft + contentWidth - cancelWidth, buttonY, cancelWidth, 20,
				Component.translatable("snowberry.button.cancel"), button -> this.onClose()));
		setInitialFocus(searchBox);
	}

	@Override
	public void tick() {
		super.tick();
		if (searchDirty) {
			searchDirty = false;
			scrollRow = 0;
			this.rebuildWidgets();
		}
	}

	@Override
	public void extractBackground(final GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.fill(0, 0, width, height, 0x99070B10);
	}

	@Override
	public void extractRenderState(final GuiGraphicsExtractor graphics) {
		SnowberryTheme.shadowedPanel(graphics, panelX0, panelY0, panelX1 - panelX0, panelY1 - panelY0,
				8, SnowberryTheme.PANEL_BG, SnowberryTheme.PANEL_BORDER);
		drawSearchField(graphics);
		drawHeader(graphics);
		super.extractRenderState(graphics);
		drawScrollbar(graphics);
		if (visibleChoices.isEmpty()) {
			graphics.centeredText(font, Component.translatable("snowberry.picker.empty"),
					width / 2, (GRID_START_Y + height - 34) / 2, SnowberryTheme.TEXT_SECONDARY);
		}
	}

	private void drawSearchField(final GuiGraphicsExtractor graphics) {
		boolean focused = searchBox != null && searchBox.isFocused();
		String hint = searchBox != null && searchBox.getValue().isEmpty()
				? Component.translatable("snowberry.picker.search_hint").getString() : null;
		SnowberryTheme.drawSearchField(graphics, font, contentLeft, SEARCH_Y, contentWidth,
				SEARCH_HEIGHT, focused, hint);
	}

	private void drawHeader(final GuiGraphicsExtractor graphics) {
		int contentRight = contentLeft + contentWidth;
		graphics.centeredText(font, title, width / 2, 8, SnowberryTheme.TEXT_PRIMARY);

		Identifier current = currentBlockId();
		int infoMaxWidth = contentWidth;
		if (current != null) {
			String name = blockName(current);
			int maxTextWidth = Math.max(40, contentWidth / 2 - 28);
			String label = SnowberryTheme.trimToWidth(font,
					Component.translatable("snowberry.picker.current", name).getString(), maxTextWidth);
			int textWidth = font.width(label);
			int iconX = contentRight - 8 - textWidth - 4 - 16;
			int cardX = iconX - 7;
			SnowberryTheme.roundedPanel(graphics, cardX, 40, contentRight - cardX, 18, 5,
					SnowberryTheme.CARD_BG, SnowberryTheme.CARD_BORDER);
			BlockIconRenderer.draw(graphics, font, current, iconX, 41, 16, name);
			graphics.text(font, Component.literal(label), contentRight - 8 - textWidth, 45, SnowberryTheme.TEXT_PRIMARY);
			infoMaxWidth = Math.max(0, cardX - contentLeft - 8);
		}
		if (infoMaxWidth > 0) {
			String infoText = SnowberryTheme.trimToWidth(font,
					Component.translatable("snowberry.picker.info", visibleChoices.size()).getString(), infoMaxWidth);
			graphics.text(font, Component.literal(infoText), contentLeft, 45, SnowberryTheme.TEXT_SECONDARY);
		}
	}

	private @Nullable Identifier currentBlockId() {
		if (previewTarget != null) {
			return previewTarget.currentBlock();
		}
		if (working != null && entryIndex >= 0 && entryIndex < working.entries.size()) {
			SnowberryConfig.Entry entry = working.entries.get(entryIndex);
			return entry == null || entry.block == null ? null : Identifier.tryParse(entry.block);
		}
		return null;
	}

	private static String blockName(final Identifier id) {
		Block block = BuiltInRegistries.BLOCK.getValue(id);
		return block == null ? id.toString() : block.getName().getString();
	}

	private List<BlockChoice> buildVisibleChoices() {
		List<BlockChoice> result = new ArrayList<>();
		Set<Identifier> added = new HashSet<>();
		String needle = query.trim().toLowerCase(Locale.ROOT);
		for (String recentId : SnowberryClient.config.recentBlocks) {
			Identifier id = Identifier.tryParse(recentId);
			BlockChoice choice = id == null ? null : choiceById.get(id);
			if (choice != null && matches(choice, needle) && added.add(id)) {
				result.add(choice);
			}
		}
		for (BlockChoice choice : allChoices) {
			if (!added.contains(choice.id()) && matches(choice, needle)) {
				result.add(choice);
			}
		}
		return result;
	}

	private static boolean matches(BlockChoice choice, String needle) {
		if (needle.isEmpty()) {
			return true;
		}
		return choice.id().toString().toLowerCase(Locale.ROOT).contains(needle)
				|| choice.name().toLowerCase(Locale.ROOT).contains(needle);
	}

	private int gridHeight() {
		return visibleRows * TILE_HEIGHT + (visibleRows - 1) * TILE_GAP;
	}

	private int gridBottom() {
		return GRID_START_Y + gridHeight();
	}

	private int scrollbarTrackX() {
		return contentLeft + contentWidth - 5;
	}

	private int scrollbarThumbHeight() {
		int trackHeight = gridHeight();
		if (totalRows <= visibleRows || trackHeight <= 0) {
			return 0;
		}
		return Math.max(18, Math.min(trackHeight, trackHeight * visibleRows / totalRows));
	}

	private int scrollbarThumbY() {
		int thumbHeight = scrollbarThumbHeight();
		int trackHeight = gridHeight();
		if (maxScrollRow <= 0 || thumbHeight <= 0 || trackHeight <= thumbHeight) {
			return GRID_START_Y;
		}
		return GRID_START_Y + (int) Math.round(
				(double) (trackHeight - thumbHeight) * scrollRow / maxScrollRow);
	}

	private void drawScrollbar(final GuiGraphicsExtractor graphics) {
		if (maxScrollRow <= 0) {
			return;
		}
		int x = scrollbarTrackX();
		int trackHeight = gridHeight();
		int thumbHeight = scrollbarThumbHeight();
		SnowberryTheme.roundedRect(graphics, x, GRID_START_Y, 5, trackHeight, 2, 0x6610151D);
		SnowberryTheme.roundedRect(graphics, x, scrollbarThumbY(), 5, thumbHeight, 2,
				draggingScrollbar ? SnowberryTheme.ACCENT : SnowberryTheme.CARD_HOVER_BORDER);
	}

	private boolean isOverScrollbar(final double x, final double y) {
		if (maxScrollRow <= 0) {
			return false;
		}
		int trackX = scrollbarTrackX();
		return x >= trackX - 2 && x <= trackX + 7
				&& y >= GRID_START_Y && y <= gridBottom();
	}

	private void setScrollRowFromThumb(final double thumbY) {
		int trackHeight = gridHeight();
		int thumbHeight = scrollbarThumbHeight();
		int usable = trackHeight - thumbHeight;
		if (usable <= 0 || maxScrollRow <= 0) {
			scrollRow = 0;
			return;
		}
		int newRow = (int) Math.round(
				(thumbY - GRID_START_Y) / usable * maxScrollRow);
		newRow = Math.max(0, Math.min(maxScrollRow, newRow));
		if (newRow != scrollRow) {
			scrollRow = newRow;
			this.rebuildWidgets();
		}
	}

	@Override
	public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
		if (event.isLeftMouse() && isOverScrollbar(event.x(), event.y())) {
			int thumbY = scrollbarThumbY();
			int thumbHeight = scrollbarThumbHeight();
			if (event.y() >= thumbY && event.y() < thumbY + thumbHeight) {
				scrollbarGrabOffset = event.y() - thumbY;
			} else {
				scrollbarGrabOffset = thumbHeight / 2.0;
				setScrollRowFromThumb(event.y() - scrollbarGrabOffset);
			}
			draggingScrollbar = true;
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(final MouseButtonEvent event, final double dx, final double dy) {
		if (draggingScrollbar) {
			setScrollRowFromThumb(event.y() - scrollbarGrabOffset);
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(final MouseButtonEvent event) {
		if (draggingScrollbar) {
			draggingScrollbar = false;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(final double x, final double y,
			final double scrollX, final double scrollY) {
		if (maxScrollRow > 0 && y >= GRID_START_Y && y <= gridBottom()) {
			int direction = scrollY > 0.0 ? -1 : 1;
			int newRow = Math.max(0, Math.min(maxScrollRow, scrollRow + direction));
			if (newRow != scrollRow) {
				scrollRow = newRow;
				this.rebuildWidgets();
			}
			return true;
		}
		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	private void selectBlock(Identifier blockId) {
		String idString = blockId.toString();
		if (previewTarget != null) {
			SnowberryClient.rememberRecentBlock(idString);
			ConfigManager.save(SnowberryClient.config);
			previewTarget.onBlockChosen(blockId);
			this.minecraft.gui.setScreen(previewTarget.returnToPreview());
			return;
		}
		if (working != null && entryIndex >= 0 && entryIndex < working.entries.size()) {
			working.entries.get(entryIndex).block = idString;
		}
		SnowberryClient.rememberRecentBlock(idString);
		ConfigManager.save(SnowberryClient.config);
		returnToEditor();
	}

	private void startWorldPick() {
		if (previewTarget != null || working == null) {
			return;
		}
		this.minecraft.gui.setScreen(null);
		if (session != null) {
			SnowberryClient.startBlockWorldPick(session, editorPage, entryIndex);
		} else {
			SnowberryClient.startBlockWorldPick(presetIndex, working, editorPage, entryIndex);
		}
	}

	@Override
	public void onClose() {
		if (previewTarget != null) {
			this.minecraft.gui.setScreen(previewTarget.returnToPreview());
		} else {
			returnToEditor();
		}
	}

	private void returnToEditor() {
		if (session != null) {
			this.minecraft.gui.setScreen(new PresetEditorScreen(session, editorPage, null));
		} else {
			this.minecraft.gui.setScreen(new PresetEditorScreen(presetIndex, working, editorPage));
		}
	}
}
