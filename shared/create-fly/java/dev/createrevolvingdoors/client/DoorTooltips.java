package dev.createrevolvingdoors.client;

import com.zurrtum.create.client.foundation.item.ItemDescription;
import com.zurrtum.create.client.foundation.item.KineticStats;
import com.zurrtum.create.client.foundation.item.TooltipModifier;

import dev.createrevolvingdoors.ModContent;
import dev.createrevolvingdoors.client.ponder.DoorPonderPlugin;
import com.zurrtum.create.client.catnip.lang.FontHelper.Palette;
import com.zurrtum.create.client.ponder.foundation.PonderIndex;
import net.minecraft.world.item.Item;

/** What you see when you hold a key while pointing at the item. */
public final class DoorTooltips {

	private DoorTooltips() {}

	public static void register() {
		// "Hold Shift for Summary". The texts are in the language file, next to the item's name.
		Item item = ModContent.REVOLVING_DOOR_ITEM.get();
		TooltipModifier.REGISTRY.register(item, new ItemDescription.Modifier(item, Palette.STANDARD_CREATE)
			.andThen(TooltipModifier.mapNull(KineticStats.create(item))));

		// "Hold W to Ponder"
		PonderIndex.addPlugin(new DoorPonderPlugin());
	}
}
