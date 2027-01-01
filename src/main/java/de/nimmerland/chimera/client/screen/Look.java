/*
 * NIMM Chimera - follows the look the player picked in NIMM Core. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.screen;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * NIMM Core recolours what our screens draw through GuiGraphics when a player uses its Storybook look. Shapes that go
 * to the graphics card directly, like those of {@link Holo}, ask here. Without NIMM Core the colours stay as they are.
 */
final class Look {

    private static final MethodHandle FILL = find();

    private Look() {
    }

    private static MethodHandle find() {
        try {
            return MethodHandles.publicLookup().findStatic(Class.forName("land.nimmerland.windows.Storybook"), "fill",
                    MethodType.methodType(int.class, int.class, int.class, int.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    /** The colour of an area. */
    static int area(int color) {
        return ask(color, 9);
    }

    /** The colour of a line. */
    static int line(int color) {
        return ask(color, 1);
    }

    private static int ask(int color, int size) {
        if (FILL == null) {
            return color;
        }
        try {
            return (int) FILL.invokeExact(color, size, size);
        } catch (Throwable e) {
            return color;
        }
    }
}
