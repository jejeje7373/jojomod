package net.arna.jcraft.common.attack.moves.thefool;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import io.netty.buffer.Unpooled;
import java.lang.ref.WeakReference;
import java.util.Collection;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.entity.PlayerCloneEntity;
import net.arna.jcraft.common.entity.stand.TheFoolEntity;
import net.arna.jcraft.common.network.s2c.ServerChannelFeedbackPacket;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.phys.Vec3;

public final class SandCloneMove extends AbstractMove<SandCloneMove, TheFoolEntity> {
   private WeakReference<Mob> sandClone = new WeakReference<>(null);

   public SandCloneMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<SandCloneMove> getMoveType() {
      return SandCloneMove.Type.INSTANCE;
   }

   public void tick(TheFoolEntity attacker) {
      if (attacker.hasUser()) {
         this.tickClone(attacker);
      }
   }

   @NonNull
   public Set<LivingEntity> perform(TheFoolEntity attacker, LivingEntity user) {
      Vec3 pos = user.getEyePosition();
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      buf.writeShort(11);
      buf.writeDouble(pos.x);
      buf.writeDouble(pos.y);
      buf.writeDouble(pos.z);
      buf.writeDouble(2.0);
      Collection<ServerPlayer> nearby = JUtils.around((ServerLevel)attacker.level(), pos, 128.0);

      for (ServerPlayer serverPlayer : nearby) {
         if (serverPlayer != user && serverPlayer.closerThan(user, 4.0)) {
            serverPlayer.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, true, false));
         }
      }

      ServerChannelFeedbackPacket.send(nearby, buf);
      Mob newClone = null;
      if (user.isShiftKeyDown()) {
         for (int i = 0; i < 32; i++) {
            double y = 0.4;
            double h = (double)i * 3.1415 / 8.0;
            double hDiv = 5.0;
            if (i >= 16) {
               y = 0.8;
               hDiv = 9.5;
            }

            TheFoolEntity.createFoolishSand(attacker.level(), attacker, attacker.blockPosition(), new Vec3(Math.sin(h) / hDiv, y, Math.cos(h) / hDiv));
         }

         return Set.of();
      } else {
         if (user instanceof ServerPlayer player) {
            PlayerCloneEntity playerCloneEntity = new PlayerCloneEntity(attacker.level());
            playerCloneEntity.copyPosition(player);
            playerCloneEntity.setMaster(player);
            playerCloneEntity.markSand();
            playerCloneEntity.setItemSlot(EquipmentSlot.HEAD, user.getItemBySlot(EquipmentSlot.HEAD).copy());
            playerCloneEntity.setItemSlot(EquipmentSlot.CHEST, user.getItemBySlot(EquipmentSlot.CHEST).copy());
            playerCloneEntity.setItemSlot(EquipmentSlot.LEGS, user.getItemBySlot(EquipmentSlot.LEGS).copy());
            playerCloneEntity.setItemSlot(EquipmentSlot.FEET, user.getItemBySlot(EquipmentSlot.FEET).copy());
            playerCloneEntity.setAllowItemExchange(false);
            playerCloneEntity.disableDrops();
            newClone = playerCloneEntity;
            this.setSandClone(playerCloneEntity);
         } else if (user instanceof Mob mob) {
            this.setSandClone(newClone = JUtils.mobCloneOf(mob));
         }

         if (newClone != null) {
            attacker.level().addFreshEntity(newClone);
         }

         return Set.of();
      }
   }

   public void tickClone(TheFoolEntity attacker) {
      Mob sandClone = this.sandClone.get();
      if (sandClone != null && sandClone.tickCount > 200) {
         this.setSandClone(null);
      }
   }

   public void discardClone(TheFoolEntity attacker) {
      Mob clone = this.sandClone.get();
      if (clone != null) {
         clone.discard();
      }
   }

   private void setSandClone(Mob clone) {
      Mob currentSandClone = this.sandClone.get();
      if (currentSandClone != null) {
         currentSandClone.kill();
      }

      this.sandClone = new WeakReference<>(clone);
      if (clone != null) {
         JComponentPlatformUtils.getStandComponent(clone).setType((StandType)JStandTypeRegistry.NONE.get());
         applySandCloneModifiers(clone);
      }
   }

   public static void applySandCloneModifiers(LivingEntity entity) {
      if (entity == null) {
         JCraft.LOGGER.error("Tried to apply sand clone attribute modifiers to invalid entity!");
      } else {
         AttributeInstance maxHealthAttribute = entity.getAttribute(Attributes.MAX_HEALTH);
         if (maxHealthAttribute == null) {
            JCraft.LOGGER.error("Tried to apply sand clone attribute modifiers to entity with no max health attribute!");
         } else {
            maxHealthAttribute.addPermanentModifier(new AttributeModifier("Sand Clone Max Health Modifier", -1.0, Operation.MULTIPLY_TOTAL));
         }
      }
   }

   @NonNull
   protected SandCloneMove getThis() {
      return this;
   }

   @NonNull
   public SandCloneMove copy() {
      return this.copyExtras(new SandCloneMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<SandCloneMove> {
      public static final SandCloneMove.Type INSTANCE = new SandCloneMove.Type();

      @NonNull
      @Override
      protected App<Mu<SandCloneMove>, SandCloneMove> buildCodec(Instance<SandCloneMove> instance) {
         return this.baseDefault(instance, SandCloneMove::new);
      }
   }
}
