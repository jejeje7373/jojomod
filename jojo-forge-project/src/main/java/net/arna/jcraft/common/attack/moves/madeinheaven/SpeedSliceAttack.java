package net.arna.jcraft.common.attack.moves.madeinheaven;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.stand.MadeInHeavenEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class SpeedSliceAttack extends AbstractMove<SpeedSliceAttack, MadeInHeavenEntity> {
   private final float damage;
   private final float hitboxSize;
   private final float knockback;

   public SpeedSliceAttack(int cooldown, int windup, int duration, float moveDistance, float damage, float hitboxSize, float knockback) {
      super(cooldown, windup, duration, moveDistance);
      this.damage = damage;
      this.hitboxSize = hitboxSize;
      this.knockback = knockback;
      this.ranged = true;
      this.mobilityType = MobilityType.TELEPORT;
   }

   @NonNull
   @Override
   public MoveType<SpeedSliceAttack> getMoveType() {
      return SpeedSliceAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(MadeInHeavenEntity attacker, LivingEntity user) {
      return doSpeedSlice(
         attacker,
         user.getEyePosition(),
         user.getEyePosition().add(user.getLookAngle().scale(8.0)),
         this.getDamage(),
         this.getKnockback(),
         this.getHitboxSize(),
         20,
         1
      );
   }

   public static Set<LivingEntity> doSpeedSlice(
      MadeInHeavenEntity attacker, Vec3 start, Vec3 end, float damage, float knockback, float size, int stunTicks, int stunType
   ) {
      Level world = attacker.level();
      LivingEntity user = attacker.getUserOrThrow();
      HitResult hitResult = world.clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, user));
      Vec3 pos1 = user.position();
      Vec3 pos2 = hitResult.getLocation();
      Vec3 towardsVec = pos2.subtract(pos1);
      Vec3 kbVec = towardsVec.normalize();
      DamageSource playerSource = world.damageSources().mobAttack(user);
      user.teleportToWithTicket(pos2.x, pos2.y, pos2.z);
      Set<LivingEntity> targets = new HashSet<>();
      double count = (double)Math.round(pos1.distanceTo(pos2));

      for (int i = 0; (double)i < count; i++) {
         Vec3 curPos = pos1.add(towardsVec.scale((double)i / count));
         Vec3 vec1 = curPos.add((double)(-size), (double)(-size), (double)(-size));
         Vec3 vec2 = curPos.add((double)size, (double)size, (double)size);
         JUtils.displayHitbox(world, vec1, vec2);
         List<LivingEntity> hurt = world.getEntitiesOfClass(LivingEntity.class, new AABB(vec1, vec2), EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(e -> e != attacker && e != user));
         hurt.removeIf(targets::contains);
         targets.addAll(hurt);
      }

      for (LivingEntity ent : targets) {
         LivingEntity target = JUtils.getUserIfStand(ent);
         Attacks.damageLogic(
            world,
            target,
            new AttackData(
               kbVec.scale((double)knockback).add(0.0, (double)(knockback / 4.0F), 0.0),
               stunTicks,
               stunType,
               false,
               damage,
               true,
               (int)(4.0F + damage),
               playerSource,
               user,
               CommonHitPropertyComponent.HitAnimation.MID,
               attacker.getMoveUsage(),
               false,
               false
            )
         );
      }

      if (attacker.getAccelTime() > 0 && !targets.isEmpty()) {
         attacker.incrementSpeedometer();
      }

      attacker.playSound((SoundEvent)JSoundRegistry.MIH_ZOOM.get(), 1.0F, 1.0F);
      return targets;
   }

   @NonNull
   protected SpeedSliceAttack getThis() {
      return this;
   }

   @NonNull
   public SpeedSliceAttack copy() {
      return this.copyExtras(
         new SpeedSliceAttack(
            this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getDamage(), this.getHitboxSize(), this.getKnockback()
         )
      );
   }

   public float getDamage() {
      return this.damage;
   }

   public float getHitboxSize() {
      return this.hitboxSize;
   }

   public float getKnockback() {
      return this.knockback;
   }

   public static class Type extends AbstractMove.Type<SpeedSliceAttack> {
      public static final SpeedSliceAttack.Type INSTANCE = new SpeedSliceAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SpeedSliceAttack>, SpeedSliceAttack> buildCodec(Instance<SpeedSliceAttack> instance) {
         return this.baseDefault(instance)
            .and(
               instance.group(
                  Codec.FLOAT.fieldOf("damage").forGetter(SpeedSliceAttack::getDamage),
                  Codec.FLOAT.fieldOf("hitbox_size").forGetter(SpeedSliceAttack::getHitboxSize),
                  Codec.FLOAT.fieldOf("knockback").forGetter(SpeedSliceAttack::getKnockback)
               )
            )
            .apply(instance, this.applyExtras(SpeedSliceAttack::new));
      }
   }
}
