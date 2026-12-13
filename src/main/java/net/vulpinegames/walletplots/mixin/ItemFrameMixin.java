package net.vulpinegames.walletplots.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.vulpinegames.walletplots.protect.PlotGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hitting an item frame pops its item before any break - guarded like HangingEntityMixin. */
@Mixin(ItemFrame.class)
public abstract class ItemFrameMixin {
	@Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
	private void walletplots$protect(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
		if (PlotGuard.hangingHurt((Entity) (Object) this, source)) cir.setReturnValue(false);
	}
}
