package com.snowberry.client.gui;

import java.util.ArrayList;
import java.util.List;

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

public final class PresetEditorScreen extends Screen {
	private static final int PICK_BUTTON_WIDTH = 36;

	private final int presetIndex;
	private final SnowberryConfig.Preset working;
	private final List<SnowberryConfig.Entry> entries;
	private final List<EntryRow> entryRows = new ArrayList<>();
	private int page;
	private int pages = 1;
	private int rowsPerPage;
	private int contentLeft;
	private int contentWidth;
	private int entriesStartY;
	private EditBox idBox;
	private EditBox nameBox;
	private EditBox colorBox;
	private EditBox anchorBox;
	private Component error;
	private final int highlightedEntry;
	private boolean pendingHighlight;

	private record EntryRow(int index, EditBox x, EditBox y, EditBox z, EditBox block) {
	}

	public PresetEditorScreen(int presetIndex) {
		super(Component.translatable(presetIndex >= 0 ? "snowberry.editor.title" : "snowberry.editor.new_title"));
		boolean editing = presetIndex >= 0 && presetIndex < SnowberryClient.config.presets.size();
		this.presetIndex = editing ? presetIndex : -1;
		this.working = editing ? copy(SnowberryClient.config.presets.get(presetIndex)) : newPreset();
		this.entries = working.entries;
		this.highlightedEntry = -1;
		this.pendingHighlight = false;
	}

	public PresetEditorScreen(int presetIndex, SnowberryConfig.Preset working, int page) {
		this(presetIndex, working, page, null);
	}

	public PresetEditorScreen(int presetIndex, SnowberryConfig.Preset working, int page, Component error) {
		this(presetIndex, working, page, error, -1);
	}

	public PresetEditorScreen(
			int presetIndex,
			SnowberryConfig.Preset working,
			int page,
			Component error,
			int highlightedEntry) {
		super(Component.translatable(presetIndex >= 0 ? "snowberry.editor.title" : "snowberry.editor.new_title"));
		this.presetIndex = presetIndex;
		this.working = working;
		this.entries = working.entries;
		this.page = page;
		this.error = error;
		this.highlightedEntry = highlightedEntry;
		this.pendingHighlight = highlightedEntry >= 0;
	}

