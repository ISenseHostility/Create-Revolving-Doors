package dev.createrevolvingdoors.door;

import java.util.ArrayList;
import java.util.List;

import com.zurrtum.create.content.kinetics.base.GeneratingKineticBlockEntity;

import dev.createrevolvingdoors.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps track of how far the door has turned.
 * <p>
 * Every layer has one of these, but only the bottom one does the work: it turns, carries people, and deals with redstone.
 * The layers above it just copy its angle.
 * <p>
 * It works in two ways. If something else drives the shaft, the door is an ordinary machine that carries people
 * through. If nothing does, people can push it, and then the door drives the shaft like a hand crank.
 */
public class RevolvingDoorBlockEntity extends GeneratingKineticBlockEntity {

	// Numbers to play with

	/** Stress each layer uses per RPM when something else drives the door. */
	public static final double STRESS_IMPACT = 1;
	/** Stress capacity per RPM that someone pushing the door adds. Times 16 RPM, that is 64 SU. */
	public static final double PUSH_STRESS_CAPACITY = 4;
	/** How fast the door turns when it is pushed. */
	public static final int PUSH_RPM = 16;
	/** How long the door keeps turning after the last push. */
	private static final int PUSH_TICKS = 6;
	/** Comparators need at least 3 ticks to reliably notice a signal. */
	private static final int PULSE_TICKS = 4;

	/** Players can only push doors that are this close, whatever their game says. */
	private static final double MAX_PUSH_DISTANCE = 3;

	private final DoorPassengers passengers = new DoorPassengers(this);
	private final DoorSounds sounds = new DoorSounds(this);

	/** In degrees, from 0 up to 360. */
	private float angle;
	private float previousAngle;
	private boolean locked;
	private int pushTicks;
	private boolean pushedForward;
	/** Like pushTicks, but for a door that something else drives. That door can't drive the shaft itself. */
	private int slipTicks;
	/** Which way someone turns the panels while the shaft is overstressed: 1, -1, or 0 if nobody does. */
	private int slipDirection;
	private int pulseTicks;
	/** How many layers the door has. Only kept up to date in the bottom one. */
	private int height = 1;

	public RevolvingDoorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	public RevolvingDoorBlockEntity(BlockPos pos, BlockState state) {
		this(ModContent.REVOLVING_DOOR_BE.get(), pos, state);
	}

	@Override
	public void initialize() {
		super.initialize();
		if (!level.isClientSide() && RevolvingDoorPartBlock.isLeftFromOldDoor(level.getBlockState(worldPosition.above())))
			level.setBlockAndUpdate(worldPosition.above(), getBlockState());
	}

	@Override
	public void tick() {
		super.tick();
		tickTimers();

		List<RevolvingDoorBlockEntity> layers = isBottomLayer() ? getLayers() : List.of();
		height = Math.max(1, layers.size());
		updateStress();
		if (layers.isEmpty())
			return;

		float step = getDegreesPerTick();
		turn(step);
		for (RevolvingDoorBlockEntity layer : layers) {
			layer.previousAngle = previousAngle;
			layer.angle = angle;
		}
		passengers.tick(step, height);
		sounds.tick(step, height);
	}

	private void tickTimers() {
		if (!level.isClientSide()) {
			if (pushTicks > 0 && --pushTicks == 0)
				updateGeneratedRotation();
			if (slipTicks > 0)
				slipTicks--;
			updateSlip();
			if (pulseTicks > 0 && --pulseTicks == 0)
				updateComparators();
		}
	}

	private void turn(float step) {
		int quarterBefore = Mth.floor(angle / 90);
		previousAngle = angle;
		angle += step;

		// Keep the angle small. Both values move together so the animation doesn't jump.
		float wrapped = Mth.positiveModulo(angle, 360);
		previousAngle += wrapped - angle;
		angle = wrapped;

		if (!level.isClientSide() && step != 0 && Mth.floor(angle / 90) != quarterBefore) {
			boolean alreadyOn = pulseTicks > 0;
			pulseTicks = PULSE_TICKS;
			if (!alreadyOn)
				updateComparators();
		}
	}

	// Layers

	private boolean isBottomLayer() {
		return getBlockState().getValue(RevolvingDoorBlock.BOTTOM);
	}

	/** The layer that is in charge of this door. */
	private RevolvingDoorBlockEntity getBottomLayer() {
		BlockPos bottom = RevolvingDoorBlock.findBottom(level, worldPosition);
		return level.getBlockEntity(bottom) instanceof RevolvingDoorBlockEntity door ? door : this;
	}

	/** All layers from this one up, starting with this one itself. */
	private List<RevolvingDoorBlockEntity> getLayers() {
		List<RevolvingDoorBlockEntity> layers = new ArrayList<>();
		BlockPos top = RevolvingDoorBlock.findTop(level, worldPosition);
		for (BlockPos pos = worldPosition; pos.getY() <= top.getY(); pos = pos.above())
			if (level.getBlockEntity(pos) instanceof RevolvingDoorBlockEntity layer)
				layers.add(layer);
		return layers;
	}

	// State the rest of the mod asks for

