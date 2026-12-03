package net.arna.jcraft.common.component.impl.living;

import java.util.UUID;
import lombok.NonNull;
import net.arna.jcraft.api.component.living.CommonMiscComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class CommonMiscComponentImpl implements CommonMiscComponent {
   private final LivingEntity entity;
   private Vec3 desiredVelocity = Vec3.ZERO;
   @Nullable
   private UUID slavedTo = null;
   private LivingEntity master = null;
   private int damageTimer;
   private int knifeTimer;
   private int stuckKnifeCount;
   private int armoredHitTicks;
   private int hoverTime;
   private boolean prevNoGrav;
   private float attackSpeedMult;
   private float metallicaIron = 80.0F;
   private float aerosmithOverheat = 0.0F;

   public CommonMiscComponentImpl(LivingEntity entity) {
      this.entity = entity;
   }

   @Override
   public void updateRemoteInputs(int forward, int sideways, boolean jumping) {
      if (this.entity instanceof Player player) {
         Vec3 var8 = new Vec3((double)forward, 0.0, (double)sideways).normalize();
         Vec3 rotVec = player.getLookAngle();
         rotVec = new Vec3(rotVec.x, 0.0, rotVec.z).normalize();
         float moveSpeed = player.getSpeed();
         this.desiredVelocity = rotVec.scale(var8.x * (double)moveSpeed)
            .add(rotVec.yRot(1.5707963F).scale(var8.z * (double)moveSpeed));
         if (jumping && player.onGround()) {
            this.desiredVelocity = this.desiredVelocity.add(0.0, (double)(player.getJumpBoostPower() * 0.42F), 0.0);
         }
      }
   }

   @Override
   public void setSlavedTo(UUID slavedTo) {
      this.slavedTo = slavedTo;
      this.sync(this.entity);
   }

   @Override
   public void startDamageTimer() {
      this.damageTimer = 1200;
      this.sync(this.entity);
   }

   @Override
   public boolean isOnDamageTimer() {
      return this.damageTimer > 0;
   }

   @Override
   public void setHoverTime(int hoverTime) {
      this.hoverTime = hoverTime;
   }

   @Override
   public boolean getPrevNoGrav() {
      return this.prevNoGrav;
   }

   @Override
   public void setPrevNoGrav(boolean prevNoGrav) {
      this.prevNoGrav = prevNoGrav;
   }

   @Override
   public void stab() {
      if (++this.stuckKnifeCount > 16) {
         this.stuckKnifeCount = 16;
      }

      this.updateKnifeTimer();
   }

   @Override
   public void displayArmoredHit() {
      this.entity.playSound((SoundEvent)JSoundRegistry.ARMORED_HIT.get(), 1.0F, 1.0F);
      this.armoredHitTicks = 10;
      this.sync(this.entity);
   }

   @Override
   public void setAttackSpeedMult(float speedMult) {
      this.attackSpeedMult = speedMult;
      this.sync(this.entity);
   }

   public void tick() {
      if (this.damageTimer > 0) {
         this.damageTimer--;
      }

      if (this.armoredHitTicks > 0) {
         this.armoredHitTicks--;
      }

      if (!this.entity.level().isClientSide()) {
         if (this.slavedTo != null) {
            if (this.master == null) {
               if (this.entity.tickCount % 20 == 0) {
                  this.master = this.entity.level().getPlayerByUUID(this.slavedTo);
               }
            } else if (this.entity instanceof Mob mob) {
               if (mob.getTarget() == this.master) {
                  mob.setTarget(null);
               }

               LivingEntity victim = this.master.getLastHurtMob();
               if (victim == null) {
                  LivingEntity adv = this.master.getKillCredit();
                  if (adv != null && adv.isAlive()) {
                     mob.setTarget(adv);
                  }
               } else if (victim.isAlive()) {
                  mob.setTarget(victim);
               }

               if (mob.distanceToSqr(this.entity) > 256.0) {
                  mob.getNavigation().moveTo(this.entity, 1.0);
               }
            }
         }

         if (this.stuckKnifeCount <= 0 && --this.knifeTimer <= 0) {
            this.stuckKnifeCount--;
            this.updateKnifeTimer();
         }
      }
   }

   private void updateKnifeTimer() {
      this.knifeTimer = 20 * (30 - this.stuckKnifeCount);
      this.sync(this.entity);
   }

   public void sync(Entity entity) {
   }

   public boolean shouldSyncWith(ServerPlayer player) {
      return player.distanceToSqr(this.entity) <= 6400.0;
   }

   public void writeSyncPacket(FriendlyByteBuf buf, ServerPlayer recipient) {
      buf.writeVarInt(this.armoredHitTicks);
      buf.writeVarInt(this.stuckKnifeCount);
      buf.writeFloat(this.attackSpeedMult);
   }

   public void applySyncPacket(FriendlyByteBuf buf) {
      this.armoredHitTicks = buf.readVarInt();
      this.stuckKnifeCount = buf.readVarInt();
      this.attackSpeedMult = buf.readFloat();
   }

   @Override
   public void readFromNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         CompoundTag dvComp = tag.getCompound("DesiredVelocity");
         this.desiredVelocity = new Vec3(dvComp.getDouble("X"), dvComp.getDouble("Y"), dvComp.getDouble("Z"));
         this.damageTimer = tag.getInt("DamageTimer");
         this.metallicaIron = tag.getFloat("MetallicaIron");
         this.aerosmithOverheat = tag.getFloat("AerosmithOverheat");
         if (tag.hasUUID("SlavedTo")) {
            this.slavedTo = tag.getUUID("SlavedTo");
         }
      }
   }

   @Override
   public void writeToNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         CompoundTag dvComp = new CompoundTag();
         dvComp.putDouble("X", this.desiredVelocity.x());
         dvComp.putDouble("Y", this.desiredVelocity.y());
         dvComp.putDouble("Z", this.desiredVelocity.z());
         tag.put("DesiredVelocity", dvComp);
         tag.putInt("DamageTimer", this.damageTimer);
         tag.putFloat("MetallicaIron", this.metallicaIron);
         tag.putFloat("AerosmithOverheat", this.aerosmithOverheat);
         if (this.slavedTo != null) {
            tag.putUUID("SlavedTo", this.slavedTo);
         }
      }
   }

   @Override
   public Vec3 getDesiredVelocity() {
      return this.desiredVelocity;
   }

   @Nullable
   @Override
   public UUID getSlavedTo() {
      return this.slavedTo;
   }

   @Override
   public LivingEntity getMaster() {
      return this.master;
   }

   @Override
   public int getStuckKnifeCount() {
      return this.stuckKnifeCount;
   }

   @Override
   public int getArmoredHitTicks() {
      return this.armoredHitTicks;
   }

   @Override
   public int getHoverTime() {
      return this.hoverTime;
   }

   @Override
   public float getAttackSpeedMult() {
      return this.attackSpeedMult;
   }

   @Override
   public float getMetallicaIron() {
      return this.metallicaIron;
   }

   @Override
   public void setMetallicaIron(float metallicaIron) {
      this.metallicaIron = metallicaIron;
   }

   @Override
   public float getAerosmithOverheat() {
      return this.aerosmithOverheat;
   }

   @Override
   public void setAerosmithOverheat(float aerosmithOverheat) {
      this.aerosmithOverheat = aerosmithOverheat;
   }
}
