package dev.createrevolvingdoors.client.ponder;

import dev.createrevolvingdoors.ModContent;
import dev.createrevolvingdoors.client.ponder.DoorStage.Visitor;
import dev.createrevolvingdoors.version.VersionDifferences;
import com.zurrtum.create.client.catnip.levelWrappers.WrappedClientLevel;
import com.zurrtum.create.catnip.math.Pointing;
import com.zurrtum.create.client.ponder.api.PonderPalette;
import com.zurrtum.create.client.ponder.api.scene.SceneBuilder;
import com.zurrtum.create.client.ponder.api.scene.SceneBuildingUtil;
import com.zurrtum.create.client.ponder.api.scene.Selection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The scenes themselves. If you change a text here, change it in the language file too: that is the one people see.
 */
class DoorScenes {

	private DoorScenes() {}

	static void stacking(SceneBuilder builder, SceneBuildingUtil util) {
		DoorStage stage = new DoorStage(builder, util, "revolving_door_stacking", "Building Revolving Doors");
		// Makes room for a door of 4 layers.
		stage.scene.scaleSceneView(0.75f);
		stage.scene.setSceneOffsetY(-1);
		var scene = stage.scene;
		BlockPos side = stage.door.offset(-1, 0, 0);
		stage.connectLayers(1);
		stage.idle(10);

		scene.world()
			.showSection(stage.layer(0), Direction.DOWN);
		stage.idle(15);
		scene.overlay()
			.showText(80)
			.attachKeyFrame()
			.text("Every Revolving Door is a layer of 3x3 blocks. One layer is only tall enough for items and small animals")
			.pointAt(util.vector()
				.topOf(stage.door))
			.placeNearTarget();
		stage.idle(95);

		scene.overlay()
			.showControls(util.vector()
				.blockSurface(side, Direction.WEST), Pointing.RIGHT, 50)
			.rightClick()
			.withItem(new ItemStack(ModContent.REVOLVING_DOOR_ITEM.get()));
		scene.overlay()
			.showText(70)
			.attachKeyFrame()
			.text("Use another one on any part of the door to add a layer on top")
			.pointAt(util.vector()
				.blockSurface(side, Direction.WEST))
			.placeNearTarget();
		stage.idle(20);
		addLayer(stage, 2);
		stage.idle(65);

		Visitor visitor = stage.addVisitor(DoorScenes::createPlayer, -1);
		scene.overlay()
			.showText(60)
			.colored(PonderPalette.GREEN)
			.attachKeyFrame()
			.text("Two layers are tall enough for players")
			.pointAt(stage.doorMiddle.add(0, 1.5, -3))
			.placeNearTarget();
		stage.idle(75);
		stage.remove(visitor);

		addLayer(stage, 3);
		stage.idle(12);
		addLayer(stage, 4);
		stage.idle(15);
		stage.setSpeed(8);
		scene.overlay()
			.showText(80)
			.attachKeyFrame()
			.text("They can be stacked as high as you like, and always turn as one door")
			.pointAt(util.vector()
				.blockSurface(side.above(3), Direction.WEST))
			.placeNearTarget();
		stage.idle(100);
		scene.markAsFinished();
	}

	private static void addLayer(DoorStage stage, int newHeight) {
		stage.scene.world()
			.showSection(stage.layer(newHeight - 1), Direction.DOWN);
		stage.connectLayers(newHeight);
	}

