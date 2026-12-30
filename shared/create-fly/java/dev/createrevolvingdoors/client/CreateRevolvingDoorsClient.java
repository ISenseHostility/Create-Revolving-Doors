package dev.createrevolvingdoors.client;

import com.zurrtum.create.api.behaviour.BlockEntityBehaviour;
import com.zurrtum.create.client.foundation.blockEntity.behaviour.audio.KineticAudioBehaviour;
import com.zurrtum.create.client.foundation.blockEntity.behaviour.tooltip.GeneratingKineticTooltipBehaviour;

import dev.createrevolvingdoors.ModContent;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

/** Only loaded in the game itself, never on a dedicated server. */
public class CreateRevolvingDoorsClient implements ClientModInitializer {

	@Override
	public void onInitializeClient() {
		RevolvingDoorRenderer.init();
		BlockEntityRenderers.register(ModContent.REVOLVING_DOOR_BE.get(), RevolvingDoorRenderer::new);
		// The information you see through goggles, and the humming of machines that turn. Not for the server that is part of
		// a singleplayer game: that has its own thread, and the game can crash if both make sounds at the same time.
		BlockEntityBehaviour.addClient(ModContent.REVOLVING_DOOR_BE.get(), GeneratingKineticTooltipBehaviour::new);
		BlockEntityBehaviour.addClient(ModContent.REVOLVING_DOOR_BE.get(), KineticAudioBehaviour::new);
		DoorTooltips.register();
	}
}
