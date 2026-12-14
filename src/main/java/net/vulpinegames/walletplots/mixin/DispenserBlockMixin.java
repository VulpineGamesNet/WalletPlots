package net.vulpinegames.walletplots.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.vulpinegames.walletplots.protect.PlotGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A dispenser or dropper only fires into its own plot (or, outside plots, into no plot): no lava or TNT over the fence. */
@Mixin({DispenserBlock.class, DropperBlock.class})
public abstract class DispenserBlockMixin {
	//? if >1.20.1 {
	@Inject(method = "dispenseFrom", at = @At("HEAD"), cancellable = true)
	private void walletplots$stayInPlot(ServerLevel level, BlockState state, BlockPos pos, CallbackInfo ci) {
		check(level, state, pos, ci);
	}
	//?}
	//? if <=1.20.1 {
	/*@Inject(method = "dispenseFrom", at = @At("HEAD"), cancellable = true)
	private void walletplots$stayInPlot(ServerLevel level, BlockPos pos, CallbackInfo ci) {
		check(level, level.getBlockState(pos), pos, ci);
	}
	*///?}

	private static void check(ServerLevel level, BlockState state, BlockPos pos, CallbackInfo ci) {
		if (!state.hasProperty(DispenserBlock.FACING)) return;
		Direction facing = state.getValue(DispenserBlock.FACING);
		if (!PlotGuard.samePlot(level, pos, pos.relative(facing))) ci.cancel();
	}
}