	static void powered(SceneBuilder builder, SceneBuildingUtil util) {
		DoorStage stage =
			new DoorStage(builder, util, "revolving_door_powered", "Carrying people with Revolving Doors");
		var scene = stage.scene;
		Selection shafts = util.select()
			.fromTo(stage.door.above(2), stage.door.above(3));
		showDoor(stage);

		scene.world()
			.showSection(shafts, Direction.DOWN);
		stage.connect(shafts, null);
		stage.idle(15);
		stage.setSpeed(8);
		scene.effects()
			.rotationDirectionIndicator(stage.door.above(2));
		scene.overlay()
			.showText(60)
			.attachKeyFrame()
			.text("Shafts connect above and below the middle of the door")
			.pointAt(util.vector()
				.blockSurface(stage.door.above(2), Direction.WEST))
			.placeNearTarget();
		stage.idle(70);

		Visitor fromNorth = stage.addVisitor(VersionDifferences::createVillager, -1);
		Visitor fromSouth = stage.addVisitor(VersionDifferences::createVillager, 1);
		stage.idleUntilSomeoneCanEnter();
		scene.overlay()
			.showText(90)
			.attachKeyFrame()
			.text("While powered, it carries players, mobs and items to the other side")
			.pointAt(stage.doorMiddle.add(0, 1, -1.5))
			.placeNearTarget();
		stage.walkIn(fromNorth, fromSouth);
		stage.ride(fromNorth, fromSouth);
		stage.walkOut(fromNorth, fromSouth);
		stage.stand(fromNorth);
		stage.stand(fromSouth);
		stage.idle(15);
		stage.remove(fromNorth);
		stage.remove(fromSouth);

		stage.setSpeed(64);
		scene.effects()
			.rotationSpeedIndicator(stage.door.above(2));
		stage.idle(15);
		scene.overlay()
			.showText(90)
			.attachKeyFrame()
			.text("The faster it turns, the farther it throws them out")
			.pointAt(stage.doorMiddle.add(0, 1, -1.5))
			.placeNearTarget();
		for (int i = 0; i < 2; i++) {
			Visitor visitor = stage.addVisitor(VersionDifferences::createVillager, 1);
			stage.idleUntilSomeoneCanEnter();
			stage.walkIn(visitor);
			stage.ride(visitor);
			stage.flyOut(visitor, 0.34);
			stage.stand(visitor);
			stage.idle(15);
			stage.remove(visitor);
		}
		stage.idle(10);
		scene.markAsFinished();
	}

	static void pushed(SceneBuilder builder, SceneBuildingUtil util) {
		DoorStage stage = new DoorStage(builder, util, "revolving_door_pushed",
			"Generating Rotational Force using Revolving Doors");
		var scene = stage.scene;
		BlockPos cogwheel = stage.door.above(2);
		BlockPos millstone = cogwheel.west();
		showDoor(stage);
		// Puts a panel right in front of someone who walks in.
		stage.setAngle(24);

		scene.world()
			.showSection(util.select()
				.position(cogwheel), Direction.DOWN);
		stage.idle(5);
		scene.world()
			.showSection(util.select()
				.position(millstone), Direction.DOWN);
		stage.connect(util.select()
			.position(cogwheel),
			util.select()
				.position(millstone));
		stage.idle(15);

		Visitor visitor = stage.addVisitor(DoorScenes::createPlayer, -1);
		scene.overlay()
			.showText(70)
			.attachKeyFrame()
			.text("Players can also push an unpowered door, by walking into its panels")
			.pointAt(stage.doorMiddle.add(0, 1, -1.5))
			.placeNearTarget();
		stage.idle(40);
		pushThrough(stage, visitor);
		stage.idle(20);

		visitor = stage.addVisitor(DoorScenes::createPlayer, -1);
		scene.overlay()
			.showText(90)
			.colored(PonderPalette.GREEN)
			.attachKeyFrame()
			.text("This turns the connected shafts at 16 RPM, which can power small machines")
			.pointAt(util.vector()
				.blockSurface(millstone, Direction.WEST))
			.placeNearTarget();
		stage.idle(20);
		pushThrough(stage, visitor);

		scene.overlay()
			.showText(60)
			.attachKeyFrame()
			.text("The door stops as soon as nobody is pushing")
			.pointAt(stage.doorMiddle.add(0, 1, -1.5))
			.placeNearTarget();
		stage.idle(75);
		scene.markAsFinished();
	}

