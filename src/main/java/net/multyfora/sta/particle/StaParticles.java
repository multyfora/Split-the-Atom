package net.multyfora.sta.particle;

import net.multyfora.sta.SplittheAtom;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.core.registries.Registries;

import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class StaParticles {

    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, SplittheAtom.MODID);

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> STEAM =
            PARTICLES.register("steam", () -> new SimpleParticleType(true));

    public static final DeferredHolder<ParticleType<?>, ParticleType<DropletParticleOptions>> CONDENSE =
            PARTICLES.register("condense", () -> new ParticleType<DropletParticleOptions>(true) {
                @Override
                public MapCodec<DropletParticleOptions> codec() {
                    return DropletParticleOptions.CODEC;
                }

                @Override
                public StreamCodec<? super RegistryFriendlyByteBuf, DropletParticleOptions> streamCodec() {
                    return DropletParticleOptions.STREAM_CODEC;
                }
            });

    public static final DeferredHolder<ParticleType<?>, ParticleType<BurstParticleOptions>> BURST =
            PARTICLES.register("burst", () -> new ParticleType<BurstParticleOptions>(true) {
                @Override
                public MapCodec<BurstParticleOptions> codec() {
                    return BurstParticleOptions.CODEC;
                }

                @Override
                public StreamCodec<? super RegistryFriendlyByteBuf, BurstParticleOptions> streamCodec() {
                    return BurstParticleOptions.STREAM_CODEC;
                }
            });

    public static final DeferredHolder<ParticleType<?>, ParticleType<BurstGlowOptions>> BURST_GLOW =
            PARTICLES.register("burst_glow", () -> new ParticleType<BurstGlowOptions>(true) {
                @Override
                public MapCodec<BurstGlowOptions> codec() {
                    return BurstGlowOptions.CODEC;
                }

                @Override
                public StreamCodec<? super RegistryFriendlyByteBuf, BurstGlowOptions> streamCodec() {
                    return BurstGlowOptions.STREAM_CODEC;
                }
            });

    public static final DeferredHolder<ParticleType<?>, ParticleType<SteamJetOptions>> STEAM_JET =
            PARTICLES.register("steam_jet", () -> new ParticleType<SteamJetOptions>(true) {
                @Override
                public MapCodec<SteamJetOptions> codec() {
                    return SteamJetOptions.CODEC;
                }

                @Override
                public StreamCodec<? super RegistryFriendlyByteBuf, SteamJetOptions> streamCodec() {
                    return SteamJetOptions.STREAM_CODEC;
                }
            });

    private StaParticles() {
    }
}
