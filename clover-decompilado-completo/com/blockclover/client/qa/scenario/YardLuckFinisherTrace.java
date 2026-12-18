package com.blockclover.client.qa.scenario;

import com.blockclover.aim.SpellClip;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CombatRules;
import com.blockclover.combat.HitShapes;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.quest.site.DrillProp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

final class YardLuckFinisherTrace {
   private static Map<String, Object> events = Map.of();
   private static boolean primaryPassed;
   private static boolean blockedByStair;
   private static boolean ringPassed;
   private static volatile long zeroUpkeepUntil;

   private YardLuckFinisherTrace() {
   }

   static boolean applies(YardCastCase row) {
      return row.id().startsWith("m1_overcharged_finisher_arc");
   }

   static void begin(ServerPlayer caster, int actorId, int plateId) {
      events = new LinkedHashMap<>();
      ringPassed = false;
      blockedByStair = false;
      primaryPassed = false;
      zeroUpkeepUntil = 0L;
      CloverLuckCombat.observeFinisher(
         (p, result) -> {
            if (p == caster && p.level().getEntity(actorId) instanceof Mob actor && p.level().getEntity(plateId) instanceof DrillProp plate) {
               AABB box = actor.getBoundingBox();
               Vec3 center = box.getCenter();
               Vec3 eye = p.getEyePosition();
               BlockHitResult clip = SpellClip.clip(p.level(), eye, center, p);
               Vec3 delta = actor.position().subtract(p.position());
               double flat = delta.horizontalDistance();
               double reach = result.reach() + actor.getBbWidth() * 0.5;
               double bearing = Math.toDegrees(Math.atan2(-delta.x, delta.z));
               boolean faces = CombatRules.faces(result.yaw(), delta.x, delta.z, 85.0);
               boolean visible = clip.getType() == Type.MISS;
               boolean candidate = result.candidates().contains(actor);
               int selected = result.primary() == null ? -1 : result.primary().getId();
               boolean actualPrimary = result.landed() && selected == actorId;
               boolean wouldReach = HitShapes.sphere(center, CloverLuckKit.DATA.equipment().synergy().finisherArcRadius(), plate.getBoundingBox());
               boolean ringSight = plate.visibleFrom(p, center);
               events.put("impactTick", result.tick());
               events.put("startTick", result.start());
               events.put("swingPhase", Math.floorMod(result.tick(), 64));
               events.put("casterFeet", xyz(p.position()));
               events.put("casterEye", xyz(eye));
               events.put("yaw", result.yaw());
               events.put("movementTarget", result.movementTarget());
               events.put("committedProp", result.committedProp());
               events.put("opponentId", actorId);
               events.put("opponentFeet", xyz(actor.position()));
               events.put("opponentCenter", xyz(center));
               events.put("opponentInCandidates", candidate);
               events.put("livingCandidates", result.candidates().stream().map(e -> e.getId()).toList());
               events.put("horizontalDistance", flat);
               events.put("effectiveReach", reach);
               events.put("opponentBearing", bearing);
               events.put("withinFacingArc", faces);
               events.put("visible", visible);
               if (!visible) {
                  events.put("occludingBlock", p.level().getBlockState(clip.getBlockPos()).toString());
                  events.put("occludingPosition", clip.getBlockPos().toShortString());
                  events.put("occlusionPoint", xyz(clip.getLocation()));
               }

               events.put("selectedPrimary", selected);
               events.put("primaryLanded", result.landed());
               events.put("directPropContact", result.practiceContact() == null ? List.of() : xyz(result.practiceContact()));
               events.put("staticAtDecision", result.stacks());
               events.put("overcharged", result.charged());
               events.put("ringEligible", result.charged() && result.landed());
               events.put("ringRadius", CloverLuckKit.DATA.equipment().synergy().finisherArcRadius());
               events.put("measuredPlate", plateId);
               AABB face = plate.getBoundingBox();
               events.put("plateMin", List.of(face.minX, face.minY, face.minZ));
               events.put("plateMax", List.of(face.maxX, face.maxY, face.maxZ));
               events.put("plateInSphereFromOpponent", wouldReach);
               events.put("sphereLineOfSight", ringSight);
               events.put("ringCredited", false);
               primaryPassed = candidate
                  && flat <= reach
                  && faces
                  && visible
                  && actualPrimary
                  && wouldReach
                  && ringSight
                  && result.charged()
                  && result.stacks() == 3
                  && result.practiceContact() == null;
               blockedByStair = candidate
                  && flat <= reach
                  && faces
                  && !visible
                  && p.level().getBlockState(clip.getBlockPos()).is(Blocks.SPRUCE_STAIRS)
                  && selected == -1
                  && !result.landed()
                  && result.practiceContact() == null
                  && result.charged()
                  && result.stacks() == 3;
            }
         }
      );
   }

   static void ring(ServerPlayer caster, DrillProp prop) {
      events.put("ringCredited", true);
      events.put("ringTick", caster.level().getGameTime());
      events.put("ringProp", prop.getId());
      ringPassed = Long.valueOf(caster.level().getGameTime()).equals(events.get("impactTick"));
   }

   static void finish(ServerPlayer caster) {
      events.put("staticAfter", CloverLuckStatus.of(caster).staticStacks());
      events.put("zeroUpkeepUntil", zeroUpkeepUntil);
      CloverLuckCombat.observeFinisher(null);
   }

   static void recordUpkeep(long deadline, long now) {
      if (deadline > now) {
         zeroUpkeepUntil = deadline;
      }
   }

   static boolean confirmed(boolean blocked) {
      return blocked
         ? blockedByStair && !ringPassed && zeroUpkeepUntil == 0L && Integer.valueOf(3).equals(events.get("staticAfter"))
         : primaryPassed
            && ringPassed
            && Integer.valueOf(0).equals(events.get("staticAfter"))
            && zeroUpkeepUntil == impactTick() + CloverLuckKit.DATA.equipment().synergy().finisherZeroUpkeepTicks();
   }

   static Map<String, Object> evidence() {
      return events;
   }

   static long impactTick() {
      return events.get("impactTick") instanceof Long hit ? hit : -1L;
   }

   private static List<Double> xyz(Vec3 point) {
      return List.of(point.x, point.y, point.z);
   }
}
