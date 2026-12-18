package com.blockclover.client.magic;

import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.magic.CloverLotusKit;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverSkillKitLink;
import com.blockclover.magic.LotusSkillRules;
import com.blockclover.magic.motion.LotusLeafMotion;
import com.blockclover.magic.motion.LotusSmokeMotion;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CreatureData;
import com.blockclover.skill.SkillCueState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

final class ClientLotusLeafBridge {
   private static final Map<Integer, ClientLotusLeafBridge.StrideTrack> STRIDES = new HashMap<>();
   private static final Map<String, Double> CREATURE_SCALES = new HashMap<>();
   @Nullable
   private static ClientLotusLeafBridge.CacheKey lastKey;
   private static List<LotusLeafMotion.Piece> lastPieces = List.of();

   private ClientLotusLeafBridge() {
   }

   static void install() {
      LotusSmokeMotion.setLeafBridge(ClientLotusLeafBridge::evaluate);
   }

   static void clear() {
      STRIDES.clear();
      lastKey = null;
      lastPieces = List.of();
   }

   static void tick() {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      if (level != null && !mc.isPaused() && !level.tickRateManager().isFrozen() && ClientSkills.enabled()) {
         long now = level.getGameTime();
         Map<Integer, ClientLotusLeafBridge.StrideTrack> next = new HashMap<>();

         for (AbstractClientPlayer player : level.players()) {
            int id = player.getId();
            List<SkillCueState> cues = ClientSkills.cues(id);
            LotusSkillRules.WalkWindow ribbon = null;
            LotusSkillRules.WalkWindow crosswind = null;
            boolean recovery = false;

            for (SkillCueState cue : cues) {
               if (cue.id() == id) {
                  String kind = cue.kind();
                  if ("soot_ribbon".equals(kind)) {
                     long f = cueLong(cue, "fromTick", cue.from() + 1L);
                     long u = cueLong(cue, "untilTick", cue.until());
                     double pct = cue.number("pct", 20.0);
                     ribbon = new LotusSkillRules.WalkWindow(f, u, pct);
                  } else if ("crosswind".equals(kind)) {
                     long f = cueLong(cue, "fromTick", cue.from() + 1L);
                     long u = cueLong(cue, "untilTick", cue.until());
                     double pct = cue.number("pct", 12.0);
                     crosswind = new LotusSkillRules.WalkWindow(f, u, pct);
                  } else if ("loose_sleeves".equals(kind) && cue.activeAt(now)) {
                     recovery = true;
                  }
               }
            }

            if (ribbon != null || crosswind != null || recovery) {
               double x = player.getX();
               double z = player.getZ();
               ClientLotusLeafBridge.StrideTrack prev = STRIDES.get(id);
               double prevX = prev != null ? prev.prevX : player.xo;
               double prevZ = prev != null ? prev.prevZ : player.zo;
               double rad = Math.toRadians(player.yBodyRot);
               double hx = -Math.sin(rad);
               double hz = Math.cos(rad);
               double groundY = probeGroundY(level, x, player.getY(), z);
               boolean groundValid = Double.isFinite(groundY);
               LotusSkillRules.SmokeStride stepped = LotusSkillRules.stepSmokeStride(
                  prev == null ? null : prev.stride,
                  now,
                  prevX,
                  prevZ,
                  x,
                  z,
                  x - prevX,
                  z - prevZ,
                  hx,
                  hz,
                  player.isSprinting(),
                  !player.onGround(),
                  recovery,
                  ribbon,
                  crosswind,
                  groundValid,
                  groundValid ? groundY : player.getY()
               );
               next.put(id, new ClientLotusLeafBridge.StrideTrack(x, z, stepped));
            }
         }

         STRIDES.clear();
         STRIDES.putAll(next);
      }
   }

