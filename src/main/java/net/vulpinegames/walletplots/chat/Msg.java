package net.vulpinegames.walletplots.chat;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;


/** Component shortcuts named after the KubeJS helpers, so ports read 1:1. */
public final class Msg {
	private Msg() {}

	public static MutableComponent empty() {
		return Component.empty();
	}


	public static MutableComponent gold(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GOLD);
	}

	public static MutableComponent red(String text) {
		return Component.literal(text).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent green(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GREEN);
	}

	public static MutableComponent yellow(String text) {
		return Component.literal(text).withStyle(ChatFormatting.YELLOW);
	}

	public static MutableComponent gray(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GRAY);
	}

	public static MutableComponent white(String text) {
		return Component.literal(text).withStyle(ChatFormatting.WHITE);
	}

	public static MutableComponent aqua(String text) {
		return Component.literal(text).withStyle(ChatFormatting.AQUA);
	}

	public static MutableComponent blue(String text) {
		return Component.literal(text).withStyle(ChatFormatting.BLUE);
	}

	public static MutableComponent lightPurple(String text) {
		return Component.literal(text).withStyle(ChatFormatting.LIGHT_PURPLE);
	}


	/** The script's .clickRunCommand(...).hover(...) chain. */
	public static MutableComponent clickable(MutableComponent text, String command, Component hover) {
		return text.withStyle(style -> style
			.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
			.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
	}

	public static String formatBalance(int amount) {
		return "$" + amount;
	}

}