	/**
	 * How far the panels turn each tick. The shaft underneath can be turning while this is 0, if the door is locked. It
	 * can also be the other way around, if the shaft is overstressed and someone pushes the panels.
	 */
	public float getDegreesPerTick() {
		if (locked)
			return 0;
		return convertToAngular(slipDirection != 0 ? slipDirection * PUSH_RPM : getSpeed());
	}

	public float getAngle() {
		return angle;
	}

	public float getAngle(float partialTicks) {
		return Mth.lerp(partialTicks, previousAngle, angle);
	}

	public boolean isLocked() {
		return locked;
	}

	/** True while the door is turning only because someone pushes it. */
	public boolean isPushed() {
		return slipDirection != 0 || drivesShaft();
	}

	private boolean drivesShaft() {
		return getTheoreticalSpeed() != 0 && !hasSource();
	}

	public int getComparatorOutput() {
		return getBottomLayer().pulseTicks > 0 ? 15 : 0;
	}

	// Pushing

	/** Handles the message that {@link DoorPassengers} sends to the server. Clients can send anything, so check it. */
	public static void pushFrom(Player player, BlockPos pos, boolean forward) {
		// Only look sideways: doors can be any height, and players can fly.
		double distance = player.position()
			.subtract(Vec3.atBottomCenterOf(pos))
			.horizontalDistance();
		if (player.isSpectator() || distance > MAX_PUSH_DISTANCE || !player.level()
			.isLoaded(pos))
			return;
		if (player.level()
			.getBlockEntity(pos) instanceof RevolvingDoorBlockEntity door)
			door.push(forward);
	}

	/** Call this every few ticks for as long as someone pushes. Does nothing if the door is locked or already turning. */
	public void push(boolean forward) {
		if (level.isClientSide() || locked)
			return;
		if (hasSource()) {
			if (isOverStressed()) {
				slipTicks = PUSH_TICKS;
				pushedForward = forward;
			}
			return;
		}
		boolean changed = pushTicks == 0 || pushedForward != forward;
		pushTicks = PUSH_TICKS;
		pushedForward = forward;
		if (changed)
			updateGeneratedRotation();
	}

	/**
	 * An overstressed shaft stands still. The panels still give way to whoever pushes them, without turning the shaft, or
	 * people would be stuck in the door until someone else fixes it.
	 */
	private void updateSlip() {
		boolean slipping = isOverStressed() && !locked && (hasSource() ? slipTicks : pushTicks) > 0;
		int direction = slipping ? pushedForward ? 1 : -1 : 0;
		if (direction == slipDirection)
			return;
		slipDirection = direction;
		sendData();
	}

	@Override
	public float getGeneratedSpeed() {
		// Players' games don't know about the push itself, but they can tell from the result. Goggles need this.
		if (level != null && level.isClientSide())
			return drivesShaft() ? getTheoreticalSpeed() : 0;
		if (pushTicks == 0)
			return 0;
		return pushedForward ? PUSH_RPM : -PUSH_RPM;
	}

	@Override
	public float calculateAddedStressCapacity() {
		if (isSource())
			return super.calculateAddedStressCapacity();
		lastCapacityProvided = 0;
		return 0;
	}

	/**
	 * The bottom layer counts for the whole door. People push the door itself for free, no matter how tall it is, so then
	 * all of the capacity goes to the shaft.
	 */
	@Override
	public float calculateStressApplied() {
		lastStressApplied = isBottomLayer() && !isSource() ? super.calculateStressApplied() * height : 0;
		return lastStressApplied;
	}

	/** Lets the network know when the door got taller or shorter. */
	private void updateStress() {
		if (level.isClientSide() || !hasNetwork())
			return;
		float before = lastStressApplied;
		float now = calculateStressApplied();
		if (before != now)
			getOrCreateNetwork().updateStressFor(this, now);
	}

	// Redstone

	/** Locks or unlocks the whole door, depending on whether any of its blocks gets a redstone signal. */
	public void updateLock() {
		RevolvingDoorBlockEntity bottom = getBottomLayer();
		if (bottom != this) {
			bottom.updateLock();
			return;
		}

		boolean[] powered = { false };
		DoorShape.forEachBlock(worldPosition, getLayers().size(), pos -> powered[0] |= level.hasNeighborSignal(pos));
		if (powered[0] == locked)
			return;

		locked = powered[0];
		if (locked && pushTicks > 0) {
			pushTicks = 0;
			updateGeneratedRotation();
		}
		setChanged();
		sendData();
	}

	private void updateComparators() {
		DoorShape.forEachBlock(worldPosition, height,
			pos -> level.updateNeighbourForOutputSignal(pos, level.getBlockState(pos)
				.getBlock()));
	}

	// Saving and rendering

	@Override
	protected void write(ValueOutput output, boolean clientPacket) {
		output.putFloat("Angle", angle);
		output.putBoolean("Locked", locked);
		if (clientPacket)
			output.putInt("Slip", slipDirection);
		super.write(output, clientPacket);
	}

	@Override
	protected void read(ValueInput input, boolean clientPacket) {
		angle = previousAngle = input.getFloatOr("Angle", 0);
		locked = input.getBooleanOr("Locked", false);
		slipDirection = input.getIntOr("Slip", 0);
		super.read(input, clientPacket);
	}

	@Override
	protected AABB createRenderBoundingBox() {
		return new AABB(worldPosition).inflate(1, 0, 1);
	}
}
