package io.github.alexprox7.offlineskinsfix;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

/** The skins in cachedImages/skins/&lt;name&gt;.png as the game shows them. Render thread only. */
public final class FileSkins {
	private static final Map<String, Optional<PlayerSkin>> SKINS = new HashMap<>();

	private FileSkins() {}

	/** The same skin with the player's file in place of the picture, if there is one; capes stay as the other mods chose. */
	public static PlayerSkin apply(String name, PlayerSkin skin) {
		PlayerSkin file = SKINS.computeIfAbsent(name, FileSkins::load).orElse(null);
		return file == null || skin == null ? skin
			: new PlayerSkin(file.texture(), null, skin.capeTexture(), skin.elytraTexture(), file.model(), skin.secure());
	}

	/** Reads the file again at the next frame. */
	public static void refresh(String name) {
		SKINS.remove(name); // the texture keeps its name: registering it again replaces the old one
	}

	public static void refreshAll() {
		SKINS.clear();
	}

	private static Optional<PlayerSkin> load(String name) {
		if (!SkinFiles.PLAYER.matcher(name).matches()) return Optional.empty(); // it becomes a file name
		Path path = SkinFiles.local(name);
		if (!SkinFiles.localOn() || !Files.isRegularFile(path)) path = SkinFiles.active(name);
		if (!Files.isRegularFile(path)) return Optional.empty();
		try {
			Skin skin = Skin.read(path); // shortcut: HD skins stay to OfflineSkins, scale them here if someone uses one
			ResourceLocation id = id("skins/" + name.toLowerCase(Locale.ROOT));
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(skin.opaqueBody().toImage()));
			return Optional.of(new PlayerSkin(id, null, null, null, skin.slim() ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE, false));
		} catch (IOException e) {
			OfflineSkinsFix.LOG.warn("Cannot read {}: {}", path, e.getMessage());
			return Optional.empty();
		}
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath("offlineskinsfix", path);
	}
}
