/*
 * NIMM Chimera. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import java.util.List;

/**
 * A block item with a "Pokemon Fusion Machine" line: EMI and JEI search tooltips by default, so typing "fusion"
 * finds it (it is also in the item tag nimm_chimera:fusion, "#fusion" in EMI).
 */
public class ChimeraTooltipBlockItem extends BlockItem {

    public ChimeraTooltipBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip2").withStyle(ChatFormatting.GRAY));
    }
}