	private static void pushThrough(DoorStage stage, Visitor visitor) {
		stage.walkIn(visitor);
		stage.setSpeed(16);
		stage.scene.effects()
			.rotationSpeedIndicator(stage.door.above(2));
		stage.ride(visitor);
		// The real door also turns on for a moment. This is a half turn in total, so the next one can push right away.
		stage.stopIn(6);
		stage.walkOut(visitor);
		stage.stand(visitor);
		stage.idle(10);
		stage.remove(visitor);
	}

	static void redstone(SceneBuilder builder, SceneBuildingUtil util) {
		DoorStage stage =
			new DoorStage(builder, util, "revolving_door_redstone", "Using Redstone with Revolving Doors");
		var scene = stage.scene;
		Selection shafts = util.select()
			.fromTo(stage.door.above(2), stage.door.above(3));
		BlockPos comparator = stage.door.west(2);
		BlockPos lamp = stage.door.west(3);
		BlockPos lever = stage.door.offset(-2, 0, 1);
		showDoor(stage);
		scene.world()
			.showSection(shafts, Direction.DOWN);
		stage.connect(shafts, null);
		stage.idle(10);
		stage.setSpeed(8);

		Selection counter = util.select()
			.fromTo(comparator, lamp);
		scene.world()
			.showSection(counter, Direction.EAST);
		stage.connectComparator(counter);
		stage.idle(15);
		scene.overlay()
			.showText(100)
			.attachKeyFrame()
			.text("Comparators give a short pulse every quarter turn")
			// The text goes below this point, so that people can see the lamp blink.
			.pointAt(util.vector()
				.blockSurface(lamp, Direction.DOWN))
			.placeNearTarget();
		stage.idle(125);

		scene.world()
			.showSection(util.select()
				.position(lever), Direction.DOWN);
		Visitor visitor = stage.addVisitor(VersionDifferences::createVillager, -1);
		stage.idleUntilSomeoneCanEnter();
		stage.walkIn(visitor);
		stage.ride(90, visitor);
		stage.stand(visitor);

		scene.world()
			.toggleRedstonePower(util.select()
				.position(lever));
		scene.effects()
			.indicateRedstone(lever);
		stage.setLocked(true);
		scene.overlay()
			.showText(70)
			.colored(PonderPalette.RED)
			.attachKeyFrame()
			.text("A Redstone signal next to any layer locks the whole door")
			.pointAt(util.vector()
				.topOf(lever))
			.placeNearTarget();
		stage.idle(85);
		scene.overlay()
			.showText(70)
			.attachKeyFrame()
			.text("Anyone who is exactly halfway through is trapped until it unlocks")
			.pointAt(stage.doorMiddle.add(-1, 1, 0))
			.placeNearTarget();
		stage.idle(85);

		scene.world()
			.toggleRedstonePower(util.select()
				.position(lever));
		scene.effects()
			.indicateRedstone(lever);
		stage.setLocked(false);
		stage.ride(60, visitor);
		stage.walkOut(visitor);
		stage.stand(visitor);
		stage.idle(20);
		scene.markAsFinished();
	}

	/** All scenes but the first start with a finished door that is two layers tall. */
	private static void showDoor(DoorStage stage) {
		stage.connectLayers(2);
		stage.idle(5);
		for (int layer = 0; layer < 2; layer++) {
			stage.idle(5);
			stage.scene.world()
				.showSection(stage.layer(layer), Direction.DOWN);
		}
		stage.idle(15);
	}

	/** Looks like whoever is watching. */
	private static Entity createPlayer(Level level) {
		return new RemotePlayer(WrappedClientLevel.of(level), Minecraft.getInstance().player.getGameProfile()) {

			/** Names are not shown above anyone who is being ridden, and this one shouldn't have a name above it. */
			@Override
			public boolean isVehicle() {
				return true;
			}
		};
	}
}
