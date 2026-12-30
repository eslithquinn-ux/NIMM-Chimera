/*
 * NIMM Chimera - a model standing still. Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client.model;

import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.client.render.models.blockbench.PosableModel;
import com.cobblemon.mod.common.client.render.models.blockbench.pose.Bone;
import com.cobblemon.mod.common.client.render.models.blockbench.repository.RenderContext;
import com.cobblemon.mod.common.entity.PoseType;
import de.nimmerland.chimera.Chimera;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * Where every bone of a model is while the Pokémon just stands there (the first moment of its idle animation). Two
 * models are fitted together in this stance, once; after that the donor's parts follow the base's bones (FusionGraft).
 * Not the pose of the model file: many models are only put upright by their idle animation.
 */
final class ModelStance {

    private static final Map<PosableModel, Optional<ModelStance>> STANCES = new WeakHashMap<>();
    private static final float LOOK = 30F;

    private final Map<ModelPart, Placed> bones;
    /** The same, looking to the side: which bones turn when the Pokémon looks around. */
    private final Map<ModelPart, Placed> looking;

    private ModelStance(Map<ModelPart, Placed> bones, Map<ModelPart, Placed> looking) {
        this.bones = bones;
        this.looking = looking;
    }

    /** Everything an animation can change on a bone. */
    private record Placed(float x, float y, float z, float xRot, float yRot, float zRot, float xScale, float yScale,
                          float zScale, boolean visible) {

        private static Placed of(ModelPart part) {
            return new Placed(part.x, part.y, part.z, part.xRot, part.yRot, part.zRot, part.xScale, part.yScale,
                    part.zScale, part.visible);
        }

        private void put(ModelPart part) {
            part.setPos(x, y, z);
            part.setRotation(xRot, yRot, zRot);
            part.xScale = xScale;
            part.yScale = yScale;
            part.zScale = zScale;
            part.visible = visible;
        }

        private Quaternionf rotation() {
            return new Quaternionf().rotationZYX(zRot, yRot, xRot);
        }
    }

    /** The stance of a model, worked out once per model; null if it can't be posed on its own. */
    static ModelStance of(PosableModel model) {
        return STANCES.computeIfAbsent(model, ModelStance::measure).orElse(null);
    }

    private static Optional<ModelStance> measure(PosableModel model) {
        if (!((Object) model.getRootPart() instanceof ModelPart root)) {
            return Optional.empty();
        }
        Map<ModelPart, Placed> before = read(root, new IdentityHashMap<>());
        RenderContext context = null;
        try {
            context = model.getContext();
        } catch (RuntimeException e) {
            // Never drawn yet: it has no context to give back
        }
        try {
            RenderContext own = new RenderContext();
            own.put(RenderContext.Companion.getDO_QUIRKS(), false);
            model.setContext(own);
            FloatingState still = new FloatingState();
            still.setCurrentModel(model);
            still.setPoseToFirstSuitable(PoseType.STAND);
            model.applyAnimations(null, still, 0, 0, 0, 0, 0);
            Map<ModelPart, Placed> bones = read(root, new IdentityHashMap<>());
            model.applyAnimations(null, still, 0, 0, 0, LOOK, 0);
            Map<ModelPart, Placed> looking = read(root, new IdentityHashMap<>());
            return Optional.of(new ModelStance(bones, looking));
        } catch (RuntimeException e) {
            Chimera.LOGGER.warn("A model can't be posed on its own, its fusions are placed anew in every frame", e);
            return Optional.empty();
        } finally {
            before.forEach((part, placed) -> placed.put(part));
            if (context != null) {
                model.setContext(context);
            }
        }
    }

    private static Map<ModelPart, Placed> read(ModelPart part, Map<ModelPart, Placed> into) {
        into.put(part, Placed.of(part));
        for (Bone child : ((Bone) (Object) part).getChildren().values()) {
            if ((Object) child instanceof ModelPart next && !into.containsKey(next)) {
                read(next, into);
            }
        }
        return into;
    }

    /** Runs something with the model in this stance; afterwards every bone is back where it was. */
    void during(Runnable action) {
        Map<ModelPart, Placed> now = new IdentityHashMap<>();
        bones.keySet().forEach(part -> now.put(part, Placed.of(part)));
        try {
            bones.forEach((part, placed) -> placed.put(part));
            action.run();
        } finally {
            now.forEach((part, placed) -> placed.put(part));
        }
    }

    /** How a bone at the end of a path is turned in this stance, seen from the model. */
    Quaternionf rotationAlong(List<ModelPart> path) {
        return rotationAlong(path, bones);
    }

    private static Quaternionf rotationAlong(List<ModelPart> path, Map<ModelPart, Placed> bones) {
        Quaternionf rotation = new Quaternionf();
        for (ModelPart part : path) {
            Placed placed = bones.get(part);
            rotation.mul((placed == null ? Placed.of(part) : placed).rotation());
        }
        return rotation;
    }

    /** Like FusionGraft.matrixAlong, in this stance (without the bones' scale). */
    Matrix4f matrixAlong(List<ModelPart> path) {
        Matrix4f matrix = new Matrix4f();
        for (ModelPart part : path) {
            Matrix4f own = matrix(part);
            if (own != null) {
                matrix.mul(own);
            }
        }
        return matrix;
    }

    /** Place and turn of one bone on its parent, or null for a bone that isn't in this model. */
    Matrix4f matrix(ModelPart part) {
        Placed placed = bones.get(part);
        return placed == null ? null : new Matrix4f().translation(placed.x / 16F, placed.y / 16F, placed.z / 16F)
                .rotate(placed.rotation());
    }

    /** Whether the bone at the end of this path turns when the Pokémon looks to the side. */
    boolean looks(List<ModelPart> path) {
        Quaternionf turn = rotationAlong(path, bones).conjugate().mul(rotationAlong(path, looking));
        return 2 * Math.acos(Math.min(1, Math.abs(turn.w))) > Math.toRadians(LOOK / 4);
    }
}
