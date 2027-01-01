package dev.createrevolvingdoors.version;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.kinetics.base.KineticBlock;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.PathComputationType;

/** The parts of {@link dev.createrevolvingdoors.door.RevolvingDoorBlock} that are written differently in other versions of Minecraft. */
public abstract class VersionedKineticBlock extends KineticBlock {

	protected VersionedKineticBlock(Properties properties) {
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
}
