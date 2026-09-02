package net.vulpinegames.walletplots.platform.fabric;

//? fabric {

/*import net.vulpinegames.walletplots.WalletPlots;
import dev.kikugie.fletching_table.annotation.fabric.Entrypoint;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

@Entrypoint("main")
public class FabricEntrypoint implements ModInitializer {

	@Override
	public void onInitialize() {
		WalletPlots.onInitialize();
		ServerLifecycleEvents.SERVER_STARTED.register(WalletPlots::onServerStarted);
		ServerLifecycleEvents.SERVER_STOPPING.register(WalletPlots::onServerStopping);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
			net.vulpinegames.walletplots.command.PlotCommands.register(dispatcher));
	}
}
*///?}
