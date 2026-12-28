package dev.createrevolvingdoors.version;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;

/** Small things that have another name in other versions of Minecraft. */
public final class VersionDifferences {

	/** For blocks that pistons can't move. */
	public static final PushReaction IMMOVABLE = PushReaction.IMMOVEABLE;

	private VersionDifferences() {}

	public static boolean ignoresPushing(Entity entity) {
		return entity.getPistonPushReaction() == PushReaction.IGNORE_ENTITY;
	}

	/** Makes the server tell everybody that something moves differently than they might think. */
	public static void sendMotion(Entity entity) {
		entity.syncVelocity = true;
	}

	public static Entity createVillager(Level level) {
		return EntityTypes.VILLAGER.create(level, EntitySpawnReason.LOAD);
	}
}
