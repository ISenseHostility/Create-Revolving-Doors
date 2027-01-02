package dev.createrevolvingdoors.clienttest;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.createrevolvingdoors.ModContent;
import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Plays with the doors in the real game, like a player would: with the keys, and with commands to build things. It runs
 * next to the game in a thread of its own, takes pictures, and prints "ok" or "FAILED" for each check.
 */
public final class ClientTest {

	/** The height of the first block above the ground of a flat world. */
	private static final int Y = -60;
	/** A player has to be through a door within 5 seconds. Counted in ticks, so a slow computer doesn't matter. */
	private static final int MAX_WALK_TICKS = 100;
	private static final int[] SPEEDS = { 8, 32, 48, 64, 96, 128, 256 };
	private static final int MOMENTS = 4;
	/** Mounts have to turn around first, and boats are slow to get going. */
	private static final int MAX_RIDE_TICKS = 200;

	private static final Minecraft MC = Minecraft.getInstance();
	private static final String MODE = System.getenv()
		.getOrDefault("DOORS_MODE", "all");
	/** The log that has the server's complaints about how players move. */
	private static final Path SERVER_LOG = Path.of(System.getenv()
		.getOrDefault("DOORS_SERVER_LOG", "logs/latest.log"));

	private static int failed;

	private ClientTest() {}

	public static void start() {
		Thread thread = new Thread(ClientTest::run, "client-test");
		thread.setDaemon(true);
		thread.start();
	}

	private static void run() {
		try {
			// Mods start before the game has made its own things. This waits until it is running.
			MC.submit(() -> true)
				.get(300, TimeUnit.SECONDS);
			boolean onServer = MODE.equals("server");
			if (!onServer) {
				waitFor("the title screen", 300, () -> !Game.isLoading(MC) && Game.screen(MC) instanceof TitleScreen);
				pause(20);
				onClient(() -> Game.createWorld(MC, "doors-" + System.currentTimeMillis()));
			}
			waitFor("the world", 300, () -> MC.player != null && MC.level != null && !Game.isLoading(MC) && Game.screen(MC) == null);
			prepare();
			switch (MODE) {
			case "speed" -> measureSpeed();
			case "server" -> {
				walks();
				riding();
			}
			case "walks" -> walks();
			case "riding" -> riding();
			case "locked" -> lockedRiding();
			case "overstress" -> overstress();
			case "building" -> building();
			case "leaving" -> leaving();
			case "stutter" -> stutter();
			case "sounds" -> sounds();
			case "liquids" -> liquids();
			case "looks" -> looks();
			case "languages" -> languages();
			default -> {
				walks();
				riding();
				overstress();
				building();
				leaving();
				stutter();
				sounds();
				liquids();
				looks();
				languages();
			}
			}
		} catch (Throwable e) {
			e.printStackTrace();
			check("the test finished", false, e.toString());
			try {
				picture("stopped-here");
			} catch (Throwable ignored) {
				// There may be no game left to take a picture of.
			}
		}
		say("DONE " + failed);
		MC.execute(MC::stop);
	}

	private static void prepare() {
		// On a real server it takes a moment until this player is allowed to use commands.
		waitFor("commands", 60, () -> command("data get entity @s Pos").contains("entity data"));
		command("time set noon");
		command("weather clear");
		check("the world is the flat one this test needs", onClient(() -> !block(new BlockPos(0, Y - 1, 0)).isAir()
			&& block(new BlockPos(0, Y, 0)).isAir()), "");
	}

	// Walking

	private static void walks() throws IOException {
		BlockPos door = new BlockPos(0, Y, 0);
		goTo(new Vec3(8.5, Y, 0.5), 90, 0);
		command("fill -8 " + Y + " -8 8 " + (Y + 6) + " 8 minecraft:air");
		buildDoor(door, "z", 2);
		command("gamemode survival");
		for (int speed : SPEEDS)
			for (int direction : new int[] { 1, -1 }) {
				setMotor(door.below(), "up", speed * direction);
				waitFor("the door to turn", 20, () -> speedOf(door) == speed * direction);
				for (int moment = 0; moment < MOMENTS; moment++)
					walk(door, speed * direction, moment, (moment + direction) % 4 < 2 ? 1 : -1);
			}

		command("setblock 0 " + (Y - 1) + " 0 minecraft:grass_block");
		command("setblock 0 " + (Y + 2) + " 0 create:shaft[axis=y]");
		waitFor("the door to stop", 20, () -> speedOf(door) == 0);
		for (int moment = 0; moment < MOMENTS; moment++)
			for (int side : new int[] { 1, -1 })
				walk(door, 0, moment, side);
	}

	/**
	 * @param speed 0 to push the door
	 * @param side  1 to walk towards +Z, and -1 to walk back
	 */
	private static void walk(BlockPos door, int speed, int moment, int side) throws IOException {
		String what = (speed == 0 ? "pushes through" : "walks through at " + speed + " RPM") + ", moment " + (moment + 1)
			+ (side > 0 ? ", there" : ", back");
		// Not exactly in the middle, because nobody ever is.
		double x = door.getX() + 0.5 + (moment - 1.5) * 0.25;
		goTo(new Vec3(x, Y, 0.5 - side * 2.3), side > 0 ? 0 : 180, 0);
		int complaints = complaints();
		// The panels are at the same angle again after a quarter turn, so spread the start over that.
		if (speed != 0) {
			double wanted = moment * 90.0 / MOMENTS;
			double step = Math.abs(speed) * 0.3;
			waitFor("the panels", 20, () -> {
				double past = (angleOf(door) % 90 - wanted + 90) % 90;
				return Math.min(past, 90 - past) <= Math.max(step, 5);
			});
		}
		int start = ticks();
		boolean[] powered = { false };
		hold(MC.options.keyUp, true);
		boolean through = eventually(30, () -> {
			powered[0] |= Math.abs(speedOf(door.above(2))) == 16;
			return (MC.player.getZ() - 0.5) * side > 1.5 || ticks() - start > MAX_WALK_TICKS;
		}) && onClient(() -> (MC.player.getZ() - 0.5) * side > 1.5);
		int took = ticks() - start;
		String where = onClient(() -> MC.player.position()
			.toString());
		hold(MC.options.keyUp, false);
		if (!through)
			picture("stuck-" + speed + "-" + moment + (side > 0 ? "-there" : "-back"));

		// Wait for them to land, and then see whether the server agrees.
		waitFor("the player to stand still", 20, () -> MC.player.onGround() && MC.player.getDeltaMovement()
			.horizontalDistance() < 0.01);
		double[] apart = { 0 };
		boolean agrees = eventually(5, () -> {
			Vec3 onServer = positionOnServer();
			apart[0] = onServer.distanceTo(MC.player.position());
			return apart[0] < 0.1 && (onServer.z - 0.5) * side > 1.4;
		});
		check(what, through && agrees && took <= MAX_WALK_TICKS && complaints() == complaints,
			"through: " + through + " in " + took + " ticks, at " + where + ", server disagrees by " + apart[0] + ", moved wrongly: "
				+ (complaints() - complaints));
		if (speed == 0) {
			check(what + ", which powers the shaft", powered[0], "");
			check(what + ", and the door stops after that",
				eventually(5, () -> speedOf(door) == 0) && eventually(5, () -> speedOnServer(door.above(2)) == 0), "");
		}
	}

