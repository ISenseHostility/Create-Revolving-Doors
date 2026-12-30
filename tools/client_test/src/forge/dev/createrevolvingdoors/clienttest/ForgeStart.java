package dev.createrevolvingdoors.clienttest;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Runs as part of the mod itself, so that a server doesn't miss a mod that only this game has. */
@Mod.EventBusSubscriber(modid = CreateRevolvingDoors.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ForgeStart {

	@SubscribeEvent
	public static void start(FMLClientSetupEvent event) {
		ClientTest.start();
	}
}
