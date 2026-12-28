package dev.createrevolvingdoors.client;

import dev.createrevolvingdoors.ModContent;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

/** Only loaded in the game itself, never on a dedicated server. */
public class CreateRevolvingDoorsClient implements ClientModInitializer {

	@Override
	public void onInitializeClient() {
		RevolvingDoorRenderer.init();
		BlockEntityRenderers.register(ModContent.REVOLVING_DOOR_BE.get(), RevolvingDoorRenderer::new);
		// Without this the glass would be solid.
		BlockRenderLayerMap.INSTANCE.putBlock(ModContent.REVOLVING_DOOR.get(), RenderType.translucent());
		DoorTooltips.register();
	}
}
