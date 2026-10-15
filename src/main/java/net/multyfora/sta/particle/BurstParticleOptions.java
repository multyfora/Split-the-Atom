package net.multyfora.sta.particle;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record BurstParticleOptions(
        float radius,
        float width,
        float height,
        float temperature,
        float steamRatio,
        float liquidRatio) implements ParticleOptions {

    public BurstParticleOptions(float radius, float width, float height) {
        this(radius, width, height, 550.0F, 0.75F, 0.25F);
    }

    public static final MapCodec<BurstParticleOptions> CODEC = RecordCodecBuilder.mapCodec(
            instance -> instance.group(
                    Codec.FLOAT.fieldOf("radius").forGetter(BurstParticleOptions::radius),
                    Codec.FLOAT.fieldOf("width").forGetter(BurstParticleOptions::width),
                    Codec.FLOAT.fieldOf("height").forGetter(BurstParticleOptions::height),
                    Codec.FLOAT.optionalFieldOf("temperature", 550.0F).forGetter(BurstParticleOptions::temperature),
                    Codec.FLOAT.optionalFieldOf("steam_ratio", 0.75F).forGetter(BurstParticleOptions::steamRatio),
                    Codec.FLOAT.optionalFieldOf("liquid_ratio", 0.25F).forGetter(BurstParticleOptions::liquidRatio)
            ).apply(instance, BurstParticleOptions::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, BurstParticleOptions> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.FLOAT, BurstParticleOptions::radius,
                    ByteBufCodecs.FLOAT, BurstParticleOptions::width,
                    ByteBufCodecs.FLOAT, BurstParticleOptions::height,
                    ByteBufCodecs.FLOAT, BurstParticleOptions::temperature,
                    ByteBufCodecs.FLOAT, BurstParticleOptions::steamRatio,
                    ByteBufCodecs.FLOAT, BurstParticleOptions::liquidRatio,
                    BurstParticleOptions::new);

    @Override
    public ParticleType<?> getType() {
        return StaParticles.BURST.get();
    }
}
