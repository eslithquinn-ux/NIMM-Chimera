/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.client.screen;

import de.nimmerland.chimera.client.CobblemonCompat;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.VaryingModelRepository;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.RenderablePokemon;
import com.cobblemon.mod.common.util.math.QuaternionUtilsKt;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.io.IOException;

/**
 * Visor 3D de un Pokémon dentro de una pantalla (lo usan el visor de fusiones y el inspector de especies): encuadrado
 * solo. Es (2026-12-31): it only turns while the left button is held, exactly the way the mouse goes, and the wheel
 * zooms to the spot under the mouse. The right button moves it.
 *
 * Cobblemon coloca los modelos de los menús con unos valores de retrato de cada especie (profileTranslation/Scale),
 * pensados para su cuadrito del resumen: en una caja grande el modelo salía cortado por arriba. Con
 * ProfileTransformType.NONE no los usa (solo escala x20, gira y pinta), y lo colocamos aquí con la caja real del
 * modelo que se pinta (el del cuerpo, si es cabeza sobre cuerpo). Se pinta a través de CobblemonCompat: la llamada es
 * distinta en Cobblemon 1.7.3.
 */
final class ModelViewport {

    // Parte de la caja que ocupa el modelo, y la escala que aplica drawProfilePokemon por su cuenta
    private static final float FIT = 0.85F;
    private static final float PROFILE_SCALE = 20F;
    private static final int MODEL_LIGHT = 15;
    /** Side of the small picture that shows where a model really is (see look). */
    private static final int LOOK = 256;
    /** How much wider than its box a model on a platform may be. */
    private static final float SPARE = 1.12F;
    private static final float MIN_ZOOM = 0.25F;
    private static final float MAX_ZOOM = 5F;
    private static final float YAW = 30;
    private static final float PITCH = 13;

    // Cámara: giro, zoom y desplazamiento (píxeles)
    /** Chimera Lab screen: it draws its own rounded glass box, so no grey frame here. */
    private boolean frame = true;
    /** How much of the box the model fills. */
    private float fit = FIT;
    /** Chimera Lab: the feet always touch the same height (the platform), however low or tall the model is. */
    private boolean standing;
    private final Quaternionf turn = start();
    private float zoom = 1;
    private float panX;
    private float panY;
    /** Si se está arrastrando el modelo (con qué botón). */
    private int dragButton = -1;
    /** Where the model was drawn last, for the mouse: middle of the box, its side, and the model's radius in pixels. */
    private float middleX;
    private float middleY;
    private int side = 1;
    private float radius = 1;
    /** Encuadre (ver measure): de qué modelo es, centro del modelo y radio que ocupa, en bloques. */
    private String fitKey;
    private Vector3f fitCenter = new Vector3f();
    private float fitRadius = 1;
    /** Half the height that can be seen from the starting camera, in blocks. */
    private float fitHeight = 1;

    /**
     * Pinta el modelo en la caja cuadrada (x, y, lado box).
     *
     * @param fitExtra lo que, además del modelo, cambia su encuadre (los modos de /fusionvisual en el visor)
     * @param before   se ejecuta justo antes de pintar el modelo, con la caja ya recortada; puede ser null
     * @param after    justo después, aún recortado (para dibujar encima); puede ser null
     */
    ModelViewport withoutFrame() {
        frame = false;
        return this;
    }

    /** Chimera Lab: stands on the lower edge of the part of the box that it may fill. */
    ModelViewport standing(float value) {
        fit = value;
        standing = true;
        return this;
    }

    void render(GuiGraphics graphics, RenderablePokemon model, FloatingState state, String fitExtra, int x, int y,
                int box, float partialTick, Runnable before, Runnable after) {
        render(graphics, model, state, fitExtra, x, y, box, partialTick, before, after, false);
    }

