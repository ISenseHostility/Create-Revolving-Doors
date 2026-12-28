package dev.createrevolvingdoors;

import java.util.function.Supplier;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import dev.createrevolvingdoors.door.RevolvingDoorItem;
import dev.createrevolvingdoors.door.RevolvingDoorPartBlock;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Everything this mod adds to the game. */
public final class ModContent {

	/** The middle of a layer. It holds the block entity, and shafts connect above and below it. */
	public static final Supplier<RevolvingDoorBlock> REVOLVING_DOOR = register(BuiltInRegistries.BLOCK, "revolving_door",
		new RevolvingDoorBlock(RevolvingDoorBlock.doorProperties()));

	/** The other 8 blocks of a layer. Invisible: they give it its collision and pass clicks on to the middle. */
	public static final Supplier<RevolvingDoorPartBlock> REVOLVING_DOOR_PART =
		register(BuiltInRegistries.BLOCK, "revolving_door_part",
			new RevolvingDoorPartBlock(RevolvingDoorBlock.doorProperties()
				.noLootTable()));

	public static final Supplier<RevolvingDoorItem> REVOLVING_DOOR_ITEM = register(BuiltInRegistries.ITEM,
		"revolving_door", new RevolvingDoorItem(REVOLVING_DOOR.get(), new Item.Properties()));

	public static final Supplier<BlockEntityType<RevolvingDoorBlockEntity>> REVOLVING_DOOR_BE =
		register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "revolving_door",
			FabricBlockEntityTypeBuilder.<RevolvingDoorBlockEntity>create(RevolvingDoorBlockEntity::new, REVOLVING_DOOR.get())
				.build());

	private ModContent() {}

	/** Calling this is enough: it makes the game run everything above. */
	static void register() {}

	private static <V, T extends V> Supplier<T> register(Registry<V> registry, String name, T thing) {
		Registry.register(registry, CreateRevolvingDoors.id(name), thing);
		return () -> thing;
	}
}
