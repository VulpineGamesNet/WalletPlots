package net.vulpinegames.walletplots.platform.forge;

//? forge {

/*import net.vulpinegames.walletplots.WalletPlots;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkConstants;

@Mod(WalletPlots.MOD_ID)
public class ForgeEntrypoint {

	public ForgeEntrypoint() {
		// Server-side only: clients without the mod may join.
		ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
			() -> new IExtensionPoint.DisplayTest(() -> NetworkConstants.IGNORESERVERONLY, (version, fromServer) -> fromServer));
		WalletPlots.onInitialize(net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get());
	}
}
*///?}
