package io.github.alexprox7.offlineskinsfix.test;

import io.github.alexprox7.offlineskinsfix.FileSkins;
import io.github.alexprox7.offlineskinsfix.Paint;
import io.github.alexprox7.offlineskinsfix.Skin;
import io.github.alexprox7.offlineskinsfix.SkinFiles;
import io.github.alexprox7.offlineskinsfix.SkinModel;
import io.github.alexprox7.offlineskinsfix.SkinNet;
import io.github.alexprox7.offlineskinsfix.ui.LibraryScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The wardrobe: the pixel rules without the game, then the screens as a player uses them. */
final class WardrobeTest {
	private WardrobeTest() {}

	static void check(boolean ok, String what) {
		System.out.println("[MCPORT-TEST] " + (ok ? "PASS " : "FAIL ") + what);
		if (!ok) throw new AssertionError(what);
	}

	static Skin plain(int argb) {
		Skin s = new Skin(new int[4096]);
		java.util.Arrays.fill(s.px, argb);
		return s;
	}

	static void rules() throws Exception {
		for (boolean slim : new boolean[] {false, true}) {
			var used = new HashSet<Integer>();
			boolean twice = false, back = true;
			for (var b : SkinModel.boxes(slim)) for (var f : b.faces()) for (int x = f.u(); x < f.u() + f.w(); x++) for (int y = f.v(); y < f.v() + f.h(); y++) {
				twice |= !used.add(y * 64 + x);
				int m = SkinModel.mirror(x, y, slim);
				back &= SkinModel.mirror(m % 64, m / 64, slim) == y * 64 + x;
			}
			check(!twice && used.size() == (slim ? 3264 - 128 : 3264), "every pixel belongs to one face, slim " + slim + " " + used.size());
			check(back, "the mirror of the mirror is the same pixel, slim " + slim);
		}
		var front = SkinModel.view(100, 100, 2, 0, 0);
		var all = EnumSet.allOf(SkinModel.Part.class);
		check(new SkinModel.Hit(8, 8).equals(SkinModel.pick(false, front, all, false, 92.5, 68.5)), "front view: top left of the head is the first pixel of the face");
		check(new SkinModel.Hit(44, 20).equals(SkinModel.pick(false, front, all, false, 84.5, 84.5)), "front view: the right arm is on the left");
		var behind = SkinModel.view(100, 100, 2, (float) Math.PI, 0);
		check(new SkinModel.Hit(24, 8).equals(SkinModel.pick(false, behind, all, false, 92.5, 68.5)), "back view: first pixel of the back of the head");
		check(SkinModel.pick(false, front, all, false, 100, 200) == null, "nothing beside the model");

		Skin s = plain(0xFF102030);
		s.setSlim(true);
		check(s.slim(), "slim arms");
		s.setSlim(false);
		check(!s.slim() && s.equals(plain(0xFF102030)) , "back to wide arms without holes");
		Paint p = new Paint(plain(0xFF102030));
		p.mirror = true;
		p.begin();
		p.apply(Paint.Tool.PENCIL, 8, 8, 0xFFFF0000, 1);
		check(p.skin.get(8, 8) == 0xFFFF0000 && p.skin.get(15, 8) == 0xFFFF0000 && p.skin.get(9, 8) == 0xFF102030, "mirrored pencil");
		p.begin();
		p.mirror = false;
		p.apply(Paint.Tool.FILL, 20, 20, 0xFF00FF00, 1);
		check(p.skin.get(27, 31) == 0xFF00FF00 && p.skin.get(28, 20) == 0xFF102030, "fill stops at the edge of the face");
		p.begin();
		p.apply(Paint.Tool.ERASER, 40, 8, 0, 3);
		check(p.skin.get(40, 8) == 0 && p.skin.get(39, 8) == 0xFF102030, "eraser on the hat, inside its face");
		check(p.undo() && p.undo() && p.undo() && !p.undo() && p.skin.equals(plain(0xFF102030)), "undo to the beginning");
		check(p.redo() && p.skin.get(15, 8) == 0xFFFF0000, "redo");
		check(Skin.read(p.skin.toPng()).equals(p.skin), "saved and read again");
		check(plain(0x80FF8040).toPng().length <= Skin.MAX_BYTES, "small enough to be sent");
		var noise = new java.util.Random(1);
		Skin worst = new Skin(noise.ints(4096).toArray());
		check(worst.toPng().length <= Skin.MAX_BYTES, "the largest possible picture can be sent: " + worst.toPng().length);
		for (String bad : new String[] {"../x", "a/b", "con", "a.", " a", "a ", "", "x\\y", "COM1"}) check(!SkinFiles.PRESET.matcher(bad).matches(), "refused name [" + bad + "]");
		check(SkinFiles.clean("  Città: <1>  ").equals("Città 1") && SkinFiles.clean("///").equals("Skin"), "cleaned names");
	}

