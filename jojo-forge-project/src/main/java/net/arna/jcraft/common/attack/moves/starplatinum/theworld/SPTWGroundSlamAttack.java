package net.arna.jcraft.common.attack.moves.starplatinum.theworld;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class SPTWGroundSlamAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<SPTWGroundSlamAttack<A>, A> {
   public SPTWGroundSlamAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<SPTWGroundSlamAttack<A>> getMoveType() {
      return SPTWGroundSlamAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      Vec3 pos = user.position();

      for (LivingEntity target : targets) {
         Vec3 launchVec = target.position().subtract(pos).normalize().scale(1.3);
         target.push(launchVec.x, launchVec.y + 0.4, launchVec.z);
         target.hurtMarked = true;
         if (target instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer));
         }
      }

      return targets;
   }

   @NonNull
   protected SPTWGroundSlamAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SPTWGroundSlamAttack<A> copy() {
      return this.copyExtras(
         new SPTWGroundSlamAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<SPTWGroundSlamAttack<?>> {
      public static final SPTWGroundSlamAttack.Type INSTANCE = new SPTWGroundSlamAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SPTWGroundSlamAttack<?>>, SPTWGroundSlamAttack<?>> buildCodec(Instance<SPTWGroundSlamAttack<?>> instance) {
         return this.attackDefault(instance, SPTWGroundSlamAttack::new);
      }
   }
}
