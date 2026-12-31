package dev.createrevolvingdoors.door;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import dev.createrevolvingdoors.network.DoorNetwork;
import dev.createrevolvingdoors.version.VersionDifferences;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Moves everyone who is inside the door.
 * <p>
 * Minecraft can't collide with a panel that turns, so this does it with angles instead. The four panels split the door
 * into four compartments. Whoever walks in is assigned the compartment they are in, and is kept inside it until they
 * leave the door.
 * <p>
 * Angles are in degrees, around the middle of the door. An angle of 0 points to +Z and 90 to +X, which makes them grow
 * in the same direction as a shaft with a positive speed turns.
 * <p>
 * Each player's own game decides where that player is, so this runs in two places: the server moves mobs and items, and
 * each client moves only its own player. Someone who steers a horse or a boat is moved along with it, so then the door
 * moves that instead.
 */
class DoorPassengers {

	/** How far from the middle the panels reach. */
	private static final double PANEL_LENGTH = 1.4;
	/** People who are thrown out are followed until here, so that they are clear of the door. */
	private static final double CLEAR_DISTANCE = 1.8;
	/** How far from the middle a powered door carries people. Fits between the pole and the wall. */
	private static final double CARRY_DISTANCE = 0.85;
	/** How far a powered door may pull someone towards that distance each tick. */
	private static final double CARRY_PULL = 0.15;
	/** Never carry faster than this, or fast doors would skip past the exit. */
	private static final float MAX_CARRY_STEP = 30;
	/** Half the width of the exit, as seen from the middle. */
	private static final double EXIT_ANGLE = 30;

	private static final double HALF_PANEL_THICKNESS = 0.04;
	private static final double POLE_RADIUS = 0.2;
	/** The curved walls are really made of steps. Staying inside this circle keeps people from snagging on them. */
	private static final double WALL_RADIUS = 1.2;
	/** Half the width of the openings between the walls. */
	private static final double HALF_OPENING = 1.06;
	/** How far the panels may shove someone aside each tick, on top of undoing their own movement. */
	private static final double MAX_SHOVE = 0.2;
	private static final double MIN_EXIT_SPEED = 0.2;
	private static final double MAX_EXIT_SPEED = 2;
	private static final int PUSH_PACKET_INTERVAL = 3;

	private final RevolvingDoorBlockEntity door;
	private final Map<Entity, Passenger> passengers = new HashMap<>();

	private static class Passenger {
		/** Which quarter between the panels they are in, from 0 to 3. */
		int compartment;
		/** 1 or -1: which side of the door they came in from. */
		double entrySide;
		/** Set once a powered door lets them go. The panels ignore them from then on. */
		Vec3 exitMotion;
		/** Where they were after the last tick, to see where they walked since. */
		Vec3 lastPosition;
		int pushPacketCooldown;
		/** Where a fast door is trying to take someone who is too wide for it, or NaN if that isn't happening. */
		double dragAngle = Double.NaN;
	}

	DoorPassengers(RevolvingDoorBlockEntity door) {
		this.door = door;
	}

	/**
	 * @param step   how many degrees the door just turned
	 * @param height how many blocks tall the door is
	 */
	void tick(float step, int height) {
		Level level = door.getLevel();
		BlockPos pos = door.getBlockPos();
		Vec3 middle = Vec3.atBottomCenterOf(pos);
		// Anyone whose feet are higher than this is standing on the roof.
		double maxY = pos.getY() + height - 0.5;
		AABB area = AABB.ofSize(middle, CLEAR_DISTANCE * 2, 0, CLEAR_DISTANCE * 2)
			.setMaxY(maxY);

		Set<Entity> present = new HashSet<>();
		for (Entity entity : level.getEntities((Entity) null, area, this::isAffected)) {
			Vec3 offset = entity.position()
				.subtract(middle);
			double distance = offset.horizontalDistance();
			Passenger passenger = passengers.get(entity);
			if (passenger != null && passenger.exitMotion != null && wasPutBack(passenger, offset, distance)) {
				passenger.exitMotion = null;
				passenger.compartment = compartmentAt(angleOf(offset));
			}
			boolean leaving = passenger != null && passenger.exitMotion != null;
			if (distance > (leaving ? CLEAR_DISTANCE : PANEL_LENGTH) || entity.getY() > maxY)
				continue;

			present.add(entity);
			if (passenger == null)
				passengers.put(entity, passenger = enter(entity, middle));
			if (leaving)
				applyExitMotion(entity, passenger.exitMotion);
			else
				move(entity, passenger, middle, step);
			passenger.lastPosition = entity.position();
		}

		passengers.forEach((entity, passenger) -> {
			if (passenger.exitMotion != null && !present.contains(entity))
				launch(entity, passenger.exitMotion);
		});
		passengers.keySet()
			.retainAll(present);
	}

