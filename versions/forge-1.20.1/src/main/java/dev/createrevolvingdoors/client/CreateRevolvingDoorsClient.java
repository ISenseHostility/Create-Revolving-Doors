package dev.createrevolvingdoors.client;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import dev.createrevolvingdoors.ModContent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;

/** Only loaded in the game itself, never on a dedicated server. */
@Mod.EventBusSubscriber(modid = CreateRevolvingDoors.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class CreateRevolvingDoorsClient {

	/** The panels' models have to be known before the game loads its models. */
	@SubscribeEvent
	public static void construct(FMLConstructModEvent event) {
		event.enqueueWork(RevolvingDoorRenderer::init);
	}

	@SubscribeEvent
	public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
		event.registerBlockEntityRenderer(ModContent.REVOLVING_DOOR_BE.get(), RevolvingDoorRenderer::new);
	}

	@SubscribeEvent
	public static void setup(FMLClientSetupEvent event) {
		event.enqueueWork(DoorTooltips::register);
	}
}
