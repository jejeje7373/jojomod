package net.arna.jcraft.common.attack.moves.aerosmith;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractHitscanAttack;
import net.arna.jcraft.api.splatter.JSplatterManager;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.splatter.GasolineSplatter;
import net.arna.jcraft.common.util.JParticleType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class MuzzleHitscanAttack extends AbstractHitscanAttack<MuzzleHitscanAttack, AerosmithEntity> {
   private static final float HALF_PI = 1.5707964F;
   private final float originalSpread;
   private int shootCount;
   private boolean wantToContinue;

   public MuzzleHitscanAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float knockback, float range, float spread) {
      super(cooldown, windup, duration, moveDistance, damage, stun, knockback, range, spread);
      this.originalSpread = spread;
      this.cancelMoves = false;
   }

   public void onInitiate(AerosmithEntity attacker) {
      super.onInitiate(attacker);
      this.wantToContinue = true;
   }

   @NonNull
   public Set<LivingEntity> perform(AerosmithEntity attacker, LivingEntity user) {
      attacker.addOverheat(0.45F);
      this.spread = Mth.clamp(this.originalSpread + attacker.getOverheat() / 100.0F, 0.0F, 1.5707964F);
      Vec3 hitPos = attacker.isRemote()
         ? this.fire(attacker, user, attacker.position(), attacker.getLookAngle())
         : this.fire(attacker, user, user.position().add(GravityChangerAPI.getEyeOffset(user)), user.getLookAngle());
      BlockPos hitBlock = BlockPos.containing(hitPos);
      if (user.level().getBlockState(hitBlock).isAir()) {
         hitBlock = hitBlock.below();
      }

      if (!user.level().getBlockState(hitBlock).isAir()) {
         BulletHeatManager.heatBlock(user.level(), hitBlock, 20);
      }

      JSplatterManager.get(user.level()).getHit(hitPos, s -> s instanceof GasolineSplatter).forEach(s -> ((GasolineSplatter)s).lightOnFireDelayed(3));
      Vec3 eyes = attacker.getEyePosition();
      float rot = attacker.getYRot();
      double x = Math.cos(Math.toRadians((double)rot));
      double z = Math.sin(Math.toRadians((double)rot));
      int side = this.shootCount++ % 2 * 2 - 1;
      JCraft.createParticle(
         (ServerLevel)user.level(),
         eyes.x() + 0.6 * (double)side * x - 0.2 * z,
         eyes.y() - 0.8,
         eyes.z() + 0.6 * (double)side * z + 0.2 * x,
         JParticleType.HIT_SPARK_1
      );
      return Set.of();
   }

   public void onUserMoveInput(AerosmithEntity attacker, MoveInputType type, boolean pressed, boolean moveInitiated) {
      super.onUserMoveInput(attacker, type, pressed, moveInitiated);
      if (this.getMoveClass() == type.getMoveClass() && !pressed) {
         this.wantToContinue = false;
      }
   }

   public void tick(AerosmithEntity attacker) {
      super.tick(attacker);
      if (attacker.getCurrentMove() == this) {
         if (this.wantToContinue && attacker.getMoveStun() < 1) {
            attacker.cancelMove(false);
            attacker.initMove(this.getMoveClass());
         }
      } else {
         this.wantToContinue = false;
      }
   }

   public void onDeactivate(AerosmithEntity attacker) {
      super.onDeactivate(attacker);
      if (!this.wantToContinue) {
         attacker.stopVolaSound();
      }
   }

   protected Vec3 hitscanTraceParticleOrigin(AerosmithEntity attacker) {
      Vec3 eyes = attacker.getEyePosition();
      float rot = attacker.getYRot();
      double x = Math.cos(Math.toRadians((double)rot));
      double z = Math.sin(Math.toRadians((double)rot));
      int side = this.shootCount % 2 * 2 - 1;
      return new Vec3(eyes.x() + 0.6 * (double)side * x - 0.2 * z, eyes.y() - 0.8, eyes.z() + 0.6 * (double)side * z + 0.2 * x);
   }

   protected Vec3 hitscanTraceParticleVelocity(AerosmithEntity attacker, Vec3 goal) {
      Vec3 start = this.hitscanTraceParticleOrigin(attacker);
      return goal.subtract(start).scale(0.16);
   }

   protected float getBlockDestructionMultiplier(AerosmithEntity attacker) {
      return super.getBlockDestructionMultiplier(attacker) * Mth.clamp(1.0F - attacker.getOverheat() / 100.0F, 0.0F, 1.0F);
   }

   @NonNull
   @Override
   public MoveType<MuzzleHitscanAttack> getMoveType() {
      return MuzzleHitscanAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected MuzzleHitscanAttack getThis() {
      return this;
   }

   @NonNull
   public MuzzleHitscanAttack copy() {
      return this.copyExtras(
         new MuzzleHitscanAttack(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getKnockback(),
            this.getRange(),
            this.originalSpread
         )
      );
   }

   public static class Type extends AbstractHitscanAttack.Type<MuzzleHitscanAttack> {
      public static final MuzzleHitscanAttack.Type INSTANCE = new MuzzleHitscanAttack.Type();

      @NonNull
      @Override
      protected App<Mu<MuzzleHitscanAttack>, MuzzleHitscanAttack> buildCodec(Instance<MuzzleHitscanAttack> instance) {
         return this.hitscanDefault(instance, MuzzleHitscanAttack::new);
      }
   }
}
