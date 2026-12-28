package io.github.alexprox7.offlineskinsfix.ui;

import io.github.alexprox7.offlineskinsfix.FileSkins;
import io.github.alexprox7.offlineskinsfix.OfflineSkinsFix;
import io.github.alexprox7.offlineskinsfix.Skin;
import io.github.alexprox7.offlineskinsfix.SkinFiles;
import io.github.alexprox7.offlineskinsfix.SkinModel;
import io.github.alexprox7.offlineskinsfix.SkinNet;
import io.github.alexprox7.offlineskinsfix.SkinWeb;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/** The wardrobe: the player's skins, the ones of the friends and the ones of the web. */
public final class LibraryScreen extends Screen {
	private enum Tab { MINE, FRIENDS, ONLINE }

	private enum Arms { ANY, SLIM, WIDE }

	private enum Layer { ANY, YES, NO }

	/** A card: the picture arrives later. */
	private final class Entry {
		final String title, player, preset; // player and preset only for files; preset "" = the worn skin
		Look look;
		String error;

		Entry(String title, String player, String preset, CompletableFuture<Skin> picture) {
			this.title = title;
			this.player = player;
			this.preset = preset;
			picture.whenComplete((skin, e) -> minecraft.execute(() -> {
				if (e != null) error = message(e);
				else if (!entries.contains(this)) return; // the list changed in the meantime
				else look = new Look(skin);
			}));
		}
	}

	public static final ResourceLocation STEVE = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
	private static final int LOW = 94, LEFT = 124, CARD_W = 52, CARD_H = 76, TOP = 28;
	private Tab tab = Tab.MINE;
	private static Arms arms = Arms.ANY;
	private static Layer layer = Layer.ANY;
	private static Hue hue = Hue.ANY;
	private static String search = "";
	private static boolean byPlayer;
	private final Screen parent;
	private final List<Entry> entries = new ArrayList<>();
	private Entry selected;
	private String after, status = "";
	private int request, emptyPages;
	private boolean loading, loaded;
	private float yaw = 0.45F, pitch = 0.1F;
	private double scroll;
	private Button use, edit, keep, rename, delete, restore;
	private String target = ""; // the player who gets the skin on this PC only; "" = me, for everybody
	private EditBox box;

	public LibraryScreen(Screen parent) {
		super(tr("title"));
		this.parent = parent;
	}

	static Component tr(String key, Object... args) {
		return Component.translatable("offlineskinsfix." + key, args);
	}

	static String message(Throwable e) {
		while (e.getCause() != null) e = e.getCause();
		return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
	}

