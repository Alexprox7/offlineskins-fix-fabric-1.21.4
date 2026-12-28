package io.github.alexprox7.offlineskinsfix.ui;

import io.github.alexprox7.offlineskinsfix.OfflineSkinsFix;
import io.github.alexprox7.offlineskinsfix.Paint;
import io.github.alexprox7.offlineskinsfix.Paint.Tool;
import io.github.alexprox7.offlineskinsfix.Skin;
import io.github.alexprox7.offlineskinsfix.SkinFiles;
import io.github.alexprox7.offlineskinsfix.SkinModel;
import io.github.alexprox7.offlineskinsfix.SkinModel.Hit;
import io.github.alexprox7.offlineskinsfix.SkinModel.Part;
import io.github.alexprox7.offlineskinsfix.SkinNet;
import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;

/** Draws on the skin, on the flat picture and on the model. */
public final class EditorScreen extends Screen {
	private static final int TOOLS = 44, COLORS = 92, TOP = 6;
	private static final List<Integer> RECENT = new ArrayList<>();
	private static float[] hsb = {0.55F, 0.7F, 0.8F};
	private static Tool tool = Tool.PENCIL;
	private static int brush = 1;
	private static boolean grid = true;
	private final Screen parent;
	private final Paint paint;
	private final Look look;
	private final Set<Part> parts = EnumSet.allOf(Part.class);
	private final List<Integer> palette;
	private String name, status = "";
	private String preset; // the file being changed, null for a new skin
	private boolean outer;
	private float yaw = 0.45F, pitch = 0.1F, zoom = 1;
	private EditBox nameBox, hexBox;
	private int drag; // 0 nothing, 1 drawing on the picture, 2 on the model, 3 turning, 4 colour square, 5 hue bar
	private double lastX, lastY;

	EditorScreen(Screen parent, Skin skin, String name, String preset) {
		super(LibraryScreen.tr("editor"));
		this.parent = parent;
		this.name = name;
		this.preset = preset;
		paint = new Paint(skin);
		look = new Look(skin);
		Map<Integer, Integer> count = new HashMap<>();
		for (int c : skin.px) if (c >>> 24 == 255) count.merge(c, 1, Integer::sum);
		palette = count.entrySet().stream().sorted(Map.Entry.<Integer, Integer>comparingByValue(Comparator.reverseOrder())).limit(24).map(Map.Entry::getKey).toList();
	}

	/** An item of the game as an icon: no new pictures to draw. */
	private final class Icon extends AbstractButton {
		private final ItemStack item;
		private final Runnable press;
		private final BooleanSupplier on;

		Icon(int at, Item item, String key, Runnable press, BooleanSupplier on) {
			super(4 + at % 2 * 21, TOP + at / 2 * 21, 20, 20, LibraryScreen.tr("tool." + key));
			this.item = new ItemStack(item);
			this.press = press;
			this.on = on;
			setTooltip(Tooltip.create(getMessage()));
		}

		@Override
		public void onPress() {
			press.run();
		}

