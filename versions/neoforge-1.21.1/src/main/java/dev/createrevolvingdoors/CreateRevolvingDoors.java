package dev.createrevolvingdoors;

import com.simibubi.create.AllCreativeModeTabs;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.network.DoorNetwork;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

@Mod(CreateRevolvingDoors.ID)
public class CreateRevolvingDoors {

	public static final String ID = "create_revolving_doors";

	public CreateRevolvingDoors(IEventBus modBus) {
		ModContent.register(modBus);
		modBus.addListener(this::commonSetup);
		modBus.addListener(this::addToCreativeTab);
		modBus.addListener(DoorNetwork::register);
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(ID, path);
	}

	private void commonSetup(FMLCommonSetupEvent event) {
		event.enqueueWork(RevolvingDoorBlock::registerStressValues);
	}

	private void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
		if (event.getTabKey().equals(AllCreativeModeTabs.BASE_CREATIVE_TAB.getKey()))
			event.accept(ModContent.REVOLVING_DOOR_ITEM.get());
	}
}
