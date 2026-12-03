package net.arna.jcraft.api.registry;

import dev.architectury.registry.registries.RegistrySupplier;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.effects.BleedingEffect;
import net.arna.jcraft.common.effects.DazedStatusEffect;
import net.arna.jcraft.common.effects.ExhaustionEffect;
import net.arna.jcraft.common.effects.FlammableEffect;
import net.arna.jcraft.common.effects.HypoxiaEffect;
import net.arna.jcraft.common.effects.KnockdownStatusEffect;
import net.arna.jcraft.common.effects.OutOfBodyEffect;
import net.arna.jcraft.common.effects.PurpleInfectionEffect;
import net.arna.jcraft.common.effects.SpeclessEffect;
import net.arna.jcraft.common.effects.StandlessEffect;
import net.arna.jcraft.common.effects.WSPoisonEffect;
import net.arna.jcraft.common.effects.WaterWalkingEffect;
import net.arna.jcraft.common.effects.WeightlessStatusEffect;
import net.minecraft.world.effect.MobEffect;

public interface JStatusRegistry {
   RegistrySupplier<MobEffect> DAZED = JCraft.EFFECTS.register("dazed", DazedStatusEffect::new);
   RegistrySupplier<MobEffect> KNOCKDOWN = JCraft.EFFECTS.register("knockdown", KnockdownStatusEffect::new);
   RegistrySupplier<MobEffect> WSPOISON = JCraft.EFFECTS.register("ws_poison", WSPoisonEffect::new);
   RegistrySupplier<MobEffect> STANDLESS = JCraft.EFFECTS.register("standless", StandlessEffect::new);
   RegistrySupplier<MobEffect> SPECLESS = JCraft.EFFECTS.register("specless", SpeclessEffect::new);
   RegistrySupplier<MobEffect> OUT_OF_BODY = JCraft.EFFECTS.register("out_of_body", OutOfBodyEffect::new);
   RegistrySupplier<MobEffect> WEIGHTLESS = JCraft.EFFECTS.register("weightless", WeightlessStatusEffect::new);
   RegistrySupplier<MobEffect> BLEEDING = JCraft.EFFECTS.register("jbleeding", BleedingEffect::new);
   RegistrySupplier<MobEffect> PHPOISON = JCraft.EFFECTS.register("phpoison", PurpleInfectionEffect::new);
   RegistrySupplier<MobEffect> HYPOXIA = JCraft.EFFECTS.register("hypoxia", HypoxiaEffect::new);
   RegistrySupplier<WaterWalkingEffect> WATER_WALKING = JCraft.EFFECTS.register("water_walking", WaterWalkingEffect::new);
   RegistrySupplier<MobEffect> FLAMMABLE = JCraft.EFFECTS.register("flammable", FlammableEffect::new);
   RegistrySupplier<MobEffect> EXHAUSTION = JCraft.EFFECTS.register("exhaustion", ExhaustionEffect::new);

   static void init() {
   }
}
