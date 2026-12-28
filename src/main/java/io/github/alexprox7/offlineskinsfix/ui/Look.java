package io.github.alexprox7.offlineskinsfix.ui;

import io.github.alexprox7.offlineskinsfix.FileSkins;
import io.github.alexprox7.offlineskinsfix.Skin;
import io.github.alexprox7.offlineskinsfix.SkinModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** A skin on the graphics card while a screen shows it. */
final class Look implements AutoCloseable {
	private static int next;
	final ResourceLocation id = FileSkins.id("screen/" + next++);
	final DynamicTexture texture;
	Skin skin;

	Look(Skin skin) {
		texture = new DynamicTexture(skin.opaqueBody().toImage());
		this.skin = skin;
		Minecraft.getInstance().getTextureManager().register(id, texture);
	}

	void changed() {
		Skin shown = skin.opaqueBody();
		for (int y = 0; y < Skin.SIZE; y++) for (int x = 0; x < Skin.SIZE; x++) texture.getPixels().setPixel(x, y, shown.get(x, y));
		texture.upload();
	}

	void draw(net.minecraft.client.gui.GuiGraphics g, float cx, float cy, float scale, float yaw, float pitch) {
		SkinModel.draw(g, id, skin.slim(), SkinModel.view(cx, cy, scale, yaw, pitch));
	}

	@Override
	public void close() {
		Minecraft.getInstance().getTextureManager().release(id);
	}
}