	@Override
	protected void init() {
		entryRows.clear();
		contentWidth = Math.min(380, Math.max(240, width - 24));
		contentLeft = (width - contentWidth) / 2;
		addButton(contentLeft, 4, 80, Component.translatable("snowberry.button.preview_3d"), button -> openPreview());
		int gap = 6;
		int idWidth = Math.max(50, contentWidth * 28 / 100);
		int nameWidth = Math.max(60, contentWidth * 34 / 100);
		int colorWidth = Math.max(55, contentWidth * 21 / 100);
		int anchorWidth = Math.max(40, contentWidth - idWidth - nameWidth - colorWidth - gap * 3);

		int fieldX = contentLeft;
		idBox = addField(fieldX, 34, idWidth, working.id, 64);
		fieldX += idWidth + gap;
		nameBox = addField(fieldX, 34, nameWidth, working.name == null ? "" : working.name, 64);
		fieldX += nameWidth + gap;
		colorBox = addField(fieldX, 34, colorWidth, working.color == null ? "#FFD24A" : working.color, 16);
		fieldX += colorWidth + gap;
		anchorBox = addField(fieldX, 34, anchorWidth, String.valueOf(working.anchorEntry), 6);

		entriesStartY = 88;
		int bottomRow1 = height - 54;
		rowsPerPage = Math.max(1, (bottomRow1 - entriesStartY) / 24);
		pages = Math.max(1, (entries.size() + rowsPerPage - 1) / rowsPerPage);
		page = Math.max(0, Math.min(page, pages - 1));
		if (pendingHighlight) {
			pendingHighlight = false;
			if (highlightedEntry >= 0 && highlightedEntry < entries.size()) {
				page = Math.min(pages - 1, highlightedEntry / rowsPerPage);
			}
		}

		int cellGap = 4;
		int cellWidth = 34;
		int removeWidth = 44;
		int blockWidth = Math.max(60, contentWidth - cellWidth * 3 - PICK_BUTTON_WIDTH - removeWidth - cellGap * 5);
		for (int i = 0; i < rowsPerPage; i++) {
			int entryIndex = page * rowsPerPage + i;
			if (entryIndex >= entries.size()) {
				break;
			}
			SnowberryConfig.Entry entry = entries.get(entryIndex);
			int rowY = entriesStartY + i * 24;
			int columnX = contentLeft;
			EditBox xBox = addField(columnX, rowY, cellWidth, String.valueOf(entry.x), 8);
			columnX += cellWidth + cellGap;
			EditBox yBox = addField(columnX, rowY, cellWidth, String.valueOf(entry.y), 8);
			columnX += cellWidth + cellGap;
			EditBox zBox = addField(columnX, rowY, cellWidth, String.valueOf(entry.z), 8);
			columnX += cellWidth + cellGap;
			EditBox blockBox = addField(columnX, rowY, blockWidth, entry.block == null ? "" : entry.block, 128);
			columnX += blockWidth + cellGap;
			int removeIndex = entryIndex;
			addButton(columnX, rowY, PICK_BUTTON_WIDTH, Component.translatable("snowberry.button.pick"),
					button -> openBlockPicker(removeIndex));
			columnX += PICK_BUTTON_WIDTH + cellGap;
			addButton(columnX, rowY, removeWidth, Component.translatable("snowberry.button.remove"), button -> removeEntry(removeIndex));
			entryRows.add(new EntryRow(entryIndex, xBox, yBox, zBox, blockBox));
		}

		int row1Y = height - 54;
		int row2Y = height - 28;
		addButton(contentLeft, row1Y, 90, Component.translatable("snowberry.button.add_entry"), button -> addEntry());
		addButton(contentLeft + 96, row1Y, 110, Component.translatable("snowberry.button.select_region"), button -> startRegionPick());

		int saveWidth = 80;
		int pageGap = 4;
		int pageWidth = Math.min(50, Math.max(30, (contentWidth - saveWidth * 2 - pageGap * 3) / 2));
		addButton(contentLeft, row2Y, saveWidth, Component.translatable("snowberry.button.save"), button -> save());
		int pageX = contentLeft + saveWidth + pageGap;
		if (pages > 1) {
			addButton(pageX, row2Y, pageWidth, Component.translatable("snowberry.button.prev"), button -> changePage(page - 1));
			addButton(pageX + pageWidth + pageGap, row2Y, pageWidth, Component.translatable("snowberry.button.next"), button -> changePage(page + 1));
		}
		addButton(contentLeft + contentWidth - 80, row2Y, 80, Component.translatable("snowberry.button.cancel"), button ->
				this.minecraft.gui.setScreen(new PresetListScreen()));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
		if (pages > 1) {
			Component pageText = Component.translatable("snowberry.screen.page", page + 1, pages);
			graphics.text(font, pageText, width - font.width(pageText) - 8, 8, 0xFFAAAAAA);
		}
		if (idBox != null) {
			graphics.text(font, Component.translatable("snowberry.editor.id"), idBox.getX(), 22, 0xFFAAAAAA);
			graphics.text(font, Component.translatable("snowberry.editor.name"), nameBox.getX(), 22, 0xFFAAAAAA);
			graphics.text(font, Component.translatable("snowberry.editor.color"), colorBox.getX(), 22, 0xFFAAAAAA);
			graphics.text(font, Component.translatable("snowberry.editor.anchor"), anchorBox.getX(), 22, 0xFFAAAAAA);
			Component status = error != null ? error : Component.translatable("snowberry.editor.hint");
			graphics.centeredText(font, status, width / 2, 60, error != null ? 0xFFFF5555 : 0xFFAAAAAA);
			graphics.text(font, Component.literal("X"), contentLeft, entriesStartY - 12, 0xFFAAAAAA);
			graphics.text(font, Component.literal("Y"), contentLeft + 38, entriesStartY - 12, 0xFFAAAAAA);
			graphics.text(font, Component.literal("Z"), contentLeft + 76, entriesStartY - 12, 0xFFAAAAAA);
			graphics.text(font, Component.translatable("snowberry.editor.block"), contentLeft + 114, entriesStartY - 12, 0xFFAAAAAA);
			if (contentLeft >= 6) {
				for (EntryRow row : entryRows) {
					if (row.index() == highlightedEntry) {
						int rowY = row.block().getY();
						graphics.fill(contentLeft - 6, rowY, contentLeft - 3, rowY + 18, 0xFFFFD24A);
					}
				}
			}
		}
	}

