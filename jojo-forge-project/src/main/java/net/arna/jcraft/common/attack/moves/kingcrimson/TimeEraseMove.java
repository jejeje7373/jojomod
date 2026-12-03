package net.arna.jcraft.common.attack.moves.kingcrimson;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.lang.ref.WeakReference;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.ai.AttackerBrainInfo;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.entity.PlayerCloneEntity;
import net.arna.jcraft.common.entity.stand.KingCrimsonEntity;
import net.arna.jcraft.common.network.s2c.ShaderActivationPacket;
import net.arna.jcraft.common.network.s2c.ShaderDeactivationPacket;
import net.arna.jcraft.common.tickable.JEnemies;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

public final class TimeEraseMove extends AbstractMove<TimeEraseMove, KingCrimsonEntity> {
   private WeakReference<Mob> doppelganger;
   private final int erasureDuration;

   public TimeEraseMove(int cooldown, int windup, int duration, float moveDistance, int erasureDuration) {
      super(cooldown, windup, duration, moveDistance);
      this.erasureDuration = erasureDuration;
   }

   @NonNull
   @Override
   public MoveType<TimeEraseMove> getMoveType() {
      return TimeEraseMove.Type.INSTANCE;
   }

   public void onInitiate(KingCrimsonEntity attacker) {
      super.onInitiate(attacker);
      if (attacker.getUser() instanceof ServerPlayer player) {
         player.connection
            .send(
               new ClientboundSoundPacket(
                  BuiltInRegistries.SOUND_EVENT.wrapAsHolder((SoundEvent)JSoundRegistry.TIME_ERASE.get()),
                  SoundSource.PLAYERS,
                  attacker.getX(),
                  attacker.getY(),
                  attacker.getZ(),
                  1.0F,
                  1.0F,
                  0L
               )
            );
      }
   }

   public void tick(KingCrimsonEntity attacker) {
      if (attacker.hasUser()) {
         this.tickTimeErase(attacker);
      }
   }

