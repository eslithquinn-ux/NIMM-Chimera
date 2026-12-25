/*
 * NIMM Chimera - draws the Chimera Lab's floating crystal, spinning rings and its fusion animation.
 * Licensed under the MIT license (see LICENSE).
 */
package de.nimmerland.chimera.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import de.nimmerland.chimera.Chimera;
import de.nimmerland.chimera.block.ChimeraLabBlock;
import de.nimmerland.chimera.block.ChimeraLabBlockEntity;
import de.nimmerland.chimera.network.LabFxPayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * The Lab's moving parts, drawn only on players' PCs and only while the Lab is on screen: the crystal floats and turns,
 * three rings turn around it like a gyroscope. The server sends one LabFxPayload per fusion; then:
 *
 *  - Fusion (3.2 s): both flasks pour light beams into the crystal while the rings speed up, a flash at 1.8 s, then
 *    the rings slow down again with sparkles.
 *  - Defusion (2.8 s): the crystal shakes and flickers, the rings spin backwards, a crack and a flash at 0.9 s, then
 *    beams shoot from the crystal back into both flasks.
 *
 * No ticking anywhere; nothing is stored on the server.
 */
public final class LabRenderer implements BlockEntityRenderer<ChimeraLabBlockEntity> {

    public static final ModelResourceLocation CRYSTAL = model("chimera_lab_crystal");
    public static final ModelResourceLocation RING_OUTER = model("chimera_lab_ring_outer");
    public static final ModelResourceLocation RING_INNER = model("chimera_lab_ring_inner");
    public static final ModelResourceLocation RING_GLOW = model("chimera_lab_ring_glow");

    private static final long FUSE_TIME = 3200;
    private static final long FUSE_FLASH = 1800;
    private static final long SPLIT_TIME = 2800;
    private static final long SPLIT_FLASH = 900;

    // Model points (1/16 block, before the facing turn): crystal centre and the two flask necks
    private static final Vector3f CORE = new Vector3f(8, 14.75F, 8);
    private static final Vector3f HEAD_NECK = new Vector3f(24, 19.5F, 8);
    private static final Vector3f BODY_NECK = new Vector3f(-8, 19.5F, 8);
    private static final int LAVENDER = 0xB79BFA;
    private static final int BLUE = 0x60A5FA;
    private static final int GOLD = 0xFFD98A;

    /** Ring angle per Lab, advanced each frame by the current speed (so speeding up and slowing down is smooth). */
    private static final Map<BlockPos, double[]> PHASE = new HashMap<>();

    /** A running animation per Lab (client only; dropped when it ends). */
    private static final Map<BlockPos, Fx> RUNNING = new HashMap<>();

    private static final class Fx {
        final byte kind;
        final long start = Util.getMillis();
        int stage;
        long lastParticle;

        Fx(byte kind) {
            this.kind = kind;
        }
    }

    private static ModelResourceLocation model(String name) {
        return ModelResourceLocation.standalone(Chimera.id("block/" + name));
    }

    public LabRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** From the server: this Lab fuses or separates now. */
    public static void play(LabFxPayload payload) {
        RUNNING.put(payload.core().immutable(), new Fx(payload.kind()));
    }

