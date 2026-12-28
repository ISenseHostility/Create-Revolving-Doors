package dev.createrevolvingdoors.client.ponder;

import com.zurrtum.create.client.infrastructure.ponder.AllCreatePonderTags;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import com.zurrtum.create.client.ponder.api.registration.PonderPlugin;
import com.zurrtum.create.client.ponder.api.registration.PonderSceneRegistrationHelper;
import com.zurrtum.create.client.ponder.api.registration.PonderTagRegistrationHelper;
import net.minecraft.resources.Identifier;

/** Tells Ponder which scenes there are. The blocks in them come from the files in assets/.../ponder. */
public class DoorPonderPlugin implements PonderPlugin {

	private static final Identifier DOOR = CreateRevolvingDoors.id("revolving_door");

	@Override
	public String getModId() {
		return CreateRevolvingDoors.ID;
	}

	@Override
	public void registerScenes(PonderSceneRegistrationHelper<Identifier> helper) {
		helper.forComponents(DOOR)
			.addStoryBoard("revolving_door/stacking", DoorScenes::stacking)
			.addStoryBoard("revolving_door/powered", DoorScenes::powered, AllCreatePonderTags.KINETIC_APPLIANCES)
			.addStoryBoard("revolving_door/pushed", DoorScenes::pushed, AllCreatePonderTags.KINETIC_SOURCES)
			.addStoryBoard("revolving_door/redstone", DoorScenes::redstone);
	}

	@Override
	public void registerTags(PonderTagRegistrationHelper<Identifier> helper) {
		helper.addToTag(AllCreatePonderTags.KINETIC_APPLIANCES)
			.add(DOOR);
		helper.addToTag(AllCreatePonderTags.KINETIC_SOURCES)
			.add(DOOR);
	}
}
