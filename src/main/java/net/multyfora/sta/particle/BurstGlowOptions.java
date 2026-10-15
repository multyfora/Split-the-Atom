package net.multyfora.sta.particle;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record BurstGlowOptions(
        float radius,
        float height,
        float width,
        float temperature,
        float steamRatio) implements ParticleOptions {

    public BurstGlowOptions(float radius, float height) {
        this(radius, height, Math.max(1.0F, radius), 550.0F, 0.75F);
    }

    public static final MapCodec<BurstGlowOptions> CODEC = RecordCodecBuilder.mapCodec(
            instance -> instance.group(
                    Codec.FLOAT.fieldOf("radius").forGetter(BurstGlowOptions::radius),
                    Codec.FLOAT.fieldOf("height").forGetter(BurstGlowOptions::height),
                    Codec.FLOAT.optionalFieldOf("width", 2.0F).forGetter(BurstGlowOptions::width),
                    Codec.FLOAT.optionalFieldOf("temperature", 550.0F).forGetter(BurstGlowOptions::temperature),
                    Codec.FLOAT.optionalFieldOf("steam_ratio", 0.75F).forGetter(BurstGlowOptions::steamRatio)
            ).apply(instance, BurstGlowOptions::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, BurstGlowOptions> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.FLOAT, BurstGlowOptions::radius,
                    ByteBufCodecs.FLOAT, BurstGlowOptions::height,
                    ByteBufCodecs.FLOAT, BurstGlowOptions::width,
                    ByteBufCodecs.FLOAT, BurstGlowOptions::temperature,
                    ByteBufCodecs.FLOAT, BurstGlowOptions::steamRatio,
                    BurstGlowOptions::new);

    @Override
    public ParticleType<?> getType() {
        return StaParticles.BURST_GLOW.get();
    }
}
