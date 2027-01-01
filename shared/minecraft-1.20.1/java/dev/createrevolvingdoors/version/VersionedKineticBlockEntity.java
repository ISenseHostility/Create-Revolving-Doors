package dev.createrevolvingdoors.version;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Saving and loading, which is written differently in other versions of Minecraft. */
public abstract class VersionedKineticBlockEntity extends GeneratingKineticBlockEntity {

	protected VersionedKineticBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	@Override
	protected void write(CompoundTag tag, boolean clientPacket) {
		writeDoor(tag, clientPacket);
		super.write(tag, clientPacket);
	}

	@Override
	protected void read(CompoundTag tag, boolean clientPacket) {
		readDoor(tag, clientPacket);
		super.read(tag, clientPacket);
	}

	/** Newer versions of the game remember how mobs see a block. This one looks every time. */
	protected void forgetPathType(BlockPos pos) {}

	protected abstract void writeDoor(CompoundTag tag, boolean clientPacket);

	protected abstract void readDoor(CompoundTag tag, boolean clientPacket);
}
