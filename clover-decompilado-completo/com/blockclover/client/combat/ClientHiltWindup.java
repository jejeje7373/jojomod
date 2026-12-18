package com.blockclover.client.combat;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CastStartPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

public final class ClientHiltWindup {
   private static final String MOVE = "asta_hilt_check";
   @Nullable
   private static LocalPlayer owner;
   private static long pressed;
   private static int token;
   private static float yaw;
   @Nullable
   private static Long accepted;
   private static double handoff;

   private ClientHiltWindup() {
   }

   public static int request(int id) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null
         && player.isAlive()
         && player.onGround()
         && !player.isPassenger()
         && !player.isInWater()
         && ClientSkills.own().active("hilt_check")
         && CloverUnrealSword.held(player)
         && !CloverSwordGuard.blocksAttack(player)
         && ClientComboOne.phase(player.getId(), 0.0F) == null) {
         long now = player.level().getGameTime();
         if (ClientCasts.active(player.getId(), now) == null && (player != owner || accepted != null || now - pressed >= 20L)) {
            owner = player;
            pressed = now;
            yaw = player.getYRot();
            accepted = null;
            token = id | -2147483648;
            return token;
         } else {
            return id;
         }
      } else {
         return id;
      }
   }

   public static void answered(int id) {
      if (owner != null && id == token) {
         long now = owner.level().getGameTime();
         CastStartPayload cast = ClientCasts.active(owner.getId(), now);
         if (cast != null && "asta_hilt_check".equals(cast.moveId())) {
            confirm(cast, now);
         } else {
            clear();
         }
      }
   }

   private static void confirm(CastStartPayload cast, double now) {
      if (accepted == null) {
         accepted = cast.startTick();
         handoff = now;
      }
   }

   @Nullable
   static ClientTakes.Play pending(LivingEntity entity, double at) {
      if (entity != owner || at < pressed) {
         return null;
      } else if (accepted == null && !(at >= pressed + 20L)) {
         CloverCastRigCore rig = CloverPlayerAnimations.rig("asta_hilt_check");
         if (rig != null && rig.hasTakes() && CloverUnrealSword.held(owner)) {
            double age = Math.min(at - pressed, 5.0);
            return new ClientTakes.Play("asta_hilt_check@" + pressed, "asta_hilt_check", age, yaw, rig, null, false);
         } else {
            return null;
         }
      } else {
         clear();
         return null;
      }
   }

   static ClientTakes.Play confirmed(LivingEntity entity, ClientTakes.Play play, double at) {
      CastStartPayload cast = play.cast();
      if (entity == owner && cast != null) {
         if (accepted != null && accepted != cast.startTick()) {
            return play;
         } else if (accepted == null && at - pressed >= 20.0) {
            return play;
         } else {
            confirm(cast, at);
            double end = cast.startTick() + 5L;
            double tick = play.tick();
            if (at < end) {
               double weight = Math.clamp((end - at) / Math.max(1.0, end - handoff), 0.0, 1.0);
               double lead = Math.min(handoff - pressed, 5.0) - Math.max(0.0, handoff - cast.startTick());
               tick = Math.clamp(tick + lead * weight, 0.0, 5.0);
            }

            return new ClientTakes.Play("asta_hilt_check@" + pressed, "asta_hilt_check", tick, play.yaw(), play.rig(), cast, false);
         }
      } else {
         return play;
      }
   }

   static double blendStart(LivingEntity entity, ClientTakes.Play play) {
      return play.cast() != null && (entity != owner || accepted == null || accepted != play.cast().startTick()) ? play.cast().startTick() : pressed;
   }

   public static void clear() {
      owner = null;
      accepted = null;
   }

   public static long startedAt(LocalPlayer player) {
      return owner == player ? pressed : Long.MIN_VALUE;
   }
}
