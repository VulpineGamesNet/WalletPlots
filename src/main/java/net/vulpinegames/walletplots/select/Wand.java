package net.vulpinegames.walletplots.select;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

//? if >1.20.1 {
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
//?}
//? if <=1.20.1 {
/*import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
*///?}

/**
 * The plot wand: a vanilla blaze rod carrying a hidden marker tag, so clients
 * need nothing and ordinary blaze rods are left alone. Left-click a block sets
 * corner 1, right-click sets corner 2.
 */
public final class Wand {
	private Wand() {}

	private static final String TAG = "walletplots_wand";

	public static ItemStack create() {
		ItemStack stack = new ItemStack(Items.BLAZE_ROD);
		Component name = Component.literal("Plot Wand")
			.withStyle(style -> style.withColor(ChatFormatting.GOLD).withItalic(false));
		List<Component> lore = List.of(
			Component.literal("Left-click a block: corner 1")
				.withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false)),
			Component.literal("Right-click a block: corner 2")
				.withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false)),
			Component.literal("/wallet admin plot add <price> [name]")
				.withStyle(style -> style.withColor(ChatFormatting.DARK_GRAY).withItalic(false)));
		//? if >1.20.1 {
		stack.set(DataComponents.CUSTOM_NAME, name);
		stack.set(DataComponents.LORE, new ItemLore(lore));
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		CompoundTag tag = new CompoundTag();
		tag.putBoolean(TAG, true);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		//?}
		//? if <=1.20.1 {
		/*CompoundTag root = stack.getOrCreateTag();
		root.putBoolean(TAG, true);
		CompoundTag display = stack.getOrCreateTagElement("display");
		display.putString("Name", Component.Serializer.toJson(name));
		ListTag loreTag = new ListTag();
		for (Component line : lore) loreTag.add(StringTag.valueOf(Component.Serializer.toJson(line)));
		display.put("Lore", loreTag);
		// An empty enchantment entry is the classic glint-without-enchantment trick.
		ListTag ench = new ListTag();
		ench.add(new CompoundTag());
		root.put("Enchantments", ench);
		*///?}
		return stack;
	}

	public static boolean is(ItemStack stack) {
		if (stack == null || stack.isEmpty() || !stack.is(Items.BLAZE_ROD)) return false;
		//? if >1.20.1 {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data != null && data.contains(TAG);
		//?}
		//? if <=1.20.1 {
		/*CompoundTag tag = stack.getTag();
		return tag != null && tag.getBoolean(TAG);
		*///?}
	}
}
