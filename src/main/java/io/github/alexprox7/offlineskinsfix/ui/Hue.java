package io.github.alexprox7.offlineskinsfix.ui;

import io.github.alexprox7.offlineskinsfix.Skin;
import io.github.alexprox7.offlineskinsfix.SkinModel;
import java.awt.Color;

/** The main colour of the clothes, for the filter of the search. */
enum Hue {
	ANY, RED, ORANGE, YELLOW, GREEN, BLUE, PURPLE, PINK, BLACK, WHITE;

	static Hue of(int argb) {
		float[] c = Color.RGBtoHSB(argb >> 16 & 255, argb >> 8 & 255, argb & 255, null);
		if (c[2] < 0.22F) return BLACK;
		if (c[1] < 0.2F) return c[2] > 0.6F ? WHITE : BLACK;
		float h = c[0] * 360;
		return h < 15 || h >= 345 ? RED : h < 42 ? ORANGE : h < 70 ? YELLOW : h < 170 ? GREEN : h < 255 ? BLUE : h < 295 ? PURPLE : PINK;
	}

	/** At least a third of the body, arms and legs. */
	boolean matches(Skin s) {
		if (this == ANY) return true;
		int all = 0, same = 0;
		for (var box : SkinModel.boxes(s.slim())) {
			if (box.part() == SkinModel.Part.HEAD) continue;
			for (var f : box.faces()) for (int x = f.u(); x < f.u() + f.w(); x++) for (int y = f.v(); y < f.v() + f.h(); y++) {
				int c = s.get(x, y);
				if (box.outer() && c >>> 24 < 128) continue;
				all++;
				if (of(c) == this) same++;
			}
		}
		return same * 3 >= all;
	}
}
