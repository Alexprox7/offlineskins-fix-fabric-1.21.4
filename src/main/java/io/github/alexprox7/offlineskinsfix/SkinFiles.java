package io.github.alexprox7.offlineskinsfix;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

/** cachedImages/skins: &lt;player&gt;.png is what the player wears, presets/&lt;player&gt;/&lt;preset&gt;.png what they keep. */
public final class SkinFiles {
	public static final Pattern PLAYER = Pattern.compile("\\w{1,16}");
	/** Safe as a file name on every system: names also arrive from other players. */
	public static final Pattern PRESET = Pattern.compile("(?i)(?!(con|prn|aux|nul|com\\d|lpt\\d)$)[\\p{L}\\p{N}_-]([\\p{L}\\p{N} _-]{0,30}[\\p{L}\\p{N}_-])?");
	public static final int MAX_PRESETS = 100;

	private SkinFiles() {}

	public static Path folder() {
		return FabricLoader.getInstance().getGameDir().resolve("cachedImages/skins");
	}

	public static Path active(String player) {
		return folder().resolve(player + ".png");
	}

	public static Path preset(String player, String preset) {
		return folder().resolve("presets").resolve(player).resolve(preset + ".png");
	}

	/** A name typed by hand or taken from the web, made valid. */
	public static String clean(String name) {
		String s = name == null ? "" : name.replaceAll("[^\\p{L}\\p{N} _-]", " ").replaceAll(" +", " ").strip();
		s = s.length() > 32 ? s.substring(0, 32).strip() : s;
		return PRESET.matcher(s).matches() ? s : "Skin";
	}

	/** The same name, with a number when it is already taken. */
	public static String free(String player, String name) {
		String base = clean(name), out = base;
		for (int i = 2; Files.exists(preset(player, out)); i++) out = clean(base.substring(0, Math.min(base.length(), 27))) + " " + i;
		return out;
	}

	public static List<String> presets(String player) {
		return names(folder().resolve("presets").resolve(player), PRESET);
	}

	/** Players with a skin on this PC. */
	public static List<String> players() {
		return names(folder(), PLAYER);
	}

	private static List<String> names(Path dir, Pattern valid) {
		if (!Files.isDirectory(dir)) return List.of();
		try (Stream<Path> files = Files.list(dir)) {
			return new ArrayList<>(files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".png")).map(n -> n.substring(0, n.length() - 4))
				.filter(n -> valid.matcher(n).matches()).sorted(String.CASE_INSENSITIVE_ORDER).toList());
		} catch (IOException e) {
			OfflineSkinsFix.LOG.warn("Cannot list {}: {}", dir, e.toString());
			return List.of();
		}
	}

	/** Writes the whole file or nothing; false when it already had this content. */
	public static boolean write(Path file, byte[] png) throws IOException {
		if (Files.isRegularFile(file) && Arrays.equals(Files.readAllBytes(file), png)) return false;
		Files.createDirectories(file.getParent());
		Path tmp = Files.createTempFile(file.getParent(), "new", ".tmp");
		try {
			Files.write(tmp, png);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(tmp);
		}
		return true;
	}

	/** A skin only this PC shows on a player: never sent, never replaced by the ones that arrive. */
	public static Path local(String player) {
		return folder().resolve("local").resolve(player + ".png");
	}

	/** The switch for all of them is a file next to them, so it lasts after the game is closed. */
	public static boolean localOn() {
		return !Files.exists(folder().resolve("local/off"));
	}

	public static void localOn(boolean on) throws IOException {
		Path off = folder().resolve("local/off");
		if (on) Files.deleteIfExists(off);
		else write(off, new byte[0]);
	}

	/** Before the worn skin is replaced: keeps it as a preset, unless it already is one. Returns the new preset or null. */
	public static String keepWorn(String player) throws IOException {
		Path worn = active(player);
		if (!Files.isRegularFile(worn)) return null;
		Skin skin;
		try {
			skin = Skin.read(worn);
		} catch (IOException notASkin) { // HD or broken: keep the file as it is, outside the presets
			Files.copy(worn, folder().resolve(player + ".old-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now()) + ".png"));
			return null;
		}
		for (String p : presets(player)) {
			try {
				if (Skin.read(preset(player, p)).equals(skin)) return null;
			} catch (IOException ignored) { // a broken preset is not this skin
			}
		}
		String name = free(player, DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm").format(LocalDateTime.now()));
		write(preset(player, name), skin.toPng());
		return name;
	}
}
