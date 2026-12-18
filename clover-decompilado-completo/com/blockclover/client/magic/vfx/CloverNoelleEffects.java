package com.blockclover.client.magic.vfx;

import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverNoelleKit;
import com.blockclover.magic.motion.NoelleWaterShieldMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverNoelleEventPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import com.google.common.reflect.TypeToken;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import org.jspecify.annotations.Nullable;

final class CloverNoelleEffects {
   private static final int BODY_LIMIT = 96;
   private static final int EVENT_LIMIT = 64;
   private static final LinkedHashMap<Integer, LivingEntity> BODIES = new LinkedHashMap<>();
   private static final LinkedHashMap<CloverNoelleEventPayload, Vec3> TAILS = new LinkedHashMap<>();
   private static final Set<String> DRIPS = Set.of("drips", "current_drops");
   private static final Map<CloverMoveDef, CloverMoveDef.Track[]> SHIELD_ALPHA_DRIVES = new IdentityHashMap<>();
   private static final CloverMoveCore.Frame ORIGIN = new CloverMoveCore.Frame(
      new double[3], new double[]{1.0, 0.0, 0.0}, new double[]{0.0, 1.0, 0.0}, new double[]{0.0, 0.0, -1.0}
   );

   private CloverNoelleEffects() {
   }

   static double skillEyeFade(String move, String layer, SkillCueState cue, int casterId, int viewerId, boolean firstPerson, double authored) {
      if (firstPerson && viewerId >= 0 && viewerId != casterId) {
         double clearance = 0.0;
         if ("noelle_sea_dragons_waterball".equals(move)) {
            clearance = switch (layer) {
               case "tree_precision_bead", "tree_precision_collar", "tree_precision_twin_ring" -> viewerId == cue.id() ? 6.0 : 0.0;
               case "tree_ally_ribbon", "tree_ally_ribbon_ext", "tree_ally_wake" -> viewerId == cue.number("pursuer", -1.0) ? 4.5 : 0.0;
               default -> 0.0;
            };
         } else if ("noelle_water_shield".equals(move)) {
            clearance = switch (layer) {
               case "tree_reach_crest", "tree_reach_drops" -> viewerId == cue.id() ? 4.0 : 0.0;
               default -> 0.0;
            };
         }

         return Math.max(authored, clearance);
      } else {
         return authored;
      }
   }

   static void register(RegisterRenderStateModifiersEvent event) {
      event.registerEntityModifier(new TypeToken<EntityRenderer<Entity, EntityRenderState>>() {}, (entity, state) -> {
         if (entity instanceof LivingEntity living) {
            observe(living);
         }
      });
   }

   static void observe(LivingEntity e) {
      if (!BODIES.containsKey(e.getId())) {
         CloverNoelleStatus status = CloverNoelleStatus.of(e);
         if (status.soaked() || status.nestHp() > 0 || status.shieldPool() > 0.0F || status.drownUntil() > 0L) {
            if (BODIES.size() >= 96) {
               BODIES.pollFirstEntry();
            }

            BODIES.put(e.getId(), e);
         }
      }
   }

   static boolean active() {
      return !BODIES.isEmpty() || !TAILS.isEmpty();
   }

   static void clear() {
      BODIES.clear();
      TAILS.clear();
      SHIELD_ALPHA_DRIVES.clear();
   }

   private static CloverMoveDef.Track[] shieldAlphaDrives(CloverMoveDef def) {
      return SHIELD_ALPHA_DRIVES.computeIfAbsent(
         def,
         d -> {
            CloverMoveDef.Track[] tracks = new CloverMoveDef.Track[d.layers().size()];
            boolean any = false;

            for (CloverMoveDef.Layer l : d.layers()) {
               JsonObject k = l.kit();
               if (k != null && k.has("drive")) {
                  for (JsonElement item : k.getAsJsonArray("drive")) {
                     JsonObject row = item.getAsJsonObject();
                     if (row.has("by")
                        && "shield.share".equals(row.get("by").getAsString())
                        && row.has("to")
                        && "alpha".equals(row.get("to").getAsString())
                        && row.has("keys")) {
                        tracks[l.index()] = CloverMoveDef.Track.parse(row.get("keys"));
                        any = true;
                     }
                  }
               }
            }

            return any ? tracks : new CloverMoveDef.Track[0];
         }
      );
   }

