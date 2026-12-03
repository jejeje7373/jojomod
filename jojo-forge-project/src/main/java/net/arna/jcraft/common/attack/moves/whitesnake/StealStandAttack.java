package net.arna.jcraft.common.attack.moves.whitesnake;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.item.StandDiscItem;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class StealStandAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<StealStandAttack<A>, A> {
   public StealStandAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (JServerConfig.EXCLUSIVE_STANDS.getValue()) {
         return targets;
      } else {
         for (LivingEntity target : targets) {
            if ((!(target instanceof Player) || JServerConfig.WS_STEAL_STANDS_FROM_PLAYERS.getValue())
               && !target.getType().is(JTagRegistry.CANNOT_TAKE_STAND_FROM)) {
               CommonStandComponent standComp = JComponentPlatformUtils.getStandComponent(target);
               StandType standType = standComp.getType();
               if (!StandTypeUtil.isNone(standType)) {
                  int skin = Mth.clamp(standComp.getSkin(), 0, standType.getData().getInfo().getSkinCount() - 1);
                  ItemStack disc = StandDiscItem.createDiscStack(standType, skin);
                  StandEntity<?, ?> stand = standComp.getStand();
                  if (stand != null) {
                     stand.desummon();
                     standComp.setStand(null);
                  }

                  standComp.setType(null);
                  if (user instanceof Player) {
                     Player player = (Player)user;
                     if (!player.addItem(disc)) {
                        player.drop(disc, false);
                     }
                  } else {
                     user.spawnAtLocation(disc);
                  }
               }
            }
         }

         return targets;
      }
   }

   @NonNull
   protected StealStandAttack<A> getThis() {
      return this;
   }

   @NonNull
   public StealStandAttack<A> copy() {
      return this.copyExtras(
         new StealStandAttack<>(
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

   @NonNull
   @Override
   public MoveType<StealStandAttack<A>> getMoveType() {
      return StealStandAttack.Type.INSTANCE.cast();
   }

   public static class Type extends AbstractSimpleAttack.Type<StealStandAttack<?>> {
      public static final StealStandAttack.Type INSTANCE = new StealStandAttack.Type();

      @NonNull
      @Override
      protected App<Mu<StealStandAttack<?>>, StealStandAttack<?>> buildCodec(Instance<StealStandAttack<?>> instance) {
         return this.attackDefault(instance, StealStandAttack::new);
      }
   }
}
