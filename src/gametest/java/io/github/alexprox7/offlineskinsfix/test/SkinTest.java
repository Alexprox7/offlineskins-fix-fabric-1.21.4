package io.github.alexprox7.offlineskinsfix.test;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import io.github.alexprox7.offlineskinsfix.test.mixin.PlayerInfoMapAccess;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.UUIDUtil;

/** Two fake offline players: which skin does the full modpack give them? Compared with cachedImages/skins. */
public class SkinTest implements FabricClientGameTest {
	private static final String[] NAMES = {"Notch", "jeb_"};

	@Override
	public void runTest(ClientGameTestContext ctx) {
		if (System.getProperty("skins.role") != null) {
			TwoPlayersTest.run(ctx, System.getProperty("skins.role").equals("host"));
			return;
		}
		for (int i = 0; i < NAMES.length; i++) { // two one-colour skins, red and blue
			Path file = Path.of("cachedImages/skins/" + NAMES[i] + ".png");
			try (NativeImage image = new NativeImage(64, 64, true)) {
				image.fillRect(0, 0, 64, 64, i == 0 ? 0xFFFF0000 : 0xFF0000FF);
				Files.createDirectories(file.getParent());
				image.writeToFile(file);
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		}
		try {
			WardrobeTest.rules();
			WardrobeTest.screens(ctx, "title");
			WardrobeTest.editor(ctx);
			ctx.takeScreenshot("title_after");
			WardrobeTest.dropped(ctx);
			WardrobeTest.online(ctx);
			WardrobeTest.close(ctx);
			WardrobeTest.network(ctx);
			try (var sp = ctx.worldBuilder().create()) {
				ctx.waitTicks(20);
				run(ctx);
				WardrobeTest.inWorld(ctx, sp);
			}
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
		System.out.println("[MCPORT-TEST] ALL PASSED");
	}

	static void run(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> {
			for (int i = 0; i < NAMES.length; i++) {
				GameProfile p = new GameProfile(UUIDUtil.createOfflinePlayerUUID(NAMES[i]), NAMES[i]);
				((PlayerInfoMapAccess) mc.getConnection()).boost$infos().put(p.getId(), new PlayerInfo(p, false));
				RemotePlayer r = new RemotePlayer(mc.level, p);
				r.setId(900000 + i);
				var look = mc.player.getLookAngle().multiply(1, 0, 1).normalize();
				var at = mc.player.position().add(look.scale(3)).add(look.yRot((float) Math.PI / 2).scale(i == 0 ? 0.8 : -0.8));
				r.moveTo(at.x, mc.player.getY(), at.z, mc.player.getYRot() + 180, 0);
				r.yBodyRot = r.yHeadRot = mc.player.getYRot() + 180;
				mc.level.addEntity(r);
			}
		});
		boolean ok = true;
		for (int i = 0; i < 6; i++) {
			ctx.waitTicks(100);
			if (i == 4) System.gc();
			int n = i;
			ctx.runOnClient(mc -> { for (String name : NAMES) System.out.println("[MCPORT-TEST] SKIN " + n + " " + name + " " + describe(mc, name)); });
			ok &= ctx.computeOnClient(mc -> describe(mc, NAMES[0]).endsWith(" OK") && describe(mc, NAMES[1]).endsWith(" OK"));
		}
		ctx.takeScreenshot("skins");
		System.out.println("[MCPORT-TEST] " + (ok ? "PASS both players have the skin of their file" : "FAIL a player without the skin of their file"));
		if (!ok) throw new AssertionError("wrong skins");
	}

	private static String describe(Minecraft mc, String name) {
		var skin = mc.getConnection().getPlayerInfo(UUIDUtil.createOfflinePlayerUUID(name)).getSkin();
		String out = skin.texture() + " " + skin.model() + " cape " + skin.capeTexture();
		var tex = mc.getTextureManager().getTexture(skin.texture());
		if (!(tex instanceof DynamicTexture d) || d.getPixels() == null) return out + " " + tex.getClass().getSimpleName();
		for (String f : NAMES) {
			Path file = mc.gameDirectory.toPath().resolve("cachedImages/skins/" + f + ".png");
			try (var in = Files.newInputStream(file); NativeImage want = NativeImage.read(in)) {
				int same = 0;
				for (int x = 8; x < 16; x++) for (int y = 8; y < 16; y++) if (want.getPixel(x, y) == d.getPixels().getPixel(x, y)) same++;
				if (same == 64 && skin.texture().getNamespace().equals("offlineskinsfix")) return out + " = " + f + ".png" + (f.equals(name) ? " OK" : " WRONG");
			} catch (Exception e) {
				out += " " + e;
			}
		}
		return out + " unknown picture";
	}
}
