package io.github.alexprox7.offlineskinsfix.test.mixin;

import java.util.Map;
import java.util.UUID;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientPacketListener.class)
public interface PlayerInfoMapAccess {
	@Accessor("playerInfoMap")
	Map<UUID, PlayerInfo> boost$infos();
}
