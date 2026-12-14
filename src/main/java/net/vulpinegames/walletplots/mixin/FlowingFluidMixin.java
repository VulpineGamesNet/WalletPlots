package net.vulpinegames.walletplots.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.vulpinegames.walletplots.protect.PlotGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Water and lava do not flow across a plot border - in, out or between plots. */
@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin {
	@Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true)
	private void walletplots$stayInPlot(LevelAccessor accessor, BlockPos pos, BlockState state, Direction direction,
	                                    FluidState fluid, CallbackInfo ci) {
		if (!(accessor instanceof Level level) || level.isClientSide()) return;
		if (!PlotGuard.samePlot(level, pos.relative(direction.getOpposite()), pos)) ci.cancel();
	}
}