   @Nullable
   static LotusLeafMotion.Piece evaluate(String paint, int slot, double localTick, CloverMoveMotion.Context ctx) {
      Minecraft mc = Minecraft.getInstance();
      ClientLevel level = mc.level;
      SkillCueState cue = ctx.kitInstance();
      if (level != null && cue != null) {
         int ownerId = (int)cueLong(cue, "ownerId", cue.id());
         double encounterTick = cue.from() + localTick;
         Entity rawCam = mc.getCameraEntity();
         Entity effectiveViewer = (Entity)(rawCam != null && !(rawCam instanceof ArmorStand) ? rawCam : mc.player);
         int viewerId = effectiveViewer == null ? -1 : effectiveViewer.getId();
         ClientLotusLeafBridge.CacheKey key = new ClientLotusLeafBridge.CacheKey(cue.id(), cue.kind(), cue.from(), encounterTick, ownerId, viewerId);
         List<LotusLeafMotion.Piece> pieces;
         if (key.equals(lastKey)) {
            pieces = lastPieces;
         } else {
            pieces = evaluateAllPieces(mc, level, cue, ownerId, encounterTick, ctx);
            lastKey = key;
            lastPieces = pieces;
         }

         for (LotusLeafMotion.Piece p : pieces) {
            if (p.paint().equals(paint) && p.slot() == slot) {
               Entity cameraHost = (Entity)(rawCam == null ? mc.player : rawCam);
               if (mc.options.getCameraType().isFirstPerson() && cameraHost != null && cameraHost.getId() == cue.id()) {
                  Vec3 eye = mc.gameRenderer.mainCamera().position();
                  Vec3 ward = "open_palm".equals(cue.kind()) ? cameraHost.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)) : cue.pos();
                  return LotusLeafMotion.inRecipientEyes(p, eye.x, eye.y, eye.z, ward.x, ward.y, ward.z);
               }

               return p;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static List<LotusLeafMotion.Piece> evaluateAllPieces(
      Minecraft mc, ClientLevel level, SkillCueState cue, int ownerId, double encounterTick, CloverMoveMotion.Context ctx
   ) {
      Entity ownerEntity = level.getEntity(ownerId);
      Entity targetEntity = level.getEntity(cue.id());
      LivingEntity ownerLiving = ownerEntity instanceof LivingEntity l ? l : null;
      LivingEntity targetLiving = targetEntity instanceof LivingEntity lx ? lx : null;
      Entity rawCam = mc.getCameraEntity();
      Entity viewerEntity = (Entity)(rawCam != null && !(rawCam instanceof ArmorStand) ? rawCam : mc.player);
      LivingEntity viewerLiving = (LivingEntity)(viewerEntity instanceof LivingEntity lxx ? lxx : mc.player);
      boolean viewerIsLocalCaster = viewerEntity != null && viewerEntity.getId() == ownerId;
      boolean viewerIsEnemy = viewerLiving != null && ownerLiving != null && !CloverLotusCombat.ally(ownerLiving, viewerLiving);
      boolean targetAlive = targetLiving != null && targetLiving.isAlive() && !targetLiving.isRemoved();
      boolean targetAllied = ownerLiving != null && targetLiving != null && CloverLotusCombat.ally(ownerLiving, targetLiving);
      boolean targetCloaked = targetLiving != null && ClientLotusEffects.cloaked(targetLiving);
      boolean ownerCloaked = ownerLiving != null && ClientLotusEffects.cloaked(ownerLiving);
      long fromTick = cueLong(cue, "fromTick", cue.from());
      long nowWhole = (long)Math.floor(encounterTick);
      LotusSkillRules.CueVisibility vis = LotusSkillRules.cueVisibility(
         cue.kind(), fromTick, nowWhole, viewerIsEnemy, viewerIsLocalCaster, targetAlive, targetAllied, targetCloaked, ownerCloaked
      );
      if (!vis.visible()) {
         return List.of();
      } else {
         float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         LotusLeafMotion.Cue row = buildCue(cue, ownerId, ownerEntity, vis.stripOwnerPos(), partial);
         if (row == null) {
            return List.of();
         } else {
            Map<String, LotusLeafMotion.ActorAnchor> anchors = new HashMap<>(2);
            String ownerKey = String.valueOf(ownerId);
            String targetKey = String.valueOf(cue.id());
            if (targetLiving != null) {
               anchors.put(targetKey, buildAnchor(targetLiving, partial, ctx, true, encounterTick));
            }

            if (ownerLiving != null && !vis.stripOwnerPos() && !anchors.containsKey(ownerKey)) {
               anchors.put(ownerKey, buildAnchor(ownerLiving, partial, ctx, false, encounterTick));
            }

            AABB probeBox = terrainBounds(row, targetEntity, ownerEntity, vis.stripOwnerPos(), partial);
            LotusLeafMotion.Terrain terrain = probeTerrain(level, probeBox);
            List<LotusLeafMotion.Piece> pieces = LotusLeafMotion.piecesForCue(terrain, encounterTick, row, anchors);
            if ("palm_ward_spent".equals(cue.kind())) {
               double[] attacker = optionalTriple(cue, "fromX", "fromY", "fromZ");
               if (attacker != null) {
                  double attackerWidth = cue.number("fromWidth", 0.6);
                  ListIterator<LotusLeafMotion.Piece> it = pieces.listIterator();

                  while (it.hasNext()) {
                     LotusLeafMotion.Piece adjusted = LotusLeafMotion.clearWardAttacker(terrain, it.next(), row.pos(), attacker, attackerWidth);
                     if (adjusted == null) {
                        it.remove();
                     } else {
                        it.set(adjusted);
                     }
                  }
               }
            }

            return pieces;
         }
      }
   }

   @Nullable
   private static LotusLeafMotion.Cue buildCue(SkillCueState cue, int ownerId, @Nullable Entity ownerEntity, boolean stripOwnerPos, float partial) {
      String kind = cue.kind();
      String eventType = eventTypeOf(kind);
      if (eventType == null) {
         return null;
      } else {
         String moveRaw = cue.text("move", "");
         String move = !"lotus_smoke_binding_cross_prison".equals(moveRaw) && !"cross".equals(moveRaw) ? "garden" : "cross";
         double from = cueDouble(cue, "fromTick", cue.from());
         double until = cueDouble(cue, "untilTick", cue.until());
         double eventTick = cue.from();
         double[] pos = new double[]{cue.pos().x, cue.pos().y, cue.pos().z};
         double[] heading = optionalPair(cue, "headingX", "headingZ");
         double[] toward = optionalPair(cue, "towardX", "towardZ");
         double[] ownerPos = null;
         if (!stripOwnerPos) {
            ownerPos = optionalTriple(cue, "ownerX", "ownerY", "ownerZ");
            if (ownerPos == null && ownerEntity != null) {
               Vec3 op = ownerEntity.getPosition(partial);
               ownerPos = new double[]{op.x, op.y, op.z};
            }
         }

         double distance = cue.number("distance", 0.0);
         double lift = cue.number("lift", 0.0);
         double peelYaw = cue.number("peelYaw", 0.0);
         double since = cue.number("since", cue.from());
         double absorbed = cue.number("absorbed", 0.0);
         double radius = cue.number("radius", 1.6);
         return new LotusLeafMotion.Cue(
            move,
            kind,
            eventType,
            String.valueOf(ownerId),
            String.valueOf(cue.id()),
            from,
            until,
            eventTick,
            pos,
            heading,
            ownerPos,
            toward,
            distance,
            lift,
            peelYaw,
            since,
            absorbed,
            radius
         );
      }
   }

   @Nullable
   private static String eventTypeOf(String kind) {
      return switch (kind) {
         case "bitter_crop" -> "finalBreath";
         case "open_palm" -> "palmWard";
         case "palm_ward_spent" -> "palmWardSpent";
         case "smoke_at_my_back" -> "backWard";
         case "back_ward_spent" -> "backWardSpent";
         case "coughing_fit" -> "cough";
         case "crosswind" -> "slipHaze";
         case "loose_sleeves" -> "quietDeparture";
         case "soot_ribbon" -> "sootRibbon";
         case "evening_dew" -> "clingingAsh";
         default -> null;
      };
   }

   private static LotusLeafMotion.ActorAnchor buildAnchor(LivingEntity entity, float partial, CloverMoveMotion.Context ctx, boolean isRecipient, double tick) {
      Vec3 pos = entity.getPosition(partial);
      float bodyYawDeg = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
      double rad = Math.toRadians(bodyYawDeg);
      double hx = -Math.sin(rad);
      double hz = Math.cos(rad);
      double labYaw = Math.atan2(-hx, -hz);
      CloverLotusStatus status = CloverLotusStatus.of(entity);
      int baseDecay = CloverLotusKit.exposure().decay();
      int cleanDelay = Math.max(0, status.exposureDecay() - baseDecay);
      ClientLotusLeafBridge.StrideTrack st = STRIDES.get(entity.getId());
      LotusSkillRules.SmokeStride stride = null;
      if (st != null && st.stride != null && entity.level() != null) {
         long clientNow = entity.level().getGameTime();
         long maxLag = entity.level().tickRateManager().isFrozen() ? 4L : 1L;
         if (Math.abs(clientNow - st.stride.tick()) <= maxLag) {
            long alignedTick = (long)Math.floor(tick + 1.0E-6);
            LotusSkillRules.SmokeStride s0 = st.stride;
            stride = s0.tick() == alignedTick
               ? s0
               : new LotusSkillRules.SmokeStride(
                  alignedTick,
                  s0.dirX(),
                  s0.dirZ(),
                  s0.flowFromX(),
                  s0.flowFromZ(),
                  s0.flowToX(),
                  s0.flowToZ(),
                  s0.yawFrom(),
                  s0.yawTo(),
                  s0.groundY(),
                  s0.groundValid(),
                  s0.slip(),
                  s0.ribbon(),
                  s0.recovery()
               );
         }
      }

      LotusLeafMotion.SocketFrame mouth = resolveSocket(entity, partial, ctx, isRecipient, "mouth", tick, pos, labYaw);
      LotusLeafMotion.SocketFrame coat = resolveSocket(entity, partial, ctx, isRecipient, "lotus_coat", tick, pos, labYaw);
      LotusLeafMotion.SocketFrame shoulder = resolveSocket(entity, partial, ctx, isRecipient, "ash_shoulder", tick, pos, labYaw);
      return new LotusLeafMotion.ActorAnchor(
         new double[]{pos.x, pos.y, pos.z},
         labYaw,
         new double[]{hx, hz},
         entity.isAlive() && !entity.isRemoved(),
         status.stacks(),
         cleanDelay,
         stride,
         mouth,
         coat,
         shoulder
      );
   }

   @Nullable
   private static LotusLeafMotion.SocketFrame resolveSocket(
      LivingEntity entity, float partial, CloverMoveMotion.Context ctx, boolean isRecipient, String name, double tick, Vec3 feet, double bodyLabYaw
   ) {
      if (entity instanceof CloverBeast beast) {
         return beastSocket(beast, partial, name, feet, bodyLabYaw);
      } else {
         if (isRecipient) {
            CloverMoveCore.Frame posed = ctx.recipientFrame(name, tick);
            if (posed != null) {
               LotusLeafMotion.Socket spec = LotusLeafMotion.socket("humanoid", name);
               return new LotusLeafMotion.SocketFrame(spec != null ? spec.bone() : name, posed.at(), posed.right(), posed.up(), posed.forward());
            }
         }

         LotusLeafMotion.Socket spec = LotusLeafMotion.socket("humanoid", name);
         if (spec == null) {
            return null;
         } else {
            double yaw = "bipedHead".equals(spec.bone()) ? headLabYaw(entity, partial) : bodyLabYaw;
            if ("mouth".equals(name)) {
               Vec3 eye = entity.getEyePosition(partial);
               return LotusLeafMotion.nativeMouth(eye.x, eye.y, eye.z, yaw, Math.toRadians(entity.getViewXRot(partial)), entity.getScale());
            } else {
               return restSocket(spec, feet, yaw, 1.0);
            }
         }
      }
   }

   @Nullable
   private static LotusLeafMotion.SocketFrame beastSocket(CloverBeast beast, float partial, String name, Vec3 feet, double bodyLabYaw) {
      String path = BuiltInRegistries.ENTITY_TYPE.getKey(beast.getType()).getPath();
      LotusLeafMotion.Socket spec = LotusLeafMotion.socket(path, name);
      if (spec == null) {
         return null;
      } else {
         double scale = CREATURE_SCALES.computeIfAbsent(path, id -> {
            try {
               return (double)CreatureData.get(id).scale();
            } catch (RuntimeException var2x) {
               return 1.0;
            }
         });
         double yaw = !"jaw".equals(spec.bone()) && !"head".equals(spec.bone()) ? bodyLabYaw : headLabYaw(beast, partial);
         return restSocket(spec, feet, yaw, scale);
      }
   }

   private static double headLabYaw(LivingEntity entity, float partial) {
      float headYawDeg = Mth.rotLerp(partial, entity.yHeadRotO, entity.yHeadRot);
      double rad = Math.toRadians(headYawDeg);
      return Math.atan2(Math.sin(rad), -Math.cos(rad));
   }

   private static LotusLeafMotion.SocketFrame restSocket(LotusLeafMotion.Socket spec, Vec3 feet, double labYaw, double scale) {
      double[] off = CloverSkillKitLink.turned(new double[]{spec.x() * scale / 16.0, spec.y() * scale / 16.0, spec.z() * scale / 16.0}, labYaw);
      double[] fw = CloverSkillKitLink.turned(new double[]{0.0, 0.0, -1.0}, labYaw);
      double[] rt = new double[]{-fw[2], 0.0, fw[0]};
      double[] up = new double[]{0.0, 1.0, 0.0};
      return new LotusLeafMotion.SocketFrame(spec.bone(), new double[]{feet.x + off[0], feet.y + off[1], feet.z + off[2]}, rt, up, fw);
   }

   private static AABB terrainBounds(LotusLeafMotion.Cue row, @Nullable Entity target, @Nullable Entity owner, boolean stripOwnerPos, float partial) {
      double minX = row.pos()[0];
      double maxX = row.pos()[0];
      double minY = row.pos()[1];
      double maxY = row.pos()[1];
      double minZ = row.pos()[2];
      double maxZ = row.pos()[2];
      if (target != null) {
         Vec3 tp = target.getPosition(partial);
         minX = Math.min(minX, tp.x);
         maxX = Math.max(maxX, tp.x);
         minY = Math.min(minY, tp.y);
         maxY = Math.max(maxY, tp.y);
         minZ = Math.min(minZ, tp.z);
         maxZ = Math.max(maxZ, tp.z);
      }

      if (!stripOwnerPos && row.ownerPos() != null) {
         minX = Math.min(minX, row.ownerPos()[0]);
         maxX = Math.max(maxX, row.ownerPos()[0]);
         minY = Math.min(minY, row.ownerPos()[1]);
         maxY = Math.max(maxY, row.ownerPos()[1]);
         minZ = Math.min(minZ, row.ownerPos()[2]);
         maxZ = Math.max(maxZ, row.ownerPos()[2]);
      } else if (!stripOwnerPos && owner != null && "bitter_crop".equals(row.kind())) {
         Vec3 op = owner.getPosition(partial);
         minX = Math.min(minX, op.x);
         maxX = Math.max(maxX, op.x);
         minY = Math.min(minY, op.y);
         maxY = Math.max(maxY, op.y);
         minZ = Math.min(minZ, op.z);
         maxZ = Math.max(maxZ, op.z);
      }

      return new AABB(minX - 3.0, minY - 4.0, minZ - 3.0, maxX + 3.0, maxY + 7.0, maxZ + 3.0);
   }

   private static LotusLeafMotion.Terrain probeTerrain(ClientLevel level, AABB query) {
      List<LotusSkillRules.Box3> boxes = new ArrayList<>();

      for (VoxelShape shape : level.getBlockCollisions(null, query)) {
         if (!shape.isEmpty()) {
            for (AABB b : shape.toAabbs()) {
               boxes.add(new LotusSkillRules.Box3(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ));
            }
         }
      }

      List<LotusSkillRules.Box3> unloaded = new ArrayList<>();
      int cx0 = Mth.floor(query.minX) >> 4;
      int cx1 = Mth.floor(query.maxX) >> 4;
      int cz0 = Mth.floor(query.minZ) >> 4;
      int cz1 = Mth.floor(query.maxZ) >> 4;

      for (int cx = cx0; cx <= cx1; cx++) {
         for (int cz = cz0; cz <= cz1; cz++) {
            if (!level.hasChunk(cx, cz)) {
               unloaded.add(new LotusSkillRules.Box3(cx * 16.0, -64.0, cz * 16.0, (cx + 1) * 16.0, 320.0, (cz + 1) * 16.0));
            }
         }
      }

      return new LotusLeafMotion.Terrain(boxes, List.of(), unloaded, false);
   }

   private static double probeGroundY(ClientLevel level, double x, double hintY, double z) {
      AABB column = new AABB(x - 0.15, hintY - 3.0, z - 0.15, x + 0.15, hintY + 0.5, z + 0.15);
      double best = Double.NEGATIVE_INFINITY;

      for (VoxelShape shape : level.getBlockCollisions(null, column)) {
         if (!shape.isEmpty()) {
            for (AABB b : shape.toAabbs()) {
               if (b.minX <= x + 0.15 && b.maxX >= x - 0.15 && b.minZ <= z + 0.15 && b.maxZ >= z - 0.15 && b.maxY <= hintY + 0.5 && b.maxY > best) {
                  best = b.maxY;
               }
            }
         }
      }

      return Double.isFinite(best) ? best : Double.NaN;
   }

   private static long cueLong(SkillCueState cue, String key, long fallback) {
      String raw = cue.text(key, "");
      if (raw.isEmpty()) {
         return fallback;
      } else {
         try {
            return Long.parseLong(raw);
         } catch (NumberFormatException var6) {
            return fallback;
         }
      }
   }

   private static double cueDouble(SkillCueState cue, String key, double fallback) {
      return cue.number(key, fallback);
   }

   @Nullable
   private static double[] optionalPair(SkillCueState cue, String kx, String kz) {
      return !cue.text(kx, "").isEmpty() && !cue.text(kz, "").isEmpty() ? new double[]{cue.number(kx, 0.0), cue.number(kz, 0.0)} : null;
   }

   @Nullable
   private static double[] optionalTriple(SkillCueState cue, String kx, String ky, String kz) {
      return !cue.text(kx, "").isEmpty() && !cue.text(ky, "").isEmpty() && !cue.text(kz, "").isEmpty()
         ? new double[]{cue.number(kx, 0.0), cue.number(ky, 0.0), cue.number(kz, 0.0)}
         : null;
   }

   private record CacheKey(int subjectId, String kind, long from, double encounterTick, int ownerId, int viewerId) {
   }

   private record StrideTrack(double prevX, double prevZ, @Nullable LotusSkillRules.SmokeStride stride) {
   }
}
