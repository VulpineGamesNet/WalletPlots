package net.vulpinegames.walletplots.platform.fabric;

//? fabric {

/*import net.vulpinegames.walletplots.PlotEvents;
import net.vulpinegames.walletplots.WalletPlots;
import dev.kikugie.fletching_table.annotation.fabric.Entrypoint;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

@Entrypoint("main")
public class FabricEntrypoint implements ModInitializer {

	// Fabric has no event priority - an explicit early phase runs the wand
	// before default-phase listeners (shops, claim mods), like HIGHEST on Forge.
	// tryParse: same public API on both targets, no stonecutter nesting needed.
	private static final ResourceLocation EARLY = ResourceLocation.tryParse("walletplots:early");

	@Override
	public void onInitialize() {
		WalletPlots.onInitialize();
		ServerLifecycleEvents.SERVER_STARTED.register(WalletPlots::onServerStarted);
		ServerLifecycleEvents.SERVER_STOPPING.register(WalletPlots::onServerStopping);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
			net.vulpinegames.walletplots.command.PlotCommands.register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(PlotEvents::onServerTick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> PlotEvents.onPlayerLogout(handler.player));

		// Server side, any non-PASS result cancels the hit and resends the block.
		AttackBlockCallback.EVENT.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
		AttackBlockCallback.EVENT.register(EARLY, (player, level, hand, pos, direction) -> {
			if (level.isClientSide() || !(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
			return PlotEvents.onLeftClickBlock(sp, pos) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});

		UseBlockCallback.EVENT.addPhaseOrdering(EARLY, Event.DEFAULT_PHASE);
		UseBlockCallback.EVENT.register(EARLY, (player, level, hand, hitResult) -> {
			if (hand != InteractionHand.MAIN_HAND || level.isClientSide() || !(player instanceof ServerPlayer sp)) {
				return InteractionResult.PASS;
			}
			return PlotEvents.onRightClickBlock(sp, hitResult.getBlockPos()) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
	}
}
*///?}
