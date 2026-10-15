package net.multyfora.sta.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class RisingSteamParticle extends TextureSheetParticle {

    private static final double LIFT = 0.05D;
    private static final float GRAVITY = -0.14F;

    private final SpriteSet sprites;

    RisingSteamParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
            SpriteSet sprites) {
        super(level, x, y, z, 0.0D, 0.0D, 0.0D);
        this.sprites = sprites;
        this.xd = xd + (level.random.nextDouble() - 0.5D) * 0.016D;
        this.yd = yd + LIFT;
        this.zd = zd + (level.random.nextDouble() - 0.5D) * 0.016D;
        this.quadSize = 0.13F + level.random.nextFloat() * 0.12F;
        this.gravity = GRAVITY;
        this.friction = 0.94F;
        this.lifetime = 30 + level.random.nextInt(18);
        this.roll = level.random.nextFloat() * 6.2832F;
        this.oRoll = this.roll;
        float sunAngle = level.getSunAngle(0.0F);
        float daylight = Math.max(0.38F, Math.min(1.0F, (float) Math.cos(sunAngle) * 0.65F + 0.65F));
        float shade = (0.86F + level.random.nextFloat() * 0.10F) * daylight;
        this.rCol = shade;
        this.gCol = Math.min(1.0F, shade + 0.02F);
        this.bCol = Math.min(1.0F, shade + 0.06F);
        this.setAlpha(0.28F + level.random.nextFloat() * 0.22F);
        this.pickSprite(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        super.tick();
        this.setSpriteFromAge(sprites);
        this.oRoll = this.roll;
        this.roll += 0.004F;
    }

    @Override
    public float getQuadSize(float scaleFactor) {
        float age = (float) this.age / (float) this.lifetime;
        float fade = Math.min(1.0F, age * 6.0F) * (1.0F - age * age);
        float growth = 0.55F + 1.7F * age;
        return this.quadSize * growth * fade;
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                double xd, double yd, double zd) {
            return new RisingSteamParticle(level, x, y, z, xd, yd, zd, sprites);
        }
    }
}
