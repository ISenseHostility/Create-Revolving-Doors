package dev.createrevolvingdoors.version;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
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
		readDoor(tag, clientPacket);
		super.read(tag, registries, clientPacket);
	}

	/** The game remembers how mobs see a block. Call this if that changes while the block itself doesn't. */
	protected void forgetPathType(BlockPos pos) {
		if (level instanceof ServerLevel serverLevel)
			serverLevel.getPathTypeCache()
				.invalidate(pos);
	}

	protected abstract void writeDoor(CompoundTag tag, boolean clientPacket);

	protected abstract void readDoor(CompoundTag tag, boolean clientPacket);
}
