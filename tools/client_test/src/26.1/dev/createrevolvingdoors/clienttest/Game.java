package dev.createrevolvingdoors.clienttest;

import java.io.File;
import java.util.function.Consumer;

import com.zurrtum.create.client.ponder.foundation.ui.PonderUI;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** What {@link ClientTest} needs from the game, for Minecraft 26.1. */
final class Game {

	private Game() {}

	static Screen screen(Minecraft mc) {
		return mc.screen;
	}

	static void setScreen(Minecraft mc, Screen screen) {
		mc.setScreen(screen);
	}

	static boolean isLoading(Minecraft mc) {
		return mc.getOverlay() != null;
	}

	static ChatComponent chat(Minecraft mc) {
		return mc.gui.getChat();
	}

	static void hideHud(Minecraft mc, boolean hide) {
		mc.options.hideGui = hide;
	}

	/** A flat world in which commands work. */
	static void createWorld(Minecraft mc, String name) {
		LevelSettings settings = new LevelSettings(name, GameType.CREATIVE,
			new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
		mc.createWorldOpenFlows()
			.createFreshLevel(name, settings, new WorldOptions(1, false, false),
				registries -> registries.lookupOrThrow(Registries.WORLD_PRESET)
					.getOrThrow(WorldPresets.FLAT)
					.value()
					.createWorldDimensions(), null);
	}

	static void takePicture(Minecraft mc, File folder, String name, Consumer<Component> done) {
		Screenshot.grab(folder, name, mc.getMainRenderTarget(), 1, done);
	}

	/** Passes on the name of every sound that the game plays. */
	static void listen(Minecraft mc, Consumer<String> listener) {
		mc.getSoundManager()
			.addListener((sound, events, range) -> listener.accept(sound.getIdentifier()
				.toString()));
	}

	/** How long the server in the game itself needs for a tick, in milliseconds. */
	static double tickTime(Minecraft mc) {
		return mc.getSingleplayerServer()
			.getAverageTickTimeNanos() / 1.0E6;
	}

	static Screen ponder(ItemStack item) {
		return PonderUI.of(item);
	}
}
