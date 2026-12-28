package dev.createrevolvingdoors;

import java.util.function.Supplier;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import dev.createrevolvingdoors.door.RevolvingDoorItem;
import dev.createrevolvingdoors.door.RevolvingDoorPartBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything this mod adds to the game. */
public final class ModContent {

	private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateRevolvingDoors.ID);
	private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateRevolvingDoors.ID);
	private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
		DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateRevolvingDoors.ID);

	/** The middle of a layer. It holds the block entity, and shafts connect above and below it. */
	public static final DeferredBlock<RevolvingDoorBlock> REVOLVING_DOOR =
		BLOCKS.register("revolving_door", () -> new RevolvingDoorBlock(RevolvingDoorBlock.doorProperties()));

	/** The other 8 blocks of a layer. Invisible: they give it its collision and pass clicks on to the middle. */
	public static final DeferredBlock<RevolvingDoorPartBlock> REVOLVING_DOOR_PART =
		BLOCKS.register("revolving_door_part",
			() -> new RevolvingDoorPartBlock(RevolvingDoorBlock.doorProperties()
				.noLootTable()));

	public static final DeferredItem<RevolvingDoorItem> REVOLVING_DOOR_ITEM =
		ITEMS.register("revolving_door", () -> new RevolvingDoorItem(REVOLVING_DOOR.get(), new Item.Properties()));

	public static final Supplier<BlockEntityType<RevolvingDoorBlockEntity>> REVOLVING_DOOR_BE =
		BLOCK_ENTITIES.register("revolving_door",
			() -> BlockEntityType.Builder.of(RevolvingDoorBlockEntity::new, REVOLVING_DOOR.get())
				.build(null));

	private ModContent() {}

	static void register(IEventBus modBus) {
		BLOCKS.register(modBus);
		ITEMS.register(modBus);
		BLOCK_ENTITIES.register(modBus);
	}
}
