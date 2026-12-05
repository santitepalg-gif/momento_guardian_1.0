package com.skullguardian.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import com.skullguardian.ModSounds;
import com.skullguardian.PlayAnimationPacket;
import com.skullguardian.SGConfig;
import com.skullguardian.SkullGuardianMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Reproduce las animaciones (hojas de PNG con 10 frames cada una + sonido) como overlay a pantalla completa.
 * Se carga un solo frame a la vez en una unica textura dinamica, asi que casi no usa memoria.
 * Soporta una cola: la vista previa reproduce las dos animaciones una tras otra.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientAnimation {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Deben coincidir con tools/render_animation.py y tools/render_momento.py */
    public enum Anim {
        GUARDIAN("anim", 140, 20, 7.0, true, ModSounds.ANIMATION, false, "Guardián Calavera"),
        MOMENTO("anim2", 259, 25, 10.43, false, ModSounds.MOMENTO, true, "Momento Revil");   // cancion en bucle

        final String dir;
        final int frames;
        final int fps;
        final double duration;
        final boolean fade;
        final Supplier<SoundEvent> sound;
        /** true: la musica se repite sin parar y sigue sonando al acabar la animacion, hasta usar el comando stop */
        final boolean loopSound;
        final String title;

        Anim(String dir, int frames, int fps, double duration, boolean fade, Supplier<SoundEvent> sound, boolean loopSound, String title) {
            this.dir = dir;
            this.frames = frames;
            this.fps = fps;
            this.duration = duration;
            this.fade = fade;
            this.sound = sound;
            this.loopSound = loopSound;
            this.title = title;
        }
    }

    /** Deben coincidir con tools/pack_sheets.py: hojas de 10 frames (2 columnas x 5 filas) de 640x360. */
    private static final int FRAME_W = 640;
    private static final int FRAME_H = 360;
    private static final int SHEET_COLS = 2;
    private static final int PER_SHEET = 10;

    private static final ResourceLocation TEXTURE_ID =
            new ResourceLocation(SkullGuardianMod.MOD_ID, "animation_frame");

    private static final Deque<Anim> queue = new ArrayDeque<>();
    private static Anim current;
    private static boolean preview;
    private static int previewIndex;
    private static int previewTotal;

    private static DynamicTexture texture;
    private static NativeImage sheet;
    private static int sheetIndex = -1;
    private static SoundInstance sound;
    private static long startNanos = -1L;
    private static int shownFrame = -1;

    /** Llamado por el paquete del servidor (PlayAnimationPacket.MODE_*). */
    public static void start(int mode) {
        if (mode == PlayAnimationPacket.MODE_STOP) {
            stop();
            return;
        }
        if (!SGConfig.CLIENT_ENABLED.get() || Minecraft.getInstance().level == null) {
            return;
        }
        stop();
        switch (mode) {
            case PlayAnimationPacket.MODE_MOMENTO -> begin(List.of(Anim.MOMENTO), false);
            case PlayAnimationPacket.MODE_PREVIEW -> begin(List.of(Anim.GUARDIAN, Anim.MOMENTO), true);
            default -> begin(List.of(Anim.GUARDIAN), false);
        }
    }

    /** Compatibilidad: reproduce el Guardian Calavera. */
    public static void start() {
        start(PlayAnimationPacket.MODE_GUARDIAN);
    }

    private static void begin(List<Anim> list, boolean isPreview) {
        queue.clear();
        queue.addAll(list);
        preview = isPreview;
        previewIndex = 0;
        previewTotal = list.size();
        next();
    }

    private static void next() {
        // al acabar una animacion con musica en bucle (y no es la vista previa) la musica sigue sonando
        boolean keepMusic = current != null && current.loopSound && !preview && queue.isEmpty();
        releaseCurrent(keepMusic);
        Anim a = queue.poll();
        if (a == null) {
            preview = false;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        current = a;
        previewIndex++;

        texture = new DynamicTexture(FRAME_W, FRAME_H, false);
        mc.getTextureManager().register(TEXTURE_ID, texture);
        texture.bind();
        texture.setFilter(true, false);

        shownFrame = -1;
        startNanos = System.nanoTime();

        float volume = SGConfig.CLIENT_VOLUME.get().floatValue();
        if (volume > 0.0F && a.sound != null) {
            sound = a.loopSound ? new LoopingSound(a.sound.get(), volume)
                    : SimpleSoundInstance.forUI(a.sound.get(), 1.0F, volume);
            mc.getSoundManager().play(sound);
        }
    }

    private static void releaseCurrent(boolean keepSound) {
        Minecraft mc = Minecraft.getInstance();
        if (sound != null && !keepSound) {
            mc.getSoundManager().stop(sound);
            sound = null;
        }
        if (texture != null) {
            mc.getTextureManager().release(TEXTURE_ID);
            texture = null;
        }
        if (sheet != null) {
            sheet.close();
            sheet = null;
        }
        sheetIndex = -1;
        current = null;
        startNanos = -1L;
        shownFrame = -1;
    }

    public static void stop() {
        queue.clear();
        preview = false;
        previewIndex = 0;
        previewTotal = 0;
        releaseCurrent(false);          // detiene tambien la musica en bucle
    }

    public static void render(GuiGraphics graphics, int screenW, int screenH) {
        if (startNanos < 0L || texture == null || current == null) {
            return;
        }
        Anim a = current;
        double elapsed = (System.nanoTime() - startNanos) / 1.0e9;
        if (elapsed >= a.duration) {
            next();                    // pasa a la siguiente de la cola (o termina)
            return;
        }

        int index = Math.min(a.frames - 1, (int) (elapsed * a.fps));
        if (index != shownFrame && !loadFrame(a, index)) {
            stop();
            return;
        }

        float alpha = 1.0F;
        if (a.fade) {
            // fundido de entrada (0.25 s) y de salida (0.5 s)
            alpha = (float) Math.min(1.0, Math.min(elapsed / 0.25, (a.duration - elapsed) / 0.5));
            alpha = Math.max(0.0F, alpha);
        }

        // "cover": llena toda la pantalla manteniendo la proporcion 16:9
        double scale = Math.max(screenW / (double) FRAME_W, screenH / (double) FRAME_H);
        int drawW = (int) Math.ceil(FRAME_W * scale);
        int drawH = (int) Math.ceil(FRAME_H * scale);
        int x = (screenW - drawW) / 2;
        int y = (screenH - drawH) / 2;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(1.0F, 1.0F, 1.0F, alpha);
        graphics.blit(TEXTURE_ID, x, y, drawW, drawH, 0.0F, 0.0F, FRAME_W, FRAME_H, FRAME_W, FRAME_H);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();

        if (preview) {
            Minecraft mc = Minecraft.getInstance();
            Component label = Component.literal("Vista previa " + previewIndex + "/" + previewTotal + " · " + a.title);
            graphics.drawCenteredString(mc.font, label, screenW / 2, 8, 0xFFFFFF);
        }
    }

    private static boolean loadFrame(Anim a, int index) {
        Minecraft mc = Minecraft.getInstance();
        int wanted = index / PER_SHEET;
        if (sheet == null || sheetIndex != wanted) {
            ResourceLocation location = new ResourceLocation(SkullGuardianMod.MOD_ID,
                    String.format("textures/%s/sheet_%02d.png", a.dir, wanted));
            Optional<Resource> resource = mc.getResourceManager().getResource(location);
            if (resource.isEmpty()) {
                LOGGER.error("[SkullGuardian] Falta la hoja {}", location);
                return false;
            }
            try (InputStream in = resource.get().open()) {
                NativeImage loaded = NativeImage.read(in);
                if (sheet != null) {
                    sheet.close();
                }
                sheet = loaded;
                sheetIndex = wanted;
            } catch (IOException e) {
                LOGGER.error("[SkullGuardian] No se pudo leer {}", location, e);
                return false;
            }
        }
        NativeImage target = texture.getPixels();
        int k = index % PER_SHEET;
        int sx = (k % SHEET_COLS) * FRAME_W;
        int sy = (k / SHEET_COLS) * FRAME_H;
        if (target == null || sheet.getWidth() < sx + FRAME_W || sheet.getHeight() < sy + FRAME_H) {
            LOGGER.error("[SkullGuardian] La hoja {} no tiene el tamano esperado", wanted);
            return false;
        }
        sheet.copyRect(target, sx, sy, 0, 0, FRAME_W, FRAME_H, false, false);
        texture.upload();
        shownFrame = index;
        return true;
    }

    /** Musica que no termina sola: sin atenuacion por distancia y en bucle hasta que se detenga. */
    private static final class LoopingSound extends AbstractSoundInstance {
        LoopingSound(SoundEvent event, float volume) {
            super(event, SoundSource.MASTER, RandomSource.create());
            this.volume = volume;
            this.looping = true;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }
    }

    private ClientAnimation() {
    }
}
