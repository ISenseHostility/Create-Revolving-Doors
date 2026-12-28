package dev.createrevolvingdoors.network;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** The only message this mod sends: "I'm walking into this door's panels". */
public final class DoorNetwork {

	private static final ResourceLocation PUSH = CreateRevolvingDoors.id("push_door");

	private DoorNetwork() {}

	/** Sent by a player's game every few ticks while they push. */
	public static void sendPush(BlockPos door, boolean forward) {
		FriendlyByteBuf buffer = PacketByteBufs.create();
		buffer.writeBlockPos(door);
		buffer.writeBoolean(forward);
		ClientPlayNetworking.send(PUSH, buffer);
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(PUSH, (server, player, handler, buffer, responses) -> {
			BlockPos door = buffer.readBlockPos();
			boolean forward = buffer.readBoolean();
			server.execute(() -> RevolvingDoorBlockEntity.pushFrom(player, door, forward));
		});
	}
}
