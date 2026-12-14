package net.vulpinegames.walletplots.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.vulpinegames.walletplots.protect.PlotGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hoppers and hopper minecarts pull from the block above them. Under a plot's floor that block is the
 * owner's chest, so a hopper outside the plot (or in another plot) may not pull from it. Runs before the
 * loader's own extract hook, so modded inventories are covered too.
 */
@Mixin(HopperBlockEntity.class)
public abstract class HopperBlockEntityMixin {
	@Inject(method = "suckInItems", at = @At("HEAD"), cancellable = true)
	private static void walletplots$noPullAcrossBorder(Level level, Hopper hopper, CallbackInfoReturnable<Boolean> cir) {
		BlockPos at = BlockPos.containing(hopper.getLevelX(), hopper.getLevelY(), hopper.getLevelZ());
		if (!PlotGuard.hopperMayPull(level, at, at.above())) cir.setReturnValue(false);
	}
}