	// Riding

	/** Whoever rides something doesn't move themselves, and what they ride has to follow the same rules as they do. */
	private static void riding() throws IOException {
		BlockPos door = new BlockPos(50, Y, 0);
		command("gamemode creative");
		goTo(new Vec3(58.5, Y, 0.5), 90, 0);
		buildDoor(door, "z", 3);
		command("gamemode survival");
		for (int speed : SPEEDS)
			for (int direction : new int[] { 1, -1 }) {
				setMotor(door.below(), "up", speed * direction);
				waitFor("the door to turn", 20, () -> speedOf(door) == speed * direction);
				for (int moment = 0; moment < 2; moment++) {
					ride("horse", door, speed * direction, moment, moment == 0 ? 1 : -1);
					ride("boat", door, speed * direction, moment, moment == 0 ? -1 : 1);
				}
				ride("camel", door, speed * direction, 0, direction);
			}

		command("setblock " + at(door.below()) + " minecraft:grass_block");
		command("setblock " + at(door.above(3)) + " create:shaft[axis=y]");
		waitFor("the door to stop", 20, () -> speedOf(door) == 0);
		for (String mount : new String[] { "horse", "boat", "camel" })
			for (int moment = 0; moment < MOMENTS; moment++)
				ride(mount, door, 0, moment, moment % 2 == 0 ? 1 : -1);

		lockedRiding();
	}

	private static void lockedRiding() {
		BlockPos door = new BlockPos(50, Y, 0);
		command("gamemode creative");
		goTo(new Vec3(58.5, Y, 4.5), 90, 0);
		// Turned like this, every compartment is open to one side at most.
		buildDoor(door.offset(12, 0, 0), "z", 3);
		BlockPos locked = door.offset(12, 0, 0);
		command("setblock " + at(locked.offset(2, 1, 0)) + " minecraft:redstone_block");
		waitFor("the lock", 20, () -> onClient(() -> ((RevolvingDoorBlockEntity) MC.level.getBlockEntity(locked)).isLocked()));
		for (String mount : new String[] { "horse", "boat", "camel" }) {
			mount(mount, locked, 0.1, 1);
			hold(MC.options.keyUp, true);
			int start = ticks();
			// The panel to the side is halfway through, and the middle of whoever rides has to stay in front of it.
			double[] furthest = { -9 };
			eventually(60, () -> {
				furthest[0] = Math.max(furthest[0], onClient(() -> MC.player.getVehicle().getZ() - 0.5));
				return ticks() - start > MAX_WALK_TICKS;
			});
			picture("locked-" + mount);
			String where = onClient(() -> MC.player.getVehicle()
				.position()
				.toString());
			hold(MC.options.keyUp, false);
			check("a locked door stops someone on a " + mount, furthest[0] > -1.6 && furthest[0] < 0.1, "got to " + furthest[0] + ", now at " + where);
			command("kill @e[tag=mount]");
		}
	}

	private static void mount(String kind, BlockPos door, double x, int side) {
		for (int attempt = 0; attempt < 10; attempt++)
			if (tryToMount(kind, door, x, side))
				return;
		throw new IllegalStateException("The " + kind + " never stood still");
	}

	/** Animals can walk or look away before anyone sits on them. Returns false if that happened. */
	private static boolean tryToMount(String kind, BlockPos door, double x, int side) {
		command("kill @e[tag=mount]");
		waitFor("getting off", 20, () -> onClient(() -> !MC.player.isPassenger()));
		Vec3 start = new Vec3(door.getX() + 0.5 + x, Y, 0.5 - side * 3.5);
		goTo(start, side > 0 ? 0 : 180, 0);
		String pos = String.format(Locale.ROOT, " %.3f %d %.3f ", start.x, Y, start.z);
		String data = "{Tags:[\"mount\"],Tame:1b,Rotation:[" + (side > 0 ? 0 : 180) + "f,0f],SaddleItem:{id:\"minecraft:saddle\",Count:1b,count:1}"
			+ ",equipment:{saddle:{id:\"minecraft:saddle\",count:1}}}";
		// Boats got a name per kind of wood in 1.21.2.
		if (!command("summon minecraft:" + (kind.equals("boat") ? "oak_boat" : kind) + pos + data).contains("Summoned"))
			command("summon minecraft:" + kind + pos + data);
		// Horses are born with a random speed.
		if (kind.equals("horse"))
			for (String name : new String[] { "minecraft:generic.movement_speed", "minecraft:movement_speed" })
				command("attribute @e[tag=mount,limit=1] " + name + " base set 0.225");
		waitFor("sitting on the " + kind, 20, () -> {
			command("ride @s mount @e[tag=mount,limit=1]");
			return eventually(2, () -> MC.player.isPassenger());
		});
		float yaw = side > 0 ? 0 : 180;
		onClient(() -> MC.player.setYRot(yaw));
		pause(5);
		return onClient(() -> {
			Entity mount = MC.player.getVehicle();
			return mount != null && mount.position()
				.distanceTo(start) < 0.05 && Math.abs(Mth.wrapDegrees(mount.getYRot() - yaw)) < 1
				&& Math.abs(Mth.wrapDegrees(MC.player.getYRot() - yaw)) < 1;
		});
	}

