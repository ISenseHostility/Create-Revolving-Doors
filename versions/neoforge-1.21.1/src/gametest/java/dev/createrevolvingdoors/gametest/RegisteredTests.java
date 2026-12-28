package dev.createrevolvingdoors.gametest;

import java.util.Collection;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.neoforge.gametest.GameTestHolder;

/** Hands the tests to the game. */
@GameTestHolder(CreateRevolvingDoors.ID)
public class RegisteredTests {

	@GameTestGenerator
	public static Collection<TestFunction> all() {
		return RevolvingDoorTests.all();
	}
}