	/** A press on the button with this text, as the player sees it. */
	static void press(ClientGameTestContext ctx, String key) {
		ctx.runOnClient(mc -> {
			String text = Component.translatable("offlineskinsfix." + key).getString();
			var b = mc.screen.children().stream().filter(w -> w instanceof AbstractWidget a && a.getMessage().getString().equals(text)).map(w -> (AbstractWidget) w).findFirst()
				.orElseThrow(() -> new AssertionError("no button " + text + " in " + mc.screen));
			check(b.active, "button " + key + " can be used");
			b.onClick(b.getX() + 2, b.getY() + 2);
		});
		ctx.waitTicks(3);
	}

	static void screens(ClientGameTestContext ctx, String where) {
		ctx.waitTicks(20);
		ctx.takeScreenshot(where + "_menu");
		press(ctx, "button");
		ctx.runOnClient(mc -> check(mc.screen instanceof LibraryScreen, "the button opens the wardrobe"));
		ctx.takeScreenshot(where + "_mine");
	}

	/** Draw with the mouse on the model, save and wear. */
	static void editor(ClientGameTestContext ctx) throws Exception {
		press(ctx, "new");
		ctx.waitTicks(5);
		ctx.runOnClient(mc -> {
			var s = mc.screen;
			((EditBox) s.children().stream().filter(w -> w instanceof EditBox).findFirst().orElseThrow()).setValue("Prova disegno");
			double x = s.width * 0.6, y = s.height * 0.3;
			s.mouseClicked(x, y, 0);
			for (int i = 0; i < 12; i++) s.mouseDragged(x, y + i * 5, 0, 0, 5);
			s.mouseReleased(x, y + 55, 0);
		});
		ctx.waitTicks(3);
		ctx.takeScreenshot("editor");
		press(ctx, "save_use");
		String me = ctx.computeOnClient(mc -> mc.getUser().getName());
		Skin steve = ctx.computeOnClient(mc -> {
			try (var in = mc.getResourceManager().open(LibraryScreen.STEVE)) {
				return Skin.read(in.readAllBytes());
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		});
		Skin worn = Skin.read(SkinFiles.active(me));
		int changed = 0;
		for (int i = 0; i < 4096; i++) if (worn.px[i] != steve.px[i]) changed++;
		check(changed > 7 && changed < 60, "drawn on the model with the mouse: " + changed + " pixels");
		check(Skin.read(SkinFiles.preset(me, "Prova disegno")).equals(worn), "saved as a preset and worn");
	}

	/** Files dropped on the window: the new skin, the old 64x32 shape, and what must be refused. */
	static void dropped(ClientGameTestContext ctx) throws Exception {
		Path dir = Files.createTempDirectory("skins");
		Files.write(dir.resolve("Rossa bella.PNG"), plain(0xFFFF0000).toPng());
		for (int[] size : new int[][] {{64, 32}, {128, 128}}) {
			var image = new java.awt.image.BufferedImage(size[0], size[1], java.awt.image.BufferedImage.TYPE_INT_ARGB);
			for (int x = 0; x < size[0]; x++) for (int y = 0; y < size[1]; y++) image.setRGB(x, y, 0xFF00FF00);
			javax.imageio.ImageIO.write(image, "png", dir.resolve("Verde " + size[1] + ".png").toFile());
		}
		Files.writeString(dir.resolve("testo.png"), "not a picture");
		String me = ctx.computeOnClient(mc -> mc.getUser().getName());
		ctx.runOnClient(mc -> mc.screen.onFilesDrop(java.util.List.of(dir.resolve("Rossa bella.PNG"), dir.resolve("Verde 32.png"))));
		check(Skin.read(SkinFiles.preset(me, "Rossa bella")).get(10, 10) == 0xFFFF0000, "dropped PNG is among the skins");
		check(Skin.read(SkinFiles.preset(me, "Verde 32")).get(36, 52) == 0xFF00FF00, "dropped 64x32 PNG converted, left arm included");
		int before = SkinFiles.presets(me).size();
		for (String bad : new String[] {"Verde 128.png", "testo.png"}) ctx.runOnClient(mc -> mc.screen.onFilesDrop(java.util.List.of(dir.resolve(bad))));
		check(SkinFiles.presets(me).size() == before, "HD picture and text refused, the game goes on");
		ctx.waitTicks(3);
		ctx.takeScreenshot("dropped");
	}

	static void online(ClientGameTestContext ctx) {
		press(ctx, "tab.online");
		ctx.waitTicks(120);
		ctx.takeScreenshot("online");
	}

	static void close(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> { while (mc.screen instanceof LibraryScreen) mc.screen.onClose(); });
	}

