package com.blockclover.magic;

import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverSkillKitLink {
   private static final double[] ZERO_OFFSET = new double[]{0.0, 0.0, 0.0};
   public static final int DEFAULT_TAIL_TICKS = 260;
   private static final int MAX_SPANS_PER_CASTER = 64;
   private static final int MAX_TOTAL_SPANS = 256;
   public static final Map<String, CloverSkillKitLink.RigPoint> RIG_POINTS = Map.of(
      "palm_r",
      new CloverSkillKitLink.RigPoint("bipedRightForearm", 6.0F, 12.0F, 0.0F),
      "palm_l",
      new CloverSkillKitLink.RigPoint("bipedLeftForearm", -6.0F, 12.0F, 0.0F),
      "wrist_r",
      new CloverSkillKitLink.RigPoint("bipedRightForearm", 6.0F, 14.2F, 0.0F),
      "wrist_l",
      new CloverSkillKitLink.RigPoint("bipedLeftForearm", -6.0F, 14.2F, 0.0F),
      "forearm_r",
      new CloverSkillKitLink.RigPoint("bipedRightForearm", 6.0F, 15.0F, 0.0F),
      "forearm_l",
      new CloverSkillKitLink.RigPoint("bipedLeftForearm", -6.0F, 15.0F, 0.0F)
   );
   public static final Map<String, CloverSkillKitLink.RigPoint> HUMANOID_SOCKETS = Map.of(
      "mouth",
      new CloverSkillKitLink.RigPoint("bipedHead", 0.0F, 26.0F, -4.0F),
      "eye",
      new CloverSkillKitLink.RigPoint("bipedHead", 0.0F, 25.92F, 0.0F),
      "lotus_coat",
      new CloverSkillKitLink.RigPoint("bipedBody", 0.0F, 13.5F, 2.75F),
      "ash_shoulder",
      new CloverSkillKitLink.RigPoint("bipedBody", 0.0F, 18.1F, 1.0F)
   );

   public static double heightOf(String place) {
      return switch (place) {
         case "chest", "target", "target_chest" -> 1.2;
         case "head", "target_head" -> 1.75;
         default -> 0.0;
      };
   }

   @Nullable
   public static String anchorForAt(@Nullable String at) {
      if (at == null) {
         return null;
      } else if ("book".equals(at)) {
         return "book";
      } else if (RIG_POINTS.containsKey(at)) {
         return "target";
      } else {
         return switch (at) {
            case "feet" -> "target_feet";
            case "chest" -> "target";
            case "head" -> "target_head";
            default -> null;
         };
      }
   }

   public static double[] turned(double[] v, double yawRad) {
      double c = StrictMath.cos(yawRad);
      double s = StrictMath.sin(yawRad);
      return new double[]{CloverMoveCore.round6(v[0] * c + v[2] * s), v[1], CloverMoveCore.round6(v[2] * c - v[0] * s)};
   }

   public static CloverMoveCore.Frame restRigFrame(double[] feet, double labYawRad, CloverSkillKitLink.RigPoint point) {
      double[] offset = turned(new double[]{point.x() / 16.0, point.y() / 16.0, point.z() / 16.0}, labYawRad);
      double[] fw = turned(new double[]{0.0, 0.0, -1.0}, labYawRad);
      return new CloverMoveCore.Frame(
         new double[]{CloverMoveCore.round6(feet[0] + offset[0]), CloverMoveCore.round6(feet[1] + offset[1]), CloverMoveCore.round6(feet[2] + offset[2])},
         new double[]{-fw[2], 0.0, fw[0]},
         new double[]{0.0, 1.0, 0.0},
         fw
      );
   }

   private CloverSkillKitLink() {
   }

   public static double worldBearing(float minecraftYaw) {
      return -Math.toRadians(minecraftYaw);
   }

   static double kitTurnYaw(String book, SkillCueState cue, CloverSkillKitLink.WorldResolver world) {
      double bearing;
      boolean var10000;
      label50: {
         boolean explicit = cueFlag(cue, "fixedYaw") || cue.yaw() != 0.0F;
         bearing = explicit ? worldBearing(cue.yaw()) : world.entityLabYaw(cue.id(), cue);
         if (explicit && "magna".equals(book)) {
            String var7 = cue.kind();
            switch (var7) {
               case "hot_stitch_hit":
               case "hot_count_flare":
               case "crooked_stitch_pop":
               case "catchers_mitt_brace":
                  var10000 = true;
                  break label50;
            }
         }

         var10000 = false;
      }

      boolean incident = var10000;
      return !"mimosa".equals(book) && !incident ? Math.PI + bearing : bearing;
   }

   private static boolean cueFlag(SkillCueState cue, String key) {
      String v = cue.text(key, "");
      return "true".equalsIgnoreCase(v) || "1".equals(v);
   }

   public static int evaluateCueLayer(
      CloverMoveDef def,
      final CloverMoveDef.Layer layer,
      CloverMoveMotion motion,
      final SkillBuild build,
      final int casterId,
      List<CloverSkillKitLink.CueSpan> spans,
      double now,
      final int localViewerId,
      final boolean firstPersonCamera,
      final CloverSkillKitLink.WorldResolver world,
      int room,
      CloverSkillKitLink.InstanceSink sink
   ) {
      final CloverMoveDef.KitSpec kit = layer.kitSpec();
      if (kit == null || !"skills".equals(kit.each())) {
         return 0;
      } else if (!layer.activeFor(build)) {
         return 0;
      } else {
         int maxInstances = kit.max() > 0 ? kit.max() : 12;
         double rest = layer.isEmitter() ? layer.lifetime() + layer.lifetimeJitter() : 0.0;
         double layerEnd = layer.end() + CloverMoveCore.skillExtendTicks(layer, build);
         boolean onLeave = "leave".equals(kit.on());
         final String at = kit.at();
         final String anchorOverride = anchorForAt(at);
         final boolean isRigPoint = at != null && RIG_POINTS.containsKey(at);
         int matched = 0;
         int emittedParticles = 0;

         for (final CloverSkillKitLink.CueSpan span : spans) {
            final SkillCueState cue = span.cue();
            if (kit.matchesKind(cue.kind()) && (!kit.own() || cue.id() == casterId)) {
               String visibleTo = cue.text("visibleTo", "");
               if ("wearer".equals(visibleTo)
                  ? localViewerId == cue.id()
                  : (!cue.own() || localViewerId == casterId) && (!"observers".equals(visibleTo) || localViewerId != casterId)) {
                  String recipient = cue.text("recipient", "");
                  if ((recipient.isEmpty() || recipient.equals(String.valueOf(localViewerId)))
                     && (!cueFlag(cue, "friendly") || world.isFriendlyViewer(casterId, localViewerId))
                     && (!cueFlag(cue, "sight") || world.hasLineOfSight(casterId, cue.id()))) {
                     final boolean inRecipientEyes = firstPersonCamera && cue.id() == localViewerId;
                     if ((!kit.hideRecipientEyes() || !inRecipientEyes) && (!kit.onlyRecipientEyes() || inRecipientEyes)) {
                        double edge = onLeave ? (!span.ended() && !(now >= span.until()) ? Double.NaN : span.until()) : span.since();
                        if (!Double.isNaN(edge)) {
                           double start = edge + kit.after();
                           if (!(now < start)) {
                              final double shift = start - layer.start();
                              double stop = onLeave ? Double.POSITIVE_INFINITY : span.until();
                              if (!(now >= Math.min(stop, layerEnd + shift) + rest)) {
                                 if (++matched > maxInstances) {
                                    break;
                                 }

                                 if (kit.onlyRecipientEyes() && layer.overArm()) {
                                    String castAnchor = CloverMoveCore.rigName(layer.anchor());
                                    if (!world.hasRecipientSleeve(cue, castAnchor, now)) {
                                       continue;
                                    }
                                 }

                                 final double closeAt = Double.isFinite(stop) ? Math.min(layerEnd, stop - shift) : layerEnd;
                                 double evalTick = now - shift;
                                 final boolean firstTick = now < start + 1.0;
                                 double labYawRad = 0.0;
                                 final double[] offsetOverride = null;
                                 final double[] velocityOverride = null;
                                 if (kit.turn()) {
                                    labYawRad = kitTurnYaw(def.book(), cue, world);
                                    if (labYawRad != 0.0) {
                                       offsetOverride = turned(layer.offset(), labYawRad);
                                       if (layer.isEmitter()) {
                                          velocityOverride = turned(layer.velocity(), labYawRad);
                                       }
                                    }
                                 }

                                 final int instanceSeed = (int)CloverMoveCore.hash32((int)layer.seed(), (int)CloverMoveDef.seedOf(String.valueOf(cue.id())), 0);
                                 final double fixedTick = kit.fixed() ? layer.start() : Double.NaN;
                                 final CloverMoveCore.Frame emitter = layer.isEmitter() ? world.emitterFrame(def, layer, cue) : null;
                                 double[] framedVelocity = null;
                                 if (emitter != null) {
                                    double[] velocity = layer.velocity();
                                    framedVelocity = new double[3];

                                    for (int axis = 0; axis < 3; axis++) {
                                       framedVelocity[axis] = -emitter.right()[axis] * velocity[0]
                                          + emitter.up()[axis] * velocity[1]
                                          + emitter.forward()[axis] * velocity[2];
                                    }
                                 }

                                 final double[] emitterVelocity = framedVelocity;
                                 CloverMoveCore.Env env = new CloverMoveCore.Env() {
                                    private double pin(double t) {
                                       return Double.isNaN(fixedTick) ? t : fixedTick;
                                    }

                                    private CloverMoveCore.Frame resolveTargetFrame(String rigName, double t) {
                                       double encounterTick = this.pin(t) + shift;
                                       if (isRigPoint && "target_chest".equals(rigName)) {
                                          if (kit.fixed()) {
                                             CloverMoveCore.Frame memo = span.memo(layer.id());
                                             if (memo != null) {
                                                return memo.copy();
                                             }
                                          }

                                          CloverMoveCore.Frame posed = kit.fixed() && !firstTick
                                             ? null
                                             : world.posedRigPoint(cue.id(), cue.id() == casterId, at, cue, encounterTick);
                                          if (posed != null) {
                                             if (kit.fixed() && firstTick) {
                                                span.putMemo(layer.id(), posed);
                                             }

                                             return posed.copy();
                                          } else {
                                             CloverMoveCore.Frame restFrame = CloverSkillKitLink.restRigFrame(
                                                world.entityFeet(cue.id(), cue), world.entityLabYaw(cue.id(), cue), CloverSkillKitLink.RIG_POINTS.get(at)
                                             );
                                             if (kit.fixed()) {
                                                span.putMemo(layer.id(), restFrame);
                                             }

                                             return restFrame;
                                          }
                                       } else if (kit.fixed()) {
                                          String key = layer.id() + ":" + rigName;
                                          CloverMoveCore.Frame memo = span.memo(key);
                                          if (memo != null) {
                                             return memo.copy();
                                          } else {
                                             double[] feet = CloverSkillKitLink.cueFlag(cue, "fixed") && !cue.pos().equals(Vec3.ZERO)
                                                ? new double[]{cue.pos().x, cue.pos().y, cue.pos().z}
                                                : world.entityFeet(cue.id(), cue);
                                             CloverMoveCore.Frame built = this.pointFrame(feet, CloverSkillKitLink.heightOf(rigName));
                                             span.putMemo(key, built);
                                             return built;
                                          }
                                       } else {
                                          double[] feet = CloverSkillKitLink.cueFlag(cue, "fixed")
                                             ? new double[]{cue.pos().x, cue.pos().y, cue.pos().z}
                                             : world.entityFeet(cue.id(), cue);
                                          return this.pointFrame(feet, CloverSkillKitLink.heightOf(rigName));
                                       }
                                    }

                                    private CloverMoveCore.Frame pointFrame(double[] feet, double liftY) {
                                       return new CloverMoveCore.Frame(
                                          new double[]{feet[0], feet[1] + liftY, feet[2]},
                                          new double[]{1.0, 0.0, 0.0},
                                          new double[]{0.0, 1.0, 0.0},
                                          new double[]{0.0, 0.0, -1.0}
                                       );
                                    }

                                    @Override
                                    public CloverMoveCore.Frame frame(String rigName, double t) {
                                       if (emitter != null) {
                                          return emitter;
                                       } else {
                                          if ("book".equals(rigName)) {
                                             if (kit.fixed()) {
                                                String key = layer.id() + ":book";
                                                CloverMoveCore.Frame memo = span.memo(key);
                                                if (memo != null) {
                                                   return memo.copy();
                                                }

                                                CloverMoveCore.Frame book = world.openBookFrame(casterId, this.pin(t) + shift);
                                                if (book != null) {
                                                   span.putMemo(key, book);
                                                   return book.copy();
                                                }
                                             } else {
                                                CloverMoveCore.Frame book = world.openBookFrame(casterId, this.pin(t) + shift);
                                                if (book != null) {
                                                   return book.copy();
                                                }
                                             }
                                          }

                                          if (isRigPoint && "target_chest".equals(rigName)) {
                                             return this.resolveTargetFrame(rigName, t);
                                          } else if (!"target_feet".equals(rigName) && !"target_chest".equals(rigName) && !"target_head".equals(rigName)) {
                                             boolean recipientAnchor = CloverSkillKitLink.HUMANOID_SOCKETS.containsKey(rigName)
                                                || "eye".equals(rigName)
                                                || cue.id() == casterId
                                                || layer.overArm() && ("right_hand".equals(rigName) || "left_hand".equals(rigName));
                                             if (recipientAnchor) {
                                                CloverMoveCore.Frame rec = world.recipientSocket(cue, rigName, this.pin(t) + shift);
                                                if (rec != null) {
                                                   return rec.copy();
                                                }
                                             }

                                             return world.casterFrame(casterId, rigName, this.pin(t) + shift).copy();
                                          } else {
                                             return this.resolveTargetFrame(rigName, t);
                                          }
                                       }
                                    }

                                    @Override
                                    public double[][] bookRim(double t) {
                                       return new double[0][];
                                    }

                                    @Override
                                    public long castSeed() {
                                       return Integer.toUnsignedLong(instanceSeed);
                                    }

                                    @Override
                                    public int emitterSeed(CloverMoveDef.Layer l) {
                                       return instanceSeed;
                                    }

                                    @Override
                                    public SkillBuild skills() {
                                       return build;
                                    }

                                    @Override
                                    public SkillCueState kitInstance() {
                                       return cue;
                                    }

                                    @Nullable
                                    @Override
                                    public CloverMoveCore.Frame recipientFrame(String name, double t) {
                                       return world.recipientSocket(cue, name, this.pin(t) + shift);
                                    }

                                    @Nullable
                                    @Override
                                    public double[] trackedFeet(int entityId) {
                                       return world.trackedFeet(entityId);
                                    }

                                    @Nullable
                                    @Override
                                    public double[] viewerEye() {
                                       return world.viewerEye();
                                    }

                                    @Nullable
                                    @Override
                                    public String viewerId() {
                                       return world.viewerId();
                                    }

                                    @Override
                                    public boolean isRecipientEyes() {
                                       return inRecipientEyes;
                                    }

                                    @Nullable
                                    @Override
                                    public String anchorOverride() {
                                       return anchorOverride;
                                    }

                                    @Nullable
                                    @Override
                                    public double[] offsetOverride() {
                                       return emitter != null ? CloverSkillKitLink.ZERO_OFFSET : offsetOverride;
                                    }

                                    @Nullable
                                    @Override
                                    public double[] velocityOverride() {
                                       return emitter != null ? emitterVelocity : velocityOverride;
                                    }

                                    @Override
                                    public double closeEnd(CloverMoveDef.Layer l, double extendedEnd) {
                                       return closeAt;
                                    }

                                    @Override
                                    public double groundY(double x, double z, double feetY) {
                                       return world.groundY(x, z, feetY);
                                    }

                                    @Override
                                    public boolean settleOnTerrain() {
                                       return true;
                                    }

                                    @Override
                                    public boolean firstPerson() {
                                       return firstPersonCamera && casterId == localViewerId;
                                    }
                                 };
                                 int available = Math.max(0, room - emittedParticles);
                                 CloverMoveCore.LayerState state = CloverMoveCore.evaluateLayer(def, layer, evalTick, env, motion, available);
                                 if (state.visible()) {
                                    if (kit.turn() && labYawRad != 0.0 && "model".equals(layer.kind())) {
                                       double[] f = state.facing() != null ? state.facing() : new double[]{0.0, 0.0, 0.0};
                                       double yawDeg = labYawRad * 180.0 / Math.PI;
                                       state = state.withFacing(new double[]{CloverMoveCore.round6(f[0] + yawDeg), f[1], f[2]});
                                    }

                                    emittedParticles += state.count();
                                    sink.accept(span, state, inRecipientEyes);
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }

         return emittedParticles;
      }
   }

   public static final class CueSpan {
      private final int casterId;
      private SkillCueState cue;
      private final long since;
      private double until;
      private boolean ended;
      private final Map<String, CloverMoveCore.Frame> memo = new HashMap<>();

      CueSpan(int casterId, SkillCueState cue) {
         this.casterId = casterId;
         this.cue = cue;
         this.since = cue.from();
         this.until = cue.ticks() > 0 ? cue.until() : Double.POSITIVE_INFINITY;
      }

      public int casterId() {
         return this.casterId;
      }

      public SkillCueState cue() {
         return this.cue;
      }

      public long since() {
         return this.since;
      }

      public double until() {
         return this.until;
      }

      public boolean ended() {
         return this.ended;
      }

      @Nullable
      public CloverMoveCore.Frame memo(String key) {
         return this.memo.get(key);
      }

      public void putMemo(String key, CloverMoveCore.Frame frame) {
         this.memo.put(key, frame.copy());
      }
   }

   @FunctionalInterface
   public interface InstanceSink {
      void accept(CloverSkillKitLink.CueSpan var1, CloverMoveCore.LayerState var2, boolean var3);
   }

   public record RigPoint(String bone, float x, float y, float z) {
   }

   public record SpanKey(int subjectId, String kind, long from) {
   }

   public static final class SpanTracker {
      private final Map<Integer, LinkedHashMap<CloverSkillKitLink.SpanKey, CloverSkillKitLink.CueSpan>> byCaster = new HashMap<>();
      private int totalSpans;

      public void observe(int casterId, List<SkillCueState> current, double now) {
         LinkedHashMap<CloverSkillKitLink.SpanKey, CloverSkillKitLink.CueSpan> map = this.byCaster.get(casterId);
         if (current.isEmpty()) {
            if (map != null && !map.isEmpty()) {
               for (CloverSkillKitLink.CueSpan span : map.values()) {
                  if (!span.ended) {
                     span.ended = true;
                     span.until = Math.min(span.until, Math.floor(now));
                  }
               }
            }
         } else {
            if (map == null) {
               map = new LinkedHashMap<>();
               this.byCaster.put(casterId, map);
            }

            Map<CloverSkillKitLink.SpanKey, SkillCueState> present = new HashMap<>(current.size() * 2);

            for (SkillCueState cue : current) {
               CloverSkillKitLink.SpanKey key = new CloverSkillKitLink.SpanKey(cue.id(), cue.kind(), cue.from());
               present.put(key, cue);
               CloverSkillKitLink.CueSpan existing = map.get(key);
               if (existing == null) {
                  if (map.size() >= 64) {
                     this.evictOldest(map);
                  }

                  if (this.totalSpans >= 256) {
                     this.evictOldestGlobal();
                  }

                  map.put(key, new CloverSkillKitLink.CueSpan(casterId, cue));
                  this.totalSpans++;
               } else {
                  existing.cue = cue;
                  if (cue.ticks() > 0) {
                     existing.until = Math.min(existing.until, (double)cue.until());
                  }
               }
            }

            for (Entry<CloverSkillKitLink.SpanKey, CloverSkillKitLink.CueSpan> entry : map.entrySet()) {
               CloverSkillKitLink.CueSpan spanx = entry.getValue();
               if (!spanx.ended && !present.containsKey(entry.getKey())) {
                  spanx.ended = true;
                  spanx.until = Math.min(spanx.until, Math.floor(now));
               }
            }
         }
      }

      public void sweep(double now, double tailTicks) {
         Iterator<Entry<Integer, LinkedHashMap<CloverSkillKitLink.SpanKey, CloverSkillKitLink.CueSpan>>> casters = this.byCaster.entrySet().iterator();

         while (casters.hasNext()) {
            LinkedHashMap<CloverSkillKitLink.SpanKey, CloverSkillKitLink.CueSpan> map = casters.next().getValue();
            Iterator<CloverSkillKitLink.CueSpan> it = map.values().iterator();

            while (it.hasNext()) {
               CloverSkillKitLink.CueSpan span = it.next();
               if (!span.ended && Double.isFinite(span.until) && now >= span.until) {
                  span.ended = true;
               }

               if (span.ended && now > span.until + tailTicks) {
                  it.remove();
                  this.totalSpans = Math.max(0, this.totalSpans - 1);
               }
            }

            if (map.isEmpty()) {
               casters.remove();
            }
         }
      }

      public List<CloverSkillKitLink.CueSpan> spansOf(int casterId) {
         LinkedHashMap<CloverSkillKitLink.SpanKey, CloverSkillKitLink.CueSpan> map = this.byCaster.get(casterId);
         return (List<CloverSkillKitLink.CueSpan>)(map != null && !map.isEmpty() ? new ArrayList<>(map.values()) : List.of());
      }

      public List<Integer> casterIds() {
         return (List<Integer>)(this.byCaster.isEmpty() ? List.of() : new ArrayList<>(this.byCaster.keySet()));
      }

      public boolean isEmpty() {
         return this.totalSpans == 0;
      }

      public void clear() {
         this.byCaster.clear();
         this.totalSpans = 0;
      }

      private void evictOldest(LinkedHashMap<CloverSkillKitLink.SpanKey, CloverSkillKitLink.CueSpan> map) {
         Iterator<CloverSkillKitLink.CueSpan> it = map.values().iterator();
         if (it.hasNext()) {
            it.next();
            it.remove();
            this.totalSpans = Math.max(0, this.totalSpans - 1);
         }
      }

      private void evictOldestGlobal() {
         for (LinkedHashMap<CloverSkillKitLink.SpanKey, CloverSkillKitLink.CueSpan> map : this.byCaster.values()) {
            if (!map.isEmpty()) {
               this.evictOldest(map);
               return;
            }
         }
      }
   }

   public interface WorldResolver {
      double[] entityFeet(int var1, SkillCueState var2);

      @Nullable
      default double[] trackedFeet(int entityId) {
         return null;
      }

      @Nullable
      default double[] viewerEye() {
         return null;
      }

      @Nullable
      default String viewerId() {
         return null;
      }

      double entityLabYaw(int var1, SkillCueState var2);

      @Nullable
      CloverMoveCore.Frame posedRigPoint(int var1, boolean var2, String var3, SkillCueState var4, double var5);

      @Nullable
      CloverMoveCore.Frame openBookFrame(int var1, double var2);

      @Nullable
      CloverMoveCore.Frame recipientSocket(SkillCueState var1, String var2, double var3);

      boolean hasRecipientSleeve(SkillCueState var1, String var2, double var3);

      CloverMoveCore.Frame casterFrame(int var1, String var2, double var3);

      @Nullable
      default CloverMoveCore.Frame emitterFrame(CloverMoveDef move, CloverMoveDef.Layer layer, SkillCueState cue) {
         return null;
      }

      default double groundY(double x, double z, double hintY) {
         return hintY;
      }

      default boolean hasLineOfSight(int casterId, int subjectId) {
         return true;
      }

      default boolean isFriendlyViewer(int casterId, int viewerId) {
         return true;
      }
   }
}
