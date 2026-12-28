package io.github.alexprox7.offlineskinsfix;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The player as boxes seen from the front: x right, y down, z towards the viewer, one unit per pixel, 16 x 32 x 8. */
public final class SkinModel {
	public enum Part {
		HEAD, BODY, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG;

		public boolean arm() {
			return this == RIGHT_ARM || this == LEFT_ARM;
		}

		Part mirror() {
			return switch (this) {
				case RIGHT_ARM -> LEFT_ARM;
				case LEFT_ARM -> RIGHT_ARM;
				case RIGHT_LEG -> LEFT_LEG;
				case LEFT_LEG -> RIGHT_LEG;
				default -> this;
			};
		}
	}

	/** A side of a box: its rectangle in the picture, and in space the corner of the first pixel with the two edges leaving it. */
	public record Face(int u, int v, int w, int h, Vector3f at, Vector3f s, Vector3f t, float light) {}

	/** Faces in the order front, back, right, left, top, bottom (right and left of the player). */
	public record Box(Part part, boolean outer, List<Face> faces) {}

	/** Pixel of the picture under the mouse. */
	public record Hit(int x, int y) {}

	private static final List<Box> WIDE = build(4), SLIM = build(3);

	private SkinModel() {}

	public static List<Box> boxes(boolean slim) {
		return slim ? SLIM : WIDE;
	}

	private static List<Box> build(int arm) {
		List<Box> out = new ArrayList<>();
		for (int layer = 0; layer < 2; layer++) {
			boolean o = layer == 1;
			add(out, Part.HEAD, o, -4, 0, 8, 8, 8, o ? 32 : 0, 0);
			add(out, Part.BODY, o, -4, 8, 8, 12, 4, 16, o ? 32 : 16);
			add(out, Part.RIGHT_ARM, o, -4 - arm, 8, arm, 12, 4, 40, o ? 32 : 16);
			add(out, Part.LEFT_ARM, o, 4, 8, arm, 12, 4, o ? 48 : 32, 48);
			add(out, Part.RIGHT_LEG, o, -4, 20, 4, 12, 4, 0, o ? 32 : 16);
			add(out, Part.LEFT_LEG, o, 0, 20, 4, 12, 4, o ? 0 : 16, 48);
		}
		return List.copyOf(out);
	}

	private static void add(List<Box> out, Part part, boolean outer, int x, int y, int w, int h, int d, int u, int v) {
		float g = outer ? part == Part.HEAD ? 0.5F : 0.25F : 0;
		float x0 = x - g, x1 = x + w + g, y0 = y - g, y1 = y + h + g, z1 = d / 2F + g, z0 = -z1;
		float sx = x1 - x0, sy = y1 - y0, sz = z1 - z0;
		Vector3f down = new Vector3f(0, sy, 0), toViewer = new Vector3f(0, 0, sz), across = new Vector3f(sx, 0, 0);
		out.add(new Box(part, outer, List.of(
			new Face(u + d, v + d, w, h, new Vector3f(x0, y0, z1), across, down, 1),
			new Face(u + 2 * d + w, v + d, w, h, new Vector3f(x1, y0, z0), new Vector3f(-sx, 0, 0), down, 0.9F),
			new Face(u, v + d, d, h, new Vector3f(x0, y0, z0), toViewer, down, 0.8F),
			new Face(u + d + w, v + d, d, h, new Vector3f(x1, y0, z1), new Vector3f(0, 0, -sz), down, 0.8F),
			new Face(u + d, v, w, d, new Vector3f(x0, y0, z0), across, toViewer, 1),
			new Face(u + d + w, v, w, d, new Vector3f(x0, y1, z0), across, toViewer, 0.65F))));
	}

	/** The rectangle of the picture that holds this pixel, or null where the model uses nothing. */
	public static Face faceAt(int x, int y, boolean slim) {
		for (Box b : boxes(slim)) for (Face f : b.faces) if (inside(f, x, y)) return f;
		return null;
	}

	public static Box boxAt(int x, int y, boolean slim) {
		for (Box b : boxes(slim)) for (Face f : b.faces) if (inside(f, x, y)) return b;
		return null;
	}

	private static boolean inside(Face f, int x, int y) {
		return x >= f.u && x < f.u + f.w && y >= f.v && y < f.v + f.h;
	}

