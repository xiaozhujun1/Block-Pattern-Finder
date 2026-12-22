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
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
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

	private final int presetIndex;
	private final SnowberryConfig.Preset working;
	private final int entryIndex;
	private final int editorPage;
	private final @Nullable PreviewTarget previewTarget;
	private final @Nullable PresetEditSession session;
	private final List<BlockChoice> allChoices = new ArrayList<>();
	private final Map<Identifier, BlockChoice> choiceById = new HashMap<>();
	private final List<BlockChoice> visibleChoices = new ArrayList<>();
	private int page;
	private int pages = 1;
	private int contentLeft;
	private int contentWidth;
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
		visibleChoices.clear();
		visibleChoices.addAll(buildVisibleChoices());
		int columns = Math.max(3, Math.min(5, (contentWidth + TILE_GAP) / (TILE_WIDTH + TILE_GAP)));
		int rowsPerPage = Math.max(1,
				(height - GRID_START_Y - 32 + TILE_GAP) / (TILE_HEIGHT + TILE_GAP));
		int itemsPerPage = columns * rowsPerPage;
		pages = Math.max(1, (visibleChoices.size() + itemsPerPage - 1) / itemsPerPage);
		page = Math.max(0, Math.min(page, pages - 1));

		searchBox = new EditBox(font, contentLeft, 22, contentWidth, 18, Component.empty());
		searchBox.setMaxLength(128);
		searchBox.setValue(query);
		searchBox.setHint(Component.translatable("snowberry.picker.search_hint"));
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
		for (int rowIndex = 0; rowIndex < rowsPerPage; rowIndex++) {
			for (int column = 0; column < columns; column++) {
				int itemIndex = page * itemsPerPage + rowIndex * columns + column;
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
		int pageWidth = Math.min(60, Math.max(40, (contentWidth - worldWidth - cancelWidth - 12) / 2));
		if (pages > 1) {
			addRenderableWidget(Button.builder(Component.translatable("snowberry.button.prev"), button -> changePage(page - 1))
					.bounds(contentLeft, buttonY, pageWidth, 20).build());
			addRenderableWidget(Button.builder(Component.translatable("snowberry.button.next"), button -> changePage(page + 1))
					.bounds(contentLeft + pageWidth + 4, buttonY, pageWidth, 20).build());
		}
		if (previewTarget == null) {
			int worldX = contentLeft + contentWidth - cancelWidth - 6 - worldWidth;
			addRenderableWidget(Button.builder(Component.translatable("snowberry.button.pick_world"), button -> startWorldPick())
					.bounds(worldX, buttonY, worldWidth, 20).build());
		}
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.cancel"), button -> this.onClose())
				.bounds(contentLeft + contentWidth - cancelWidth, buttonY, cancelWidth, 20).build());
		setInitialFocus(searchBox);
	}

	@Override
	public void tick() {
		super.tick();
		if (searchDirty) {
			searchDirty = false;
			page = 0;
			this.rebuildWidgets();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
		Component pageText = Component.translatable("snowberry.screen.page", page + 1, pages);
		graphics.text(font, pageText, width - font.width(pageText) - 8, 8, 0xFFAAAAAA);
		graphics.text(font, Component.translatable("snowberry.picker.info", visibleChoices.size()), contentLeft, 45, 0xFFAAAAAA);
		Identifier current = currentBlockId();
		if (current != null) {
			String name = blockName(current);
			Component currentText = Component.translatable("snowberry.picker.current", name);
			int textX = width - font.width(currentText) - 8;
			BlockIconRenderer.draw(graphics, font, current, textX - 20, 41, 16, name);
			graphics.text(font, currentText, textX, 45, 0xFFAAAAAA);
		}
		if (visibleChoices.isEmpty()) {
			graphics.centeredText(font, Component.translatable("snowberry.picker.empty"),
					width / 2, (GRID_START_Y + height - 34) / 2, 0xFFCCCCCC);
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

	private void changePage(int newPage) {
		page = Math.max(0, Math.min(newPage, pages - 1));
		this.rebuildWidgets();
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
