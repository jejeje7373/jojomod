package net.arna.jcraft.common.attack.moves.goldexperience;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.common.entity.projectile.GETreeEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.JParticleType;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class TreeAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<TreeAttack<A>, A> {
   public TreeAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.hitSpark = JParticleType.HIT_SPARK_2;
   }

   @NotNull
   @Override
   public MoveType<TreeAttack<A>> getMoveType() {
      return TreeAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      Vec3 direction = user.getLookAngle();
      LivingEntity baseEntity = attacker.getBaseEntity();
      GETreeEntity tree = new GETreeEntity(baseEntity.level(), user, direction.scale(1.2));
      Direction gravity = GravityChangerAPI.getGravityDirection(baseEntity);
      GravityChangerAPI.setDefaultGravityDirection(tree, gravity);
      Vec3 midPos = RotationUtil.vecPlayerToWorld(0.0, (double)baseEntity.getBbHeight() * 0.25, 0.0, gravity);
      double e = direction.x;
      double f = direction.y;
      double g = direction.z;
      double l = direction.horizontalDistance();
      tree.moveTo(
         baseEntity.getX() + midPos.x,
         baseEntity.getY() + midPos.y,
         baseEntity.getZ() + midPos.z,
         (float)(Mth.atan2(e, g) * 57.2957763671875),
         (float)(Mth.atan2(f, l) * 57.2957763671875)
      );
      baseEntity.level().addFreshEntity(tree);
      return targets;
   }

   @NonNull
   protected TreeAttack<A> getThis() {
      return this;
   }

   @NonNull
   public TreeAttack<A> copy() {
      return this.copyExtras(
         new TreeAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<TreeAttack<?>> {
      public static final TreeAttack.Type INSTANCE = new TreeAttack.Type();

      @NotNull
      @Override
      protected App<Mu<TreeAttack<?>>, TreeAttack<?>> buildCodec(Instance<TreeAttack<?>> instance) {
         return this.attackDefault(instance, TreeAttack::new);
      }
   }
}
