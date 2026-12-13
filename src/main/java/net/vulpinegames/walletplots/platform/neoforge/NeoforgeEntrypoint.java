package net.vulpinegames.walletplots.platform.neoforge;

//? neoforge {

import net.vulpinegames.walletplots.WalletPlots;
import net.neoforged.fml.common.Mod;

@Mod(WalletPlots.MOD_ID)
public class NeoforgeEntrypoint {

	public NeoforgeEntrypoint() {
		WalletPlots.onInitialize(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());
	}
}
//?}