    /**
     * @param silhouette pintarlo todo negro ("¿Quién es ese Pokémon?"): una fusión sin descubrir. Es el color por el
     *                   que Cobblemon multiplica la textura, así que vale también para lo que pega el graft
     */
    void render(GuiGraphics graphics, RenderablePokemon model, FloatingState state, String fitExtra, int x, int y,
                int box, float partialTick, Runnable before, Runnable after, boolean silhouette) {
        state.setCurrentAspects(model.getAspects());
        if (frame) {
            graphics.fill(x - 1, y - 1, x + box + 1, y + box + 1, Holo.EDGE);
            graphics.fill(x, y, x + box, y + box, Holo.WELL);
        }
        graphics.flush();
        measure(model, state, fitExtra);

        Quaternionf rotation = new Quaternionf(turn);
        // Píxeles por bloque para que el modelo quepa; drawProfilePokemon escala además x20 (el "20F" de abajo)
        float pixels = box * fit / (2 * fitRadius) * zoom;
        middleX = x + box / 2F;
        middleY = y + box / 2F + (standing ? box * fit / 2 * (1 - fitHeight / fitRadius) : 0);
        side = box;
        radius = pixels * fitRadius;
        // El centro del modelo, ya girado, en el centro de la caja
        Vector3f center = rotation.transform(new Vector3f(fitCenter));

        // Lo que se salga de la caja no se pinta
        int spare = standing ? Math.round(box * (SPARE - 1) / 2) : 0;
        graphics.enableScissor(x - spare, y, x + box + spare, y + box);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(middleX + panX, middleY + panY, 0);
        float scale = pixels / PROFILE_SCALE;
        pose.scale(scale, scale, scale);
        pose.translate(-center.x * PROFILE_SCALE, -center.y * PROFILE_SCALE, -center.z * PROFILE_SCALE);
        try {
            if (before != null) {
                before.run();
            }
            float shade = silhouette ? 0F : 1F;
            CobblemonCompat.drawProfilePokemon(model, pose, rotation, PoseType.PROFILE, state, partialTick,
                    PROFILE_SCALE, shade, shade, shade, 1F, MODEL_LIGHT);
        } finally {
            // Pase lo que pase: "after" deshace lo de "before" (el inspector apaga la inspección)
            pose.popPose();
            if (after != null) {
                after.run();
            }
            graphics.disableScissor();
        }
    }

    /**
     * Pinta el modelo libre, sin marco ni recorte (para la animación de fusión): centrado en (centerX, centerY) y
     * ocupando size píxeles, girado yaw grados sobre la vertical.
     */
    void renderAt(GuiGraphics graphics, RenderablePokemon model, FloatingState state, float centerX, float centerY,
                  float size, float yaw, float partialTick) {
        state.setCurrentAspects(model.getAspects());
        graphics.flush();
        measure(model, state, "");
        Quaternionf rotation = QuaternionUtilsKt.fromEulerXYZDegrees(new Quaternionf(), new Vector3f(PITCH, yaw, 0F));
        draw(graphics.pose(), model, state, rotation, centerX, centerY, size / (2 * fitRadius), false, partialTick);
    }

