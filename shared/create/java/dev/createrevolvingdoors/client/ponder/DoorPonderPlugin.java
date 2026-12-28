package dev.createrevolvingdoors.client.ponder;

import com.simibubi.create.infrastructure.ponder.AllCreatePonderTags;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

/** Tells Ponder which scenes there are. The blocks in them come from the files in assets/.../ponder. */
public class DoorPonderPlugin implements PonderPlugin {

	private static final ResourceLocation DOOR = CreateRevolvingDoors.id("revolving_door");

	@Override
	public String getModId() {
		return CreateRevolvingDoors.ID;
	}

	@Override
	public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
		helper.forComponents(DOOR)
			.addStoryBoard("revolving_door/stacking", DoorScenes::stacking)
			.addStoryBoard("revolving_door/powered", DoorScenes::powered, AllCreatePonderTags.KINETIC_APPLIANCES)
			.addStoryBoard("revolving_door/pushed", DoorScenes::pushed, AllCreatePonderTags.KINETIC_SOURCES)
			.addStoryBoard("revolving_door/redstone", DoorScenes::redstone);
	}

	@Override
	public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
		helper.addToTag(AllCreatePonderTags.KINETIC_APPLIANCES)
			.add(DOOR);
		helper.addToTag(AllCreatePonderTags.KINETIC_SOURCES)
			.add(DOOR);
	}
}