	/** Index of the pixel on the other half of the body, or -1 where the model uses nothing. */
	public static int mirror(int x, int y, boolean slim) {
		List<Box> all = boxes(slim);
		Box b = boxAt(x, y, slim);
		if (b == null) return -1;
		int side = b.faces.indexOf(faceAt(x, y, slim));
		Face f = b.faces.get(side);
		for (Box m : all) {
			if (m.part != b.part.mirror() || m.outer != b.outer) continue;
			Face g = m.faces.get(side == 2 ? 3 : side == 3 ? 2 : side);
			return (g.v + y - f.v) * Skin.SIZE + g.u + f.w - 1 - (x - f.u);
		}
		throw new IllegalStateException();
	}

	/** Turns the model around its middle and puts it on the screen; scale = screen points per pixel of the skin. */
	public static Matrix4f view(float cx, float cy, float scale, float yaw, float pitch) {
		return new Matrix4f().translation(cx, cy, 0).scale(scale).rotateX(-pitch).rotateY(yaw).translate(0, -16, 0);
	}

	public static void draw(GuiGraphics g, ResourceLocation texture, boolean slim, Matrix4f view, Set<Part> parts, boolean inner, boolean outer) {
		g.flush();
		Matrix4f onScreen = new Matrix4f(g.pose().last().pose()).translate(0, 0, 100).mul(view);
		g.drawSpecial(buffers -> {
			VertexConsumer out = buffers.getBuffer(RenderType.guiTextured(texture));
			for (Box b : boxes(slim)) {
				if (!parts.contains(b.part) || !(b.outer ? outer : inner)) continue;
				if (b.outer) for (Face f : b.faces) if (area(view, f) < 0) quad(out, onScreen, f, true); // the inside of clothes, seen through their holes
				for (Face f : b.faces) if (area(view, f) > 0) quad(out, onScreen, f, false);
			}
		});
	}

	public static void draw(GuiGraphics g, ResourceLocation texture, boolean slim, Matrix4f view) {
		draw(g, texture, slim, view, EnumSet.allOf(Part.class), true, true);
	}

	private static void quad(VertexConsumer out, Matrix4f m, Face f, boolean back) {
		float[][] corners = back ? new float[][] {{0, 0}, {1, 0}, {1, 1}, {0, 1}} : new float[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
		for (float[] c : corners) {
			Vector3f p = new Vector3f(f.s).mul(c[0]).add(new Vector3f(f.t).mul(c[1])).add(f.at);
			out.addVertex(m, p.x, p.y, p.z).setUv((f.u + c[0] * f.w) / 64F, (f.v + c[1] * f.h) / 64F).setColor(f.light, f.light, f.light, 1);
		}
	}

	/** Twice the area on the screen: positive when the outside of the face looks at the viewer. */
	private static float area(Matrix4f view, Face f) {
		Vector3f s = view.transformDirection(new Vector3f(f.s)), t = view.transformDirection(new Vector3f(f.t));
		return s.x * t.y - s.y * t.x;
	}

	/** The pixel of one layer under a point of the screen, the nearest to the viewer. */
	public static Hit pick(boolean slim, Matrix4f view, Set<Part> parts, boolean outer, double mx, double my) {
		Hit best = null;
		float bestZ = Float.NEGATIVE_INFINITY;
		for (Box b : boxes(slim)) {
			if (b.outer != outer || !parts.contains(b.part)) continue;
			for (Face f : b.faces) {
				float det = area(view, f);
				if (det <= 1e-4F) continue;
				Vector3f o = view.transformPosition(new Vector3f(f.at)), s = view.transformDirection(new Vector3f(f.s)), t = view.transformDirection(new Vector3f(f.t));
				double dx = mx - o.x, dy = my - o.y, a = (dx * t.y - dy * t.x) / det, c = (s.x * dy - s.y * dx) / det;
				if (a < 0 || a >= 1 || c < 0 || c >= 1) continue;
				float z = (float) (o.z + a * s.z + c * t.z);
				if (z <= bestZ) continue;
				bestZ = z;
				best = new Hit(f.u + (int) (a * f.w), f.v + (int) (c * f.h));
			}
		}
		return best;
	}
}