	/** Like {@link #walk}, but on the back of something, or in a boat. */
	private static void ride(String kind, BlockPos door, int speed, int moment, int side) throws IOException {
		String what = (speed == 0 ? "pushes through" : "rides through at " + speed + " RPM") + " on a " + kind + ", moment "
			+ (moment + 1) + (side > 0 ? ", there" : ", back");
		// Camels only just fit through the opening.
		mount(kind, door, (moment - 1.5) * (kind.equals("camel") ? 0.1 : 0.15), side);
		int complaints = complaints();
		int start = ticks();
		hold(MC.options.keyUp, true);
		boolean[] pushed = { false };
		boolean through = eventually(60, () -> {
			pushed[0] |= Math.abs(speedOf(door)) == 16;
			return (MC.player.getZ() - 0.5) * side > 2.2 || ticks() - start > MAX_RIDE_TICKS;
		}) && onClient(() -> (MC.player.getZ() - 0.5) * side > 2.2);
		int took = ticks() - start;
		String where = onClient(() -> MC.player.position()
			.toString());
		hold(MC.options.keyUp, false);
		if (!through)
			picture("stuck-" + kind + speed + "-" + moment);
		double[] apart = { 0 };
		boolean agrees = eventually(10, () -> {
			// Not the rider: the game and the server each have their own idea of where people sit on a camel.
			apart[0] = positionOnServer("@e[tag=mount,limit=1]").distanceTo(onClient(() -> MC.player.getVehicle()
				.position()));
			return apart[0] < 0.2;
		});
		check(what, through && agrees && took <= MAX_RIDE_TICKS && complaints() == complaints && (speed != 0 || pushed[0]),
			"through: " + through + " in " + took + " ticks, at " + where + ", server disagrees by " + apart[0] + ", moved wrongly: "
				+ (complaints() - complaints) + ", pushed: " + pushed[0]);
		command("kill @e[tag=mount]");
		waitFor("getting off", 20, () -> !MC.player.isPassenger());
	}

	// Overstress

	/** An overstressed door stands still. Whoever is inside has to be able to push their way out. */
	private static void overstress() throws IOException {
		BlockPos door = new BlockPos(500, Y, 0);
		BlockPos below = door.below(2);
		command("gamemode creative");
		goTo(new Vec3(500.5, Y, 5.5), 180, 0);
		command("fill 499 " + (Y - 2) + " -1 501 " + (Y - 2) + " 1 minecraft:air");
		command("setblock " + at(door.below()) + " create:shaft[axis=y]");
		buildDoor(below, "x", 1);
		for (int layer = 0; layer < 2; layer++)
			command("setblock " + at(door.above(layer)) + " create_revolving_doors:revolving_door[axis=z]{Angle:45f}");
		command("setblock " + at(door.above(2)) + " create:crushing_wheel[axis=y]");
		pause(10);
		command("gamemode survival");

		// Someone in the basement pushes all the time, but that isn't enough for a crushing wheel.
		boolean[] pushing = { true };
		Thread basement = new Thread(() -> {
			while (pushing[0]) {
				MC.getSingleplayerServer()
					.execute(() -> {
						if (MC.getSingleplayerServer()
							.overworld()
							.getBlockEntity(below) instanceof RevolvingDoorBlockEntity source)
							source.push(true);
					});
				try {
					Thread.sleep(50);
				} catch (InterruptedException e) {
					return;
				}
			}
		}, "basement");
		basement.setDaemon(true);
		basement.start();
		try {
			waitFor("too much stress", 20, () -> onClient(() -> MC.level.getBlockEntity(door) instanceof RevolvingDoorBlockEntity entity
				&& entity.isOverStressed() && entity.hasSource()));
			for (int side : new int[] { 1, -1 }) {
				command("setblock " + at(door) + " minecraft:air");
				command("setblock " + at(door) + " create_revolving_doors:revolving_door[axis=z]{Angle:45f}");
				waitFor("the door", 20, () -> onClient(() -> MC.level.getBlockEntity(door) instanceof RevolvingDoorBlockEntity entity
					&& entity.isOverStressed() && entity.hasSource() && Math.abs(entity.getAngle() - 45) < 1));
				goTo(new Vec3(501.35, Y, 0.5), side > 0 ? 0 : 180, 0);
				int complaints = complaints();
				int start = ticks();
				hold(MC.options.keyUp, true);
				boolean out = eventually(30, () -> (MC.player.getZ() - 0.5) * side > 1.5 || ticks() - start > MAX_WALK_TICKS)
					&& onClient(() -> (MC.player.getZ() - 0.5) * side > 1.5);
				hold(MC.options.keyUp, false);
				check("someone gets out of an overstressed door" + (side > 0 ? ", there" : ", back"), out && complaints() == complaints,
					onClient(() -> MC.player.position() + ", door at " + angleOf(door)));
			}
			check("the shaft doesn't turn when someone does that", speedOnServer(door) != 0 && speedOf(door.below()) == 0, "");
		} finally {
			pushing[0] = false;
		}
	}

	private static int complaints() throws IOException {
		String log = Files.readString(SERVER_LOG, StandardCharsets.ISO_8859_1);
		return log.split("moved (wrongly|too quickly)!", -1).length;
	}

	// Building

