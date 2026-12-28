package io.github.alexprox7.offlineskinsfix;

import io.github.alexprox7.offlineskinsfix.ui.LibraryScreen;
import java.io.IOException;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OfflineSkinsFix implements ClientModInitializer {
	public static final Logger LOG = LoggerFactory.getLogger("OfflineSkins Fix");

	@Override
	public void onInitializeClient() {
		SkinNet.register();
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof TitleScreen) && !(screen instanceof PauseScreen p && p.showsPauseMenu())) return;
			Screens.getButtons(screen).add(Button.builder(Component.translatable("offlineskinsfix.button"), b -> mc.setScreen(new LibraryScreen(screen)))
				.bounds(w - 64, 4, 60, 20).build());
		});
	}

	public static String me() {
		return Minecraft.getInstance().getUser().getName();
	}

	/** Wears a skin: on this PC at once, and on the others through the host. The one worn before stays among the presets. */
	public static void wear(Skin skin) throws IOException {
		String me = me();
		byte[] png = skin.toPng();
		String kept = SkinFiles.keepWorn(me);
		SkinFiles.write(SkinFiles.active(me), png);
		FileSkins.refresh(me);
		if (kept != null) SkinNet.send(kept);
		SkinNet.send("");
	}
}
