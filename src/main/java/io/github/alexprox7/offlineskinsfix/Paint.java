package io.github.alexprox7.offlineskinsfix;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

/** The drawing tools: every change goes through here, so that it can be mirrored and undone. */
public final class Paint {
	public enum Tool { PENCIL, ERASER, FILL, PICKER, LIGHTEN, DARKEN, NOISE }

	private static final int HISTORY = 100;
	public Skin skin;
	public boolean mirror, dirty;
	private final Deque<int[]> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
	private final boolean[] touched = new boolean[Skin.SIZE * Skin.SIZE]; // lighten, darken and noise once per stroke
	private final Random random = new Random();

	public Paint(Skin skin) {
		this.skin = skin;
	}

	/** Call before every stroke or whole-skin change. */
	public void begin() {
		undo.push(skin.px.clone());
		if (undo.size() > HISTORY) undo.removeLast();
		redo.clear();
		java.util.Arrays.fill(touched, false);
		dirty = true;
	}

	public boolean undo() {
		return swap(undo, redo);
	}

	public boolean redo() {
		return swap(redo, undo);
	}

	private boolean swap(Deque<int[]> from, Deque<int[]> to) {
		if (from.isEmpty()) return false;
		to.push(skin.px.clone());
		System.arraycopy(from.pop(), 0, skin.px, 0, skin.px.length);
		dirty = true;
		return true;
	}

	/** One touch of a tool, brush x brush pixels, never over the edge of the face that was touched. */
	public void apply(Tool tool, int x, int y, int color, int brush) {
		boolean slim = skin.slim();
		var face = SkinModel.faceAt(x, y, slim);
		if (face == null) return;
		if (tool == Tool.FILL) {
			fill(face, x, y, color);
			return;
		}
		int from = -(brush - 1) / 2;
		for (int i = from; i < from + brush; i++) for (int j = from; j < from + brush; j++) {
			int a = x + i, b = y + j;
			if (a < face.u() || a >= face.u() + face.w() || b < face.v() || b >= face.v() + face.h()) continue;
			pixel(tool, b * Skin.SIZE + a, color);
			if (mirror) pixel(tool, SkinModel.mirror(a, b, slim), color);
		}
	}

	private void pixel(Tool tool, int at, int color) {
		int old = skin.px[at];
		switch (tool) {
			case PENCIL -> put(at, color);
			case ERASER -> put(at, 0);
			case LIGHTEN, DARKEN, NOISE -> {
				if (touched[at] || old >>> 24 == 0) return;
				touched[at] = true;
				put(at, shade(old, tool == Tool.LIGHTEN ? 12 : tool == Tool.DARKEN ? -12 : random.nextInt(25) - 12));
			}
			default -> { }
		}
	}

	/** The base layer cannot be erased: a see-through pixel there turns black in the game, and one of them marks slim arms. */
	private void put(int at, int argb) {
		var box = SkinModel.boxAt(at % Skin.SIZE, at / Skin.SIZE, skin.slim());
		skin.px[at] = !box.outer() ? argb >>> 24 == 0 ? 0xFFFFFFFF : argb | 0xFF000000 : argb;
	}

	private void fill(SkinModel.Face f, int x, int y, int color) {
		int target = skin.get(x, y);
		boolean slim = skin.slim();
		boolean[] seen = new boolean[Skin.SIZE * Skin.SIZE];
		Deque<Integer> todo = new ArrayDeque<>();
		todo.push(y * Skin.SIZE + x);
		while (!todo.isEmpty()) {
			int at = todo.pop(), a = at % Skin.SIZE, b = at / Skin.SIZE;
			if (a < f.u() || a >= f.u() + f.w() || b < f.v() || b >= f.v() + f.h() || seen[at] || skin.px[at] != target) continue;
			seen[at] = true;
			if (a > 0) todo.push(at - 1);
			if (a < Skin.SIZE - 1) todo.push(at + 1);
			if (b > 0) todo.push(at - Skin.SIZE);
			if (b < Skin.SIZE - 1) todo.push(at + Skin.SIZE);
		}
		for (int at = 0; at < seen.length; at++) {
			if (!seen[at]) continue;
			put(at, color);
			if (mirror) put(SkinModel.mirror(at % Skin.SIZE, at / Skin.SIZE, slim), color);
		}
	}

	static int shade(int argb, int by) {
		int out = argb & 0xFF000000;
		for (int s = 0; s <= 16; s += 8) out |= Math.max(0, Math.min(255, (argb >> s & 255) + by)) << s;
		return out;
	}
}
