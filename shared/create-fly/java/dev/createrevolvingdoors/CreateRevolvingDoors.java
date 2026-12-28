package dev.createrevolvingdoors;

import com.zurrtum.create.AllCreativeModeTabs;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.network.DoorNetwork;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.resources.Identifier;

public class CreateRevolvingDoors implements ModInitializer {

	public static final String ID = "create_revolving_doors";

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	@Override
	public void onInitialize() {
		ModContent.register();
		DoorNetwork.register();
		RevolvingDoorBlock.registerStressValues();
		CreativeModeTabEvents.modifyOutputEvent(AllCreativeModeTabs.BASE_GROUP)
			.register(tab -> tab.accept(ModContent.REVOLVING_DOOR_ITEM.get()));
	}
}