    /**
     * Guarda en un PNG cuadrado de size píxeles, con el fondo transparente, el modelo tal como se ve ahora en la caja
     * de lado box (mismo giro, zoom y desplazamiento): para portadas de vídeos y redes.
     *
     * No se puede leer la pantalla (llevaría el fondo y el resto de la interfaz): se pinta en una imagen aparte de la
     * tarjeta gráfica (TextureTarget) que empieza transparente, se copia a memoria y se guarda. Hay que llamarlo
     * mientras se pinta la pantalla, con la matriz de la interfaz puesta: solo se cambia la proyección, al tamaño de la
     * imagen, y se deja todo como estaba al acabar.
     */
    void export(RenderablePokemon model, FloatingState state, String fitExtra, int box, int size, boolean silhouette,
                float partialTick, File file) throws IOException {
        state.setCurrentAspects(model.getAspects());
        measure(model, state, fitExtra);
        Minecraft minecraft = Minecraft.getInstance();
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        TextureTarget target = new TextureTarget(size, size, true, Minecraft.ON_OSX);
        try {
            target.setClearColor(0F, 0F, 0F, 0F);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            // Como la de la interfaz (GameRenderer), pero del tamaño de la imagen
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, size, size, 0F, 1000F, 21000F),
                    VertexSorting.ORTHOGRAPHIC_Z);
            // La caja del visor pasa a medir size: lo que se movió con el ratón se agranda igual
            float ratio = size / (float) box;
            draw(new PoseStack(), model, state, new Quaternionf(turn), size / 2F + panX * ratio, size / 2F + panY * ratio,
                    size * FIT / (2 * fitRadius) * zoom, silhouette, partialTick);
            try (NativeImage image = new NativeImage(size, size, false)) {
                RenderSystem.bindTexture(target.getColorTextureId());
                // false: conservar la transparencia (las capturas de Minecraft la quitan)
                image.downloadTexture(0, false);
                // La tarjeta gráfica guarda las filas de abajo arriba
                image.flipY();
                image.writeToFile(file);
            }
        } finally {
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            target.destroyBuffers();
            minecraft.getMainRenderTarget().bindWrite(true);
        }
    }

    /** Pinta el modelo centrado en (centerX, centerY) a pixels píxeles por bloque (sin marco ni recorte). */
    private void draw(PoseStack pose, RenderablePokemon model, FloatingState state, Quaternionf rotation,
                      float centerX, float centerY, float pixels, boolean silhouette, float partialTick) {
        Vector3f center = rotation.transform(new Vector3f(fitCenter));
        pose.pushPose();
        pose.translate(centerX, centerY, 0);
        float scale = pixels / PROFILE_SCALE;
        pose.scale(scale, scale, scale);
        pose.translate(-center.x * PROFILE_SCALE, -center.y * PROFILE_SCALE, -center.z * PROFILE_SCALE);
        try {
            float shade = silhouette ? 0F : 1F;
            CobblemonCompat.drawProfilePokemon(model, pose, rotation, PoseType.PROFILE, state, partialTick,
                    PROFILE_SCALE, shade, shade, shade, 1F, MODEL_LIGHT);
        } finally {
            pose.popPose();
        }
    }

    private static Quaternionf start() {
        return QuaternionUtilsKt.fromEulerXYZDegrees(new Quaternionf(), new Vector3f(PITCH, YAW, 0F));
    }

    /**
     * Mide el modelo que se va a pintar (su caja con todos sus cubos, en bloques) cuando cambia el modelo o un modo.
     * Solo entonces: medido en cada fotograma, el encuadre bailaría con las animaciones.
     */
    private void measure(RenderablePokemon model, FloatingState state, String fitExtra) {
        String key = model.getSpecies().getResourceIdentifier() + "|" + model.getAspects() + "|" + fitExtra;
        if (key.equals(fitKey)) {
            return;
        }
        fitKey = key;
        fitCenter = new Vector3f();
        fitRadius = 1;
        fitHeight = 1;
        // El mismo que pedirá drawProfilePokemon (con cabeza sobre cuerpo, el del cuerpo: ver VaryingModelRepositoryMixin)
        PosableModel poser = VaryingModelRepository.INSTANCE.getPoser(model.getSpecies().getResourceIdentifier(), state);
        if (!((Object) poser.getRootPart() instanceof ModelPart root)) {
            return;
        }
        float[] box = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE,
                -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        root.visit(new PoseStack(), (cubePose, path, index, cube) -> {
            for (int corner = 0; corner < 8; corner++) {
                // Los cubos van en píxeles de modelo (1/16 de bloque)
                Vector3f point = cubePose.pose().transformPosition(new Vector3f(
                        ((corner & 1) == 0 ? cube.minX : cube.maxX) / 16F,
                        ((corner & 2) == 0 ? cube.minY : cube.maxY) / 16F,
                        ((corner & 4) == 0 ? cube.minZ : cube.maxZ) / 16F));
                for (int axis = 0; axis < 3; axis++) {
                    box[axis] = Math.min(box[axis], point.get(axis));
                    box[axis + 3] = Math.max(box[axis + 3], point.get(axis));
                }
            }
        });
        if (box[0] > box[3]) {
            return;
        }
        fitCenter.set((box[0] + box[3]) / 2F, (box[1] + box[4]) / 2F, (box[2] + box[5]) / 2F);
        // Radio que cabe girando sobre la vertical: el alto, o la diagonal de la planta
        float halfX = (box[3] - box[0]) / 2F;
        float halfY = (box[4] - box[1]) / 2F;
        float halfZ = (box[5] - box[2]) / 2F;
        fitRadius = Math.max(0.05F, Math.max(halfY, (float) Math.sqrt(halfX * halfX + halfZ * halfZ)));
        fitHeight = fitRadius;
        look(model, state);
    }

    /**
     * Es (2027-01-01): "i want all pokemon perfectly centered based on their model and size". The box of all cubes
     * (above) also counts hidden parts, see-through texture and the pose the model was built in, so a Charizard stood
     * left of the middle. So the model is drawn twice into a small picture, from the front and from the side, and the
     * painted pixels say where it really is. Only when the model changes, never every frame.
     */
    private void look(RenderablePokemon model, FloatingState state) {
        Quaternionf front = start();
        Quaternionf side = QuaternionUtilsKt.fromEulerXYZDegrees(new Quaternionf(), new Vector3f(PITCH, YAW + 90, 0F));
        seen(model, state, front); // the first drawing only brings the model into its pose
        float[] a = null;
        float[] b = null;
        for (int i = 0; i < 3; i++) {
            a = seen(model, state, front);
            b = seen(model, state, side);
            if (a == null || b == null) {
                return; // nothing painted: the box of the cubes has to do
            }
            if (a[4] == 0 && b[4] == 0) {
                break;
            }
            fitRadius *= 2; // it reaches out of the picture: look again from further away
        }
        // Three lengths along three directions give the point: across and down in front, across from the side
        Vector3f across = front.conjugate(new Quaternionf()).transform(new Vector3f(1, 0, 0));
        Vector3f down = front.conjugate(new Quaternionf()).transform(new Vector3f(0, 1, 0));
        Vector3f deep = side.conjugate(new Quaternionf()).transform(new Vector3f(1, 0, 0));
        Vector3f move = new Vector3f(a[5], (a[1] + a[3]) / 2, b[5]);
        new Matrix3f(across, down, deep).transpose().invert().transform(move);
        fitCenter.add(move);
        fitHeight = Math.max(0.02F, (a[3] - a[1]) / 2);
        float width = Math.max(a[2] - a[5], a[5] - a[0]);
        float depth = Math.max(b[2] - b[5], b[5] - b[0]);
        // On the platform the side only shows after turning, and there is a little room left and right
        fitRadius = Math.max(fitHeight, standing ? Math.max(width / SPARE, depth * 0.7F) : Math.max(width, depth));
    }

    /** First and last line that holds more than a stray spark (the tip of a flame must not push the model aside). */
    private static int[] ends(int[] lines) {
        int most = 0;
        for (int n : lines) {
            most = Math.max(most, n);
        }
        int enough = Math.max(1, most / 30);
        int first = -1;
        int last = -1;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i] >= enough) {
                first = first < 0 ? i : first;
                last = i;
            }
        }
        return first < 0 ? null : new int[] {first, last};
    }

    /**
     * Left, top, right and bottom of what is painted, in blocks from fitCenter, then 1 if it touches the edge, and last
     * the middle of the body from left to right.
     */
    private float[] seen(RenderablePokemon model, FloatingState state, Quaternionf rotation) {
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        TextureTarget target = new TextureTarget(LOOK, LOOK, true, Minecraft.ON_OSX);
        try {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            target.setClearColor(0F, 0F, 0F, 0F);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0F, LOOK, LOOK, 0F, 1000F, 21000F),
                    VertexSorting.ORTHOGRAPHIC_Z);
            float pixels = LOOK * 0.9F / (2 * fitRadius);
            draw(new PoseStack(), model, state, new Quaternionf(rotation) /* Cobblemon turns it around */, LOOK / 2F, LOOK / 2F, pixels, false, 0F);
            int[] columns = new int[LOOK];
            int[] rows = new int[LOOK];
            try (NativeImage image = new NativeImage(LOOK, LOOK, false)) {
                RenderSystem.bindTexture(target.getColorTextureId());
                image.downloadTexture(0, false);
                for (int py = 0; py < LOOK; py++) {
                    for (int px = 0; px < LOOK; px++) {
                        if ((image.getPixelRGBA(px, LOOK - 1 - py) >>> 24) > 40) {
                            columns[px]++;
                            rows[py]++;
                        }
                    }
                }
            }
            int[] wide = ends(columns);
            int[] high = ends(rows);
            if (wide == null || high == null) {
                return null;
            }
            // The body counts more than a thin tail or a wing tip: every column by the square of what is painted in it
            double sum = 0;
            double weight = 0;
            for (int px = wide[0]; px <= wide[1]; px++) {
                double w = (double) columns[px] * columns[px];
                sum += w * (px + 0.5);
                weight += w;
            }
            boolean edge = wide[0] == 0 || high[0] == 0 || wide[1] == LOOK - 1 || high[1] == LOOK - 1;
            return new float[] {(wide[0] - LOOK / 2F) / pixels, (high[0] - LOOK / 2F) / pixels,
                    (wide[1] + 1 - LOOK / 2F) / pixels, (high[1] + 1 - LOOK / 2F) / pixels, edge ? 1 : 0,
                    (float) (sum / weight - LOOK / 2F) / pixels};
        } finally {
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            target.destroyBuffers();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            if (scissor) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            }
        }
    }

    // ---- Ratón ----

    /** Se ha pulsado un botón del ratón fuera de los botones y cuadros de texto: empieza a arrastrar. */
    void press(int button) {
        dragButton = button;
    }

    void release() {
        dragButton = -1;
    }

    /** Arrastrar: true si lo ha usado el visor. */
    boolean drag(double dragX, double dragY) {
        if (dragButton == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            // Like a ball under the mouse: around the axis across the way it went, so its front goes along with it
            float way = (float) Math.sqrt(dragX * dragX + dragY * dragY);
            if (way > 0) {
                turn.premul(new Quaternionf().rotationAxis(way / radius, (float) dragY / way, (float) -dragX / way, 0F))
                        .normalize();
            }
            return true;
        }
        if (dragButton == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            panX += (float) dragX;
            panY += (float) dragY;
            return true;
        }
        return false;
    }

    /** What is under the mouse stays there. On the way back out the model returns to the middle. */
    void scroll(double mouseX, double mouseY, double scrollY) {
        float before = zoom;
        zoom = Mth.clamp(zoom * (float) Math.pow(1.15, scrollY), MIN_ZOOM, MAX_ZOOM);
        panX = pan((float) mouseX - middleX, panX, before);
        panY = pan((float) mouseY - middleY, panY, before);
    }

    private float pan(float mouse, float pan, float before) {
        // Moved further with the right button: zooming in leaves it there
        float reach = Math.max((zoom - 1) * side / 2, zoom > before ? Math.abs(pan) : Math.abs(pan) * 0.8F);
        return zoom <= 1 && zoom < before ? before > 1 ? 0 : pan * 0.6F
                : Mth.clamp(mouse - (mouse - pan) * zoom / before, -reach, reach);
    }

    /** Cámara como al principio. */
    void reset() {
        turn.set(start());
        zoom = 1;
        panX = 0;
        panY = 0;
    }
}