	private EditBox addField(int x, int y, int width, String value, int maxLength) {
		EditBox box = new EditBox(font, x, y, width, 18, Component.empty());
		box.setMaxLength(maxLength);
		box.setValue(value == null ? "" : value);
		addRenderableWidget(box);
		return box;
	}

	private void addButton(int x, int y, int width, Component label, Button.OnPress onPress) {
		addRenderableWidget(Button.builder(label, onPress).bounds(x, y, width, 20).build());
	}

	private void changePage(int newPage) {
		captureFields();
		page = Math.max(0, Math.min(newPage, pages - 1));
		this.rebuildWidgets();
	}

	private void openBlockPicker(int entryIndex) {
		captureFields();
		this.minecraft.gui.setScreen(new BlockPickerScreen(presetIndex, working, page, entryIndex));
	}

	private void openPreview() {
		captureFields();
		int returnPage = page;
		this.minecraft.gui.setScreen(new BlockPreviewScreen(working,
				selectedEntryIndex -> new PresetEditorScreen(presetIndex, working, returnPage, null, selectedEntryIndex)));
	}

	private void startRegionPick() {
		captureFields();
		this.minecraft.gui.setScreen(null);
		SnowberryClient.startRegionWorldPick(presetIndex, working, page);
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(new PresetListScreen());
	}

	private void addEntry() {
		captureFields();
		SnowberryConfig.Entry entry = new SnowberryConfig.Entry();
		entry.x = 0;
		entry.y = 0;
		entry.z = 0;
		entry.block = "minecraft:stone";
		entries.add(entry);
		page = Math.max(0, (entries.size() - 1) / Math.max(1, rowsPerPage));
		this.rebuildWidgets();
	}

	private void removeEntry(int index) {
		if (index < 0 || index >= entries.size()) {
			return;
		}
		captureFields();
		entries.remove(index);
		this.rebuildWidgets();
	}

	private void captureFields() {
		if (idBox == null) {
			return;
		}
		working.id = idBox.getValue().trim();
		working.name = nameBox.getValue().trim();
		working.color = colorBox.getValue().trim();
		try {
			working.anchorEntry = Integer.parseInt(anchorBox.getValue().trim());
		} catch (NumberFormatException ignored) {
			// kept for the save-time validation message
		}
		for (EntryRow row : entryRows) {
			if (row.index() >= entries.size()) {
				continue;
			}
			SnowberryConfig.Entry entry = entries.get(row.index());
			try {
				entry.x = Integer.parseInt(row.x().getValue().trim());
				entry.y = Integer.parseInt(row.y().getValue().trim());
				entry.z = Integer.parseInt(row.z().getValue().trim());
			} catch (NumberFormatException ignored) {
				// kept for the save-time validation message
			}
			entry.block = row.block().getValue().trim();
		}
	}