	private static boolean stored(ClientGameTestContext ctx, java.lang.reflect.Method store, SkinNet.Payload p) {
		return ctx.computeOnClient(mc -> {
			try {
				return (boolean) store.invoke(null, p);
			} catch (ReflectiveOperationException e) {
				throw new RuntimeException(e);
			}
		});
	}

	/** What the host does with the skins that arrive from another player. */
	static void network(ClientGameTestContext ctx) throws Exception {
		var store = SkinNet.class.getDeclaredMethod("store", SkinNet.Payload.class);
		store.setAccessible(true);
		byte[] red = plain(0xFFFF0000).toPng();
		check(stored(ctx, store, new SkinNet.Payload("Ospite1", "", red)) && Files.exists(SkinFiles.active("Ospite1")), "worn skin of another player stored");
		check(stored(ctx, store, new SkinNet.Payload("Ospite1", "Festa", red)) && SkinFiles.presets("Ospite1").contains("Festa"), "preset of another player stored");
		check(stored(ctx, store, new SkinNet.Payload("Ospite1", "Festa", new byte[0])) && !SkinFiles.presets("Ospite1").contains("Festa"), "preset deleted");
		check(!stored(ctx, store, new SkinNet.Payload("../Ospite1", "", red)), "path in the player name refused");
		check(!stored(ctx, store, new SkinNet.Payload("Ospite1", "../../x", red)), "path in the preset name refused");
		check(!stored(ctx, store, new SkinNet.Payload("Ospite1", "", new byte[] {1, 2, 3})), "not a picture: refused");
	}

