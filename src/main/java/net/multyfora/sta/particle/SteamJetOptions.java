package net.multyfora.sta.particle;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record SteamJetOptions(
        float reach,
        float size,
        int direction,
        float pressure,
        float temperature,
        float driveSpeed) implements ParticleOptions {

    public SteamJetOptions(float reach, float size, int direction) {
        this(reach, size, direction, 1200.0F, 453.15F, 32.0F);
    }

    public static final MapCodec<SteamJetOptions> CODEC = RecordCodecBuilder.mapCodec(
            instance -> instance.group(
                    Codec.FLOAT.fieldOf("reach").forGetter(SteamJetOptions::reach),
                    Codec.FLOAT.fieldOf("size").forGetter(SteamJetOptions::size),
                    Codec.INT.fieldOf("direction").forGetter(SteamJetOptions::direction),
                    Codec.FLOAT.optionalFieldOf("pressure", 1200.0F).forGetter(SteamJetOptions::pressure),
                    Codec.FLOAT.optionalFieldOf("temperature", 453.15F).forGetter(SteamJetOptions::temperature),
                    Codec.FLOAT.optionalFieldOf("drive_speed", 32.0F).forGetter(SteamJetOptions::driveSpeed)
            ).apply(instance, SteamJetOptions::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, SteamJetOptions> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.FLOAT, SteamJetOptions::reach,
                    ByteBufCodecs.FLOAT, SteamJetOptions::size,
                    ByteBufCodecs.VAR_INT, SteamJetOptions::direction,
                    ByteBufCodecs.FLOAT, SteamJetOptions::pressure,
                    ByteBufCodecs.FLOAT, SteamJetOptions::temperature,
                    ByteBufCodecs.FLOAT, SteamJetOptions::driveSpeed,
                    SteamJetOptions::new);

    public Direction face() {
        return Direction.from3DDataValue(direction);
    }

    @Override
    public ParticleType<?> getType() {
        return StaParticles.STEAM_JET.get();
    }
}
