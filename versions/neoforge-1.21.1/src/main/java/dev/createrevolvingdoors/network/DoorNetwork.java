package dev.createrevolvingdoors.network;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The only message this mod sends: "I'm walking into this door's panels". */
public final class DoorNetwork {

	private DoorNetwork() {}

	/** Sent by a player's game every few ticks while they push. */
	public static void sendPush(BlockPos door, boolean forward) {
		PacketDistributor.sendToServer(new Push(door, forward));
	}

	public static void register(RegisterPayloadHandlersEvent event) {
		event.registrar("1")
			.playToServer(Push.TYPE, Push.STREAM_CODEC, (push, context) -> RevolvingDoorBlockEntity
				.pushFrom(context.player(), push.door, push.forward));
	}

	private record Push(BlockPos door, boolean forward) implements CustomPacketPayload {

		static final Type<Push> TYPE = new Type<>(CreateRevolvingDoors.id("push_door"));

		static final StreamCodec<RegistryFriendlyByteBuf, Push> STREAM_CODEC =
			StreamCodec.composite(BlockPos.STREAM_CODEC, Push::door, ByteBufCodecs.BOOL, Push::forward, Push::new);

		@Override
		public Type<Push> type() {
			return TYPE;
		}
	}
}
