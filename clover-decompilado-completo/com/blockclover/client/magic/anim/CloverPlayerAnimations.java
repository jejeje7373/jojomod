package com.blockclover.client.magic.anim;

import com.blockclover.BlockClover;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.farming.FarmGesture;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.combat.CastMeleeHandoff;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverCastTable;
import com.blockclover.magic.CloverClipCore;
import com.blockclover.magic.CloverFpArmPlayer;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverLocomotion;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverPosePlayer;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CastStartPayload;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent.LivingJumpEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class CloverPlayerAnimations {
   public static final ContextKey<CloverPlayerAnimations.PoseFrame> POSE = new ContextKey(BlockClover.id("clip_pose"));
   private static final int LAYER_TICKS = 4;
   private static final double MODE_NAME_TAG_LIFT = 0.6;
   private static final Map<Integer, CloverPlayerAnimations.Body> BODIES = new HashMap<>();
   private static final Map<String, CloverClipCore.BodyClip> CLIPS = new HashMap<>();
   private static final List<String> CLIP_IDS = List.of("idle", "walk", "run", "jump", "fall", "land", "crouch_entry", "crouch", "crouch_walk");
   private static final Map<String, CloverCastRigCore> RIGS = new HashMap<>();
   private static final Set<String> FAILED = new HashSet<>();
   private static boolean clipsFailed;
   private static boolean disabled;
   private static final CloverClipCore.Source ASSETS = path -> {
      String rest = path.substring("/assets/blockclover/".length());
      Resource resource = (Resource)Minecraft.getInstance()
         .getResourceManager()
         .getResource(BlockClover.id(rest))
         .orElseThrow(() -> new IOException("missing " + path));

      JsonObject t$;
      try (Reader reader = resource.openAsReader()) {
         t$ = JsonParser.parseReader(reader).getAsJsonObject();
      }

      return t$;
   };
   @Nullable
   private static CloverLocomotion.Frame fpMotion;
   private static CloverFpArmPlayer fpArms = new CloverFpArmPlayer();
   private static double fpAt = Double.NaN;
   private static CloverFpArmPlayer.Arms fpOut = CloverFpArmPlayer.Arms.REST_ARMS;
   private static CloverFpArmPlayer.Mode fpMode = CloverFpArmPlayer.Mode.VANILLA;
   private static boolean fpGrimoire;

   private CloverPlayerAnimations() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(CloverPlayerAnimations::registerModifier);
      modBus.addListener(CloverPlayerAnimations::registerReloadListener);
      NeoForge.EVENT_BUS.addListener(CloverPlayerAnimations::onRenderHand);
      NeoForge.EVENT_BUS.addListener(CloverPlayerAnimations::onLoggingOut);
      NeoForge.EVENT_BUS.addListener(CloverPlayerAnimations::onEntityLeave);
      NeoForge.EVENT_BUS.addListener(CloverPlayerAnimations::onPlayerTick);
      NeoForge.EVENT_BUS.addListener(CloverPlayerAnimations::onJump);
   }

   private static void registerModifier(RegisterRenderStateModifiersEvent event) {
      event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
         public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
            if (avatar instanceof AbstractClientPlayer player) {
               CloverPlayerAnimations.extractLiving(player, state);
            }

            CharacterRenderer.finishAvatar(avatar, state);
         }
      });
   }

   private static void registerReloadListener(AddClientReloadListenersEvent event) {
      event.addListener(BlockClover.id("player_animations"), (ResourceManagerReloadListener)manager -> {
         RIGS.clear();
         FAILED.clear();
         CLIPS.clear();
         BODIES.clear();
         fpMotion = null;
         fpAt = Double.NaN;
         clipsFailed = false;
      });
   }

   private static void fail(RuntimeException e) {
      disabled = true;
      BlockClover.LOGGER.error("Disabling the player clip sampler after an animation error", e);
   }

   public static boolean recovered(LivingEntity entity, CastStartPayload cast, double now) {
      return entity instanceof AbstractClientPlayer
         && BODIES.computeIfAbsent(entity.getId(), id -> new CloverPlayerAnimations.Body()).posingCast(entity, cast, now) == null;
   }

   @Nullable
   public static CloverPosePlayer.Gait gait(int entityId) {
      CloverPlayerAnimations.Body body = BODIES.get(entityId);
      return body == null ? null : (body.motion == null ? body.player.gait() : body.motion.gait());
   }

   @Nullable
   public static CloverLocomotion.Frame bodyMotion(int entityId) {
      CloverPlayerAnimations.Body body = BODIES.get(entityId);
      return body == null ? null : body.drawn;
   }

   @Nullable
   public static CloverLocomotion.Frame crouchMotion(AbstractClientPlayer player, float partial) {
      CloverPlayerAnimations.Body body = BODIES.get(player.getId());
      if (body != null && body.motion != null && player.onGround()) {
         CloverLocomotion.Frame frame = body.motion.frame(partial);
         return frame.clip().startsWith("crouch") ? frame : null;
      } else {
         return null;
      }
   }

   @Nullable
   public static CloverLocomotion.Frame firstPersonMotion() {
      return fpMotion;
   }

   public static CloverFpArmPlayer.Arms firstPersonArms() {
      return fpOut;
   }

   private static void onPlayerTick(Post event) {
      if (!disabled && event.getEntity() instanceof AbstractClientPlayer player) {
         try {
            BODIES.computeIfAbsent(player.getId(), id -> new CloverPlayerAnimations.Body()).observe(player);
         } catch (RuntimeException var3) {
            fail(var3);
         }
      }
   }

   private static void onJump(LivingJumpEvent event) {
      if (!disabled && event.getEntity() instanceof LocalPlayer player) {
         BODIES.computeIfAbsent(player.getId(), id -> new CloverPlayerAnimations.Body()).jumped = true;
      }
   }

   private static double groundBrace(AbstractClientPlayer player, double drop) {
      double reach = Math.min(3.0, 2.0 * drop + 0.16);
      AABB feet = player.getBoundingBox();
      double distance = -Shapes.collide(Axis.Y, feet, player.level().getBlockCollisions(player, feet.expandTowards(0.0, -reach, 0.0)), -reach);
      double fraction = Math.clamp(1.0 - distance / reach, 0.0, 1.0);
      return fraction * fraction * (3.0 - 2.0 * fraction);
   }

   @Nullable
   public static CloverCastRigCore rig(String moveId) {
      return rig(moveId, false);
   }

   @Nullable
   public static CloverCastRigCore rig(CastStartPayload cast) {
      return rig(cast.moveId(), cast.moveId().equals("mimosa_dream_healing_flower_basket") && ClientMimosaEffects.placed(cast.entityId(), cast.startTick()));
   }

   @Nullable
   private static CloverCastRigCore rig(String moveId, boolean crouch) {
      String key = crouch ? moveId + "/crouch" : moveId;
      CloverCastRigCore rig = RIGS.get(key);
      if (rig == null && !FAILED.contains(key)) {
         try {
            rig = CloverCastRigCore.load(moveId, ASSETS, crouch);
            RIGS.put(key, rig);
         } catch (RuntimeException | IOException var5) {
            FAILED.add(key);
            BlockClover.LOGGER.error("Player animations: move {} has no usable caster clip", moveId, var5);
         }
      }

      return rig;
   }

   @Nullable
   public static CloverClipCore.BodyClip clip(String id) {
      if (CLIPS.isEmpty() && !clipsFailed) {
         try {
            for (String name : CLIP_IDS) {
               CLIPS.put(name, CloverClipCore.loadBodyClip(name, ASSETS));
            }
         } catch (RuntimeException | IOException var3) {
            CLIPS.clear();
            clipsFailed = true;
            BlockClover.LOGGER.error("Could not load keyed player body clips", var3);
         }
      }

      return CLIPS.get(id);
   }

   public static void extractLiving(LivingEntity entity, HumanoidRenderState state) {
      if (!disabled) {
         try {
            extract(entity, state);
         } catch (RuntimeException var3) {
            fail(var3);
         }
      }
   }

   private static void extract(LivingEntity player, HumanoidRenderState state) {
      if (player.level() != null) {
         long gameTime = player.level().getGameTime();
         double now = (double)gameTime + state.partialTick;
         state.setRenderData(FarmGesture.KEY, FarmGesture.sample(player.getId(), now, player.getMainArm()));
         CloverPlayerAnimations.Body body = BODIES.computeIfAbsent(player.getId(), id -> new CloverPlayerAnimations.Body());
         body.drawn = null;
         if (player instanceof AbstractClientPlayer avatar) {
            body.observe(avatar);
         } else {
            body.track(player, now);
         }

         CloverLocomotion.Frame motion = body.motion == null ? null : body.motion.frame(state.partialTick);
         ClientModes.Mode mode = ClientModes.get(player.getId(), now);
         if (mode != null && state.nameTagAttachment != null) {
            state.nameTagAttachment = state.nameTagAttachment.add(0.0, 0.6, 0.0);
         }

         ClientCombos.Run swing = body.posingSwing(player, ClientCombos.current(player.getId(), now), now);
         if (swing != null) {
            face(state, swing.start.yaw());
            state.setRenderData(POSE, new CloverPlayerAnimations.PoseFrame(body.player.posed(swing.key, swing.pose(now), now), true));
         } else {
            CastStartPayload cast = body.posingCast(player, ClientCasts.active(player.getId(), gameTime), now);
            CloverCastRigCore rig = cast == null ? null : rig(cast);
            if (cast != null && rig != null) {
               double tick = ClientCasts.poseTick(cast, now - cast.startTick());
               if (tick >= 0.0 && tick < rig.end()) {
                  int side = CloverSwordAbility.side(cast.seed());
                  boolean mobileKeyed = nativeKeyedCast(player, rig);
                  CloverCastRigCore.Layer layer = !mobileKeyed && rig.upper() && mode == null && player instanceof AbstractClientPlayer
                     ? layer(player, cast, state.partialTick)
                     : null;
                  if (layer != null) {
                     face(state, cast.yaw() - (float)Math.toDegrees(layer.turn()));
                  } else if (mobileKeyed || mode == null || rig.sword() != null) {
                     CloverSwordAbility sword = rig.sword();
                     double turn = sword == null ? 0.0 : sword.bodyYaw(tick, side);
                     face(state, cast.yaw() - (float)Math.toDegrees(turn));
                  }

                  if (tick >= rig.poseStart()) {
                     double seconds = (tick - rig.poseStart() - 2.0) / 20.0;
                     Map<String, CloverClipCore.BonePose> pose = mobileKeyed
                        ? rig.casterPose(tick, side)
                        : body.player.cast(body.castKey(cast), rig.castClip(side), seconds, now);
                     pose = rig.aimArms(pose, tick, CloverCastRig.aimPitch(rig, cast));
                     if ("heath_ice_funeral".equals(cast.moveId())) {
                        pose = CloverHeathPose.body(pose, cast, tick);
                     }

                     if (layer != null) {
                        pose = rig.layered(pose, tick, layer);
                        body.player.drew(pose);
                        body.drawn = motion;
                     }

                     state.setRenderData(
                        POSE, new CloverPlayerAnimations.PoseFrame(pose, true, layer == null ? 0.0 : layer.weight(), mobileKeyed ? cast : null)
                     );
                     return;
                  }
               }
            }

            CloverCastRigCore modeRig = mode == null ? null : rig(mode.state().moveId());
            if (modeRig == null
               || mode.phase(now) == ClientModes.Phase.HELD
                  && (!plain(player) || (motion != null ? !motion.clip().equals("idle") : body.player.updateGait(body.speed) != CloverPosePlayer.Gait.IDLE))) {
               if (!plain(player)) {
                  if (body.player.source() != null) {
                     body.player = new CloverPosePlayer();
                  }
               } else if (motion != null) {
                  if (body.base != null && body.moving >= 1.0 && body.baseKey.equals(body.player.source())) {
                     body.player = body.base;
                  }

                  body.base = null;
                  state.setRenderData(POSE, new CloverPlayerAnimations.PoseFrame(body.player.posed(motion.clip(), locomotion(motion), now), false));
                  body.drawn = motion;
               } else if (!(player instanceof AbstractClientPlayer)) {
                  CloverPosePlayer.Gait gait = body.player.updateGait(body.speed);

                  CloverClipCore.BodyClip clip = clip(switch (gait) {
                     case IDLE -> "idle";
                     case WALK -> "walk";
                     case RUN -> "run";
                  });
                  if (clip != null) {
                     Map<String, CloverClipCore.BonePose> posex = body.player.locomotion(clip, now, CloverPosePlayer.rate(clip.speed(), body.speed));
                     state.setRenderData(POSE, new CloverPlayerAnimations.PoseFrame(posex, false));
                  }
               }
            } else {
               double secondsx = (mode.poseTick(now) - modeRig.poseStart() - 2.0) / 20.0;
               Map<String, CloverClipCore.BonePose> posex = body.player.cast(mode.key(now), modeRig.castClip(), secondsx, now);
               state.setRenderData(POSE, new CloverPlayerAnimations.PoseFrame(posex, true));
            }
         }
      }
   }

   private static Map<String, CloverClipCore.BonePose> locomotion(CloverLocomotion.Frame motion) {
      Map<String, CloverClipCore.BonePose> pose = CLIPS.get(motion.clip()).sampleTick(motion.tick());
      return motion.landingBlend() > 0.0 ? CloverClipCore.blend(pose, CLIPS.get("land").sampleTick(0.0), motion.landingBlend() * 2.0) : pose;
   }

   public static boolean nativeKeyedCast(LivingEntity caster, CloverCastRigCore rig) {
      return caster instanceof AbstractClientPlayer && rig.upper() && !rig.hasTakes() && CharacterRenderMode.get().draws;
   }

   @Nullable
   public static CloverCastRigCore.Layer layer(LivingEntity player, CastStartPayload cast, float partial) {
      CloverPlayerAnimations.Body body = BODIES.get(player.getId());
      if (!disabled && body != null && body.motion != null && player.level() != null) {
         String key = body.castKey(cast);
         if (body.base == null || !key.equals(body.baseKey)) {
            body.base = new CloverPosePlayer();
            body.baseKey = key;
         }

         CloverLocomotion.Frame motion = body.motion.frame(partial);
         double w = body.movingO + (body.moving - body.movingO) * partial;
         w = w * w * (3.0 - 2.0 * w);
         double turn = -Math.toRadians(Mth.wrapDegrees(Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot) - cast.yaw())) * w;
         return new CloverCastRigCore.Layer(body.base.posed(motion.clip(), locomotion(motion), (double)player.level().getGameTime() + partial), w, turn);
      } else {
         return null;
      }
   }

   private static void face(HumanoidRenderState state, float yaw) {
      if (state.getRenderData(CharacterRenderer.COMBO_ONE) == null) {
         float head = state.bodyRot + state.yRot;
         state.bodyRot = yaw;
         state.yRot = Mth.wrapDegrees(head - yaw);
      }
   }

   private static boolean plain(LivingEntity player) {
      return !player.isUsingItem() && locomotionPosture(player);
   }

   private static boolean locomotionPosture(LivingEntity player) {
      boolean avatar = player instanceof AbstractClientPlayer;
      return (player.getPose() == Pose.STANDING || avatar && player.getPose() == Pose.CROUCHING)
         && !player.isPassenger()
         && !player.isFallFlying()
         && !player.isSwimming()
         && !player.isSleeping()
         && !player.isAutoSpinAttack()
         && !(player instanceof Player p && p.getAbilities().flying)
         && (!avatar || player.isAlive() && !player.isInWater() && !player.isInLava() && !player.onClimbable() && !player.isSpectator());
   }

   public static void apply(HumanoidModel<?> model, HumanoidRenderState state) {
      CloverPlayerAnimations.PoseFrame frame = disabled ? null : (CloverPlayerAnimations.PoseFrame)state.getRenderData(POSE);

      try {
         if (frame != null) {
            applyPose(model, frame, state);
         }

         FarmGesture farm = (FarmGesture)state.getRenderData(FarmGesture.KEY);
         if (farm != null && (frame == null || !frame.cast())) {
            farm.apply(model, state);
         }

         CloverModeBones.capture(model, state);
      } catch (RuntimeException var4) {
         fail(var4);
      }
   }

   public static void applyKeyed(HumanoidModel<?> model, HumanoidRenderState state, CloverPlayerAnimations.PoseFrame frame) {
      applyPose(model, frame, state);
   }

   private static void applyPose(HumanoidModel<?> model, CloverPlayerAnimations.PoseFrame frame, HumanoidRenderState state) {
      Map<String, CloverClipCore.BonePose> pose = frame.pose();
      boolean arms = frame.cast() || state.attackTime <= 0.0F && plainArm(state.rightArmPose) && plainArm(state.leftArmPose);
      root(model.root(), pose.get("biped"));
      if (frame.ground() > 0.0 && state.isCrouching) {
         ModelPart var10000 = model.root();
         var10000.y = var10000.y - 2.1333334F * (float)frame.ground();
         model.head.y = Mth.lerp((float)frame.ground(), model.head.y, model.head.getInitialPose().y());
      }

      part(model.body, pose.get("bipedBody"));
      part(model.rightLeg, pose.get("bipedRightLeg"));
      part(model.leftLeg, pose.get("bipedLeftLeg"));
      if (arms) {
         part(model.rightArm, pose.get("bipedRightArm"));
         part(model.leftArm, pose.get("bipedLeftArm"));
      }

      CloverClipCore.BonePose head = pose.get("bipedHead");
      if (head != null && head.rot() != null) {
         Quaternionf tilt = new Quaternionf().rotationZYX((float)head.rot()[2], (float)(-head.rot()[1]), (float)(-head.rot()[0]));
         Vector3f angles = tilt.rotateZYX(model.head.zRot, model.head.yRot, model.head.xRot).getEulerAnglesZYX(new Vector3f());
         model.head.xRot = angles.x;
         model.head.yRot = angles.y;
         model.head.zRot = angles.z;
      }
   }

   private static boolean plainArm(ArmPose pose) {
      return pose == ArmPose.EMPTY || pose == ArmPose.ITEM;
   }

   private static void part(ModelPart part, @Nullable CloverClipCore.BonePose b) {
      part.resetPose();
      if (b != null) {
         if (b.rot() != null) {
            part.xRot = part.xRot + (float)(-b.rot()[0]);
            part.yRot = part.yRot + (float)(-b.rot()[1]);
            part.zRot = part.zRot + (float)b.rot()[2];
         }

         if (b.pos() != null) {
            part.x = part.x + (float)(-b.pos()[0]);
            part.y = part.y + (float)(-b.pos()[1]);
            part.z = part.z + (float)b.pos()[2];
         }

         if (b.scale() != null) {
            part.xScale = part.xScale * (float)b.scale()[0];
            part.yScale = part.yScale * (float)b.scale()[1];
            part.zScale = part.zScale * (float)b.scale()[2];
         }
      }
   }

   private static void root(ModelPart root, @Nullable CloverClipCore.BonePose b) {
      if (b != null) {
         float xr = b.rot() == null ? 0.0F : (float)(-b.rot()[0]);
         float yr = b.rot() == null ? 0.0F : (float)(-b.rot()[1]);
         float zr = b.rot() == null ? 0.0F : (float)b.rot()[2];
         Vector3f feet = new Quaternionf().rotationZYX(zr, yr, xr).transform(new Vector3f(0.0F, 24.0F, 0.0F));
         root.xRot = xr;
         root.yRot = yr;
         root.zRot = zr;
         root.x = -feet.x + (b.pos() == null ? 0.0F : (float)(-b.pos()[0]));
         root.y = 24.0F - feet.y + (b.pos() == null ? 0.0F : (float)(-b.pos()[1]));
         root.z = -feet.z + (b.pos() == null ? 0.0F : (float)b.pos()[2]);
      }
   }

   private static void onRenderHand(RenderHandEvent event) {
      if (!disabled) {
         try {
            renderHand(event);
         } catch (RuntimeException var2) {
            fail(var2);
         }
      }
   }

   private static void renderHand(RenderHandEvent event) {
      boolean main = event.getHand() == InteractionHand.MAIN_HAND;
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && mc.level != null && !player.isScoping() && !player.isInvisible()) {
         double now = (double)mc.level.getGameTime() + event.getPartialTick();
         FarmGesture farm = FarmGesture.sample(player.getId(), now, player.getMainArm());
         if (farm != null && (main || farm.water() || farm.cook() || farm.mine()) && !player.isUsingItem()) {
            drawArm(event, player, main ? player.getMainArm() : player.getMainArm().getOpposite(), farm.arm(main), event.getSwingProgress());
            event.setCanceled(true);
         } else if (ClientCasts.active(player.getId(), mc.level.getGameTime()) != null
            || ClientModes.has(player.getId())
            || ClientCombos.current(player.getId(), now) != null
            || ClientRevchiRansomPose.activeCue(player.getId(), now) != null
            || player.getMainHandItem().getItem() instanceof CloverGrimoireItem) {
            if (now != fpAt) {
               fpAt = now;
               updateFirstPerson(player, mc.level.getGameTime(), now, event.getPartialTick());
            }

            CloverFpArmPlayer.Arms arms = fpOut;
            if (main) {
               if (fpMode == CloverFpArmPlayer.Mode.VANILLA) {
                  if (!fpGrimoire) {
                     return;
                  }

                  drawArm(event, player, player.getMainArm(), CloverFpArmPlayer.REST, event.getSwingProgress());
               } else {
                  if (fpMode == CloverFpArmPlayer.Mode.BOB) {
                     return;
                  }

                  if (!fpGrimoire && (CloverFpArmPlayer.atRest(arms.main()) || !event.getItemStack().isEmpty())) {
                     return;
                  }

                  drawArm(event, player, player.getMainArm(), arms.main(), event.getSwingProgress());
               }
            } else {
               if (fpMode == CloverFpArmPlayer.Mode.VANILLA || arms.off() == null || !event.getItemStack().isEmpty()) {
                  return;
               }

               drawArm(event, player, player.getMainArm().getOpposite(), arms.off(), 0.0F);
            }

            event.setCanceled(true);
         }
      }
   }

   private static void updateFirstPerson(LocalPlayer player, long gameTime, double now, float partialTick) {
      CloverPlayerAnimations.Body body = BODIES.computeIfAbsent(player.getId(), id -> new CloverPlayerAnimations.Body());
      body.observe(player);
      fpMotion = null;
      boolean offEmpty = player.getOffhandItem().isEmpty();
      ClientModes.Mode mode = ClientModes.get(player.getId(), now);
      fpGrimoire = player.getMainHandItem().getItem() instanceof CloverGrimoireItem
         || !player.isUsingItem()
            && (
               CloverMeleeCombo.bookBattle(player)
                  || (mode != null || ClientCasts.active(player.getId(), gameTime) != null) && CloverPlayerGrimoire.equipped(player) != null
            );
      CloverCastRigCore modeRig = mode == null ? null : rig(mode.state().moveId());
      CastStartPayload activeCast = !fpGrimoire && !player.getMainHandItem().isEmpty() ? null : ClientCasts.active(player.getId(), gameTime);
      CastStartPayload cast = body.posingCast(player, activeCast, now);
      ClientCombos.Run activeSwing = ClientCombos.current(player.getId(), now);
      ClientCombos.Run swing = body.posingSwing(player, activeSwing, now);
      boolean movingRecovery = activeCast != null && cast == null || activeSwing != null && swing == null;
      if (!fpGrimoire && cast != null && !CloverCastTable.bookless(cast.moveId())) {
         cast = null;
      }

      CloverCastRigCore rig = cast == null ? null : rig(cast);
      CloverLocomotion.Frame motion = body.motion == null ? null : body.motion.frame(partialTick);
      String key;
      CloverFpArmPlayer.Arms target;
      if (swing != null && swing.step.fpArm() != null) {
         fpMode = CloverFpArmPlayer.Mode.FULL;
         double tick = swing.local(now);
         key = swing.key;
         boolean leftMain = swing.combo.id().equals("basic_brawl") && player.getMainArm() == HumanoidArm.LEFT;
         target = new CloverFpArmPlayer.Arms(
            CloverClipCore.fpArmAt(swing.step.fpArm(), tick, leftMain),
            swing.step.hasOffArm() && offEmpty ? CloverClipCore.fpArmAt(swing.step.fpArm(), tick, !leftMain) : null
         );
      } else if (rig == null || modeRig != null && !(ClientCasts.poseTick(cast, now - cast.startTick()) < rig.end())) {
         if (modeRig != null && !movingRecovery) {
            fpMode = CloverFpArmPlayer.Mode.FULL;
            double tick = mode.poseTick(now);
            key = mode.key(now);
            target = new CloverFpArmPlayer.Arms(
               CloverClipCore.fpArmAt(modeRig.fpArm(), tick, false),
               modeRig.hasFpOffArm() && offEmpty ? CloverClipCore.fpArmAt(modeRig.fpArm(), tick, true) : null
            );
         } else {
            fpMode = CloverFpArmPlayer.mode(player.getAttackAnim(partialTick) > 0.0F, plain(player), fpGrimoire || player.getMainHandItem().isEmpty());
            if (motion != null && fpMode != CloverFpArmPlayer.Mode.VANILLA) {
               boolean full = fpMode == CloverFpArmPlayer.Mode.FULL;
               boolean leftMain = player.getMainArm() == HumanoidArm.LEFT;
               key = full ? motion.clip() : motion.clip() + "/bob";
               double weight = full ? 1.0 : 0.3;
               target = CloverFpArmPlayer.clipArms(CLIPS.get(motion.clip()), motion.tick(), weight, full && offEmpty, leftMain);
               if (motion.landingBlend() > 0.0) {
                  CloverFpArmPlayer.Arms contact = CloverFpArmPlayer.clipArms(CLIPS.get("land"), 0.0, weight, full && offEmpty, leftMain);
                  target = new CloverFpArmPlayer.Arms(
                     CloverFpArmPlayer.lerp(target.main(), contact.main(), motion.landingBlend()),
                     target.off() != null && contact.off() != null ? CloverFpArmPlayer.lerp(target.off(), contact.off(), motion.landingBlend()) : null
                  );
               }

               fpMotion = motion;
            } else {
               key = "vanilla";
               target = CloverFpArmPlayer.Arms.REST_ARMS;
            }
         }
      } else {
         fpMode = CloverFpArmPlayer.Mode.FULL;
         double tick = ClientCasts.poseTick(cast, now - cast.startTick());
         key = body.castKey(cast);
         target = new CloverFpArmPlayer.Arms(
            CloverClipCore.fpArmAt(rig.fpArm(), tick, false), rig.hasFpOffArm() && offEmpty ? CloverClipCore.fpArmAt(rig.fpArm(), tick, true) : null
         );
         if ("heath_ice_funeral".equals(cast.moveId())) {
            target = CloverHeathPose.arms(target, cast, tick);
         }
      }

      fpOut = fpArms.play(key, target, now);
      CloverClipCore.ArmPose ransomArm = ClientRevchiRansomPose.firstPersonArm(player, now, fpOut.main());
      if (ransomArm != null) {
         fpMode = CloverFpArmPlayer.Mode.FULL;
         fpOut = new CloverFpArmPlayer.Arms(ransomArm, fpOut.off());
      }
   }

   public static CloverClipCore.ArmPose firstPersonArm() {
      return fpOut.main();
   }

   public static CloverFpArmPlayer.Mode firstPersonMode() {
      return fpMode;
   }

   private static void drawArm(RenderHandEvent event, AbstractClientPlayer player, HumanoidArm arm, CloverClipCore.ArmPose motion, float attack) {
      boolean right = arm != HumanoidArm.LEFT;
      float invert = right ? 1.0F : -1.0F;
      float equip = event.getEquipProgress();
      float sqrtAttack = Mth.sqrt(attack);
      float xSwing = -0.3F * Mth.sin(sqrtAttack * (float) Math.PI);
      float ySwing = 0.4F * Mth.sin(sqrtAttack * (float) (Math.PI * 2));
      float zSwing = -0.4F * Mth.sin(attack * (float) Math.PI);
      double[] p = motion.pos();
      double[] r = motion.rot();
      PoseStack poseStack = event.getPoseStack();
      poseStack.pushPose();

      try {
         poseStack.translate(invert * (xSwing + 0.64000005F + (float)p[0]), ySwing - 0.6F + equip * -0.6F + (float)p[1], zSwing - 0.71999997F + (float)p[2]);
         poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(invert * 45.0F));
         float zSwingRot = Mth.sin(attack * attack * (float) Math.PI);
         float ySwingRot = Mth.sin(sqrtAttack * (float) Math.PI);
         poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(invert * ySwingRot * 70.0F));
         poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(invert * zSwingRot * -20.0F));
         poseStack.translate(invert * -1.0F, 3.6F, 3.5F);
         poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(invert * 120.0F));
         poseStack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(200.0F));
         poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(invert * -135.0F));
         poseStack.translate(invert * 5.6F, 0.0F, 0.0F);
         AvatarRenderer<AbstractClientPlayer> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getPlayerRenderer(player);
         ModelPart part = right ? ((PlayerModel)renderer.getModel()).rightArm : ((PlayerModel)renderer.getModel()).leftArm;
         PartPose rest = part.getInitialPose();
         boolean mode = ClientModes.has(player.getId());
         float z0 = right ? 0.1F : -0.1F;
         poseStack.translate(rest.x() / 16.0F, rest.y() / 16.0F, rest.z() / 16.0F);
         poseStack.mulPose(com.mojang.math.Axis.ZP.rotation(z0));
         poseStack.mulPose(
            new Quaternionf().rotationZYX((float)Math.toRadians(invert * r[2]), (float)Math.toRadians(invert * r[1]), (float)Math.toRadians(r[0]))
         );
         poseStack.mulPose(com.mojang.math.Axis.ZP.rotation(-z0));
         poseStack.translate(-rest.x() / 16.0F, -rest.y() / 16.0F, -rest.z() / 16.0F);
         boolean gloved = ClientLuckEffects.glovesCoverArms(player.getId());
         if ((mode || gloved || CloverMoveVfxRenderer.needsFirstPersonSleeve()) && player.level() != null) {
            CloverModeBones.captureFirstPerson(poseStack, part, right, (double)player.level().getGameTime() + event.getPartialTick());
         }

         if (!gloved) {
            if (right) {
               renderer.renderRightHand(
                  poseStack,
                  event.getSubmitNodeCollector(),
                  event.getPackedLight(),
                  player.getSkin().body().texturePath(),
                  player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE),
                  player
               );
            } else {
               renderer.renderLeftHand(
                  poseStack,
                  event.getSubmitNodeCollector(),
                  event.getPackedLight(),
                  player.getSkin().body().texturePath(),
                  player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE),
                  player
               );
            }
         }
      } finally {
         poseStack.popPose();
      }
   }

   private static void onLoggingOut(LoggingOut event) {
      BODIES.clear();
      CloverModeBones.clear();
      fpMotion = null;
      fpArms = new CloverFpArmPlayer();
      fpAt = Double.NaN;
      fpOut = CloverFpArmPlayer.Arms.REST_ARMS;
      fpMode = CloverFpArmPlayer.Mode.VANILLA;
   }

   private static void onEntityLeave(EntityLeaveLevelEvent event) {
      if (event.getLevel().isClientSide()) {
         BODIES.remove(event.getEntity().getId());
      }
   }

   private static final class Body {
      CloverPosePlayer player = new CloverPosePlayer();
      double speed;
      double lastNow = Double.NaN;
      @Nullable
      CastStartPayload cast;
      String castKey = "";
      @Nullable
      Object releasedSwing;
      String releasedCast = "";
      @Nullable
      CloverLocomotion motion;
      @Nullable
      CloverLocomotion.Frame drawn;
      int observedTick = Integer.MIN_VALUE;
      boolean jumped;
      double moving;
      double movingO;
      @Nullable
      CloverPosePlayer base;
      String baseKey = "";

      void observe(AbstractClientPlayer avatar) {
         if (this.observedTick != avatar.tickCount) {
            double dx = avatar.getX() - avatar.xo;
            double dz = avatar.getZ() - avatar.zo;
            double dy = avatar.getY() - avatar.yo;
            boolean discontinuity = avatar.tickCount != this.observedTick + 1 || dx * dx + dz * dz > 16.0 || Math.abs(dy) > 8.0;
            this.observedTick = avatar.tickCount;
            boolean takeoff = this.jumped;
            this.jumped = false;
            boolean eligible = CloverPlayerAnimations.locomotionPosture(avatar);
            if (discontinuity || !eligible) {
               this.motion = null;
               this.drawn = null;
               this.speed = 0.0;
               if (this.player.source() != null) {
                  this.player = new CloverPosePlayer();
               }
            }

            if (eligible && CloverPlayerAnimations.clip("idle") != null) {
               if (this.motion == null) {
                  this.motion = new CloverLocomotion(CloverPlayerAnimations.CLIPS);
               }

               if (!discontinuity) {
                  this.speed = this.speed + (Math.hypot(dx, dz) * 20.0 / avatar.getScale() - this.speed) * 0.5;
               }

               double rise = discontinuity ? 0.0 : dy;
               this.motion
                  .tick(
                     new CloverLocomotion.Motion(
                        avatar.onGround(),
                        avatar.getPose() == Pose.CROUCHING || avatar.isCrouching(),
                        takeoff && !discontinuity,
                        !(avatar instanceof LocalPlayer),
                        rise,
                        this.speed,
                        !avatar.onGround() && rise < 0.0 ? CloverPlayerAnimations.groundBrace(avatar, -rise) : 0.0
                     )
                  );
               double target = this.motion.frame(0.0).clip().equals("idle") ? 0.0 : 1.0;
               this.movingO = discontinuity ? target : this.moving;
               this.moving = discontinuity ? target : this.moving + Math.clamp(target - this.moving, -0.25, 0.25);
            }
         }
      }

      void track(LivingEntity player, double now) {
         double dt = Double.isNaN(this.lastNow) ? 1.0 : Math.max(0.0, Math.min(20.0, now - this.lastNow));
         if (Double.isNaN(this.lastNow) || now > this.lastNow) {
            this.lastNow = now;
         }

         double dx = player.getX() - player.xo;
         double dz = player.getZ() - player.zo;
         double raw = Math.sqrt(dx * dx + dz * dz) * 20.0 / player.getScale();
         this.speed = this.speed + (raw - this.speed) * (1.0 - Math.pow(0.5, dt));
      }

      String castKey(CastStartPayload c) {
         if (this.cast == null || this.cast.startTick() != c.startTick() || !this.cast.moveId().equals(c.moveId())) {
            this.cast = c;
            this.castKey = c.moveId() + "@" + c.startTick();
         }

         return this.castKey;
      }

      boolean wantsMovement(LivingEntity entity) {
         if (entity instanceof LocalPlayer local) {
            Input keys = local.input.keyPresses;
            return keys.forward() != keys.backward() || keys.left() != keys.right() || keys.jump();
         } else {
            return entity instanceof AbstractClientPlayer && Math.hypot(entity.getX() - entity.xo, entity.getZ() - entity.zo) > 0.025;
         }
      }

      @Nullable
      ClientCombos.Run posingSwing(LivingEntity entity, @Nullable ClientCombos.Run run, double now) {
         if (run == null) {
            return null;
         } else {
            int[] hits = run.step.hits();
            if (run.local(now) - hits[hits.length - 1] >= 1.0 && this.wantsMovement(entity)) {
               this.releasedSwing = run.start;
            }

            return run.start.equals(this.releasedSwing) ? null : run;
         }
      }

      @Nullable
      CastStartPayload posingCast(LivingEntity entity, @Nullable CastStartPayload cast, double now) {
         if (cast == null) {
            return null;
         } else {
            CloverCastRigCore rig = CloverPlayerAnimations.rig(cast);
            double age = now - cast.startTick();
            if (CloverHeathKit.isPage(cast.moveId()) && rig != null && rig.hasTakes() && CloverHeathPose.finished(entity, cast, age, rig.takes(1).end())) {
               return null;
            } else if (!(entity instanceof AbstractClientPlayer)) {
               return cast;
            } else {
               if (rig != null) {
                  double end = rig.hasTakes() ? Math.min(rig.end(), rig.takes(CloverSwordAbility.side(cast.seed())).end()) : rig.end();
                  if (ClientCasts.poseTick(cast, age) >= end) {
                     return null;
                  }
               }

               String key = this.castKey(cast);
               if (key.equals(this.releasedCast)) {
                  return null;
               } else {
                  ClientCombos.Run step = ClientCombos.current(entity.getId(), now);
                  if (entity instanceof Player p
                        && (
                           CastMeleeHandoff.meleeOwnsBody(CloverMeleeCombo.state(p), cast.startTick())
                              || CloverUnrealSword.start(p).strike() >= 0 && CloverUnrealSword.start(p).strikeTick() >= cast.startTick()
                        )
                     || step != null && step.start.startTick() >= cast.startTick()) {
                     this.releasedCast = key;
                     return null;
                  } else if (!this.wantsMovement(entity)) {
                     return cast;
                  } else {
                     double interruptFrom = rig != null && Double.isFinite(rig.interruptFrom())
                        ? rig.interruptFrom()
                        : CloverCastRecovery.release(entity, cast, now) + 1.0;
                     if (age < interruptFrom) {
                        return cast;
                     } else {
                        this.releasedCast = key;
                        return null;
                     }
                  }
               }
            }
         }
      }
   }

   public record PoseFrame(Map<String, CloverClipCore.BonePose> pose, boolean cast, double ground, @Nullable CastStartPayload mobileCast) {
      public PoseFrame(Map<String, CloverClipCore.BonePose> pose, boolean cast) {
         this(pose, cast, cast ? 0.0 : 1.0, null);
      }
   }
}
