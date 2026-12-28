package io.github.alexprox7.offlineskinsfix.ui;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Asks for a name. */
final class NameScreen extends Screen {
	private final Screen parent;
	private final String old;
	private final Consumer<String> done;
	private EditBox box;

	NameScreen(Screen parent, Component title, String old, Consumer<String> done) {
		super(title);
		this.parent = parent;
		this.old = old;
		this.done = done;
	}

	@Override
	protected void init() {
		String typed = box == null ? old : box.getValue();
		box = addRenderableWidget(new EditBox(font, width / 2 - 100, height / 2 - 20, 200, 20, title));
		box.setMaxLength(32);
		box.setValue(typed);
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> finish()).bounds(width / 2 - 100, height / 2 + 10, 98, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(width / 2 + 2, height / 2 + 10, 98, 20).build());
		setInitialFocus(box);
	}

	private void finish() {
		String name = box.getValue();
		onClose();
		if (!name.isBlank()) done.accept(name);
	}

	@Override
	public boolean keyPressed(int key, int scan, int mods) {
		if (key == 257 || key == 335) {
			finish();
			return true;
		}
		return super.keyPressed(key, scan, mods);
	}

	@Override
	public void render(GuiGraphics g, int mx, int my, float delta) {
		super.render(g, mx, my, delta);
		g.drawCenteredString(font, title, width / 2, height / 2 - 40, 0xFFFFFF);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}
}
