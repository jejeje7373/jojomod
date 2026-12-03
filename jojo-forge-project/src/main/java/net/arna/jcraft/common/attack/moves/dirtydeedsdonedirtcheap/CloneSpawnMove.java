package net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.entity.PlayerCloneEntity;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;

public final class CloneSpawnMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<CloneSpawnMove<A>, A> {
   private CloneSpawnMove.CloneType cloneType = CloneSpawnMove.CloneType.SWORD;

   public CloneSpawnMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NotNull
   @Override
   public MoveType<CloneSpawnMove<A>> getMoveType() {
      return CloneSpawnMove.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      this.cloneType = CloneSpawnMove.CloneType.SWORD;
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      ItemStack weapon = this.cloneType.weapon.getDefaultInstance();
      if (weapon.isDamageableItem()) {
         weapon.setDamageValue(weapon.getMaxDamage());
      }

      if (user instanceof ServerPlayer playerEntity) {
         PlayerCloneEntity clone = new PlayerCloneEntity(baseEntity.level());
         clone.copyPosition(playerEntity);
         clone.setMaster(playerEntity);
         clone.disableDrops();
         clone.disableExperience();
         baseEntity.level().addFreshEntity(clone);
         clone.setItemSlot(EquipmentSlot.MAINHAND, weapon);
         JComponentPlatformUtils.getStandComponent(clone).setType((StandType)JStandTypeRegistry.NONE.get());
      } else if (user instanceof Mob mob) {
         EntityType<?> entityType = mob.getType();
         Mob newMob = (Mob)entityType.create(baseEntity.level());
         if (newMob == null) {
            JCraft.LOGGER.error("Failed to create D4C clone mob of type {} in world {}", entityType, baseEntity.level());
            return Set.of();
         }

         newMob.copyPosition(mob);
         newMob.setBaby(mob.isBaby());
         if (mob.hasCustomName()) {
            newMob.setCustomName(mob.getCustomName());
            newMob.setCustomNameVisible(mob.isCustomNameVisible());
         }

         newMob.tickCount = mob.tickCount;
         baseEntity.level().addFreshEntity(newMob);
         newMob.setItemSlot(EquipmentSlot.MAINHAND, weapon);
         JComponentPlatformUtils.getStandComponent(newMob).setType((StandType)JStandTypeRegistry.NONE.get());
      }

      return Set.of();
   }

   @Override
   public boolean onInitMove(A attacker, MoveClass moveClass) {
      switch (moveClass) {
         case SPECIAL1:
            this.cloneType = CloneSpawnMove.CloneType.AXE;
            break;
         case SPECIAL2:
            this.cloneType = CloneSpawnMove.CloneType.BOW;
            break;
         case SPECIAL3:
            this.cloneType = CloneSpawnMove.CloneType.EMPTY;
            break;
         default:
            return false;
      }

      return true;
   }

   @NonNull
   protected CloneSpawnMove<A> getThis() {
      return this;
   }

   @NonNull
   public CloneSpawnMove<A> copy() {
      return this.copyExtras(new CloneSpawnMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static enum CloneType {
      SWORD(Items.IRON_SWORD),
      AXE(Items.WOODEN_AXE),
      BOW(Items.BOW),
      EMPTY(Items.AIR);

      public final Item weapon;

      private CloneType(Item weapon) {
         this.weapon = weapon;
      }
   }

   public static class Type extends AbstractMove.Type<CloneSpawnMove<?>> {
      public static final CloneSpawnMove.Type INSTANCE = new CloneSpawnMove.Type();

      @NotNull
      @Override
      protected App<Mu<CloneSpawnMove<?>>, CloneSpawnMove<?>> buildCodec(Instance<CloneSpawnMove<?>> instance) {
         return this.baseDefault(instance, CloneSpawnMove::new);
      }
   }
}
