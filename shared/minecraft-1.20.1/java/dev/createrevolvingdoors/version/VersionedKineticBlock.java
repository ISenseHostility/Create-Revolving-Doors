package dev.createrevolvingdoors.version;

import com.simibubi.create.content.kinetics.base.KineticBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;

/** The parts of {@link dev.createrevolvingdoors.door.RevolvingDoorBlock} that are written differently in other versions of Minecraft. */
public abstract class VersionedKineticBlock extends KineticBlock {

	protected VersionedKineticBlock(Properties properties) {
		super(properties);
	}

	/** Mobs can't plan a route through something that moves, so they treat the door as a wall. */
	@Override
	public boolean isPathfindable(BlockState state, BlockGetter level, BlockPos pos, PathComputationType type) {
		return false;
	}
}
