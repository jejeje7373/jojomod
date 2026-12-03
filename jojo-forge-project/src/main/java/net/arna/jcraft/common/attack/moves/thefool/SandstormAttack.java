package net.arna.jcraft.common.attack.moves.thefool;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JBlockRegistry;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class SandstormAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<SandstormAttack<A>, A> {
   private WeakReference<LivingEntity> superTarget = new WeakReference<>(null);
   private final List<WeakReference<FallingBlockEntity>> sandEntities = new ArrayList<>();

   public SandstormAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.hitSpark = JParticleType.HIT_SPARK_3;
   }

   @NonNull
   @Override
   public MoveType<SandstormAttack<A>> getMoveType() {
      return SandstormAttack.Type.INSTANCE.cast();
   }

   @Override
   public void tick(A attacker) {
      if (attacker.hasUser()) {
         this.tickSandstorm(attacker);
      }
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (targets.isEmpty()) {
         return targets;
      } else {
         LivingEntity superTarget = JUtils.getUserIfStand(targets.stream().findFirst().orElseThrow());
         this.superTarget = new WeakReference<>(superTarget);
         Level level = attacker.getEntityWorld();
         Vec3 pos = superTarget.position();
         BlockState blockState = ((Block)JBlockRegistry.FOOLISH_SAND_BLOCK.get()).defaultBlockState();

         for (int i = 0; i < 8; i++) {
            FallingBlockEntity sand = new FallingBlockEntity(level, pos.x() + 0.5, pos.y(), pos.z() + 0.5, blockState);
            sand.time = -160;
            sand.noPhysics = true;
            sand.dropItem = false;
            sand.setBoundingBox(new AABB(0.0, 0.0, 0.0, 0.0, 0.0, 0.0));
            sand.setNoGravity(true);
            this.sandEntities.add(new WeakReference<>(sand));
            level.addFreshEntity(sand);
         }

         return targets;
      }
   }

   public void tickSandstorm(A attacker) {
      LivingEntity superTarget = this.superTarget.get();
      if (superTarget != null) {
         if (this.sandEntities.isEmpty()) {
            this.superTarget = new WeakReference<>(null);
         } else if (!superTarget.isAlive()) {
            this.superTarget = new WeakReference<>(null);
            this.discardSands(attacker);
         } else {
            superTarget.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 0, true, false));
            superTarget.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, true, false));
            int age = attacker.getBaseEntity().tickCount;
            if (age % 20 == 0) {
               for (int i = 0; i < this.sandEntities.size(); i++) {
                  WeakReference<FallingBlockEntity> entityRef = this.sandEntities.get(i);
                  FallingBlockEntity entity = entityRef == null ? null : entityRef.get();
                  if (entity != null && !entity.isRemoved()) {
                     entity.discard();
                     this.sandEntities.remove(i);
                  } else {
                     this.sandEntities.remove(i);
                     i--;
                  }
               }
            }

            RandomSource random = attacker.getBaseEntity().getRandom();
            Vec3 targetPos = superTarget.position().add(0.0, (double)(superTarget.getBbHeight() / 2.0F), 0.0);
            int ix = 0;
            int j = 1;

            for (WeakReference<FallingBlockEntity> sandRef : this.sandEntities) {
               FallingBlockEntity sand = sandRef == null ? null : sandRef.get();
               if (sand != null && !sand.isRemoved()) {
                  ix++;
                  j *= -1;
                  Vec3 newVel = sand.getDeltaMovement()
                     .scale(0.25)
                     .add(
                        targetPos.subtract(
                              sand.position()
                                 .add(
                                    random.nextDouble() - 0.5 + Math.sin((double)(age * ix) / 10.0 * (double)j),
                                    random.nextDouble() * 2.0 - 1.0,
                                    random.nextDouble() - 0.5 + Math.cos((double)(age * ix) / 10.0 * (double)j)
                                 )
                           )
                           .normalize()
                           .scale(0.5)
                     );
                  sand.setDeltaMovement(newVel);
                  sand.hurtMarked = true;
               }
            }
         }
      }
   }

   public void discardSands(A attacker) {
      this.sandEntities.stream().map(Reference::get).filter(Objects::nonNull).forEach(Entity::discard);
      this.sandEntities.clear();
   }

   @NonNull
   protected SandstormAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SandstormAttack<A> copy() {
      return this.copyExtras(
         new SandstormAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset()
         )
      );
   }

   public static class Type extends AbstractSimpleAttack.Type<SandstormAttack<?>> {
      public static final SandstormAttack.Type INSTANCE = new SandstormAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SandstormAttack<?>>, SandstormAttack<?>> buildCodec(Instance<SandstormAttack<?>> instance) {
         return this.attackDefault(instance, SandstormAttack::new);
      }
   }
}
