package net.samuel.softandwet.util;

import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.samuel.softandwet.SoftAndWetAddon;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;

public final class BubbleDamageSources {
   public static final ResourceKey<DamageType> WEAPONIZED = ResourceKey.create(Registries.DAMAGE_TYPE, SoftAndWetAddon.jcraftId("weaponized_bubble"));
   public static final ResourceKey<DamageType> BUBBLE = ResourceKey.create(Registries.DAMAGE_TYPE, SoftAndWetAddon.jcraftId("bubble"));

   private BubbleDamageSources() {
   }

   public static DamageSource weaponized(SoftAndWetBubbleEntity bubble) {
      return JDamageSources.create(bubble.level(), WEAPONIZED, bubble, bubble.getOwner());
   }

   public static DamageSource projectile(SoftAndWetBubbleEntity bubble) {
      return bubble.isWeaponizedProjectile() ? weaponized(bubble) : JDamageSources.create(bubble.level(), BUBBLE, bubble, bubble.getOwner());
   }
}