	@Override
	protected void init() {
		int x = LEFT + 8;
		for (Tab t : Tab.values()) {
			Button b = addRenderableWidget(Button.builder(tr("tab." + t.name().toLowerCase()), p -> open(t)).bounds(x, 4, 78, 20).build());
			b.active = t != tab;
			x += 80;
		}
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width - 56, 4, 52, 20).build());
		use = addRenderableWidget(Button.builder(tr("use"), b -> use()).bounds(6, height - 46, LEFT - 8, 20).build());
		edit = addRenderableWidget(Button.builder(tr("edit"), b -> edit()).bounds(6, height - 24, LEFT - 8, 20).build());
		List<String> targets = new ArrayList<>(List.of("", OfflineSkinsFix.me()));
		SkinFiles.players().stream().filter(p -> !p.equalsIgnoreCase(OfflineSkinsFix.me())).forEach(targets::add);
		if (minecraft.getConnection() != null) for (var p : minecraft.getConnection().getOnlinePlayers()) { // also who has no file yet
			String name = p.getProfile().getName();
			if (SkinFiles.PLAYER.matcher(name).matches() && targets.stream().noneMatch(name::equalsIgnoreCase)) targets.add(name);
		}
		if (!targets.contains(target)) target = "";
		addRenderableWidget(CycleButton.<String>builder(p -> p.isEmpty() ? tr("for.all") : p.equals(OfflineSkinsFix.me()) ? tr("for.me") : tr("for.other", p))
			.withValues(targets).withInitialValue(target).displayOnlyValue().withTooltip(p -> Tooltip.create(tr(p.isEmpty() ? "for.all.tip" : "for.local.tip")))
			.create(6, height - 68, LEFT - 8, 20, tr("for"), (b, v) -> target = v));
		addRenderableWidget(CycleButton.onOffBuilder(SkinFiles.localOn()).withTooltip(on -> Tooltip.create(tr("local.tip")))
			.create(6, height - 90, 74, 20, tr("local"), (b, on) -> disk(() -> {
				SkinFiles.localOn(on);
				FileSkins.refreshAll();
			})));
		restore = addRenderableWidget(Button.builder(tr("restore"), b -> disk(() -> {
			Files.deleteIfExists(SkinFiles.local(target));
			FileSkins.refresh(target);
		})).bounds(82, height - 90, LEFT - 84, 20).tooltip(Tooltip.create(tr("restore.tip"))).build());
		box = null;
		keep = rename = delete = null;
		int y = height - 24, w = (width - LEFT - 12) / 6;
		x = LEFT + 8;
		if (tab == Tab.MINE) {
			button(x, y, w, "new", b -> fromScratch());
			button(x + w, y, w, "copy_worn", b -> copyWorn());
			button(x + 2 * w, y, w, "import", b -> choose());
			rename = button(x + 3 * w, y, w, "rename", b -> rename());
			delete = button(x + 4 * w, y, w, "delete", b -> delete());
			button(x + 5 * w, y, w, "folder", b -> folder());
		} else {
			keep = button(x, y, w + 24, "keep", b -> keep());
		}
		if (tab == Tab.ONLINE) {
			x += w + 26;
			int f = (width - 4 - x) / 3;
			addRenderableWidget(CycleButton.<Arms>builder(a -> tr("arms." + a.name().toLowerCase())).withValues(Arms.values()).withInitialValue(arms).displayOnlyValue()
				.create(x, y, f - 2, 20, tr("arms"), (b, v) -> { arms = v; filtered(); })).setTooltip(Tooltip.create(tr("arms")));
			addRenderableWidget(CycleButton.<Layer>builder(a -> tr("layer." + a.name().toLowerCase())).withValues(Layer.values()).withInitialValue(layer).displayOnlyValue()
				.create(x + f, y, f - 2, 20, tr("layer"), (b, v) -> { layer = v; filtered(); })).setTooltip(Tooltip.create(tr("layer")));
			addRenderableWidget(CycleButton.<Hue>builder(a -> tr("hue." + a.name().toLowerCase())).withValues(Hue.values()).withInitialValue(hue).displayOnlyValue()
				.create(x + 2 * f, y, f - 2, 20, tr("hue"), (b, v) -> { hue = v; filtered(); })).setTooltip(Tooltip.create(tr("hue")));
			int bx = LEFT + 8, side = 96;
			box = addRenderableWidget(new EditBox(font, bx, TOP, width - bx - side - 62, 18, tr("search")));
			box.setMaxLength(48);
			box.setValue(search);
			box.setHint(tr(byPlayer ? "search.player" : "search.gallery").copy().withColor(0x808080));
			box.setResponder(s -> search = s);
			addRenderableWidget(Button.builder(tr("search"), b -> find()).bounds(width - side - 58, TOP - 1, 54, 20).build());
			addRenderableWidget(CycleButton.<Boolean>builder(p -> tr(p ? "source.player" : "source.gallery")).withValues(false, true).withInitialValue(byPlayer).displayOnlyValue()
				.create(width - side - 2, TOP - 1, side - 2, 20, tr("source"), (b, v) -> { byPlayer = v; rebuildWidgets(); }));
		}
		if (!loaded) reload();
	}

	private Button button(int x, int y, int w, String key, Button.OnPress press) {
		Button b = addRenderableWidget(Button.builder(tr(key), press).bounds(x, y, w - 2, 20).build());
		b.setTooltip(Tooltip.create(tr(key + ".tip")));
		return b;
	}

	private void open(Tab t) {
		tab = t;
		loaded = false;
		rebuildWidgets();
	}

	private void clear() {
		for (Entry e : entries) if (e.look != null) e.look.close();
		entries.clear();
		selected = null;
		scroll = 0;
		status = "";
	}

	/** Lists the files again, or searches the web again. */
	private void reload() {
		loaded = true;
		String title = selected == null ? null : selected.title;
		clear();
		String me = OfflineSkinsFix.me();
		if (tab == Tab.ONLINE) {
			find();
			return;
		}
		for (String player : tab == Tab.MINE ? List.of(me) : SkinFiles.players().stream().filter(p -> !p.equalsIgnoreCase(me)).toList()) {
			if (Files.isRegularFile(SkinFiles.active(player))) file(tab == Tab.MINE ? tr("worn").getString() : player, player, "");
			for (String preset : SkinFiles.presets(player)) file(preset, player, preset);
		}
		if (entries.isEmpty()) status = tr(tab == Tab.MINE ? "empty.mine" : "empty.friends").getString();
		selected = entries.stream().filter(e -> e.title.equals(title)).findFirst().orElse(entries.isEmpty() ? null : entries.get(0));
	}

	private void file(String title, String player, String preset) {
		Path file = preset.isEmpty() ? SkinFiles.active(player) : SkinFiles.preset(player, preset);
		CompletableFuture<Skin> picture = new CompletableFuture<>();
		entries.add(new Entry(title, player, preset, picture));
		try {
			picture.complete(Skin.read(file));
		} catch (IOException e) {
			picture.completeExceptionally(e);
		}
	}

	private void find() {
		clear();
		after = null;
		emptyPages = 0;
		int r = ++request;
		if (!byPlayer) {
			loading = false;
			more();
			return;
		}
		if (search.isBlank()) {
			status = tr("search.player").getString();
			return;
		}
		loading = true;
		SkinWeb.account(search.strip()).whenComplete((found, e) -> minecraft.execute(() -> {
			if (r != request) return;
			loading = false;
			if (e != null) status = tr("not_found", message(e)).getString();
			else entries.add(new Entry(found.name(), null, null, SkinWeb.texture(found.texture())));
		}));
	}

	private void more() {
		if (loading) return;
		loading = true;
		int r = request;
		SkinWeb.gallery(search, after).whenComplete((page, e) -> minecraft.execute(() -> {
			if (r != request) return;
			loading = false;
			if (e != null) {
				status = tr("offline", message(e)).getString();
				after = null;
				return;
			}
			for (SkinWeb.Found f : page.skins()) entries.add(new Entry(f.name(), null, null, SkinWeb.texture(f.texture())));
			after = page.after();
			status = entries.isEmpty() ? tr("nothing").getString() : "";
		}));
	}

	private void filtered() {
		scroll = 0;
		emptyPages = 0;
	}

	private boolean shown(Entry e) {
		if (tab != Tab.ONLINE) return true;
		if (e.error != null) return false; // removed or HD pictures of the gallery
		if (e.look == null) return arms == Arms.ANY && layer == Layer.ANY && hue == Hue.ANY;
		Skin s = e.look.skin;
		return (arms == Arms.ANY || s.slim() == (arms == Arms.SLIM)) && (layer == Layer.ANY || s.hasOuterLayer() == (layer == Layer.YES)) && hue.matches(s);
	}

	private int gridTop() {
		return tab == Tab.ONLINE ? TOP + 22 : TOP;
	}

	private int columns() {
		return Math.max(1, (width - LEFT - 12) / CARD_W);
	}

	@Override
	public void tick() {
		if (tab != Tab.ONLINE || byPlayer || loading || after == null) return;
		List<Entry> visible = entries.stream().filter(this::shown).toList();
		boolean pending = entries.stream().anyMatch(e -> e.look == null && e.error == null);
		int rows = (visible.size() + columns() - 1) / columns();
		boolean nearEnd = rows * CARD_H - scroll < (height - gridTop()) + CARD_H;
		if (!nearEnd || pending || emptyPages > 8) return; // a rare filter stops after a few pages: scrolling starts again
		emptyPages++;
		more();
	}

	@Override
	public void render(GuiGraphics g, int mx, int my, float delta) {
		boolean picture = selected != null && selected.look != null;
		boolean preset = selected != null && selected.preset != null && !selected.preset.isEmpty();
		use.active = edit.active = picture;
		restore.active = !target.isEmpty() && Files.exists(SkinFiles.local(target));
		if (keep != null) keep.active = picture;
		if (rename != null) rename.active = preset;
		if (delete != null) delete.active = preset;
		super.render(g, mx, my, delta);
		g.fill(4, TOP, LEFT + 2, height - LOW, 0x80000000);
		if (picture) {
			float scale = Math.min((LEFT - 24) / 17F, (height - LOW - TOP - 24) / 36F);
			selected.look.draw(g, 4 + (LEFT - 2) / 2F, TOP + (height - LOW - TOP - 12) / 2F, scale, yaw, pitch);
		}
		if (selected != null) {
			String t = font.plainSubstrByWidth(selected.title, LEFT - 8);
			g.drawCenteredString(font, t, 4 + (LEFT - 2) / 2, height - LOW - 11, 0xFFFFFF);
		}
		g.drawString(font, title, 6, 10, 0xFFFFFF);
		int top = gridTop(), bottom = height - 28, left = LEFT + 8, cols = columns(), i = 0;
		List<Entry> list = entries.stream().filter(this::shown).toList();
		scroll = Mth.clamp(scroll, 0, Math.max(0, (list.size() + cols - 1) / cols * CARD_H - (bottom - top)));
		g.enableScissor(left, top, width, bottom);
		for (Entry e : list) {
			int x = left + i % cols * CARD_W, y = top + i / cols * CARD_H - (int) scroll;
			i++;
			if (y + CARD_H < top || y > bottom) continue;
			boolean over = mx >= x && mx < x + CARD_W - 2 && my >= y && my < y + CARD_H - 2 && my >= top && my < bottom;
			g.fill(x, y, x + CARD_W - 2, y + CARD_H - 2, e == selected ? 0xA0406080 : over ? 0x80505050 : 0x80000000);
			if (e == selected) g.renderOutline(x, y, CARD_W - 2, CARD_H - 2, 0xFFFFFFFF);
			if (e.look != null) e.look.draw(g, x + CARD_W / 2F - 1, y + 32, 1.65F, over ? (Util.getMillis() % 4000) / 4000F * Mth.TWO_PI : 0.45F, 0.1F);
			else g.drawCenteredString(font, e.error == null ? "..." : "!", x + CARD_W / 2 - 1, y + 28, e.error == null ? 0xA0A0A0 : 0xFF6060);
			g.drawCenteredString(font, font.plainSubstrByWidth(e.title, CARD_W - 6), x + CARD_W / 2 - 1, y + CARD_H - 12, 0xE0E0E0);
			if (over && e.error != null) setTooltipForNextRenderPass(Component.literal(e.error));
			else if (over && font.width(e.title) > CARD_W - 6) setTooltipForNextRenderPass(Component.literal(e.title));
		}
		g.disableScissor();
		boolean waiting = tab == Tab.ONLINE && (loading || list.isEmpty() && after != null && emptyPages <= 8);
		String line = !status.isEmpty() ? status : waiting ? tr("loading").getString() : list.isEmpty() ? tr("nothing").getString() : "";
		if (!line.isEmpty() && (list.isEmpty() || !status.isEmpty())) g.drawWordWrap(font, Component.literal(line), left + 8, top + 10, width - left - 16, 0xFFFFA0);
	}

	private Entry at(double mx, double my) {
		int top = gridTop(), left = LEFT + 8, cols = columns();
		if (mx < left || mx >= left + cols * CARD_W || my < top || my >= height - 28) return null;
		int i = (int) ((my - top + scroll) / CARD_H) * cols + (int) ((mx - left) / CARD_W);
		List<Entry> list = entries.stream().filter(this::shown).toList();
		return i < list.size() ? list.get(i) : null;
	}

	private long lastClick;

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		if (super.mouseClicked(mx, my, button)) return true;
		Entry e = at(mx, my);
		if (e == null) return false;
		if (e == selected && Util.getMillis() - lastClick < 300 && e.look != null) use();
		selected = e;
		lastClick = Util.getMillis();
		return true;
	}

	@Override
	public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
		if (mx < LEFT && my > TOP && my < height - LOW) {
			yaw += (float) dx * 0.03F;
			pitch = Mth.clamp(pitch + (float) dy * 0.03F, -1.5F, 1.5F);
			return true;
		}
		return super.mouseDragged(mx, my, button, dx, dy);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		scroll -= sy * 24;
		emptyPages = 0;
		return true;
	}

	@Override
	public boolean keyPressed(int key, int scan, int mods) {
		if (box != null && box.isFocused() && (key == 257 || key == 335)) {
			find();
			return true;
		}
		return super.keyPressed(key, scan, mods);
	}

	/** Runs something on the disk; a failure ends on the screen, not in a crash. */
	private void disk(IOAction action) {
		try {
			action.run();
		} catch (IOException e) {
			OfflineSkinsFix.LOG.warn("Skins", e);
			status = tr("failed", message(e)).getString();
		}
	}

	interface IOAction {
		void run() throws IOException;
	}

	private void use() {
		Skin skin = selected.look.skin;
		String title = selected.title;
		if (!target.isEmpty()) {
			disk(() -> {
				SkinFiles.write(SkinFiles.local(target), skin.toPng());
				FileSkins.refresh(target);
				toast("used.local");
			});
			return;
		}
		disk(() -> {
			if (tab == Tab.ONLINE) save(title, skin);
			OfflineSkinsFix.wear(skin);
			if (tab == Tab.MINE) reload();
			status = "";
			toast(minecraft.level == null ? "used" : "used.sent");
		});
	}

	private void toast(String key) {
		SystemToast.addOrUpdate(minecraft.getToastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, tr("title"), tr(key));
	}

	/** A new preset of the player, sent to the other PCs too. */
	static String save(String name, Skin skin) throws IOException {
		String me = OfflineSkinsFix.me(), preset = SkinFiles.free(me, name);
		if (SkinFiles.presets(me).size() >= SkinFiles.MAX_PRESETS) throw new IOException(tr("full", SkinFiles.MAX_PRESETS).getString());
		SkinFiles.write(SkinFiles.preset(me, preset), skin.toPng());
		SkinNet.send(preset);
		return preset;
	}

	private void keep() {
		disk(() -> {
			String name = save(selected.title, selected.look.skin);
			status = tr("kept", name).getString();
		});
	}

	private void edit() {
		boolean mine = OfflineSkinsFix.me().equals(selected.player) && !selected.preset.isEmpty();
		minecraft.setScreen(new EditorScreen(this, selected.look.skin.copy(), mine ? selected.preset : SkinFiles.clean(selected.title), mine ? selected.preset : null));
	}

	/** The editor saved something. */
	void saved() {
		tab = Tab.MINE;
		loaded = false;
	}

	private void fromScratch() {
		disk(() -> {
			try (var in = minecraft.getResourceManager().getResourceOrThrow(STEVE).open()) {
				minecraft.setScreen(new EditorScreen(this, Skin.read(in.readAllBytes()), tr("new.name").getString(), null));
			}
		});
	}

	private void copyWorn() {
		String me = OfflineSkinsFix.me();
		if (Files.isRegularFile(SkinFiles.active(me))) {
			disk(() -> {
				save(me, Skin.read(SkinFiles.active(me)));
				reload();
			});
			return;
		}
		status = tr("loading").getString();
		SkinWeb.account(me).thenCompose(f -> SkinWeb.texture(f.texture())).whenComplete((skin, e) -> minecraft.execute(() -> {
			if (e != null) status = tr("not_found", message(e)).getString();
			else disk(() -> {
				save(me, skin);
				reload();
			});
		}));
	}

	private void choose() {
		Thread t = new Thread(() -> { // the window of the system stops the thread that opens it
			String file;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				var filter = stack.mallocPointer(1).put(stack.UTF8("*.png")).flip();
				file = TinyFileDialogs.tinyfd_openFileDialog(tr("import").getString(), null, filter, "PNG", false);
			}
			if (file != null) minecraft.execute(() -> onFilesDrop(List.of(Path.of(file))));
		}, "Skin file chooser");
		t.setDaemon(true);
		t.start();
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		disk(() -> {
			for (Path f : files) save(f.getFileName().toString().replaceFirst("(?i)\\.png$", ""), Skin.read(f));
			open(Tab.MINE);
		});
	}

	private void rename() {
		String me = OfflineSkinsFix.me(), old = selected.preset;
		ask(tr("rename"), old, name -> disk(() -> {
			if (SkinFiles.clean(name).equals(old)) return;
			String now = SkinFiles.free(me, name);
			Files.move(SkinFiles.preset(me, old), SkinFiles.preset(me, now));
			SkinNet.send(old);
			SkinNet.send(now);
			reload();
		}));
	}

	private void ask(Component title, String old, Consumer<String> done) {
		minecraft.setScreen(new NameScreen(this, title, old, done));
	}

	private void delete() {
		String me = OfflineSkinsFix.me(), preset = selected.preset;
		minecraft.setScreen(new ConfirmScreen(yes -> {
			minecraft.setScreen(this);
			if (yes) disk(() -> {
				Files.deleteIfExists(SkinFiles.preset(me, preset));
				SkinNet.send(preset);
				reload();
			});
		}, tr("delete"), tr("delete.sure", preset)));
	}

	private void folder() {
		disk(() -> {
			Files.createDirectories(SkinFiles.folder());
			Util.getPlatform().openPath(SkinFiles.folder());
		});
	}

	@Override
	public void onClose() {
		request++;
		clear();
		minecraft.setScreen(parent);
	}
}
