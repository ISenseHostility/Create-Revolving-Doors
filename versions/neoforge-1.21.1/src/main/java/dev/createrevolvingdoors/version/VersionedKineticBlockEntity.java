package dev.createrevolvingdoors.version;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Saving and loading, which is written differently in other versions of Minecraft. */
public abstract class VersionedKineticBlockEntity extends GeneratingKineticBlockEntity {

	protected VersionedKineticBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	@Override
	protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		writeDoor(tag, clientPacket);
		super.write(tag, registries, clientPacket);
	}

	@Override
	protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		readDoor(tag);
		super.read(tag, registries, clientPacket);
	}

	protected abstract void writeDoor(CompoundTag tag, boolean clientPacket);

	protected abstract void readDoor(CompoundTag tag);
}
