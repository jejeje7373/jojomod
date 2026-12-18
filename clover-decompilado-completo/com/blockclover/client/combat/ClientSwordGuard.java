package com.blockclover.client.combat;

import com.blockclover.client.camera.CloverFacing;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.TestSwordStancePayload;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientSwordGuard {
   private static final String PREFIX = "ue_great_sword_s2_";
   private static final Map<AbstractClientPlayer, ClientSwordGuard.View> VIEWS = new WeakHashMap<>();
   private static TestSwordStancePayload pressed;

   private ClientSwordGuard() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ClientSwordGuard::use);
      NeoForge.EVENT_BUS
         .addListener(
            event -> {
               Minecraft mc = Minecraft.getInstance();
               if (mc.player != null && mc.player.isSprinting() && CloverSwordGuard.blocksAttack(mc.player)) {
                  mc.player.setSprinting(false);
               }

               if (pressed != null) {
                  if (mc.player != null && mc.getConnection() != null) {
                     if (!mc.options.keyUse.isDown()
                        || mc.gui.screen() != null
                        || QuestHud.talking()
                        || !CloverUnrealSword.held(mc.player)
                        || CloverTaskCamera.blocksCombat()
                        || pressed.equipmentEpoch() != ClientComboOne.equipmentEpoch(mc.player)) {
                        release();
                     }
                  } else {
                     pressed = null;
                  }
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(event -> {
         pressed = null;
         VIEWS.clear();
      });
   }

   private static void use(InteractionKeyMappingTriggered event) {
      Minecraft mc = Minecraft.getInstance();
      if (event.isUseItem()
         && !event.isCanceled()
         && mc.player != null
         && mc.gui.screen() == null
         && !mc.player.isSpectator()
         && CloverUnrealSword.held(mc.player)
         && !CloverTaskCamera.blocksCombat()
         && !ClientWorldInteract.claimsUse(mc)) {
         event.setSwingHand(false);
         event.setCanceled(true);
         if (event.getHand() == InteractionHand.MAIN_HAND && pressed == null) {
            pressed = new TestSwordStancePayload(true, mc.player.getInventory().getSelectedSlot(), ClientComboOne.equipmentEpoch(mc.player));
            ClientPacketDistributor.sendToServer(pressed, new CustomPacketPayload[0]);
            if (!mc.options.keyUse.isDown()) {
               release();
            }
         }
      }
   }

   private static void release() {
      ClientPacketDistributor.sendToServer(new TestSwordStancePayload(false, pressed.slot(), pressed.equipmentEpoch()), new CustomPacketPayload[0]);
      pressed = null;
   }

   @Nullable
   public static ClientSwordLocomotion.Frame sample(AbstractClientPlayer player, float partial, @Nullable ClientSwordLocomotion.Frame ground) {
      if (ground != null && !ClientSwordLocomotion.playingJump(player)) {
         long tick = player.level().getGameTime();
         double at = (double)tick + partial;
         CloverSwordGuard.State state = CloverSwordGuard.state(player);
         if (state.at(at) != CloverSwordGuard.Mode.NONE
            && !(player instanceof LocalPlayer local && state.equipmentEpoch() != ClientComboOne.equipmentEpoch(local))) {
            return VIEWS.computeIfAbsent(player, p -> new ClientSwordGuard.View(ground)).sample(player, at, state, ground);
         } else {
            VIEWS.remove(player);
            return ground;
         }
      } else {
         VIEWS.remove(player);
         return ground;
      }
   }

   private static float smooth(double u) {
      float t = (float)Math.clamp(u, 0.0, 1.0);
      return t * t * (3.0F - 2.0F * t);
   }

   private static ClientSwordLocomotion.Frame blend(ClientSwordLocomotion.Frame from, ClientSwordLocomotion.Frame to, float weight) {
      if (weight >= 1.0F) {
         return to;
      } else {
         ComboOneMotion.Pose before = ComboOneMotion.rebaseYaw(from.pose(), Mth.wrapDegrees(from.bodyYaw() - to.bodyYaw()));
         return new ClientSwordLocomotion.Frame(to.clipId(), to.seconds(), to.bodyYaw(), ComboOneMotion.blend(before, to.pose(), weight));
      }
   }

   private static final class View {
      String clip = "";
      String direction = "f_0";
      double began;
      double cut;
      double lastAt = Double.NEGATIVE_INFINITY;
      long updated = Long.MIN_VALUE;
      long event = Long.MIN_VALUE;
      CloverSwordGuard.Mode previousMode = CloverSwordGuard.Mode.NONE;
      float yaw;
      ClientSwordLocomotion.Frame last;
      ClientSwordLocomotion.Frame from;

      View(ClientSwordLocomotion.Frame ground) {
         this.yaw = ground.bodyYaw();
         this.last = ground;
      }

      private void set(String name, double start, double transition) {
         this.clip = "ue_great_sword_s2_" + name;
         this.began = start;
         this.cut = transition;
         this.from = this.last;
      }

      private double duration() {
         return ComboOneMotion.locomotionDuration(this.clip);
      }

      private boolean turn() {
         return this.clip.contains("_turn_block_");
      }

      private float facing(double now) {
         return this.turn() ? this.yaw + ComboOneMotion.locomotionHeading(this.clip, (now - this.began) / 20.0) : this.yaw;
      }

      private String direction(AbstractClientPlayer player, float target) {
         double dx = player.getX() - player.xo;
         double dz = player.getZ() - player.zo;
         if (Math.hypot(dx, dz) < 0.007) {
            return "";
         } else {
            float angle = Mth.wrapDegrees((float)Math.toDegrees(Math.atan2(-dx, dz)) - target);
            if (player instanceof LocalPlayer p) {
               Input keys = p.input.keyPresses;
               int forward = (keys.forward() ? 1 : 0) - (keys.backward() ? 1 : 0);
               int right = (keys.right() ? 1 : 0) - (keys.left() ? 1 : 0);
               if (forward == 0 && right == 0) {
                  return "";
               }

               angle = Mth.wrapDegrees(p.getYRot() + (float)Math.toDegrees(Math.atan2(right, forward)) - target);
               if (forward == 0 && Math.abs(Math.abs(angle) - 90.0F) < 22.5) {
                  return (this.direction.startsWith("b_") ? "b_" : "f_") + (angle > 0.0F ? "r_90" : "l_90");
               }
            }

            float magnitude = Math.abs(angle);
            if (magnitude < 22.5) {
               return "f_0";
            } else if (magnitude >= 157.5) {
               return "b_0";
            } else {
               String half = magnitude > 90.0F ? "b_" : "f_";
               return half + (angle > 0.0F ? "r_" : "l_") + (!(magnitude < 67.5) && !(magnitude >= 112.5) ? "90" : "45");
            }
         }
      }

      private void hold(AbstractClientPlayer player, double now, double holdStart, boolean entered) {
         float target = CloverFacing.swordBodyYaw(player, player.getYRot());
         String move = this.direction(player, target);
         float facing = this.facing(now);
         boolean walking = this.clip.contains("_walk_block_");
         double end = this.clip.isEmpty() ? now : this.began + 20.0 * this.duration();
         if (!move.isEmpty()) {
            boolean stopped = !walking || this.clip.contains("_stop_");
            if (!entered && !stopped && move.equals(this.direction)) {
               if (this.clip.contains("_start_") && now >= end) {
                  this.set("walk_block_loop_" + move, end, end);
               }
            } else {
               double phase = !stopped && this.clip.contains("_loop_") ? (now - this.began) / 20.0 % this.duration() / this.duration() : 0.0;
               this.yaw = facing;
               this.direction = move;
               String name = "walk_block_" + (stopped ? "start_" : "loop_") + move;
               this.set(name, now - phase * 20.0 * ComboOneMotion.locomotionDuration("ue_great_sword_s2_" + name), now);
            }

            this.yaw = this.yaw + Math.clamp(Mth.wrapDegrees(target - this.yaw), -10.0F, 10.0F);
         } else if (walking && !this.clip.contains("_stop_")) {
            this.set("walk_block_stop_" + this.direction, now, now);
         } else if ((!walking || !(now < end)) && (!this.turn() || !(now < end))) {
            float delta = Mth.wrapDegrees(target - facing);
            if (Math.abs(delta) >= 65.0F) {
               this.yaw = facing;
               this.set("turn_block_" + (Math.abs(delta) >= 140.0F ? "180_" : "90_") + (delta < 0.0F ? "l" : "r"), now, now);
            } else {
               this.yaw = facing + Math.clamp(delta, -10.0F, 10.0F);
               if (!this.clip.endsWith("_block_loop")) {
                  this.set("block_loop", entered ? holdStart : now, now);
               }
            }
         }
      }

      ClientSwordLocomotion.Frame sample(AbstractClientPlayer player, double at, CloverSwordGuard.State state, ClientSwordLocomotion.Frame ground) {
         CloverSwordGuard.Mode mode = state.at(at);
         long tick = (long)Math.floor(at);
         boolean boundary = this.event != state.tick() || mode != this.previousMode;
         if (this.updated != tick || boundary) {
            double now = tick;
            if (mode == CloverSwordGuard.Mode.HOLD) {
               this.hold(player, Math.max(now, state.phaseTick(at)), state.phaseTick(at), boundary);
            } else if (boundary) {
               this.yaw = this.facing(now);

               String name = switch (mode) {
                  case RAISE -> "block_start";
                  case HIT -> "block_hit";
                  case END -> "block_end";
                  case BREAK -> "block_hit_break";
                  default -> throw new IllegalStateException();
               };
               this.set(name, state.tick(), state.tick());
            }

            if (mode == CloverSwordGuard.Mode.RAISE || mode == CloverSwordGuard.Mode.HIT) {
               this.yaw = this.yaw + Math.clamp(Mth.wrapDegrees(CloverFacing.swordBodyYaw(player, this.yaw) - this.yaw), -10.0F, 10.0F);
            }

            this.updated = tick;
            this.event = state.tick();
            this.previousMode = mode;
         }

         double seconds = Math.max(0.0, (at - this.began) / 20.0);
         boolean loop = this.clip.contains("_loop");
         seconds = loop ? seconds % this.duration() : Math.min(seconds, this.duration());
         ClientSwordLocomotion.Frame result = new ClientSwordLocomotion.Frame(
            this.clip, seconds, this.yaw, ComboOneMotion.sampleLocomotion(this.clip, seconds, loop)
         );
         if (this.from != null) {
            result = ClientSwordGuard.blend(this.from, result, ClientSwordGuard.smooth((at - this.cut) / 3.0));
         }

         if (mode == CloverSwordGuard.Mode.END || mode == CloverSwordGuard.Mode.BREAK) {
            float exit = ClientSwordGuard.smooth(1.0 - (this.duration() - seconds) * 20.0 / 4.0);
            if (exit > 0.0F) {
               ClientSwordLocomotion.Frame joined = ClientSwordGuard.blend(result, ground, exit);
               result = new ClientSwordLocomotion.Frame(this.clip, seconds, joined.bodyYaw(), joined.pose());
            }
         }

         if (at >= this.lastAt) {
            this.last = result;
            this.lastAt = at;
         }

         return result;
      }
   }
}
