package dev.createrevolvingdoors.gametest;

import java.util.List;
import java.util.UUID;
import java.util.function.ObjLongConsumer;
import java.util.function.Supplier;

import org.slf4j.Logger;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.zurrtum.create.AllBlocks;
import com.zurrtum.create.content.kinetics.base.KineticBlockEntity;
import com.zurrtum.create.content.kinetics.deployer.DeployerFakePlayer;
import com.zurrtum.create.content.kinetics.motor.CreativeMotorBlock;
import com.zurrtum.create.content.kinetics.motor.CreativeMotorBlockEntity;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import dev.createrevolvingdoors.ModContent;
import dev.createrevolvingdoors.door.DoorShape;
import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import dev.createrevolvingdoors.door.RevolvingDoorPartBlock;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Run these with {@code gradlew runGameTests}. Fabric looks for every method here with {@link GameTest} on it.
 */
public class RevolvingDoorTests {

	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String EMPTY_ROOM = CreateRevolvingDoors.ID + ":empty";
	private static final BlockPos DOOR = new BlockPos(5, 2, 5);
	private static final BlockPos BELOW = DOOR.below();

	// Building

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void breakingOneBlockRemovesOnlyItsLayer(GameTestHelper helper) {
		buildDoor(helper, Axis.Z, 3);
		helper.startSequence()
			.thenExecuteAfter(3, () -> {
				assertLayer(helper, 0, false, true);
				assertLayer(helper, 1, false, false);
				assertLayer(helper, 2, true, false);
				helper.destroyBlock(DOOR.offset(1, 1, 1));
			})
			.thenExecuteAfter(3, () -> {
				assertLayer(helper, 0, true, true);
				assertNoLayer(helper, 1);
				assertLayer(helper, 2, true, true);
				helper.assertItemEntityCountIs(ModContent.REVOLVING_DOOR_ITEM.get(), DOOR, 5, 1);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void aBlockedLayerDropsInsteadOfReplacingBlocks(GameTestHelper helper) {
		helper.setBlock(DOOR.offset(-1, 1, 0), Blocks.DIAMOND_BLOCK);
		buildDoor(helper, Axis.Z);
		helper.startSequence()
			.thenExecuteAfter(4, () -> {
				helper.assertBlockPresent(Blocks.DIAMOND_BLOCK, DOOR.offset(-1, 1, 0));
				assertLayer(helper, 0, true, true);
				helper.assertBlockPresent(Blocks.AIR, DOOR.above());
				helper.assertBlockNotPresent(ModContent.REVOLVING_DOOR_PART.get(), DOOR.offset(1, 1, 0));
				helper.assertItemEntityCountIs(ModContent.REVOLVING_DOOR_ITEM.get(), DOOR, 4, 1);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void theItemOnlyWorksWhereThereIsRoom(GameTestHelper helper) {
		buildFloor(helper);
		Player player = makePlayer(helper);
		ItemStack stack = new ItemStack(ModContent.REVOLVING_DOOR_ITEM.get(), 2);
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);

		helper.setBlock(DOOR.offset(1, 0, 1), Blocks.DIAMOND_BLOCK);
		helper.placeAt(player, stack, BELOW, Direction.UP);
		helper.assertBlockPresent(Blocks.AIR, DOOR);
		assertEquals(stack.getCount(), 2, "items left after trying to place it without room");

		helper.setBlock(DOOR.offset(1, 0, 1), Blocks.AIR);
		helper.placeAt(player, stack, BELOW, Direction.UP);
		helper.assertBlockPresent(ModContent.REVOLVING_DOOR.get(), DOOR);
		assertEquals(stack.getCount(), 1, "items left after placing it");
		helper.succeed();
	}

	/** Clicks on the side of an outer block at the bottom, while looking along the other axis. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void theItemStacksFromAnySideAndCopiesTheDirection(GameTestHelper helper) {
		buildDoor(helper, Axis.X, 1);
		Player player = makePlayer(helper);
		ItemStack stack = new ItemStack(ModContent.REVOLVING_DOOR_ITEM.get(), 5);
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		player.setYRot(0);
		helper.startSequence()
			.thenExecuteAfter(3, () -> {
				for (int i = 0; i < 3; i++)
					useItemOn(helper, player, DOOR.offset(1, 0, -1), Direction.EAST);
			})
			.thenExecuteAfter(3, () -> {
				for (int layer = 0; layer < 4; layer++) {
					assertLayer(helper, layer, layer == 3, layer == 0);
					helper.assertBlockProperty(DOOR.above(layer), RevolvingDoorBlock.PASSAGE, Axis.X);
				}
				assertEquals(stack.getCount(), 2, "items left");
			})
			.thenSucceed();
	}

	/** In version 0.1.0 a door was always two blocks tall, with an ordinary part above the middle. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void doorsFromTheFirstVersionBecomeTwoLayers(GameTestHelper helper) {
		buildFloor(helper);
		BlockState part = ModContent.REVOLVING_DOOR_PART.get()
			.defaultBlockState()
			.setValue(RevolvingDoorBlock.PASSAGE, Axis.X);
		DoorShape.forEachBlock(DOOR, 2, pos -> {
			BlockPos offset = pos.subtract(DOOR);
			boolean isMiddle = offset.equals(BlockPos.ZERO);
			BlockState state = isMiddle ? ModContent.REVOLVING_DOOR.get()
				.defaultBlockState()
				.setValue(RevolvingDoorBlock.PASSAGE, Axis.X)
				: part.setValue(RevolvingDoorPartBlock.X, offset.getX() + 1)
					.setValue(RevolvingDoorPartBlock.Z, offset.getZ() + 1)
					.setValue(RevolvingDoorBlock.TOP, offset.getY() == 1);
			// Without telling the neighbors, because that is how blocks get loaded.
			helper.getLevel()
				.setBlock(helper.absolutePos(pos), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		});
		helper.startSequence()
			.thenExecuteAfter(5, () -> {
				assertLayer(helper, 0, false, true);
				assertLayer(helper, 1, true, false);
				helper.assertItemEntityCountIs(ModContent.REVOLVING_DOOR_ITEM.get(), DOOR, 5, 0);
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void sneakingWithAWrenchPicksUpOneLayer(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		helper.startSequence()
			.thenExecuteAfter(3, () -> {
				Player player = makePlayer(helper);
				BlockPos part = helper.absolutePos(DOOR.offset(1, 1, 0));
				BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(part), Direction.UP, part, false);
				ModContent.REVOLVING_DOOR_PART.get()
					.onSneakWrenched(helper.getLevel()
						.getBlockState(part), new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
				assertNoLayer(helper, 1);
				assertEquals(player.getInventory()
					.countItem(ModContent.REVOLVING_DOOR_ITEM.get()), 1, "doors in the inventory");
				helper.assertItemEntityCountIs(ModContent.REVOLVING_DOOR_ITEM.get(), DOOR, 4, 0);
			})
			.thenExecuteAfter(2, () -> assertLayer(helper, 0, true, true))
			.thenSucceed();
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void theRecipeLoads(GameTestHelper helper) {
		helper.assertTrue(helper.getLevel()
			.recipeAccess()
			.byKey(ResourceKey.create(Registries.RECIPE, CreateRevolvingDoors.id("revolving_door")))
			.isPresent(), "The crafting recipe is missing");
		helper.succeed();
	}

	/** Schematics and structure blocks can put everything the other way around, and in a mirror. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void doorsStayWholeInARotatedStructure(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		helper.startSequence()
			.thenExecuteAfter(3, () -> {
				ServerLevel level = helper.getLevel();
				StructureTemplate structure = new StructureTemplate();
				structure.fillFromWorld(level, helper.absolutePos(DOOR.offset(-1, 0, -1)), new BlockPos(3, 2, 3), false, List.of());
				for (Rotation rotation : Rotation.values())
					for (Mirror mirror : Mirror.values()) {
						for (int layer = 0; layer < 2; layer++)
							helper.setBlock(DOOR.above(layer), Blocks.AIR);
						assertNoLayer(helper, 0);
						assertNoLayer(helper, 1);

						StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation)
							.setMirror(mirror);
						BlockPos corner = helper.absolutePos(DOOR)
							.subtract(StructureTemplate.calculateRelativePosition(settings, new BlockPos(1, 0, 1)));
						structure.placeInWorld(level, corner, corner, settings, level.getRandom(), Block.UPDATE_CLIENTS);
						// Before the doors get a chance to repair themselves.
						Axis passage = rotation.ordinal() % 2 == 0 ? Axis.Z : Axis.X;
						String how = rotation + " " + mirror;
						for (int layer = 0; layer < 2; layer++) {
							BlockPos middle = DOOR.above(layer);
							assertEquals(helper.getBlockState(middle)
								.getValue(RevolvingDoorBlock.PASSAGE), passage, "direction of layer " + layer + " after " + how);
							for (BlockPos offset : DoorShape.PART_OFFSETS) {
								BlockPos part = middle.offset(offset);
								assertEquals(helper.getBlockState(part), RevolvingDoorPartBlock.stateFor(level, helper.absolutePos(part), offset, passage),
									"part " + offset + " after " + how);
							}
						}
					}
			})
			.thenExecuteAfter(4, () -> {
				assertLayer(helper, 0, false, true);
				assertLayer(helper, 1, true, false);
				helper.assertBlockProperty(DOOR, RevolvingDoorBlock.PASSAGE, Axis.X);
			})
			.thenSucceed();
	}

	/** This is what a player's game sees when they leave: the blocks are gone, but the door still does something. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void aDoorWhoseBlocksAreGoneDoesNotCrash(GameTestHelper helper) {
		BlockPos nothing = helper.absolutePos(DOOR);
		assertEquals(RevolvingDoorBlock.findTop(helper.getLevel(), nothing), nothing, "top");
		assertEquals(RevolvingDoorBlock.findBottom(helper.getLevel(), nothing), nothing, "bottom");
		helper.succeed();
	}

	/** Next to a piston that has room, to be sure that they do get power. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void pistonsCannotMoveTheDoor(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		BlockPos blocked = DOOR.offset(2, 0, 0);
		BlockPos signal = DOOR.offset(3, 0, 0);
		BlockPos free = DOOR.offset(3, 0, 1);
		helper.startSequence()
			.thenExecuteAfter(3, () -> {
				helper.setBlock(blocked, Blocks.PISTON.defaultBlockState()
					.setValue(PistonBaseBlock.FACING, Direction.WEST));
				helper.setBlock(free, Blocks.PISTON.defaultBlockState()
					.setValue(PistonBaseBlock.FACING, Direction.SOUTH));
				helper.setBlock(signal, Blocks.REDSTONE_BLOCK);
			})
			.thenExecuteAfter(5, () -> {
				helper.assertBlockProperty(free, PistonBaseBlock.EXTENDED, true);
				helper.assertBlockProperty(blocked, PistonBaseBlock.EXTENDED, false);
				assertLayer(helper, 0, false, true);
				assertLayer(helper, 1, true, false);
			})
			.thenSucceed();
	}

	/** To the game, a block that nobody bumps into is something that a liquid can wash away. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void waterDoesNotWashTheDoorAway(GameTestHelper helper) {
		assertSurvives(helper, Blocks.WATER);
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 400)
	public void lavaDoesNotBurnTheDoorAway(GameTestHelper helper) {
		assertSurvives(helper, Blocks.LAVA);
	}

	/** Pours it in front of both openings and on the roof, and waits until it is all around the door. */
	private static void assertSurvives(GameTestHelper helper, Block liquid) {
		buildDoor(helper, Axis.Z);
		// Keeps it away from the other tests.
		for (int i = 0; i < 11; i++)
			for (int y = 2; y < 5; y++)
				for (BlockPos wall : new BlockPos[] { new BlockPos(i, y, 0), new BlockPos(i, y, 10), new BlockPos(0, y, i), new BlockPos(10, y, i) })
					helper.setBlock(wall, Blocks.SMOOTH_STONE);
		helper.startSequence()
			.thenExecuteAfter(3, () -> {
				for (BlockPos source : new BlockPos[] { DOOR.offset(0, 0, -2), DOOR.offset(0, 0, 2), DOOR.above(2) })
					helper.setBlock(source, liquid);
			})
			.thenWaitUntil(() -> {
				for (BlockPos corner : new BlockPos[] { DOOR.offset(-2, 0, -2), DOOR.offset(2, 0, -2), DOOR.offset(-2, 0, 2), DOOR.offset(2, 0, 2),
					DOOR.offset(1, 2, 0), DOOR.offset(-1, 2, 0) })
					helper.assertBlockPresent(liquid, corner);
			})
			// Long enough to get one block further, for whichever it is.
			.thenExecuteAfter(40, () -> {
				assertLayer(helper, 0, false, true);
				assertLayer(helper, 1, true, false);
			})
			.thenSucceed();
	}

	/** This is how the game decides where rain and snow stop. The test room has a ceiling, so ask about the blocks. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void theRoofKeepsTheRainOut(GameTestHelper helper) {
		buildDoor(helper, Axis.X, 3);
		helper.startSequence()
			.thenExecuteAfter(3, () -> DoorShape.forEachBlock(DOOR.above(2), 1,
				pos -> helper.assertTrue(Heightmap.Types.MOTION_BLOCKING.isOpaque()
					.test(helper.getBlockState(pos)), "It rains through the roof at " + pos)))
			.thenSucceed();
	}

	// Layers working together

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void allLayersTurnAsOneAndCostStressEach(GameTestHelper helper) {
		buildDoor(helper, Axis.Z, 4);
		addMotor(helper, 32);
		helper.startSequence()
			.thenExecuteAfter(20, () -> {
				helper.assertTrue(door(helper).getAngle() != 0, "The door should be turning");
				for (int layer = 0; layer < 4; layer++)
					assertEquals(layer(helper, layer).getAngle(), door(helper).getAngle(), "angle of layer " + layer);
				assertEquals(networkStress(helper), 4 * 32f, "stress of four layers");
				helper.destroyBlock(DOOR.above(2));
			})
			.thenExecuteAfter(10, () -> {
				assertEquals(networkStress(helper), 2 * 32f, "stress of the two layers that are left");
				assertEquals(layer(helper, 3).getSpeed(), 0f, "speed of the loose layer");
			})
			.thenSucceed();
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void canBePoweredFromAbove(GameTestHelper helper) {
		buildDoor(helper, Axis.Z, 3);
		addMotor(helper, DOOR.above(3), Direction.DOWN, 32);
		whenReady(helper, () -> spawnVillager(helper, relativeToDoor(Axis.Z, 0, -1.2)), (villager, ticks) -> {
			if (along(helper, villager, Axis.Z) > 1.4)
				helper.succeed();
		});
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void redstoneNextToAnyLayerWorksOnTheWholeDoor(GameTestHelper helper) {
		buildDoor(helper, Axis.Z, 3);
		addMotor(helper, 64);
		BlockPos signal = DOOR.offset(2, 2, 1);
		helper.startSequence()
			.thenExecuteAfter(5, () -> helper.setBlock(signal, Blocks.REDSTONE_BLOCK))
			.thenExecuteAfter(2, () -> helper.assertTrue(door(helper).isLocked(), "Redstone did not lock the door"))
			.thenExecute(() -> helper.setBlock(signal, Blocks.AIR))
			.thenExecuteAfter(2, () -> helper.assertFalse(door(helper).isLocked(), "The door did not unlock"))
			.thenExecute(() -> helper.setBlock(signal, Blocks.REDSTONE_BLOCK))
			.thenExecuteAfter(2, () -> helper.destroyBlock(DOOR.above(2)))
			.thenExecuteAfter(3, () -> helper.assertFalse(door(helper).isLocked(),
				"The signal only touched the layer that is gone, so the door should have unlocked"))
			.thenSucceed();
	}

	/** A door of a single layer is a cat flap: things fit through, people don't. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void oneLayerIsTooLowForPeople(GameTestHelper helper) {
		buildDoor(helper, Axis.Z, 1);
		addMotor(helper, 32);
		Entity[] item = new Entity[1];
		whenReady(helper, () -> {
			item[0] = spawnApple(helper, relativeToDoor(Axis.Z, 0, -1.2));
			return spawnVillager(helper, relativeToDoor(Axis.Z, 0, 2));
		}, (villager, ticks) -> {
			villager.setDeltaMovement(0, 0, -0.2);
			helper.assertTrue(along(helper, villager, Axis.Z) > 1.4, "The villager got in");
			if (ticks > 60) {
				helper.assertTrue(along(helper, item[0], Axis.Z) > 1.4, "The item did not get through");
				helper.succeed();
			}
		});
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void tallDoorsAlsoCarryPeopleWhoFly(GameTestHelper helper) {
		buildDoor(helper, Axis.Z, 5);
		addMotor(helper, 32);
		whenReady(helper, () -> {
			Entity villager = spawnVillager(helper, relativeToDoor(Axis.Z, 0, -1.2).add(0, 2.5, 0));
			villager.setNoGravity(true);
			return villager;
		}, (villager, ticks) -> {
			if (along(helper, villager, Axis.Z) > 1.4)
				helper.succeed();
		});
	}

	/** Anyone who can open wooden doors plans a route through a door that turns, but not through one that stands still. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 400)
	public void villagersWalkIntoATurningDoorByThemselves(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		// A room with a wall in the middle, so that there is no other way to the other side.
		for (int x = 0; x < 11; x++)
			for (int z = 0; z < 11; z++)
				if (x == 0 || z == 0 || x == 10 || z == 10 || z == 5 && Math.abs(x - 5) > 1)
					for (int y = 2; y < 5; y++)
						helper.setBlock(x, y, z, Blocks.SMOOTH_STONE);
		BlockPos signal = DOOR.offset(2, 1, 0);
		BlockPos goal = helper.absolutePos(DOOR.offset(0, 0, 4));
		Mob[] mobs = new Mob[2];
		helper.startSequence()
			.thenExecuteAfter(5, () -> {
				mobs[0] = helper.spawn(mobType("villager"), relativeToDoor(Axis.Z, 0, -3));
				mobs[1] = helper.spawn(mobType("cow"), relativeToDoor(Axis.Z, 2, -3));
			})
			.thenExecuteAfter(10, () -> {
				helper.assertFalse(hasRoute(mobs[0], goal), "The villager wants to go through a door that stands still");
				addMotor(helper, 32);
			})
			.thenExecuteAfter(10, () -> {
				helper.assertFalse(hasRoute(mobs[1], goal), "The cow wants to go through the door");
				helper.assertTrue(hasRoute(mobs[0], goal), "The villager doesn't want to go through the turning door");
				helper.setBlock(signal, Blocks.REDSTONE_BLOCK);
			})
			.thenExecuteAfter(5, () -> {
				helper.assertFalse(hasRoute(mobs[0], goal), "The villager wants to go through a locked door");
				helper.setBlock(signal, Blocks.SMOOTH_STONE);
			})
			.thenWaitUntil(() -> {
				// Villagers have their own plans too, so keep reminding this one.
				if (helper.getTick() % 20 == 0 || mobs[0].getNavigation()
					.isDone())
					mobs[0].getNavigation()
						.moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 0.5);
				helper.assertTrue(along(helper, mobs[0], Axis.Z) > 1.4, "The villager did not walk through the door");
			})
			.thenExecute(() -> helper.assertTrue(along(helper, mobs[1], Axis.Z) < -0.9, "The cow went along"))
			.thenSucceed();
	}

	private static boolean hasRoute(Mob mob, BlockPos goal) {
		mob.getNavigation()
			.stop();
		Path route = mob.getNavigation()
			.createPath(goal, 0);
		return route != null && route.canReach();
	}

	// Carrying

	@GameTest(structure = EMPTY_ROOM, maxTicks = 110)
	public void carriesSlowly(GameTestHelper helper) {
		assertCarriesThrough(helper, Axis.Z, 8, 60, 100);
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void carriesFast(GameTestHelper helper) {
		assertCarriesThrough(helper, Axis.Z, 64, 5, 20);
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void carriesInReverse(GameTestHelper helper) {
		assertCarriesThrough(helper, Axis.Z, -64, 5, 20);
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void carriesAlongTheOtherAxis(GameTestHelper helper) {
		assertCarriesThrough(helper, Axis.X, 64, 5, 20);
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void carriesAtTopSpeed(GameTestHelper helper) {
		assertCarriesThrough(helper, Axis.Z, 256, 1, 15);
	}

	/** The tallest mob that should still fit under the roof. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void carriesSkeletons(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		addMotor(helper, 32);
		whenReady(helper, () -> spawnMob(helper, "skeleton", relativeToDoor(Axis.Z, 0, -1.2)),
			(skeleton, ticks) -> {
				if (along(helper, skeleton, Axis.Z) > 1.4)
					helper.succeed();
			});
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void carriesTheWidestMobsFast(GameTestHelper helper) {
		assertCarriesRavager(helper, 128);
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void carriesTheWidestMobsAtTopSpeed(GameTestHelper helper) {
		assertCarriesRavager(helper, -256);
	}

	/** They are too wide to turn along with the door, so they have to be dragged past the walls. */
	private static void assertCarriesRavager(GameTestHelper helper, int rpm) {
		buildDoor(helper, Axis.Z, 3);
		addMotor(helper, rpm);
		whenReady(helper, () -> spawnMob(helper, "ravager", relativeToDoor(Axis.Z, 0, -1.2)), (ravager, ticks) -> {
			if (along(helper, ravager, Axis.Z) > 1.4)
				helper.succeed();
		});
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void carriesItems(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		addMotor(helper, 32);
		whenReady(helper, () -> spawnApple(helper, relativeToDoor(Axis.Z, 0, -1.2)), (item, ticks) -> {
			if (along(helper, item, Axis.Z) > 1.4)
				helper.succeed();
		});
	}

	/** Puts a villager in front of the door and checks how long it takes to come out of the other side. */
	private static void assertCarriesThrough(GameTestHelper helper, Axis passage, int rpm, int minTicks, int maxTicks) {
		buildDoor(helper, passage);
		addMotor(helper, rpm);
		whenReady(helper, () -> spawnVillager(helper, relativeToDoor(passage, 0, -1.2)), (villager, ticks) -> {
			if (along(helper, villager, passage) < 1.4)
				return;
			LOGGER.info("{} RPM along {}: through in {} ticks, leaving at {}", rpm, passage, ticks,
				villager.getDeltaMovement());
			helper.assertTrue(ticks >= minTicks && ticks <= maxTicks,
				"Took " + ticks + " ticks instead of " + minTicks + " to " + maxTicks);
			helper.succeed();
		});
	}

	/** This is what happens to a player when the server doesn't agree with how they moved. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void someoneWhoIsPutBackWhileLeavingStillGetsOut(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		addMotor(helper, 64);
		boolean[] putBack = { false };
		whenReady(helper, () -> spawnVillager(helper, relativeToDoor(Axis.Z, 0, -1.2)), (villager, ticks) -> {
			double along = along(helper, villager, Axis.Z);
			if (!putBack[0] && along > 0.9) {
				// Between the middle and one of the curved walls, so walking straight ahead doesn't work.
				Vec3 behindWall = helper.absoluteVec(relativeToDoor(Axis.Z, -0.8, 0.3));
				villager.setPos(behindWall.x, behindWall.y, behindWall.z);
				putBack[0] = true;
				return;
			}
			if (along < 1.4)
				return;
			helper.assertTrue(putBack[0], "The villager was never put back");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void theServerOnlyChecksPlayersAgainstTheRoof(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		// Deployers count as players too, and are much easier to make.
		ServerPlayer player = new DeployerFakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "test-player"));
		AABB inWall = AABB.ofSize(helper.absoluteVec(relativeToDoor(Axis.Z, 1.4, 0).add(0, 1, 0)), 0.2, 1, 0.2);
		AABB inRoof = AABB.ofSize(helper.absoluteVec(relativeToDoor(Axis.Z, 0, 0.9).add(0, 2, 0)), 0.2, 0.1, 0.2);
		whenReady(helper, () -> spawnVillager(helper, new Vec3(1.5, 2, 1.5)), (villager, ticks) -> {
			ServerLevel level = helper.getLevel();
			helper.assertTrue(level.noCollision(player, inWall), "The wall stops players");
			helper.assertFalse(level.noCollision(villager, inWall), "The wall does not stop villagers");
			helper.assertFalse(level.noCollision(player, inRoof), "The roof does not stop players");
			helper.assertFalse(level.noCollision(villager, inRoof), "The roof does not stop villagers");
			helper.succeed();
		});
	}

	// Stopping people

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void nobodyGetsThroughAStoppedDoor(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		whenReady(helper, () -> spawnVillager(helper, relativeToDoor(Axis.Z, 0.4, -1.2)), (villager, ticks) -> {
			villager.setDeltaMovement(ticks % 40 < 20 ? 0.2 : -0.2, 0, 0.2);
			helper.assertTrue(along(helper, villager, Axis.Z) < 0.9, "The villager got through");
			if (ticks > 80)
				helper.succeed();
		});
	}

	/** Only works on people who are exactly halfway. Otherwise their compartment is still open to one side. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 130)
	public void lockingAPoweredDoorTrapsPeopleHalfway(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		addMotor(helper, 16);
		long[] lockedAt = { 0 };
		float[] lockedAngle = { 0 };
		whenReady(helper, () -> {
			// Wait until the villager would end up in the middle of a compartment.
			boolean compartmentFacesVillager = Math.abs(door(helper).getAngle() % 90 - 45) < 3;
			return compartmentFacesVillager ? spawnVillager(helper, relativeToDoor(Axis.Z, 0, -1.2)) : null;
		}, (villager, ticks) -> {
			double along = along(helper, villager, Axis.Z);
			if (lockedAt[0] == 0) {
				if (along < -0.05)
					return;
				helper.setBlock(DOOR.offset(2, 0, 0), Blocks.REDSTONE_BLOCK);
				helper.assertTrue(door(helper).isLocked(), "Redstone did not lock the door");
				lockedAt[0] = ticks;
				lockedAngle[0] = door(helper).getAngle();
				return;
			}
			long ticksLocked = ticks - lockedAt[0];
			villager.setDeltaMovement(0, 0, ticksLocked < 25 ? 0.2 : -0.2);
			helper.assertTrue(Math.abs(along) < 1, "The villager escaped");
			assertEquals(door(helper).getAngle(), lockedAngle[0], "angle of the locked door");
			if (ticksLocked > 50)
				helper.succeed();
		});
	}

	// Pushing

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void pushingTurnsTheShaftUntilYouStop(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		helper.setBlock(BELOW, AllBlocks.SHAFT.defaultBlockState());
		helper.onEachTick(() -> {
			if (helper.getTick() >= 5 && helper.getTick() < 40 && helper.getTick() % 3 == 0)
				door(helper).push(false);
		});
		helper.startSequence()
			.thenExecuteAfter(30, () -> {
				assertEquals(shaftSpeed(helper), (float) -RevolvingDoorBlockEntity.PUSH_RPM, "shaft speed");
				assertEquals(door(helper).getOrCreateNetwork()
					.calculateCapacity(), 64f, "stress capacity");
				helper.assertTrue(door(helper).isPushed(), "The door should count as pushed");
			})
			.thenExecuteAfter(30, () -> {
				assertEquals(shaftSpeed(helper), 0f, "shaft speed after letting go");
				assertEquals(door(helper).getSpeed(), 0f, "door speed after letting go");
			})
			.thenSucceed();
	}

	/** However tall it is, and also at the top. */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void pushingATallDoorIsJustAsEasy(GameTestHelper helper) {
		buildDoor(helper, Axis.Z, 4);
		BlockPos shaft = DOOR.above(4);
		helper.setBlock(shaft, AllBlocks.SHAFT.defaultBlockState());
		helper.onEachTick(() -> {
			if (helper.getTick() >= 5)
				door(helper).push(true);
		});
		helper.runAfterDelay(30, () -> {
			assertEquals(blockEntity(helper, shaft, KineticBlockEntity.class).getSpeed(), (float) RevolvingDoorBlockEntity.PUSH_RPM, "shaft speed");
			assertEquals(door(helper).getOrCreateNetwork()
				.calculateCapacity(), 64f, "stress capacity");
			assertEquals(networkStress(helper), 0f, "stress");
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void pushingAPoweredDoorDoesNothing(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		addMotor(helper, 16);
		helper.onEachTick(() -> {
			if (helper.getTick() >= 5)
				door(helper).push(false);
		});
		helper.runAfterDelay(40, () -> {
			assertEquals(door(helper).getSpeed(), 16f, "door speed");
			helper.assertFalse(door(helper).isPushed(), "The door should not count as pushed");
			helper.assertBlockPresent(AllBlocks.CREATIVE_MOTOR, BELOW);
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void aMotorStartingTheOtherWayDoesNotBreakTheDoor(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		helper.onEachTick(() -> {
			if (helper.getTick() >= 5)
				door(helper).push(false);
		});
		helper.runAfterDelay(20, () -> addMotor(helper, 16));
		helper.runAfterDelay(60, () -> {
			assertLayer(helper, 0, false, true);
			assertLayer(helper, 1, true, false);
			helper.succeed();
		});
	}

	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void aMotorAboveStartingTheOtherWayDoesNotBreakTheDoor(GameTestHelper helper) {
		buildDoor(helper, Axis.Z, 3);
		helper.onEachTick(() -> {
			if (helper.getTick() >= 5)
				door(helper).push(false);
		});
		helper.runAfterDelay(20, () -> addMotor(helper, DOOR.above(3), Direction.DOWN, 16));
		helper.runAfterDelay(60, () -> {
			for (int layer = 0; layer < 3; layer++)
				assertLayer(helper, layer, layer == 2, layer == 0);
			helper.succeed();
		});
	}

	/**
	 * One layer at the bottom is pushed all the time. That isn't enough to turn a crushing wheel, so the shaft stands
	 * still. The door in between still has to let people out.
	 */
	@GameTest(structure = EMPTY_ROOM, maxTicks = 100)
	public void anOverstressedDoorGivesWayWithoutTurningTheShaft(GameTestHelper helper) {
		buildDoor(helper, Axis.Z, 1);
		BlockPos shaft = DOOR.above();
		helper.setBlock(shaft, AllBlocks.SHAFT.defaultBlockState());
		for (int layer = 2; layer < 4; layer++)
			helper.setBlock(DOOR.above(layer), ModContent.REVOLVING_DOOR.get()
				.defaultBlockState());
		helper.setBlock(DOOR.above(4), AllBlocks.CRUSHING_WHEEL.defaultBlockState()
			.setValue(BlockStateProperties.AXIS, Axis.Y));
		BlockPos signal = DOOR.offset(2, 2, 0);
		boolean[] pushing = { false };
		helper.onEachTick(() -> {
			if (helper.getTick() < 5)
				return;
			door(helper).push(true);
			if (pushing[0])
				layer(helper, 2).push(false);
		});
		float[] angle = new float[1];
		helper.startSequence()
			.thenExecuteAfter(20, () -> {
				helper.assertTrue(layer(helper, 2).isOverStressed() && layer(helper, 2).hasSource(), "The door should be overstressed");
				assertEquals(layer(helper, 2).getAngle(), 0f, "angle of a door that nobody pushes");
				pushing[0] = true;
			})
			.thenExecuteAfter(20, () -> {
				angle[0] = layer(helper, 2).getAngle();
				helper.assertTrue(angle[0] > 180, "The door does not give way, or it turns the wrong way: " + angle[0]);
				assertEquals(layer(helper, 3).getAngle(), angle[0], "angle of the other layer");
				assertEquals(blockEntity(helper, shaft, KineticBlockEntity.class).getSpeed(), 0f, "speed of the overstressed shaft");
				helper.setBlock(signal, Blocks.REDSTONE_BLOCK);
				angle[0] = layer(helper, 2).getAngle();
			})
			.thenExecuteAfter(10, () -> {
				assertEquals(layer(helper, 2).getAngle(), angle[0], "angle of the locked door");
				helper.setBlock(signal, Blocks.AIR);
			})
			.thenExecuteAfter(10, () -> {
				helper.assertTrue(layer(helper, 2).getAngle() != angle[0], "The door does not turn after it unlocked");
				pushing[0] = false;
			})
			.thenExecuteAfter(10, () -> angle[0] = layer(helper, 2).getAngle())
			.thenExecuteAfter(5, () -> assertEquals(layer(helper, 2).getAngle(), angle[0], "angle after letting go"))
			.thenSucceed();
	}

	// Redstone

	@GameTest(structure = EMPTY_ROOM, maxTicks = 200)
	public void aComparatorPulsesEveryQuarterTurn(GameTestHelper helper) {
		buildDoor(helper, Axis.Z);
		BlockPos comparator = DOOR.offset(2, 0, 0);
		helper.setBlock(comparator, Blocks.COMPARATOR.defaultBlockState()
			.setValue(ComparatorBlock.FACING, Direction.WEST));
		addMotor(helper, 16);

		int[] pulses = { 0 };
		boolean[] wasOn = { false };
		helper.onEachTick(() -> {
			boolean on = helper.getBlockState(comparator)
				.getValue(ComparatorBlock.POWERED);
			if (on && !wasOn[0])
				pulses[0]++;
			wasOn[0] = on;
		});
		// 16 RPM is 4.8 degrees per tick, so two full turns take 150 ticks.
		helper.runAfterDelay(162, () -> {
			assertEquals(pulses[0], 8, "pulses in two turns");
			helper.assertFalse(door(helper).isLocked(), "The door must not lock itself");
			helper.succeed();
		});
	}

	// Helpers

	private static void assertEquals(Object actual, Object expected, String what) {
		if (!expected.equals(actual))
			throw new IllegalStateException("Expected " + what + " to be " + expected + ", but it was " + actual);
	}

	/** In survival mode, unlike the one that comes with the game. */
	private static Player makePlayer(GameTestHelper helper) {
		return new Player(helper.getLevel(), new GameProfile(UUID.randomUUID(), "test-player")) {
			@Override
			public GameType gameMode() {
				return GameType.SURVIVAL;
			}
		};
	}

	private static Entity spawnApple(GameTestHelper helper, Vec3 pos) {
		return helper.spawnItem(Items.APPLE, (float) pos.x, (float) pos.y, (float) pos.z);
	}

	private static void buildFloor(GameTestHelper helper) {
		for (int x = 0; x < 11; x++)
			for (int z = 0; z < 11; z++)
				helper.setBlock(x, 1, z, Blocks.SMOOTH_STONE);
	}

	/** Two layers, so that people fit through. */
	private static void buildDoor(GameTestHelper helper, Axis passage) {
		buildDoor(helper, passage, 2);
	}

	private static void buildDoor(GameTestHelper helper, Axis passage, int height) {
		buildFloor(helper);
		for (int layer = 0; layer < height; layer++)
			helper.setBlock(DOOR.above(layer), ModContent.REVOLVING_DOOR.get()
				.defaultBlockState()
				.setValue(RevolvingDoorBlock.PASSAGE, passage));
	}

	private static void assertLayer(GameTestHelper helper, int layer, boolean top, boolean bottom) {
		BlockPos middle = DOOR.above(layer);
		helper.assertBlockPresent(ModContent.REVOLVING_DOOR.get(), middle);
		helper.assertBlockProperty(middle, RevolvingDoorBlock.TOP, top);
		helper.assertBlockProperty(middle, RevolvingDoorBlock.BOTTOM, bottom);
		for (BlockPos offset : DoorShape.PART_OFFSETS) {
			helper.assertBlockPresent(ModContent.REVOLVING_DOOR_PART.get(), middle.offset(offset));
			helper.assertBlockProperty(middle.offset(offset), RevolvingDoorBlock.TOP, top);
		}
	}

	private static void assertNoLayer(GameTestHelper helper, int layer) {
		DoorShape.forEachBlock(DOOR.above(layer), 1, pos -> helper.assertBlockPresent(Blocks.AIR, pos));
	}

	private static void useItemOn(GameTestHelper helper, Player player, BlockPos pos, Direction face) {
		BlockPos absolute = helper.absolutePos(pos);
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), face, absolute, false);
		player.getMainHandItem()
			.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
	}

	private static void addMotor(GameTestHelper helper, int rpm) {
		addMotor(helper, BELOW, Direction.UP, rpm);
	}

	private static void addMotor(GameTestHelper helper, BlockPos pos, Direction facing, int rpm) {
		helper.setBlock(pos, AllBlocks.CREATIVE_MOTOR.defaultBlockState()
			.setValue(CreativeMotorBlock.FACING, facing));
		blockEntity(helper, pos, CreativeMotorBlockEntity.class).generatedSpeed.setValue(rpm);
	}

	private static Entity spawnVillager(GameTestHelper helper, Vec3 pos) {
		return spawnMob(helper, "villager", pos);
	}

	/** Looks mobs up by name, because the list of them moved to a different class in Minecraft 26.2. */
	@SuppressWarnings("unchecked")
	private static EntityType<Mob> mobType(String name) {
		return (EntityType<Mob>) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(name));
	}

	private static Entity spawnMob(GameTestHelper helper, String name, Vec3 pos) {
		return helper.spawnWithNoFreeWill(mobType(name), pos);
	}

	/**
	 * Gives the door 5 ticks to build itself, spawns something, and then runs the check every tick, along with how many
	 * ticks it has been. If nothing gets spawned yet, it tries again the next tick.
	 * <p>
	 * Don't use onEachTick inside runAfterDelay instead: that crashes the game's test runner.
	 */
	private static void whenReady(GameTestHelper helper, Supplier<Entity> spawn, ObjLongConsumer<Entity> check) {
		Entity[] entity = new Entity[1];
		helper.onEachTick(() -> {
			long ticks = helper.getTick() - 5;
			if (ticks < 0)
				return;
			if (entity[0] == null)
				entity[0] = spawn.get();
			else
				check.accept(entity[0], ticks);
		});
	}

	private static <T extends BlockEntity> T blockEntity(GameTestHelper helper, BlockPos pos, Class<T> type) {
		return type.cast(helper.getLevel()
			.getBlockEntity(helper.absolutePos(pos)));
	}

	private static RevolvingDoorBlockEntity door(GameTestHelper helper) {
		return layer(helper, 0);
	}

	private static RevolvingDoorBlockEntity layer(GameTestHelper helper, int layer) {
		return blockEntity(helper, DOOR.above(layer), RevolvingDoorBlockEntity.class);
	}

	private static float networkStress(GameTestHelper helper) {
		return door(helper).getOrCreateNetwork()
			.calculateStress();
	}

	private static float shaftSpeed(GameTestHelper helper) {
		return blockEntity(helper, BELOW, KineticBlockEntity.class).getSpeed();
	}

	private static Vec3 relativeToDoor(Axis passage, double across, double along) {
		return Vec3.atBottomCenterOf(DOOR)
			.add(passage == Axis.X ? along : across, 0, passage == Axis.X ? across : along);
	}

	/** How far someone is past the middle of the door. */
	private static double along(GameTestHelper helper, Entity entity, Axis passage) {
		return helper.relativeVec(entity.position())
			.subtract(Vec3.atBottomCenterOf(DOOR))
			.get(passage);
	}
}
