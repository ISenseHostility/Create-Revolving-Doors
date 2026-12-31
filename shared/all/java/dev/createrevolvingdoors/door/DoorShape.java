package dev.createrevolvingdoors.door;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Where the 3x3 blocks of one layer are, and which bits of them are solid.
 * <p>
 * The glass panels are deliberately missing here. Minecraft can't collide with something that turns, so
 * {@link DoorPassengers} keeps people out of them instead. It does the same for the pole, because people would get
 * stuck on its corners while they push. You can still click on the pole, so it does have an outline.
 */
public final class DoorShape {

	/** The blocks around the middle one. */
	public static final List<BlockPos> PART_OFFSETS = List.of(new BlockPos(-1, 0, -1), new BlockPos(0, 0, -1),
		new BlockPos(1, 0, -1), new BlockPos(-1, 0, 0), new BlockPos(1, 0, 0), new BlockPos(-1, 0, 1),
		new BlockPos(0, 0, 1), new BlockPos(1, 0, 1));

	/**
	 * The curved walls, as steps, for a door you walk through along Z: x1, z1, x2, z2. Measured in pixels from the corner
	 * of the middle block, so the whole layer runs from -16 to 32.
	 */
	private static final int[][] WALLS = {
		{ 30, 0, 32, 16 },
		{ 28, -5, 32, 0 },
		{ 28, 16, 32, 21 },
		{ 25, -9, 32, -5 },
		{ 25, 21, 32, 25 },
		{ -16, 0, -14, 16 },
		{ -16, -5, -12, 0 },
		{ -16, 16, -12, 21 },
		{ -16, -9, -9, -5 },
		{ -16, 21, -9, 25 }
	};

	/** Only the very top is solid. Zombies, villagers and skeletons are almost 2 blocks tall and need to fit below. */
	private static final VoxelShape ROOF = Block.box(0, 15.9, 0, 16, 16, 16);

	private static final VoxelShape POLE = Block.box(5, 0, 5, 11, 16, 11);

	/** Indexed by passage axis, then by whether there is a roof, then by x and z from the layer's lowest corner. */
	private static final VoxelShape[][][][] SHAPES = {
		{ buildShapes(Axis.X, false), buildShapes(Axis.X, true) },
		{ buildShapes(Axis.Z, false), buildShapes(Axis.Z, true) }
	};

	private DoorShape() {}

	/**
	 * The solid bits of one of the door's blocks.
	 *
	 * @param passage the axis people walk through the door along
	 * @param roof    whether this is the top layer
	 * @param x       0 to 2, where 1 is the middle
	 * @param z       0 to 2, where 1 is the middle
	 */
	public static VoxelShape getCollision(Axis passage, boolean roof, int x, int z) {
		return SHAPES[passage == Axis.X ? 0 : 1][roof ? 1 : 0][x][z];
	}

	/**
	 * What someone in particular bumps into.
	 * <p>
	 * A player's own game stops them at the curved walls. The server only checks the result, in one straight line per
	 * tick. That line cuts through the walls when a fast door swings them around, and then the server would put them back.
	 * So on the server, players only bump into the roof. The same goes for whatever they steer, such as a horse or a boat.
	 */
	public static VoxelShape getCollision(Axis passage, boolean roof, int x, int z, CollisionContext context) {
		if (context instanceof EntityCollisionContext someone && isMovedByPlayer(someone.getEntity()))
			return roof ? ROOF : Shapes.empty();
		return getCollision(passage, roof, x, z);
	}

	/** @param entity null if the game asks about nobody in particular */
	private static boolean isMovedByPlayer(Entity entity) {
		return entity instanceof ServerPlayer
			|| entity != null && entity.getControllingPassenger() instanceof ServerPlayer;
	}

	/** What you can click on. Takes the same values as {@link #getCollision(Axis, boolean, int, int)}. */
	public static VoxelShape getOutline(Axis passage, boolean roof, int x, int z) {
		VoxelShape collision = getCollision(passage, roof, x, z);
		return x == 1 && z == 1 ? Shapes.or(collision, POLE) : collision;
	}

	/** Runs the action for all blocks of a door, the middle ones included. */
	public static void forEachBlock(BlockPos bottomMiddle, int height, Consumer<BlockPos> action) {
		for (int layer = 0; layer < height; layer++) {
			BlockPos middle = bottomMiddle.above(layer);
			action.accept(middle);
			for (BlockPos offset : PART_OFFSETS)
				action.accept(middle.offset(offset));
		}
	}

	private static VoxelShape[][] buildShapes(Axis passage, boolean roof) {
		VoxelShape[][] shapes = new VoxelShape[3][3];
		for (int x = 0; x < 3; x++)
			for (int z = 0; z < 3; z++)
				shapes[x][z] = buildShape(passage, roof, x, z);
		return shapes;
	}

	private static VoxelShape buildShape(Axis passage, boolean roof, int x, int z) {
		int cellX = (x - 1) * 16;
		int cellZ = (z - 1) * 16;
		VoxelShape shape = roof ? ROOF : Shapes.empty();

		for (int[] box : WALLS) {
			// The door is symmetrical, so turning it a quarter is the same as swapping x and z.
			boolean swap = passage == Axis.X;
			int minX = Math.max(box[swap ? 1 : 0] - cellX, 0);
			int minZ = Math.max(box[swap ? 0 : 1] - cellZ, 0);
			int maxX = Math.min(box[swap ? 3 : 2] - cellX, 16);
			int maxZ = Math.min(box[swap ? 2 : 3] - cellZ, 16);
			if (minX < maxX && minZ < maxZ)
				shape = Shapes.or(shape, Block.box(minX, 0, minZ, maxX, 16, maxZ));
		}

		return shape.optimize();
	}
}