	private boolean isAffected(Entity entity) {
		Player player = steeringPlayer(entity);
		if (entity.level().isClientSide() ? player == null || !player.isLocalPlayer() : player != null)
			return false;
		return entity.isAlive() && !entity.isSpectator() && !entity.noPhysics && !entity.isPassenger()
			&& !VersionDifferences.ignoresPushing(entity);
	}

	/** The player whose game decides where this is: the player itself, or whoever rides it. Null if the server decides. */
	private static Player steeringPlayer(Entity entity) {
		if (entity instanceof Player player)
			return player;
		return entity.getControllingPassenger() instanceof Player rider ? rider : null;
	}

	private Passenger enter(Entity entity, Vec3 middle) {
		Vec3 offset = entity.position()
			.subtract(middle);
		Passenger passenger = new Passenger();
		passenger.compartment = compartmentAt(angleOf(offset));
		passenger.entrySide = alongPassage(offset) < 0 ? -1 : 1;
		passenger.lastPosition = entity.position();
		return passenger;
	}

	private void move(Entity entity, Passenger passenger, Vec3 middle, float step) {
		Vec3 offset = entity.position()
			.subtract(middle);
		double distance = offset.horizontalDistance();
		double angle = angleOf(offset);
		boolean carrying = step != 0 && !door.isPushed();
		float carryStep = Mth.clamp(step, -MAX_CARRY_STEP, MAX_CARRY_STEP);

		if (carrying) {
			if (isAtFarSide(passenger, offset) && isAtExit(offset)) {
				startLeaving(entity, passenger, step);
				return;
			}
			angle += carryStep;
			distance += Mth.clamp(CARRY_DISTANCE - distance, -CARRY_PULL, CARRY_PULL);
		}
		distance = keepOffPoleAndWalls(entity, offset, distance);

		if (Math.abs(step) > MAX_CARRY_STEP) {
			// The panels go around faster than the passenger, so there is no compartment to stay in.
			passenger.compartment = compartmentAt(angle);
			if (carrying && isTooWide(entity))
				angle = passenger.dragAngle = Double.isNaN(passenger.dragAngle) ? angle : passenger.dragAngle + carryStep;
		} else {
			passenger.dragAngle = Double.NaN;
			// Where they are in their compartment: -45 is at one panel, 45 at the other, and 0 halfway.
			double compartmentMiddle = door.getAngle() + passenger.compartment * 90 + 45;
			double inCompartment = Mth.wrapDegrees(angle - compartmentMiddle);
			double limit = 45 - angularSize(entity, distance);
			double kept = Mth.clamp(inCompartment, -limit, limit);

			if (!carrying)
				pushPanel(entity, passenger, offset, inCompartment, limit);

			angle = compartmentMiddle + kept;
		}

		double radians = Math.toRadians(angle);
		Vec3 motion = new Vec3(Math.sin(radians) * distance - offset.x, 0, Math.cos(radians) * distance - offset.z);
		// Without a limit, people would jump aside when they walk into the edge of a panel. Their own movement has to be
		// undone completely though, or they could run through the panels if they are fast enough.
		double walked = entity.position()
			.distanceTo(passenger.lastPosition);
		double maxMotion = MAX_SHOVE + walked + Math.toRadians(Math.min(Math.abs(step), MAX_CARRY_STEP)) * distance;
		if (motion.length() > maxMotion)
			motion = motion.scale(maxMotion / motion.length());
		moveBy(entity, motion);
	}

	/** Tells the server that the player is walking into a panel, so that it can turn the door. */
	private void pushPanel(Entity entity, Passenger passenger, Vec3 offset, double inCompartment, double limit) {
		if (passenger.pushPacketCooldown > 0)
			passenger.pushPacketCooldown--;
		if (!entity.level().isClientSide() || door.isLocked())
			return;
		// Someone too wide always touches the panels on both sides.
		boolean tooWide = isTooWide(entity);
		if (!tooWide && Math.abs(inCompartment) < limit || passenger.pushPacketCooldown > 0)
			return;

		// Touching a panel is not enough: it might have hit them from behind. They have to walk towards it.
		Vec3 walked = entity instanceof Player ? entity.position()
			.subtract(passenger.lastPosition) : steering(entity);
		double walkedAroundMiddle = walked.x * offset.z - walked.z * offset.x;
		boolean forward = walkedAroundMiddle > 0;
		if (Math.abs(walkedAroundMiddle) < 0.01 || !tooWide && forward != inCompartment > 0)
			return;
		passenger.pushPacketCooldown = PUSH_PACKET_INTERVAL;
		DoorNetwork.sendPush(door.getBlockPos(), forward);
	}

