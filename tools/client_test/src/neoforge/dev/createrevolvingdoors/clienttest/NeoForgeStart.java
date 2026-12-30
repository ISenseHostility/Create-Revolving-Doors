package dev.createrevolvingdoors.clienttest;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Runs as part of the mod itself, so that a server doesn't miss a mod that only this game has. */
@EventBusSubscriber(modid = CreateRevolvingDoors.ID, value = Dist.CLIENT)
public class NeoForgeStart {

	@SubscribeEvent
	public static void start(FMLClientSetupEvent event) {
		ClientTest.start();
	}
}
