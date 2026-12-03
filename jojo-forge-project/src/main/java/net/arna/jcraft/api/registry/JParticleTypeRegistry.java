package net.arna.jcraft.api.registry;

import dev.architectury.registry.registries.RegistrySupplier;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.particle.BreathParticle;
import net.arna.jcraft.client.particle.LockOnParticle;
import net.arna.jcraft.client.particle.MoshParticle;
import net.minecraft.core.particles.SimpleParticleType;

public interface JParticleTypeRegistry {
   RegistrySupplier<SimpleParticleType> AURA_ARC = JCraft.PARTICLES.register("aura_arc", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> COMBO_BREAK = JCraft.PARTICLES.register("combo_break", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> COOLDOWN_CANCEL = JCraft.PARTICLES.register("cooldown_cancel", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> HITSPARK_1 = JCraft.PARTICLES.register("hitspark_1", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> HITSPARK_2 = JCraft.PARTICLES.register("hitspark_2", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> HITSPARK_3 = JCraft.PARTICLES.register("hitspark_3", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> BLOOD_HITSPARK_2 = JCraft.PARTICLES.register("blood_hitspark_2", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> INVERTED_HITSPARK_3 = JCraft.PARTICLES.register("inverted_hitspark_3", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> STUN_SLASH = JCraft.PARTICLES.register("stun_slash", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> STUN_PIERCE = JCraft.PARTICLES.register("stun_pierce", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> AURA_BLOB = JCraft.PARTICLES.register("aura_blob", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> KCPARTICLE = JCraft.PARTICLES.register("kcparticle", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> BACKSTAB = JCraft.PARTICLES.register("backstab", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> SPEED_PARTICLE = JCraft.PARTICLES.register("speedparticle", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> BITES_THE_DUST = JCraft.PARTICLES.register("btd", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> BOOM_1 = JCraft.PARTICLES.register("boom_1", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> PIXEL = JCraft.PARTICLES.register("pixel", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> BLOCKSPARK = JCraft.PARTICLES.register("blockspark", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> GO = JCraft.PARTICLES.register("go", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> DO = JCraft.PARTICLES.register("do", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> INVERSION = JCraft.PARTICLES.register("inversion", () -> new SimpleParticleType(false));
   RegistrySupplier<BreathParticle.Type> BREATH = JCraft.PARTICLES.register("breath", () -> BreathParticle.Type.INSTANCE);
   RegistrySupplier<SimpleParticleType> SUN_LOCK_ON = JCraft.PARTICLES.register("sun_lock_on", () -> new SimpleParticleType(false));
   RegistrySupplier<LockOnParticle.Type> LOCK_ON = JCraft.PARTICLES.register("lock_on", () -> LockOnParticle.Type.INSTANCE);
   RegistrySupplier<SimpleParticleType> PURPLE_HAZE_CLOUD = JCraft.PARTICLES.register("purple_haze_cloud", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> PURPLE_HAZE_PARTICLE = JCraft.PARTICLES.register("purple_haze_particle", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> DAMAGE_NUMBER = JCraft.PARTICLES.register("damage_number", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> HAMON_SPARK = JCraft.PARTICLES.register("hamon_spark", () -> new SimpleParticleType(false));
   RegistrySupplier<SimpleParticleType> LEMON = JCraft.PARTICLES.register("lemon", () -> new SimpleParticleType(false));
   RegistrySupplier<MoshParticle.Type> METALLICA_MOSH = JCraft.PARTICLES.register("metallica_mosh", () -> MoshParticle.Type.INSTANCE);

   static void init() {
   }
}
