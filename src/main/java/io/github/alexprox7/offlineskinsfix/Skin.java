package io.github.alexprox7.offlineskinsfix;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** The 64x64 pixels (ARGB) of a skin. */
public final class Skin {
	public static final int SIZE = 64;
	/** A 64x64 picture without compression, plus the PNG frame around it. */
	public static final int MAX_BYTES = 20_000;
	public final int[] px;

	public Skin(int[] px) {
		this.px = px;
	}

	public Skin copy() {
		return new Skin(px.clone());
	}

	public int get(int x, int y) {
		return px[y * SIZE + x];
	}

	public void set(int x, int y, int argb) {
		px[y * SIZE + x] = argb;
	}

	/** Slim skins leave empty the last columns of the arms. */
	public boolean slim() {
		return get(55, 20) >>> 24 == 0;
	}

	/** Moves the arms between 4 and 3 pixels: the faces keep their left part, the missing column repeats the one next to it. */
	public void setSlim(boolean slim) {
		if (slim == slim()) return;
		Skin old = copy();
		var from = SkinModel.boxes(!slim);
		var to = SkinModel.boxes(slim);
		for (int i = 0; i < from.size(); i++) {
			if (!from.get(i).part().arm()) continue;
			for (var f : from.get(i).faces()) fill(f, 0);
		}
		for (int i = 0; i < from.size(); i++) {
			if (!from.get(i).part().arm()) continue;
			for (int k = 0; k < 6; k++) {
				var a = from.get(i).faces().get(k);
				var b = to.get(i).faces().get(k);
				for (int x = 0; x < b.w(); x++) for (int y = 0; y < b.h(); y++) set(b.u() + x, b.v() + y, old.get(a.u() + Math.min(x, a.w() - 1), a.v() + y));
			}
		}
		if (!slim) set(55, 20, get(55, 20) | 0xFF000000); // the mark of a wide skin, also when that pixel was erased
	}

	private void fill(SkinModel.Face f, int argb) {
		for (int x = 0; x < f.w(); x++) for (int y = 0; y < f.h(); y++) set(f.u() + x, f.v() + y, argb);
	}

	/** What the game draws: the body under the clothes is never see-through. */
	public Skin opaqueBody() {
		Skin s = copy();
		for (var box : SkinModel.boxes(slim())) {
			if (box.outer()) continue;
			for (var f : box.faces()) for (int x = 0; x < f.w(); x++) for (int y = 0; y < f.h(); y++) s.set(f.u() + x, f.v() + y, get(f.u() + x, f.v() + y) | 0xFF000000);
		}
		return s;
	}

	public boolean hasOuterLayer() {
		for (var box : SkinModel.boxes(slim()))
			if (box.outer()) for (var f : box.faces()) for (int x = 0; x < f.w(); x++) for (int y = 0; y < f.h(); y++) if (get(f.u() + x, f.v() + y) >>> 24 != 0) return true;
		return false;
	}

	/** A 64x64 skin, or an old 64x32 one with the left arm and leg made from the right ones. */
	public static Skin read(byte[] png) throws IOException {
		int w = png.length < 24 ? 0 : size(png, 16), h = png.length < 24 ? 0 : size(png, 20);
		if (w != SIZE || h != SIZE && h != 32) throw new IOException("a skin is 64x64 pixels, this picture is " + w + "x" + h);
		try (NativeImage image = NativeImage.read(png)) {
			Skin s = new Skin(new int[SIZE * SIZE]);
			for (int y = 0; y < h; y++) for (int x = 0; x < SIZE; x++) s.set(x, y, image.getPixel(x, y));
			if (h == 32) {
				boolean hat = false; // old skins without a hat often fill its place with one colour
				for (int x = 32; x < 64; x++) for (int y = 0; y < 16; y++) hat |= s.get(x, y) >>> 24 < 128;
				if (!hat) for (int x = 32; x < 64; x++) for (int y = 0; y < 16; y++) s.set(x, y, 0);
				for (var box : SkinModel.boxes(false)) {
					if (box.outer() || box.part() != SkinModel.Part.RIGHT_ARM && box.part() != SkinModel.Part.RIGHT_LEG) continue;
					for (var f : box.faces()) for (int x = 0; x < f.w(); x++) for (int y = 0; y < f.h(); y++) {
						int to = SkinModel.mirror(f.u() + x, f.v() + y, false);
						s.px[to] = s.get(f.u() + x, f.v() + y);
					}
				}
				s.set(55, 20, s.get(55, 20) | 0xFF000000);
			}
			return s;
		}
	}

	private static int size(byte[] b, int at) {
		return (b[at] & 255) << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255;
	}

	public static Skin read(Path file) throws IOException {
		return read(Files.readAllBytes(file));
	}

	public NativeImage toImage() {
		NativeImage image = new NativeImage(SIZE, SIZE, false);
		for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) image.setPixel(x, y, get(x, y));
		return image;
	}

	public byte[] toPng() throws IOException {
		Path tmp = Files.createTempFile("skin", ".png"); // the game can only write pictures to files
		try (NativeImage image = toImage()) {
			image.writeToFile(tmp);
			return Files.readAllBytes(tmp);
		} finally {
			Files.deleteIfExists(tmp);
		}
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof Skin s && Arrays.equals(px, s.px);
	}

	@Override
	public int hashCode() {
		return Arrays.hashCode(px);
	}
}
