/*
 * NIMM Chimera - contains code derived from Fusionmon by Rupikola (https://github.com/arnime99/fusionmon).
 * This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
 * If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package de.nimmerland.chimera.client.screen;

import de.nimmerland.chimera.fusion.FusionAspects;
import de.nimmerland.chimera.network.FusionPartView;
import com.cobblemon.mod.common.CobblemonSounds;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Animación al fusionar (o invertir), unos 3 segundos; clic o tecla la saltan, y al final otro clic la cierra:
 *  1. Acercamiento (0 – APPROACH): cabeza y cuerpo entran desde los lados girando cada vez más rápido, con un brillo
 *     detrás que crece.
 *  2. Fusión (APPROACH – REVEAL): chocan en el centro; destello blanco que llena la pantalla y chispas.
 *  3. Revelación (REVEAL – DONE): el destello se apaga y aparece la fusión, creciendo con un pequeño rebote, girando
 *     despacio y con destellos alrededor; debajo, quién se ha fusionado en qué.
 * Es solo del cliente: la fusión ya la ha hecho el servidor al aceptar. Los modelos son los de la pantalla de confirmar
 * (FusionPartView), así que la fusión sale igual que en la vista previa.
 *
 * NIMM Chimera: dark alchemy look (a big transmutation circle that spins up, souls in gold rings, a gold flash), and
 * a second, reverse animation for separating (split): the fusion shakes in the circle, cracks with a flash, and head
 * and body fly out into their own rings; closing it goes back to the Lab screen.
 *
 * NIMM Chimera v0.7: fusing plays the animation of the fusion's tier instead (TierAnimation: Base, Chimera, Chaos).
 */
public class FusionAnimationScreen extends Screen {

    // Tiempos, en milisegundos desde que se abre (un poco pausado: el usuario la quiso algo más lenta)
    private static final long APPROACH = 1300;
    private static final long FLASH_PEAK = 1500;
    private static final long REVEAL = 1850;
    private static final long FLASH_END = 2400;
    private static final long GROWN = 2500;
    private static final long TEXT_IN = 500;
    private static final long DONE = 3800;

    /** Lo que se pinta por encima de los modelos (destello, chispas, texto): delante de cualquier modelo. */
    private static final float OVERLAY_Z = 1000;
    private static final int BACKGROUND = 0xF0101018;
    private static final int SPARK_COUNT = 48;
    private static final long SPARK_LIFE = 1700;
    private static final int TWINKLES = 10;
    private static final long TWINKLE_PERIOD = 1100;
    private static final int[] SPARK_COLORS = {0xFFFFFF, 0xFFE296, 0xB79BFA, 0x60A5FA};
    // Separating: shake, flash, the parts fly out
    private static final long SPLIT_SHAKE = 1000;
    private static final long SPLIT_FLASH_PEAK = 1150;
    private static final long SPLIT_OUT = 1350;
    private static final long SPLIT_FLASH_END = 1800;
    private static final long SPLIT_SETTLED = 2300;

    private final FusionPartView head;
    private final FusionPartView body;
    private final FusionPartView fusion;
    private final ModelViewport headView = new ModelViewport();
    private final ModelViewport bodyView = new ModelViewport();
    private final ModelViewport fusionView = new ModelViewport();
    private final FloatingState headState = new FloatingState();
    private final FloatingState bodyState = new FloatingState();
    private final FloatingState fusionState = new FloatingState();
    private final List<Spark> sparks = new ArrayList<>();

    /** Cuándo empezó (al pintarse la primera vez); -1 hasta entonces. */
    private long start = -1;
    private boolean revealSoundPlayed;
    /** Separating instead of fusing; then closing goes back to this screen (the Lab). */
    private boolean split;
    /** NIMM Chimera v0.7: the fusing animation of the fusion's tier (Base, Chimera or Chaos). */
    private final TierAnimation tierAnimation;
    private Screen returnTo;

