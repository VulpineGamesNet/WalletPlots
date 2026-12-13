package net.vulpinegames.walletplots.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.vulpinegames.walletplots.protect.PlotGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Paintings, item frames and leash knots are not living, so the damage events
 * miss them. 1.21 moved hurt() up to BlockAttachedEntity; ItemFrame overrides
 * it in both versions (ItemFrameMixin).
 */
//? if >1.20.1 {
@Mixin(net.minecraft.world.entity.decoration.BlockAttachedEntity.class)
//?}
//? if <=1.20.1 {
/*@Mixin(net.minecraft.world.entity.decoration.HangingEntity.class)
*///?}
public abstract class HangingEntityMixin {
	@Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
	private void walletplots$protect(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
		if (PlotGuard.hangingHurt((Entity) (Object) this, source)) cir.setReturnValue(false);
	}
}
