package com.blockclover.client.magic.vfx;

import com.blockclover.BlockClover;
import com.blockclover.aim.SpellClip;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.anim.CloverModeBones;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverSkillKitLink;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

final class CloverSkillCueRenderer {
   private final Map<String, List<CloverSkillCueRenderer.Binding>> byKind = new HashMap<>();
   private List<CloverSkillCueRenderer.Binding> wildBindings = List.of();
   private final Set<String> overArmKinds = new HashSet<>();
   private final CloverSkillKitLink.SpanTracker tracker = new CloverSkillKitLink.SpanTracker();
   private final Set<String> loggedMissingMotion = new HashSet<>();
   private final Set<Integer> seenCasters = new HashSet<>();
   private final List<CloverSkillCueRenderer.Binding> activeBindingsScratch = new ArrayList<>();
   private final Set<String> candidateMovesScratch = new LinkedHashSet<>();
   private boolean needsSleeve;

   void reload(Map<String, CloverMoveDef> defs, Map<String, CloverVfxMove> moves) {
      this.byKind.clear();
      this.wildBindings = List.of();
      this.overArmKinds.clear();
      this.loggedMissingMotion.clear();
      List<String> ids = new ArrayList<>(defs.keySet());
      ids.sort(Comparator.naturalOrder());
      List<CloverSkillCueRenderer.Binding> wilds = new ArrayList<>();

      for (String moveId : ids) {
         if (!moveId.startsWith("mars_")) {
            CloverMoveDef def = defs.get(moveId);
            CloverVfxMove move = moves.get(moveId);
            if (def != null && move != null) {
               def = CloverHeathCueFit.forMove(def);
               String book = def.book();
               CloverMoveMotion motion = CloverMoveMotion.forMove(def);

               for (CloverMoveDef.Layer layer : def.layers()) {
                  if (layer.isSkillCueLayer()) {
                     CloverMoveDef.KitSpec kit = layer.kitSpec();
                     CloverSkillCueRenderer.Binding b = new CloverSkillCueRenderer.Binding(book, moveId, def, move, layer, motion);
                     if (kit.kinds().isEmpty()) {
                        wilds.add(b);
                        if (layer.overArm()) {
                           this.overArmKinds.add("*");
                        }
                     } else {
                        for (String kind : kit.kinds()) {
                           this.byKind.computeIfAbsent(kind, ignored -> new ArrayList<>()).add(b);
                           if (layer.overArm()) {
                              this.overArmKinds.add(kind);
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      this.wildBindings = wilds.isEmpty() ? List.of() : List.copyOf(wilds);
      if (!this.wildBindings.isEmpty()) {
         for (List<CloverSkillCueRenderer.Binding> list : this.byKind.values()) {
            list.addAll(this.wildBindings);
         }
      }
   }

   void clear() {
      this.tracker.clear();
      this.seenCasters.clear();
      this.activeBindingsScratch.clear();
      this.candidateMovesScratch.clear();
      this.needsSleeve = false;
      CloverModeBones.setSkillBonesActive(false);
   }

   boolean needsFirstPersonSleeve() {
      return this.needsSleeve;
   }

   int activeSpanCount() {
      int total = 0;

      for (Integer id : this.tracker.casterIds()) {
         total += this.tracker.spansOf(id).size();
      }

      return total;
   }

   boolean observe(ClientLevel level, double now, int localId) {
      if (!ClientSkills.enabled()) {
         if (!this.tracker.isEmpty()) {
            this.clear();
         } else {
            this.needsSleeve = false;
            CloverModeBones.setSkillBonesActive(false);
         }

         return false;
      } else {
         this.seenCasters.clear();

         for (AbstractClientPlayer player : level.players()) {
            int id = player.getId();
            this.seenCasters.add(id);
            this.tracker.observe(id, ClientSkills.cues(id), now);
         }

         for (Integer trackedId : this.tracker.casterIds()) {
            if (!this.seenCasters.contains(trackedId)) {
               this.tracker.observe(trackedId, ClientSkills.cues(trackedId), now);
            }
         }

         this.tracker.sweep(now, 260.0);
         boolean active = !this.tracker.isEmpty();
         CloverModeBones.setSkillBonesActive(active);
         boolean sleeve = false;
         if (active && !this.overArmKinds.isEmpty()) {
            boolean anyWild = this.overArmKinds.contains("*");

            label51:
            for (Integer casterId : this.tracker.casterIds()) {
               for (CloverSkillKitLink.CueSpan span : this.tracker.spansOf(casterId)) {
                  if (span.cue().id() == localId && (anyWild || this.overArmKinds.contains(span.cue().kind()))) {
                     sleeve = true;
                     break label51;
                  }
               }
            }
         }

         this.needsSleeve = sleeve;
         return active;
      }
   }

   int draw(
      ClientLevel level,
      double now,
      float partial,
      boolean firstPersonCamera,
      int localId,
      Vector3d cameraPos,
      Vector3d camRight,
      Vector3d camUp,
      Vector3d camForward,
      int room,
      CloverSkillCueRenderer.ClaimedCheck claimed,
      CloverSkillCueRenderer.Callback callback
   ) {
      if (!this.tracker.isEmpty() && (!this.byKind.isEmpty() || !this.wildBindings.isEmpty())) {
         CloverSkillKitLink.WorldResolver resolver = new CloverSkillCueRenderer.ClientWorldResolver(
            level, now, partial, firstPersonCamera, localId, cameraPos, camRight, camUp, camForward
         );
         int totalParticles = 0;

         for (Integer casterId : this.tracker.casterIds()) {
            List<CloverSkillKitLink.CueSpan> spans = this.tracker.spansOf(casterId);
            if (!spans.isEmpty()) {
               SkillBuild build = ClientSkills.ofPlayer(casterId);
               String book = build.book();
               Map<String, List<CloverSkillKitLink.CueSpan>> spansByKind = new LinkedHashMap<>();

               for (CloverSkillKitLink.CueSpan span : spans) {
                  spansByKind.computeIfAbsent(span.cue().kind(), ignored -> new ArrayList<>()).add(span);
               }

               CloverActiveCasts.Cast activeCast = CloverActiveCasts.get(casterId);
               ClientModes.Mode activeMode = ClientModes.get(casterId, now);
               String preferredMove = activeCast != null ? activeCast.move().id() : (activeMode != null ? activeMode.state().moveId() : null);

               for (Entry<String, List<CloverSkillKitLink.CueSpan>> entry : spansByKind.entrySet()) {
                  String kind = entry.getKey();
                  List<CloverSkillKitLink.CueSpan> kindSpans = entry.getValue();
                  List<CloverSkillCueRenderer.Binding> raw = this.matchingBindings(kind);
                  if (!raw.isEmpty()) {
                     List<CloverSkillCueRenderer.Binding> activeBindings = this.activeBindingsScratch;
                     activeBindings.clear();

                     for (CloverSkillCueRenderer.Binding b : raw) {
                        if ((book.isEmpty() || b.book().equals(book)) && b.layer().activeFor(build)) {
                           activeBindings.add(b);
                        }
                     }

                     if (!activeBindings.isEmpty()) {
                        Map<String, List<CloverSkillKitLink.CueSpan>> spansByMove = new LinkedHashMap<>();
                        Set<String> candidateMoves = this.candidateMovesScratch;
                        candidateMoves.clear();

                        for (CloverSkillCueRenderer.Binding bx : activeBindings) {
                           candidateMoves.add(bx.moveId());
                        }

                        String defaultMove = preferredMove != null && candidateMoves.contains(preferredMove) ? preferredMove : candidateMoves.iterator().next();

                        for (CloverSkillKitLink.CueSpan span : kindSpans) {
                           String explicit = span.cue().text("move", "");
                           String chosen = !explicit.isEmpty() && candidateMoves.contains(explicit) ? explicit : defaultMove;
                           spansByMove.computeIfAbsent(chosen, ignored -> new ArrayList<>()).add(span);
                        }

                        for (CloverSkillCueRenderer.Binding bx : activeBindings) {
                           if (!claimed.alreadyDrawn(casterId, bx.move(), bx.layer().index())) {
                              List<CloverSkillKitLink.CueSpan> layerSpans = spansByMove.get(bx.moveId());
                              if (layerSpans != null && !layerSpans.isEmpty()) {
                                 int left = Math.max(0, room - totalParticles);

                                 try {
                                    int used = CloverSkillKitLink.evaluateCueLayer(
                                       bx.def(),
                                       bx.layer(),
                                       bx.motion(),
                                       build,
                                       casterId,
                                       layerSpans,
                                       now,
                                       localId,
                                       firstPersonCamera,
                                       resolver,
                                       left,
                                       (span, state, inRecipientEyes) -> callback.emit(casterId, b.move(), b.layer(), span, state, inRecipientEyes, now)
                                    );
                                    totalParticles += used;
                                 } catch (IllegalArgumentException var40) {
                                    String key = bx.moveId() + ":" + bx.layer().id() + ":" + var40.getMessage();
                                    if (this.loggedMissingMotion.add(key)) {
                                       BlockClover.LOGGER
                                          .warn("Skill cue VFX {}: layer {} skipped ({})", new Object[]{bx.moveId(), bx.layer().id(), var40.getMessage()});
                                    }
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }

         return totalParticles;
      } else {
         return 0;
      }
   }

   private List<CloverSkillCueRenderer.Binding> matchingBindings(String kind) {
      List<CloverSkillCueRenderer.Binding> exact = this.byKind.get(kind);
      return exact != null ? exact : this.wildBindings;
   }

   private record Binding(String book, String moveId, CloverMoveDef def, CloverVfxMove move, CloverMoveDef.Layer layer, CloverMoveMotion motion) {
   }

   interface Callback {
      int emit(
         int var1, CloverVfxMove var2, CloverMoveDef.Layer var3, CloverSkillKitLink.CueSpan var4, CloverMoveCore.LayerState var5, boolean var6, double var7
      );
   }

   interface ClaimedCheck {
      boolean alreadyDrawn(int var1, CloverVfxMove var2, int var3);
   }

   private record ClientWorldResolver(
      ClientLevel level,
      double now,
      float partial,
      boolean firstPersonCamera,
      int localId,
      Vector3d cameraPos,
      Vector3d camRight,
      Vector3d camUp,
      Vector3d camForward
   ) implements CloverSkillKitLink.WorldResolver {
      @Nullable
      @Override
      public CloverMoveCore.Frame emitterFrame(CloverMoveDef move, CloverMoveDef.Layer layer, SkillCueState cue) {
         return "mimosa_flower_of_truth".equals(move.id())
               && ("windleaf".equals(layer.texture()) || "thumbbloom".equals(layer.texture()))
               && "head".equals(layer.anchor())
               && this.firstPersonCamera
               && cue.id() == this.localId
            ? MimosaWakeFrame.atEye(layer.offset(), this.cameraPos, this.camRight, this.camUp, this.camForward, CloverBookViewProjection.worldProjection())
            : null;
      }

      @Override
      public double[] entityFeet(int entityId, SkillCueState cue) {
         Entity e = this.level.getEntity(entityId);
         if (e != null) {
            Vec3 p = e.getPosition(this.partial);
            return new double[]{p.x, p.y, p.z};
         } else {
            return new double[]{cue.pos().x, cue.pos().y, cue.pos().z};
         }
      }

      @Override
      public double[] viewerEye() {
         return new double[]{this.cameraPos.x, this.cameraPos.y, this.cameraPos.z};
      }

      @Override
      public String viewerId() {
         return Integer.toString(this.localId);
      }

      @Nullable
      @Override
      public double[] trackedFeet(int entityId) {
         Entity entity = this.level.getEntity(entityId);
         if (entity != null && entity.isAlive()) {
            Vec3 pos = entity.getPosition(this.partial);
            return new double[]{pos.x, pos.y, pos.z};
         } else {
            return null;
         }
      }

      @Override
      public double entityLabYaw(int entityId, SkillCueState cue) {
         Entity e = this.level.getEntity(entityId);
         if (e instanceof LivingEntity living) {
            float bodyYaw = Mth.rotLerp(this.partial, living.yBodyRotO, living.yBodyRot);
            return CloverSkillKitLink.worldBearing(bodyYaw);
         } else {
            return e != null ? CloverSkillKitLink.worldBearing(e.getYRot(this.partial)) : CloverSkillKitLink.worldBearing(cue.yaw());
         }
      }

      @Nullable
      @Override
      public CloverMoveCore.Frame posedRigPoint(int entityId, boolean isCaster, String pointName, SkillCueState cue, double tick) {
         if (!isCaster || !this.firstPersonCamera || entityId != this.localId || !"palm_r".equals(pointName) && !"palm_l".equals(pointName)) {
            CloverModeBones.Bones bones = CloverModeBones.submittedAny(entityId);
            return bones == null ? null : bones.anchorFrame(pointName);
         } else {
            return this.firstPersonPalmFrame("palm_r".equals(pointName));
         }
      }

      @Nullable
      @Override
      public CloverMoveCore.Frame openBookFrame(int casterId, double tick) {
         CloverMoveCore.Frame live = CloverBookFloatRenderer.openBookFrame(casterId);
         if (live != null) {
            return live;
         } else {
            Entity caster = this.level.getEntity(casterId);
            if (caster == null) {
               return null;
            } else {
               Vec3 eye = caster.getEyePosition(this.partial);
               float yaw = caster.getViewYRot(this.partial);
               double rad = Math.toRadians(yaw);
               double fx = -Math.sin(rad);
               double fz = Math.cos(rad);
               double rx = -fz;
               return new CloverMoveCore.Frame(
                  new double[]{eye.x + fx * 0.72 - rx * 0.45, eye.y - 0.18, eye.z + fz * 0.72 - fx * 0.45},
                  new double[]{rx, 0.0, fx},
                  new double[]{0.0, 1.0, 0.0},
                  new double[]{fx, 0.0, fz}
               );
            }
         }
      }

      @Nullable
      @Override
      public CloverMoveCore.Frame recipientSocket(SkillCueState cue, String socketName, double tick) {
         if (this.firstPersonCamera
            && cue.id() == this.localId
            && "heel_glove_spend".equals(cue.kind())
            && ("left_hand".equals(socketName) || "left_upper_arm".equals(socketName) || "chest".equals(socketName))) {
            CloverActiveCasts.Cast active = CloverActiveCasts.get(this.localId);
            Entity wearer = this.level.getEntity(this.localId);
            if (active != null && active.source() instanceof CloverSekkeSource sekke && wearer != null) {
               CloverMoveCore.Frame sleeve = sekke.sleeveSocket(socketName, tick, wearer.getPosition(this.partial));
               if (sleeve != null) {
                  return sleeve;
               }
            }
         }

         if ("eye".equals(socketName)) {
            if (this.firstPersonCamera && cue.id() == this.localId) {
               return new CloverMoveCore.Frame(
                  new double[]{this.cameraPos.x, this.cameraPos.y, this.cameraPos.z},
                  new double[]{this.camRight.x, this.camRight.y, this.camRight.z},
                  new double[]{this.camUp.x, this.camUp.y, this.camUp.z},
                  new double[]{this.camForward.x, this.camForward.y, this.camForward.z}
               );
            } else {
               Entity e = this.level.getEntity(cue.id());
               if (e != null) {
                  Vec3 eye = e.getEyePosition(this.partial);
                  Vec3 look = e.getViewVector(this.partial);
                  double len = Math.hypot(look.x, look.z);
                  double rx = len > 1.0E-6 ? -look.z / len : 1.0;
                  double rz = len > 1.0E-6 ? look.x / len : 0.0;
                  return new CloverMoveCore.Frame(
                     new double[]{eye.x, eye.y, eye.z}, new double[]{rx, 0.0, rz}, new double[]{0.0, 1.0, 0.0}, new double[]{look.x, look.y, look.z}
                  );
               } else {
                  return null;
               }
            }
         } else {
            if (this.firstPersonCamera && cue.id() == this.localId && ("right_hand".equals(socketName) || "left_hand".equals(socketName))) {
               CloverMoveCore.Frame fp = this.firstPersonPalmFrame("right_hand".equals(socketName));
               if (fp != null) {
                  return fp;
               }
            }

            CloverModeBones.Bones bones = CloverModeBones.submittedAny(cue.id());
            if (bones != null) {
               CloverMoveCore.Frame f = bones.anchorFrame(socketName);
               if (f != null) {
                  return f;
               }
            }

            if ("chest".equals(socketName) || "target_chest".equals(socketName)) {
               Entity e = this.level.getEntity(cue.id());
               if (e != null) {
                  Vec3 pos = e.getPosition(this.partial);
                  float yaw = e instanceof LivingEntity l ? Mth.rotLerp(this.partial, l.yBodyRotO, l.yBodyRot) : e.getYRot(this.partial);
                  double rad = Math.toRadians(yaw);
                  double fx = -Math.sin(rad);
                  double fz = Math.cos(rad);
                  double rx = -fz;
                  return new CloverMoveCore.Frame(
                     new double[]{pos.x, pos.y + 1.2, pos.z}, new double[]{rx, 0.0, fx}, new double[]{0.0, 1.0, 0.0}, new double[]{fx, 0.0, fz}
                  );
               }
            }

            return null;
         }
      }

      @Override
      public boolean hasRecipientSleeve(SkillCueState cue, String castAnchor, double tick) {
         if (!this.firstPersonCamera || cue.id() != this.localId) {
            return false;
         } else {
            return !"left_hand".equals(castAnchor) ? true : CloverModeBones.firstPersonArm(HumanoidArm.LEFT, this.now) != null;
         }
      }

      @Override
      public CloverMoveCore.Frame casterFrame(int casterId, String rigName, double tick) {
         if ("book".equals(rigName)) {
            CloverMoveCore.Frame book = this.openBookFrame(casterId, tick);
            if (book != null) {
               return book;
            }
         }

         if (this.firstPersonCamera && casterId == this.localId && ("right_hand".equals(rigName) || "left_hand".equals(rigName))) {
            CloverMoveCore.Frame fp = this.firstPersonPalmFrame("right_hand".equals(rigName));
            if (fp != null) {
               return fp;
            }
         }

         CloverModeBones.Bones bones = CloverModeBones.submittedAny(casterId);
         if (bones != null) {
            CloverMoveCore.Frame f = bones.anchorFrame(rigName);
            if (f != null) {
               return f;
            }
         }

         Entity caster = this.level.getEntity(casterId);
         if (caster != null) {
            Vec3 pos = caster.getPosition(this.partial);
            float yaw = caster instanceof LivingEntity l ? Mth.rotLerp(this.partial, l.yBodyRotO, l.yBodyRot) : caster.getYRot(this.partial);
            double rad = Math.toRadians(yaw);
            double fx = -Math.sin(rad);
            double fz = Math.cos(rad);
            double rx = -fz;
            double h = !"head".equals(rigName) && !"eye".equals(rigName) ? ("chest".equals(rigName) ? 1.2 : 0.0) : caster.getEyeHeight();
            return new CloverMoveCore.Frame(
               new double[]{pos.x, pos.y + h, pos.z}, new double[]{rx, 0.0, fx}, new double[]{0.0, 1.0, 0.0}, new double[]{fx, 0.0, fz}
            );
         } else {
            return new CloverMoveCore.Frame(new double[]{0.0, 0.0, 0.0}, new double[]{1.0, 0.0, 0.0}, new double[]{0.0, 1.0, 0.0}, new double[]{0.0, 0.0, -1.0});
         }
      }

      @Override
      public double groundY(double x, double z, double hintY) {
         double g = CloverMoveVfxRenderer.solidGroundAt(x, z, hintY);
         return Double.isFinite(g) ? g : hintY;
      }

      @Override
      public boolean hasLineOfSight(int casterId, int subjectId) {
         if (casterId == subjectId) {
            return true;
         } else {
            Entity caster = this.level.getEntity(casterId);
            Entity subject = this.level.getEntity(subjectId);
            return caster instanceof LivingEntity from && subject != null ? SpellClip.sees(from, subject) : true;
         }
      }

      @Override
      public boolean isFriendlyViewer(int casterId, int viewerId) {
         if (casterId == viewerId) {
            return true;
         } else {
            Entity caster = this.level.getEntity(casterId);
            Entity viewer = this.level.getEntity(viewerId);
            return caster instanceof LivingEntity c && viewer instanceof LivingEntity v ? CloverLotusCombat.ally(c, v) : false;
         }
      }

      @Nullable
      private CloverMoveCore.Frame firstPersonPalmFrame(boolean right) {
         double side = right ? 0.34 : -0.34;
         return new CloverMoveCore.Frame(
            new double[]{
               this.cameraPos.x + this.camRight.x * side - this.camUp.x * 0.24 + this.camForward.x * 0.52,
               this.cameraPos.y + this.camRight.y * side - this.camUp.y * 0.24 + this.camForward.y * 0.52,
               this.cameraPos.z + this.camRight.z * side - this.camUp.z * 0.24 + this.camForward.z * 0.52
            },
            new double[]{this.camRight.x, this.camRight.y, this.camRight.z},
            new double[]{this.camUp.x, this.camUp.y, this.camUp.z},
            new double[]{this.camForward.x, this.camForward.y, this.camForward.z}
         );
      }
   }
}
