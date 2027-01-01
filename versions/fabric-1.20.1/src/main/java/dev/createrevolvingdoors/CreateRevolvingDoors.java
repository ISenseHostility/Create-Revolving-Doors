package dev.createrevolvingdoors;

import com.simibubi.create.AllCreativeModeTabs;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.network.DoorNetwork;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.registry.LandPathNodeTypesRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.pathfinder.BlockPathTypes;

public class CreateRevolvingDoors implements ModInitializer {

	public static final String ID = "create_revolving_doors";

	public static ResourceLocation id(String path) {
		return new ResourceLocation(ID, path);
	}

	@Override
	public void onInitialize() {
		ModContent.register();
		DoorNetwork.register();
		RevolvingDoorBlock.registerStressValues();
		for (Block block : new Block[] { ModContent.REVOLVING_DOOR.get(), ModContent.REVOLVING_DOOR_PART.get() })
			LandPathNodeTypesRegistry.registerDynamic(block, (state, level, pos, neighbor) ->
				!neighbor && RevolvingDoorBlock.isWayThrough(level, pos) ? BlockPathTypes.DOOR_WOOD_CLOSED : null);
		ItemGroupEvents.modifyEntriesEvent(AllCreativeModeTabs.BASE_CREATIVE_TAB.key())
			.register(tab -> tab.accept(ModContent.REVOLVING_DOOR_ITEM.get()));
	}
}