		@Override
		protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
			g.fill(getX(), getY(), getX() + width, getY() + height, on.getAsBoolean() ? 0xFF4A7A9C : isHoveredOrFocused() ? 0xFF606060 : 0xFF303030);
			g.renderOutline(getX(), getY(), width, height, on.getAsBoolean() ? 0xFFFFFFFF : 0xFF000000);
			g.renderItem(item, getX() + 2, getY() + 2);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput out) {
			defaultButtonNarrationText(out);
		}
	}

	private static final Item[] TOOL_ICONS = {Items.BRUSH, Items.SPONGE, Items.LAVA_BUCKET, Items.SPYGLASS, Items.GLOWSTONE_DUST, Items.INK_SAC, Items.GRAVEL};

	@Override
	protected void init() {
		int i = 0;
		for (Tool t : Tool.values()) addRenderableWidget(new Icon(i++, TOOL_ICONS[t.ordinal()], t.name().toLowerCase(), () -> tool = t, () -> tool == t));
		addRenderableWidget(new Icon(i++, Items.SLIME_BALL, "brush", () -> brush = brush % 3 + 1, () -> brush > 1));
		addRenderableWidget(new Icon(i++, Items.ARROW, "undo", () -> { if (paint.undo()) look.changed(); }, () -> false));
		addRenderableWidget(new Icon(i++, Items.SPECTRAL_ARROW, "redo", () -> { if (paint.redo()) look.changed(); }, () -> false));
		addRenderableWidget(new Icon(i++, Items.ENDER_EYE, "mirror", () -> paint.mirror = !paint.mirror, () -> paint.mirror));
		addRenderableWidget(new Icon(i++, Items.IRON_BARS, "grid", () -> grid = !grid, () -> grid));
		addRenderableWidget(new Icon(i++, Items.LEATHER_CHESTPLATE, "outer", () -> outer = !outer, () -> outer));
		addRenderableWidget(new Icon(i++, Items.ARMOR_STAND, "slim", () -> {
			paint.begin();
			paint.skin.setSlim(!paint.skin.slim());
			look.changed();
		}, () -> paint.skin.slim()));
		int y = height - 24;
		nameBox = addRenderableWidget(new EditBox(font, 4, y + 1, Math.max(70, width - 4 - 3 * 92 - 4), 18, LibraryScreen.tr("name")));
		nameBox.setMaxLength(32);
		nameBox.setValue(name);
		nameBox.setResponder(s -> name = s);
		addRenderableWidget(Button.builder(LibraryScreen.tr("save"), b -> save(false)).bounds(width - 3 * 92, y, 90, 20).build());
		addRenderableWidget(Button.builder(LibraryScreen.tr("save_use"), b -> save(true)).bounds(width - 2 * 92, y, 90, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(width - 92, y, 88, 20).build());
		hexBox = addRenderableWidget(new EditBox(font, colorsX(), TOP + 82, 62, 14, LibraryScreen.tr("hex")));
		hexBox.setMaxLength(7);
		hexBox.setFilter(s -> s.matches("#?[0-9a-fA-F]{0,6}"));
		showHex();
		hexBox.setResponder(s -> {
			String h = s.replace("#", "");
			if (h.length() == 6 && hexBox.isFocused()) hsb = hsb(Integer.parseInt(h, 16));
		});
	}

	private static float[] hsb(int rgb) {
		return Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
	}

	private static int color() {
		return Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]) | 0xFF000000;
	}

	private void showHex() {
		boolean focused = hexBox.isFocused();
		hexBox.setFocused(false);
		hexBox.setValue(String.format("#%06X", color() & 0xFFFFFF));
		hexBox.setFocused(focused);
	}

	private void color(int argb) {
		hsb = hsb(argb);
		showHex();
	}

	private int colorsX() {
		return width - COLORS;
	}

	/** Whole points of the monitor for each pixel of the skin, or the squares would have different sizes. */
	private double cell() {
		double free = Math.min(height - TOP - 44, (colorsX() - TOOLS - 24) * 0.56), gui = minecraft.getWindow().getGuiScale();
		return Math.max(1, Math.floor(free * gui / Skin.SIZE)) / gui;
	}

	private int canvasX() {
		return TOOLS + 8;
	}

	private int modelX() {
		return canvasX() + (int) Math.ceil(cell() * Skin.SIZE) + 6;
	}

	private int bottom() {
		return height - 40;
	}

	private Matrix4f view() {
		float w = colorsX() - 6 - modelX(), h = bottom() - TOP;
		return SkinModel.view(modelX() + w / 2, TOP + h / 2, Math.min(w / 18, h / 36) * zoom, yaw, pitch);
	}

	private Hit onCanvas(double mx, double my) {
		int x = Mth.floor((mx - canvasX()) / cell()), y = Mth.floor((my - TOP) / cell());
		return x < 0 || y < 0 || x >= Skin.SIZE || y >= Skin.SIZE ? null : new Hit(x, y);
	}

	private boolean onModel(double mx, double my) {
		return mx >= modelX() && mx < colorsX() - 6 && my >= TOP && my < bottom();
	}

	private Hit under(double mx, double my) {
		return onModel(mx, my) ? SkinModel.pick(paint.skin.slim(), view(), parts, outer, mx, my) : onCanvas(mx, my);
	}

	/** Little figure at the bottom right: a click hides or shows a part. */
	private int[] partBox(Part p) {
		int x = colorsX() + 30, y = bottom() - 52;
		return switch (p) {
			case HEAD -> new int[] {x + 7, y, 14, 14};
			case BODY -> new int[] {x + 7, y + 15, 14, 18};
			case RIGHT_ARM -> new int[] {x - 1, y + 15, 7, 18};
			case LEFT_ARM -> new int[] {x + 22, y + 15, 7, 18};
			case RIGHT_LEG -> new int[] {x + 7, y + 34, 6, 18};
			case LEFT_LEG -> new int[] {x + 15, y + 34, 6, 18};
		};
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	@Override
	public void render(GuiGraphics g, int mx, int my, float delta) {
		super.render(g, mx, my, delta);
		double c = cell();
		int x0 = canvasX(), size = (int) Math.round(c * Skin.SIZE);
		boolean slim = paint.skin.slim();
		g.fill(x0, TOP, x0 + size, TOP + size, 0xFF2B2B2B);
		g.pose().pushPose();
		g.pose().translate(x0, TOP, 0);
		g.pose().scale((float) c, (float) c, 1);
		for (var b : SkinModel.boxes(slim)) for (var f : b.faces()) {
			g.fill(f.u(), f.v(), f.u() + f.w(), f.v() + f.h(), b.outer() ? 0xFF6E6E6E : 0xFF8E8E8E);
			if (b.outer()) for (int i = 0; i < f.w(); i++) for (int j = i % 2; j < f.h(); j += 2) g.fill(f.u() + i, f.v() + j, f.u() + i + 1, f.v() + j + 1, 0xFF5A5A5A);
		}
		g.blit(RenderType::guiTextured, look.id, 0, 0, 0, 0, Skin.SIZE, Skin.SIZE, Skin.SIZE, Skin.SIZE);
		g.pose().popPose();
		for (var b : SkinModel.boxes(slim)) for (var f : b.faces()) {
			int a = x0 + (int) Math.round(f.u() * c), d = TOP + (int) Math.round(f.v() * c), e = x0 + (int) Math.round((f.u() + f.w()) * c), h = TOP + (int) Math.round((f.v() + f.h()) * c);
			if (b.outer() != outer) g.fill(a, d, e, h, 0x90202020); // the layer that is not being drawn
			else if (grid) g.renderOutline(a, d, e - a, h - d, 0x60FFFFFF);
		}
		g.fill(modelX(), TOP, colorsX() - 6, bottom(), 0xFF3A4048);
		g.enableScissor(modelX(), TOP, colorsX() - 6, bottom());
		SkinModel.draw(g, look.id, slim, view(), parts, true, outer);
		g.disableScissor();
		Hit hit = drag >= 3 ? null : under(mx, my);
		var box = hit == null ? null : SkinModel.boxAt(hit.x(), hit.y(), slim);
		if (box != null) {
			int a = x0 + (int) Math.round(hit.x() * c), d = TOP + (int) Math.round(hit.y() * c), s = Math.max(3, (int) Math.ceil(c));
			g.pose().pushPose();
			g.pose().translate(0, 0, 250);
			g.renderOutline(a - 1, d - 1, s + 1, s + 1, 0xFFFFFFFF);
			if (paint.mirror) {
				int m = SkinModel.mirror(hit.x(), hit.y(), slim);
				g.renderOutline(x0 + (int) Math.round(m % Skin.SIZE * c) - 1, TOP + (int) Math.round(m / Skin.SIZE * c) - 1, s + 1, s + 1, 0xFF80FFFF);
			}
			g.pose().popPose();
		}
		String line = !status.isEmpty() ? status : box != null ? LibraryScreen.tr("part." + box.part().name().toLowerCase()).getString() + " · " + LibraryScreen.tr(box.outer() ? "outer" : "base").getString()
			: LibraryScreen.tr("help").getString();
		g.drawString(font, font.plainSubstrByWidth(line, width - TOOLS - 14), x0, height - 36, 0xE0E0E0);
		colors(g);
	}

	private void colors(GuiGraphics g) {
		int x = colorsX();
		for (int i = 0; i < 64; i++) g.fillGradient(x + i, TOP, x + i + 1, TOP + 64, Color.HSBtoRGB(hsb[0], i / 63F, 1) | 0xFF000000, 0xFF000000);
		for (int i = 0; i < 64; i++) g.fill(x + 68, TOP + i, x + 80, TOP + i + 1, Color.HSBtoRGB(i / 63F, 1, 1) | 0xFF000000);
		int px = x + Math.round(hsb[1] * 63), py = TOP + Math.round((1 - hsb[2]) * 63), hy = TOP + Math.round(hsb[0] * 63);
		g.renderOutline(px - 2, py - 2, 5, 5, hsb[2] > 0.5F ? 0xFF000000 : 0xFFFFFFFF);
		g.renderOutline(x + 67, hy - 1, 14, 3, 0xFFFFFFFF);
		g.fill(x, TOP + 67, x + 80, TOP + 79, color());
		for (int i = 0; i < RECENT.size(); i++) swatch(g, x + i % 8 * 10, TOP + 100 + i / 8 * 10, RECENT.get(i));
		for (int i = 0; i < shownPalette(); i++) swatch(g, x + i % 8 * 10, TOP + 124 + i / 8 * 10, palette.get(i));
		for (Part p : Part.values()) {
			int[] b = partBox(p);
			g.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], parts.contains(p) ? 0xFFB0C4D8 : 0xFF383838);
		}
	}

	/** On small windows the palette leaves room for the figure below. */
	private int shownPalette() {
		return Math.min(palette.size(), Math.max(0, (bottom() - 56 - TOP - 124) / 10) * 8);
	}

	private static void swatch(GuiGraphics g, int x, int y, int color) {
		g.fill(x, y, x + 9, y + 9, color);
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		status = "";
		if (super.mouseClicked(mx, my, button)) return true;
		setFocused(null);
		lastX = mx;
		lastY = my;
		int x = colorsX();
		if (in(mx, my, x, TOP, 64, 64)) drag = 4;
		else if (in(mx, my, x + 66, TOP, 16, 64)) drag = 5;
		if (drag >= 4) {
			pickColor(mx, my);
			return true;
		}
		int i = (int) ((mx - x) / 10);
		if (in(mx, my, x, TOP + 100, 80, 20) && i + (int) ((my - TOP - 100) / 10) * 8 < RECENT.size()) color(RECENT.get(i + (int) ((my - TOP - 100) / 10) * 8));
		else if (in(mx, my, x, TOP + 124, 80, 30) && i + (int) ((my - TOP - 124) / 10) * 8 < shownPalette()) color(palette.get(i + (int) ((my - TOP - 124) / 10) * 8));
		for (Part p : Part.values()) {
			int[] b = partBox(p);
			if (in(mx, my, b[0], b[1], b[2], b[3])) {
				if (!parts.remove(p)) parts.add(p);
				return true;
			}
		}
		Hit hit = under(mx, my);
		if (onModel(mx, my) && (button != 0 || hit == null)) {
			drag = 3;
			return true;
		}
		if (hit == null || SkinModel.boxAt(hit.x(), hit.y(), paint.skin.slim()) == null) return false;
		if (button == 1 || tool == Tool.PICKER) {
			int c = paint.skin.get(hit.x(), hit.y());
			if (c >>> 24 != 0) color(c);
			return true;
		}
		drag = onModel(mx, my) ? 2 : 1;
		paint.begin();
		if (tool == Tool.PENCIL || tool == Tool.FILL) {
			RECENT.remove((Integer) color());
			RECENT.add(0, color());
			if (RECENT.size() > 16) RECENT.remove(16);
		}
		touch(hit);
		return true;
	}

	private void touch(Hit hit) {
		if (hit == null) return;
		var box = SkinModel.boxAt(hit.x(), hit.y(), paint.skin.slim());
		if (box == null || box.outer() != outer) { // on the flat picture both layers are there: the one that is touched becomes the active one
			if (box == null || drag != 1 || lastTouched) return;
			outer = box.outer();
		}
		lastTouched = true;
		paint.apply(tool, hit.x(), hit.y(), color(), brush);
		look.changed();
	}

	private boolean lastTouched;

	private void pickColor(double mx, double my) {
		if (drag == 4) {
			hsb[1] = Mth.clamp((float) (mx - colorsX()) / 63, 0, 1);
			hsb[2] = 1 - Mth.clamp((float) (my - TOP) / 63, 0, 1);
		} else hsb[0] = Mth.clamp((float) (my - TOP) / 63, 0, 1);
		showHex();
	}

	@Override
	public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
		if (drag == 0) return super.mouseDragged(mx, my, button, dx, dy);
		if (drag >= 4) pickColor(mx, my);
		else if (drag == 3) {
			yaw += (float) dx * 0.02F;
			pitch = Mth.clamp(pitch + (float) dy * 0.02F, -1.57F, 1.57F);
		} else if (tool != Tool.FILL) {
			int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(mx - lastX), Math.abs(my - lastY)))); // no holes in a fast stroke
			for (int i = 1; i <= steps; i++) {
				double x = lastX + (mx - lastX) * i / steps, y = lastY + (my - lastY) * i / steps;
				if (onModel(x, y) == (drag == 2)) touch(under(x, y));
			}
		}
		lastX = mx;
		lastY = my;
		return true;
	}

	@Override
	public boolean mouseReleased(double mx, double my, int button) {
		drag = 0;
		lastTouched = false;
		return super.mouseReleased(mx, my, button);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		if (!onModel(mx, my)) return super.mouseScrolled(mx, my, sx, sy);
		zoom = Mth.clamp(zoom * (sy > 0 ? 1.15F : 1 / 1.15F), 0.6F, 4);
		return true;
	}

	@Override
	public boolean keyPressed(int key, int scan, int mods) {
		if (hasControlDown() && !(getFocused() instanceof EditBox) && (key == 90 || key == 89)) { // Z, Y
			if (key == 90 && !hasShiftDown() ? paint.undo() : paint.redo()) look.changed();
			return true;
		}
		return super.keyPressed(key, scan, mods);
	}

	private void save(boolean use) {
		try {
			String me = OfflineSkinsFix.me();
			if (preset != null && preset.equals(SkinFiles.clean(name))) {
				SkinFiles.write(SkinFiles.preset(me, preset), paint.skin.toPng());
				SkinNet.send(preset);
			} else preset = LibraryScreen.save(name, paint.skin);
			if (use) OfflineSkinsFix.wear(paint.skin);
		} catch (IOException e) {
			OfflineSkinsFix.LOG.warn("Skin not saved", e);
			status = LibraryScreen.tr("failed", LibraryScreen.message(e)).getString();
			return;
		}
		paint.dirty = false;
		if (parent instanceof LibraryScreen l) l.saved();
		onClose();
	}

	@Override
	public void onClose() {
		if (paint.dirty) {
			minecraft.setScreen(new ConfirmScreen(yes -> {
				if (yes) leave();
				else minecraft.setScreen(this);
			}, LibraryScreen.tr("unsaved"), LibraryScreen.tr("unsaved.sure")));
		} else leave();
	}

	private void leave() {
		look.close();
		minecraft.setScreen(parent);
	}
}
