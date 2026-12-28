package io.github.alexprox7.offlineskinsfix.test;

import static io.github.alexprox7.offlineskinsfix.test.WardrobeTest.check;
import static io.github.alexprox7.offlineskinsfix.test.WardrobeTest.plain;

import io.github.alexprox7.offlineskinsfix.OfflineSkinsFix;
import io.github.alexprox7.offlineskinsfix.Skin;
import io.github.alexprox7.offlineskinsfix.SkinFiles;
import io.github.alexprox7.offlineskinsfix.SkinNet;
import java.io.IOException;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.level.GameType;

/** Two games on the same PC, joined as in a LAN world, each with its own folder. */
final class TwoPlayersTest {
	private static final String HOST = "Ospitante", GUEST = "Ospite2";
	private static final int PORT = 25599, GREEN = 0xFF00FF00, YELLOW = 0xFFFFFF00, PINK = 0xFFFF00FF, WHITE = 0xFFFFFFFF, GRAY = 0xFF808080;

	private TwoPlayersTest() {}

	static void run(ClientGameTestContext ctx, boolean host) {
		try {
			String me = host ? HOST : GUEST, other = host ? GUEST : HOST;
			SkinFiles.write(SkinFiles.active(me), plain(host ? GREEN : YELLOW).toPng());
			SkinFiles.write(SkinFiles.preset(me, "Festa"), plain(GRAY).toPng());
			if (!host) {
				join(ctx, other, me);
				return;
			}
			try (var sp = ctx.worldBuilder().create()) {
				ctx.runOnClient(mc -> {
					mc.getSingleplayerServer().setUsesAuthentication(false);
					check(mc.getSingleplayerServer().publishServer(GameType.CREATIVE, false, PORT), "world open to the network");
				});
				until(ctx, () -> color(SkinFiles.active(GUEST)) == YELLOW, "HOST: skin of the guest written on this PC");
				until(ctx, () -> color(SkinFiles.preset(GUEST, "Festa")) == GRAY, "HOST: preset of the guest written on this PC");
				until(ctx, () -> seen(ctx, GUEST) == YELLOW, "HOST: the guest is seen with it");
				until(ctx, () -> color(SkinFiles.active(GUEST)) == PINK && seen(ctx, GUEST) == PINK, "HOST: new skin of the guest written and seen while playing");
				until(ctx, () -> !Files.exists(SkinFiles.preset(GUEST, "Festa")), "HOST: preset deleted by the guest is gone here too");
				SkinFiles.write(SkinFiles.local(GUEST), plain(GREEN).toPng()); // seen by the host only, before the last change arrives
				ctx.runOnClient(mc -> io.github.alexprox7.offlineskinsfix.FileSkins.refresh(GUEST));
				check(seen(ctx, GUEST) == GREEN, "HOST: the guest has another skin on this PC only");
				wear(ctx, WHITE);
				until(ctx, () -> ctx.computeOnClient(mc -> mc.getSingleplayerServer().getPlayerList().getPlayerCount()) == 1, "HOST: the guest has finished");
			}
			System.out.println("[MCPORT-TEST] HOST ALL PASSED");
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	private static void join(ClientGameTestContext ctx, String other, String me) {
		until(ctx, () -> {
			try (Socket s = new Socket("127.0.0.1", PORT)) {
				return true;
			} catch (IOException e) {
				return false;
			}
		}, "GUEST: the world is open");
		ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString("127.0.0.1:" + PORT),
			new ServerData("test", "127.0.0.1:" + PORT, ServerData.Type.OTHER), false, null));
		until(ctx, () -> ctx.computeOnClient(mc -> mc.player != null), "GUEST: entered");
		until(ctx, () -> color(SkinFiles.active(other)) == GREEN && seen(ctx, other) == GREEN, "GUEST: skin of the host written and seen");
		until(ctx, () -> color(SkinFiles.preset(other, "Festa")) == GRAY, "GUEST: preset of the host written on this PC");
		check(color(SkinFiles.active(me)) == YELLOW, "GUEST: the own skin is not touched by the host");
		ctx.waitTicks(100); // the host looks at the first skin
		wear(ctx, PINK);
		ctx.runOnClient(mc -> {
			try {
				Files.delete(SkinFiles.preset(me, "Festa"));
			} catch (IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
			SkinNet.send("Festa");
		});
		until(ctx, () -> color(SkinFiles.active(other)) == WHITE && seen(ctx, other) == WHITE, "GUEST: new skin of the host written and seen while playing");
		ctx.waitTicks(40);
		check(color(SkinFiles.active(me)) == PINK && seen(ctx, me) == PINK, "GUEST: nothing arrives of the skin only the host sees");
		System.out.println("[MCPORT-TEST] GUEST ALL PASSED");
		ctx.runOnClient(mc -> {
			mc.level.disconnect();
			mc.disconnect();
			mc.setScreen(new TitleScreen());
		});
		ctx.waitTicks(20);
	}

	private static void wear(ClientGameTestContext ctx, int color) {
		ctx.runOnClient(mc -> {
			try {
				OfflineSkinsFix.wear(plain(color));
			} catch (IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		});
	}

	/** Colour of the face in a file, 0 without a file. */
	private static int color(Path file) {
		try {
			return Files.exists(file) ? Skin.read(file).get(10, 10) : 0;
		} catch (IOException e) {
			return 0;
		}
	}

	/** Colour of the face the game shows on this player. */
	private static int seen(ClientGameTestContext ctx, String player) {
		return ctx.computeOnClient(mc -> {
			var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(player);
			return info != null && mc.getTextureManager().getTexture(info.getSkin().texture()) instanceof DynamicTexture d && d.getPixels() != null ? d.getPixels().getPixel(10, 10) : 0;
		});
	}

	private static void until(ClientGameTestContext ctx, BooleanSupplier done, String what) {
		long end = System.currentTimeMillis() + 90_000;
		while (!done.getAsBoolean() && System.currentTimeMillis() < end) ctx.waitTicks(5);
		check(done.getAsBoolean(), what);
	}
}
