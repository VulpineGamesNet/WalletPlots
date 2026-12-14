package net.vulpinegames.walletplots.platform.neoforge;

//? neoforge {

import net.vulpinegames.walletplots.PlotEvents;
import net.vulpinegames.walletplots.WalletPlots;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.minecraft.server.level.ServerLevel;
import net.vulpinegames.walletplots.protect.PlotGuard;

@EventBusSubscriber
public class NeoforgeEventSubscriber {

	@SubscribeEvent
	public static void onRegisterCommands(RegisterCommandsEvent event) {
		net.vulpinegames.walletplots.command.PlotCommands.register(event.getDispatcher());
	}

	@SubscribeEvent
	public static void onServerStarted(ServerStartedEvent event) {
		WalletPlots.onServerStarted(event.getServer());
	}

	@SubscribeEvent
	public static void onServerStopping(ServerStoppingEvent event) {
		WalletPlots.onServerStopping(event.getServer());
	}

	@SubscribeEvent
	public static void onServerTick(ServerTickEvent.Post event) {
		PlotEvents.onServerTick(event.getServer());
	}

	@SubscribeEvent
	public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		if (event.getEntity() instanceof ServerPlayer player) PlotEvents.onPlayerLogout(player);
	}

	private static ServerPlayer realPlayer(net.minecraft.world.entity.player.Player entity) {
		if (entity instanceof ServerPlayer p && !(p instanceof FakePlayer)) return p;
		return null;
	}

	/** Any server-side player, machines included - PlotGuard tells them apart. */
	private static ServerPlayer anyPlayer(net.minecraft.world.entity.Entity entity) {
		return entity instanceof ServerPlayer p ? p : null;
	}

	// HIGHEST: a wand click is a tool action, consumed before shops and claim
	// mods get to treat it as mining or using the block.
	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
		if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
		ServerPlayer player = realPlayer(event.getEntity());
		if (player == null || event.getLevel().isClientSide()) return;
		if (PlotEvents.onLeftClickBlock(player, event.getPos())) event.setCanceled(true);
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		if (event.getHand() != InteractionHand.MAIN_HAND) return;
		ServerPlayer player = realPlayer(event.getEntity());
		if (player == null || event.getLevel().isClientSide()) return;
		if (PlotEvents.onRightClickBlock(player, event.getPos())) {
			event.setCanceled(true);
			event.setCancellationResult(InteractionResult.SUCCESS);
		}
	}

	// ---- plot protection. HIGH: after the wand and Wallet's shop clicks
	// (both HIGHEST, and they cancel what they handle), before claim mods.

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void protectLeftClick(PlayerInteractEvent.LeftClickBlock event) {
		if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
		ServerPlayer player = anyPlayer(event.getEntity());
		if (player == null || event.getLevel().isClientSide()) return;
		if (PlotGuard.onBreak(player, event.getLevel(), event.getPos())) event.setCanceled(true);
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void protectBreak(BlockEvent.BreakEvent event) {
		ServerPlayer player = anyPlayer(event.getPlayer());
		if (player == null || !(event.getLevel() instanceof ServerLevel level)) return;
		if (PlotGuard.onBreak(player, level, event.getPos())) event.setCanceled(true);
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void protectPlace(BlockEvent.EntityPlaceEvent event) {
		ServerPlayer player = anyPlayer(event.getEntity());
		if (player == null || !(event.getLevel() instanceof ServerLevel level)) return;
		if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
			// Beds and doors: any half landing in the plot counts.
			for (var snapshot : multi.getReplacedBlockSnapshots()) {
				if (PlotGuard.onPlace(player, level, snapshot.getPos())) {
					event.setCanceled(true);
					return;
				}
			}
		} else if (PlotGuard.onPlace(player, level, event.getPos())) {
			event.setCanceled(true);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void protectUseBlock(PlayerInteractEvent.RightClickBlock event) {
		ServerPlayer player = anyPlayer(event.getEntity());
		if (player == null || event.getLevel().isClientSide()) return;
		switch (PlotGuard.onUseBlock(player, event.getLevel(), event.getPos(), event.getFace(), event.getItemStack())) {
			case DENY -> {
				event.setCanceled(true);
				event.setCancellationResult(InteractionResult.FAIL);
			}
			case DENY_ITEM -> event.setUseItem(TriState.FALSE);
			case ALLOW -> {}
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void protectUseItem(PlayerInteractEvent.RightClickItem event) {
		ServerPlayer player = anyPlayer(event.getEntity());
		if (player == null || event.getLevel().isClientSide()) return;
		if (PlotGuard.onUseItem(player, event.getLevel(), event.getItemStack())) {
			event.setCanceled(true);
			event.setCancellationResult(InteractionResult.FAIL);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void protectTrample(BlockEvent.FarmlandTrampleEvent event) {
		if (event.getLevel() instanceof ServerLevel level && PlotGuard.onTrample(event.getEntity(), level, event.getPos())) {
			event.setCanceled(true);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void protectAttack(AttackEntityEvent event) {
		ServerPlayer player = anyPlayer(event.getEntity());
		if (player != null && PlotGuard.onAttackEntity(player, event.getTarget())) event.setCanceled(true);
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void protectInteract(PlayerInteractEvent.EntityInteract event) {
		ServerPlayer player = anyPlayer(event.getEntity());
		if (player == null || event.getLevel().isClientSide()) return;
		if (PlotGuard.onInteractEntity(player, event.getTarget())) {
			event.setCanceled(true);
			event.setCancellationResult(InteractionResult.FAIL);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void protectInteractAt(PlayerInteractEvent.EntityInteractSpecific event) {
		ServerPlayer player = anyPlayer(event.getEntity());
		if (player == null || event.getLevel().isClientSide()) return;
		if (PlotGuard.onInteractEntity(player, event.getTarget())) {
			event.setCanceled(true);
			event.setCancellationResult(InteractionResult.FAIL);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void protectDamage(LivingIncomingDamageEvent event) {
		if (event.getEntity().level().isClientSide()) return;
		if (PlotGuard.onDamage(event.getEntity(), event.getSource())) event.setCanceled(true);
	}
}
//?}
