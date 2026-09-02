package net.vulpinegames.walletplots.platform.forge;

//? forge {

/*import net.vulpinegames.walletplots.WalletPlots;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber
public class ForgeEventSubscriber {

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
}
*///?}
