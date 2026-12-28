package io.github.alexprox7.offlineskinsfix;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Copies the skins to every PC in the world: each player sends their own to the host, the host passes them on and greets who enters with all of them. */
public final class SkinNet {
	/** preset "" = the worn skin; an empty picture deletes a preset. The host ignores the owner written by a player: it is always the sender. */
	public record Payload(String owner, String preset, byte[] png) implements CustomPacketPayload {
		public static final Type<Payload> TYPE = new Type<>(FileSkins.id("skin"));
		static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(16), Payload::owner, ByteBufCodecs.stringUtf8(32), Payload::preset, ByteBufCodecs.byteArray(Skin.MAX_BYTES), Payload::png, Payload::new);

		@Override
		public Type<Payload> type() {
			return TYPE;
		}
	}

	/** This PC had nothing of its player when they entered: only then their own skins are accepted from the host. */
	private static volatile boolean fresh;

	private SkinNet() {}

	static void register() {
		PayloadTypeRegistry.playC2S().register(Payload.TYPE, Payload.CODEC);
		PayloadTypeRegistry.playS2C().register(Payload.TYPE, Payload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Payload.TYPE, (p, context) -> {
			Payload own = new Payload(context.player().getGameProfile().getName(), p.preset, p.png);
			if (!store(own)) return;
			for (var other : context.server().getPlayerList().getPlayers())
				if (other != context.player() && ServerPlayNetworking.canSend(other, Payload.TYPE)) ServerPlayNetworking.send(other, own);
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (ServerPlayNetworking.canSend(handler, Payload.TYPE)) for (String player : SkinFiles.players()) all(sender, player);
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
			String me = OfflineSkinsFix.me();
			fresh = !Files.exists(SkinFiles.active(me)) && SkinFiles.presets(me).isEmpty();
			if (ClientPlayNetworking.canSend(Payload.TYPE)) all(sender, me);
		});
		ClientPlayNetworking.registerGlobalReceiver(Payload.TYPE, (p, context) -> {
			if (fresh || !p.owner.equalsIgnoreCase(OfflineSkinsFix.me())) store(p);
		});
	}

	private static void all(PacketSender to, String player) {
		send(to, player, "");
		SkinFiles.presets(player).stream().limit(SkinFiles.MAX_PRESETS).forEach(preset -> send(to, player, preset));
	}

	private static void send(PacketSender to, String player, String preset) {
		Path file = preset.isEmpty() ? SkinFiles.active(player) : SkinFiles.preset(player, preset);
		if (!Files.isRegularFile(file)) return;
		try {
			byte[] png = Files.readAllBytes(file);
			if (png.length > Skin.MAX_BYTES) png = Skin.read(png).toPng(); // extra data written by drawing programs
			to.sendPacket(new Payload(player, preset, png));
		} catch (IOException e) {
			OfflineSkinsFix.LOG.warn("Not sent, {}: {}", file, e.getMessage());
		}
	}

	/** Sends one of the player's own skins, or its deletion when the file is gone. Outside a world it waits for the next one. */
	public static void send(String preset) {
		if (Minecraft.getInstance().getConnection() == null || !ClientPlayNetworking.canSend(Payload.TYPE)) return;
		String me = OfflineSkinsFix.me();
		if (!preset.isEmpty() && !Files.exists(SkinFiles.preset(me, preset))) ClientPlayNetworking.send(new Payload(me, preset, new byte[0]));
		else send(ClientPlayNetworking.getSender(), me, preset);
	}

	/** Everything here comes from another PC: names and pictures are checked before they touch the disk. */
	static boolean store(Payload p) {
		if (!SkinFiles.PLAYER.matcher(p.owner).matches() || !p.preset.isEmpty() && !SkinFiles.PRESET.matcher(p.preset).matches()) return false;
		try {
			Path file = p.preset.isEmpty() ? SkinFiles.active(p.owner) : SkinFiles.preset(p.owner, p.preset);
			if (p.png.length == 0) {
				if (!p.preset.isEmpty()) Files.deleteIfExists(file);
				return !p.preset.isEmpty();
			}
			if (!p.preset.isEmpty() && !Files.exists(file) && SkinFiles.presets(p.owner).size() >= SkinFiles.MAX_PRESETS) return false;
			Skin.read(p.png);
			if (SkinFiles.write(file, p.png) && p.preset.isEmpty()) Minecraft.getInstance().execute(() -> FileSkins.refresh(p.owner));
			return true;
		} catch (IOException e) {
			OfflineSkinsFix.LOG.warn("Skin of {} refused: {}", p.owner, e.getMessage());
			return false;
		}
	}
}