    /**
     * Una chispa del choque: sale del centro en una dirección y se apaga.
     *
     * @param speed cuánto se aleja respecto a las demás (unas llegan más lejos que otras)
     */
    private record Spark(float angle, float speed, float size, int color) {
    }

    /**
     * La animación de la fusión recién aceptada, esperando la respuesta del servidor (FusionResultPayload): solo él
     * sabe si los dos Pokémon están fuera y cerca (animación en el mundo) o si la fusión ha fallado (ninguna).
     */
    private static FusionAnimationScreen pending;

    public static void await(FusionAnimationScreen animation) {
        pending = animation;
    }

    /** Respuesta del servidor: la animación de pantalla, o ninguna si la fusión se ve en el mundo. */
    public static void onResult(Minecraft client, boolean inWorld) {
        FusionAnimationScreen animation = pending;
        pending = null;
        if (animation != null && !inWorld) {
            client.setScreen(animation);
        }
    }

    public FusionAnimationScreen(FusionPartView head, FusionPartView body, FusionPartView fusion) {
        super(fusion.name());
        this.head = head;
        this.body = body;
        this.fusion = fusion;
        this.tierAnimation = new TierAnimation(FusionAspects.modeOf(fusion.model().getAspects()),
                fusion.model().getAspects().contains(de.nimmerland.chimera.fusion.FusionCorruption.ASPECT));
        Random random = new Random();
        for (int i = 0; i < SPARK_COUNT; i++) {
            sparks.add(new Spark(random.nextFloat() * Mth.TWO_PI, 0.6F + random.nextFloat() * 1.4F,
                    1.5F + random.nextFloat() * 2.5F, SPARK_COLORS[random.nextInt(SPARK_COLORS.length)]));
        }
    }

    /** The reverse animation: fusion -> head + body. Shown at once (separating never waits for the world). */
    public static FusionAnimationScreen split(FusionPartView head, FusionPartView body, FusionPartView fusion,
                                              Screen returnTo) {
        FusionAnimationScreen screen = new FusionAnimationScreen(head, body, fusion);
        screen.split = true;
        screen.returnTo = returnTo;
        return screen;
    }

    public Screen returnTo() {
        return returnTo;
    }

    @Override
    protected void init() {
        addRenderableWidget(HoloButton.close(this));
        if (start < 0) {
            start = System.currentTimeMillis();
            play(split ? CobblemonSounds.PC_OFF : CobblemonSounds.FOSSIL_MACHINE_ASSEMBLE);
        }
    }

    @Override
    public void onClose() {
        if (returnTo != null && minecraft != null) {
            minecraft.setScreen(returnTo);
        } else {
            super.onClose();
        }
    }

    private long done() {
        return split ? SPLIT_SETTLED + 900 : tierAnimation.done();
    }

