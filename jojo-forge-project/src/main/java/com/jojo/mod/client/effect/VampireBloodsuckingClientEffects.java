package com.jojo.mod.client.effect;

import com.jojo.mod.client.animation.VampirePlayerAnimationController;
import com.jojo.mod.client.camera.VampireFreezerHandAnchor;
import com.jojo.mod.client.render.UniversalLivingEntityRenderOverride;
import com.jojo.mod.client.vampire.VampireClientData;
import com.jojo.mod.network.S2CVampireBloodsuckingEffectPacket;
import com.jojo.mod.vampire.skill.impl.BloodsuckingSkill;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.client.event.RenderLivingEvent.Post;
import net.minecraftforge.client.event.RenderLivingEvent.Pre;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireBloodsuckingClientEffects {
   public static final int BARS_START_TICK = 40;
   public static final int BARS_FULL_TICK = 50;
   public static final int CAMERA_CUT_TICK = 40;
   public static final int CAMERA_TRANSITION_END_TICK = 50;
   public static final int BARS_OUT_START_TICK = Math.max(50, BloodsuckingSkill.THROW_COMMAND_TICK - 10);
   public static final int BARS_END_TICK = BloodsuckingSkill.THROW_COMMAND_TICK;
   public static final int CAMERA_RESTORE_START_TICK = BloodsuckingSkill.THROW_COMMAND_TICK;
   public static final int CAMERA_RESTORE_END_TICK = 170;
   public static final int ABSORB_VISUAL_END_TICK = BARS_OUT_START_TICK;
   private static final int DAMAGE_FOCUS_RAYS = 68;
   private static final float DAMAGE_FOCUS_LIFETIME_TICKS = 9.5F;
   private static final float DAMAGE_FOCUS_FAST_APPEAR_TICKS = 0.65F;
   private static final float DAMAGE_FOCUS_CLEAR_RADIUS_RATIO = 0.285F;
   private static final float DAMAGE_FOCUS_GUI_Z = 120.0F;
   private static final float CINEMATIC_BAR_GUI_Z = 520.0F;
   private static final ResourceLocation BLOOD_RIBBON_TEXTURE = new ResourceLocation("jojo", "textures/effect/vampire_blood_ribbon.png");
   private static final int BLOOD_TENDRILS = 6;
   private static final int BLOOD_RIBBON_SEGMENTS = 40;
   private static final int BLOOD_PULSES_PER_TENDRIL = 6;
   private static final float BLOOD_FLOW_SPEED = 0.084F;
   private static final float HAND_AXIS_ORBIT_SPEED = 0.006F;
   private static final int HAND_INK_STREAMS = 7;
   private static final int HAND_INK_DRIPS = 12;
   private static final int HAND_INK_BURST_BLOBS = 14;
   private static final int HAND_INK_SPLASH_STREAKS = 10;
   private static final float HAND_INK_BURST_LIFETIME_TICKS = 13.0F;
   private static final double HAND_INK_BURST_GRAVITY = 6.2;
   private static final double[] BLOOD_SOURCE_HEIGHT_FRACTIONS = new double[]{0.94, 0.88, 0.82, 0.9, 0.84, 0.78, 0.86, 0.8, 0.74};
   private static final double[] BLOOD_SOURCE_SIDE_FRACTIONS = new double[]{0.0, -0.12, 0.14, -0.22, 0.24, -0.08, 0.1, -0.18, 0.2};
   private static final double[] BLOOD_SOURCE_DEPTH_FRACTIONS = new double[]{0.5, 0.49, 0.49, 0.47, 0.47, 0.5, 0.48, 0.46, 0.46};
   private static final Map<Integer, VampireBloodsuckingClientEffects.ActiveEffect> ACTIVE = new HashMap<>();
   private static final Map<Integer, VampireBloodsuckingClientEffects.TargetRenderState> TARGET_RENDER_STATES = new HashMap<>();

   private VampireBloodsuckingClientEffects() {
   }

   public static void start(S2CVampireBloodsuckingEffectPacket packet) {
      if (packet != null) {
         if (packet.durationTicks() <= 0) {
            ACTIVE.remove(packet.casterId());
            clearLocalAnimationLock(packet.casterId());
            clearHandAnchor(packet.casterId());
         } else {
            int durationTicks = Math.max(1, packet.durationTicks());
            VampireBloodsuckingClientEffects.ActiveEffect current = ACTIVE.get(packet.casterId());
            if (current != null && current.targetId == packet.targetId() && current.age <= current.durationTicks) {
               current.durationTicks = Math.max(current.durationTicks, durationTicks);
            } else {
               if (packet.targetId() < 0) {
                  clearHandAnchor(packet.casterId());
               }

               ACTIVE.put(packet.casterId(), new VampireBloodsuckingClientEffects.ActiveEffect(packet.targetId(), durationTicks));
            }
         }
      }
   }

   public static boolean isLocalInputLocked() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null) {
         return false;
      } else {
         int localId = minecraft.player.getId();

         for (Entry<Integer, VampireBloodsuckingClientEffects.ActiveEffect> entry : ACTIVE.entrySet()) {
            VampireBloodsuckingClientEffects.ActiveEffect effect = entry.getValue();
            if (effect != null && effect.age <= effect.durationTicks) {
               if (entry.getKey() == localId) {
                  return true;
               }

               if (effect.targetId == localId && effect.age < BloodsuckingSkill.THROW_COMMAND_TICK) {
                  return true;
               }
            }
         }

         return false;
      }
   }

   public static boolean isActiveForCaster(Player player) {
      if (player == null) {
         return false;
      } else {
         VampireBloodsuckingClientEffects.ActiveEffect effect = ACTIVE.get(player.getId());
         return effect != null && effect.age <= effect.durationTicks && effect.age < BloodsuckingSkill.THROW_COMMAND_TICK;
      }
   }

   public static VampireBloodsuckingClientEffects.CinematicView getLocalCinematicView(float partialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null) {
         VampireBloodsuckingClientEffects.ActiveEffect effect = ACTIVE.get(minecraft.player.getId());
         if (effect != null && effect.targetId >= 0 && effect.age <= effect.durationTicks) {
            Entity caster = minecraft.level.getEntity(minecraft.player.getId());
            if (caster != null && minecraft.level.getEntity(effect.targetId) instanceof LivingEntity target && caster.isAlive() && target.isAlive()) {
               return new VampireBloodsuckingClientEffects.CinematicView(
                  caster, target, (float)effect.age + Mth.clamp(partialTick, 0.0F, 1.0F), effect.durationTicks
               );
            }

            return null;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public static float getLocalCinematicBarAmount(float partialTick) {
      VampireBloodsuckingClientEffects.CinematicView view = getLocalCinematicView(partialTick);
      return view == null ? 0.0F : cinematicBarAmount(view.age());
   }

   private static float cinematicBarAmount(float age) {
      if (age < 40.0F || age >= (float)BARS_END_TICK) {
         return 0.0F;
      } else if (age < 50.0F) {
         return smoothStep((age - 40.0F) / (float)Math.max(1, 10));
      } else {
         return age < (float)BARS_OUT_START_TICK
            ? 1.0F
            : 1.0F - smoothStep((age - (float)BARS_OUT_START_TICK) / (float)Math.max(1, BARS_END_TICK - BARS_OUT_START_TICK));
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            ACTIVE.clear();
            TARGET_RENDER_STATES.clear();
            VampireFreezerHandAnchor.clear();
         } else {
            Iterator<Entry<Integer, VampireBloodsuckingClientEffects.ActiveEffect>> iterator = ACTIVE.entrySet().iterator();

            while (iterator.hasNext()) {
               Entry<Integer, VampireBloodsuckingClientEffects.ActiveEffect> entry = iterator.next();
               VampireBloodsuckingClientEffects.ActiveEffect effect = entry.getValue();
               effect.age++;
               Entity caster = minecraft.level.getEntity(entry.getKey());
               Entity targetEntity = effect.targetId < 0 ? null : minecraft.level.getEntity(effect.targetId);
               if (caster == null || !caster.isAlive() || effect.age > effect.durationTicks) {
                  iterator.remove();
                  clearHandAnchor(entry.getKey());
                  if (effect.targetId >= 0) {
                     clearLocalAnimationLock(entry.getKey());
                  }
               } else if (effect.targetId >= 0) {
                  if (targetEntity instanceof LivingEntity) {
                     LivingEntity target = (LivingEntity)targetEntity;
                     if (target.isAlive()) {
                        continue;
                     }
                  }

                  iterator.remove();
                  clearLocalAnimationLock(entry.getKey());
                  clearHandAnchor(entry.getKey());
               }
            }
         }
      }
   }

   public static UniversalLivingEntityRenderOverride.Transform getUniversalRenderTransform(LivingEntity target, float partialTick) {
      VampireBloodsuckingClientEffects.VisualAttachment attachment = findVisualAttachment(target, partialTick);
      if (attachment == null) {
         return null;
      } else {
         float yaw = attachment.targetYaw();
         return new UniversalLivingEntityRenderOverride.Transform(
            attachment.visualFeet(), attachment.grip().subtract(attachment.visualFeet()), palmBasisRotation(attachment), yaw, 0.0F, yaw, yaw, false
         );
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderLivingPre(Pre<?, ?> event) {
      if (!UniversalLivingEntityRenderOverride.isDispatcherMixinActive()) {
         if (!event.isCanceled()) {
            LivingEntity target = event.getEntity();
            if (target != null && !TARGET_RENDER_STATES.containsKey(target.getId())) {
               float partialTick = event.getPartialTick();
               VampireBloodsuckingClientEffects.VisualAttachment attachment = findVisualAttachment(target, partialTick);
               if (attachment != null) {
                  VampireBloodsuckingClientEffects.TargetRenderState saved = VampireBloodsuckingClientEffects.TargetRenderState.capture(target);
                  TARGET_RENDER_STATES.put(target.getId(), saved);
                  PoseStack poseStack = event.getPoseStack();
                  poseStack.pushPose();
                  Vec3 renderedFeet = interpolatedPosition(target, partialTick);
                  Vec3 translation = attachment.visualFeet.subtract(renderedFeet);
                  poseStack.translate(translation.x, translation.y, translation.z);
                  Vec3 pivotOffset = attachment.grip.subtract(attachment.visualFeet);
                  poseStack.translate(pivotOffset.x, pivotOffset.y, pivotOffset.z);
                  poseStack.mulPose(palmBasisRotation(attachment));
                  poseStack.translate(-pivotOffset.x, -pivotOffset.y, -pivotOffset.z);
                  applyTargetRenderYaw(target, attachment.targetYaw);
               }
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderLivingPost(Post<?, ?> event) {
      if (!UniversalLivingEntityRenderOverride.isDispatcherMixinActive()) {
         LivingEntity target = event.getEntity();
         VampireBloodsuckingClientEffects.TargetRenderState saved = target == null ? null : TARGET_RENDER_STATES.remove(target.getId());
         if (saved != null) {
            saved.restore(target);
            event.getPoseStack().popPose();
         }
      }
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES && !ACTIVE.isEmpty()) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null) {
            Camera camera = minecraft.gameRenderer.getMainCamera();
            Vec3 cameraPosition = camera.getPosition();
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);

            try {
               Matrix4f pose = poseStack.last().pose();
               Matrix3f normal = poseStack.last().normal();
               Matrix3f inverseViewRotation = new Matrix3f(pose).invert();
               Vector3f cameraRightVector = inverseViewRotation.transform(new Vector3f(1.0F, 0.0F, 0.0F)).normalize();
               Vector3f cameraUpVector = inverseViewRotation.transform(new Vector3f(0.0F, 1.0F, 0.0F)).normalize();
               BufferSource buffers = minecraft.renderBuffers().bufferSource();
               float partialTick = event.getPartialTick();
               RenderType flowRenderType = RenderType.entityTranslucent(BLOOD_RIBBON_TEXTURE);
               RenderType inkRenderType = RenderType.debugQuads();
               VertexConsumer flowConsumer = buffers.getBuffer(flowRenderType);

               for (Entry<Integer, VampireBloodsuckingClientEffects.ActiveEffect> entry : ACTIVE.entrySet()) {
                  VampireBloodsuckingClientEffects.ActiveEffect effect = entry.getValue();
                  float age = (float)effect.age + partialTick;
                  if (isRenderableAbsorbEffect(effect, age)) {
                     Entity caster = minecraft.level.getEntity(entry.getKey());
                     Entity targetEntity = minecraft.level.getEntity(effect.targetId);
                     if (caster != null && targetEntity instanceof LivingEntity) {
                        LivingEntity target = (LivingEntity)targetEntity;
                        if (caster.isAlive() && target.isAlive()) {
                           VampireBloodsuckingClientEffects.VisualAttachment attachment = buildVisualAttachment(caster, target, partialTick);
                           if (attachment != null) {
                              VampireBloodsuckingReferenceVfx.renderBloodSuction(
                                 pose,
                                 normal,
                                 flowConsumer,
                                 caster,
                                 target,
                                 attachment.grip(),
                                 attachment.attachmentHeight(),
                                 attachment.frontDepth(),
                                 attachment.targetForward(),
                                 attachment.targetRight(),
                                 attachment.targetUp(),
                                 attachment.handForward(),
                                 attachment.handRight(),
                                 attachment.handUp(),
                                 age,
                                 partialTick,
                                 cameraRightVector,
                                 cameraUpVector
                              );
                           }
                        }
                     }
                  }
               }

               buffers.endBatch(flowRenderType);
               VertexConsumer inkConsumer = buffers.getBuffer(inkRenderType);

               for (Entry<Integer, VampireBloodsuckingClientEffects.ActiveEffect> entryx : ACTIVE.entrySet()) {
                  VampireBloodsuckingClientEffects.ActiveEffect effect = entryx.getValue();
                  float age = (float)effect.age + partialTick;
                  if (isRenderableAbsorbEffect(effect, age)) {
                     Entity caster = minecraft.level.getEntity(entryx.getKey());
                     Entity targetEntity = minecraft.level.getEntity(effect.targetId);
                     if (caster != null && targetEntity instanceof LivingEntity) {
                        LivingEntity target = (LivingEntity)targetEntity;
                        if (caster.isAlive() && target.isAlive()) {
                           VampireBloodsuckingClientEffects.VisualAttachment attachment = buildVisualAttachment(caster, target, partialTick);
                           if (attachment != null) {
                              VampireBloodsuckingReferenceVfx.renderInkSplash(
                                 pose,
                                 normal,
                                 inkConsumer,
                                 target,
                                 attachment.grip(),
                                 attachment.attachmentHeight(),
                                 attachment.frontDepth(),
                                 attachment.targetForward(),
                                 attachment.targetRight(),
                                 attachment.targetUp(),
                                 attachment.handForward(),
                                 attachment.handRight(),
                                 attachment.handUp(),
                                 age,
                                 cameraRightVector,
                                 cameraUpVector
                              );
                           }
                        }
                     }
                  }
               }

               buffers.endBatch(inkRenderType);
            } finally {
               poseStack.popPose();
            }
         }
      }
   }

   private static boolean isRenderableAbsorbEffect(VampireBloodsuckingClientEffects.ActiveEffect effect, float age) {
      return effect != null && effect.targetId >= 0 && age >= 50.0F && age <= (float)ABSORB_VISUAL_END_TICK;
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderGuiPost(net.minecraftforge.client.event.RenderGuiEvent.Post event) {
      Minecraft minecraft = Minecraft.getInstance();
      float partialTick = minecraft.getFrameTime();
      VampireBloodsuckingClientEffects.CinematicView view = getLocalCinematicView(partialTick);
      GuiGraphics graphics = event.getGuiGraphics();
      float barAmount = getLocalCinematicBarAmount(partialTick);
      int barHeight = getCinematicBarHeight(barAmount);
      if (view != null) {
         float focusAmount = damageFocusAmount(view.age());
         if (focusAmount > 0.001F) {
            int width = minecraft.getWindow().getGuiScaledWidth();
            int height = minecraft.getWindow().getGuiScaledHeight();
            boolean clipBehindBars = barHeight > 0 && height - barHeight > barHeight;
            if (clipBehindBars) {
               graphics.enableScissor(0, barHeight, width, height - barHeight);
            }

            try {
               renderDamageFocusLines(graphics, focusAmount, damageFocusPulseIndex(view.age()));
            } finally {
               if (clipBehindBars) {
                  graphics.disableScissor();
               }
            }
         }
      }

      if (barAmount > 0.001F) {
         renderCinematicBars(graphics, barAmount);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderOverlayPre(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre event) {
      VampireBloodsuckingClientEffects.CinematicView view = getLocalCinematicView(event.getPartialTick());
      if (view != null
         && !(view.age() < 40.0F)
         && !(view.age() >= (float)CAMERA_RESTORE_START_TICK)
         && event.getOverlay() != null
         && event.getOverlay().id() != null
         && "crosshair".equals(event.getOverlay().id().getPath())) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      }
   }

   private static void renderCinematicBars(GuiGraphics graphics, float amount) {
      Minecraft minecraft = Minecraft.getInstance();
      int width = minecraft.getWindow().getGuiScaledWidth();
      int height = minecraft.getWindow().getGuiScaledHeight();
      int barHeight = getCinematicBarHeight(amount);
      if (barHeight > 0) {
         PoseStack stack = graphics.pose();
         stack.pushPose();
         stack.translate(0.0F, 0.0F, 520.0F);
         graphics.fill(0, 0, width, barHeight, -16777216);
         graphics.fill(0, height - barHeight, width, height, -16777216);
         stack.popPose();
      }
   }

   private static int getCinematicBarHeight(float amount) {
      int height = Minecraft.getInstance().getWindow().getGuiScaledHeight();
      return Math.max(0, (int)((float)height * 0.14F * Mth.clamp(amount, 0.0F, 1.0F)));
   }

   private static void renderDamageFocusLines(GuiGraphics graphics, float amount, int pulseIndex) {
      Minecraft minecraft = Minecraft.getInstance();
      int width = minecraft.getWindow().getGuiScaledWidth();
      int height = minecraft.getWindow().getGuiScaledHeight();
      if (width > 0 && height > 0 && !(amount <= 0.001F)) {
         float centerX = (float)width * 0.5F;
         float centerY = (float)height * 0.52F;
         float minDimension = (float)Math.min(width, height);
         float clearRadius = minDimension * 0.285F;
         int alphaBase = Mth.clamp((int)(amount * 205.0F), 0, 205);
         PoseStack stack = graphics.pose();

         for (int ray = 0; ray < 68; ray++) {
            int seed = pulseIndex * 4099 + ray * 157 + 31;
            float randomA = pseudoRandom01(seed + 11);
            float randomB = pseudoRandom01(seed + 47);
            float randomC = pseudoRandom01(seed + 89);
            float angleRadians = (float)(6.283185307179586 * (double)((float)ray + (randomA - 0.5F) * 0.28F) / 68.0 + (double)pulseIndex * 0.071);
            float dirX = Mth.cos(angleRadians);
            float dirY = Mth.sin(angleRadians);
            float boundaryDistance = distanceToScreenBoundary(centerX, centerY, dirX, dirY, width, height);
            boolean heroRay = ray % 14 == 0;
            float innerDistance = clearRadius * (0.96F + randomB * 0.12F) + (heroRay ? -minDimension * 0.018F : randomC * minDimension * 0.025F);
            float outerDistance = boundaryDistance + 8.0F + randomA * 14.0F;
            float length = Math.max(1.0F, outerDistance - innerDistance);
            float startX = centerX + dirX * innerDistance;
            float startY = centerY + dirY * innerDistance;
            float angleDegrees = angleRadians * 57.295776F;
            int outerAlpha = Mth.clamp((int)((float)alphaBase * (heroRay ? 0.92F : 0.5F + randomC * 0.2F)), 0, 215);
            int midAlpha = Mth.clamp((int)((float)outerAlpha * 0.44F), 0, 120);
            int innerAlpha = Mth.clamp((int)((float)outerAlpha * 0.1F), 0, 24);
            int innerLength = Math.max(1, (int)(length * (0.34F + randomA * 0.08F)));
            int middleLength = Math.max(1, (int)(length * (0.27F + randomB * 0.07F)));
            int outerLength = Math.max(1, (int)length - innerLength - middleLength);
            int innerHeight = 1;
            int middleHeight = heroRay ? 2 : 1;
            int outerHeight = heroRay ? 3 : (randomC > 0.78F ? 2 : 1);
            stack.pushPose();
            stack.translate(startX, startY, 120.0F);
            stack.mulPose(Axis.ZP.rotationDegrees(angleDegrees));
            fillCenteredHorizontalSegment(graphics, 0, innerLength, innerHeight, innerAlpha);
            fillCenteredHorizontalSegment(graphics, innerLength, innerLength + middleLength, middleHeight, midAlpha);
            fillCenteredHorizontalSegment(graphics, innerLength + middleLength, innerLength + middleLength + outerLength, outerHeight, outerAlpha);
            stack.popPose();
         }
      }
   }

   private static void fillCenteredHorizontalSegment(GuiGraphics graphics, int startX, int endX, int pixelHeight, int alpha) {
      if (endX > startX && pixelHeight > 0 && alpha > 0) {
         int top = -(pixelHeight / 2);
         graphics.fill(startX, top, endX, top + pixelHeight, alpha << 24);
      }
   }

   private static float distanceToScreenBoundary(float centerX, float centerY, float dirX, float dirY, int width, int height) {
      float distanceX;
      if (Math.abs(dirX) < 1.0E-4F) {
         distanceX = 3.4028235E38F;
      } else {
         distanceX = dirX > 0.0F ? ((float)width - centerX) / dirX : -centerX / dirX;
      }

      float distanceY;
      if (Math.abs(dirY) < 1.0E-4F) {
         distanceY = 3.4028235E38F;
      } else {
         distanceY = dirY > 0.0F ? ((float)height - centerY) / dirY : -centerY / dirY;
      }

      return Math.max(0.0F, Math.min(distanceX, distanceY));
   }

   private static float damageFocusAmount(float age) {
      float strongest = 0.0F;

      for (int pulse = 0; pulse < BloodsuckingSkill.ABSORB_DAMAGE_PULSES; pulse++) {
         float pulseTick = (float)(BloodsuckingSkill.ABSORB_DAMAGE_START_TICK + pulse * BloodsuckingSkill.ABSORB_DAMAGE_INTERVAL_TICKS);
         float elapsed = age - pulseTick;
         if (!(elapsed < 0.0F) && !(elapsed > 9.5F)) {
            float appear = smoothStep((elapsed + 0.18F) / 0.65F);
            float disappear = 1.0F - smoothStep((elapsed - 0.85F) / Math.max(0.001F, 8.65F));
            strongest = Math.max(strongest, appear * disappear);
         }
      }

      return Mth.clamp(strongest, 0.0F, 1.0F);
   }

   private static int damageFocusPulseIndex(float age) {
      int activePulse = 0;
      float bestAmount = -1.0F;

      for (int pulse = 0; pulse < BloodsuckingSkill.ABSORB_DAMAGE_PULSES; pulse++) {
         float pulseTick = (float)(BloodsuckingSkill.ABSORB_DAMAGE_START_TICK + pulse * BloodsuckingSkill.ABSORB_DAMAGE_INTERVAL_TICKS);
         float elapsed = age - pulseTick;
         if (!(elapsed < 0.0F) && !(elapsed > 9.5F)) {
            float amount = 1.0F - elapsed / 9.5F;
            if (amount > bestAmount) {
               bestAmount = amount;
               activePulse = pulse;
            }
         }
      }

      return activePulse;
   }

   private static void clearLocalAnimationLock(int casterId) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.player.getId() == casterId) {
         VampireClientData.clearStateAnimationLock();
         VampirePlayerAnimationController.forceRefreshStateAnimation();
      }
   }

   private static void clearHandAnchor(int casterId) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null) {
         if (minecraft.level.getEntity(casterId) instanceof Player player) {
            VampireFreezerHandAnchor.clear(player);
         }
      }
   }

   private static VampireBloodsuckingClientEffects.VisualAttachment findVisualAttachment(LivingEntity target, float partialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      if (target != null && minecraft.level != null) {
         for (Entry<Integer, VampireBloodsuckingClientEffects.ActiveEffect> entry : ACTIVE.entrySet()) {
            VampireBloodsuckingClientEffects.ActiveEffect effect = entry.getValue();
            if (effect.targetId == target.getId() && effect.age < BloodsuckingSkill.THROW_COMMAND_TICK && effect.age <= effect.durationTicks) {
               Entity caster = minecraft.level.getEntity(entry.getKey());
               VampireBloodsuckingClientEffects.VisualAttachment attachment = buildVisualAttachment(caster, target, partialTick);
               if (attachment != null) {
                  return attachment;
               }
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static VampireBloodsuckingClientEffects.VisualAttachment buildVisualAttachment(Entity caster, LivingEntity target, float partialTick) {
      if (caster instanceof Player casterPlayer && target != null) {
         double attachmentHeight = Math.max(0.38, (double)target.getBbHeight() * 0.7);
         double frontDepth = Math.max(0.1, (double)target.getBbWidth() * 0.48);
         VampireFreezerHandAnchor.HandTransform hand = VampireFreezerHandAnchor.getFreshRightHandTransform(casterPlayer);
         if (hand != null && hand.position() != null && hand.forward() != null && hand.right() != null && hand.up() != null) {
            Vec3 handForward = safeDirection(hand.forward());
            Vec3 handRight = safeDirection(hand.right());
            Vec3 handUp = safeDirection(hand.up());
            VampireBloodsuckingClientEffects.TargetBasis targetBasis = applyTargetRotationOffsets(
               safeDirection(hand.targetForward()), safeDirection(hand.targetRight()), safeDirection(hand.targetUp())
            );
            Vec3 targetForward = targetBasis.forward();
            Vec3 targetRight = targetBasis.right();
            Vec3 targetUp = targetBasis.up();
            Vec3 grip = hand.position().add(handForward.scale(0.0)).add(handRight.scale(0.0)).add(handUp.scale(0.0));
            float targetYaw = yawFromDirection(targetForward);
            Vec3 baseForward = horizontalDirection(targetYaw);
            Vec3 visualFeet = grip.subtract(baseForward.scale(frontDepth)).add(0.0, -attachmentHeight, 0.0);
            return new VampireBloodsuckingClientEffects.VisualAttachment(
               grip, visualFeet, attachmentHeight, frontDepth, targetForward, targetRight, targetUp, handForward, handRight, handUp, targetYaw
            );
         }

         return buildFallbackVisualAttachment(casterPlayer, target, attachmentHeight, frontDepth, partialTick);
      }

      return null;
   }

   private static VampireBloodsuckingClientEffects.VisualAttachment buildFallbackVisualAttachment(
      Player caster, LivingEntity target, double attachmentHeight, double frontDepth, float partialTick
   ) {
      Vec3 targetFeet = interpolatedPosition(target, partialTick);
      Vec3 toCaster = interpolatedPosition(caster, partialTick).subtract(targetFeet).multiply(1.0, 0.0, 1.0);
      Vec3 baseTargetForward = toCaster.lengthSqr() < 1.0E-8 ? horizontalDirection(Mth.wrapDegrees(caster.yBodyRot + 180.0F)) : toCaster.normalize();
      Vec3 baseTargetUp = new Vec3(0.0, 1.0, 0.0);
      Vec3 baseTargetRight = safeDirection(baseTargetUp.cross(baseTargetForward));
      VampireBloodsuckingClientEffects.TargetBasis targetBasis = applyTargetRotationOffsets(baseTargetForward, baseTargetRight, baseTargetUp);
      Vec3 targetForward = targetBasis.forward();
      Vec3 targetRight = targetBasis.right();
      Vec3 targetUp = targetBasis.up();
      Vec3 grip = targetFeet.add(baseTargetForward.scale(frontDepth)).add(baseTargetUp.scale(attachmentHeight));
      float targetYaw = yawFromDirection(targetForward);
      return new VampireBloodsuckingClientEffects.VisualAttachment(
         grip, targetFeet, attachmentHeight, frontDepth, targetForward, targetRight, targetUp, targetUp, targetRight, targetForward, targetYaw
      );
   }

   private static VampireBloodsuckingClientEffects.TargetBasis applyTargetRotationOffsets(Vec3 baseForward, Vec3 baseRight, Vec3 baseUp) {
      Quaternionf localRotation = new Quaternionf().rotationXYZ(0.0F, 0.0F, -1.5707964F);
      Vector3f localRight = new Vector3f(1.0F, 0.0F, 0.0F);
      Vector3f localUp = new Vector3f(0.0F, 1.0F, 0.0F);
      Vector3f localForward = new Vector3f(0.0F, 0.0F, 1.0F);
      localRotation.transform(localRight);
      localRotation.transform(localUp);
      localRotation.transform(localForward);
      Vec3 rotatedRight = localAxisToWorld(baseForward, baseRight, baseUp, localRight);
      Vec3 rotatedUp = localAxisToWorld(baseForward, baseRight, baseUp, localUp);
      Vec3 rotatedForward = localAxisToWorld(baseForward, baseRight, baseUp, localForward);
      Vec3 forward = safeDirection(rotatedForward);
      Vec3 rightProjected = rotatedRight.subtract(forward.scale(rotatedRight.dot(forward)));
      Vec3 right = rightProjected.lengthSqr() > 1.0E-8 ? rightProjected.normalize() : safeDirection(rotatedUp.cross(forward));
      Vec3 up = safeDirection(forward.cross(right));
      right = safeDirection(up.cross(forward));
      return new VampireBloodsuckingClientEffects.TargetBasis(forward, right, up);
   }

   private static Vec3 localAxisToWorld(Vec3 baseForward, Vec3 baseRight, Vec3 baseUp, Vector3f localAxis) {
      return baseRight.scale((double)localAxis.x).add(baseUp.scale((double)localAxis.y)).add(baseForward.scale((double)localAxis.z));
   }

   private static void applyTargetRenderYaw(LivingEntity target, float yaw) {
      target.setYRot(yaw);
      target.yRotO = yaw;
      target.setXRot(0.0F);
      target.xRotO = 0.0F;
      target.setYBodyRot(yaw);
      target.yBodyRotO = yaw;
      target.setYHeadRot(yaw);
      target.yHeadRotO = yaw;
   }

   private static void renderBloodInkFlow(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Entity caster,
      LivingEntity target,
      VampireBloodsuckingClientEffects.VisualAttachment attachment,
      float age,
      float partialTick,
      Vector3f cameraRight,
      Vector3f cameraUp
   ) {
      float appear = smoothStep((age - 50.0F) / 3.0F);
      float disappear = smoothStep(((float)ABSORB_VISUAL_END_TICK - age) / 6.0F);
      float strength = Mth.clamp(appear * disappear, 0.0F, 1.0F);
      if (!(strength <= 0.001F)) {
         Vec3 viewRight = safeDirection(new Vec3((double)cameraRight.x, (double)cameraRight.y, (double)cameraRight.z));
         Vec3 viewUp = safeDirection(new Vec3((double)cameraUp.x, (double)cameraUp.y, (double)cameraUp.z));
         Vec3 viewNormal = safeDirection(viewRight.cross(viewUp));
         float damagePulse = damageBurstAmount(age);

         for (int strand = 0; strand < 6; strand++) {
            boolean heroCurve = strand == 0;
            boolean outerCurve = strand >= 4;
            VampireBloodsuckingClientEffects.FlowPath path = buildFlowPath(caster, target, attachment, age, strand, partialTick, damagePulse, viewRight, viewUp);
            float phase = age * 0.105F + (float)strand * 1.31F;
            float baseWidth = heroCurve ? 0.088F : (outerCurve ? 0.046F + (float)(strand % 2) * 0.004F : 0.036F + (float)(strand % 3) * 0.004F);
            float widthScale = 1.0F + damagePulse * (heroCurve ? 0.34F : 0.24F);
            float alpha = strength * (heroCurve ? 0.98F : (outerCurve ? 0.82F : 0.76F));
            renderFlowRibbon(pose, normal, consumer, path, viewNormal, viewUp, baseWidth * 1.56F * widthScale, alpha * 0.66F, 0.16F, 0.0F, 0.0F, phase);
            renderFlowRibbon(pose, normal, consumer, path, viewNormal, viewUp, baseWidth * widthScale, alpha, 0.82F, 0.0F, 0.0F, phase + 0.53F);
            renderFlowRibbon(
               pose, normal, consumer, path, viewNormal, viewUp, baseWidth * 0.27F * widthScale, alpha * 0.78F, 1.0F, 0.015F, 0.005F, phase + 1.04F
            );
            int packetCount = heroCurve ? 9 : 6;

            for (int packet = 0; packet < packetCount; packet++) {
               float rawProgress = positiveModulo((age - 50.0F) * 0.084F + (float)strand * 0.082F - (float)packet / (float)packetCount, 1.0F);
               float progress = suctionProgress(rawProgress);
               float intakeRush = smoothStep((progress - 0.42F) / 0.58F);
               float packetAlpha = strength
                  * smoothStep(rawProgress / 0.03F)
                  * smoothStep((1.0F - rawProgress) / 0.045F)
                  * (heroCurve ? 0.98F : 0.76F)
                  * (1.0F + damagePulse * 0.24F)
                  * (0.84F + intakeRush * 0.34F);
               if (!(packetAlpha <= 0.002F)) {
                  float packetLength = heroCurve ? 0.205F + damagePulse * 0.055F : 0.136F + (float)(strand % 3) * 0.018F + damagePulse * 0.035F;
                  float packetWidth = heroCurve ? 0.032F + damagePulse * 0.009F : 0.017F + (float)(strand % 3) * 0.0028F + damagePulse * 0.005F;
                  packetLength *= 1.0F + intakeRush * (heroCurve ? 1.75F : 1.3F);
                  packetWidth *= 1.0F - intakeRush * 0.52F;
                  renderFlowSprite(pose, normal, consumer, path, progress, viewNormal, viewUp, packetLength, packetWidth, packetAlpha, 1.0F, 0.0F, 0.0F);
               }
            }

            if (heroCurve || strand == 5) {
               renderFlowFlashLines(pose, normal, consumer, path, viewNormal, viewUp, age, strand, strength, damagePulse);
            }
         }
      }
   }

   private static VampireBloodsuckingClientEffects.FlowPath buildFlowPath(
      Entity caster,
      LivingEntity target,
      VampireBloodsuckingClientEffects.VisualAttachment attachment,
      float age,
      int strand,
      float partialTick,
      float damagePulse,
      Vec3 viewRight,
      Vec3 viewUp
   ) {
      double targetHeight = Math.max(0.55, (double)target.getBbHeight());
      double targetWidth = Math.max(0.35, (double)target.getBbWidth());
      int index = strand % BLOOD_SOURCE_HEIGHT_FRACTIONS.length;
      double sideFraction = BLOOD_SOURCE_SIDE_FRACTIONS[index] * 0.72;
      double heightFraction = BLOOD_SOURCE_HEIGHT_FRACTIONS[index];
      double depthFraction = BLOOD_SOURCE_DEPTH_FRACTIONS[index];
      Vec3 surfaceNormal = attachment.bodySurfaceNormal(targetWidth, targetHeight, sideFraction, heightFraction, depthFraction);
      Vec3 source = attachment.bodyPoint(targetWidth, targetHeight, sideFraction, heightFraction, depthFraction)
         .add(surfaceNormal.scale(0.03 + (double)(strand % 3) * 0.008));
      Vec3 palm = attachment.grip();
      Vec3 suctionAxis = safeDirection(palm.subtract(source));
      double distance = Math.max(0.001, palm.distanceTo(source));
      Vec3 intake = palm.add(suctionAxis.scale(0.075 + (double)damagePulse * 0.018));
      Vec3 orbitUp = viewUp.subtract(suctionAxis.scale(viewUp.dot(suctionAxis)));
      if (orbitUp.lengthSqr() < 1.0E-6) {
         orbitUp = viewRight.subtract(suctionAxis.scale(viewRight.dot(suctionAxis)));
      }

      if (orbitUp.lengthSqr() < 1.0E-6) {
         orbitUp = attachment.rightAxis().subtract(suctionAxis.scale(attachment.rightAxis().dot(suctionAxis)));
      }

      orbitUp = safeDirection(orbitUp);
      Vec3 orbitRight = safeDirection(orbitUp.cross(suctionAxis));
      orbitUp = safeDirection(suctionAxis.cross(orbitRight));
      boolean heroCurve = strand == 0;
      boolean backPulled = strand >= 4;
      int orbitSlots = Math.max(1, 5);
      int orbitIndex = Math.max(0, strand - 1);
      float baseOrbitAngle = heroCurve ? -1.18F : (float)(6.283185307179586 * (double)orbitIndex / (double)orbitSlots + 0.34);
      float orbitAngle = baseOrbitAngle + age * 0.006F + Mth.sin(age * 0.055F + (float)strand * 1.09F) * 0.035F;
      float twistAngle = orbitAngle + (heroCurve ? 0.88F : ((strand & 1) == 0 ? 1.08F : -1.08F));
      Vec3 radialStart = orbitRight.scale((double)Mth.cos(orbitAngle)).add(orbitUp.scale((double)Mth.sin(orbitAngle)));
      Vec3 radialIntake = orbitRight.scale((double)Mth.cos(twistAngle)).add(orbitUp.scale((double)Mth.sin(twistAngle)));
      double distanceRadius = Math.min(0.2, distance * 0.09);
      double orbitRadius = heroCurve
         ? 0.42 + distanceRadius
         : (backPulled ? 0.43 + distanceRadius + (double)(strand % 2) * 0.055 : 0.25 + distanceRadius * 0.62 + (double)(strand % 3) * 0.035);
      orbitRadius += (double)damagePulse * (heroCurve ? 0.07 : 0.045);
      double sourceRadiusScale = heroCurve ? 0.92 : (backPulled ? 1.04 : 0.76);
      double intakeRadiusScale = heroCurve ? 0.62 : (backPulled ? 0.78 : 0.52);
      double sourceAdvance = Math.min(distance * 0.3, 0.58);
      double intakeRetreat = Math.min(distance * 0.26, 0.5);
      Vec3 sourceControl = source.add(suctionAxis.scale(sourceAdvance)).add(radialStart.scale(orbitRadius * sourceRadiusScale));
      Vec3 intakeControl = palm.subtract(suctionAxis.scale(intakeRetreat)).add(radialIntake.scale(orbitRadius * intakeRadiusScale));
      if (heroCurve) {
         sourceControl = sourceControl.add(orbitUp.scale(-0.1));
         intakeControl = intakeControl.add(orbitUp.scale(-0.055));
      } else if (backPulled) {
         sourceControl = sourceControl.add(radialStart.scale(0.1));
         intakeControl = intakeControl.add(radialIntake.scale(0.085));
      }

      return new VampireBloodsuckingClientEffects.FlowPath(source, sourceControl, intakeControl, intake);
   }

   private static void renderFlowRibbon(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      VampireBloodsuckingClientEffects.FlowPath path,
      Vec3 viewNormal,
      Vec3 viewUp,
      float baseHalfWidth,
      float alpha,
      float red,
      float green,
      float blue,
      float phase
   ) {
      if (!(alpha <= 0.001F) && !(baseHalfWidth <= 0.0F)) {
         for (int segment = 0; segment < 40; segment++) {
            float t0 = (float)segment / 40.0F;
            float t1 = (float)(segment + 1) / 40.0F;
            Vec3 center0 = path.point(t0);
            Vec3 center1 = path.point(t1);
            Vec3 side0 = ribbonSide(path.tangent(t0), viewNormal, viewUp);
            Vec3 side1 = ribbonSide(path.tangent(t1), viewNormal, viewUp);
            float width0 = baseHalfWidth * ribbonWidthEnvelope(t0, phase);
            float width1 = baseHalfWidth * ribbonWidthEnvelope(t1, phase);
            Vec3 offset0 = side0.scale((double)width0);
            Vec3 offset1 = side1.scale((double)width1);
            texturedEffectVertex(pose, normal, consumer, center0.subtract(offset0), viewNormal, red, green, blue, alpha, t0, 1.0F);
            texturedEffectVertex(pose, normal, consumer, center1.subtract(offset1), viewNormal, red, green, blue, alpha, t1, 1.0F);
            texturedEffectVertex(pose, normal, consumer, center1.add(offset1), viewNormal, red, green, blue, alpha, t1, 0.0F);
            texturedEffectVertex(pose, normal, consumer, center0.add(offset0), viewNormal, red, green, blue, alpha, t0, 0.0F);
         }
      }
   }

   private static Vec3 ribbonSide(Vec3 tangent, Vec3 viewNormal, Vec3 viewUp) {
      Vec3 side = tangent.cross(viewNormal);
      if (side.lengthSqr() < 1.0E-6) {
         side = tangent.cross(viewUp);
      }

      return safeDirection(side);
   }

   private static float ribbonWidthEnvelope(float progress, float phase) {
      float t = Mth.clamp(progress, 0.0F, 1.0F);
      float body = 0.4F + 0.6F * (float)Math.pow(Math.sin(3.141592653589793 * (double)t), 0.62);
      float suctionTaper = 1.12F - t * 0.72F;
      float irregular = 0.92F + 0.08F * Mth.sin(phase + t * 15.0F);
      return Math.max(0.09F, body * suctionTaper * irregular);
   }

   private static float suctionProgress(float rawProgress) {
      float t = Mth.clamp(rawProgress, 0.0F, 1.0F);
      return (float)Math.pow((double)t, 2.15);
   }

   private static void renderFlowSprite(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      VampireBloodsuckingClientEffects.FlowPath path,
      float progress,
      Vec3 viewNormal,
      Vec3 viewUp,
      float halfLength,
      float halfWidth,
      float alpha,
      float red,
      float green,
      float blue
   ) {
      if (!(alpha <= 0.001F) && !(halfLength <= 0.0F) && !(halfWidth <= 0.0F)) {
         float t = Mth.clamp(progress, 0.0F, 1.0F);
         Vec3 center = path.point(t);
         Vec3 along = path.tangent(t);
         Vec3 side = ribbonSide(along, viewNormal, viewUp);
         Vec3 head = center.add(along.scale((double)halfLength));
         Vec3 tail = center.subtract(along.scale((double)halfLength));
         Vec3 width = side.scale((double)halfWidth);
         texturedEffectVertex(pose, normal, consumer, head.subtract(width), viewNormal, red, green, blue, alpha, 1.0F, 1.0F);
         texturedEffectVertex(pose, normal, consumer, tail.subtract(width), viewNormal, red, green, blue, alpha, 0.0F, 1.0F);
         texturedEffectVertex(pose, normal, consumer, tail.add(width), viewNormal, red, green, blue, alpha, 0.0F, 0.0F);
         texturedEffectVertex(pose, normal, consumer, head.add(width), viewNormal, red, green, blue, alpha, 1.0F, 0.0F);
      }
   }

   private static void renderHandInkEffects(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      VampireBloodsuckingClientEffects.VisualAttachment attachment,
      float age,
      Vector3f cameraRight,
      Vector3f cameraUp
   ) {
      float appear = smoothStep((age - 50.0F) / 3.0F);
      float disappear = smoothStep(((float)ABSORB_VISUAL_END_TICK - age) / 6.0F);
      float strength = Mth.clamp(appear * disappear, 0.0F, 1.0F);
      if (!(strength <= 0.001F)) {
         Vec3 viewRight = safeDirection(new Vec3((double)cameraRight.x, (double)cameraRight.y, (double)cameraRight.z));
         Vec3 viewUp = safeDirection(new Vec3((double)cameraUp.x, (double)cameraUp.y, (double)cameraUp.z));
         Vec3 faceNormal = safeDirection(viewRight.cross(viewUp));
         Vec3 worldDown = new Vec3(0.0, -1.0, 0.0);
         Vec3 worldUp = new Vec3(0.0, 1.0, 0.0);
         Vec3 worldX = new Vec3(1.0, 0.0, 0.0);
         Vec3 worldZ = new Vec3(0.0, 0.0, 1.0);
         Vec3 hand = attachment.grip().add(worldDown.scale(0.015));
         float damageBurst = damageBurstAmount(age);
         float flowAge = age - 50.0F;

         for (int stream = 0; stream < 7; stream++) {
            float angle = (float)((double)stream * 0.8975979010256552 + 0.31);
            Vec3 radial = worldX.scale((double)Mth.cos(angle)).add(worldZ.scale((double)Mth.sin(angle)));
            float phase = (float)stream * 0.89F;
            float sway = Mth.sin(flowAge * 0.145F + phase);
            float travellingSway = Mth.sin(flowAge * 0.225F + phase * 1.31F);
            float fallDistance = 0.76F + (float)(stream % 3) * 0.105F + damageBurst * 0.24F;
            float startRadius = 0.012F + (float)(stream % 3) * 0.01F;
            Vec3 startPos = hand.add(radial.scale((double)startRadius)).add(worldDown.scale((double)(stream % 2) * 0.007));
            Vec3 endPos = startPos.add(worldDown.scale((double)fallDistance)).add(radial.scale((double)sway * (0.06 + (double)stream * 0.003)));
            Vec3 controlPos = startPos.add(worldDown.scale((double)fallDistance * 0.36)).add(radial.scale((double)travellingSway * 0.09));
            float halfWidth = 0.058F + (float)(stream % 3) * 0.008F + damageBurst * 0.018F;
            float streamAlpha = strength * (0.78F + (float)(stream % 3) * 0.065F);
            renderFlowingInkPourStrip(
               pose,
               normal,
               consumer,
               startPos,
               controlPos,
               endPos,
               faceNormal,
               viewUp,
               halfWidth * 1.38F,
               streamAlpha * 0.58F,
               0.045F,
               0.0F,
               0.0F,
               flowAge,
               phase
            );
            renderFlowingInkPourStrip(
               pose, normal, consumer, startPos, controlPos, endPos, faceNormal, viewUp, halfWidth, streamAlpha, 0.35F, 0.0F, 0.0F, flowAge, phase + 1.17F
            );

            for (int packet = 0; packet < 3; packet++) {
               float raw = positiveModulo(flowAge * (0.112F + (float)stream * 0.0018F) + (float)stream * 0.097F - (float)packet / 3.0F, 1.0F);
               float gravityProgress = (float)Math.pow((double)raw, 1.72);
               Vec3 packetCenter = quadratic(startPos, controlPos, endPos, gravityProgress)
                  .add(radial.scale((double)Mth.sin(flowAge * 0.36F - raw * 9.0F + phase) * 0.01));
               float packetFade = smoothStep(raw / 0.055F) * smoothStep((1.0F - raw) / 0.105F);
               float packetAlpha = streamAlpha * packetFade * 0.98F;
               renderInkBillboard(
                  pose,
                  normal,
                  consumer,
                  packetCenter,
                  faceNormal,
                  viewRight,
                  viewUp,
                  0.038F + (float)(stream % 3) * 0.006F,
                  0.072F + raw * 0.095F,
                  packetAlpha,
                  0.42F,
                  0.0F,
                  0.0F
               );
            }

            renderInkBillboard(
               pose,
               normal,
               consumer,
               endPos.add(worldDown.scale(0.032)),
               faceNormal,
               viewRight,
               viewUp,
               0.058F + (float)(stream % 3) * 0.009F,
               0.075F + (float)(stream % 3) * 0.012F,
               streamAlpha * 0.88F,
               0.31F,
               0.0F,
               0.0F
            );
         }

         float poolPulse = 0.5F + 0.5F * Mth.sin(flowAge * 0.43F);
         Vec3 poolCenter = hand.add(worldDown.scale(0.024 + (double)poolPulse * 0.012));
         renderInkBillboard(
            pose,
            normal,
            consumer,
            poolCenter,
            faceNormal,
            viewRight,
            viewUp,
            0.198F + damageBurst * 0.07F + poolPulse * 0.012F,
            0.162F + damageBurst * 0.06F + poolPulse * 0.018F,
            strength * 0.86F,
            0.04F,
            0.0F,
            0.0F
         );
         renderInkBillboard(
            pose,
            normal,
            consumer,
            poolCenter.add(worldUp.scale(0.01)),
            faceNormal,
            viewRight,
            viewUp,
            0.145F + damageBurst * 0.052F,
            0.118F + damageBurst * 0.047F,
            strength * 0.98F,
            0.38F,
            0.0F,
            0.0F
         );

         for (int index = 0; index < 12; index++) {
            float dripProgress = positiveModulo(flowAge * (0.066F + (float)index * 0.002F) + (float)index * 0.109F, 1.0F);
            float gravityProgress = dripProgress * dripProgress;
            float angle = (float)((double)index * 2.39996323);
            Vec3 radial = worldX.scale((double)Mth.cos(angle)).add(worldZ.scale((double)Mth.sin(angle)));
            double fall = 0.08 + (double)dripProgress * 0.18 + (double)gravityProgress * (0.72 + (double)index * 0.022);
            Vec3 center = hand.add(radial.scale(0.022 + (double)(index % 3) * 0.014 + (double)dripProgress * 0.022)).add(worldDown.scale(fall));
            float fade = smoothStep(dripProgress / 0.06F) * smoothStep((1.0F - dripProgress) / 0.12F);
            float alpha = strength * fade * (0.56F + (float)(index % 3) * 0.08F);
            renderInkBillboard(
               pose,
               normal,
               consumer,
               center,
               faceNormal,
               viewRight,
               viewUp,
               0.034F + (float)(index % 3) * 0.007F,
               0.06F + dripProgress * 0.092F + (float)(index % 2) * 0.012F,
               alpha,
               0.3F,
               0.0F,
               0.0F
            );
         }

         renderBallisticInkBursts(pose, normal, consumer, hand, worldDown, worldUp, worldX, worldZ, faceNormal, viewRight, viewUp, age, strength);
      }
   }

   private static void renderBallisticInkBursts(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 hand,
      Vec3 worldDown,
      Vec3 worldUp,
      Vec3 worldX,
      Vec3 worldZ,
      Vec3 faceNormal,
      Vec3 viewRight,
      Vec3 viewUp,
      float age,
      float strength
   ) {
      for (int pulse = 0; pulse < BloodsuckingSkill.ABSORB_DAMAGE_PULSES; pulse++) {
         float pulseTick = (float)(BloodsuckingSkill.ABSORB_DAMAGE_START_TICK + pulse * BloodsuckingSkill.ABSORB_DAMAGE_INTERVAL_TICKS);
         float elapsedTicks = age - pulseTick;
         if (!(elapsedTicks < 0.0F) && !(elapsedTicks > 13.0F)) {
            float timeSeconds = elapsedTicks / 20.0F;
            float fadeIn = smoothStep((elapsedTicks + 0.35F) / 0.55F);
            float fadeOut = smoothStep((13.0F - elapsedTicks) / 4.0F);
            float burstAlpha = strength * fadeIn * fadeOut;
            if (!(burstAlpha <= 0.002F)) {
               float impact = smoothStep((3.2F - elapsedTicks) / 3.2F);
               if (impact > 0.001F) {
                  Vec3 impactCenter = hand.add(worldDown.scale(0.025 + (double)elapsedTicks * 0.006));
                  renderInkBillboard(
                     pose,
                     normal,
                     consumer,
                     impactCenter,
                     faceNormal,
                     viewRight,
                     viewUp,
                     0.225F + impact * 0.105F,
                     0.185F + impact * 0.085F,
                     strength * impact * 0.9F,
                     0.055F,
                     0.0F,
                     0.0F
                  );
                  renderInkBillboard(
                     pose,
                     normal,
                     consumer,
                     impactCenter.add(worldUp.scale(0.008)),
                     faceNormal,
                     viewRight,
                     viewUp,
                     0.158F + impact * 0.075F,
                     0.128F + impact * 0.06F,
                     strength * impact,
                     0.43F,
                     0.0F,
                     0.0F
                  );
               }

               int pulseSeed = pulse * 1009;

               for (int blob = 0; blob < 14; blob++) {
                  int seedBase = pulseSeed + blob * 97;
                  float randomA = pseudoRandom01(seedBase + 11);
                  float randomB = pseudoRandom01(seedBase + 23);
                  float randomC = pseudoRandom01(seedBase + 47);
                  float angle = (float)((double)blob * 0.4487989505128276 + (double)randomA * 0.62);
                  Vec3 radial = worldX.scale((double)Mth.cos(angle)).add(worldZ.scale((double)Mth.sin(angle)));
                  double horizontalSpeed = 0.78 + (double)randomB * 0.95;
                  double verticalSpeed = 0.42 + (double)randomC * 1.36;
                  Vec3 initialVelocity = radial.scale(horizontalSpeed).add(worldUp.scale(verticalSpeed));
                  Vec3 center = hand.add(initialVelocity.scale((double)timeSeconds))
                     .add(worldDown.scale(3.1 * (double)timeSeconds * (double)timeSeconds));
                  Vec3 currentVelocity = initialVelocity.add(worldDown.scale(6.2 * (double)timeSeconds));
                  float size = 0.052F + randomA * 0.055F;
                  float blobAlpha = burstAlpha * (0.72F + randomB * 0.24F);
                  renderInkBillboard(
                     pose,
                     normal,
                     consumer,
                     center,
                     faceNormal,
                     viewRight,
                     viewUp,
                     size * 1.3F,
                     size * (1.05F + elapsedTicks * 0.018F),
                     blobAlpha * 0.82F,
                     0.05F,
                     0.0F,
                     0.0F
                  );
                  renderInkBillboard(
                     pose,
                     normal,
                     consumer,
                     center,
                     faceNormal,
                     viewRight,
                     viewUp,
                     size * 0.86F,
                     size * (0.82F + elapsedTicks * 0.015F),
                     blobAlpha,
                     0.4F,
                     0.0F,
                     0.0F
                  );
                  Vec3 velocityDirection = safeDirection(currentVelocity);
                  float trailLength = 0.055F + randomC * 0.08F + elapsedTicks * 0.004F;
                  Vec3 trailStart = center.subtract(velocityDirection.scale((double)trailLength));
                  Vec3 trailControl = trailStart.lerp(center, 0.52).add(worldUp.scale(0.01));
                  renderInkPourStrip(
                     pose,
                     normal,
                     consumer,
                     trailStart,
                     trailControl,
                     center,
                     faceNormal,
                     viewUp,
                     0.01F + randomA * 0.008F,
                     blobAlpha * 0.74F,
                     0.34F,
                     0.0F,
                     0.0F
                  );
               }

               for (int streak = 0; streak < 10; streak++) {
                  int seedBase = pulseSeed + 5003 + streak * 83;
                  float randomA = pseudoRandom01(seedBase + 7);
                  float randomB = pseudoRandom01(seedBase + 31);
                  float randomC = pseudoRandom01(seedBase + 59);
                  float angle = (float)((double)streak * 0.6283185307179586 + (double)randomA * 0.48);
                  Vec3 radial = worldX.scale((double)Mth.cos(angle)).add(worldZ.scale((double)Mth.sin(angle)));
                  double horizontalSpeed = 1.25 + (double)randomB * 1.15;
                  double verticalSpeed = 0.55 + (double)randomC * 1.55;
                  Vec3 initialVelocity = radial.scale(horizontalSpeed).add(worldUp.scale(verticalSpeed));
                  Vec3 endPos = hand.add(initialVelocity.scale((double)timeSeconds))
                     .add(worldDown.scale(3.1 * (double)timeSeconds * (double)timeSeconds));
                  Vec3 currentVelocity = initialVelocity.add(worldDown.scale(6.2 * (double)timeSeconds));
                  Vec3 trailDirection = safeDirection(currentVelocity);
                  float trailLength = 0.18F + randomA * 0.18F + elapsedTicks * 0.008F;
                  Vec3 startPos = endPos.subtract(trailDirection.scale((double)trailLength));
                  Vec3 controlPos = startPos.lerp(endPos, 0.5).add(worldUp.scale(0.018));
                  renderInkPourStrip(
                     pose,
                     normal,
                     consumer,
                     startPos,
                     controlPos,
                     endPos,
                     faceNormal,
                     viewUp,
                     0.016F + (float)(streak % 3) * 0.004F,
                     burstAlpha * (0.64F + randomB * 0.24F),
                     0.36F,
                     0.0F,
                     0.0F
                  );
               }
            }
         }
      }
   }

   private static void renderFlowFlashLines(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      VampireBloodsuckingClientEffects.FlowPath path,
      Vec3 viewNormal,
      Vec3 viewUp,
      float age,
      int strand,
      float strength,
      float damagePulse
   ) {
      int flashCount = strand == 0 ? 2 : 1;

      for (int flash = 0; flash < flashCount; flash++) {
         float cycleLength = 4.2F + (float)flash * 0.65F + (float)(strand % 3) * 0.25F;
         float shiftedAge = age + (float)strand * 1.73F + (float)flash * 0.91F;
         int cycle = (int)Math.floor((double)(shiftedAge / cycleLength));
         float local = positiveModulo(shiftedAge, cycleLength) / cycleLength;
         float fadeIn = smoothStep(local / 0.12F);
         float fadeOut = smoothStep((0.58F - local) / 0.2F);
         float alpha = fadeIn * fadeOut * strength * (strand == 0 ? 0.98F : 0.76F) * (1.0F + damagePulse * 0.18F);
         if (!(alpha <= 0.003F)) {
            int seedBase = cycle * 997 + strand * 131 + flash * 37;
            float progress = 0.1F + pseudoRandom01(seedBase + 7) * 0.8F;
            Vec3 center = path.point(progress);
            Vec3 tangent = path.tangent(progress);
            Vec3 side = ribbonSide(tangent, viewNormal, viewUp);
            double sideSign = pseudoRandom01(seedBase + 17) < 0.5F ? -1.0 : 1.0;
            Vec3 direction = safeDirection(tangent.scale(0.96).add(side.scale(sideSign * (0.16 + (double)pseudoRandom01(seedBase + 23) * 0.2))));
            float halfLength = (strand == 0 ? 0.225F : 0.155F) + pseudoRandom01(seedBase + 29) * (strand == 0 ? 0.12F : 0.095F);
            float halfWidth = (strand == 0 ? 0.0045F : 0.0032F) + pseudoRandom01(seedBase + 31) * 0.0018F;
            renderStraightFlash(pose, normal, consumer, center, direction, side, viewNormal, halfLength, halfWidth, alpha, 1.0F, 0.0F, 0.0F);
         }
      }
   }

   private static void renderStraightFlash(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 direction,
      Vec3 side,
      Vec3 faceNormal,
      float halfLength,
      float halfWidth,
      float alpha,
      float red,
      float green,
      float blue
   ) {
      Vec3 along = safeDirection(direction).scale((double)halfLength);
      Vec3 width = safeDirection(side).scale((double)halfWidth);
      Vec3 head = center.add(along);
      Vec3 tail = center.subtract(along);
      texturedEffectVertex(pose, normal, consumer, head.subtract(width), faceNormal, red, green, blue, alpha, 1.0F, 1.0F);
      texturedEffectVertex(pose, normal, consumer, tail.subtract(width), faceNormal, red, green, blue, alpha, 0.0F, 1.0F);
      texturedEffectVertex(pose, normal, consumer, tail.add(width), faceNormal, red, green, blue, alpha, 0.0F, 0.0F);
      texturedEffectVertex(pose, normal, consumer, head.add(width), faceNormal, red, green, blue, alpha, 1.0F, 0.0F);
   }

   private static void renderFlowingInkPourStrip(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 start,
      Vec3 control,
      Vec3 end,
      Vec3 faceNormal,
      Vec3 viewUp,
      float baseHalfWidth,
      float alpha,
      float red,
      float green,
      float blue,
      float age,
      float phase
   ) {
      if (!(alpha <= 0.001F) && !(baseHalfWidth <= 0.0F)) {
         int segments = 18;
         float flowPositionA = positiveModulo(age * 0.105F + phase * 0.071F, 1.0F);
         float flowPositionB = positiveModulo(flowPositionA + 0.47F, 1.0F);

         for (int segment = 0; segment < segments; segment++) {
            float t0 = (float)segment / (float)segments;
            float t1 = (float)(segment + 1) / (float)segments;
            Vec3 baseCenter0 = quadratic(start, control, end, t0);
            Vec3 baseCenter1 = quadratic(start, control, end, t1);
            Vec3 tangent0 = safeDirection(baseCenter1.subtract(baseCenter0));
            Vec3 side0 = ribbonSide(tangent0, faceNormal, viewUp);
            float travelWave0 = Mth.sin(age * 0.46F - t0 * 17.0F + phase);
            float travelWave1 = Mth.sin(age * 0.46F - t1 * 17.0F + phase);
            Vec3 center0 = baseCenter0.add(side0.scale((double)travelWave0 * (0.004 + (double)t0 * 0.006)));
            Vec3 center1 = baseCenter1.add(side0.scale((double)travelWave1 * (0.004 + (double)t1 * 0.006)));
            float pulseA0 = cyclicFlowPulse(t0, flowPositionA, 0.105F);
            float pulseA1 = cyclicFlowPulse(t1, flowPositionA, 0.105F);
            float pulseB0 = cyclicFlowPulse(t0, flowPositionB, 0.135F);
            float pulseB1 = cyclicFlowPulse(t1, flowPositionB, 0.135F);
            float ripple0 = 0.93F + 0.07F * Mth.sin(age * 0.54F - t0 * 22.0F + phase * 1.31F);
            float ripple1 = 0.93F + 0.07F * Mth.sin(age * 0.54F - t1 * 22.0F + phase * 1.31F);
            float width0 = baseHalfWidth * (1.0F - t0 * 0.2F) * (1.0F + pulseA0 * 0.46F + pulseB0 * 0.28F) * ripple0;
            float width1 = baseHalfWidth * (1.0F - t1 * 0.2F) * (1.0F + pulseA1 * 0.46F + pulseB1 * 0.28F) * ripple1;
            float localAlpha0 = alpha * (0.83F + pulseA0 * 0.12F + pulseB0 * 0.05F);
            float localAlpha1 = alpha * (0.83F + pulseA1 * 0.12F + pulseB1 * 0.05F);
            float localAlpha = Math.min(localAlpha0, localAlpha1);
            Vec3 offset0 = side0.scale((double)width0);
            Vec3 offset1 = side0.scale((double)width1);
            texturedEffectVertex(pose, normal, consumer, center0.subtract(offset0), faceNormal, red, green, blue, localAlpha, t0, 1.0F);
            texturedEffectVertex(pose, normal, consumer, center1.subtract(offset1), faceNormal, red, green, blue, localAlpha, t1, 1.0F);
            texturedEffectVertex(pose, normal, consumer, center1.add(offset1), faceNormal, red, green, blue, localAlpha, t1, 0.0F);
            texturedEffectVertex(pose, normal, consumer, center0.add(offset0), faceNormal, red, green, blue, localAlpha, t0, 0.0F);
         }
      }
   }

   private static float cyclicFlowPulse(float progress, float center, float radius) {
      float distance = Math.abs(progress - center);
      distance = Math.min(distance, 1.0F - distance);
      float normalized = 1.0F - Mth.clamp(distance / Math.max(0.001F, radius), 0.0F, 1.0F);
      return smoothStep(normalized);
   }

   private static void renderInkPourStrip(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 start,
      Vec3 control,
      Vec3 end,
      Vec3 faceNormal,
      Vec3 viewUp,
      float baseHalfWidth,
      float alpha,
      float red,
      float green,
      float blue
   ) {
      if (!(alpha <= 0.001F) && !(baseHalfWidth <= 0.0F)) {
         int segments = 14;

         for (int segment = 0; segment < segments; segment++) {
            float t0 = (float)segment / (float)segments;
            float t1 = (float)(segment + 1) / (float)segments;
            Vec3 center0 = quadratic(start, control, end, t0);
            Vec3 center1 = quadratic(start, control, end, t1);
            Vec3 tangent0 = safeDirection(center1.subtract(center0));
            Vec3 side0 = ribbonSide(tangent0, faceNormal, viewUp);
            Vec3 side1 = ribbonSide(tangent0, faceNormal, viewUp);
            float width0 = baseHalfWidth * (1.0F - t0 * 0.18F);
            float width1 = baseHalfWidth * (1.0F - t1 * 0.18F);
            Vec3 offset0 = side0.scale((double)width0);
            Vec3 offset1 = side1.scale((double)width1);
            texturedEffectVertex(pose, normal, consumer, center0.subtract(offset0), faceNormal, red, green, blue, alpha, t0, 1.0F);
            texturedEffectVertex(pose, normal, consumer, center1.subtract(offset1), faceNormal, red, green, blue, alpha, t1, 1.0F);
            texturedEffectVertex(pose, normal, consumer, center1.add(offset1), faceNormal, red, green, blue, alpha, t1, 0.0F);
            texturedEffectVertex(pose, normal, consumer, center0.add(offset0), faceNormal, red, green, blue, alpha, t0, 0.0F);
         }
      }
   }

   private static float pseudoRandom01(int seed) {
      int value = seed * 1103515245 + 12345;
      value ^= value >>> 16;
      return (float)(value & 2147483647) / 2.1474836E9F;
   }

   private static float damageBurstAmount(float age) {
      if (age < (float)BloodsuckingSkill.ABSORB_DAMAGE_START_TICK - 3.0F) {
         return 0.0F;
      } else {
         float burst = 0.0F;

         for (int pulse = 0; pulse < BloodsuckingSkill.ABSORB_DAMAGE_PULSES; pulse++) {
            float pulseTick = (float)(BloodsuckingSkill.ABSORB_DAMAGE_START_TICK + pulse * BloodsuckingSkill.ABSORB_DAMAGE_INTERVAL_TICKS);
            float distance = Math.abs(age - pulseTick);
            burst = Math.max(burst, 1.0F - smoothStep(distance / 2.8F));
         }

         return Mth.clamp(burst, 0.0F, 1.0F);
      }
   }

   private static void renderInkBillboard(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 center,
      Vec3 faceNormal,
      Vec3 viewRight,
      Vec3 viewUp,
      float halfWidth,
      float halfHeight,
      float alpha,
      float red,
      float green,
      float blue
   ) {
      if (!(alpha <= 0.001F) && !(halfWidth <= 0.0F) && !(halfHeight <= 0.0F)) {
         Vec3 right = viewRight.scale((double)halfWidth);
         Vec3 up = viewUp.scale((double)halfHeight);
         texturedEffectVertex(pose, normal, consumer, center.subtract(right).add(up), faceNormal, red, green, blue, alpha, 0.0F, 1.0F);
         texturedEffectVertex(pose, normal, consumer, center.subtract(right).subtract(up), faceNormal, red, green, blue, alpha, 0.0F, 0.0F);
         texturedEffectVertex(pose, normal, consumer, center.add(right).subtract(up), faceNormal, red, green, blue, alpha, 1.0F, 0.0F);
         texturedEffectVertex(pose, normal, consumer, center.add(right).add(up), faceNormal, red, green, blue, alpha, 1.0F, 1.0F);
      }
   }

   private static void texturedEffectVertex(
      Matrix4f pose,
      Matrix3f normal,
      VertexConsumer consumer,
      Vec3 position,
      Vec3 faceNormal,
      float red,
      float green,
      float blue,
      float alpha,
      float u,
      float v
   ) {
      consumer.vertex(pose, (float)position.x, (float)position.y, (float)position.z)
         .color(red, green, blue, Mth.clamp(alpha, 0.0F, 1.0F))
         .uv(u, v)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(LightTexture.pack(12, 12))
         .normal(normal, (float)faceNormal.x, (float)faceNormal.y, (float)faceNormal.z)
         .endVertex();
   }

   private static Quaternionf palmBasisRotation(VampireBloodsuckingClientEffects.VisualAttachment attachment) {
      Vec3 baseForward = horizontalDirection(attachment.targetYaw);
      Vec3 targetForward = safeDirection(attachment.targetForward);
      Vec3 targetUp = safeDirection(attachment.targetUp);
      Quaternionf alignForward = new Quaternionf()
         .rotationTo(
            (float)baseForward.x,
            (float)baseForward.y,
            (float)baseForward.z,
            (float)targetForward.x,
            (float)targetForward.y,
            (float)targetForward.z
         );
      Vector3f rotatedUpVector = new Vector3f(0.0F, 1.0F, 0.0F);
      alignForward.transform(rotatedUpVector);
      Vec3 rotatedUp = safeDirection(new Vec3((double)rotatedUpVector.x, (double)rotatedUpVector.y, (double)rotatedUpVector.z));
      double sin = targetForward.dot(rotatedUp.cross(targetUp));
      double cos = Mth.clamp(rotatedUp.dot(targetUp), -1.0, 1.0);
      Quaternionf twist = new Quaternionf()
         .rotationAxis((float)Math.atan2(sin, cos), (float)targetForward.x, (float)targetForward.y, (float)targetForward.z);
      return twist.mul(alignForward).normalize();
   }

   private static Vec3 quadratic(Vec3 start, Vec3 control, Vec3 end, float progress) {
      double t = (double)Mth.clamp(progress, 0.0F, 1.0F);
      double inverse = 1.0 - t;
      return start.scale(inverse * inverse).add(control.scale(2.0 * inverse * t)).add(end.scale(t * t));
   }

   private static Vec3 cubic(Vec3 start, Vec3 control1, Vec3 control2, Vec3 end, float progress) {
      double t = (double)Mth.clamp(progress, 0.0F, 1.0F);
      double inverse = 1.0 - t;
      return start.scale(inverse * inverse * inverse)
         .add(control1.scale(3.0 * inverse * inverse * t))
         .add(control2.scale(3.0 * inverse * t * t))
         .add(end.scale(t * t * t));
   }

   private static Vec3 interpolatedPosition(Entity entity, float partialTick) {
      float p = Mth.clamp(partialTick, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)p, entity.xo, entity.getX()),
         Mth.lerp((double)p, entity.yo, entity.getY()),
         Mth.lerp((double)p, entity.zo, entity.getZ())
      );
   }

   private static Vec3 rotateAroundAxis(Vec3 vector, Vec3 axis, float radians) {
      Vec3 unitAxis = safeDirection(axis);
      double cos = (double)Mth.cos(radians);
      double sin = (double)Mth.sin(radians);
      return vector.scale(cos).add(unitAxis.cross(vector).scale(sin)).add(unitAxis.scale(unitAxis.dot(vector) * (1.0 - cos)));
   }

   private static Vec3 safeDirection(Vec3 value) {
      return value != null
            && !(value.lengthSqr() < 1.0E-8)
            && Double.isFinite(value.x)
            && Double.isFinite(value.y)
            && Double.isFinite(value.z)
         ? value.normalize()
         : new Vec3(0.0, 0.0, 1.0);
   }

   private static float yawFromDirection(Vec3 direction) {
      Vec3 value = safeDirection(direction);
      return Mth.wrapDegrees((float)(Mth.atan2(-value.x, value.z) * 57.2957763671875));
   }

   private static Vec3 horizontalDirection(float yawDegrees) {
      float yaw = yawDegrees * 0.017453292F;
      Vec3 direction = new Vec3((double)(-Mth.sin(yaw)), 0.0, (double)Mth.cos(yaw));
      return direction.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : direction.normalize();
   }

   private static float positiveModulo(float value, float modulus) {
      float result = value % modulus;
      return result < 0.0F ? result + modulus : result;
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static final class ActiveEffect {
      private final int targetId;
      private int durationTicks;
      private int age;

      private ActiveEffect(int targetId, int durationTicks) {
         this.targetId = targetId;
         this.durationTicks = durationTicks;
      }
   }

   public static record CinematicView(Entity caster, LivingEntity target, float age, int durationTicks) {
   }

   private static record FlowPath(Vec3 source, Vec3 sourceControl, Vec3 intakeControl, Vec3 intake) {
      private Vec3 point(float progress) {
         return VampireBloodsuckingClientEffects.cubic(this.source, this.sourceControl, this.intakeControl, this.intake, Mth.clamp(progress, 0.0F, 1.0F));
      }

      private Vec3 tangent(float progress) {
         float beforeT = Mth.clamp(progress - 0.008F, 0.0F, 1.0F);
         float afterT = Mth.clamp(progress + 0.008F, 0.0F, 1.0F);
         return VampireBloodsuckingClientEffects.safeDirection(this.point(afterT).subtract(this.point(beforeT)));
      }
   }

   private static record TargetBasis(Vec3 forward, Vec3 right, Vec3 up) {
   }

   private static record TargetRenderState(float yRot, float yRotO, float xRot, float xRotO, float yBodyRot, float yBodyRotO, float yHeadRot, float yHeadRotO) {
      private static VampireBloodsuckingClientEffects.TargetRenderState capture(LivingEntity target) {
         return new VampireBloodsuckingClientEffects.TargetRenderState(
            target.getYRot(), target.yRotO, target.getXRot(), target.xRotO, target.yBodyRot, target.yBodyRotO, target.getYHeadRot(), target.yHeadRotO
         );
      }

      private void restore(LivingEntity target) {
         target.setYRot(this.yRot);
         target.yRotO = this.yRotO;
         target.setXRot(this.xRot);
         target.xRotO = this.xRotO;
         target.setYBodyRot(this.yBodyRot);
         target.yBodyRotO = this.yBodyRotO;
         target.setYHeadRot(this.yHeadRot);
         target.yHeadRotO = this.yHeadRotO;
      }
   }

   private static record VisualAttachment(
      Vec3 grip,
      Vec3 visualFeet,
      double attachmentHeight,
      double frontDepth,
      Vec3 targetForward,
      Vec3 targetRight,
      Vec3 targetUp,
      Vec3 handForward,
      Vec3 handRight,
      Vec3 handUp,
      float targetYaw
   ) {
      private Vec3 bodyPoint(double targetWidth, double targetHeight, double sideFraction, double heightFraction, double depthFraction) {
         double localX = targetWidth * sideFraction;
         double localY = targetHeight * heightFraction - this.attachmentHeight;
         double localZ = targetWidth * depthFraction - this.frontDepth;
         return this.grip.add(this.targetRight.scale(localX)).add(this.targetUp.scale(localY)).add(this.targetForward.scale(localZ));
      }

      private Vec3 bodySurfaceNormal(double targetWidth, double targetHeight, double sideFraction, double heightFraction, double depthFraction) {
         double ny = (heightFraction - 0.5) * Math.max(0.55, targetHeight / Math.max(1.0E-4, targetWidth)) * 0.35;
         double nz = depthFraction >= 0.0 ? 0.85 + depthFraction * 0.35 : depthFraction * 0.45;
         Vec3 value = this.targetRight.scale(sideFraction).add(this.targetUp.scale(ny)).add(this.targetForward.scale(nz));
         return VampireBloodsuckingClientEffects.safeDirection(value);
      }

      private Vec3 forwardAxis() {
         return this.handForward;
      }

      private Vec3 rightAxis() {
         return this.handRight;
      }

      private Vec3 downAxis() {
         return this.handUp.scale(-1.0);
      }
   }
}
