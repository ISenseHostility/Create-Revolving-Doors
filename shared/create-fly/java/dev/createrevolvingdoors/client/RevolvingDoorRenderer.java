package dev.createrevolvingdoors.client;

import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.catnip.render.CachedBuffers;
import com.zurrtum.create.client.catnip.render.SuperByteBufferRenderState;
import com.zurrtum.create.client.flywheel.lib.model.baked.PartialModel;
import com.zurrtum.create.client.foundation.blockEntity.renderer.SmartBlockEntityRenderer;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Draws the turning part of one layer. The walls and roof don't move, so they are an ordinary block model. */
public class RevolvingDoorRenderer
	implements BlockEntityRenderer<RevolvingDoorBlockEntity, RevolvingDoorRenderer.RenderState> {

	private static final PartialModel SINGLE = panels("single");
	private static final PartialModel BOTTOM = panels("bottom");
	private static final PartialModel MIDDLE = panels("middle");
	private static final PartialModel TOP = panels("top");

	/** Everything that is needed to draw the door. The game draws later, when the door itself may have moved on. */
	public static class RenderState extends BlockEntityRenderState {
		private float angle;
		private @Nullable SuperByteBufferRenderState panels;
	}

	public RevolvingDoorRenderer(BlockEntityRendererProvider.Context context) {}

	static void init() {}

	private static PartialModel panels(String layer) {
		return PartialModel.of(CreateRevolvingDoors.id("block/revolving_door/panels_" + layer));
	}

	private static PartialModel panelsFor(BlockState state) {
		if (state.getValue(RevolvingDoorBlock.BOTTOM))
			return state.getValue(RevolvingDoorBlock.TOP) ? SINGLE : BOTTOM;
		return state.getValue(RevolvingDoorBlock.TOP) ? TOP : MIDDLE;
	}

	@Override
	public RenderState createRenderState() {
		return new RenderState();
	}

	@Override
	public void extractRenderState(RevolvingDoorBlockEntity door, RenderState state, float partialTicks, Vec3 camera,
		@Nullable CrumblingOverlay crumbling) {
		Level level = SmartBlockEntityRenderer.extractBase(door, state, crumbling);
		state.angle = (float) Math.toRadians(door.getAngle(partialTicks));
		BlockState block = door.getBlockState();
		state.panels = CachedBuffers.partial(panelsFor(block), block)
			.cardinalLighting(level)
			.light(state.lightCoords)
			.extractRenderState();
	}

	@Override
	public void submit(RenderState state, PoseStack ms, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.panels == null)
			return;
		ms.pushPose();
		ms.rotateAround(new Quaternionf().rotationY(state.angle), 0.5f, 0.5f, 0.5f);
		state.panels.submit(ms, collector);
		ms.popPose();
	}
}
