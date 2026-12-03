package net.arna.jcraft.common.entity.damage;

import javax.annotation.Nullable;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.stand.StandEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Contract;

public class JDamageSources {
   public static final ResourceKey<DamageType> SPEC = createDamageType("spec");
   public static final ResourceKey<DamageType> STAND = createDamageType("stand");
   public static final ResourceKey<DamageType> WHITE_SNAKE_POISON = createDamageType("wspoison");
   public static final ResourceKey<DamageType> BLEEDING = createDamageType("jbleeding");
   public static final ResourceKey<DamageType> PHPOISON = createDamageType("phpoison");
   public static final ResourceKey<DamageType> AP_BULLET = createDamageType("armor_piercing_bullet");

   public static ResourceKey<DamageType> createDamageType(String name) {
      return ResourceKey.create(Registries.DAMAGE_TYPE, JCraft.id(name));
   }

   public static DamageSource create(Level world, ResourceKey<DamageType> key, @Nullable Entity source, @Nullable Entity attacker) {
      return new DamageSource(world.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key), source, attacker);
   }

   public static DamageSource create(Level world, ResourceKey<DamageType> key, @Nullable Entity attacker) {
      return new DamageSource(world.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key), attacker);
   }

   public static DamageSource create(Level world, ResourceKey<DamageType> key) {
      return new DamageSource(world.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key));
   }

   @NonNull
   public static DamageSource spec(LivingEntity attacker) {
      return create(attacker.level(), SPEC, attacker);
   }

   @NonNull
   public static DamageSource stand(StandEntity<?, ?> stand) {
      return create(stand.level(), STAND, stand.getUser());
   }

   @Contract(
      value = "_ -> new",
      pure = true
   )
   @NonNull
   public static DamageSource whitesnakePoison(Entity user) {
      return create(user.level(), WHITE_SNAKE_POISON, user);
   }

   @NonNull
   public static DamageSource bleeding(Level world) {
      return create(world, BLEEDING);
   }

   @NonNull
   public static DamageSource phpoison(Level world) {
      return create(world, PHPOISON);
   }

   @NonNull
   public static DamageSource apBullet(Level world, Entity attacker) {
      return create(world, AP_BULLET, attacker);
   }

   @NonNull
   public static DamageSource phpoison(Level world, Entity attacker) {
      return create(world, PHPOISON, attacker);
   }
}
