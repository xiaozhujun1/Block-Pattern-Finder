package com.snowberry.client.gui;

import java.util.function.Consumer;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Three-way prompt shown when leaving an edit session with unsaved changes.
 */
public final class UnsavedChangesScreen extends Screen {
	public interface SaveHandler {
		@Nullable Component save();
	}

	private final Screen returnScreen;
	private final SaveHandler saveHandler;
	private final Consumer<Component> onSaveError;

	public UnsavedChangesScreen(
			final Screen returnScreen,
			final SaveHandler saveHandler,
			final Consumer<Component> onSaveError) {
		super(Component.translatable("snowberry.unsaved.title"));
		this.returnScreen = returnScreen;
		this.saveHandler = saveHandler;
		this.onSaveError = onSaveError;
	}

	@Override
	protected void init() {
		int buttonWidth = 80;
		int gap = 6;
		int totalWidth = buttonWidth * 3 + gap * 2;
		int x = (width - totalWidth) / 2;
		int y = height / 2 + 18;
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.save"), button -> save())
				.bounds(x, y, buttonWidth, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.discard"), button -> discard())
				.bounds(x + buttonWidth + gap, y, buttonWidth, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("snowberry.button.cancel"),
						button -> this.minecraft.gui.setScreen(returnScreen))
				.bounds(x + (buttonWidth + gap) * 2, y, buttonWidth, 20).build());
	}

	@Override
	public void extractRenderState(final GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, height / 2 - 36, 0xFFFFFFFF);
		graphics.centeredText(font, Component.translatable("snowberry.unsaved.message"),
				width / 2, height / 2 - 14, 0xFFAAAAAA);
	}

	private void save() {
		Component error = saveHandler.save();
		if (error == null) {
			this.minecraft.gui.setScreen(new PresetListScreen());
		} else {
			onSaveError.accept(error);
		}
	}

	private void discard() {
		this.minecraft.gui.setScreen(new PresetListScreen());
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(returnScreen);
	}
}
