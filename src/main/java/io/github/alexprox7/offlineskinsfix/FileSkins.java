package io.github.alexprox7.offlineskinsfix;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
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

/** The skins in cachedImages/skins/&lt;name&gt;.png, read once and kept until the game closes. */
public final class FileSkins {
	private static final Map<String, Optional<PlayerSkin>> SKINS = new HashMap<>();

	private FileSkins() {}

	/** The same skin with the player's file in place of the picture, if there is one; capes stay as the other mods chose. */
	public static PlayerSkin apply(String name, PlayerSkin skin) {
		PlayerSkin file = SKINS.computeIfAbsent(name, FileSkins::load).orElse(null);
		return file == null || skin == null ? skin
			: new PlayerSkin(file.texture(), null, skin.capeTexture(), skin.elytraTexture(), file.model(), skin.secure());
	}

	private static Optional<PlayerSkin> load(String name) {
		if (!name.matches("\\w{1,16}")) return Optional.empty(); // it becomes a file name
		Path path = Minecraft.getInstance().gameDirectory.toPath().resolve("cachedImages/skins/" + name + ".png");
		if (!Files.isRegularFile(path)) return Optional.empty();
		try (InputStream in = Files.newInputStream(path)) {
			NativeImage image = NativeImage.read(in);
			if (image.getWidth() != 64 || image.getHeight() != 64) { // shortcut: old 64x32 and HD skins stay to OfflineSkins, convert them here if someone uses one
				image.close();
				return Optional.empty();
			}
			PlayerSkin.Model model = image.getPixel(55, 20) >>> 24 == 0 ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE;
			opaque(image, 0, 0, 32, 16);
			opaque(image, 0, 16, 64, 32);
			opaque(image, 16, 48, 48, 64);
			ResourceLocation id = ResourceLocation.fromNamespaceAndPath("offlineskinsfix", "skins/" + name.toLowerCase(Locale.ROOT));
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
			return Optional.of(new PlayerSkin(id, null, null, null, model, false));
		} catch (IOException e) {
			System.err.println("[OfflineSkins Fix] " + path + ": " + e);
			return Optional.empty();
		}
	}

	/** The body under the clothes is never see-through, as in the game's own skins. */
	private static void opaque(NativeImage image, int x0, int y0, int x1, int y1) {
		for (int x = x0; x < x1; x++) for (int y = y0; y < y1; y++) image.setPixel(x, y, image.getPixel(x, y) | 0xFF000000);
	}
}
