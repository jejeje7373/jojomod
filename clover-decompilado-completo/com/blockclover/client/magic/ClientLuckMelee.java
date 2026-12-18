package com.blockclover.client.magic;

import com.blockclover.client.combat.ClientControlLock;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLuckMeleeRules;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.Combat;
import com.blockclover.combat.DiscontinuousMovement;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMarsGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import org.jspecify.annotations.Nullable;

public final class ClientLuckMelee {
   @Nullable
   private static LocalPlayer owner;
   private static int activeForm = 0;
   private static int activeStep = -1;
   private static long activeStart;
   private static int totalMoveTicks;
   private static int predictedTicks;
   private static int startMoveRevision;
   private static int lastStepTickCount = Integer.MIN_VALUE;
   private static int lastPrevMoved = -1;
   private static double rootTravel;
   private static float yaw;
   private static int targetId = -1;
   private static Vec3 forward = Vec3.ZERO;
   private static double originCorrectionX;
   private static double originCorrectionZ;
   private static double heldTravel;
   private static int pendingHoldUntilTick = Integer.MIN_VALUE;

   private ClientLuckMelee() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ClientLuckMelee::onClientPreTick);
      NeoForge.EVENT_BUS.addListener(ClientLuckMelee::onPlayerPostTick);
      NeoForge.EVENT_BUS.addListener(e -> clear());
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            clear();
         }
      });
   }

   public static void armPendingSwing(LocalPlayer player) {
      CloverLuckStatus status = CloverLuckStatus.of(player);
      if ((status.boots() || status.gloves()) && !status.guarding()) {
         if (status.meleeStep() >= 0) {
            CloverLuckKit.ComboStep def = CloverLuckMeleeRules.stepDef(status.meleeForm(), status.meleeStep());
            if (def != null && player.level().getGameTime() < status.meleeStart() + def.chain()) {
               return;
            }
         }

         pendingHoldUntilTick = player.tickCount + 1;
         ClientControlLock.holdFeetNow(player);
         Vec3 vel = player.getDeltaMovement();
         if (vel.x != 0.0 || vel.z != 0.0) {
            player.setDeltaMovement(0.0, vel.y, 0.0);
         }
      }
   }

   public static boolean ownsFeet(@Nullable LocalPlayer player) {
      if (player == null || !player.isAlive() || player.isSpectator() || player.isPassenger()) {
         return false;
      } else if (player.tickCount <= pendingHoldUntilTick) {
         return true;
      } else {
         CloverLuckStatus status = CloverLuckStatus.of(player);
         if (status.meleeStep() >= 0 && status.meleeForm() != 0) {
            CloverLuckKit.ComboStep def = CloverLuckMeleeRules.stepDef(status.meleeForm(), status.meleeStep());
            if (def != null && !(def.rootTravel() <= 1.0E-8)) {
               int total = Math.max(1, def.hit());
               if (player != owner || activeForm != status.meleeForm() || activeStep != status.meleeStep() || activeStart != status.meleeStart()) {
                  return player.level().getGameTime() <= status.meleeStart() + total;
               } else {
                  return predictedTicks < total ? true : activeForm == 2 && heldTravel > 1.0E-8 && player.level().getGameTime() <= status.meleeStart() + total;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   public static Vec3 renderFeet(AbstractClientPlayer player, float partialTick, Vec3 interpolatedFeet) {
      if (player == owner && lastPrevMoved >= 0 && totalMoveTicks > 0 && lastStepTickCount == player.tickCount) {
         double dx = player.getX() - player.xo;
         double dz = player.getZ() - player.zo;
         if (dx * dx + dz * dz <= 1.0E-10) {
            return interpolatedFeet;
         } else {
            double u = CloverLuckMeleeRules.subTickMoveAlpha(lastPrevMoved, totalMoveTicks, partialTick);
            return new Vec3(Mth.lerp(u, player.xo, player.getX()), interpolatedFeet.y, Mth.lerp(u, player.zo, player.getZ()));
         }
      } else {
         return interpolatedFeet;
      }
   }

   private static void onClientPreTick(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (!mc.isPaused()) {
         LocalPlayer player = mc.player;
         if (ownsFeet(player)) {
            Vec3 vel = player.getDeltaMovement();
            if (vel.x != 0.0 || vel.z != 0.0) {
               player.setDeltaMovement(0.0, vel.y, 0.0);
            }
         }
      }
   }

   private static void onPlayerPostTick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      if (!mc.isPaused() && event.getEntity() == mc.player) {
         LocalPlayer player = mc.player;
         if (player != null && player.level().isClientSide() && player.isAlive() && !player.isSpectator() && !player.isPassenger()) {
            CloverLuckStatus status = CloverLuckStatus.of(player);
            if (status.meleeStep() >= 0 && status.meleeForm() != 0) {
               CloverLuckKit.ComboStep def = CloverLuckMeleeRules.stepDef(status.meleeForm(), status.meleeStep());
               if (def != null && !(def.rootTravel() <= 1.0E-8)) {
                  int moveRev = movementRevision(player);
                  boolean newStep = owner != player
                     || activeForm != status.meleeForm()
                     || activeStep != status.meleeStep()
                     || activeStart != status.meleeStart();
                  if (newStep) {
                     pendingHoldUntilTick = Integer.MIN_VALUE;
                     int total = Math.max(1, def.hit());
                     owner = player;
                     activeForm = status.meleeForm();
                     activeStep = status.meleeStep();
                     activeStart = status.meleeStart();
                     totalMoveTicks = total;
                     startMoveRevision = moveRev;
                     lastStepTickCount = Integer.MIN_VALUE;
                     lastPrevMoved = -1;
                     rootTravel = def.rootTravel();
                     yaw = status.meleeYaw();
                     targetId = status.meleeTargetId();
                     forward = CloverMarsGeometry.world(Vec3.ZERO, yaw, new Vec3(0.0, 0.0, -1.0));
                     heldTravel = 0.0;
                     if (player.level().getGameTime() > status.meleeStart() + total) {
                        predictedTicks = total;
                        originCorrectionX = 0.0;
                        originCorrectionZ = 0.0;
                        return;
                     }

                     predictedTicks = 0;
                     double cx = status.meleeOriginX() - player.getX();
                     double cz = status.meleeOriginZ() - player.getZ();
                     double cLen = Math.hypot(cx, cz);
                     if (cLen > 1.0E-4 && cLen <= 1.5) {
                        double scale = Math.min(1.0, 0.45 / cLen);
                        cx *= scale;
                        cz *= scale;
                        double forwardProj = cx * forward.x + cz * forward.z;
                        double minProj = -0.75 * rootTravel;
                        if (forwardProj < minProj) {
                           double excess = minProj - forwardProj;
                           cx += forward.x * excess;
                           cz += forward.z * excess;
                        }

                        originCorrectionX = cx;
                        originCorrectionZ = cz;
                     } else {
                        originCorrectionX = 0.0;
                        originCorrectionZ = 0.0;
                     }
                  } else if (moveRev != startMoveRevision) {
                     predictedTicks = totalMoveTicks;
                     heldTravel = 0.0;
                     lastStepTickCount = Integer.MIN_VALUE;
                     lastPrevMoved = -1;
                     return;
                  }

                  boolean bootsReleaseTick = activeForm == 2
                     && predictedTicks >= totalMoveTicks
                     && heldTravel > 1.0E-8
                     && player.level().getGameTime() == activeStart + totalMoveTicks;
                  if (predictedTicks >= totalMoveTicks && !bootsReleaseTick) {
                     lastStepTickCount = Integer.MIN_VALUE;
                     lastPrevMoved = -1;
                  } else {
                     int k = predictedTicks;
                     if (activeForm == 2) {
                        double stepDist = 0.0;
                        double fracDelta = 0.0;
                        if (predictedTicks < totalMoveTicks) {
                           fracDelta = CloverLuckMeleeRules.rootTravelFraction(k + 1, totalMoveTicks)
                              - CloverLuckMeleeRules.rootTravelFraction(k, totalMoveTicks);
                           stepDist = rootTravel * fracDelta;
                           predictedTicks++;
                        }

                        double requested = stepDist + heldTravel;
                        CloverLuckMeleeRules.BootsKickResult res = CloverLuckMeleeRules.limitBootsKickStep(
                           player, forward, requested, e -> isClientEnemy(player, e)
                        );
                        heldTravel = res.heldTravel();
                        double corrScale = res.heldTravel() <= 1.0E-8 ? fracDelta : 0.0;
                        if (corrScale > 1.0E-8) {
                           double candX = forward.x * res.travel() + originCorrectionX * corrScale;
                           double candZ = forward.z * res.travel() + originCorrectionZ * corrScale;
                           double candLen = Math.hypot(candX, candZ);
                           if (candLen > 1.0E-8) {
                              CloverLuckMeleeRules.BootsKickResult check = CloverLuckMeleeRules.limitBootsKickStep(
                                 player, new Vec3(candX / candLen, 0.0, candZ / candLen), candLen, e -> isClientEnemy(player, e)
                              );
                              if (check.heldTravel() > 1.0E-8) {
                                 corrScale = 0.0;
                              }
                           }
                        }

                        Vec3 step = new Vec3(
                           forward.x * res.travel() + originCorrectionX * corrScale, 0.0, forward.z * res.travel() + originCorrectionZ * corrScale
                        );
                        if (step.horizontalDistanceSqr() > 1.0E-10) {
                           player.setDeltaMovement(0.0, player.getDeltaMovement().y, 0.0);
                           player.move(MoverType.SELF, step);
                           if (k < totalMoveTicks) {
                              lastStepTickCount = player.tickCount;
                              lastPrevMoved = k;
                           } else {
                              lastStepTickCount = Integer.MIN_VALUE;
                              lastPrevMoved = -1;
                           }
                        } else {
                           lastStepTickCount = Integer.MIN_VALUE;
                           lastPrevMoved = -1;
                        }
                     } else {
                        double fracDeltax = CloverLuckMeleeRules.rootTravelFraction(k + 1, totalMoveTicks)
                           - CloverLuckMeleeRules.rootTravelFraction(k, totalMoveTicks);
                        predictedTicks++;
                        Vec3 desired = new Vec3(
                           (forward.x * rootTravel + originCorrectionX) * fracDeltax, 0.0, (forward.z * rootTravel + originCorrectionZ) * fracDeltax
                        );
                        Vec3 step = CloverLuckMeleeRules.limitStep(player, activeStep, yaw, targetId, desired, e -> isClientEnemy(player, e));
                        if (step.horizontalDistanceSqr() > 1.0E-10) {
                           player.setDeltaMovement(0.0, player.getDeltaMovement().y, 0.0);
                           player.move(MoverType.SELF, step);
                           lastStepTickCount = player.tickCount;
                           lastPrevMoved = k;
                        } else {
                           lastStepTickCount = Integer.MIN_VALUE;
                           lastPrevMoved = -1;
                        }
                     }
                  }
               } else {
                  clearStep();
               }
            } else {
               clearStep();
            }
         } else {
            clear();
         }
      }
   }

   private static boolean isClientEnemy(LocalPlayer player, LivingEntity e) {
      return e != player && e.isAlive() && e.isAttackable() && !e.isInvulnerable() && !CloverLotusCombat.ally(player, e) && Combat.canHarm(player, e);
   }

   private static int movementRevision(LocalPlayer player) {
      return player instanceof DiscontinuousMovement dm ? dm.blockclover$movementRevision() : 0;
   }

   private static void clearStep() {
      owner = null;
      activeForm = 0;
      activeStep = -1;
      activeStart = 0L;
      totalMoveTicks = 0;
      predictedTicks = 0;
      startMoveRevision = 0;
      lastStepTickCount = Integer.MIN_VALUE;
      lastPrevMoved = -1;
      rootTravel = 0.0;
      yaw = 0.0F;
      targetId = -1;
      forward = Vec3.ZERO;
      originCorrectionX = 0.0;
      originCorrectionZ = 0.0;
      heldTravel = 0.0;
   }

   public static void clear() {
      clearStep();
      pendingHoldUntilTick = Integer.MIN_VALUE;
   }
}
