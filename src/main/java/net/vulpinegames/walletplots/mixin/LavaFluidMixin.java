package net.vulpinegames.walletplots.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import net.vulpinegames.walletplots.protect.PlotGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Lava does not set fire in or next to plots; it reaches 3 blocks sideways and up. */
@Mixin(LavaFluid.class)
public abstract class LavaFluidMixin {
	@Redirect(method = "randomTick", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
	private boolean walletplots$noIgnitionNearPlots(GameRules rules, GameRules.Key<GameRules.BooleanValue> key,
	                                               Level level, BlockPos pos, FluidState fluid, RandomSource random) {
		return rules.getBoolean(key) && !PlotGuard.nearPlot(level, pos, 3, 1, 3);
	}
}
