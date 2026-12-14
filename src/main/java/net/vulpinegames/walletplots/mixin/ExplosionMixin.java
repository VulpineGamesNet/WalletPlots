package net.vulpinegames.walletplots.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.vulpinegames.walletplots.protect.PlotGuard;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Explosions leave plot blocks standing; entity damage is PlotGuard.onDamage/hangingHurt. */
@Mixin(Explosion.class)
public abstract class ExplosionMixin {
	@Shadow @Final private Level level;

	@Shadow public abstract List<BlockPos> getToBlow();

	@Inject(method = "finalizeExplosion", at = @At("HEAD"))
	private void walletplots$sparePlots(boolean spawnParticles, CallbackInfo ci) {
		if (level.isClientSide()) return;
		getToBlow().removeIf(pos -> PlotGuard.explosionSpares(level, pos));
	}
}