	private static void building() {
		BlockPos door = new BlockPos(100, Y, 0);
		command("gamemode creative");
		goTo(new Vec3(98.0, Y, 3.5), -150, 0);
		buildDoor(door, "z", 1);
		command("gamemode survival");
		command("clear @s");
		command("item replace entity @s weapon.mainhand with create_revolving_doors:revolving_door 3");
		waitFor("the item", 20, () -> held().is(ModContent.REVOLVING_DOOR_ITEM.get()));

		BlockPos corner = door.offset(-1, 0, 1);
		clickOn(Vec3.atLowerCornerWithOffset(corner, 0.25, 0.5, 0.5625));
		check("using the item on a side of the door adds a layer",
			eventually(10, () -> isLayer(door.above(), true, false) && isLayer(door, false, true) && held().getCount() == 2),
			onClient(() -> block(door.above()) + ", " + held()));
		pause(5);
		clickOn(Vec3.atLowerCornerWithOffset(corner, 0.25, 0.5, 0.5625));
		check("and another one",
			eventually(10, () -> isLayer(door.above(2), true, false) && isLayer(door.above(), false, false) && held().getCount() == 1),
			onClient(() -> block(door.above(2)) + ", " + held()));

		command("item replace entity @s weapon.mainhand with minecraft:netherite_pickaxe");
		waitFor("the pickaxe", 20, () -> !held().is(ModContent.REVOLVING_DOOR_ITEM.get()));
		breakBlock(Vec3.atLowerCornerWithOffset(corner.above(), 0.25, 0.5, 0.5625));
		check("breaking a layer leaves the others", eventually(10, () -> block(door.above()).isAir()
			&& isLayer(door, true, true) && isLayer(door.above(2), true, true)), onClient(() -> block(door.above()).toString()));
		check("the broken layer drops", eventually(10, () -> onServer("execute if entity @e[type=item,x=100,y=" + Y
			+ ",z=0,distance=..6]") || countDoors() > 0), "");
		command("setblock 100 " + (Y + 2) + " 0 minecraft:air");
		command("kill @e[type=item]");

		command("clear @s");
		command("item replace entity @s weapon.mainhand with create:wrench");
		waitFor("the wrench", 20, () -> !held().isEmpty());
		hold(MC.options.keyShift, true);
		pause(5);
		clickOn(Vec3.atLowerCornerWithOffset(corner, 0.25, 0.5, 0.5625));
		boolean picked = eventually(10, () -> block(door).isAir() && block(corner).isAir() && countDoors() == 1);
		hold(MC.options.keyShift, false);
		check("sneaking with the wrench picks up a layer", picked, onClient(() -> block(door) + ", " + countDoors() + " in the inventory"));
	}

	private static boolean isLayer(BlockPos pos, boolean top, boolean bottom) {
		BlockState state = block(pos);
		return state.is(ModContent.REVOLVING_DOOR.get()) && state.getValue(RevolvingDoorBlock.TOP) == top
			&& state.getValue(RevolvingDoorBlock.BOTTOM) == bottom;
	}

	private static int countDoors() {
		return onClient(() -> MC.player.getInventory()
			.countItem(ModContent.REVOLVING_DOOR_ITEM.get()));
	}

	/** Looks at a point and uses the item in hand on whatever is there. */
	private static void clickOn(Vec3 point) {
		lookAt(point);
		onClient(() -> KeyMapping.click(MC.options.keyUse.getDefaultKey()));
	}

	private static void breakBlock(Vec3 point) {
		BlockHitResult hit = lookAt(point);
		onClient(() -> {
			MC.gameMode.startDestroyBlock(hit.getBlockPos(), hit.getDirection());
		});
		for (int i = 0; i < 400 && !onClient(() -> block(hit.getBlockPos()).isAir()); i++) {
			onClient(() -> {
				MC.gameMode.continueDestroyBlock(hit.getBlockPos(), hit.getDirection());
			});
			pause(1);
		}
	}

	private static BlockHitResult lookAt(Vec3 point) {
		BlockPos wanted = BlockPos.containing(point);
		boolean aimed = eventually(10, () -> {
			Vec3 way = point.subtract(MC.player.getEyePosition());
			MC.player.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
			MC.player.setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
			return MC.hitResult instanceof BlockHitResult hit && hit.getBlockPos()
				.equals(wanted);
		});
		if (!aimed)
			throw new IllegalStateException("Could not look at " + wanted + ", but at " + onClient(() -> String.valueOf(MC.hitResult.getLocation())));
		return onClient(() -> (BlockHitResult) MC.hitResult);
	}

	// Leaving

	/** The game forgets everything around a door when a player leaves, while the door may still be turning. */
	private static void leaving() {
		command("gamemode creative");
		for (int i = 0; i < 5; i++) {
			BlockPos door = new BlockPos(400 + i * 16, Y, 0);
			goTo(new Vec3(door.getX() + 0.5, Y, 5.5), 180, 0);
			buildDoor(door, "z", i % 3 + 1);
			setMotor(door.below(), "up", 32);
			waitFor("the door to turn", 20, () -> speedOf(door) == 32);
			goTo(new Vec3(door.getX() + 0.5, Y, 1000.5), 180, 0);
			pause(20);
		}
		check("leaving a turning door behind doesn't crash the game", MC.level != null, "");
	}

	// Stuttering

	/** A game that stands still for a moment misses a part of the turn. Its panels have to get back to where the server has them. */
	private static void stutter() {
		BlockPos door = new BlockPos(600, Y, 0);
		command("gamemode creative");
		goTo(new Vec3(600.5, Y, 5.5), 180, 0);
		buildDoor(door, "z", 2);
		for (int speed : new int[] { 8, -32 }) {
			setMotor(door.below(), "up", speed);
			waitFor("the door to turn", 20, () -> speedOf(door) == speed);
			double perTick = Math.abs(speed) * 0.3;
			boolean wasApart = false;
			for (int attempt = 0; attempt < 20 && !wasApart; attempt++) {
				long pause = 1000 + attempt * 130;
				onClient(() -> sleep(pause));
				pause(2);
				// Clearly more than what still counts as together below.
				wasApart = apart(door) > Math.max(20, perTick * 2 + 10);
			}
			check("a game that stutters misses a part of the turn at " + speed + " RPM", wasApart, "");
			// The game and the server never tick at exactly the same moment.
			boolean together = eventually(20, () -> apart(door) <= perTick * 2 + 1);
			check("and then gets back in step with the server", together, apart(door) + " degrees apart");
			pause(100);
			double[] most = { 0 };
			for (int i = 0; i < 40; i++) {
				most[0] = Math.max(most[0], apart(door));
				pause(2);
			}
			check("and stays there", most[0] <= perTick * 3 + 1, most[0] + " degrees apart");
		}
		command("setblock " + at(door.offset(2, 1, 0)) + " minecraft:redstone_block");
		check("a locked door is at the same angle on both sides", eventually(10, () -> apart(door) < 0.01), apart(door) + " degrees apart");
	}