    private long elapsed() {
        return System.currentTimeMillis() - start;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long t = elapsed();
        if (!split) {
            tierAnimation.render(graphics, font, t, width, height, (which, x, y, size, yaw) -> {
                ModelViewport view = which == 0 ? headView : which == 1 ? bodyView : fusionView;
                FloatingState state = which == 0 ? headState : which == 1 ? bodyState : fusionState;
                FusionPartView part = which == 0 ? head : which == 1 ? body : fusion;
                view.renderAt(graphics, part.model(), state, x, y, size, yaw, partialTick);
            }, Component.translatable("gui.fusionmon.animation.fused", head.name(), body.name(), fusion.name()));
            renderClose(graphics, mouseX, mouseY, partialTick);
            return;
        }
        long reveal = split ? SPLIT_OUT : REVEAL;
        if (t >= reveal && !revealSoundPlayed) {
            revealSoundPlayed = true;
            play(split ? CobblemonSounds.PC_GRAB : CobblemonSounds.EVOLUTION_UI);
        }

        graphics.fill(0, 0, width, height, BACKGROUND);
        float centerX = width / 2F;
        float centerY = height * 0.45F;
        // Lo que mide la fusión ya revelada
        float big = Math.min(width, height) * 0.5F;

        // The transmutation circle behind everything spins up towards the flash and calms down after it
        float charge = Mth.clamp(t / (float) (split ? SPLIT_SHAKE : APPROACH), 0F, 1F);
        float calm = Mth.clamp((t - reveal) / 1200F, 0F, 1F);
        float circleSpeed = t < reveal ? 20F + 340F * charge * charge : 20F + 340F * (1F - calm) * (1F - calm);
        circleAngle += (split ? -1 : 1) * circleSpeed * Math.min(0.1F, (t - lastFrame) / 1000F);
        lastFrame = t;
        float circleR = big * 0.95F;
        ChimeraUi.glow(graphics, centerX, centerY, circleR * 1.2F, ChimeraUi.alpha(0xFFB79BFA, 0.15F + 0.25F * charge));
        ChimeraUi.transmutation(graphics, centerX, centerY, circleR, circleAngle, 0.5F + 0.5F * charge);

        if (!split) {
            if (t < REVEAL) {
                // 1. Se acercan en espiral, acelerando, hasta juntarse en el centro
                float approach = Mth.clamp(t / (float) APPROACH, 0F, 1F);
                float eased = approach * approach;
                float offset = width * 0.3F * (1F - eased);
                float size = big * (0.8F - 0.5F * eased);
                float spin = 900F * eased;
                float swirl = eased * Mth.PI;
                float hx = centerX - offset * Mth.cos(swirl);
                float hy = centerY - offset * Mth.sin(swirl) * 0.35F;
                float bx = centerX + offset * Mth.cos(swirl);
                float by = centerY + offset * Mth.sin(swirl) * 0.35F;
                ChimeraUi.soul(graphics, Math.round(hx), Math.round(hy), Math.round(size * 0.55F), ChimeraUi.LAVENDER, true);
                ChimeraUi.soul(graphics, Math.round(bx), Math.round(by), Math.round(size * 0.55F), ChimeraUi.BLUE, true);
                headView.renderAt(graphics, head.model(), headState, hx, hy, size, 30F + spin, partialTick);
                bodyView.renderAt(graphics, body.model(), bodyState, bx, by, size, 30F - spin, partialTick);
            } else {
                // 3. La fusión crece con un pequeño rebote y gira despacio, en su anillo
                float grow = Mth.clamp((t - REVEAL) / (float) (GROWN - REVEAL), 0F, 1F);
                float size = big * (0.4F + 0.6F * easeOutBack(grow));
                ChimeraUi.soul(graphics, Math.round(centerX), Math.round(centerY), Math.round(size * 0.58F),
                        ChimeraUi.MINT, true);
                fusionView.renderAt(graphics, fusion.model(), fusionState, centerX, centerY, size,
                        30F + (t - REVEAL) * 0.03F, partialTick);
            }
        } else if (t < SPLIT_OUT) {
            // Separating 1: the fusion shakes harder and harder in its ring
            float shake = charge * charge * big * 0.04F;
            float jx = (float) (Math.random() - 0.5) * shake;
            float jy = (float) (Math.random() - 0.5) * shake;
            ChimeraUi.soul(graphics, Math.round(centerX), Math.round(centerY), Math.round(big * 0.58F), ChimeraUi.MINT,
                    true);
            fusionView.renderAt(graphics, fusion.model(), fusionState, centerX + jx, centerY + jy, big,
                    30F + t * 0.2F * charge, partialTick);
        } else {
            // Separating 2: head and body fly out to the sides and settle in their own rings
            float out = easeOutBack(Mth.clamp((t - SPLIT_OUT) / (float) (SPLIT_SETTLED - SPLIT_OUT), 0F, 1F));
            float offset = width * 0.24F * out;
            float size = big * (0.35F + 0.3F * out);
            ChimeraUi.soul(graphics, Math.round(centerX - offset), Math.round(centerY), Math.round(size * 0.58F),
                    ChimeraUi.LAVENDER, true);
            ChimeraUi.soul(graphics, Math.round(centerX + offset), Math.round(centerY), Math.round(size * 0.58F),
                    ChimeraUi.BLUE, true);
            headView.renderAt(graphics, head.model(), headState, centerX - offset, centerY, size,
                    30F + (t - SPLIT_OUT) * 0.03F, partialTick);
            bodyView.renderAt(graphics, body.model(), bodyState, centerX + offset, centerY, size,
                    30F - (t - SPLIT_OUT) * 0.03F, partialTick);
        }

        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(0, 0, OVERLAY_Z);
        renderSparks(graphics, t, centerX, centerY, big);
        if (t >= reveal) {
            renderTwinkles(graphics, t, centerX, centerY, big);
        }
        renderFlash(graphics, t);
        renderText(graphics, t, centerY + big / 2F + 12);
        pose.popPose();
        renderClose(graphics, mouseX, mouseY, partialTick);
    }

