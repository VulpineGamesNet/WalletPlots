package net.vulpinegames.walletplots.compat;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.io.InputStream;
import java.util.List;
import java.util.Set;

/**
 * Applies a claim-mod hook only when that claim mod is installed, so servers without FTB Chunks or
 * Open Parties and Claims start without "Error loading class" warnings.
 */
public final class CompatMixinPlugin implements IMixinConfigPlugin {
	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		try (InputStream in = MixinService.getService().getResourceAsStream(targetClassName.replace('.', '/') + ".class")) {
			return in != null;
		} catch (Exception e) {
			return false;
		}
	}

	@Override public void onLoad(String mixinPackage) {}
	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
	@Override public List<String> getMixins() { return null; }
	@Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
	@Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
