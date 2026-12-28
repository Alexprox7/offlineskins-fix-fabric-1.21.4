package io.github.alexprox7.offlineskinsfix;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.regex.Pattern;

/** Skins from the web: the public MineSkin gallery and the accounts of Mojang. The pictures always come from Mojang's texture server. */
public final class SkinWeb {
	public record Found(String name, String texture) {}

	/** after = where the next page starts, or null at the end. */
	public record Page(List<Found> skins, String after) {}

	private static final Pattern HASH = Pattern.compile("[0-9a-f]{32,64}");
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

	private SkinWeb() {}

	private static CompletableFuture<byte[]> get(String url) {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).header("User-Agent", "OfflineSkinsFix/2.0 (Minecraft mod)").build();
		return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray()).thenApply(r -> {
			if (r.statusCode() != 200) throw new CompletionException(new IOException("HTTP " + r.statusCode()));
			return r.body();
		});
	}

	private static JsonObject json(byte[] body) {
		return JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
	}

	public static CompletableFuture<Page> gallery(String search, String after) {
		String url = "https://api.mineskin.org/v2/skins?size=48" + (search.isBlank() ? "" : "&filter=" + URLEncoder.encode(search.strip(), StandardCharsets.UTF_8))
			+ (after == null ? "" : "&after=" + URLEncoder.encode(after, StandardCharsets.UTF_8));
		return get(url).thenApply(body -> {
			JsonObject o = json(body);
			List<Found> out = new ArrayList<>();
			for (var e : o.getAsJsonArray("skins")) {
				JsonObject s = e.getAsJsonObject();
				String hash = s.get("texture").getAsString();
				if (HASH.matcher(hash).matches()) out.add(new Found(s.has("name") && !s.get("name").isJsonNull() ? s.get("name").getAsString() : "", hash));
			}
			JsonObject pages = o.getAsJsonObject("pagination");
			boolean more = pages != null && pages.has("next") && pages.get("next").isJsonObject() && pages.getAsJsonObject("next").has("after");
			return new Page(out, more ? pages.getAsJsonObject("next").get("after").getAsString() : null);
		});
	}

	public static CompletableFuture<Skin> texture(String hash) {
		return get("https://textures.minecraft.net/texture/" + hash).thenApply(body -> {
			try {
				return Skin.read(body);
			} catch (IOException e) {
				throw new CompletionException(e);
			}
		});
	}

	/** The skin of a Minecraft account, by its name. */
	public static CompletableFuture<Found> account(String name) {
		if (!SkinFiles.PLAYER.matcher(name).matches()) return CompletableFuture.failedFuture(new IOException("not a player name"));
		return get("https://api.mojang.com/users/profiles/minecraft/" + name).thenCompose(body -> {
			JsonObject o = json(body);
			String id = o.get("id").getAsString();
			if (!HASH.matcher(id).matches()) throw new CompletionException(new IOException("strange answer"));
			return get("https://sessionserver.mojang.com/session/minecraft/profile/" + id).thenApply(profile -> {
				for (var e : json(profile).getAsJsonArray("properties")) {
					JsonObject p = e.getAsJsonObject();
					if (!p.get("name").getAsString().equals("textures")) continue;
					JsonObject textures = json(Base64.getDecoder().decode(p.get("value").getAsString())).getAsJsonObject("textures");
					if (!textures.has("SKIN")) break;
					String url = textures.getAsJsonObject("SKIN").get("url").getAsString(), hash = url.substring(url.lastIndexOf('/') + 1);
					if (HASH.matcher(hash).matches()) return new Found(o.get("name").getAsString(), hash);
				}
				throw new CompletionException(new IOException("this account has no skin of its own"));
			});
		});
	}
}
