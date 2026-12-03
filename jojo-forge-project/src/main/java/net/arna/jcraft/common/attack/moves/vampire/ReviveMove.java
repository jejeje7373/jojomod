package net.arna.jcraft.common.attack.moves.vampire;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JStatRegistry;
import net.arna.jcraft.common.tickable.Revivables;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

public final class ReviveMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<ReviveMove<A>, A> {
   public ReviveMove(int cooldown, int windup, int duration, float reviveDistance) {
      super(cooldown, windup, duration, reviveDistance);
   }

   @NonNull
   @Override
   public MoveType<ReviveMove<A>> getMoveType() {
      return ReviveMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      MinecraftServer server = user.getServer();
      if (server == null) {
         return Set.of();
      } else {
         ServerLevel serverWorld = server.getLevel(user.level().dimension());
         if (serverWorld == null) {
            return Set.of();
         } else {
            for (Revivables.ReviveData revivable : Revivables.getAround(user.position(), (double)this.getMoveDistance())) {
               EntityType<?> entityType = revivable.getType();
               if (entityType.is(EntityTypeTags.RAIDERS) || entityType.equals(EntityType.VILLAGER)) {
                  entityType = EntityType.ZOMBIE_VILLAGER;
               }

               if (entityType.equals(EntityType.PLAYER)) {
                  entityType = EntityType.ZOMBIE;
               }

               Entity entity = entityType.create(serverWorld);
               if (entity instanceof LivingEntity living) {
                  living.skipDropExperience();
                  if (!isBoss(living) && living.isInvertedHealAndHarm()) {
                     entity.setPos(revivable.getPos());
                     entity.tickCount = 1;
                     if (user instanceof ServerPlayer serverPlayer) {
                        JComponentPlatformUtils.getMiscData(living).setSlavedTo(serverPlayer.getUUID());
                        serverPlayer.awardStat((ResourceLocation)JStatRegistry.VAMPIRE_REVIVES.get());
                     }

                     serverWorld.addFreshEntity(entity);
                     Revivables.removeRevivable(revivable);
                  }
               }
            }

            return Set.of();
         }
      }
   }

   public static boolean isBoss(LivingEntity living) {
      return living.getMaxHealth() >= 80.0F;
   }

   @NonNull
   protected ReviveMove<A> getThis() {
      return this;
   }

   @NonNull
   public ReviveMove<A> copy() {
      return this.copyExtras(new ReviveMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<ReviveMove<?>> {
      public static final ReviveMove.Type INSTANCE = new ReviveMove.Type();

      @NonNull
      @Override
      protected App<Mu<ReviveMove<?>>, ReviveMove<?>> buildCodec(Instance<ReviveMove<?>> instance) {
         return this.baseDefault(instance, ReviveMove::new);
      }
   }
}
