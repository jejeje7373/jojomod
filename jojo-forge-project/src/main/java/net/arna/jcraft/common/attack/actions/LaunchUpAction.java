package net.arna.jcraft.common.attack.actions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveActionType;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class LaunchUpAction extends MoveAction<LaunchUpAction, IAttacker<?, ?>> {
   private final float strength;

   @Override
   public void perform(IAttacker<?, ?> attacker, LivingEntity user, Set<LivingEntity> targets) {
      Vec3 upDir = new Vec3(GravityChangerAPI.getGravityDirection(user).step()).scale((double)(-this.strength));

      for (LivingEntity target : targets) {
         JUtils.addVelocity(target, upDir);
      }
   }

   @NonNull
   @Override
   public MoveActionType<LaunchUpAction> getType() {
      return LaunchUpAction.Type.INSTANCE;
   }

   public float getStrength() {
      return this.strength;
   }

   private LaunchUpAction(float strength) {
      this.strength = strength;
   }

   public static LaunchUpAction launchUp(float strength) {
      return new LaunchUpAction(strength);
   }

   public static final class Type extends MoveActionType<LaunchUpAction> {
      public static final LaunchUpAction.Type INSTANCE = new LaunchUpAction.Type();

      @Override
      public Codec<LaunchUpAction> getCodec() {
         return RecordCodecBuilder.create(
            instance -> instance.group(this.runMoment(), Codec.FLOAT.fieldOf("strength").forGetter(LaunchUpAction::getStrength))
                  .apply(instance, this.apply(LaunchUpAction::launchUp))
         );
      }

      private Type() {
      }
   }
}