	/** How many degrees the panels in this game are from those on the server. All four look the same. */
	private static double apart(BlockPos door) {
		float here = angleOf(door);
		float there = MC.getSingleplayerServer()
			.submit(() -> ((RevolvingDoorBlockEntity) MC.getSingleplayerServer()
				.overworld()
				.getBlockEntity(door)).getAngle())
			.join();
		return Math.abs(Mth.wrapDegrees((here - there) * 4) / 4);
	}

	private static void sleep(long milliseconds) {
		try {
			Thread.sleep(milliseconds);
		} catch (InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}

	// Sounds

	private static void sounds() {
		ConcurrentLinkedQueue<String> heard = new ConcurrentLinkedQueue<>();
		onClient(() -> Game.listen(MC, sound -> {
			if (sound.startsWith("create_revolving_doors:"))
				heard.add(sound);
		}));
		BlockPos door = new BlockPos(300, Y, 0);
		BlockPos signal = door.offset(2, 1, 0);
		command("gamemode creative");
		goTo(new Vec3(300.5, Y, 5.5), 180, 0);
		buildDoor(door, "z", 3);
		pause(20);
		check("a door that stands still is silent", heard.isEmpty(), heard.toString());

		check("the server doesn't make the client's sounds", !partsOnServer(door).contains(".client."), partsOnServer(door));

		setMotor(door.below(), "up", 32);
		waitFor("the door to turn", 20, () -> speedOf(door) == 32);
		heard.clear();
		pause(100);
		// 32 RPM is 9.6 degrees per tick, so there are more than 10 quarter turns in 100 ticks.
		int turns = heard.size();
		check("a turning door makes a sound every quarter turn", turns >= 9 && turns <= 13
			&& heard.stream().allMatch("create_revolving_doors:door_turn"::equals), heard.toString());
		picture("subtitles-turning");

		setMotor(door.below(), "up", 256);
		waitFor("the door to turn faster", 20, () -> speedOf(door) == 256);
		heard.clear();
		pause(100);
		check("a fast door doesn't make more than 5 sounds per second", heard.size() >= 15 && heard.size() <= 28, heard.toString());

		heard.clear();
		command("setblock " + at(signal) + " minecraft:redstone_block");
		check("a door clicks when it locks", eventually(10, () -> heard.contains("create_revolving_doors:door_lock")), heard.toString());
		pause(10);
		heard.clear();
		pause(40);
		check("a locked door is silent", heard.isEmpty(), heard.toString());
		picture("subtitles-locked");
		command("setblock " + at(signal) + " minecraft:air");
		check("a door clicks when it unlocks", eventually(10, () -> heard.contains("create_revolving_doors:door_unlock")), heard.toString());
		check("and turns again", eventually(10, () -> heard.contains("create_revolving_doors:door_turn")), heard.toString());

		command("setblock " + at(signal) + " minecraft:redstone_block");
		waitFor("the lock", 10, () -> heard.contains("create_revolving_doors:door_lock"));
		goTo(new Vec3(300.5, Y, 200.5), 180, 0);
		waitFor("the door to be out of sight", 60, () -> !MC.level.isLoaded(door) || MC.level.getBlockEntity(door) == null);
		heard.clear();
		goTo(new Vec3(300.5, Y, 5.5), 180, 0);
		waitFor("the door to come back", 60, () -> MC.level.getBlockEntity(door) != null);
		pause(40);
		check("a door that was already locked doesn't click when it comes into view", heard.isEmpty(), heard.toString());

		command("setblock " + at(signal) + " minecraft:air");
		waitFor("the door to turn", 20, () -> heard.contains("create_revolving_doors:door_turn"));
		goTo(new Vec3(300.5, Y, 30.5), 180, 0);
		heard.clear();
		pause(60);
		check("a door further than 16 blocks away is silent", heard.isEmpty() && speedOf(door) == 256, heard.toString());
	}

	/**
	 * The classes that Create runs for a door, on the server. In singleplayer that is in the same game, but in another
	 * thread: if it plays sounds too, the game sometimes crashes.
	 */
	private static String partsOnServer(BlockPos door) {
		return MC.getSingleplayerServer()
			.submit(() -> {
				Object entity = MC.getSingleplayerServer()
					.overworld()
					.getBlockEntity(door);
				try {
					StringBuilder names = new StringBuilder();
					for (Object part : (Iterable<?>) entity.getClass()
						.getMethod("getAllBehaviours")
						.invoke(entity))
						names.append(part.getClass()
							.getName())
							.append(' ');
					return names.toString();
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
			})
			.join();
	}

	// Water, lava and rain

	/** They used to wash doors away. Now a door can stand under water, so people have to get through it there as well. */
	private static void liquids() throws IOException {
		command("gamemode creative");
		BlockPos hot = new BlockPos(700, Y, 20);
		goTo(new Vec3(712.5, Y, 20.5), 90, 0);
		buildDoor(hot, "x", 2);
		command("setblock " + at(hot.offset(2, 0, 0)) + " minecraft:lava");
		command("setblock " + at(hot.above(2)) + " minecraft:lava");
		waitFor("the lava", 60, () -> block(hot.offset(2, 0, 2)).is(Blocks.LAVA) && block(hot.offset(1, 2, 0)).is(Blocks.LAVA));

		BlockPos door = new BlockPos(700, Y, 0);
		goTo(new Vec3(712.5, Y, 0.5), 90, 0);
		buildDoor(door, "z", 3);
		// A glass basin, filled up to the top of the door.
		command("fill 692 " + Y + " -8 708 " + (Y + 2) + " -8 minecraft:glass");
		command("fill 692 " + Y + " 8 708 " + (Y + 2) + " 8 minecraft:glass");
		command("fill 692 " + Y + " -7 692 " + (Y + 2) + " 7 minecraft:glass");
		command("fill 708 " + Y + " -7 708 " + (Y + 2) + " 7 minecraft:glass");
		command("fill 693 " + Y + " -7 707 " + (Y + 2) + " 7 minecraft:water keep");
		setMotor(door.below(), "up", 32);
		pause(60);
		check("a door stays whole under water", isLayer(door, false, true) && isLayer(door.above(), false, false)
			&& isLayer(door.above(2), true, false) && speedOf(door) == 32 && block(door.offset(0, 0, 2)).is(Blocks.WATER), block(door).toString());
		check("a door stays whole in lava", isLayer(hot, false, true) && isLayer(hot.above(), true, false)
			&& block(hot.offset(1, 0, 0)).is(ModContent.REVOLVING_DOOR_PART.get()), block(hot).toString());
		command("weather rain");
		pause(20);
		// Not only the server has to know this, because each player's game draws the rain itself.
		check("the roof keeps the rain out", onClient(() -> MC.level.getHeight(Heightmap.Types.MOTION_BLOCKING, door.getX(), door.getZ() + 1)) == Y + 3, "");
		command("weather clear");
		view("under-water", 700.5, Y + 0.5, 5.5, 180, 5);

		command("gamemode survival");
		command("effect give @s minecraft:water_breathing 1000000");
		for (int speed : new int[] { 32, -64, 256 }) {
			setMotor(door.below(), "up", speed);
			waitFor("the door to turn", 20, () -> speedOf(door) == speed);
			for (int moment = 0; moment < 2; moment++)
				walk(door, speed, moment, moment == 0 ? 1 : -1);
		}
		command("setblock " + at(door.below()) + " minecraft:grass_block");
		command("setblock " + at(door.above(3)) + " create:shaft[axis=y]");
		waitFor("the door to stop", 20, () -> speedOf(door) == 0);
		for (int moment = 0; moment < 2; moment++)
			walk(door, 0, moment, moment == 0 ? 1 : -1);
		command("effect clear @s");
	}

	// Languages

	private static final String[] LANGUAGES = { "de_de", "es_es", "fr_fr", "it_it", "ja_jp", "ko_kr", "nl_nl", "pl_pl", "pt_br", "ru_ru", "zh_cn",
		"en_us" };

	/** Whether the game can read them and shows all of them. Whether they fit is something to look at in the pictures. */
	private static void languages() throws Exception {
		command("gamemode creative");
		command("clear @s");
		command("item replace entity @s weapon.mainhand with create_revolving_doors:revolving_door 2");
		waitFor("the item", 20, () -> held().is(ModContent.REVOLVING_DOOR_ITEM.get()));
		for (String language : LANGUAGES) {
			CompletableFuture<?> reload = onClient(() -> {
				MC.options.languageCode = language;
				MC.getLanguageManager()
					.setSelected(language);
				return MC.reloadResourcePacks();
			});
			reload.get(300, TimeUnit.SECONDS);
			waitFor("the game to load " + language, 120, () -> !Game.isLoading(MC));
			JsonObject texts = textsIn(language);
			StringBuilder wrong = new StringBuilder();
			for (String key : texts.keySet())
				if (!onClient(() -> Component.translatable(key)
					.getString()).equals(texts.get(key)
						.getAsString()))
					wrong.append(key)
						.append(' ');
			check("the game shows the texts in " + language, wrong.length() == 0, wrong.toString());
			check("no texts are missing in " + language, texts.keySet()
				.equals(textsIn("en_us").keySet()), "");
			inventory("-" + language);
			Screen screen = openPonder();
			Object scene = ((List<?>) field(screen, "scenes")).get(0);
			waitFor("the Ponder scene", 120, () -> number(scene, "getCurrentTime") >= 0.33 * number(scene, "getTotalTime"));
			picture("ponder-" + language);
			onClient(() -> Game.setScreen(MC, null));
			command("gamemode creative");
		}
	}

	private static JsonObject textsIn(String language) throws IOException {
		try (InputStreamReader file = new InputStreamReader(ModContent.class.getResourceAsStream("/assets/create_revolving_doors/lang/" + language
			+ ".json"), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(file)
				.getAsJsonObject();
		}
	}

	// Pictures

	private static void looks() throws Exception {
		command("gamemode creative");
		command("clear @s");
		goTo(new Vec3(210.5, Y, 14.5), 180, 0);
		command("time set noon");
		command("fill 190 " + (Y - 1) + " -10 230 " + (Y - 1) + " 6 minecraft:smooth_stone");
		for (int height = 1; height <= 4; height++) {
			BlockPos door = new BlockPos(192 + height * 6, Y, 0);
			buildDoor(door, "z", height);
			setMotor(door.below(), "up", 8);
		}
		pause(20);
		command("gamemode spectator");
		onClient(() -> Game.hideHud(MC, true));
		view("doors-front", 207.5, Y + 1.5, 13, 180, 5);
		view("doors-side", 192, Y + 3, 6, -115, 12);
		view("doors-above", 207.5, Y + 12, 5, 180, 65);
		view("door-close", 204.5, Y + 0.5, 4.5, 180, 0);

		// The door waits at an angle that shows the villager through its glass.
		BlockPos glass = new BlockPos(220, Y, 0);
		command("setblock 220 " + Y + " 0 create_revolving_doors:revolving_door[axis=z]{Angle:20f}");
		command("setblock 220 " + (Y + 1) + " 0 create_revolving_doors:revolving_door[axis=z]{Angle:20f}");
		pause(10);
		command("summon minecraft:villager 221.2 " + Y + " 0.2 {NoAI:1b}");
		view("someone-inside", 220.5, Y + 0.5, 4.5, 180, 5);
		onClient(() -> Game.hideHud(MC, false));

		command("gamemode creative");
		command("item replace entity @s weapon.mainhand with create_revolving_doors:revolving_door 2");
		command("item replace entity @s armor.head with create:goggles");
		waitFor("the item", 20, () -> held().is(ModContent.REVOLVING_DOOR_ITEM.get()));
		goTo(new Vec3(207.5, Y, 5.0), 180, 0);
		waitFor("the door to turn", 20, () -> speedOf(new BlockPos(204, Y, 0)) == 8);
		// The goggles show the door's stress and speed.
		goTo(new Vec3(205.0, Y, 4.5), 180, 0);
		lookAt(new Vec3(205.75, Y + 0.7, 1.5));
		pause(30);
		picture("goggles");
		inventory("");
		ponder();
	}

	private static void inventory(String suffix) throws Exception {
		command("gamemode survival");
		waitFor("survival", 20, () -> !MC.player.getAbilities().instabuild);
		onClient(() -> Game.setScreen(MC, new InventoryScreen(MC.player)));
		waitFor("the inventory", 20, () -> Game.screen(MC) instanceof InventoryScreen);
		pause(5);
		picture("inventory" + suffix);
		// The middle of the first slot of the hotbar.
		Runnable point = () -> {
			Screen screen = Game.screen(MC);
			double scale = (double) MC.getWindow()
				.getScreenWidth() / screen.width;
			setMouse((screen.width / 2.0 - 88 + 16) * scale, (screen.height / 2.0 - 83 + 150) * scale);
		};
		onClient(point);
		pause(10);
		picture("tooltip" + suffix);
		press("keydown", "shift");
		onClient(point);
		pause(10);
		picture("tooltip-shift" + suffix);
		press("keyup", "shift");
		onClient(() -> Game.setScreen(MC, null));
	}

	private static Screen openPonder() {
		return onClient(() -> {
			Screen ponder = Game.ponder(new ItemStack(ModContent.REVOLVING_DOOR_ITEM.get()));
			setMouse(5, 5);
			Game.setScreen(MC, ponder);
			return ponder;
		});
	}

	private static void ponder() throws Exception {
		Screen screen = openPonder();
		List<?> scenes = (List<?>) field(screen, "scenes");
		check("there are four Ponder scenes", scenes.size() == 4, scenes.size() + " scenes");
		Method scroll = screen.getClass()
			.getDeclaredMethod("scroll", boolean.class);
		scroll.setAccessible(true);
		for (int i = 0; i < scenes.size(); i++) {
			Object scene = scenes.get(i);
			for (int part = 1; part <= 5; part++) {
				double wanted = part / 5.0 - 0.08;
				waitFor("Ponder scene " + (i + 1), 120, () -> number(scene, "getCurrentTime") >= wanted * number(scene, "getTotalTime"));
				picture("ponder-" + (i + 1) + "-" + part);
			}
			check("Ponder scene " + (i + 1) + " plays", number(scene, "getTotalTime") > 0, "");
			int next = i + 1;
			if (next < scenes.size())
				waitFor("the next scene", 20, () -> {
					if (number(screen, "index") < next)
						call(scroll, screen, true);
					return number(screen, "index") == next;
				});
		}
		onClient(() -> Game.setScreen(MC, null));
	}

	// How fast the game is next to many doors

	private static void measureSpeed() {
		command("gamemode creative");
		goTo(new Vec3(25.5, Y, 40.5), 180, 0);
		for (int x = 0; x < 10; x++)
			for (int z = 0; z < 5; z++) {
				BlockPos door = new BlockPos(x * 5, Y, z * 5);
				buildDoor(door, "z", 4);
				setMotor(door.below(), "up", 32);
			}
		command("gamemode spectator");
		onClient(() -> Game.hideHud(MC, true));
		command(String.format(Locale.ROOT, "tp @s 22.5 %d 34 180 20", Y + 8));
		pause(200);
		picture("speed");
		double frames = 0;
		double ticks = 0;
		int samples = 30;
		for (int i = 0; i < samples; i++) {
			pause(20);
			frames += onClient(MC::getFps);
			ticks += onClient(() -> Game.tickTime(MC));
		}
		say(String.format(Locale.ROOT, "SPEED %.1f frames per second, %.3f ms per tick", frames / samples, ticks / samples));
	}

	// Things to do in the world

	private static void buildDoor(BlockPos pos, String axis, int height) {
		for (int layer = 0; layer < height; layer++)
			command("setblock " + at(pos.above(layer)) + " create_revolving_doors:revolving_door[axis=" + axis + "]");
		waitFor("the door", 20, () -> {
			for (int layer = 0; layer < height; layer++)
				if (!isLayer(pos.above(layer), layer == height - 1, layer == 0)
					|| !block(pos.offset(1, layer, 1)).is(ModContent.REVOLVING_DOOR_PART.get()))
					return false;
			return true;
		});
	}

	private static void setMotor(BlockPos pos, String facing, int speed) {
		command("setblock " + at(pos) + " minecraft:air");
		command("setblock " + at(pos) + " create:creative_motor[facing=" + facing + "]{ScrollValue:" + speed + "}");
	}

	private static String at(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private static void goTo(Vec3 pos, float yaw, float pitch) {
		waitFor("being at " + pos, 60, () -> {
			command(String.format(Locale.ROOT, "tp @s %.3f %.3f %.3f %.1f %.1f", pos.x, pos.y, pos.z, yaw, pitch));
			return eventually(3, () -> MC.player.position()
				.distanceTo(pos) < 0.05 && MC.level.isLoaded(BlockPos.containing(pos)));
		});
		pause(3);
	}

	private static void view(String name, double x, double y, double z, float yaw, float pitch) {
		goTo(new Vec3(x, y, z), yaw, pitch);
		pause(30);
		picture(name);
	}

	private static void hold(KeyMapping key, boolean down) {
		onClient(() -> key.setDown(down));
	}

	private static ItemStack held() {
		return MC.player.getMainHandItem();
	}

	private static BlockState block(BlockPos pos) {
		return MC.level.getBlockState(pos);
	}

	/** Of a door or anything else that turns. The server decides this, and tells the game about it. */
	private static float speedOf(BlockPos pos) {
		return onClient(() -> {
			Object entity = MC.level.getBlockEntity(pos);
			try {
				return entity == null ? Float.NaN : (float) entity.getClass()
					.getMethod("getSpeed")
					.invoke(entity);
			} catch (ReflectiveOperationException e) {
				return Float.NaN;
			}
		});
	}

	private static float angleOf(BlockPos door) {
		return onClient(() -> ((RevolvingDoorBlockEntity) MC.level.getBlockEntity(door)).getAngle());
	}

	private static double speedOnServer(BlockPos pos) {
		Matcher speed = Pattern.compile("data: (-?[\\d.]+)f")
			.matcher(command("data get block " + at(pos) + " Speed"));
		return speed.find() ? Double.parseDouble(speed.group(1)) : Double.NaN;
	}

	private static Vec3 positionOnServer() {
		return positionOnServer("@s");
	}

	private static Vec3 positionOnServer(String who) {
		Matcher pos = Pattern.compile("\\[(-?[\\d.E-]+)d, (-?[\\d.E-]+)d, (-?[\\d.E-]+)d\\]")
			.matcher(command("data get entity " + who + " Pos"));
		if (!pos.find())
			throw new IllegalStateException("The server did not say where " + who + " is");
		return new Vec3(Double.parseDouble(pos.group(1)), Double.parseDouble(pos.group(2)), Double.parseDouble(pos.group(3)));
	}

	private static boolean onServer(String test) {
		return command(test).contains("passed");
	}

	/** Runs a command and returns the server's answer, which arrives in the chat. */
	private static String command(String command) {
		if (onClient(() -> command.equals("gamemode " + MC.gameMode.getPlayerMode()
			.getName())))
			return "";
		onClient(() -> {
			Game.chat(MC)
				.clearMessages(true);
			MC.player.connection.sendCommand(command);
		});
		StringBuilder answer = new StringBuilder();
		eventually(10, () -> onClient(() -> {
			for (Object message : (List<?>) field(Game.chat(MC), "allMessages"))
				answer.append(((Component) invoke(message, "content")).getString())
					.append('\n');
			return answer.length() > 0;
		}));
		return answer.toString();
	}

	// Running things in the game, and waiting for them

	private static <T> T onClient(Supplier<T> action) {
		if (MC.isSameThread())
			return action.get();
		try {
			return MC.submit(action)
				.get(120, TimeUnit.SECONDS);
		} catch (Exception e) {
			throw new IllegalStateException("The game did not answer", e);
		}
	}

	private static void onClient(Runnable action) {
		onClient(() -> {
			action.run();
			return null;
		});
	}

	private static int ticks() {
		return onClient(() -> MC.player.tickCount);
	}

	private static void pause(int ticks) {
		try {
			if (MC.level == null) {
				Thread.sleep(ticks * 50L);
				return;
			}
			long start = onClient(() -> MC.level.getGameTime());
			long giveUp = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
			while (onClient(() -> MC.level.getGameTime()) < start + ticks && System.nanoTime() < giveUp)
				Thread.sleep(5);
		} catch (InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Commands inside the condition need the game to go on, so it runs in the thread of the test. */
	private static boolean eventually(int seconds, BooleanSupplier condition) {
		long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
		while (true) {
			if (condition.getAsBoolean())
				return true;
			if (System.nanoTime() > end)
				return false;
			try {
				Thread.sleep(10);
			} catch (InterruptedException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	private static void waitFor(String what, int seconds, BooleanSupplier condition) {
		if (!eventually(seconds, condition))
			throw new IllegalStateException("Waited too long for " + what);
	}

	private static void picture(String name) {
		CompletableFuture<Component> done = new CompletableFuture<>();
		File folder = MC.gameDirectory;
		onClient(() -> Game.takePicture(MC, folder, name + ".png", done::complete));
		try {
			done.get(60, TimeUnit.SECONDS);
		} catch (Exception e) {
			throw new IllegalStateException("Could not take the picture " + name, e);
		}
	}

	/** The game asks the system whether shift is down, so really press it. */
	private static void press(String action, String key) throws Exception {
		int result = new ProcessBuilder("xdotool", action, key).inheritIO()
			.start()
			.waitFor();
		if (result != 0)
			throw new IllegalStateException("xdotool failed");
	}

	private static void setMouse(double x, double y) {
		set(MC.mouseHandler, "xpos", x);
		set(MC.mouseHandler, "ypos", y);
	}

	private static void set(Object owner, String name, double value) {
		try {
			Field field = owner.getClass()
				.getDeclaredField(name);
			field.setAccessible(true);
			field.setDouble(owner, value);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Object field(Object owner, String name) {
		try {
			Field field = owner.getClass()
				.getDeclaredField(name);
			field.setAccessible(true);
			return field.get(owner);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Object invoke(Object owner, String name) {
		try {
			Method method = owner.getClass()
				.getDeclaredMethod(name);
			method.setAccessible(true);
			return method.invoke(owner);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void call(Method method, Object owner, Object argument) {
		onClient(() -> {
			try {
				method.invoke(owner, argument);
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		});
	}

	/** The value of a method or a field, whichever there is. */
	private static double number(Object owner, String name) {
		return onClient(() -> {
			try {
				return ((Number) invoke(owner, name)).doubleValue();
			} catch (IllegalStateException e) {
				return ((Number) field(owner, name)).doubleValue();
			}
		});
	}

	private static void check(String what, boolean ok, String detail) {
		if (!ok)
			failed++;
		say((ok ? "ok: " : "FAILED: ") + what + (ok || detail.isEmpty() ? "" : " (" + detail + ")"));
	}

	private static void say(String line) {
		System.out.println("[client-test] " + line);
		try {
			Files.writeString(MC.gameDirectory.toPath()
				.resolve("results.txt"), line + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
