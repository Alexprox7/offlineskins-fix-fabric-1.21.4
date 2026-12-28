package io.github.alexprox7.offlineskinsfix.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.authlib.GameProfile;
import io.github.alexprox7.offlineskinsfix.FileSkins;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Around the whole method: when a player has a cape, Capes and CICADA return first and OfflineSkins is never asked. */
@Mixin(PlayerInfo.class)
abstract class PlayerInfoMixin {
	@Shadow @Final private GameProfile profile;

	@WrapMethod(method = "getSkin")
	private PlayerSkin offlineskinsfix$fromFile(Operation<PlayerSkin> original) {
		return FileSkins.apply(profile.getName(), original.call());
	}
}
