package dev.createrevolvingdoors.door;

import org.jspecify.annotations.Nullable;

import com.zurrtum.create.api.equipment.goggles.IProxyHoveringInformation;
import com.zurrtum.create.api.stress.BlockStressValues;
import com.zurrtum.create.content.kinetics.base.KineticBlock;
import com.zurrtum.create.foundation.block.IBE;

import dev.createrevolvingdoors.ModContent;
import dev.createrevolvingdoors.version.VersionDifferences;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The middle block of one layer. It places the 8 other blocks of its layer around itself and takes them down again.
 * <p>
 * Layers that stand on top of each other and face the same way form a single door. The bottom layer is in charge of it.
 */
public class RevolvingDoorBlock extends KineticBlock
	implements IBE<RevolvingDoorBlockEntity>, IProxyHoveringInformation {

	/** The axis people walk through the door along. */
	public static final EnumProperty<Axis> PASSAGE = BlockStateProperties.HORIZONTAL_AXIS;
	/** Whether this is the top layer, which has the roof. */
	public static final BooleanProperty TOP = BooleanProperty.create("top");
	/** Whether this is the bottom layer. */
	public static final BooleanProperty BOTTOM = BlockStateProperties.BOTTOM;

	public RevolvingDoorBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(PASSAGE, Axis.Z)
			.setValue(TOP, true)
			.setValue(BOTTOM, true));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder.add(PASSAGE, TOP, BOTTOM));
	}

	/** For both blocks of the door. */
	public static Properties doorProperties() {
		return Properties.of()
			.mapColor(MapColor.TERRACOTTA_YELLOW)
			.strength(2f)
			.sound(SoundType.COPPER)
			.noOcclusion()
			// Most of these blocks have nothing to bump into. Without this, water and lava would wash them away.
			// From 26.3 on, the tag "blocks_motion_no_leaves" decides that, and where the rain stops.
			.forceSolidOn()
			.pushReaction(VersionDifferences.IMMOVABLE)
			.isValidSpawn((state, level, pos, entity) -> false)
			.isSuffocating((state, level, pos) -> false);
	}

	/** Tells Create what the door costs and gives. All values are per RPM, the same way Create counts them. */
	public static void registerStressValues() {
		Block door = ModContent.REVOLVING_DOOR.get();
		BlockStressValues.IMPACTS.register(door, () -> RevolvingDoorBlockEntity.STRESS_IMPACT);
		BlockStressValues.CAPACITIES.register(door, () -> RevolvingDoorBlockEntity.PUSH_STRESS_CAPACITY);
		BlockStressValues.setGeneratorSpeed(door, RevolvingDoorBlockEntity.PUSH_RPM);
	}

	/** For schematics and structures that are placed another way around. A mirrored door looks the same. */
	@Override
	public BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(PASSAGE, rotate(state.getValue(PASSAGE), rotation));
	}

	static Axis rotate(Axis passage, Rotation rotation) {
		boolean swap = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
		return swap ? (passage == Axis.X ? Axis.Z : Axis.X) : passage;
	}

	// Rotation

	@Override
	public Axis getRotationAxis(BlockState state) {
		return Axis.Y;
	}

	/** This also passes the rotation on from layer to layer. */
	@Override
	public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
		return face.getAxis() == Axis.Y;
	}

	// Stacking

	private static boolean isLayer(BlockGetter level, BlockPos pos, Axis passage) {
		BlockState state = level.getBlockState(pos);
		return state.is(ModContent.REVOLVING_DOOR.get()) && state.getValue(PASSAGE) == passage;
	}

	/** The middle of the layer that a block belongs to, or null if it isn't part of a door. */
	@Nullable
	public static BlockPos findMiddle(BlockGetter level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.is(ModContent.REVOLVING_DOOR.get()))
			return pos;
		if (state.is(ModContent.REVOLVING_DOOR_PART.get()) && RevolvingDoorPartBlock.hasMiddle(level, pos, state))
			return RevolvingDoorPartBlock.getMiddle(pos, state);
		return null;
	}

	/** @param middle the middle of any layer of the door */
	public static BlockPos findBottom(BlockGetter level, BlockPos middle) {
		return findLastLayer(level, middle, Direction.DOWN);
	}

	/** @param middle the middle of any layer of the door */
	public static BlockPos findTop(BlockGetter level, BlockPos middle) {
		return findLastLayer(level, middle, Direction.UP);
	}

	private static BlockPos findLastLayer(BlockGetter level, BlockPos middle, Direction direction) {
		BlockState state = level.getBlockState(middle);
		// When a player leaves, their game can forget the blocks around a door just before the door itself.
		if (!state.is(ModContent.REVOLVING_DOOR.get()))
			return middle;
		while (isLayer(level, middle.relative(direction), state.getValue(PASSAGE)))
			middle = middle.relative(direction);
		return middle;
	}

	private static BlockState connectToNeighbors(BlockState state, BlockGetter level, BlockPos pos) {
		Axis passage = state.getValue(PASSAGE);
		return state.setValue(TOP, !isLayer(level, pos.above(), passage))
			.setValue(BOTTOM, !isLayer(level, pos.below(), passage));
	}

	// Building and removing the other blocks

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		for (BlockPos offset : DoorShape.PART_OFFSETS)
			if (!level.getBlockState(pos.offset(offset))
				.canBeReplaced())
				return null;

		Axis passage = context.getHorizontalDirection()
			.getAxis();
		for (BlockPos neighbor : new BlockPos[] { pos.above(), pos.below() }) {
			BlockState state = level.getBlockState(neighbor);
			if (state.is(this))
				passage = state.getValue(PASSAGE);
		}
		return connectToNeighbors(defaultBlockState().setValue(PASSAGE, passage), level, pos);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
		Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		BlockState connected = connectToNeighbors(state, level, pos);
		if (connected != state)
			ticks.scheduleTick(pos, this, 1);
		return connected;
	}

	@Override
	public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
		super.onPlace(state, level, pos, oldState, isMoving);
		// Done a tick later so that it also works for /setblock and schematics.
		if (!oldState.is(this))
			level.scheduleTick(pos, this, 1);
	}

	@Override
	public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		BlockState connected = connectToNeighbors(state, level, pos);
		if (connected != state)
			level.setBlockAndUpdate(pos, connected);

		for (BlockPos offset : DoorShape.PART_OFFSETS) {
			BlockPos partPos = pos.offset(offset);
			BlockState wanted = RevolvingDoorPartBlock.stateFor(level, partPos, offset, state.getValue(PASSAGE));
			BlockState current = level.getBlockState(partPos);
			if (current == wanted)
				continue;
			if (!current.canBeReplaced() && !current.is(wanted.getBlock())) {
				level.destroyBlock(pos, true);
				return;
			}
			level.setBlockAndUpdate(partPos, wanted);
		}
		withBlockEntityDo(level, pos, RevolvingDoorBlockEntity::updateLock);
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean isMoving) {
		super.affectNeighborsAfterRemoval(state, level, pos, isMoving);
		for (BlockPos offset : DoorShape.PART_OFFSETS) {
			BlockPos partPos = pos.offset(offset);
			BlockState part = level.getBlockState(partPos);
			if (part.is(ModContent.REVOLVING_DOOR_PART.get()) && RevolvingDoorPartBlock.getMiddle(partPos, part)
				.equals(pos))
				level.setBlock(partPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		}
	}

	/** Turning just this block would leave the other 8 behind. Sneaking with a wrench still picks the layer up. */
	@Override
	public InteractionResult onWrenched(BlockState state, UseOnContext context) {
		return InteractionResult.PASS;
	}

	/** Goggles always show the bottom layer, because that one knows about the whole door. */
	@Override
	public BlockPos getInformationSource(Level level, BlockPos pos, BlockState state) {
		return findBottom(level, pos);
	}

	// Redstone

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
		@Nullable Orientation orientation, boolean isMoving) {
		if (!level.isClientSide())
			withBlockEntityDo(level, pos, RevolvingDoorBlockEntity::updateLock);
	}

	@Override
	public boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction side) {
		return getBlockEntityOptional(level, pos).map(RevolvingDoorBlockEntity::getComparatorOutput)
			.orElse(0);
	}

	// Mobs

	/**
	 * Whether a block is on the way through a door that carries people. Mobs that can open or break wooden doors, such as
	 * villagers, walk into it by themselves. To all others the door is a wall.
	 */
	public static boolean isWayThrough(BlockGetter level, BlockPos pos) {
		BlockPos middle = findMiddle(level, pos);
		if (middle == null || !(level.getBlockEntity(middle) instanceof RevolvingDoorBlockEntity door))
			return false;
		// The curved walls are on both sides of the passage.
		Axis across = door.getBlockState()
			.getValue(PASSAGE) == Axis.X ? Axis.Z : Axis.X;
		return pos.get(across) == middle.get(across) && door.isWayThrough();
	}

	// Shape

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return DoorShape.getOutline(state.getValue(PASSAGE), state.getValue(TOP), 1, 1);
	}

	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return DoorShape.getCollision(state.getValue(PASSAGE), state.getValue(TOP), 1, 1);
	}

	/** Mobs can't plan a route through something that moves, unless it carries them. */
	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}

	// Block entity

	@Override
	public Class<RevolvingDoorBlockEntity> getBlockEntityClass() {
		return RevolvingDoorBlockEntity.class;
	}

	@Override
	public BlockEntityType<? extends RevolvingDoorBlockEntity> getBlockEntityType() {
		return ModContent.REVOLVING_DOOR_BE.get();
	}
}
