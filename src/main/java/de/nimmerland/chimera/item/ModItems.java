/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.item;

import de.nimmerland.chimera.Chimera;
import net.minecraft.world.item.CreativeModeTabs;
import de.nimmerland.chimera.block.ModBlocks;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** NeoForge port: items go through a DeferredRegister (registries are frozen after loading). */
public class ModItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Chimera.MOD_ID);

    // Chimera: reusable portable Lab (fusions cost Poke dollars, not injectors), so one per stack
    public static final DeferredItem<Item> FUSION_INJECTOR =
            ITEMS.register(ModItemIds.FUSION_INJECTOR.location().getPath(),
                    () -> new FusionInjectorItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final DeferredItem<Item> CHIMERA_LAB = ITEMS.register("chimera_lab",
            () -> new ChimeraTooltipBlockItem(ModBlocks.CHIMERA_LAB.get(),
                    new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final DeferredItem<Item> HELIX_CORE = ITEMS.register("helix_core",
            () -> new Item(new Item.Properties().rarity(Rarity.RARE)));

    public static final DeferredItem<Item> CHIMERA_BALL = ITEMS.register("chimera_ball", ChimeraBall::createItem);

    public static void initialize(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
                event.accept(CHIMERA_LAB.get());
            }
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                event.accept(FUSION_INJECTOR.get());
                event.accept(CHIMERA_BALL.get());
            }
            if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
                event.accept(HELIX_CORE.get());
            }
        });
    }
}
