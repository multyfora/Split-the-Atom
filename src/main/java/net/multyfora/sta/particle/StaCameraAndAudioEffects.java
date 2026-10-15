package net.multyfora.sta.particle;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;

import net.multyfora.sta.StaClientConfig;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

@OnlyIn(Dist.CLIENT)
public final class StaCameraAndAudioEffects {

    private static final List<BurstShockEvent> ACTIVE_SHOCKS = new ArrayList<>();
    private static final List<DelayedSound> PENDING_SOUNDS = new ArrayList<>();

    private static final class BurstShockEvent {
        final double x, y, z;
        final float intensity;
        final int shockArrivalTick;
        int ageTicks;
        final int maxTicks;

        BurstShockEvent(double x, double y, double z, float intensity, int shockArrivalTick, int maxTicks) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.intensity = intensity;
            this.shockArrivalTick = shockArrivalTick;
            this.maxTicks = maxTicks;
        }
    }

    private static final class DelayedSound {
        final double x, y, z;
        final SoundEvent sound;
        final float volume;
        final float pitch;
        int ticksRemaining;

        DelayedSound(double x, double y, double z, SoundEvent sound, float volume, float pitch, int delay) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.sound = sound;
            this.volume = volume;
            this.pitch = pitch;
            this.ticksRemaining = delay;
        }
    }

    private StaCameraAndAudioEffects() {
    }

    public static void triggerBurst(ClientLevel level, double x, double y, double z,
            float radius, float width, float height, float temperature, float steamRatio) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameRenderer == null) {
            return;
        }
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 camPos = cam.getPosition();
        double dist = camPos.distanceTo(new Vec3(x, y, z));
        if (dist > 96.0D) {
            return;
        }

        float vesselScale = Mth.clamp((radius - 1.5F) / 4.5F + (width * height) / 36.0F, 0.35F, 2.0F);
        float distAtten = (float) (1.0D / (1.0D + Math.pow(dist / 12.0D, 1.55D)));
        float intensity = Mth.clamp(vesselScale * distAtten * (0.75F + 0.25F * steamRatio), 0.0F, 1.6F);


        int acousticDelay = dist > 5.0D ? Mth.clamp((int) Math.round((dist - 4.0D) / 6.5D), 0, 18) : 0;

        if (intensity > 0.02F) {
            ACTIVE_SHOCKS.add(new BurstShockEvent(x, y, z, intensity, acousticDelay, 38 + acousticDelay));
        }


        float soundScale = Mth.clamp(vesselScale, 0.6F, 1.8F);
        PENDING_SOUNDS.add(new DelayedSound(x, y, z, SoundEvents.ANVIL_LAND,
                0.75F * soundScale, 0.50F, acousticDelay));
        PENDING_SOUNDS.add(new DelayedSound(x, y, z, SoundEvents.GENERIC_EXPLODE.value(),
                1.8F * soundScale, 0.52F, acousticDelay + 1));
        PENDING_SOUNDS.add(new DelayedSound(x, y, z, SoundEvents.WIND_CHARGE_BURST.value(),
                1.6F * soundScale, 0.55F, acousticDelay + 1));
        PENDING_SOUNDS.add(new DelayedSound(x, y, z, SoundEvents.LAVA_EXTINGUISH,
                1.5F * soundScale, 0.50F, acousticDelay + 4));
        PENDING_SOUNDS.add(new DelayedSound(x, y, z, SoundEvents.LIGHTNING_BOLT_THUNDER,
                0.95F * soundScale * distAtten, 0.55F, acousticDelay + 7));
        PENDING_SOUNDS.add(new DelayedSound(x, y, z, SoundEvents.LAVA_EXTINGUISH,
                0.85F * soundScale, 0.68F, acousticDelay + 16));
        PENDING_SOUNDS.add(new DelayedSound(x, y, z, SoundEvents.LAVA_EXTINGUISH,
                0.45F * soundScale, 0.85F, acousticDelay + 28));
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.isPaused()) {
            if (mc != null && mc.level == null) {
                ACTIVE_SHOCKS.clear();
                PENDING_SOUNDS.clear();
            }
            return;
        }

        Iterator<BurstShockEvent> shockIt = ACTIVE_SHOCKS.iterator();
        while (shockIt.hasNext()) {
            BurstShockEvent shock = shockIt.next();
            shock.ageTicks++;
            if (shock.ageTicks >= shock.maxTicks) {
                shockIt.remove();
            }
        }

        Iterator<DelayedSound> soundIt = PENDING_SOUNDS.iterator();
        while (soundIt.hasNext()) {
            DelayedSound s = soundIt.next();
            if (s.ticksRemaining <= 0) {
                mc.level.playLocalSound(s.x, s.y, s.z, s.sound, SoundSource.BLOCKS, s.volume, s.pitch, false);
                soundIt.remove();
            } else {
                s.ticksRemaining--;
            }
        }
    }

    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (ACTIVE_SHOCKS.isEmpty() || !StaClientConfig.cameraShake()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.isPaused()) {
            return;
        }
        float screenEffectScale = mc.options.screenEffectScale().get().floatValue();
        if (screenEffectScale <= 0.01F) {
            return;
        }

        float partial = (float) event.getPartialTick();
        float totalPitch = 0.0F;
        float totalYaw = 0.0F;
        float totalRoll = 0.0F;

        for (BurstShockEvent shock : ACTIVE_SHOCKS) {
            float t = (shock.ageTicks + partial) - shock.shockArrivalTick;
            if (t < -1.0F) {
                continue;
            }
            float localT = Math.max(0.0F, t);
            float duration = shock.maxTicks - shock.shockArrivalTick;
            if (localT >= duration) {
                continue;
            }
            float u = localT / duration;
            float envelope = Mth.clamp(localT / 1.2F, 0.2F, 1.0F) * (float) Math.pow(1.0F - u, 2.2D);
            float amp = shock.intensity * envelope * screenEffectScale;


            float freq1 = localT * 1.85F;
            float freq2 = localT * 3.40F;
            float freq3 = localT * 0.75F;
            totalPitch += (Mth.sin(freq1) * 0.65F + Mth.cos(freq2 * 1.1F) * 0.35F) * amp * 3.4F;
            totalYaw += (Mth.cos(freq1 * 0.9F + 1.1F) * 0.60F + Mth.sin(freq2) * 0.40F) * amp * 2.8F;
            totalRoll += (Mth.sin(freq3 + 0.5F) * 0.55F + Mth.cos(freq1 * 1.3F) * 0.45F) * amp * 2.2F;
        }

        event.setPitch(event.getPitch() + Mth.clamp(totalPitch, -6.5F, 6.5F));
        event.setYaw(event.getYaw() + Mth.clamp(totalYaw, -6.5F, 6.5F));
        event.setRoll(event.getRoll() + Mth.clamp(totalRoll, -4.5F, 4.5F));
    }

    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (ACTIVE_SHOCKS.isEmpty() || !StaClientConfig.cameraShake()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.isPaused()) {
            return;
        }
        float fovScale = mc.options.fovEffectScale().get().floatValue();
        float screenScale = mc.options.screenEffectScale().get().floatValue();
        float accessScale = Math.min(fovScale, screenScale);
        if (accessScale <= 0.01F) {
            return;
        }

        float partial = (float) event.getPartialTick();
        float fovDelta = 0.0F;
        for (BurstShockEvent shock : ACTIVE_SHOCKS) {
            float t = (shock.ageTicks + partial) - shock.shockArrivalTick;
            if (t < 0.0F || t > 18.0F) {
                continue;
            }

            float punch;
            if (t < 2.5F) {
                punch = -Mth.sin((t / 2.5F) * ((float) Math.PI * 0.5F)) * 3.8F;
            } else {
                float r = (t - 2.5F) / 15.5F;
                punch = Mth.sin(r * (float) Math.PI) * (1.0F - r) * 2.4F;
            }
            fovDelta += punch * shock.intensity * accessScale;
        }
        if (Math.abs(fovDelta) > 0.01F) {
            event.setFOV(event.getFOV() + Mth.clamp(fovDelta, -5.0F, 4.0F));
        }
    }

    public static void onRenderGuiPost(RenderGuiEvent.Post event) {
        if (ACTIVE_SHOCKS.isEmpty() || !StaClientConfig.cameraShake()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.gameRenderer == null || mc.isPaused()) {
            return;
        }
        float screenScale = mc.options.screenEffectScale().get().floatValue();
        if (screenScale <= 0.01F) {
            return;
        }

        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 camPos = cam.getPosition();
        org.joml.Vector3f look = cam.getLookVector();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);

        float flashAlpha = 0.0F;
        for (BurstShockEvent shock : ACTIVE_SHOCKS) {
            float t = shock.ageTicks + partial;
            if (t > 6.5F) {
                continue;
            }
            double dx = shock.x - camPos.x;
            double dy = shock.y - camPos.y;
            double dz = shock.z - camPos.z;
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            float viewAlign = 1.0F;
            if (len > 0.5D) {
                float dot = (float) ((dx * look.x + dy * look.y + dz * look.z) / len);
                viewAlign = Mth.clamp((dot + 0.25F) / 1.25F, 0.0F, 1.0F);
            }
            float timeEnv = (float) Math.pow(1.0F - t / 6.5F, 2.2D);
            flashAlpha = Math.max(flashAlpha, shock.intensity * viewAlign * timeEnv * screenScale * 0.42F);
        }

        if (flashAlpha > 0.005F) {
            GuiGraphics gui = event.getGuiGraphics();
            int w = gui.guiWidth();
            int h = gui.guiHeight();
            int a = Mth.clamp(Math.round(flashAlpha * 255.0F), 0, 140);
            int color = (a << 24) | 0xFFF9EE;
            RenderSystem.enableBlend();
            gui.fill(0, 0, w, h, color);
        }
    }
}
