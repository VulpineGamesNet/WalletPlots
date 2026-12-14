package net.vulpinegames.walletplots.compat;

/**
 * Method selectors for Open Parties and Claims' overloaded ChunkProtection methods. They name
 * Minecraft classes, which OPAC's Fabric jar sees under intermediary names, so the Fabric build
 * spells those instead. Compile-time constants: inlined into the mixin's annotations.
 */
public final class OpacTargets {
	private OpacTargets() {}

	private static final String SERVER_DATA = "Lxaero/pac/common/server/IServerData;";
	private static final String OPTION = "Lxaero/pac/common/server/player/config/api/IPlayerConfigOptionSpecAPI;";
	//? if fabric {
	/*private static final String STATE = "Lnet/minecraft/class_2680;";
	private static final String ENTITY = "Lnet/minecraft/class_1297;";
	private static final String HAND = "Lnet/minecraft/class_1268;";
	private static final String STACK = "Lnet/minecraft/class_1799;";
	private static final String LEVEL = "Lnet/minecraft/class_3218;";
	private static final String POS = "Lnet/minecraft/class_2338;";
	private static final String DIR = "Lnet/minecraft/class_2350;";
	*///?} else {
	private static final String STATE = "Lnet/minecraft/world/level/block/state/BlockState;";
	private static final String ENTITY = "Lnet/minecraft/world/entity/Entity;";
	private static final String HAND = "Lnet/minecraft/world/InteractionHand;";
	private static final String STACK = "Lnet/minecraft/world/item/ItemStack;";
	private static final String LEVEL = "Lnet/minecraft/server/level/ServerLevel;";
	private static final String POS = "Lnet/minecraft/core/BlockPos;";
	private static final String DIR = "Lnet/minecraft/core/Direction;";
	//?}

	public static final String BLOCK_INTERACTION =
		"onBlockInteraction(" + SERVER_DATA + STATE + ENTITY + HAND + STACK + LEVEL + POS + DIR + "ZZ)Z";
	public static final String ENTITY_PLACE_BLOCK =
		"onEntityPlaceBlock(" + SERVER_DATA + ENTITY + LEVEL + POS + OPTION + ")Z";
	public static final String ENTITY_INTERACTION =
		"onEntityInteraction(" + SERVER_DATA + ENTITY + ENTITY + ENTITY + STACK + HAND + "ZZZ)Z";
}
