package net.vulpinegames.walletplots.compat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.vulpinegames.walletplots.protect.PlotGuard;
import dev.kikugie.fletching_table.annotation.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * FTB Chunks: every player check (break, place, use, entities, fluids, items) goes through
 * ClaimedChunkManagerImpl.shouldPreventInteraction. Inside a plot, a player who may build there
 * (owner, trusted, op with bypass) gets "not prevented", even in a server claim.
 * Optional: skipped when FTB Chunks is absent or the method has changed.
 */
@Pseudo
@MixinEnvironment("compat")
@Mixin(targets = "dev.ftb.mods.ftbchunks.data.ClaimedChunkManagerImpl", remap = false)
public abstract class FtbChunksManagerMixin {
	@Inject(method = "shouldPreventInteraction", at = @At("HEAD"), cancellable = true, require = 0)
	private void walletplots$ownerOverride(Entity actor, InteractionHand hand, BlockPos pos, @Coerce Object protection,
	                                       Entity target, CallbackInfoReturnable<Boolean> cir) {
		if (actor != null && PlotGuard.claimOverride(actor, actor.level(), pos)) cir.setReturnValue(false);
	}
}
