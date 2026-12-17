/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.item;

import de.nimmerland.chimera.Chimera;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** NeoForge port: items go through a DeferredRegister (registries are frozen after loading). */
public class ModItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Chimera.MOD_ID);

    public static final DeferredItem<Item> FUSION_INJECTOR =
            ITEMS.register(ModItemIds.FUSION_INJECTOR.location().getPath(), () -> new FusionInjectorItem(new Item.Properties()));

    public static void initialize(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
                event.accept(FUSION_INJECTOR.get());
            }
        });
    }
}
