package dev.createrevolvingdoors.network;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The only message this mod sends: "I'm walking into this door's panels". */
public final class DoorNetwork {

	private record PushPacket(BlockPos door, boolean forward) implements CustomPacketPayload {
		static final Type<PushPacket> TYPE = new Type<>(CreateRevolvingDoors.id("push_door"));
		static final StreamCodec<RegistryFriendlyByteBuf, PushPacket> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC,
			PushPacket::door, ByteBufCodecs.BOOL, PushPacket::forward, PushPacket::new);

		@Override
		public Type<PushPacket> type() {
			return TYPE;
		}
	}

	private DoorNetwork() {}

	/** Sent by a player's game every few ticks while they push. */
	public static void sendPush(BlockPos door, boolean forward) {
		ClientPlayNetworking.send(new PushPacket(door, forward));
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay()
			.register(PushPacket.TYPE, PushPacket.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(PushPacket.TYPE,
			(packet, context) -> RevolvingDoorBlockEntity.pushFrom(context.player(), packet.door(), packet.forward()));
	}
}
