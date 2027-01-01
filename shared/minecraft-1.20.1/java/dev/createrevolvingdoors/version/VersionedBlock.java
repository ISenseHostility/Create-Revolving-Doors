package dev.createrevolvingdoors.version;

import org.jetbrains.annotations.Nullable;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.PathComputationType;

/** The parts of {@link dev.createrevolvingdoors.door.RevolvingDoorPartBlock} that are written differently in other versions of Minecraft. */
public abstract class VersionedBlock extends Block {

	protected VersionedBlock(Properties properties) {
		super(properties);
	}

	/** Only Forge asks this. Null means that the game decides, and to the game the door is a wall. */
	public BlockPathTypes getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob) {
		return RevolvingDoorBlock.isWayThrough(level, pos) ? BlockPathTypes.DOOR_WOOD_CLOSED : null;
	}

	/** Mobs can't plan a route through something that moves, unless it carries them. */
	@Override
	public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
		return false;
	}

	@Override
	public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		beforePlayerDestroys(level, pos, state, player);
		super.playerWillDestroy(level, pos, state, player);
	}

	protected abstract void beforePlayerDestroys(Level level, BlockPos pos, BlockState state, Player player);

	@Override
	public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
		return getPickedItem();
	}

	/** What you get if you use the pick block key on it. */
	protected abstract ItemStack getPickedItem();
}
