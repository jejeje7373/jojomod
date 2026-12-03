package net.arna.jcraft.common.util;

import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.registry.JStatRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.spec.JSpecHolder;
import net.arna.jcraft.common.network.s2c.PlayerAnimPacket;
import net.arna.jcraft.common.spec.RangerSpec;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class DashData {
   public final Vec3 dashVector;
   public final LivingEntity entity;
   public boolean finished = false;
   private int duration = 10;

   public DashData(Vec3 dashVector, LivingEntity entity) {
      this.dashVector = dashVector;
      this.entity = entity;
   }

   public void tickDash() {
      this.duration--;
      if (this.entity.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
         this.finished = true;
      } else if (this.duration <= 5) {
         if (this.duration <= 0) {
            this.finished = true;
         }
      } else {
         this.entity.setDeltaMovement(this.entity.getDeltaMovement().add(this.dashVector).scale(0.5));
         this.entity.hurtMarked = true;
      }
   }

   public static boolean isDashing(LivingEntity entity) {
      return JCraft.dashes.containsKey(entity);
   }

   public static DashData getDash(LivingEntity entity) {
      return JCraft.dashes.get(entity);
   }

   public static void tryDash(int forward, int side, LivingEntity entity) {
      CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(entity);
      if (cooldowns.getCooldown(CooldownType.DASH) <= 0
         && entity.onGround()
         && !entity.hasEffect((MobEffect)JStatusRegistry.DAZED.get())
         && !entity.hasEffect((MobEffect)JStatusRegistry.KNOCKDOWN.get())
         && (!(JUtils.getSpec(entity) instanceof RangerSpec) || !JComponentPlatformUtils.getGunslinger(entity).isFocusActive())) {
         cooldowns.setCooldown(CooldownType.DASH, 40);
         double dashSpeed = 0.75;
         Vec3 rotVec = Vec3.directionFromRotation(entity.getXRot(), entity.getYRot());
         rotVec = rotVec.yRot(1.5707964F * (float)side);
         if (side != 0) {
            dashSpeed *= 0.75;
            if (forward == 1) {
               rotVec = rotVec.yRot(-0.7853982F * (float)side);
            }
         }

         if (forward == -1) {
            rotVec = rotVec.yRot(side == 0 ? 3.1415927F : 0.7853982F * (float)side);
            dashSpeed *= 0.75;
         }

         JCraft.dashes.put(entity, new DashData(rotVec.normalize().scale(dashSpeed), entity));
         JSpec<?, ?> spec = JUtils.getSpec(entity);
         ServerPlayer player = entity instanceof ServerPlayer cast ? cast : null;
         if (player != null) {
            player.awardStat((ResourceLocation)JStatRegistry.DASHES.get());
         }

         if (spec == null || spec.moveStun < 1) {
            String dashAnim = forward >= 0 ? "dash" : "bdash";
            if (spec != null && spec.getType() == JSpecTypeRegistry.VAMPIRE.get()) {
               dashAnim = "vm." + dashAnim;
            }

            if (player != null) {
               for (ServerPlayer recipient : JUtils.around((ServerLevel)entity.level(), entity.position(), 96.0)) {
                  PlayerAnimPacket.send(player, recipient, dashAnim);
               }
            } else if (entity instanceof JSpecHolder specHolder) {
               specHolder.setAnimation(dashAnim, 1.0F);
            }
         }
      }
   }
}
