package dev.createrevolvingdoors.door;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * What you hear when you stand near a door: its panels brush along the curved walls, and it clicks when it locks.
 * <p>
 * Each player's own game knows how the door turns, so it plays these by itself. The server has nothing to do with them.
 * That is also why they aren't registered: a server and a player with different versions of the mod still fit together.
 */
class DoorSounds {

	private static final SoundEvent TURN = SoundEvent.createVariableRangeEvent(CreateRevolvingDoors.id("door_turn"));
	private static final SoundEvent LOCK = SoundEvent.createVariableRangeEvent(CreateRevolvingDoors.id("door_lock"));
	private static final SoundEvent UNLOCK = SoundEvent.createVariableRangeEvent(CreateRevolvingDoors.id("door_unlock"));

	/** Nothing can be heard from further away than this. */
	private static final double HEARING_DISTANCE = 16;
	/** Fast doors would otherwise make a sound every tick. */
	private static final int MIN_TICKS_BETWEEN_TURNS = 4;
	private static final float TOP_STEP = 76.8f;

	private final RevolvingDoorBlockEntity door;

	/** False until the first tick, because a door that was already locked when it came into view doesn't click. */
	private boolean started;
	private boolean wasLocked;
	private int quarter;
	private int cooldown;

	DoorSounds(RevolvingDoorBlockEntity door) {
		this.door = door;
	}

	/**
	 * @param step   how many degrees the door just turned
	 * @param height how many blocks tall the door is
	 */
	void tick(float step, int height) {
		if (!door.getLevel()
			.isClientSide())
			return;

		boolean locked = door.isLocked();
		if (started && locked != wasLocked)
			play(locked ? LOCK : UNLOCK, height, 0.5f, 0.8f);
		wasLocked = locked;

		// The panels reach the walls when they are halfway between straight ahead and sideways.
		int quarterNow = Mth.floor((door.getAngle() + 45) / 90) % 4;
		boolean reachedWall = quarterNow != quarter;
		quarter = quarterNow;
		if (cooldown > 0)
			cooldown--;
		if (started && reachedWall && step != 0 && cooldown == 0) {
			cooldown = MIN_TICKS_BETWEEN_TURNS;
			play(TURN, height, 1, 0.8f + 0.6f * Math.min(1, Math.abs(step) / TOP_STEP));
		}
		started = true;
	}

	private void play(SoundEvent sound, int height, float volume, float pitch) {
		Level level = door.getLevel();
		BlockPos pos = door.getBlockPos();
		double x = pos.getX() + 0.5;
		double z = pos.getZ() + 0.5;
		for (Player player : level.players()) {
			if (!player.isLocalPlayer())
				continue;
			// Tall doors sound the same on every floor.
			double y = Mth.clamp(player.getEyeY(), pos.getY(), pos.getY() + height);
			if (player.distanceToSqr(x, y, z) < HEARING_DISTANCE * HEARING_DISTANCE)
				level.playLocalSound(x, y, z, sound, SoundSource.BLOCKS, volume, pitch, false);
		}
	}
}