	private void save() {
		error = null;
		captureFields();

		try {
			working.anchorEntry = Integer.parseInt(anchorBox.getValue().trim());
		} catch (NumberFormatException e) {
			error = Component.translatable("snowberry.error.invalid_number", "anchor");
			return;
		}
		for (EntryRow row : entryRows) {
			if (row.index() >= entries.size()) {
				continue;
			}
			try {
				Integer.parseInt(row.x().getValue().trim());
				Integer.parseInt(row.y().getValue().trim());
				Integer.parseInt(row.z().getValue().trim());
			} catch (NumberFormatException e) {
				error = Component.translatable("snowberry.error.invalid_number", "X/Y/Z");
				return;
			}
		}
		working.id = idBox.getValue().trim();
		working.name = nameBox.getValue().trim();
		working.color = colorBox.getValue().trim();

		if (working.id.isEmpty()) {
			error = Component.translatable("snowberry.error.invalid_id");
			return;
		}
		for (int i = 0; i < SnowberryClient.config.presets.size(); i++) {
			if (i != presetIndex && working.id.equals(SnowberryClient.config.presets.get(i).id)) {
				error = Component.translatable("snowberry.error.duplicate_id", working.id);
				return;
			}
		}
		if (entries.isEmpty()) {
			error = Component.translatable("snowberry.error.empty_entries");
			return;
		}
		if (working.anchorEntry < 0 || working.anchorEntry >= entries.size()) {
			error = Component.translatable("snowberry.error.invalid_anchor");
			return;
		}
		if (!isValidColor(working.color)) {
			error = Component.translatable("snowberry.error.invalid_color");
			return;
		}
		boolean hasSolidBlock = false;
		for (SnowberryConfig.Entry entry : entries) {
			Identifier blockId = Identifier.tryParse(entry.block);
			if (blockId == null || !BuiltInRegistries.BLOCK.containsKey(blockId)) {
				error = Component.translatable("snowberry.error.invalid_block", String.valueOf(entry.block));
				return;
			}
			if (!BuiltInRegistries.BLOCK.getValue(blockId).defaultBlockState().isAir()) {
				hasSolidBlock = true;
			}
		}
		if (!hasSolidBlock) {
			error = Component.translatable("snowberry.error.no_solid_block");
			return;
		}

		if (presetIndex >= 0) {
			SnowberryClient.config.presets.set(presetIndex, working);
		} else {
			SnowberryClient.config.presets.add(working);
		}
		ConfigManager.save(SnowberryClient.config);
		SnowberryClient.applyConfig();
		this.minecraft.gui.setScreen(new PresetListScreen());
	}

	private static boolean isValidColor(String value) {
		if (value == null) {
			return false;
		}
		String text = value.startsWith("#") ? value.substring(1) : value;
		if (text.length() != 6 && text.length() != 8) {
			return false;
		}
		try {
			Long.parseLong(text, 16);
			return true;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	private static SnowberryConfig.Preset copy(SnowberryConfig.Preset source) {
		SnowberryConfig.Preset preset = new SnowberryConfig.Preset();
		preset.id = source.id;
		preset.name = source.name;
		preset.enabled = source.enabled;
		preset.color = source.color;
		preset.anchorEntry = source.anchorEntry;
		preset.entries = new ArrayList<>();
		for (SnowberryConfig.Entry sourceEntry : source.entries) {
			SnowberryConfig.Entry entry = new SnowberryConfig.Entry();
			entry.x = sourceEntry.x;
			entry.y = sourceEntry.y;
			entry.z = sourceEntry.z;
			entry.block = sourceEntry.block;
			preset.entries.add(entry);
		}
		return preset;
	}

	private static SnowberryConfig.Preset newPreset() {
		SnowberryConfig.Preset preset = new SnowberryConfig.Preset();
		int suffix = 1;
		while (idExists("preset_" + suffix)) {
			suffix++;
		}
		preset.id = "preset_" + suffix;
		preset.name = "New preset";
		preset.color = "#FFD24A";
		preset.anchorEntry = 0;
		preset.entries = new ArrayList<>();
		SnowberryConfig.Entry entry = new SnowberryConfig.Entry();
		entry.x = 0;
		entry.y = 0;
		entry.z = 0;
		entry.block = "minecraft:stone";
		preset.entries.add(entry);
		return preset;
	}

	private static boolean idExists(String id) {
		for (SnowberryConfig.Preset preset : SnowberryClient.config.presets) {
			if (id.equals(preset.id)) {
				return true;
			}
		}
		return false;
	}
}