    private float circleAngle;
    private long lastFrame;

    /** The X, over everything (the models and effects are drawn in front of the normal GUI layer). */
    private void renderClose(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.flush();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 1500);
        for (var widget : renderables) {
            widget.render(graphics, mouseX, mouseY, partialTick);
        }
        graphics.flush();
        graphics.pose().popPose();
    }

    /** Brillo detrás de un modelo: cuadrados blancos translúcidos, uno dentro de otro (más fuerte en el centro). */
    private static void glow(GuiGraphics graphics, float x, float y, float radius, float strength) {
        int alpha = Math.round(28 * strength);
        if (alpha <= 0) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            float r = radius * (1F - i * 0.22F);
            graphics.fill(Math.round(x - r), Math.round(y - r), Math.round(x + r), Math.round(y + r),
                    alpha << 24 | 0xFFFFFF);
        }
    }

    /** 2. Destello: sube deprisa al chocar, tapa el cambio de modelos y se apaga ya con la fusión delante. */
    private void renderFlash(GuiGraphics graphics, long t) {
        long from = split ? SPLIT_SHAKE : APPROACH;
        long peak = split ? SPLIT_FLASH_PEAK : FLASH_PEAK;
        long reveal = split ? SPLIT_OUT : REVEAL;
        long end = split ? SPLIT_FLASH_END : FLASH_END;
        float strength;
        if (t < from || t >= end) {
            return;
        } else if (t < peak) {
            strength = (t - from) / (float) (peak - from);
        } else if (t < reveal) {
            strength = 1F;
        } else {
            strength = 1F - (t - reveal) / (float) (end - reveal);
        }
        // a warm gold-white flash
        graphics.fill(0, 0, width, height, Math.round(255 * strength) << 24 | 0xFFF6DC);
    }

    /** Chispas del choque: salen del centro, frenando, y se apagan. */
    private void renderSparks(GuiGraphics graphics, long t, float centerX, float centerY, float big) {
        long age = t - (split ? SPLIT_SHAKE : APPROACH);
        if (age < 0 || age >= SPARK_LIFE) {
            return;
        }
        float life = age / (float) SPARK_LIFE;
        // Frenan: recorren deprisa al principio y casi nada al final
        float distance = big * (1F - (1F - life) * (1F - life));
        int alpha = Math.max(5, Math.round(255 * (1F - life)));
        for (Spark spark : sparks) {
            float x = centerX + Mth.cos(spark.angle) * distance * spark.speed;
            float y = centerY + Mth.sin(spark.angle) * distance * spark.speed;
            ChimeraUi.diamond(graphics, Math.round(x), Math.round(y), Math.max(1, Math.round(spark.size * 0.7F)),
                    alpha << 24 | spark.color);
        }
    }

    /** Destellos alrededor de la fusión: crucecitas que aparecen y se apagan, cada una a su ritmo. */
    private static void renderTwinkles(GuiGraphics graphics, long t, float centerX, float centerY, float big) {
        for (int i = 0; i < TWINKLES; i++) {
            float phase = ((t + i * 371L) % TWINKLE_PERIOD) / (float) TWINKLE_PERIOD;
            // Cada vuelta, en otro sitio alrededor del modelo (pseudoazar fijo por destello y vuelta)
            long round = (t + i * 371L) / TWINKLE_PERIOD;
            float angle = (i * 2.399F + round * 1.7F) % Mth.TWO_PI;
            float radius = big * (0.35F + 0.15F * ((i * 7 + round * 3) % 5) / 4F);
            float x = centerX + Mth.cos(angle) * radius;
            float y = centerY + Mth.sin(angle) * radius;
            float shine = Mth.sin(phase * Mth.PI);
            int alpha = Math.max(5, Math.round(220 * shine));
            int color = alpha << 24 | SPARK_COLORS[i % SPARK_COLORS.length];
            float arm = 1F + 3F * shine;
            graphics.fill(Math.round(x - arm), Math.round(y - 0.5F), Math.round(x + arm), Math.round(y + 0.5F), color);
            graphics.fill(Math.round(x - 0.5F), Math.round(y - arm), Math.round(x + 0.5F), Math.round(y + arm), color);
        }
    }

    /** Quién se ha fusionado en qué, apareciendo poco a poco; al final, cómo seguir. */
    private void renderText(GuiGraphics graphics, long t, float y) {
        long shown = t - (split ? SPLIT_SETTLED - 300 : GROWN);
        if (shown < 0) {
            return;
        }
        int alpha = Math.max(5, Math.round(255 * Mth.clamp(shown / (float) TEXT_IN, 0F, 1F)));
        Component message = split
                ? Component.translatable("gui.nimm_chimera.station.split_title", fusion.name(), head.name(), body.name())
                : Component.translatable("gui.fusionmon.animation.fused", head.name(), body.name(), fusion.name());
        graphics.drawCenteredString(font, message, width / 2, Math.round(y), alpha << 24 | 0xFFE296);
        if (t >= done()) {
            // Parpadea despacio
            float blink = 0.6F + 0.4F * Mth.sin((t - DONE) / 300F);
            graphics.drawCenteredString(font, Component.translatable("gui.fusionmon.animation.continue"), width / 2,
                    Math.round(y) + 2 * FusionScreenLayout.LINE,
                    Math.max(5, Math.round(255 * blink)) << 24 | FusionScreenLayout.GRAY);
        }
    }

    private static void square(GuiGraphics graphics, float x, float y, float size, int color) {
        float half = size / 2F;
        graphics.fill(Math.round(x - half), Math.round(y - half), Math.round(x + half), Math.round(y + half), color);
    }

    /** Crece pasándose un poco y vuelve (0 → 1). */
    private static float easeOutBack(float p) {
        float c1 = 1.70158F;
        float c3 = c1 + 1F;
        float q = p - 1F;
        return 1F + c3 * q * q * q + c1 * q * q;
    }

    private void play(SoundEvent sound) {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, 1F));
        }
    }

    // ---- Saltar y cerrar ----

    /** Antes de acabar, un clic o una tecla la llevan al final; después, la cierran. */
    private boolean skipOrClose() {
        if (elapsed() < done()) {
            start = System.currentTimeMillis() - done();
        } else {
            onClose();
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        return skipOrClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            // Escape always closes at once (Es), the other keys skip to the end first
            onClose();
            return true;
        }
        return skipOrClose();
    }

    @Override
    public boolean isPauseScreen() {
        // Sin pausa, las animaciones de los modelos siguen
        return false;
    }
}
