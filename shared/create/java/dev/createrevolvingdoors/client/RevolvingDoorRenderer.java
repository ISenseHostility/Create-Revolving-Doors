package dev.createrevolvingdoors.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import dev.createrevolvingdoors.door.RevolvingDoorBlock;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Draws the turning part of one layer. The walls and roof don't move, so they are an ordinary block model. */
public class RevolvingDoorRenderer extends SafeBlockEntityRenderer<RevolvingDoorBlockEntity> {

	private static final PartialModel SINGLE = panels("single");
	private static final PartialModel BOTTOM = panels("bottom");
	private static final PartialModel MIDDLE = panels("middle");
	private static final PartialModel TOP = panels("top");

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
	protected void renderSafe(RevolvingDoorBlockEntity door, float partialTicks, PoseStack ms, MultiBufferSource buffer,
		int light, int overlay) {
		BlockState state = door.getBlockState();
		CachedBuffers.partial(panelsFor(state), state)
			.light(light)
			.rotateCentered((float) Math.toRadians(door.getAngle(partialTicks)), Direction.UP)
			.renderInto(ms, buffer.getBuffer(RenderType.translucent()));
	}
}
