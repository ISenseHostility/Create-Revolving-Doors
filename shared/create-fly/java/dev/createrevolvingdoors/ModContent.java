package dev.createrevolvingdoors;

import java.util.function.Function;
import java.util.function.Supplier;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import dev.createrevolvingdoors.door.RevolvingDoorItem;
import dev.createrevolvingdoors.door.RevolvingDoorPartBlock;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Everything this mod adds to the game. */
public final class ModContent {

	/** The middle of a layer. It holds the block entity, and shafts connect above and below it. */
	public static final Supplier<RevolvingDoorBlock> REVOLVING_DOOR =
		block("revolving_door", RevolvingDoorBlock::new, RevolvingDoorBlock.doorProperties());

	/** The other 8 blocks of a layer. Invisible: they give it its collision and pass clicks on to the middle. */
	public static final Supplier<RevolvingDoorPartBlock> REVOLVING_DOOR_PART =
		block("revolving_door_part", RevolvingDoorPartBlock::new, RevolvingDoorBlock.doorProperties()
			.noLootTable());

	public static final Supplier<RevolvingDoorItem> REVOLVING_DOOR_ITEM = item("revolving_door",
		properties -> new RevolvingDoorItem(REVOLVING_DOOR.get(), properties.useBlockDescriptionPrefix()));

	public static final Supplier<BlockEntityType<RevolvingDoorBlockEntity>> REVOLVING_DOOR_BE =
		register(BuiltInRegistries.BLOCK_ENTITY_TYPE, "revolving_door",
			FabricBlockEntityTypeBuilder.<RevolvingDoorBlockEntity>create(RevolvingDoorBlockEntity::new, REVOLVING_DOOR.get())
				.build());

	private ModContent() {}

	/** Calling this is enough: it makes the game run everything above. */
	static void register() {}

	private static <T extends Block> Supplier<T> block(String name, Function<BlockBehaviour.Properties, T> factory,
		BlockBehaviour.Properties properties) {
		return register(BuiltInRegistries.BLOCK, name,
			factory.apply(properties.setId(ResourceKey.create(Registries.BLOCK, CreateRevolvingDoors.id(name)))));
	}

	private static <T extends Item> Supplier<T> item(String name, Function<Item.Properties, T> factory) {
		return register(BuiltInRegistries.ITEM, name,
			factory.apply(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, CreateRevolvingDoors.id(name)))));
	}

	private static <V, T extends V> Supplier<T> register(Registry<V> registry, String name, T thing) {
		Registry.register(registry, CreateRevolvingDoors.id(name), thing);
		return () -> thing;
	}
}
