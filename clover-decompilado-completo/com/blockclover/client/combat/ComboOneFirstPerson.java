package com.blockclover.client.combat;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.camera.ComboOneCamera;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.farming.FarmGesture;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMagnaDash;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.anim.CloverHeathPose;
import com.blockclover.client.magic.anim.CloverModeBones;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverClipCore;
import com.blockclover.magic.CloverFpArmPlayer;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.CloverYunoPose;
import com.blockclover.network.CastStartPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix3f;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class ComboOneFirstPerson {
   private static boolean independentOffhand;
   private static boolean ownsOffhand;
   private static final long[] itemSleeves = new long[2];
   private static final long[] palmSleeves = new long[2];
   private static final Matrix4f RIGHT_REST = new Matrix4f(
      new Matrix4d().set(CloverCastRigCore.fpArmMatrix(CloverFpArmPlayer.REST)).translate(-5.0, -22.0, 0.0).scale(16.0)
   );
   private static final Matrix4f LEFT_REST = new Matrix4f(
      new Matrix4d().set(CloverCastRigCore.fpOffArmMatrix(CloverFpArmPlayer.REST)).translate(5.0, -22.0, 0.0).scale(16.0)
   );

   public static long heldItemSleeves(HumanoidArm arm) {
      return itemSleeves[arm.ordinal()];
   }

   public static long anchoredSleeves(HumanoidArm arm) {
      return palmSleeves[arm.ordinal()];
   }

   private ComboOneFirstPerson() {
   }

   public static void beginHands(boolean offhandItemVisible) {
      independentOffhand = offhandItemVisible;
      ownsOffhand = false;
      CloverMoveVfxRenderer.beginHandPass();
   }

   public static boolean needsSleeveCapture(AbstractClientPlayer player) {
      int id = player.getId();
      return CloverMoveVfxRenderer.needsFirstPersonSleeve()
         || CloverLuckStatus.of(player).gloves()
         || ClientLuckEffects.wearingGloves(id)
         || CloverMarsStatus.of(player).armorHp() > 0.0F
         || ClientMarsEffects.wearing(id)
         || ClientModes.has(id);
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ComboOneFirstPerson::draw);
   }

   private static void draw(RenderHandEvent event) {
      if (!CharacterOutline.renderingShadowPass()) {
         Minecraft mc = Minecraft.getInstance();
         LocalPlayer player = mc.player;
         boolean main = event.getHand() == InteractionHand.MAIN_HAND;
         if (player != null && mc.getCameraEntity() != player) {
            event.setCanceled(true);
         } else if (player != null && !player.isInvisible() && !player.isSpectator() && !player.isScoping()) {
            long gameTime = player.level().getGameTime();
            double now = (double)gameTime + event.getPartialTick();
            CastStartPayload cast = ClientCasts.active(player.getId(), gameTime);
            if (!CloverPlayerGrimoire.is(player, "luck") || !drawLuckEquipment(event, player, main, now, cast)) {
               CloverCastRigCore castRig = cast == null ? null : CloverPlayerAnimations.rig(cast);
               if (castRig != null && castRig.firstPersonArm()) {
                  ClientTakes.Play play = ClientTakes.cast(player, (double)gameTime + event.getPartialTick());
                  if (play != null && play.cast() != null && play.cast().startTick() == cast.startTick() && play.moveId().equals(cast.moveId())) {
                     ItemStack item = event.getItemStack();
                     boolean right = (main ? player.getMainArm() : player.getMainArm().getOpposite()) == HumanoidArm.RIGHT;
                     boolean showHand = main
                        ? item.isEmpty()
                           || item.getItem() instanceof CloverGrimoireItem
                           || CloverPlayerGrimoire.equipped(player) != null && !player.isUsingItem()
                        : item.isEmpty() && (right || castRig.hasFpOffArm());
                     if (showHand) {
                        if (!right && !castRig.hasFpOffArm() && !independentOffhand) {
                           event.setCanceled(true);
                        } else {
                           drawCastHand(event, player, play, right);
                        }
                     }

                     return;
                  }
               }

               ComboOneChain.Phase phase = ClientComboOne.phase(player.getId(), event.getPartialTick());
               if (!main) {
                  if (ownsOffhand) {
                     event.setCanceled(true);
                  }
               } else {
                  ClientSwordLocomotion.Frame frame = phase == null ? ClientSwordLocomotion.sample(player, event.getPartialTick()) : null;
                  boolean free = player.getMainHandItem().isEmpty() || player.getMainHandItem().getItem() instanceof CloverGrimoireItem;
                  boolean transitioningItem = !event.getItemStack().isEmpty() && !(event.getItemStack().getItem() instanceof CloverGrimoireItem);
                  if (phase == null
                     && frame == null
                     && !player.isUsingItem()
                     && (CloverMeleeCombo.bookBattle(player) || free && !transitioningItem)
                     && FarmGesture.sample(player.getId(), now, player.getMainArm()) == null) {
                     frame = ClientMeleeCombo.frame(player, event.getPartialTick());
                     if (frame == null && event.getSwingProgress() > 0.0F && !CloverMeleeCombo.bookBattle(player)) {
                        return;
                     }

                     if (frame == null) {
                        frame = ClientMeleeLocomotion.sampleForRender(player, event.getPartialTick());
                        if (frame != null && cast != null && castRig != null && !transitioningItem && free && isCombatSidestep(frame.clipId())) {
                           frame = ClientTakes.recoverySleeves(player, now, cast, castRig, frame);
                        }
                     }

                     if (frame == null
                        && !ClientTakes.casting(player, now)
                        && !player.isUsingItem()
                        && !ClientModes.has(player.getId())
                        && ClientCombos.current(player.getId(), now) == null) {
                        frame = ClientMeleeLocomotion.ordinaryFrame(player, event.getPartialTick());
                     }
                  }

                  if (phase != null || frame != null) {
                     if (frame != null && free && !transitioningItem && frame.clipId().equals("move:magna_cinder_step")) {
                        CloverCastRigCore rig = CloverPlayerAnimations.rig("magna_cinder_step");
                        ClientMagnaDash.Run run = ClientMagnaDash.active(player.getId(), now);
                        CloverClipCore.ArmPose keyed = rig != null && rig.fpArm() != null && run != null
                           ? CloverClipCore.fpArmAt(rig.fpArm(), now - run.startTick, false)
                           : CloverFpArmPlayer.REST;
                        ownsOffhand = false;
                        drawKeyedHand(event, player, frame.pose(), frame.clipId(), keyed, player.getMainArm() == HumanoidArm.RIGHT);
                     } else {
                        if (frame != null
                           && free
                           && !transitioningItem
                           && !player.isUsingItem()
                           && (
                              frame.clipId().equals("ue_melee_s2_idle")
                                 || frame.clipId().equals("ue_melee_s2_idle_combat")
                                 || frame.clipId().equals("ue_melee_s2_block_idle") && ClientMarsEffects.guarding(player, now)
                           )
                           && CloverMeleeCombo.bookBattle(player)
                           && CloverPlayerGrimoire.is(player, "mars")) {
                           boolean worn = ClientMarsEffects.wearing(player.getId());
                           String page = worn ? "mars_nemean_armor" : "mars_harpe";
                           CloverCastRigCore rig = CloverPlayerAnimations.rig(page);
                           if (rig != null) {
                              double tick = worn ? ClientMarsEffects.poseTick(player.getId(), page, now) : 0.0;
                              boolean right = player.getMainArm() == HumanoidArm.RIGHT;
                              drawKeyedHand(event, player, frame.pose(), frame.clipId(), CloverClipCore.fpArmAt(rig.fpArm(), tick, !right), right);
                              if (!independentOffhand) {
                                 ownsOffhand = drawKeyedHand(
                                    event, player, frame.pose(), frame.clipId(), CloverClipCore.fpArmAt(rig.fpArm(), tick, right), !right
                                 );
                              }

                              return;
                           }
                        }

                        if (frame != null && isAcrobaticKickClip(frame.clipId())) {
                           boolean drewMain = drawOrdinarySleeve(event, player, frame, player.getMainArm());
                           if (!independentOffhand) {
                              ownsOffhand = drawOrdinarySleeve(event, player, frame, player.getMainArm().getOpposite());
                           }

                           if (drewMain) {
                              event.setCanceled(true);
                           }
                        } else if (frame != null
                           && !CloverMeleeCombo.bookBattle(player)
                           && (
                              frame.clipId().startsWith("player/crouch")
                                 || frame.clipId().startsWith("ue_melee_")
                                 || ClientClimbPose.isClimbClip(frame.clipId())
                           )
                           && !ClientMeleeCombo.displayState(player, now).active(now)
                           && !ClientMarsEffects.guarding(player, now)
                           && !ClientLuckEffects.guarding(player, now)
                           && !ClientLuckEffects.meleeActive(player, now)) {
                           boolean drewMainx = drawOrdinarySleeve(event, player, frame, player.getMainArm());
                           if (!independentOffhand) {
                              ownsOffhand = drawOrdinarySleeve(event, player, frame, player.getMainArm().getOpposite());
                           }

                           if (drewMainx) {
                              event.setCanceled(true);
                           }
                        } else {
                           ComboOneMotion.Pose pose = frame != null ? frame.pose() : ComboOneMotion.sampleInPlace(phase);
                           float yaw = frame != null ? frame.bodyYaw() : ClientComboOne.bodyYaw(player.getId(), event.getPartialTick());
                           PoseStack stack = event.getPoseStack();
                           stack.pushPose();

                           try {
                              ClientModes.Mode mode = ClientModes.get(player.getId(), (double)gameTime + event.getPartialTick());
                              boolean spirit = mode != null && "yuno_spirit_dive".equals(mode.state().moveId());
                              if (spirit || cast != null && CloverYunoPose.articulated(cast.moveId())) {
                                 alignWithWorldEffects(stack, player, event.getPartialTick());
                              }

                              float aimYaw = Mth.wrapDegrees(player.getYRot() - yaw);
                              if (frame == null
                                 || !frame.clipId().startsWith("ue_melee_")
                                    && !MeleeComboChain.isClip(frame.clipId())
                                    && !frame.clipId().startsWith("player/crouch")
                                    && !ClientClimbPose.isClimbClip(frame.clipId())) {
                                 ClientTakes.Play takePlay = phase == null ? ClientTakes.cast(player, now) : null;
                                 if (takePlay != null && takePlay.rig().hasTakes()) {
                                    int flankSide = takePlay.cast() != null ? CloverSwordAbility.side(takePlay.cast().seed()) : 1;
                                    CloverUnrealMove.Spec spec = takePlay.rig().takes(flankSide).spec();
                                    if (spec.fpClearance() != null) {
                                       double[] shift = spec.fpClearanceAt(takePlay.tick());
                                       CloverSwordAbility ability = CloverSwordAbility.of(takePlay.moveId());
                                       double sx = ability != null && ability.flank() && flankSide < 0 ? -shift[0] : shift[0];
                                       stack.translate(sx, shift[1], shift[2]);
                                    }
                                 }

                                 stack.mulPose(Axis.XP.rotationDegrees(player.getXRot() + ComboOneCamera.pitchOffset()));
                                 stack.mulPose(Axis.YP.rotationDegrees(aimYaw + ComboOneCamera.yawOffset()));
                                 stack.translate(0.0F, -player.getEyeHeight() / player.getScale(), 0.0F);
                              } else {
                                 projectMeleeSleeves(stack, pose, aimYaw);
                              }

                              boolean both = phase != null || !independentOffhand;
                              boolean right = player.getMainArm() == HumanoidArm.RIGHT;
                              boolean drew = CharacterRenderer.submitArticulatedHands(
                                 player,
                                 pose,
                                 frame == null ? null : frame.clipId(),
                                 stack,
                                 event.getSubmitNodeCollector(),
                                 event.getPackedLight(),
                                 both ? 0 : (right ? 1 : -1)
                              );
                              ownsOffhand = drew && both;
                              if (drew
                                 && (
                                    spirit
                                       || CloverMarsStatus.of(player).armorHp() > 0.0F
                                       || CloverLuckStatus.of(player).gloves()
                                       || CloverMoveVfxRenderer.needsFirstPersonSleeve()
                                 )) {
                                 if (both) {
                                    CloverModeBones.captureSpiritSleeves(stack, pose, now);
                                 } else {
                                    CloverModeBones.captureSleeve(stack, pose, right, now);
                                 }
                              }

                              if (drew) {
                                 event.setCanceled(true);
                              }
                           } finally {
                              stack.popPose();
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean drawLuckEquipment(RenderHandEvent event, LocalPlayer player, boolean main, double now, @Nullable CastStartPayload cast) {
      ItemStack item = event.getItemStack();
      if (!player.isUsingItem() && (item.isEmpty() || item.getItem() instanceof CloverGrimoireItem)) {
         if (ClientLuckEffects.meleeActive(player, now)) {
            return false;
         } else {
            CloverCastRigCore castRig = cast == null ? null : CloverPlayerAnimations.rig(cast);
            if (cast != null
               && !"luck_thunder_god_gloves".equals(cast.moveId())
               && !"luck_thunder_god_boots".equals(cast.moveId())
               && castRig != null
               && castRig.firstPersonArm()) {
               return false;
            } else {
               CloverLuckStatus status = CloverLuckStatus.of(player);
               ClientLuckEffects.Run gloves = null;
               ClientLuckEffects.Run boots = null;

               for (ClientLuckEffects.Run equip : ClientLuckEffects.activeEquipment(player.getId(), now)) {
                  if ("luck_thunder_god_gloves".equals(equip.cast.move())) {
                     gloves = equip;
                  } else {
                     boots = equip;
                  }
               }

               boolean gloved = gloves != null || status.gloves();
               if (!gloved && boots == null && !status.boots()) {
                  return false;
               } else if (!gloved && cast != null && !"luck_thunder_god_boots".equals(cast.moveId())) {
                  return false;
               } else {
                  String move = gloved ? "luck_thunder_god_gloves" : "luck_thunder_god_boots";
                  CloverCastRigCore rig = CloverPlayerAnimations.rig(move);
                  if (rig == null) {
                     return false;
                  } else {
                     ClientLuckEffects.Run run = gloved ? gloves : boots;
                     double tick;
                     if (run == null) {
                        CloverMoveDef def = CloverMoveVfxRenderer.def(move);
                        if (def == null || def.mode() == null) {
                           return false;
                        }

                        tick = def.mode().hold();
                     } else {
                        tick = run.visualTick(now);
                     }

                     boolean offArm = rig.hasFpOffArm();
                     if (main || !ownsOffhand && offArm) {
                        boolean right = (main ? player.getMainArm() : player.getMainArm().getOpposite()) == HumanoidArm.RIGHT;
                        String idle = ComboOneMotion.meleeTake("idle");
                        ComboOneMotion.Pose pose = ComboOneMotion.sampleTakeInPlace(idle, now / 20.0 % ComboOneMotion.takeDuration(idle));
                        boolean drew = drawKeyedHand(event, player, pose, move, CloverClipCore.fpArmAt(rig.fpArm(), tick, !right && offArm), right);
                        if (drew && main && !independentOffhand && offArm) {
                           ownsOffhand = drawKeyedHand(event, player, pose, move, CloverClipCore.fpArmAt(rig.fpArm(), tick, right), !right);
                        }

                        return drew;
                     } else {
                        event.setCanceled(true);
                        return true;
                     }
                  }
               }
            }
         }
      } else {
         return false;
      }
   }

   private static boolean isCombatSidestep(String clip) {
      return (clip.startsWith("ue_melee_s2_walk_combat_") || clip.startsWith("ue_melee_s2_run_combat_"))
         && (clip.contains("_l_90_") || clip.contains("_r_90_"));
   }

   private static boolean isAcrobaticKickClip(String clipId) {
      return clipId.startsWith("ue_melee_s2_combo_03_")
         || "ue_melee_s2_combo_02_1".equals(clipId)
         || "ue_melee_s2_combo_02_2".equals(clipId)
         || "ue_melee_s2_combo_02_3".equals(clipId)
         || clipId.startsWith("luck_kick_");
   }

   private static boolean drawOrdinarySleeve(RenderHandEvent event, LocalPlayer player, ClientSwordLocomotion.Frame frame, HumanoidArm arm) {
      boolean right = arm == HumanoidArm.RIGHT;
      int side = right ? 1 : -1;
      Vector3f shoulder = new Vector3f(side * 5, 22.0F, 0.0F);
      Vector3f palm = new Vector3f(side * 6, 12.0F, 0.0F);
      Vector3f normal = new Vector3f();
      frame.pose().transform(right ? "bipedRightArm" : "bipedLeftArm", shoulder, normal);
      frame.pose().transform(right ? "bipedRightForearm" : "bipedLeftForearm", palm, normal);
      palm.sub(shoulder).sub(side, -10.0F, 0.0F);
      PoseStack stack = event.getPoseStack();
      stack.pushPose();

      boolean var20;
      try {
         float sneak = frame.clipId().startsWith("player/crouch") ? ClientMeleeLocomotion.crouchWeight(player, event.getPartialTick()) : 0.0F;
         stack.translate(
            (1.0F - sneak) * Math.clamp(palm.x / 48.0F, -0.14F, 0.14F),
            (1.0F - sneak) * Math.clamp(palm.y / 48.0F, -0.12F, 0.12F),
            (1.0F - sneak) * Math.clamp(palm.z / 48.0F, -0.15F, 0.15F)
         );
         if (sneak > 0.0F) {
            CloverClipCore.BodyClip clip = CloverPlayerAnimations.clip(frame.clipId().substring("player/".length()));
            CloverClipCore.ArmPose armPose = CloverClipCore.fpArmAt(clip.fpArm(), frame.seconds() * 20.0, !right);
            CloverClipCore.ArmPose hand = CloverFpArmPlayer.scale(armPose, sneak);
            double[] target = right ? CloverCastRigCore.fpArmMatrix(hand) : CloverCastRigCore.fpOffArmMatrix(hand);
            stack.mulPose(new Matrix4f(new Matrix4d().set(target).translate(-side * 5, -22.0, 0.0).scale(16.0)));
         } else {
            stack.mulPose(right ? RIGHT_REST : LEFT_REST);
         }

         ClientSwordLocomotion.Frame sleeve = isAcrobaticKickClip(frame.clipId()) ? neutralSleeveFrame(player) : frame;
         boolean drew = fitSleeve(player, arm, sleeve, stack, event.getSubmitNodeCollector(), event.getPackedLight());
         if (drew && (CloverMarsStatus.of(player).armorHp() > 0.0F || CloverLuckStatus.of(player).gloves() || CloverMoveVfxRenderer.needsFirstPersonSleeve())) {
            CloverModeBones.captureSleeve(stack, sleeve.pose(), right, (double)player.level().getGameTime() + event.getPartialTick());
         }

         var20 = drew;
      } finally {
         stack.popPose();
      }

      return var20;
   }

   public static boolean drawAtArm(RenderArmEvent<?> event, AbstractClientPlayer player) {
      PoseStack stack = event.getPoseStack();
      HumanoidArm arm = event.getArm();
      ClientSwordLocomotion.Frame frame = sleeveFrame(player);
      stack.pushPose();

      boolean now;
      try {
         PartPose shoulder = event.getArmPart().getInitialPose();
         stack.translate(shoulder.x() / 16.0F, shoulder.y() / 16.0F, shoulder.z() / 16.0F);
         stack.mulPose(Axis.ZP.rotation(arm == HumanoidArm.RIGHT ? 0.1F : -0.1F));
         stack.translate(-shoulder.x() / 16.0F, -shoulder.y() / 16.0F, -shoulder.z() / 16.0F);
         stack.translate(0.0F, 1.5F, 0.0F);
         stack.scale(-1.0F, -1.0F, 1.0F);
         if (fitSleeve(player, arm, frame, stack, event.getSubmitNodeCollector(), event.getLightCoords())) {
            if (CloverMoveVfxRenderer.needsFirstPersonSleeve() && player.level() != null) {
               double nowx = (double)player.level().getGameTime() + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
               if (CloverModeBones.firstPersonArm(arm, nowx) == null) {
                  CloverModeBones.captureSleeve(stack, frame.pose(), arm == HumanoidArm.RIGHT, nowx);
               }
            }

            palmSleeves[arm.ordinal()]++;
            return true;
         }

         now = false;
      } finally {
         stack.popPose();
      }

      return now;
   }

   public static boolean drawCookingArm(RenderHandEvent event, LocalPlayer player, HumanoidArm arm, CloverClipCore.ArmPose motion) {
      boolean right = arm == HumanoidArm.RIGHT;
      double[] cameraArm = right ? CloverCastRigCore.fpArmMatrix(motion) : CloverCastRigCore.fpOffArmMatrix(motion);
      Matrix4f matrix = new Matrix4f(new Matrix4d().set(cameraArm).translate(right ? -5.0 : 5.0, -22.0, 0.0).scale(16.0));
      ClientSwordLocomotion.Frame frame = neutralSleeveFrame(player);
      PoseStack stack = event.getPoseStack();
      stack.pushPose();

      boolean var9;
      try {
         stack.mulPose(matrix);
         var9 = fitSleeve(player, arm, frame, stack, event.getSubmitNodeCollector(), event.getPackedLight());
      } finally {
         stack.popPose();
      }

      return var9;
   }

   public static void drawAtItem(AbstractClientPlayer player, ItemDisplayContext context, PoseStack stack, SubmitNodeCollector collector, int light) {
      Minecraft mc = Minecraft.getInstance();
      if (CharacterRenderMode.get().draws
         && mc.options.getCameraType().isFirstPerson()
         && mc.getCameraEntity() == player
         && !player.isInvisible()
         && !player.isSpectator()
         && !player.isScoping()
         && !CloverTaskCamera.ownsCustomFirstPerson()) {
         HumanoidArm arm = context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
         float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
         ClientSwordLocomotion.Frame frame = sleeveFrame(player);
         stack.pushPose();

         try {
            stack.translate(side * 0.13F, 0.12F, 0.04F);
            stack.mulPose(Axis.ZP.rotationDegrees(side * 24.0F));
            stack.mulPose(Axis.XP.rotationDegrees(119.0F));
            stack.translate(-side * 6.0F / 16.0F, -0.8125F, 0.0F);
            if (fitSleeve(player, arm, frame, stack, collector, light)) {
               itemSleeves[arm.ordinal()]++;
            }
         } finally {
            stack.popPose();
         }
      }
   }

   private static ClientSwordLocomotion.Frame sleeveFrame(AbstractClientPlayer player) {
      float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
      ClientSwordLocomotion.Frame frame = ClientMeleeCombo.frame(player, partial);
      if (frame == null) {
         frame = ClientMeleeLocomotion.ordinaryFrame(player, partial);
      }

      return frame != null ? frame : neutralSleeveFrame(player);
   }

   private static ClientSwordLocomotion.Frame neutralSleeveFrame(AbstractClientPlayer player) {
      float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
      String idle = ComboOneMotion.meleeTake("idle");
      double seconds = ((double)player.tickCount + partial) / 20.0 % ComboOneMotion.locomotionDuration(idle);
      return new ClientSwordLocomotion.Frame(idle, seconds, player.yBodyRot, ComboOneMotion.sampleLocomotion(idle, seconds, true));
   }

   private static boolean fitSleeve(
      AbstractClientPlayer player, HumanoidArm arm, ClientSwordLocomotion.Frame frame, PoseStack stack, SubmitNodeCollector collector, int light
   ) {
      boolean right = arm == HumanoidArm.RIGHT;
      Matrix4f inverse = frame.pose().boneMatrix(right ? "bipedRightForearm" : "bipedLeftForearm", 13.0F, new Matrix4f()).invert();
      stack.mulPose(inverse.scaleLocal(0.0625F).scale(16.0F));
      return CharacterRenderer.submitArticulatedHands(player, frame.pose(), frame.clipId(), stack, collector, light, right ? 1 : -1);
   }

   private static void projectMeleeSleeves(PoseStack stack, ComboOneMotion.Pose pose, float aimYaw) {
      Vector3f eye = new Vector3f(0.0F, 25.92F, -1.5F);
      Vector3f forward = new Vector3f(0.0F, 0.0F, -1.0F);
      pose.transform("bipedHead", eye, forward);
      float pitch = Math.max((float)Math.toRadians(-28.0), (float)Math.asin(Math.clamp(forward.y, -1.0F, 1.0F)));
      float yaw = (float)Math.atan2(-forward.x, -forward.z);
      CameraRenderState camera = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
      float lens = (float)(Math.tan(Math.toRadians(camera.hudFov) / 2.0) / Math.tan(Math.toRadians(78.0) / 2.0));
      stack.scale(lens, lens, 1.0F);
      stack.translate(0.0, -0.1, -0.35);
      stack.mulPose(Axis.YP.rotationDegrees(aimYaw));
      stack.mulPose(Axis.XP.rotation(-pitch));
      stack.mulPose(Axis.YP.rotation(-yaw));
      stack.translate(-eye.x / 16.0F, -eye.y / 16.0F, -eye.z / 16.0F);
   }

   private static void drawCastHand(RenderHandEvent event, LocalPlayer player, ClientTakes.Play play, boolean right) {
      ComboOneMotion.Pose pose = ClientSwordLocomotion.takeFrame(player, (double)player.level().getGameTime() + event.getPartialTick(), play).pose();
      CloverClipCore.ArmPose keyed = CloverClipCore.fpArmAt(play.rig().fpArm(), play.tick(), !right && play.rig().hasFpOffArm());
      if ("heath_ice_funeral".equals(play.moveId()) && play.cast() != null) {
         keyed = CloverHeathPose.arm(keyed, play.cast(), play.tick(), !right);
      }

      drawKeyedHand(event, player, pose, play.moveId(), keyed, right);
   }

   private static boolean drawKeyedHand(
      RenderHandEvent event, LocalPlayer player, ComboOneMotion.Pose pose, String clip, CloverClipCore.ArmPose keyed, boolean right
   ) {
      double[] cameraArm = right ? CloverCastRigCore.fpArmMatrix(keyed) : CloverCastRigCore.fpOffArmMatrix(keyed);
      Matrix4f wrist = pose.boneMatrix(right ? "bipedRightForearm" : "bipedLeftForearm", 12.0F, new Matrix4f());
      Matrix4d arm = new Matrix4d().set(cameraArm).translate(right ? -5.0 : 5.0, -22.0, 0.0).mul(new Matrix4d(wrist).invert()).scale(16.0);
      PoseStack stack = event.getPoseStack();
      stack.pushPose();

      boolean var10;
      try {
         alignWithWorldEffects(stack, player, event.getPartialTick());
         stack.mulPose(new Matrix4f(arm));
         if (!CharacterRenderer.submitArticulatedHands(player, pose, clip, stack, event.getSubmitNodeCollector(), event.getPackedLight(), right ? 1 : -1)) {
            return false;
         }

         if (ClientMarsEffects.known(clip)
            || CloverMarsStatus.of(player).armorHp() > 0.0F
            || ClientLuckEffects.known(clip)
            || CloverLuckStatus.of(player).gloves()
            || CloverMoveVfxRenderer.needsFirstPersonSleeve()) {
            CloverModeBones.captureSleeve(stack, pose, right, (double)player.level().getGameTime() + event.getPartialTick());
         }

         event.setCanceled(true);
         var10 = true;
      } finally {
         stack.popPose();
      }

      return var10;
   }

   private static void alignWithWorldEffects(PoseStack stack, LocalPlayer player, float partial) {
      GameRenderer renderer = Minecraft.getInstance().gameRenderer;
      CameraRenderState camera = renderer.gameRenderState().levelRenderState.cameraRenderState;
      double worldLens = Math.tan(Math.toRadians(renderer.mainCamera().getFov()) * 0.5);
      float scale = (float)(Math.tan(Math.toRadians(camera.hudFov) * 0.5) / worldLens);
      if (Math.abs(scale - 1.0F) > 1.0E-6F) {
         Matrix4f cameraPose = new Matrix4f(camera.viewRotationMatrix).mul(stack.last().pose());
         Matrix3f lighting = new Matrix3f(stack.last().normal());
         stack.setIdentity();
         stack.mulPose(new Matrix4f(camera.viewRotationMatrix).invert());
         stack.scale(scale, scale, 1.0F);
         stack.mulPose(cameraPose);
         stack.last().normal().set(lighting);
      }

      float yaw = player.getViewYRot(partial) - Mth.lerp(partial, player.yBobO, player.yBob);
      float pitch = player.getViewXRot(partial) - Mth.lerp(partial, player.xBobO, player.xBob);
      stack.mulPose(Axis.YP.rotationDegrees(-yaw * 0.1F));
      stack.mulPose(Axis.XP.rotationDegrees(-pitch * 0.1F));
   }
}