	/** The own skin in a world: worn from the pause menu, seen by the game, copied to the host. */
	static void inWorld(ClientGameTestContext ctx, TestSingleplayerContext sp) throws Exception {
		String me = ctx.computeOnClient(mc -> mc.getUser().getName());
		Skin blue = plain(0xFF2040FF);
		SkinFiles.write(SkinFiles.preset(me, "Blu"), blue.toPng());
		ctx.runOnClient(mc -> mc.setScreen(new PauseScreen(true)));
		screens(ctx, "pause");
		ctx.runOnClient(mc -> { // the card called Blu, found by clicking the cards one by one
			var s = mc.screen;
			outer:
			for (int y = 40; y < s.height - 40; y += 76) for (int x = 140; x < s.width - 20; x += 52) {
				s.mouseClicked(x, y, 0);
				if (selected(s).equals("Blu")) break outer;
			}
			check(selected(s).equals("Blu"), "card chosen with a click");
		});
		press(ctx, "use");
		check(Skin.read(SkinFiles.active(me)).equals(blue), "worn from the pause menu");
		ctx.waitTicks(10);
		check(ctx.computeOnClient(mc -> mc.player.getSkin().texture().getNamespace().equals("offlineskinsfix")), "the game shows the file of the player");
		check(ctx.computeOnClient(mc -> mc.getTextureManager().getTexture(mc.player.getSkin().texture()) instanceof net.minecraft.client.renderer.texture.DynamicTexture d
			&& d.getPixels().getPixel(10, 10) == 0xFF2040FF), "and it is the new one, without restarting");
		SkinFiles.write(SkinFiles.local(me), plain(0xFF00FF00).toPng());
		SkinFiles.write(SkinFiles.local("Notch"), plain(0xFFFFFF00).toPng());
		ctx.runOnClient(mc -> FileSkins.refreshAll());
		check(face(ctx, me) == 0xFF00FF00 && face(ctx, "Notch") == 0xFFFFFF00, "skins only for this PC are shown, on me and on another player");
		check(Skin.read(SkinFiles.active(me)).equals(blue), "the skin for everybody has not changed");
		check(!SkinFiles.players().contains("local") && !SkinFiles.presets(me).contains("local"), "local skins are not in the lists that are sent");
		ctx.takeScreenshot("local");
		pressStart(ctx, "local");
		check(face(ctx, me) == 0xFF2040FF && face(ctx, "Notch") == 0xFFFF0000, "switch off: the same skins as everybody");
		pressStart(ctx, "local");
		check(face(ctx, me) == 0xFF00FF00, "switch on again");
		pressStart(ctx, "for.all"); // now: me, on this PC only
		press(ctx, "restore");
		check(face(ctx, me) == 0xFF2040FF && !Files.exists(SkinFiles.local(me)) && Files.exists(SkinFiles.local("Notch")), "removed for me only");
		press(ctx, "use");
		check(Files.exists(SkinFiles.local(me)) && Skin.read(SkinFiles.active(me)).equals(blue), "worn on this PC only from the screen");
		Files.delete(SkinFiles.local("Notch"));
		Files.delete(SkinFiles.local(me));
		ctx.runOnClient(mc -> FileSkins.refreshAll());
		press(ctx, "tab.friends");
		ctx.takeScreenshot("friends");
		close(ctx);
		ctx.runOnClient(mc -> { if (mc.screen != null) mc.screen.onClose(); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); });
		ctx.waitTicks(20);
		ctx.takeScreenshot("worn");
	}

	/** A button whose text starts with this. */
	private static void pressStart(ClientGameTestContext ctx, String key) {
		ctx.runOnClient(mc -> {
			String text = Component.translatable("offlineskinsfix." + key).getString();
			var b = mc.screen.children().stream().filter(w -> w instanceof CycleButton<?> a && a.getMessage().getString().startsWith(text)).map(w -> (AbstractWidget) w).findFirst()
				.orElseThrow(() -> new AssertionError("no button " + text));
			b.onClick(b.getX() + 2, b.getY() + 2);
		});
		ctx.waitTicks(3);
	}

	/** Colour of the face the game shows on this player. */
	static int face(ClientGameTestContext ctx, String player) {
		return ctx.computeOnClient(mc -> {
			var info = mc.getConnection().getOnlinePlayers().stream().filter(i -> i.getProfile().getName().equals(player)).findFirst().orElse(null);
			return info != null && mc.getTextureManager().getTexture(info.getSkin().texture()) instanceof net.minecraft.client.renderer.texture.DynamicTexture d ? d.getPixels().getPixel(10, 10) : 0;
		});
	}

	private static String selected(Screen s) {
		try {
			var f = LibraryScreen.class.getDeclaredField("selected");
			f.setAccessible(true);
			Object e = f.get(s);
			if (e == null) return "";
			var t = e.getClass().getDeclaredField("title");
			t.setAccessible(true);
			return (String) t.get(e);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}
}