   @NonNull
   public Set<LivingEntity> perform(KingCrimsonEntity attacker, LivingEntity user) {
      attacker.setTETime(this.erasureDuration);
      attacker.setCurrentMove(null);
      Mob doppelganger = null;
      if (user instanceof ServerPlayer player) {
         ShaderActivationPacket.send(player, attacker, 0, 120, ShaderActivationPacket.Type.CRIMSON);
         PlayerCloneEntity clone = new PlayerCloneEntity(attacker.level());
         clone.setShouldRenderForMaster(false);
         clone.disableDrops();
         clone.disableItemExchange();
         clone.setKind(PlayerCloneEntity.CloneKind.KING_CRIMSON);
         clone.setMaster(player);
         doppelganger = clone;
      } else if (user instanceof Mob mob) {
         doppelganger = JUtils.mobCloneOf(mob);
      }

      this.doppelganger = new WeakReference<>(doppelganger);
      if (doppelganger == null) {
         return Set.of();
      } else {
         doppelganger.copyPosition(user);
         doppelganger.setYHeadRot(user.getYHeadRot());
         doppelganger.setYBodyRot(user.getVisualRotationYInDegrees());
         doppelganger.setItemSlot(EquipmentSlot.MAINHAND, user.getMainHandItem().copy());
         doppelganger.setItemSlot(EquipmentSlot.OFFHAND, user.getOffhandItem().copy());
         doppelganger.setItemSlot(EquipmentSlot.HEAD, user.getItemBySlot(EquipmentSlot.HEAD).copy());
         doppelganger.setItemSlot(EquipmentSlot.CHEST, user.getItemBySlot(EquipmentSlot.CHEST).copy());
         doppelganger.setItemSlot(EquipmentSlot.LEGS, user.getItemBySlot(EquipmentSlot.LEGS).copy());
         doppelganger.setItemSlot(EquipmentSlot.FEET, user.getItemBySlot(EquipmentSlot.FEET).copy());
         doppelganger.setHealth(user.getHealth());
         doppelganger.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 32767, 9, true, false));
         this.summonFakeKC(attacker);
         doppelganger.setTarget(user.getLastHurtByMob());
         JEnemies.add(doppelganger, new AttackerBrainInfo(0));
         attacker.level().addFreshEntity(doppelganger);
         return Set.of();
      }
   }

   private void summonFakeKC(KingCrimsonEntity attacker) {
      Mob doppelganger = this.doppelganger == null ? null : this.doppelganger.get();
      CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(doppelganger);
      standData.setTypeAndSkin(attacker.getStandType(), attacker.getSkin(), false);
      StandEntity<?, ?> clone = JCraft.summon(attacker.level(), doppelganger);
      if (clone != null) {
         clone.blocking = true;
         clone.setMoveStun(32767);
         clone.setSilent(true);
      }
   }

   public void tickTimeErase(KingCrimsonEntity attacker) {
      LivingEntity user = attacker.getUserOrThrow();
      int teTime = attacker.getTETime();
      if (teTime > 0) {
         attacker.setTETime(--teTime);
         if (attacker.blocking
            || attacker.getCurrentMove() != null
               && !(attacker.getCurrentMove() instanceof TossChargeMove)
               && !(attacker.getCurrentMove() instanceof TossMove)
               && attacker.getMoveStun() < attacker.getCurrentMove().getWindupPoint() * 3 / 2) {
            this.cancelTE(attacker);
         }

         user.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 10, 9, true, false));
         user.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 10, 0, true, false));
         user.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
         AABB noBox = new AABB(0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
         user.setBoundingBox(noBox);
         user.noPhysics = true;
         if (teTime <= 0 && user instanceof ServerPlayer player) {
            player.connection
               .send(
                  new ClientboundSoundPacket(
                     BuiltInRegistries.SOUND_EVENT.wrapAsHolder((SoundEvent)JSoundRegistry.TIME_ERASE_EXIT.get()),
                     SoundSource.PLAYERS,
                     attacker.getX(),
                     attacker.getY(),
                     attacker.getZ(),
                     1.0F,
                     1.0F,
                     0L
                  )
               );
         }
      }

      Mob doppelganger = this.doppelganger == null ? null : this.doppelganger.get();
      if (teTime <= 0 && doppelganger != null) {
         doppelganger.discard();
      }

      attacker.setSilent(teTime > 0);
      if (user.hasCustomName()) {
         user.setCustomNameVisible(teTime <= 0);
      }
   }

   public void cancelTE(KingCrimsonEntity attacker) {
      LivingEntity user = attacker.getUserOrThrow();
      CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(user);
      cooldowns.setCooldown(CooldownType.STAND_ULTIMATE, cooldowns.getCooldown(CooldownType.STAND_ULTIMATE) - attacker.getTETime() * 2);
      attacker.setTETime(0);
      Mob doppelganger = this.doppelganger == null ? null : this.doppelganger.get();
      if (doppelganger != null) {
         doppelganger.discard();
      }

      if (user instanceof ServerPlayer serverPlayer) {
         ShaderDeactivationPacket.send(serverPlayer, ShaderActivationPacket.Type.CRIMSON);
         serverPlayer.connection
            .send(
               new ClientboundSoundPacket(
                  BuiltInRegistries.SOUND_EVENT.wrapAsHolder((SoundEvent)JSoundRegistry.TIME_ERASE_EXIT.get()),
                  SoundSource.PLAYERS,
                  attacker.getX(),
                  attacker.getY(),
                  attacker.getZ(),
                  1.0F,
                  1.0F,
                  0L
               )
            );
      }
   }

   @NonNull
   protected TimeEraseMove getThis() {
      return this;
   }

   @NonNull
   public TimeEraseMove copy() {
      return this.copyExtras(new TimeEraseMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getErasureDuration()));
   }

   public WeakReference<Mob> getDoppelganger() {
      return this.doppelganger;
   }

   public int getErasureDuration() {
      return this.erasureDuration;
   }

   public static class Type extends AbstractMove.Type<TimeEraseMove> {
      public static final TimeEraseMove.Type INSTANCE = new TimeEraseMove.Type();

      @NonNull
      @Override
      protected App<Mu<TimeEraseMove>, TimeEraseMove> buildCodec(Instance<TimeEraseMove> instance) {
         return this.baseDefault(instance)
            .and(Codec.INT.fieldOf("erasure_duration").forGetter(TimeEraseMove::getErasureDuration))
            .apply(instance, this.applyExtras(TimeEraseMove::new));
      }
   }
}
