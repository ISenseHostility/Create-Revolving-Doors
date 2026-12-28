package dev.createrevolvingdoors.network;

import dev.createrevolvingdoors.CreateRevolvingDoors;
import dev.createrevolvingdoors.door.RevolvingDoorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** The only message this mod sends: "I'm walking into this door's panels". */
public final class DoorNetwork {

	private static final String VERSION = "1";
	private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(CreateRevolvingDoors.id("main"),
		() -> VERSION, VERSION::equals, VERSION::equals);

	private DoorNetwork() {}

	/** Sent by a player's game every few ticks while they push. */
	public static void sendPush(BlockPos door, boolean forward) {
		CHANNEL.sendToServer(new Push(door, forward));
	}

	public static void register() {
		CHANNEL.messageBuilder(Push.class, 0, NetworkDirection.PLAY_TO_SERVER)
			.encoder(Push::write)
			.decoder(Push::new)
			.consumerMainThread((push, context) -> {
				ServerPlayer player = context.get()
					.getSender();
				if (player != null)
					RevolvingDoorBlockEntity.pushFrom(player, push.door, push.forward);
			})
			.add();
	}

	private record Push(BlockPos door, boolean forward) {

		Push(FriendlyByteBuf buffer) {
			this(buffer.readBlockPos(), buffer.readBoolean());
		}

		void write(FriendlyByteBuf buffer) {
			buffer.writeBlockPos(door);
			buffer.writeBoolean(forward);
		}
	}
}
