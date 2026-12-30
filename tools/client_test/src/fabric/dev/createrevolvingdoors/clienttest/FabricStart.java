package dev.createrevolvingdoors.clienttest;

import net.fabricmc.api.ClientModInitializer;

public class FabricStart implements ClientModInitializer {

	@Override
	public void onInitializeClient() {
		ClientTest.start();
	}
}