    @Override
    public void render(ChimeraLabBlockEntity lab, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        Level level = lab.getLevel();
        if (level == null) {
            return;
        }
        BlockPos pos = lab.getBlockPos();
        Fx fx = RUNNING.get(pos);
        long now = Util.getMillis();
        long t = fx != null ? now - fx.start : 0;
        if (fx != null && t > (fx.kind == LabFxPayload.FUSE ? FUSE_TIME : SPLIT_TIME)) {
            RUNNING.remove(pos);
            fx = null;
        }
        Direction facing = lab.getBlockState().getValue(ChimeraLabBlock.FACING);

        // How fast the rings turn (1 = idle), how high and how big the crystal is, how strong the glow is
        float speed = 1;
        float lift = 0;
        float scale = 1;
        float shake = 0;
        float beams = 0;
        boolean outward = false;
        if (fx != null) {
            if (fx.kind == LabFxPayload.FUSE) {
                float charge = Mth.clamp(t / (float) FUSE_FLASH, 0, 1);
                float calm = Mth.clamp((t - FUSE_FLASH) / (float) (FUSE_TIME - FUSE_FLASH), 0, 1);
                speed = t < FUSE_FLASH ? 1 + 11 * charge * charge : 12 - 11 * calm;
                lift = t < FUSE_FLASH ? 1.5F * charge : 1.5F * (1 - calm);
                scale = t < FUSE_FLASH ? 1 + 0.3F * charge : 1 + 0.3F * (1 - calm) * (1 - calm);
                beams = t < FUSE_FLASH ? Mth.clamp(t / 500F, 0, 1) : 0;
            } else {
                float pre = Mth.clamp(t / (float) SPLIT_FLASH, 0, 1);
                float after = Mth.clamp((t - SPLIT_FLASH) / (float) (SPLIT_TIME - SPLIT_FLASH), 0, 1);
                speed = t < SPLIT_FLASH ? -1 - 9 * pre : -10 + 11 * after;
                shake = t < SPLIT_FLASH ? 0.35F * pre : 0;
                scale = t < SPLIT_FLASH ? 1 + 0.15F * Mth.sin(t / 40F) * pre : 1;
                beams = t >= SPLIT_FLASH && after < 0.6F ? Mth.clamp((t - SPLIT_FLASH) / 400F, 0, 1) : 0;
                outward = true;
            }
            effects(level, pos, facing, fx, t);
        }

        pose.pushPose();
        // Same turn as the block model (blockstate y rotation)
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot() + 180));
        pose.translate(-0.5, 0, -0.5);

        float time = (now % 360000L) / 1000F;
        double[] phase = PHASE.computeIfAbsent(pos.immutable(), p -> new double[]{0, now});
        float dt = Math.min(0.1F, (now - (long) phase[1]) / 1000F);
        phase[1] = now;
        phase[0] = (phase[0] + dt * 30 * speed) % 36000.0;
        if (PHASE.size() > 64) {
            PHASE.clear();
        }
        float spin = (float) phase[0];
        float bob = Mth.sin(time * 1.6F) * 0.5F;
        float jx = shake != 0 ? (float) (Math.random() - 0.5) * shake : 0;
        float jz = shake != 0 ? (float) (Math.random() - 0.5) * shake : 0;

        pose.pushPose();
        pose.translate((CORE.x + jx) / 16F, (CORE.y + bob + lift) / 16F, (CORE.z + jz) / 16F);
        // Crystal: turns slowly, full bright
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(time * 40 + spin * 0.5F));
        pose.scale(scale, scale, scale);
        pose.translate(-0.5, -0.5, -0.5);
        draw(pose, buffers, CRYSTAL, LightTexture.FULL_BRIGHT);
        pose.popPose();
        // Rings: two tilted gold rings turning on their own axes + a flat glowing halo
        int ringLight = fx != null ? LightTexture.FULL_BRIGHT : light;
        ring(pose, buffers, RING_OUTER, spin, 28, spin * 0.6F, ringLight);
        ring(pose, buffers, RING_INNER, -spin * 1.3F, -20, 35 + spin * 0.2F, ringLight);
        ring(pose, buffers, RING_GLOW, spin * 0.25F, 0, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();

        if (beams > 0) {
            VertexConsumer lines = buffers.getBuffer(RenderType.lightning());
            beam(pose.last().pose(), lines, HEAD_NECK, CORE, beams, outward, LAVENDER, t);
            beam(pose.last().pose(), lines, BODY_NECK, CORE, beams, outward, BLUE, t);
        }
        pose.popPose();
    }

    private static void ring(PoseStack pose, MultiBufferSource buffers, ModelResourceLocation model, float spin,
                             float tiltX, float tiltZ, int light) {
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(tiltZ));
        pose.mulPose(Axis.XP.rotationDegrees(tiltX));
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.translate(-0.5, -0.5, -0.5);
        draw(pose, buffers, model, light);
        pose.popPose();
    }

    private static void draw(PoseStack pose, MultiBufferSource buffers, ModelResourceLocation id, int light) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(id);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(),
                buffers.getBuffer(Sheets.translucentCullBlockSheet()), null, model, 1, 1, 1, light,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, ModelData.EMPTY,
                Sheets.translucentCullBlockSheet());
    }

    /**
     * A wavy ribbon of light from a flask neck to the crystal (or back), drawn as two crossed strips so it looks
     * right from any side. grow = how far it has reached (0..1).
     */
    private static void beam(Matrix4f m, VertexConsumer out, Vector3f from, Vector3f to, float grow, boolean outward,
                             int color, long t) {
        int segments = 12;
        Vector3f a = outward ? to : from;
        Vector3f b = outward ? from : to;
        float reach = grow * segments;
        for (int i = 0; i < segments && i < reach; i++) {
            float p0 = i / (float) segments;
            float p1 = Math.min(reach, i + 1) / segments;
            Vector3f q0 = point(a, b, p0, t);
            Vector3f q1 = point(a, b, p1, t);
            float pulse = 0.5F + 0.5F * Mth.sin(t / 60F - i * 0.9F);
            float w = (0.35F + 0.3F * pulse) / 16F;
            int alpha = (int) (120 + 110 * pulse);
            strip(m, out, q0, q1, w, 0, color, alpha);
            strip(m, out, q0, q1, 0, w, color, alpha);
        }
    }

    private static Vector3f point(Vector3f a, Vector3f b, float p, long t) {
        // A gentle arc upwards plus a small wave, in blocks
        float arc = Mth.sin(p * Mth.PI) * 2.5F;
        float wave = Mth.sin(p * 9 + t / 90F) * 0.35F;
        return new Vector3f(Mth.lerp(p, a.x, b.x) / 16F, (Mth.lerp(p, a.y, b.y) + arc) / 16F,
                (Mth.lerp(p, a.z, b.z) + wave) / 16F);
    }

    private static void strip(Matrix4f m, VertexConsumer out, Vector3f a, Vector3f b, float dy, float dz, int color,
                              int alpha) {
        int r = color >> 16 & 255;
        int g = color >> 8 & 255;
        int bl = color & 255;
        out.addVertex(m, a.x, a.y - dy, a.z - dz).setColor(r, g, bl, alpha);
        out.addVertex(m, b.x, b.y - dy, b.z - dz).setColor(r, g, bl, alpha);
        out.addVertex(m, b.x, b.y + dy, b.z + dz).setColor(255, 255, 255, alpha);
        out.addVertex(m, a.x, a.y + dy, a.z + dz).setColor(255, 255, 255, alpha);
        // back side
        out.addVertex(m, a.x, a.y + dy, a.z + dz).setColor(255, 255, 255, alpha);
        out.addVertex(m, b.x, b.y + dy, b.z + dz).setColor(255, 255, 255, alpha);
        out.addVertex(m, b.x, b.y - dy, b.z - dz).setColor(r, g, bl, alpha);
        out.addVertex(m, a.x, a.y - dy, a.z - dz).setColor(r, g, bl, alpha);
    }

    // ---- particles and sounds (client only, a handful per animation) ----

    private static Vec3 world(BlockPos pos, Direction facing, Vector3f p) {
        // model x/z (1/16, front = north) turned like the blockstate, around the block centre
        double x = p.x / 16.0 - 0.5;
        double z = p.z / 16.0 - 0.5;
        double angle = Math.toRadians(-facing.toYRot() + 180);
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double wx = x * cos + z * sin;
        double wz = -x * sin + z * cos;
        return new Vec3(pos.getX() + 0.5 + wx, pos.getY() + p.y / 16.0, pos.getZ() + 0.5 + wz);
    }

    private static void effects(Level level, BlockPos pos, Direction facing, Fx fx, long t) {
        Vec3 core = world(pos, facing, CORE);
        Vec3 head = world(pos, facing, new Vector3f(24, 9, 8));
        Vec3 body = world(pos, facing, new Vector3f(-8, 9, 8));
        boolean fuse = fx.kind == LabFxPayload.FUSE;
        long flash = fuse ? FUSE_FLASH : SPLIT_FLASH;
        if (fx.stage == 0) {
            fx.stage = 1;
            sound(level, core, fuse ? SoundEvents.BEACON_ACTIVATE : SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F,
                    fuse ? 1.2F : 0.7F);
        }
        if (fx.stage == 1 && t >= flash) {
            fx.stage = 2;
            level.addParticle(ParticleTypes.FLASH, core.x, core.y, core.z, 0, 0, 0);
            for (int i = 0; i < 40; i++) {
                double a = i / 40.0 * Math.PI * 2;
                double up = (i % 5 - 2) * 0.03;
                level.addParticle(ParticleTypes.END_ROD, core.x, core.y, core.z, Math.cos(a) * 0.12, up,
                        Math.sin(a) * 0.12);
            }
            sound(level, core, fuse ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.AMETHYST_CLUSTER_BREAK, 1.2F,
                    fuse ? 0.8F : 1.1F);
            sound(level, core, SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.8F, fuse ? 1.0F : 0.6F);
        }
        // A few coloured motes every 50 ms: rising from the flasks while charging, landing in them after a split
        long now = Util.getMillis();
        if (now - fx.lastParticle < 50) {
            return;
        }
        fx.lastParticle = now;
        boolean charging = fuse ? t < flash : t > flash + 300 && t < flash + 1400;
        if (charging) {
            mote(level, head, LAVENDER);
            mote(level, body, BLUE);
        } else if (fuse && t > flash && t < flash + 900) {
            level.addParticle(ParticleTypes.END_ROD, core.x + (Math.random() - 0.5) * 0.8, core.y + Math.random() * 0.5,
                    core.z + (Math.random() - 0.5) * 0.8, 0, 0.01, 0);
        }
    }

    private static void mote(Level level, Vec3 at, int color) {
        Vector3f c = new Vector3f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F);
        level.addParticle(new DustParticleOptions(c, 0.9F), at.x + (Math.random() - 0.5) * 0.5,
                at.y + Math.random() * 0.4, at.z + (Math.random() - 0.5) * 0.5, 0, 0.05, 0);
    }

    private static void sound(Level level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch, false);
    }

    @Override
    public AABB getRenderBoundingBox(ChimeraLabBlockEntity lab) {
        BlockPos p = lab.getBlockPos();
        return new AABB(p.getX() - 1.5, p.getY(), p.getZ() - 1.5, p.getX() + 2.5, p.getY() + 2.5, p.getZ() + 2.5);
    }

    @Override
    public int getViewDistance() {
        return 48;
    }
}
