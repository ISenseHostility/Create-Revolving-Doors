package dev.createrevolvingdoors.version;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.kinetics.base.KineticBlock;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.pathfinder.PathType;

/** The parts of {@link dev.createrevolvingdoors.door.RevolvingDoorBlock} that are written differently in other versions of Minecraft. */
public abstract class VersionedKineticBlock extends KineticBlock {

	protected VersionedKineticBlock(Properties properties) {
		super(properties);
	}

	/** Null means that the game decides, and to the game the door is a wall. */
	@Override
	public PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob) {
		return RevolvingDoorBlock.isWayThrough(level, pos) ? PathType.DOOR_WOOD_CLOSED : null;
	}

	/** Mobs can't plan a route through something that moves, unless it carries them. */
	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}
}
