/*
 * NIMM Chimera - Create hook. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.compat;

import com.simibubi.create.api.contraption.BlockMovementChecks;
import de.nimmerland.chimera.block.ChimeraLabBlock;

/**
 * Tells Create which Lab parts hold together. Create has this built in for beds and doors only, and there is no block
 * tag for it. Create Aeronautics' Physics Assembler asks the same question for every block next to one it picks up, so
 * touching any part takes all six. Only asked while something is being assembled; nothing ticks.
 *
 * Only load this class when Create is installed.
 */
public final class CreateCompat {

    private CreateCompat() {
    }

    /** At common setup (client and server). */
    public static void register() {
        BlockMovementChecks.registerAttachedCheck((state, level, pos, side) ->
                state.getBlock() instanceof ChimeraLabBlock && ChimeraLabBlock.joins(level, pos, state, side)
                        ? BlockMovementChecks.CheckResult.SUCCESS : BlockMovementChecks.CheckResult.PASS);
    }
}
