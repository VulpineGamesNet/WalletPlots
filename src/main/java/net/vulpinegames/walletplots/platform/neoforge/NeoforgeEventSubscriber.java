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
}
//?}
