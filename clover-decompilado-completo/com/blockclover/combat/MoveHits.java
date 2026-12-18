package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.ai.FootworkRules;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.hideout.HideoutFightService;
import com.blockclover.combat.magic.BanditMagicData;
import com.blockclover.combat.vault.VaultFightRules;
import com.blockclover.combat.vault.VaultFightService;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverCastTable;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.magic.CloverTargetLift;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.spell.MurmurationSpell;
import com.blockclover.relic.spell.TomePowersServer;
import com.blockclover.relic.spell.TomeReversalRules;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class MoveHits {
   private static final int MAX_ACTIVE = 256;
   private static final Map<String, Optional<CloverMoveDef>> DEFS = new HashMap<>();
   private static final List<MoveHits.Flight> ACTIVE = new ArrayList<>();
   @Nullable
   private static volatile Vec3 lastPath;
   @Nullable
   private static MoveHits.PracticeObserver practiceObserver;
   private static final List<MoveHits.FlightObserver> FLIGHT_OBSERVERS = new CopyOnWriteArrayList<>();

   public static void observeFlightEnd(MoveHits.FlightObserver observer) {
      FLIGHT_OBSERVERS.add(observer);
   }

   static void reportFlightEnd(LivingEntity caster, String moveId, long startTick, boolean hitAnyVictim) {
      for (MoveHits.FlightObserver observer : FLIGHT_OBSERVERS) {
         observer.onFlightEnded(caster, moveId, startTick, hitAnyVictim);
      }
   }

   public static void observePractice(@Nullable MoveHits.PracticeObserver observer) {
      practiceObserver = observer;
   }

   static void reportPractice(ServerPlayer player, String move, String shape, DrillProp prop) {
      if (practiceObserver != null) {
         practiceObserver.hit(player, move, shape, prop, player.level().getGameTime());
      }
   }

   private MoveHits() {
   }

   @Nullable
   public static Vec3 qaLastPath() {
      return lastPath;
   }

   public static void launch(String moveId, LivingEntity caster, CastStartPayload locked, long startTick) {
      List<CombatTable.ShapeRow> rows = CombatTable.get().moves().get(moveId);
      CloverMoveDef def = rows != null && ACTIVE.size() < 256 ? def(moveId) : null;
      if (def != null && caster.level() instanceof ServerLevel level) {
         int var17 = (int)(level.getGameTime() - startTick);
         MoveHits.Flight flight = new MoveHits.Flight(def, caster, level, MoveEnv.of(moveId, locked), startTick, var17 - 1, locked);

         for (CombatTable.ShapeRow row : rows) {
            double from = CombatRules.time(row.from(), def.beats());
            double to = CombatRules.time(row.to(), def.beats());
            if (from <= to) {
               MoveHits.Shape shape = new MoveHits.Shape(
                  row, from, to, new CloverMoveMotion.Context(0.0, to, def, new CloverMoveDef.Params(row.params()), flight.env)
               );
               if (row.params().has("tell") && !TellShape.reaims(row)) {
                  shape.ground = TellShape.spell(row, locked);
               }

               flight.shapes.add(shape);
            } else {
               BlockClover.LOGGER.warn("Combat: move {} has no beat for {} .. {}", new Object[]{moveId, row.from(), row.to()});
            }
         }

         ACTIVE.add(flight);
      }
   }

   @Nullable
   static CloverMoveDef def(String moveId) {
      return DEFS.computeIfAbsent(moveId, id -> {
         try {
            return Optional.of(CloverMoveDef.load(id));
         } catch (IOException var3) {
            CloverMoveDef beats = beatsOnly(id);
            if (beats == null) {
               BlockClover.LOGGER.warn("Combat: move {} is not exported, it deals no damage", id);
            }

            return Optional.ofNullable(beats);
         }
      }).orElse(null);
   }

   @Nullable
   public static CloverMoveDef beatsOnly(String moveId) {
      CloverCastTable.CastRow row = CloverCastTable.get().cast(moveId);
      if (row == null) {
         return null;
      } else {
         JsonObject json = new JsonObject();
         JsonObject beats = new JsonObject();
         row.beats().forEach(beats::addProperty);
         json.addProperty("id", moveId);
         json.addProperty("label", moveId);
         json.add("beats", beats);
         return CloverMoveDef.parse(json);
      }
   }

   static void tick() {
      BanditRockWalls.tick();
      GustPushLandings.tick();
      if (!ACTIVE.isEmpty()) {
         for (MoveHits.Flight f : List.copyOf(ACTIVE)) {
            int now = (int)(f.level.getGameTime() - f.start);
            boolean gone = f.caster.level() != f.level
               || f.caster.isRemoved() && !f.caster.isDeadOrDying()
               || "bandit_frost_patch".equals(f.def.id()) && f.caster.isRemoved();
            if (!gone) {
               CloverStats.recordFlight(f.caster);
            }

            while (!gone && f.tick < now) {
               f.tick++;
               carry(f);
               if (f.landingTarget != null) {
                  checkTornadoLanding(f);
               }

               for (MoveHits.Shape s : f.shapes) {
                  if (!s.ended) {
                     if (s.ground == null && TellShape.reaims(s.row) && f.tick >= s.row.params().get("tell").getAsInt()) {
                        CastStartPayload aim = CloverCastService.waveAim(f.caster, f.locked, f.start, s.row.params().get("tell").getAsInt());
                        s.ground = TellShape.spell(s.row, aim);
                        Tells.show(f.caster, s.ground, (int)(s.from - now), f.def.id());
                     }

                     if (s.ground != null && BanditRockWalls.inPlay() && s.stoppedAt == null && s.row.params().has("wardPath")) {
                        interceptGroundProjectile(f, s, f.tick);
                     }

                     if (!s.ended && (s.ground == null || !cut(f, s, f.tick))) {
                        step(f, s, f.tick);
                     }
                  }
               }
            }

            if (gone || f.landingTarget == null && f.lifted.isEmpty() && f.shapes.stream().allMatch(sx -> sx.ended)) {
               ACTIVE.remove(f);
               if (!gone) {
                  boolean hitAny = f.hits.values().stream().anyMatch(m -> !m.isEmpty());
                  reportFlightEnd(f.caster, f.def.id(), f.start, hitAny);
               }
            }
         }
      }
   }

   private static void step(MoveHits.Flight f, MoveHits.Shape s, int tick) {
      if (!(tick < s.from)) {
         double a = Math.max(s.from, (double)(tick - 1));
         double b = Math.min(s.to, (double)tick);
         if (a <= b) {
            String var7 = s.row.kind();
            switch (var7) {
               case "path":
                  path(f, s, a, b, tick);
                  break;
               case "bind":
                  bind(f, s);
                  break;
               case "line":
               case "cone":
               case "circle":
                  ground(f, s, tick);
                  break;
               default:
                  area(f, s, b, tick);
            }
         }

         if (tick >= s.to || s.row.kind().equals("bind")) {
            s.ended = true;
         }
      }
   }

   private static void path(MoveHits.Flight f, MoveHits.Shape s, double from, double to, int tick) {
      Vec3 a = place(f, s, from);
      Vec3 end = place(f, s, to);
      if (a != null && end != null) {
         BanditRockWalls.Contact wall = BanditRockWalls.contact(f.caster, a, end, s.row.radius(), f.def.id(), f.start);
         Vec3 b = wall == null ? end : wall.centre();
         TomePowersServer.WallContact tomeWall = TomePowersServer.hitWallOnLine(f.caster, a, b, s.row.radius(), s.row.damage() * f.scale);
         if (tomeWall != null) {
            lastPath = tomeWall.at();
            stopPath(f, s, "luck_thunderclap_crumbling_orb".equals(f.def.id()));
         } else {
            lastPath = b;
            String move = f.def.id();
            boolean independent = "luck_thunderclap_crumbling_orb".equals(move);
            ClashContacts.Key key = new ClashContacts.Key(f.caster.getId(), move, f.start, independent ? f.shapes.indexOf(s) : 0);
            double r = s.row.radius();
            Vec3 eye = f.env.world(new double[]{0.0, f.env.feetY() + 1.5, 0.0});
            List<LivingEntity> bodies = f.level.getEntitiesOfClass(LivingEntity.class, new AABB(a, b).inflate(r));
            ServerPlayer player = f.caster instanceof ServerPlayer p ? p : null;
            QuestTargets.PathContact first = player != null && s.row.stops() ? QuestTargets.firstPathContact(player, a, b, r) : null;
            Vec3 flightEnd = first == null ? b : first.point();
            if (s.row.stops() && (first != null || SpellCancel.missilesInPlay(f.caster))) {
               double stop = 1.0;

               for (LivingEntity body : bodies) {
                  if (Combat.canHarm(f.caster, body) && (clear(f.level, eye, body) || f.exact && clear(f.level, a, body))) {
                     stop = Math.min(stop, HitShapes.firstSweep(a, b, r, body.getBoundingBox()));
                  }
               }

               Vec3 bodyEnd = a.lerp(b, stop);
               if (a.distanceToSqr(bodyEnd) < a.distanceToSqr(flightEnd)) {
                  flightEnd = bodyEnd;
                  first = null;
               }
            }

            if (CloverNoelleCombat.intercept(f.caster, a, flightEnd, "spell", key) != null) {
               stopPath(f, s, independent);
            } else {
               boolean projectile = move.equals("hage_three_leaf_mana_bolt")
                  || "yuno_swift_white_hawk".equals(move)
                  || independent
                  || "magna_exploding_fireball".equals(move);
               SpellCancel.Contact intercepted = projectile
                  ? SpellCancel.missile(f.caster, key, a, flightEnd, r, s.row.damage() * f.scale, a.distanceTo(b), true)
                  : SpellCancel.field(f.caster, key, a, flightEnd, r, false, true);
               if (intercepted != null) {
                  stopPath(f, s, independent);
               } else {
                  Vec3 plantEnd = first == null ? b : flightEnd;
                  if (CloverMimosaCombat.spellPlants(
                        f.caster,
                        a,
                        box -> HitShapes.swept(a, plantEnd, r, box),
                        s.row.damage() * f.scale,
                        s.plants,
                        tick,
                        s.row.every(),
                        s.row.stops(),
                        f.def.id(),
                        f.start
                     )
                     && s.row.stops()) {
                     s.ended = true;
                  } else if (player != null && first != null) {
                     hitProp(f, s.row, player, first.prop(), tick);
                     s.ended = true;
                  } else {
                     if (player != null && !s.row.stops()) {
                        double assisted = QuestTargets.personalReach(r);

                        for (DrillProp prop : QuestTargets.candidates(player, new AABB(a, b).inflate(assisted))) {
                           double radius = QuestTargets.airborneDrill(prop) ? assisted : r;
                           if (HitShapes.swept(a, b, radius, prop.getBoundingBox()) && prop.visibleFrom(player, a)) {
                              hitProp(f, s.row, player, prop, tick);
                           }
                        }
                     }

                     for (LivingEntity e : bodies) {
                        if (HitShapes.swept(a, b, r, e.getBoundingBox())
                           && (clear(f.level, eye, e) || f.exact && clear(f.level, a, e))
                           && hit(f, s.row, e, tick, null)
                           && s.row.stops()) {
                           s.ended = true;
                           return;
                        }
                     }

                     if (wall != null && BanditRockWalls.absorb(wall, s.row.damage() * f.scale, false)) {
                        stopPath(f, s, independent);
                     }
                  }
               }
            }
         }
      }
   }

   private static void stopPath(MoveHits.Flight flight, MoveHits.Shape path, boolean independent) {
      if (independent) {
         path.ended = true;
      } else {
         flight.shapes.forEach(shape -> shape.ended = true);
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            flight.caster, CastAimPayload.cancel(flight.caster.getId(), flight.start), new CustomPacketPayload[0]
         );
      }
   }

   private static boolean cut(MoveHits.Flight f, MoveHits.Shape s, int tick) {
      Vec3[] piece = s.ground.piece(s.row, f.locked, s.from, tick);
      if (piece == null) {
         return false;
      } else {
         boolean missile = s.row.params().get("cut").getAsString().equals("missile");
         ClashContacts.Key key = new ClashContacts.Key(f.caster.getId(), f.def.id(), f.start, f.shapes.indexOf(s));
         double r = s.ground.pieceRadius();
         if ((
               missile
                  ? SpellCancel.missile(f.caster, key, piece[0], piece[1], r, s.row.damage() * f.scale, piece[0].distanceTo(piece[1]), true)
                  : SpellCancel.field(f.caster, key, piece[0], piece[1], r, false, true)
            )
            == null) {
            return false;
         } else {
            s.ended = true;
            return true;
         }
      }
   }

   private static void interceptGroundProjectile(MoveHits.Flight f, MoveHits.Shape s, int tick) {
      double travel = f.def.beat("travel");
      if (!(tick < travel) && !(tick > s.from)) {
         String path = s.row.params().get("wardPath").getAsString();
         double[] a = f.motion.path(path, Math.max(travel, (double)(tick - 1)), s.context);
         double[] b = f.motion.path(path, tick, s.context);
         if (a != null && b != null) {
            double radius = s.row.params().get("wardRadius").getAsDouble();
            BanditRockWalls.Contact wall = BanditRockWalls.contact(f.caster, f.env.world(a), f.env.world(b), radius, f.def.id(), f.start);
            if (wall != null && BanditRockWalls.absorb(wall, s.row.damage() * f.scale, false)) {
               s.stoppedAt = wall.centre();
               if (!s.row.kind().equals("line")) {
                  s.ended = true;
               }

               PacketDistributor.sendToPlayersTrackingEntityAndSelf(f.caster, CastAimPayload.cancel(f.caster.getId(), f.start), new CustomPacketPayload[0]);
            }
         }
      }
   }

   private static void ground(MoveHits.Flight f, MoveHits.Shape s, int tick) {
      TellShape ground = s.ground;
      if (ground != null) {
         Vec3 from = ground.origin().add(0.0, TellShape.contactHeight(s.row), 0.0);
         boolean revInPlay = TomePowersServer.reversalInPlay();
         boolean murInPlay = MurmurationSpell.orbitInPlay();
         boolean checkLine = ground.kind() == TellShape.Kind.LINE
            && (BanditRockWalls.inPlay() || TomePowersServer.confinementInPlay() || revInPlay || murInPlay || s.stoppedAt != null);
         Vec3 direction = checkLine ? FootworkRules.direction(ground.yaw()) : Vec3.ZERO;
         BanditRockWalls.Contact wall = null;
         TomePowersServer.WallContact tomeWall = null;
         if (checkLine && s.stoppedAt == null) {
            double traced = 0.0;
            if (s.row.params().has("wardPath")) {
               String path = s.row.params().get("wardPath").getAsString();
               double[] last = f.motion.path(path, s.from, s.context);
               if (last != null) {
                  traced = Math.clamp(f.env.world(last).subtract(from).dot(direction), 0.0, ground.length());
               }
            }

            if (traced < ground.length()) {
               Vec3 lineStart = from.add(direction.scale(traced));
               Vec3 lineEnd = from.add(direction.scale(ground.length()));
               wall = BanditRockWalls.contact(f.caster, lineStart, lineEnd, ground.radius(), f.def.id(), f.start);
               Vec3 wallEnd = wall == null ? lineEnd : wall.centre();
               tomeWall = TomePowersServer.hitWallOnLine(f.caster, lineStart, wallEnd, ground.radius(), s.row.damage() * f.scale);
               if (tomeWall != null) {
                  wall = null;
               }
            }
         }

         Vec3 stop = tomeWall != null ? tomeWall.at() : (wall == null ? s.stoppedAt : wall.centre());
         if (checkLine && (revInPlay || murInPlay)) {
            String cutParam = s.row.params().has("cut") ? s.row.params().get("cut").getAsString() : null;
            if (TomeReversalRules.isCatchableMagicLane(f.def.id(), cutParam)) {
               Vec3 laneEnd = from.add(direction.scale(ground.length()));
               double cutShare = stop != null && !(ground.length() <= 1.0E-6)
                  ? Math.clamp(stop.subtract(from).dot(direction) / ground.length(), 0.0, 1.0)
                  : 1.0;
               Vec3 caughtAt = null;
               if (revInPlay) {
                  TomePowersServer.SwallowResult swallowed = TomePowersServer.trySwallowLane(
                     f.caster, f.def.id(), from, laneEnd, ground.radius(), s.row.damage() * f.scale, cutShare
                  );
                  if (swallowed != null) {
                     caughtAt = swallowed.at();
                  }
               }

               if (caughtAt == null && murInPlay) {
                  MurmurationSpell.SwallowResult batSwallowed = MurmurationSpell.trySwallowLane(f.caster, f.def.id(), from, laneEnd, ground.radius(), cutShare);
                  if (batSwallowed != null) {
                     caughtAt = batSwallowed.at();
                  }
               }

               if (caughtAt != null) {
                  stop = caughtAt;
                  wall = null;
                  s.ended = true;
               }
            }
         }

         if (ground.kind() != TellShape.Kind.LINE && TomePowersServer.confinementInPlay()) {
            double areaRadius = ground.kind() == TellShape.Kind.CIRCLE ? ground.radius() : ground.length();
            TomePowersServer.hitWallArea(f.caster, ground.origin(), areaRadius, s.row.damage() * f.scale);
         }

         double lastContact = stop == null
            ? Double.POSITIVE_INFINITY
            : stop.subtract(from).dot(direction) + (s.stoppedAt == null ? ground.radius() : s.row.params().get("wardRadius").getAsDouble());
         double radius = ground.length() + ground.radius() + 1.0;
         AABB reach = new AABB(ground.origin(), ground.origin()).inflate(radius, 2.5, radius);

         for (LivingEntity victim : f.level.getEntitiesOfClass(LivingEntity.class, reach)) {
            AABB body = victim.getBoundingBox();
            if (stop != null) {
               double front = body.getCenter().subtract(from).dot(direction)
                  - (Math.abs(direction.x) * body.getXsize() + Math.abs(direction.z) * body.getZsize()) * 0.5;
               if (front > lastContact) {
                  continue;
               }
            }

            if (ground.hits(s.row, body) && clear(f.level, from, victim)) {
               hit(f, s.row, victim, tick, ground.origin());
            }
         }

         if (wall != null && BanditRockWalls.absorb(wall, s.row.damage() * f.scale, false)) {
            s.ended = true;
         }
      }
   }

   private static void area(MoveHits.Flight f, MoveHits.Shape s, double at, int tick) {
      CombatTable.ShapeRow row = s.row;
      Vec3 c = place(f, s, at);
      if (c != null) {
         c = c.add(0.0, row.base(), 0.0);
         if (CloverNoelleCombat.intercept(f.caster, f.caster.getEyePosition(), c.add(0.0, 0.6, 0.0), "spell") != null) {
            s.ended = true;
         } else {
            boolean column = row.kind().equals("column");
            double wide = row.radius() + row.slope() + row.flare();
            double height = row.rise() <= 0 ? row.height() : row.height() * Math.min(1.0, (at - s.from + 1.0) / row.rise());
            AABB reach = column ? new AABB(c.x - wide, c.y - 0.5, c.z - wide, c.x + wide, c.y + height, c.z + wide) : new AABB(c, c).inflate(wide);
            Vec3 heart = column ? c.add(0.0, Math.min(1.2, height * 0.5), 0.0) : c;
            ClashContacts.Key areaKey = new ClashContacts.Key(f.caster.getId(), f.def.id(), f.start, f.shapes.indexOf(s));
            if (SpellCancel.field(f.caster, areaKey, f.caster.getEyePosition(), heart, Math.min(row.radius() + row.slope(), 1.6), true, true) != null) {
               s.ended = true;
            } else {
               if (TomePowersServer.confinementInPlay()) {
                  TomePowersServer.hitWallArea(f.caster, c, wide, row.damage() * f.scale);
               }

               Predicate<AABB> touches = boxx -> column
                  ? HitShapes.column(c, row.radius(), row.slope(), row.flare(), height, row.height(), boxx)
                  : HitShapes.sphere(c, row.radius(), boxx);
               if (f.caster instanceof ServerPlayer player) {
                  double assisted = QuestTargets.personalReach(row.radius() + row.slope());
                  AABB search = reach.minmax(new AABB(c, c).inflate(assisted));

                  for (DrillProp prop : QuestTargets.candidates(player, search)) {
                     AABB box = prop.getBoundingBox();
                     if ((touches.test(box) || QuestTargets.airborneDrill(prop) && HitShapes.sphere(c, assisted, box)) && prop.visibleFrom(player, heart)) {
                        hitProp(f, row, player, prop, tick);
                     }
                  }
               }

               CloverMimosaCombat.spellPlants(f.caster, heart, touches, row.damage() * f.scale, s.plants, tick, row.every(), false, f.def.id(), f.start);

               for (LivingEntity e : f.level.getEntitiesOfClass(LivingEntity.class, reach)) {
                  AABB box = e.getBoundingBox();
                  if (touches.test(box) && clear(f.level, heart, e)) {
                     hit(f, row, e, tick, c);
                  }
               }
            }
         }
      }
   }

   private static void hitProp(MoveHits.Flight f, CombatTable.ShapeRow row, ServerPlayer player, DrillProp prop, int tick) {
      Map<UUID, Integer> seen = f.hits.computeIfAbsent(row.hit(), ignored -> new HashMap<>());
      Integer last = seen.get(prop.getUUID());
      if (last == null || row.every() > 0 && tick - last >= row.every()) {
         if (QuestTargets.onSpellContact(player, prop)) {
            seen.put(prop.getUUID(), tick);
            reportPractice(player, f.def.id(), row.kind(), prop);
         }
      }
   }

   private static void bind(MoveHits.Flight f, MoveHits.Shape s) {
      boolean rope = "bandit_flame_rope".equals(f.def.id());
      LivingEntity struck = rope ? f.ropeTarget : null;
      if (!rope || struck != null) {
         Vec3 c = struck != null ? struck.position() : place(f, s, s.from);
         if (c != null) {
            ClashContacts.Key bindKey = new ClashContacts.Key(f.caster.getId(), f.def.id(), f.start, f.shapes.indexOf(s));
            if (SpellCancel.field(f.caster, bindKey, f.caster.getEyePosition(), c.add(0.0, 1.0, 0.0), s.row.radius(), false, true) != null) {
               s.ended = true;
            } else {
               for (LivingEntity e : f.level.getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(s.row.radius() + 1.0, 2.5, s.row.radius() + 1.0))) {
                  if ((!rope || e == struck)
                     && Combat.canHarm(f.caster, e)
                     && clear(f.level, c.add(0.0, 1.0, 0.0), e)
                     && CloverNoelleCombat.intercept(f.caster, f.caster.getEyePosition(), e.getBoundingBox().getCenter(), "spell") == null
                     && Binds.bind(f.caster, e, c, s.row.radius(), s.row.bind(), false)
                     && rope) {
                     f.caster.setData(CloverCombat.BIND, new FighterBindView(e.getId(), f.start));
                     return;
                  }
               }
            }
         }
      }
   }

   @Nullable
   private static Vec3 place(MoveHits.Flight f, MoveHits.Shape s, double tick) {
      String at = s.row.at();
      if (!at.startsWith("path:")) {
         return f.env.at(at);
      } else {
         try {
            double[] p = f.motion.path(at.substring(5), tick, s.context);
            return p == null ? null : f.env.world(p);
         } catch (IllegalArgumentException var8) {
            double k = s.to <= s.from ? 1.0 : (tick - s.from) / (s.to - s.from);
            return s.row.kind().equals("path") ? f.env.at("hand").lerp(f.env.at("target"), k) : f.env.at("target_feet");
         }
      }
   }

   private static boolean hit(MoveHits.Flight f, CombatTable.ShapeRow row, LivingEntity victim, int tick, @Nullable Vec3 from) {
      Map<UUID, Integer> seen = f.hits.computeIfAbsent(row.hit(), id -> new HashMap<>());
      Integer last = seen.get(victim.getUUID());
      if ((last == null || row.every() > 0 && tick - last >= row.every()) && Combat.canHarm(f.caster, victim)) {
         seen.put(victim.getUUID(), tick);
         float healthBefore = victim.getHealth() + victim.getAbsorptionAmount();
         long guards = f.sparContact == null && !f.gustPush ? 0L : CombatState.guardedBlows(victim);
         if (Combat.strike(
            f.caster,
            victim,
            new Strike(row.damage() * f.scale, row.stun(), row.knockback(), Strike.Kind.MOVE, 0.0, from, row.poise(), row.breaksGuard()),
            f.def.id(),
            f.start,
            row.kind().equals("path") || row.params().has("wardPath")
         )) {
            if (row.lift() > 0) {
               lift(f, row, victim, tick);
            }

            if (healthBefore > victim.getHealth() + victim.getAbsorptionAmount()) {
               slow(row, victim);
               vaultStatus(f, row, victim);
               HideoutFightService.applyStatus(f.caster, victim, row.params(), f.def.id());
               if ("bandit_flame_rope".equals(f.def.id())) {
                  Vec3 aim = f.env.at("target_feet");
                  if (f.ropeTarget == null || victim.distanceToSqr(aim) < f.ropeTarget.distanceToSqr(aim)) {
                     f.ropeTarget = victim;
                  }
               }
            } else if (row.damage() <= 0.0F) {
               HideoutFightService.applyStatus(f.caster, victim, row.params(), f.def.id());
            }

            if (f.sparContact != null
               && !f.soundedSparHit
               && guards == CombatState.guardedBlows(victim)
               && healthBefore > victim.getHealth() + victim.getAbsorptionAmount()) {
               f.soundedSparHit = true;
               NpcSpellContacts.play(f.caster, victim, f.sparContact.sound(), f.sparContact.gain());
               if ("yuno_towering_tornado".equals(f.def.id()) && f.lifted.containsKey(victim)) {
                  f.landingTarget = victim;
               }
            }

            if (f.gustPush) {
               if (guards == CombatState.guardedBlows(victim) && healthBefore > victim.getHealth() + victim.getAbsorptionAmount()) {
                  GustPushLandings.hit(f.caster, victim);
               }
            } else if (f.banditScore) {
               if (!f.soundedBanditHit && healthBefore > victim.getHealth() + victim.getAbsorptionAmount()) {
                  f.soundedBanditHit = true;
                  CloverMoveSounds.contact(f.caster, f.def.id(), victim.getBoundingBox().getCenter());
               }
            } else if (row.params().has("tell")) {
               CloverMoveSounds.contact(f.caster, f.def.id(), victim.getBoundingBox().getCenter());
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static void slow(CombatTable.ShapeRow row, LivingEntity victim) {
      if (row.params().has("slow") && row.params().get("slow").isJsonArray()) {
         JsonArray slow = row.params().getAsJsonArray("slow");
         victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, slow.get(0).getAsInt(), slow.size() > 1 ? slow.get(1).getAsInt() : 0));
      }
   }

   private static void vaultStatus(MoveHits.Flight f, CombatTable.ShapeRow row, LivingEntity victim) {
      JsonObject params = row.params();
      boolean hasVault = params.has("drain") || params.has("pull") || params.has("root") || params.has("confine");
      if (hasVault && RelicSwitch.on(f.level.getServer())) {
         long now = f.level.getGameTime();
         if (params.has("drain") && victim instanceof ServerPlayer player) {
            CloverMana.drain(player, params.get("drain").getAsDouble());
         }

         boolean hold = params.has("pull") || params.has("root") || params.has("confine");
         if (hold && VaultFightService.controlAllowed(f.caster.getUUID(), victim.getUUID(), now)) {
            if (params.has("pull") && params.get("pull").isJsonArray()) {
               JsonArray pull = params.getAsJsonArray("pull");
               double stop = pull.get(0).getAsDouble();
               Vec3 d = victim.position().subtract(f.caster.position()).multiply(1.0, 0.0, 1.0);
               double len = d.length();
               if (len > stop) {
                  Vec3 to = f.caster.position().add(d.scale(stop / len));
                  victim.setPos(to.x, victim.getY(), to.z);
               }

               int root = pull.get(1).getAsInt();
               if (root > 0) {
                  Binds.bind(f.caster, victim, victim.position(), 1.0, root, false);
               }

               VaultFightService.markControlEnd(f.caster.getUUID(), victim.getUUID(), now + Math.max(root, 12));
            }

            if (params.has("root")) {
               int ticks = params.get("root").getAsInt();
               if (ticks > 0 && Binds.bind(f.caster, victim, victim.position(), 1.0, ticks, false)) {
                  VaultFightService.markControlEnd(f.caster.getUUID(), victim.getUUID(), now + ticks);
               }
            }

            if (params.has("confine") && params.get("confine").isJsonArray()) {
               JsonArray c = params.getAsJsonArray("confine");
               double radius = c.get(0).getAsDouble();
               int inside = c.get(1).getAsInt();
               int outside = c.get(2).getAsInt();
               int players = Math.max(
                  1, f.level.getEntitiesOfClass(ServerPlayer.class, victim.getBoundingBox().inflate(32.0), p -> p.isAlive() && !p.isSpectator()).size()
               );
               int ticks = VaultFightRules.holdTicks(VaultFightRules.casterStepsIn(players), inside, outside);
               VaultFightService.markConfined(f.caster.getUUID(), victim.getUUID(), victim.position(), radius, ticks, now);
            }
         }
      }
   }

   private static void checkTornadoLanding(MoveHits.Flight f) {
      LivingEntity target = f.landingTarget;
      if (target.isAlive() && target.level() == f.level && !target.isInWater() && !(f.tick > f.lift.to() + 200.0)) {
         if (!target.onGround()) {
            f.wasAirborne = true;
         } else if (f.wasAirborne && !f.lifted.containsKey(target)) {
            NpcSpellContacts.play(f.caster, target, "yuno/tornado_npc_body_land", 1.0F);
            f.landingTarget = null;
         }
      } else {
         f.landingTarget = null;
      }
   }

   private static void lift(MoveHits.Flight f, CombatTable.ShapeRow row, LivingEntity victim, int tick) {
      CombatState state = CombatState.of(victim);
      long now = HitStun.now(victim);
      if (f.lift != null
         && !(tick >= f.lift.to())
         && victim.isAlive()
         && now >= state.liftFreeUntil
         && state.clock.guardedAt != now
         && !state.clock.armoured(now)) {
         double until = victim instanceof Player ? Math.min(f.lift.to(), (double)(tick + row.lift())) : f.lift.to();
         f.lifted.put(victim, new MoveHits.Carried(until, victim.position(), f.env.world(f.lift.pos(tick))));
         state.liftFreeUntil = now + (long)(until - tick) + CombatTable.get().bind().immune();
      }
   }

   private static void carry(MoveHits.Flight f) {
      f.lifted.entrySet().removeIf(entry -> {
         LivingEntity e = entry.getKey();
         if (e.isAlive() && e.level() == f.level && !HitStun.armoured(e)) {
            MoveHits.Carried carried = entry.getValue();
            boolean end = f.tick >= carried.until;
            if ("yuno_towering_tornado".equals(f.def.id())) {
               Vec3 wanted = carried.feet.add(f.env.world(f.lift.pos(Math.min((double)f.tick, carried.until))).subtract(carried.curveAtCapture));
               Vec3 delta = wanted.subtract(e.position());
               if (delta.lengthSqr() > 9.0) {
                  return true;
               }

               e.move(MoverType.SELF, delta);
               if (e instanceof ServerPlayer p && delta.lengthSqr() > 4.0E-4) {
                  p.connection.teleport(new PositionMoveRotation(e.position(), Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.X_ROT, Relative.Y_ROT));
               }

               if (!end) {
                  e.setDeltaMovement(Vec3.ZERO);
                  e.resetFallDistance();
                  return false;
               }
            }

            double[] v = f.lift.release();
            if (!end) {
               double[] a = f.lift.pos(f.tick);
               double[] b = f.lift.pos(f.tick + 1);
               v = new double[]{b[0] - a[0], b[1] - a[1], b[2] - a[2]};
            }

            e.setDeltaMovement(f.env.world(v).subtract(f.env.world(new double[3])));
            e.hurtMarked = true;
            e.resetFallDistance();
            return end;
         } else {
            return true;
         }
      });
   }

   private static boolean clear(ServerLevel level, Vec3 from, LivingEntity victim) {
      return sees(level, from, victim.getBoundingBox().getCenter(), victim) || sees(level, from, victim.getEyePosition(), victim);
   }

   private static boolean sees(ServerLevel level, Vec3 from, Vec3 to, LivingEntity victim) {
      return SpellClip.clear(level, from, to, victim);
   }

   static void cancelWard(LivingEntity caster, String move) {
      ACTIVE.removeIf(f -> f.caster == caster && f.def.id().equals(move));
   }

   static void clear() {
      BanditRockWalls.clear();
      GustPushLandings.clear();
      ACTIVE.clear();
      practiceObserver = null;
   }

   private record Carried(double until, Vec3 feet, Vec3 curveAtCapture) {
   }

   private static final class Flight {
      final CloverMoveDef def;
      final CloverMoveMotion motion;
      final LivingEntity caster;
      final ServerLevel level;
      final MoveEnv env;
      final long start;
      final CastStartPayload locked;
      final float scale;
      final boolean exact;
      final boolean banditScore;
      final boolean gustPush;
      @Nullable
      LivingEntity ropeTarget;
      boolean soundedBanditHit;
      @Nullable
      final NpcSpellContacts.Cue sparContact;
      boolean soundedSparHit;
      @Nullable
      LivingEntity landingTarget;
      boolean wasAirborne;
      final List<MoveHits.Shape> shapes = new ArrayList<>();
      final Map<String, Map<UUID, Integer>> hits = new HashMap<>();
      @Nullable
      final CloverTargetLift lift;
      final Map<LivingEntity, MoveHits.Carried> lifted = new HashMap<>();
      int tick;

      Flight(CloverMoveDef def, LivingEntity caster, ServerLevel level, MoveEnv env, long start, int tick, CastStartPayload locked) {
         this.def = def;
         this.banditScore = CloverMoveSounds.usesBanditScore(caster, def.id());
         String kit = Combat.claimOf(caster).kit();
         this.gustPush = "mage_gust_push".equals(def.id()) && ("road_mage_gale".equals(kit) || "hage_camp_gale".equals(kit));
         this.sparContact = NpcSpellContacts.forCast(Combat.claimOf(caster).kit(), def.id());
         this.motion = CloverMoveMotion.forMove(def);
         this.lift = CloverTargetLift.of(def);
         this.caster = caster;
         this.level = level;
         this.env = env;
         this.exact = env.core() != null && env.core().aimPoint();
         this.start = start;
         this.locked = locked;
         this.scale = (float)(Combat.moveScale(caster) * BanditMagicData.get().damageScale(kit, def.id()));
         this.tick = tick;
      }
   }

   @FunctionalInterface
   public interface FlightObserver {
      void onFlightEnded(LivingEntity var1, String var2, long var3, boolean var5);
   }

   @FunctionalInterface
   public interface PracticeObserver {
      void hit(ServerPlayer var1, String var2, String var3, DrillProp var4, long var5);
   }

   private static final class Shape {
      final CombatTable.ShapeRow row;
      final double from;
      final double to;
      final CloverMoveMotion.Context context;
      final Map<CloverMimosaCombat.PlantKey, Integer> plants = new HashMap<>();
      @Nullable
      TellShape ground;
      @Nullable
      Vec3 stoppedAt;
      boolean ended;

      Shape(CombatTable.ShapeRow row, double from, double to, CloverMoveMotion.Context context) {
         this.row = row;
         this.from = from;
         this.to = to;
         this.context = context;
      }
   }
}
