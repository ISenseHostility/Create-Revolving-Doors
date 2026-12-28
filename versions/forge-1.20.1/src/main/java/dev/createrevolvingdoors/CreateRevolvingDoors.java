package dev.createrevolvingdoors;

import com.simibubi.create.AllCreativeModeTabs;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.network.DoorNetwork;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;

@Mod(CreateRevolvingDoors.ID)
public class CreateRevolvingDoors {

	public static final String ID = "create_revolving_doors";

	/** Newer versions of Forge prefer to get the context as a parameter, but NeoForge and older versions can't do that. */
	@SuppressWarnings("removal")
	public CreateRevolvingDoors() {
		IEventBus modBus = FMLJavaModLoadingContext.get()
			.getModEventBus();
		ModContent.register(modBus);
		modBus.addListener(this::commonSetup);
		modBus.addListener(this::addToCreativeTab);
		DoorNetwork.register();
	}

	public static ResourceLocation id(String path) {
		return new ResourceLocation(ID, path);
	}

	private void commonSetup(FMLCommonSetupEvent event) {
		event.enqueueWork(RevolvingDoorBlock::registerStressValues);
	}

	private void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
		if (event.getTabKey().equals(AllCreativeModeTabs.BASE_CREATIVE_TAB.getKey()))
			event.accept(ModContent.REVOLVING_DOOR_ITEM);
	}
}
