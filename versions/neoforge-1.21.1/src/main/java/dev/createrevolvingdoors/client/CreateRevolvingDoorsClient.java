package dev.createrevolvingdoors.client;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import dev.createrevolvingdoors.ModContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Only loaded in the game itself, never on a dedicated server. */
@Mod(value = CreateRevolvingDoors.ID, dist = Dist.CLIENT)
public class CreateRevolvingDoorsClient {

	public CreateRevolvingDoorsClient(IEventBus modBus) {
		// The panels' models have to be known before the game loads its models.
		RevolvingDoorRenderer.init();
		modBus.addListener(this::registerRenderers);
		modBus.addListener(this::setup);
	}

	private void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
		event.registerBlockEntityRenderer(ModContent.REVOLVING_DOOR_BE.get(), RevolvingDoorRenderer::new);
	}

	private void setup(FMLClientSetupEvent event) {
		event.enqueueWork(DoorTooltips::register);
	}
}
