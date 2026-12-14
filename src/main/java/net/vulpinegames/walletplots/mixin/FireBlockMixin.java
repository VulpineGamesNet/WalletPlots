package net.vulpinegames.walletplots.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.vulpinegames.walletplots.protect.PlotGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Fire in or next to a plot behaves as with doFireTick off: it neither
 * spreads nor burns blocks away (and so never goes out on its own either).
 * Fire reaches 1 block sideways, 1 down and 4 up in a tick.
 */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin {
	@Redirect(method = "tick", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
	private boolean walletplots$noFireTickNearPlots(GameRules rules, GameRules.Key<GameRules.BooleanValue> key,
	                                               BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		return rules.getBoolean(key) && !PlotGuard.nearPlot(level, pos, 1, 1, 4);
	}
}
