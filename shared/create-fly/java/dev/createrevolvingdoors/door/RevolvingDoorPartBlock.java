package dev.createrevolvingdoors.door;

import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.zurrtum.create.api.equipment.goggles.IProxyHoveringInformation;
import com.zurrtum.create.content.equipment.wrench.IWrenchable;

import dev.createrevolvingdoors.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One of the 8 invisible blocks around the middle of a layer. It passes everything on to that middle. */
public class RevolvingDoorPartBlock extends Block implements IWrenchable, IProxyHoveringInformation {

	/** Position inside the layer, where 1 is the middle. */
	public static final IntegerProperty X = IntegerProperty.create("x", 0, 2);
	public static final IntegerProperty Z = IntegerProperty.create("z", 0, 2);
	public static final BooleanProperty TOP = RevolvingDoorBlock.TOP;
	public static final EnumProperty<Axis> PASSAGE = RevolvingDoorBlock.PASSAGE;

	public RevolvingDoorPartBlock(Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(X, 0)
			.setValue(Z, 0)
			.setValue(TOP, true)
			.setValue(PASSAGE, Axis.Z));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder.add(X, Z, TOP, PASSAGE));
	}

	/** @param offset where the block is, as seen from the middle of its layer */
	public static BlockState stateFor(BlockGetter level, BlockPos pos, BlockPos offset, Axis passage) {
		BlockState state = ModContent.REVOLVING_DOOR_PART.get()
			.defaultBlockState()
			.setValue(X, offset.getX() + 1)
			.setValue(Z, offset.getZ() + 1)
			.setValue(PASSAGE, passage);
		return state.setValue(TOP, !continuesAbove(level, pos, state));
	}

	/** Whether the block above is the same bit of the next layer of the same door. */
	private static boolean continuesAbove(BlockGetter level, BlockPos pos, BlockState state) {
		BlockState above = level.getBlockState(pos.above());
		return above.is(state.getBlock()) && above.getValue(X)
			.equals(state.getValue(X)) && above.getValue(Z)
				.equals(state.getValue(Z))
			&& above.getValue(PASSAGE) == state.getValue(PASSAGE);
	}

	/** Where this block's middle should be. Check {@link #hasMiddle} if it might be gone. */
	public static BlockPos getMiddle(BlockPos pos, BlockState state) {
		return pos.offset(1 - state.getValue(X), 0, 1 - state.getValue(Z));
	}

	public static boolean hasMiddle(BlockGetter level, BlockPos pos, BlockState state) {
		BlockPos middle = getMiddle(pos, state);
		return !middle.equals(pos) && level.getBlockState(middle)
			.is(ModContent.REVOLVING_DOOR.get());
	}

	/**
	 * Version 0.1.0 had doors that were always 2 blocks tall, with one of these blocks above the middle. There is never
	 * one in the middle anymore, so that is how to recognise an old door.
	 */
	static boolean isLeftFromOldDoor(BlockState state) {
		return state.getBlock() instanceof RevolvingDoorPartBlock && state.getValue(X) == 1 && state.getValue(Z) == 1;
	}

	/** For schematics and structures that are placed another way around. */
	@Override
	public BlockState rotate(BlockState state, Rotation rotation) {
		BlockPos offset = new BlockPos(state.getValue(X) - 1, 0, state.getValue(Z) - 1).rotate(rotation);
		return state.setValue(X, offset.getX() + 1)
			.setValue(Z, offset.getZ() + 1)
			.setValue(PASSAGE, RevolvingDoorBlock.rotate(state.getValue(PASSAGE), rotation));
	}

	@Override
	public BlockState mirror(BlockState state, Mirror mirror) {
		return switch (mirror) {
		case FRONT_BACK -> state.setValue(X, 2 - state.getValue(X));
		case LEFT_RIGHT -> state.setValue(Z, 2 - state.getValue(Z));
		case NONE -> state;
		};
	}

	private static void withDoor(Level level, BlockPos pos, BlockState state, Consumer<RevolvingDoorBlockEntity> action) {
		if (level.getBlockEntity(getMiddle(pos, state)) instanceof RevolvingDoorBlockEntity door)
			action.accept(door);
	}

	// Breaking any block takes down its whole layer

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean isMoving) {
		if (hasMiddle(level, pos, state))
			level.destroyBlock(getMiddle(pos, state), true);
	}

	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (!level.isClientSide() && player.isCreative() && hasMiddle(level, pos, state))
			level.destroyBlock(getMiddle(pos, state), false);
		return super.playerWillDestroy(level, pos, state, player);
	}

	/** Cleans up after anything that removes the middle without telling the game, such as an editing tool. */
	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
		Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		if (!hasMiddle(level, pos, state))
			ticks.scheduleTick(pos, this, 1);
		return state.setValue(TOP, !continuesAbove(level, pos, state));
	}

	@Override
	public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (!hasMiddle(level, pos, state))
			level.removeBlock(pos, false);
	}

	// Wrench and goggles

	@Override
	public InteractionResult onWrenched(BlockState state, UseOnContext context) {
		return InteractionResult.PASS;
	}

	@Override
	public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		if (!hasMiddle(level, pos, state))
			return InteractionResult.PASS;
		BlockPos middle = getMiddle(pos, state);
		BlockHitResult hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), middle, false);
		return IWrenchable.super.onSneakWrenched(level.getBlockState(middle),
			new UseOnContext(level, context.getPlayer(), context.getHand(), context.getItemInHand(), hit));
	}

	@Override
	public BlockPos getInformationSource(Level level, BlockPos pos, BlockState state) {
		return hasMiddle(level, pos, state) ? RevolvingDoorBlock.findBottom(level, getMiddle(pos, state)) : pos;
	}

	@Override
	protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
		return new ItemStack(ModContent.REVOLVING_DOOR_ITEM.get());
	}

	// Redstone

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
		@Nullable Orientation orientation, boolean isMoving) {
		if (!level.isClientSide())
			withDoor(level, pos, state, RevolvingDoorBlockEntity::updateLock);
	}

	@Override
	public boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction side) {
		return level.getBlockEntity(getMiddle(pos, state)) instanceof RevolvingDoorBlockEntity door
			? door.getComparatorOutput()
			: 0;
	}

	// Shape

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return DoorShape.getOutline(state.getValue(PASSAGE), state.getValue(TOP), state.getValue(X), state.getValue(Z));
	}

	@Override
	public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return DoorShape.getCollision(state.getValue(PASSAGE), state.getValue(TOP), state.getValue(X), state.getValue(Z),
			context);
	}

	@Override
	public RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
	}

	/** Mobs can't plan a route through something that moves, so they treat the door as a wall. */
	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}
}