   static void accept(CloverNoelleEventPayload p) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null && Double.isFinite(p.at().x + p.at().y + p.at().z) && Math.abs(level.getGameTime() - p.tick()) <= 200L) {
         String living = p.kind();
         switch (living) {
            case "waterball_impact":
               CloverMagnaProjectileSource.waterImpact(p);
               break;
            case "nest_hit":
            case "nest_burst":
            case "shield_burst":
            case "drown_burst":
               if (TAILS.size() >= 64) {
                  TAILS.pollFirstEntry();
               }

               Vec3 normal = new Vec3(0.0, 1.0, 0.0);
               if (p.kind().equals("nest_hit") && level.getEntity(p.ownerId()) instanceof LivingEntity owner) {
                  CloverNoelleStatus status = CloverNoelleStatus.of(owner);
                  Vec3 centre = status.nestStart() == p.startTick() ? status.nestCentre() : owner.position();
                  Vec3 out = p.at().subtract(centre);
                  if (out.lengthSqr() > 1.0E-4) {
                     normal = out.normalize();
                  }
               }

               TAILS.put(p, normal);
               break;
            case "drown_windup":
               CloverActiveCasts.Cast cast = CloverActiveCasts.get(p.ownerId(), p.startTick(), "noelle_water_shield");
               if (cast != null && cast.source() instanceof CloverNoelleEffects.Surface surface) {
                  surface.ring = p.at();
               }
         }

         if (level.getEntity(p.targetId()) instanceof LivingEntity living) {
            observe(living);
         }
      }
   }

   static CloverNoelleEffects.Surface windup(CloverMoveDef move, CastStartPayload cast) {
      return new CloverNoelleEffects.Surface(move, CloverNoelleEffects.Phase.FORM, cast.entityId(), cast.startTick(), 0.0);
   }

   static void draw(ClientLevel level, long now, double partial, CloverMagnaEffects.Draw batch) {
      BODIES.values()
         .removeIf(
            entity -> {
               if (entity.isAlive() && level.getEntity(entity.getId()) == entity) {
                  CloverNoelleStatus s = CloverNoelleStatus.of(entity);
                  Vec3 pos = entity.getPosition((float)partial);
                  boolean nest = s.nestHp() > 0 && s.nestUntil() > now;
                  boolean shield = s.shieldPool() > 0.0F && s.shieldUntil() > now;
                  boolean drown = s.drownUntil() > now;
                  if (nest) {
                     double wear = 1.0 - (double)s.nestHp() / CloverNoelleKit.page("noelle_sea_dragons_nest").hitPoints();
                     drawAt("noelle_sea_dragons_nest", CloverNoelleEffects.Phase.HOLD, entity.getId(), s.nestStart(), s.nestCentre(), now, partial, wear, batch);
                  }

                  if (!shield && !drown) {
                     if (s.soaked()) {
                        drawAt(
                           "noelle_water_shield",
                           CloverNoelleEffects.Phase.WET,
                           entity.getId(),
                           s.soakUntil() - CloverNoelleKit.soak().ticks(),
                           pos,
                           now,
                           partial,
                           0.0,
                           batch
                        );
                     }
                  } else {
                     double shieldWear = shield && s.shieldMax() > 1.0E-6F ? Math.clamp(1.0 - s.shieldPool() / s.shieldMax(), 0.0, 1.0) : 0.0;
                     drawAt(
                        "noelle_water_shield",
                        drown ? CloverNoelleEffects.Phase.DROWN : CloverNoelleEffects.Phase.HOLD,
                        s.bubbleOwner(),
                        s.bubbleStart(),
                        pos,
                        now,
                        partial,
                        shieldWear,
                        batch
                     );
                  }

                  return !nest && !shield && !drown && !s.soaked();
               } else {
                  return true;
               }
            }
         );
      TAILS.entrySet()
         .removeIf(
            entry -> {
               CloverNoelleEventPayload p = entry.getKey();
               long age = now - p.tick();
               boolean hit = p.kind().equals("nest_hit");
               boolean nest = p.kind().equals("nest_burst");
               if (age <= (hit ? 12 : 44) && age >= -200L) {
                  if (hit && age >= 0L) {
                     CloverMoveDef def = CloverMoveVfxRenderer.def("noelle_sea_dragons_nest");
                     CloverVfxMove art = CloverMoveVfxRenderer.move("noelle_sea_dragons_nest");
                     if (def == null || art == null) {
                        return true;
                     }

                     long seed = p.tick() ^ Double.doubleToLongBits(p.at().x) ^ Double.doubleToLongBits(p.at().z);
                     CloverNoelleEffects.Surface source = new CloverNoelleEffects.Surface(def, CloverNoelleEffects.Phase.HIT, p.ownerId(), seed, 0.0);
                     source.contactNormal = entry.getValue();
                     source.showContactSkin = level.getEntity(p.ownerId()) instanceof LivingEntity owner
                        && CloverNoelleStatus.of(owner).nestStart() == p.startTick()
                        && CloverNoelleStatus.of(owner).nestHp() > 0;
                     batch.draw(new CloverActiveCasts.Cast(p.ownerId(), art, source, p.tick(), p.at().x, p.at().y, p.at().z, 180.0F), age + partial);
                  } else if (age >= 0L) {
                     drawAt(
                        nest ? "noelle_sea_dragons_nest" : "noelle_water_shield",
                        CloverNoelleEffects.Phase.BURST,
                        p.ownerId(),
                        p.tick(),
                        p.at(),
                        now,
                        partial,
                        0.0,
                        batch
                     );
                  }

                  return false;
               } else {
                  return true;
               }
            }
         );
   }

   private static void drawAt(
      String move, CloverNoelleEffects.Phase phase, int id, long start, Vec3 pos, long now, double partial, double wear, CloverMagnaEffects.Draw batch
   ) {
      CloverMoveDef def = CloverMoveVfxRenderer.def(move);
      CloverVfxMove art = CloverMoveVfxRenderer.move(move);
      if (def != null && art != null) {
         CloverNoelleEffects.Surface surface = new CloverNoelleEffects.Surface(def, phase, id, start, wear);
         if (phase == CloverNoelleEffects.Phase.HOLD && surface.nest) {
            surface.breach = CloverClashEffects.breach(id, pos, CloverNoelleKit.page("noelle_sea_dragons_nest").radius(), now + partial);
         }

         batch.draw(new CloverActiveCasts.Cast(id, art, surface, start, pos.x, pos.y, pos.z, 180.0F), now - start + partial);
      }
   }

   private static enum Phase {
      FORM,
      HOLD,
      DROWN,
      BURST,
      HIT,
      WET;
   }

   static final class Surface implements CloverVfxSource, CloverVfxLook, CloverMoveCore.Env, NoelleWaterShieldMotion.ShieldEnv {
      @Nullable
      private float[] breach;
      private final CloverMoveDef def;
      private final CloverNoelleEffects.Phase phase;
      private final int ownerId;
      private final long seed;
      private final boolean nest;
      private final double wear;
      @Nullable
      private Vec3 ring;
      private boolean hostileWindup;
      @Nullable
      private Vec3 contactNormal;
      private boolean showContactSkin;

      @Nullable
      @Override
      public float[] cut() {
         return this.breach;
      }

      Surface(CloverMoveDef def, CloverNoelleEffects.Phase phase, int ownerId, long seed, double wear) {
         this.def = def;
         this.phase = phase;
         this.ownerId = ownerId;
         this.seed = seed;
         this.wear = wear;
         this.nest = def.id().equals("noelle_sea_dragons_nest");
      }

      @Nullable
      CloverActiveCasts.Cast placed(CloverActiveCasts.Cast cast, ClientLevel level, double age, float partial) {
         if (!(age >= this.def.beat("impact")) && level.getEntity(cast.entityId()) instanceof LivingEntity owner) {
            Vec3 var12 = owner.getPosition(partial);
            if (this.nest) {
               double ground = CloverMoveVfxRenderer.groundAt(var12.x, var12.z, var12.y);
               if (!Double.isFinite(ground)) {
                  return null;
               }

               var12 = new Vec3(var12.x, ground, var12.z);
            } else {
               CloverNoelleStatus s = CloverNoelleStatus.of(owner);
               if (s.shieldStart() != cast.startTick()) {
                  return null;
               }

               Entity target = level.getEntity(s.shieldTarget());
               if (s.shieldEnemy()) {
                  this.hostileWindup = true;
                  Minecraft mc = Minecraft.getInstance();
                  Entity viewer = (Entity)(mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player);
                  if (owner == viewer || this.ring == null) {
                     return null;
                  }

                  var12 = this.ring;
               } else {
                  this.hostileWindup = false;
                  if (target != null) {
                     var12 = target.getPosition(partial);
                  }
               }
            }

            return new CloverActiveCasts.Cast(cast.entityId(), cast.move(), this, cast.startTick(), var12.x, var12.y, var12.z, 180.0F);
         } else {
            return null;
         }
      }

      @Override
      public double scale() {
         if (!this.nest) {
            return 1.0;
         } else {
            CloverNoelleKit.Page page = CloverNoelleKit.page("noelle_sea_dragons_nest");
            return page.radius() / page.drawnRadius();
         }
      }

      boolean drown() {
         return this.phase == CloverNoelleEffects.Phase.DROWN;
      }

      @Override
      public boolean hostileWindup() {
         return this.phase == CloverNoelleEffects.Phase.FORM && this.hostileWindup;
      }

      double wear() {
         return this.wear;
      }

      double shieldShare() {
         return Math.clamp(1.0 - this.wear, 0.0, 1.0);
      }

      @Override
      public SkillBuild skills() {
         if (this.ownerId < 0) {
            return SkillBuild.EMPTY;
         } else {
            SkillBuild cast = ClientSkills.ofCast(this.ownerId, CloverSkills.castId(this.seed));
            return !cast.isEmpty() ? cast : ClientSkills.ofPlayer(this.ownerId);
         }
      }

      @Override
      public CloverMoveCore.Frame frame(String name, double tick) {
         return CloverNoelleEffects.ORIGIN;
      }

      @Override
      public long castSeed() {
         return this.seed & 4294967295L;
      }

      @Override
      public double[][] bookRim(double tick) {
         return new double[0][];
      }

      @Override
      public void evaluate(double age, CloverVfxSource.Sink sink) {
         if (this.phase == CloverNoelleEffects.Phase.HIT) {
            if (sink instanceof CloverMoveVfxRenderer renderer && this.contactNormal != null) {
               renderer.nestContact((int)this.seed, age, this.contactNormal, this.showContactSkin);
            }
         } else {
            double clock = age;
            Predicate<CloverMoveDef.Layer> filter = null;
            if (this.phase == CloverNoelleEffects.Phase.HOLD || this.phase == CloverNoelleEffects.Phase.DROWN) {
               double loop = this.nest ? 32.0 : 36.0;
               double end = this.nest ? 48.0 : 64.0;
               if (age >= end) {
                  clock = loop + (age - loop) % (end - loop);
                  filter = this.nest ? l -> !l.id().startsWith("forming_") && !l.id().startsWith("rising_") : null;
               }
            } else if (this.phase == CloverNoelleEffects.Phase.BURST) {
               clock = age + (this.nest ? this.def.beat("dissipate") : this.def.beat("impact") + 36.0);
            } else if (this.phase == CloverNoelleEffects.Phase.WET) {
               clock = 44.0 + age % 16.0;
               filter = l -> CloverNoelleEffects.DRIPS.contains(l.id());
            }

            List<CloverMoveCore.LayerState> evaluated = CloverMoveCore.evaluate(this.def, clock, this, CloverMoveMotion.forMove(this.def), filter).layers();
            CloverMoveDef.Track[] alphaDrives = !this.nest && this.phase == CloverNoelleEffects.Phase.HOLD
               ? CloverNoelleEffects.shieldAlphaDrives(this.def)
               : null;
            if (alphaDrives != null && alphaDrives.length != 0) {
               double share = this.shieldShare();

               for (int i = 0; i < evaluated.size(); i++) {
                  CloverMoveCore.LayerState st = evaluated.get(i);
                  if (st != null && st.visible()) {
                     CloverMoveDef.Track track = i < alphaDrives.length ? alphaDrives[i] : null;
                     if (track != null && "model".equals(st.kind())) {
                        double alpha = Math.clamp(CloverMoveCore.sampleNum(track, share, 1.0), 0.0, 1.0);
                        double dissolve = CloverMoveCore.round6(1.0 - (1.0 - st.dissolve()) * alpha);
                        CloverMoveCoreVfxSource.model(st, i, sink, dissolve, 1.0);
                     } else {
                        CloverMoveCoreVfxSource.walkOne(st, i, sink);
                     }
                  }
               }
            } else {
               CloverMoveCoreVfxSource.walk(evaluated, sink);
            }
         }
      }
   }
}
