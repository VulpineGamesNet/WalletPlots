package net.vulpinegames.walletplots.compat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.vulpinegames.walletplots.compat.OpacTargets;
import net.vulpinegames.walletplots.protect.PlotGuard;
import dev.kikugie.fletching_table.annotation.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Open Parties and Claims: each kind of player action has its own check in ChunkProtection, and
 * each returns true to block it. Inside a plot, a player who may build there (owner, trusted, op
 * with bypass) is let through, even in a server claim. Projectiles and other indirect actors stay
 * with OPAC. Optional: every hook is skipped when OPAC is absent or a method has changed.
 */
@Pseudo
@MixinEnvironment("compat")
@Mixin(targets = "xaero.pac.common.server.claims.protection.ChunkProtection", remap = false)
public abstract class OpacChunkProtectionMixin {
	/** Breaking and using blocks (both go through this one). */
	@Inject(method = OpacTargets.BLOCK_INTERACTION,
		at = @At("HEAD"), cancellable = true, require = 0)
	private void walletplots$blockInteraction(@Coerce Object serverData, BlockState state, Entity entity, InteractionHand hand,
	                                          ItemStack held, ServerLevel level, BlockPos pos, Direction dir, boolean breaking,
	                                          boolean messages, CallbackInfoReturnable<Boolean> cir) {
		if (PlotGuard.claimOverride(entity, level, pos)) cir.setReturnValue(false);
	}

	@Inject(method = OpacTargets.ENTITY_PLACE_BLOCK,
		at = @At("HEAD"), cancellable = true, require = 0)
	private void walletplots$place(@Coerce Object serverData, Entity entity, ServerLevel level, BlockPos pos,
	                               @Coerce Object option, CallbackInfoReturnable<Boolean> cir) {
		if (PlotGuard.claimOverride(entity, level, pos)) cir.setReturnValue(false);
	}

	@Inject(method = "onItemRightClick", at = @At("HEAD"), cancellable = true, require = 0)
	private void walletplots$itemRightClick(@Coerce Object serverData, InteractionHand hand, ItemStack stack, BlockPos pos,
	                                        LivingEntity entity, boolean messages, CallbackInfoReturnable<Boolean> cir) {
		if (entity != null && PlotGuard.claimOverride(entity, entity.level(), pos)) cir.setReturnValue(false);
	}

	@Inject(method = OpacTargets.ENTITY_INTERACTION,
		at = @At("HEAD"), cancellable = true, require = 0)
	private void walletplots$entityInteraction(@Coerce Object serverData, Entity indirect, Entity direct, Entity target,
	                                           ItemStack held, InteractionHand hand, boolean attack, boolean messages,
	                                           boolean targetExceptions, CallbackInfoReturnable<Boolean> cir) {
		// Only the player's own hand: a projectile (direct != player) stays with OPAC.
		if (target != null && direct == indirect && PlotGuard.claimOverride(direct, target.level(), target.blockPosition())) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "onCropTrample", at = @At("HEAD"), cancellable = true, require = 0)
	private void walletplots$trample(@Coerce Object serverData, Entity entity, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (entity != null && PlotGuard.claimOverride(entity, entity.level(), pos)) cir.setReturnValue(false);
	}

	@Inject(method = "onBucketUse", at = @At("HEAD"), cancellable = true, require = 0)
	private void walletplots$bucket(@Coerce Object serverData, Entity entity, ServerLevel level, HitResult hit, ItemStack stack,
	                                CallbackInfoReturnable<Boolean> cir) {
		if (hit instanceof BlockHitResult bh
			&& PlotGuard.claimOverride(entity, level, bh.getBlockPos(), bh.getBlockPos().relative(bh.getDirection()))) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "onUseItemAt", at = @At("HEAD"), cancellable = true, require = 0)
	private void walletplots$useItemAt(@Coerce Object serverData, Entity entity, ServerLevel level, BlockPos pos, Direction dir,
	                                   ItemStack stack, InteractionHand hand, boolean atTarget, boolean atOffset, boolean messages,
	                                   CallbackInfoReturnable<Boolean> cir) {
		if (pos != null && PlotGuard.claimOverride(entity, level, pos, dir == null ? pos : pos.relative(dir))) {
			cir.setReturnValue(false);
		}
	}
}
