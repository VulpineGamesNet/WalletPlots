package net.vulpinegames.walletplots.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.vulpinegames.walletplots.WalletPlots;
import net.vulpinegames.walletplots.protect.PlotGuard;
import net.vulpinegames.walletplots.world.Plots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.List;

/**
 * A piston may not push or pull blocks across a plot border, nor break blocks on the other side.
 * Hooks vanilla's own resolve() in moveBlocks: by then a retracting piston's head is gone, so the resolver
 * sees exactly the blocks that will move. Reporting "can't move" makes vanilla leave everything in place.
 */
@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockMixin {
	@Redirect(method = "moveBlocks", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/piston/PistonStructureResolver;resolve()Z"))
	private boolean walletplots$stayInPlot(PistonStructureResolver resolver, Level level, BlockPos pos,
	                                       Direction facing, boolean extending) {
		if (!resolver.resolve()) return false;
		if (level.isClientSide() || !WalletPlots.index().hasDim(Plots.dimString(level))) return true;
		Direction move = extending ? facing : facing.getOpposite();
		List<BlockPos> touched = new ArrayList<>();
		if (extending) touched.add(pos.relative(facing)); // where the head goes
		for (BlockPos p : resolver.getToPush()) {
			touched.add(p);
			touched.add(p.relative(move));
		}
		touched.addAll(resolver.getToDestroy());
		if (!PlotGuard.pistonCrossesPlot(level, pos, touched)) return true;
		if (!extending) {
			// Vanilla already cleared the head without telling clients; resend it or a ghost head stays.
			BlockPos head = pos.relative(facing);
			BlockState now = level.getBlockState(head);
			level.sendBlockUpdated(head, now, now, 3);
		}
		return false;
	}
}
