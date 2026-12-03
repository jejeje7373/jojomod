package net.arna.jcraft.common.entity.spec;

import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.spec.SpecUserMob;
import net.arna.jcraft.common.entity.TrainingDummyEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.Level;

public class BrawlerSpecUser extends SpecUserMob {
   public BrawlerSpecUser(Level level) {
      super((EntityType<? extends PathfinderMob>)JEntityTypeRegistry.BRAWLER_SPEC_USER.get(), level);
      this.setSpecType((SpecType)JSpecTypeRegistry.BRAWLER.get());
   }

   @Override
   protected void registerGoals() {
      super.registerGoals();
      this.targetSelector.addGoal(2, new NearestAttackableTargetGoal(this, TrainingDummyEntity.class, true));
      this.targetSelector.addGoal(3, new NearestAttackableTargetGoal(this, IronGolem.class, true));
   }

   public static Builder createUserAttributes() {
      return createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.4);
   }
}
