package net.vulpinegames.walletplots.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.vulpinegames.walletplots.protect.PlotGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Trampling, on every loader. Targets turnToDirt rather than fallOn so the
 * fall damage still happens; drying out passes no entity and is untouched.
 */
@Mixin(FarmBlock.class)
public abstract class FarmBlockMixin {
	@Inject(method = "turnToDirt", at = @At("HEAD"), cancellable = true)
	private static void walletplots$noTrample(Entity entity, BlockState state, Level level, BlockPos pos, CallbackInfo ci) {
		if (!level.isClientSide() && PlotGuard.onTrample(entity, level, pos)) ci.cancel();
	}
}