	/**
	 * Where a rider wants to go. Horses and boats snag on the curved walls, so they may not get anywhere until the door
	 * turns.
	 */
	private static Vec3 steering(Entity vehicle) {
		Player rider = steeringPlayer(vehicle);
		return rider == null ? Vec3.ZERO : Vec3.directionFromRotation(0, vehicle.getYRot())
			.scale(Math.signum(rider.zza));
	}

	// Leaving a powered door

	private boolean isAtExit(Vec3 offset) {
		return acrossPassage(offset) <= Math.abs(alongPassage(offset)) * Math.tan(Math.toRadians(EXIT_ANGLE));
	}

	private boolean isAtFarSide(Passenger passenger, Vec3 offset) {
		return passenger.entrySide * alongPassage(offset) < 0;
	}

	/**
	 * The server puts players back when it doesn't agree with how they moved, for example when the connection is bad. If
	 * that happens to someone who is leaving, the way out may no longer be right in front of them. They would be pressed
	 * against the wall forever if the door didn't carry them again.
	 */
	private boolean wasPutBack(Passenger passenger, Vec3 offset, double distance) {
		boolean inFrontOfExit = isAtFarSide(passenger, offset) && acrossPassage(offset) < Math.abs(alongPassage(offset));
		return distance <= PANEL_LENGTH && !inFrontOfExit;
	}

	private void startLeaving(Entity entity, Passenger passenger, float step) {
		double speed = Mth.clamp(Math.toRadians(Math.abs(step)) * CARRY_DISTANCE * 1.2, MIN_EXIT_SPEED, MAX_EXIT_SPEED);
		double direction = -passenger.entrySide * speed;
		passenger.exitMotion = passage() == Axis.X ? new Vec3(direction, 0, 0) : new Vec3(0, 0, direction);
		applyExitMotion(entity, passenger.exitMotion);
	}

	/** Fast doors also throw people up, once they are out from under the roof. That makes them fly a lot further. */
	private static void launch(Entity entity, Vec3 exitMotion) {
		double speed = exitMotion.horizontalDistance();
		if (!entity.isAlive() || speed <= MIN_EXIT_SPEED * 1.5)
			return;
		entity.setDeltaMovement(exitMotion.x, 0.2 + speed * 0.15, exitMotion.z);
		VersionDifferences.sendMotion(entity);
	}

	private static void applyExitMotion(Entity entity, Vec3 exitMotion) {
		entity.setDeltaMovement(exitMotion.x, entity.getDeltaMovement().y, exitMotion.z);
		VersionDifferences.sendMotion(entity);
	}

	// Geometry

	private Axis passage() {
		return door.getBlockState()
			.getValue(RevolvingDoorBlock.PASSAGE);
	}

	private double alongPassage(Vec3 offset) {
		return offset.get(passage());
	}

	private double acrossPassage(Vec3 offset) {
		return Math.abs(passage() == Axis.X ? offset.z : offset.x);
	}

	private double keepOffPoleAndWalls(Entity entity, Vec3 offset, double distance) {
		double halfWidth = entity.getBbWidth() / 2;
		if (acrossPassage(offset) + halfWidth > HALF_OPENING)
			distance = Math.min(distance, WALL_RADIUS - halfWidth);
		return Math.max(distance, POLE_RADIUS + halfWidth);
	}

	/**
	 * Camels and ravagers don't fit between the pole and the walls. They bump into a wall all the time, so turning them
	 * from where they are gets them nowhere. The panels of a slow door drag them past it. In a door that is too fast for
	 * that, the place they are taken to has to move on without them.
	 */
	private static boolean isTooWide(Entity entity) {
		return entity.getBbWidth() > WALL_RADIUS - POLE_RADIUS;
	}

	private static double angleOf(Vec3 offset) {
		return Math.toDegrees(Math.atan2(offset.x, offset.z));
	}

	private int compartmentAt(double angle) {
		return Mth.floor(Mth.positiveModulo(angle - door.getAngle(), 360) / 90) % 4;
	}

	/** The angle between someone's middle and their side, as seen from the middle of the door. */
	private static double angularSize(Entity entity, double distance) {
		double halfWidth = entity.getBbWidth() / 2 + HALF_PANEL_THICKNESS;
		if (distance <= halfWidth)
			return 44;
		return Math.min(44, Math.toDegrees(Math.asin(halfWidth / distance)));
	}

	private static void moveBy(Entity entity, Vec3 motion) {
		if (motion.lengthSqr() < 1.0E-8)
			return;
		// Moving sideways would make the game think they are in the air.
		boolean onGround = entity.onGround();
		entity.move(MoverType.SELF, motion);
		entity.setOnGround(onGround);
	}
}
