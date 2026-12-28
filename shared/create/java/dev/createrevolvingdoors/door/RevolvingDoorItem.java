package dev.createrevolvingdoors.door;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Places one layer. Used on any part of a door, it puts that layer on top, so you don't have to aim for the middle. */
public class RevolvingDoorItem extends BlockItem {

	public RevolvingDoorItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos middle = RevolvingDoorBlock.findMiddle(level, context.getClickedPos());
		if (middle == null)
			return super.useOn(context);
		BlockPos newLayer = RevolvingDoorBlock.findTop(level, middle)
			.above();
		return place(BlockPlaceContext.at(new BlockPlaceContext(context), newLayer, Direction.UP));
	}

	@Override
	public InteractionResult place(BlockPlaceContext context) {
		InteractionResult result = super.place(context);
		Player player = context.getPlayer();
		if (result == InteractionResult.FAIL && player != null && context.getLevel().isClientSide)
			player.displayClientMessage(Component.translatable("create_revolving_doors.not_enough_space")
				.withStyle(ChatFormatting.RED), true);
		return result;
	}

	/** The game only checks whether someone is standing in the middle block, so check the other 8 too. */
	@Override
	protected boolean canPlace(BlockPlaceContext context, BlockState state) {
		if (!super.canPlace(context, state))
			return false;
		Level level = context.getLevel();
		for (BlockPos offset : DoorShape.PART_OFFSETS) {
			BlockPos pos = context.getClickedPos()
				.offset(offset);
			BlockState part = RevolvingDoorPartBlock.stateFor(level, pos, offset, state.getValue(RevolvingDoorBlock.PASSAGE));
			if (!level.isUnobstructed(part, pos, CollisionContext.empty()))
				return false;
		}
		return true;
	}
}
