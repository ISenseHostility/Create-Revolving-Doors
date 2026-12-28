package dev.createrevolvingdoors;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import dev.createrevolvingdoors.door.RevolvingDoorItem;
import dev.createrevolvingdoors.door.RevolvingDoorPartBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** Everything this mod adds to the game. */
public final class ModContent {

	private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, CreateRevolvingDoors.ID);
	private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, CreateRevolvingDoors.ID);
	private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
		DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateRevolvingDoors.ID);

	/** The middle of a layer. It holds the block entity, and shafts connect above and below it. */
	public static final RegistryObject<RevolvingDoorBlock> REVOLVING_DOOR =
		BLOCKS.register("revolving_door", () -> new RevolvingDoorBlock(RevolvingDoorBlock.doorProperties()));

	/** The other 8 blocks of a layer. Invisible: they give it its collision and pass clicks on to the middle. */
	public static final RegistryObject<RevolvingDoorPartBlock> REVOLVING_DOOR_PART =
		BLOCKS.register("revolving_door_part",
			() -> new RevolvingDoorPartBlock(RevolvingDoorBlock.doorProperties()
				.noLootTable()));

	public static final RegistryObject<RevolvingDoorItem> REVOLVING_DOOR_ITEM =
		ITEMS.register("revolving_door", () -> new RevolvingDoorItem(REVOLVING_DOOR.get(), new Item.Properties()));

	public static final RegistryObject<BlockEntityType<RevolvingDoorBlockEntity>> REVOLVING_DOOR_BE =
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
