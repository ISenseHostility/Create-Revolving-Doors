package dev.createrevolvingdoors.client.ponder;

import java.util.function.Function;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import net.createmod.catnip.render.SuperRenderTypeBuffer;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.EntityElement;
import net.createmod.ponder.api.element.PonderSceneElement;
import net.createmod.ponder.api.level.PonderLevel;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.createmod.ponder.foundation.element.PonderElementBase;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Helps to write scenes with a door and people in it.
 * <p>
 * Doors don't move anyone inside Ponder, so the scenes have to. This keeps track of the door's angle while the scene is
 * being written, so that everybody stays between the panels. That only works if all waiting goes through {@link #idle}.
 */
class DoorStage {

	/** How far from the middle people start and end, when they walk through. */
	private static final double WALK_DISTANCE = 3;
	/** How far from the middle the door carries people. */
	private static final double CARRY_DISTANCE = 0.85;
	/** The door lets go of people when they are this many degrees from where they came in. */
	private static final float CARRY_DEGREES = 150;
	private static final double WALK_SPEED = 0.12;
	private static final int PULSE_TICKS = 4;

	final CreateSceneBuilder scene;
	final SceneBuildingUtil util;
	/** The middle of the bottom layer. */
	final BlockPos door;
	final Vec3 doorMiddle;

	private Selection layers;
	private Selection turning;
	private Selection turningBackwards;
	private Selection comparator;

	private float angle;
	private float rpm;
	private boolean locked;
	private int stopIn;
	private int pulseTicks;

	/** Someone who walks through the door. Positions are measured from the middle of the door. */
	static class Visitor {
		private final ElementLink<EntityElement> link;
		/** -1 if they came in from the north, 1 if they came in from the south. */
		private final int side;
		private Vec3 offset;

		private Visitor(ElementLink<EntityElement> link, int side) {
			this.link = link;
			this.side = side;
			this.offset = new Vec3(0, 0, side * WALK_DISTANCE);
		}
	}

	/**
	 * Draws people before the door. Ponder itself does that last, but then they are hidden behind anything made of glass.
	 */
	private static class PeopleFirst extends PonderElementBase implements PonderSceneElement {

		private static final Camera ORIGIN = new Camera();

		/** Ponder keeps everything in a HashSet, so this decides the order. 0 comes before everything else. */
		@Override
		public int hashCode() {
			return 0;
		}

		@Override
		public void renderFirst(PonderLevel level, MultiBufferSource buffer, GuiGraphics graphics, float partialTicks) {
			level.renderEntities(graphics.pose(), (SuperRenderTypeBuffer) buffer, ORIGIN, partialTicks);
		}

		@Override
		public void renderLayer(PonderLevel level, MultiBufferSource buffer, RenderType type, GuiGraphics graphics,
			float partialTicks) {}

		@Override
		public void renderLast(PonderLevel level, MultiBufferSource buffer, GuiGraphics graphics, float partialTicks) {}
	}

	DoorStage(SceneBuilder builder, SceneBuildingUtil util, String id, String title) {
		this.scene = new CreateSceneBuilder(builder);
		this.util = util;
		this.door = util.grid()
			.at(3, 1, 3);
		this.doorMiddle = Vec3.atBottomCenterOf(door);
		this.turning = util.select()
			.position(door);
		scene.title(id, title);
		scene.addInstruction(ponder -> ponder.addElement(new PeopleFirst()));
		scene.configureBasePlate(0, 0, 7);
		scene.scaleSceneView(0.9f);
		scene.showBasePlate();
	}

	// The door

	Selection layer(int layer) {
		BlockPos middle = door.above(layer);
		return util.select()
			.fromTo(middle.offset(-1, 0, -1), middle.offset(1, 0, 1));
	}

	/** Makes the bottom layers look like a single door of this height. */
	void connectLayers(int height) {
		for (int i = 0; i < height; i++) {
			boolean bottom = i == 0;
			boolean top = i == height - 1;
			scene.world()
				.modifyBlock(door.above(i), state -> state.setValue(RevolvingDoorBlock.BOTTOM, bottom)
					.setValue(RevolvingDoorBlock.TOP, top), false);
		}
		layers = util.select()
			.fromTo(door, door.above(height - 1));
		turning = layers;
	}

	/** Also turns these blocks along with the door. */
	void connect(Selection sameWay, Selection otherWay) {
		turning = layers.add(sameWay);
		turningBackwards = otherWay;
	}

	/** Makes these blocks light up every quarter turn. */
	void connectComparator(Selection comparator) {
		this.comparator = comparator;
	}

	void setAngle(float angle) {
		this.angle = angle;
		scene.world()
			.modifyBlockEntityNBT(layers, RevolvingDoorBlockEntity.class, tag -> tag.putFloat("Angle", angle));
	}

	void setSpeed(float rpm) {
		this.rpm = rpm;
		scene.world()
			.setKineticSpeed(turning, rpm);
		if (turningBackwards != null)
			scene.world()
				.setKineticSpeed(turningBackwards, -rpm);
	}

	/** Stops the door later on, while other things go on. */
	void stopIn(int ticks) {
		stopIn = ticks;
	}

	void setLocked(boolean locked) {
		this.locked = locked;
		scene.world()
			.modifyBlockEntityNBT(layers, RevolvingDoorBlockEntity.class, tag -> tag.putBoolean("Locked", locked));
	}

	// Time

	void idle(int ticks) {
		for (int i = 0; i < ticks; i++)
			tick();
	}

	private void tick() {
		scene.idle(1);
		int quarterBefore = Mth.floor(angle / 90);
		if (!locked)
			angle += KineticBlockEntity.convertToAngular(rpm);

		if (stopIn > 0 && --stopIn == 0)
			setSpeed(0);
		if (comparator == null)
			return;
		if (pulseTicks > 0 && --pulseTicks == 0)
			scene.world()
				.toggleRedstonePower(comparator);
		if (pulseTicks == 0 && Mth.floor(angle / 90) != quarterBefore) {
			pulseTicks = PULSE_TICKS;
			scene.world()
				.toggleRedstonePower(comparator);
		}
	}

	/** Waits for the moment at which people who start walking now end up in the middle between two panels. */
	void idleUntilSomeoneCanEnter() {
		float step = KineticBlockEntity.convertToAngular(rpm);
		int walkTicks = Mth.ceil((WALK_DISTANCE - CARRY_DISTANCE) / WALK_SPEED);
		for (int i = 0; i < 200; i++) {
			float angleOnArrival = angle + step * walkTicks;
			if (Math.abs(Mth.wrapDegrees((angleOnArrival - 45) * 4) / 4) <= Math.abs(step) / 2 + 0.01f)
				return;
			tick();
		}
	}

	// People

	Visitor addVisitor(Function<Level, Entity> factory, int side) {
		Vec3 start = doorMiddle.add(0, 0, side * WALK_DISTANCE);
		float yaw = side < 0 ? 0 : 180;
		return new Visitor(scene.world()
			.createEntity(level -> {
				Entity entity = factory.apply(level);
				entity.setPos(start);
				entity.setYRot(yaw);
				entity.setYHeadRot(yaw);
				entity.setYBodyRot(yaw);
				entity.setOldPosAndRot();
				return entity;
			}), side);
	}

	void remove(Visitor visitor) {
		scene.world()
			.modifyEntity(visitor.link, Entity::discard);
	}

	/** Everybody walks up to the door and into it. */
	void walkIn(Visitor... visitors) {
		int ticks = Mth.ceil((WALK_DISTANCE - CARRY_DISTANCE) / WALK_SPEED);
		for (int i = 1; i <= ticks; i++) {
			double distance = Mth.lerp((double) i / ticks, WALK_DISTANCE, CARRY_DISTANCE);
			for (Visitor visitor : visitors)
				moveTo(visitor, new Vec3(0, 0, visitor.side * distance));
			tick();
		}
	}

	/** Everybody goes along with the door until it lets go of them. */
	void ride(Visitor... visitors) {
		ride(CARRY_DEGREES, visitors);
	}

	void ride(float degrees, Visitor... visitors) {
		float target = angle + degrees;
		while (angle < target - 0.01f) {
			float step = Math.min(KineticBlockEntity.convertToAngular(rpm), target - angle);
			for (Visitor visitor : visitors) {
				double radians = Math.atan2(visitor.offset.x, visitor.offset.z) + Math.toRadians(step);
				moveTo(visitor, new Vec3(Math.sin(radians) * CARRY_DISTANCE, 0, Math.cos(radians) * CARRY_DISTANCE));
			}
			tick();
		}
	}

	/** Everybody walks away from the door, on the other side. */
	void walkOut(Visitor... visitors) {
		int ticks = Mth.ceil((WALK_DISTANCE - CARRY_DISTANCE) / WALK_SPEED);
		for (int i = 0; i < ticks; i++) {
			for (Visitor visitor : visitors)
				moveTo(visitor, visitor.offset.add(0, 0, -visitor.side * WALK_SPEED));
			tick();
		}
	}

	/** Fast doors throw people out instead. */
	void flyOut(Visitor visitor, double speed) {
		double upwards = 0.28;
		Vec3 offset = visitor.offset;
		while (offset.y >= 0) {
			offset = offset.add(0, upwards, -visitor.side * speed);
			upwards = (upwards - 0.08) * 0.98;
			moveTo(visitor, new Vec3(offset.x, Math.max(0, offset.y), offset.z));
			tick();
		}
	}

	/** Without this, their legs would keep moving. */
	void stand(Visitor visitor) {
		moveTo(visitor, visitor.offset);
	}

	private void moveTo(Visitor visitor, Vec3 offset) {
		Vec3 motion = offset.subtract(visitor.offset);
		visitor.offset = offset;
		Vec3 pos = doorMiddle.add(offset);
		scene.world()
			.modifyEntity(visitor.link, entity -> {
				// The game works out how fast their legs go from the difference between the old and new position.
				entity.xo = entity.getX();
				entity.yo = entity.getY();
				entity.zo = entity.getZ();
				entity.setPos(pos);
				if (motion.horizontalDistance() < 0.01)
					return;
				float yaw = (float) Math.toDegrees(Math.atan2(-motion.x, motion.z));
				entity.setYRot(yaw);
				entity.setYHeadRot(yaw);
				entity.setYBodyRot(yaw);
			});
	}
}
