package com.blockclover.quest.site;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.HitShapes;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageWorld;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class Drills {
   static final double NEAR = 48.0;
   private static final String YARD = "yard";
   private static final int HIT_COOLDOWN = 8;
   private static final Identifier CARRY = BlockClover.id("log_carry");
   private static final Map<UUID, Drills.Session> SESSIONS = new HashMap<>();
   private static final Map<String, DrillProp> YARD_PROPS = new HashMap<>();
   private static final Set<String> GROUND_BOOKS = Set.of("mimosa", "lotus", "heath", "luck");

   private Drills() {
   }

   public static Set<String> wanted(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      return state != null && data != null && state.started ? YardTargetProgress.active(data, state) : Set.of();
   }

   static boolean handsCount(ServerPlayer player) {
      CloverGrimoires.Book equipped = CloverPlayerGrimoire.equipped(player);
      if (equipped == null) {
         for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getItem() instanceof CloverGrimoireItem book
               && !book.book().id().equals("asta")
               && CloverPages.move(player, book.book()) != null) {
               return false;
            }
         }

         return true;
      } else {
         return equipped.id().equals("asta") || CloverPages.move(player, equipped) == null;
      }
   }

   private static boolean groundBook(ServerPlayer player) {
      CloverGrimoires.Book equipped = CloverPlayerGrimoire.equipped(player);
      if (equipped != null) {
         return GROUND_BOOKS.contains(equipped.id());
      } else {
         for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getItem() instanceof CloverGrimoireItem book && GROUND_BOOKS.contains(book.book().id())) {
               return true;
            }
         }

         return false;
      }
   }

   static void tick(ServerPlayer player) {
      Set<String> wanted = wanted(player);
      Drills.Session s = SESSIONS.computeIfAbsent(player.getUUID(), id -> new Drills.Session());
      own(player, s, "scare_crows", "f_s1", wanted.contains("scare_crows"));
      own(player, s, "mana_storm", "yard", wanted.contains("mana_storm"));

      for (DrillProp crow : List.copyOf(s.own.getOrDefault("scare_crows", Map.of()).values())) {
         if (!crow.isRemoved() && !crow.spent() && crow.distanceTo(player) < 4.0F) {
            struck(player, crow, Drills.Contact.HAND);
         }
      }
   }

   static void tickYard(ServerPlayer player, boolean story) {
      ServerLevel level = player.level();
      Vec3 c = SiteGround.place(level, "yard");
      if (c != null && !(c.distanceToSqr(player.position()) >= 2304.0)) {
         for (int i = 0; i < 4; i++) {
            shared(level, DrillProp.Kind.DUMMY, i, spot("dummy_" + (i + 1), c.add(-6 + 4 * (i % 2), 0.0, 3 + 4 * (i / 2))), null);
         }

         if (story) {
            for (int i = 0; i < 5; i++) {
               shared(level, DrillProp.Kind.TARGET, i, spot("cast_" + (i + 1), c.add(14.0, 1.0, -8 + 2 * i)).add(-0.5, 0.0, 0.0), 90.0F);
            }

            for (int i = 0; i < 3; i++) {
               shared(level, DrillProp.Kind.SWING, i, spot("swing_" + (i + 1), c.add(14.0, 2.0, 5 + 2 * i)).add(0.0, 1.0, 0.0), 90.0F);
            }

            shared(level, DrillProp.Kind.LOG, 0, spot("log_pickup", c.add(0.0, 0.0, 8.0)), 90.0F);
         }
      }
   }

   private static Vec3 spot(String anchor, Vec3 fallback) {
      Vec3 at = SiteGround.anchor("yard", anchor);
      return at == null ? fallback : at;
   }

   private static void shared(ServerLevel level, DrillProp.Kind kind, int spot, Vec3 at, @Nullable Float yaw) {
      DrillProp prop = YARD_PROPS.get(kind.id + spot);
      if ((prop == null || prop.isRemoved() || prop.level() != level) && level.isPositionEntityTicking(BlockPos.containing(at))) {
         YARD_PROPS.put(kind.id + spot, spawn(level, kind, spot, at, yaw == null ? (spot % 2 == 0 ? -90 : 90) : yaw, null));
      }
   }

   private static DrillProp spawn(ServerLevel level, DrillProp.Kind kind, int spot, Vec3 at, float yaw, @Nullable UUID owner) {
      DrillProp prop = new DrillProp((EntityType<? extends DrillProp>)QuestSites.PROPS.get(kind).get(), level);
      prop.setSpot(spot);
      prop.setOwner(owner);
      prop.snapTo(at.x, at.y, at.z, yaw, 0.0F);
      level.addFreshEntity(prop);
      return prop;
   }

   private static void own(ServerPlayer player, Drills.Session s, String drill, String place, boolean asked) {
      Map<Integer, DrillProp> props = s.own.computeIfAbsent(drill, d -> new HashMap<>());
      ServerLevel level = player.level();
      Vec3 c = asked ? SiteGround.place(level, place) : null;
      QuestState state = QuestService.state(player);
      Map<Integer, Integer> done = state == null ? Map.of() : state.drillHits.getOrDefault(drill, Map.of());
      DrillRules.Spec spec = DrillRules.SPECS.get(drill);
      props.entrySet().removeIf(e -> {
         DrillProp prop = e.getValue();
         boolean keep = !prop.isRemoved() && (prop.spent() || asked && !done.containsKey(e.getKey()) && prop.level() == level);
         if (!keep && !prop.isRemoved()) {
            prop.discard();
         }

         return !keep;
      });
      if (c != null) {
         boolean hands = drill.equals("mana_storm") && (handsCount(player) || groundBook(player));

         for (int i = 0; i < spec.spots(); i++) {
            Vec3 at = !done.containsKey(i) && !props.containsKey(i) ? ownSpot(level, drill, c, i, hands) : null;
            if (at != null && at.distanceToSqr(player.position()) < 2304.0 && level.isPositionEntityTicking(BlockPos.containing(at))) {
               DrillProp.Kind kind = drill.equals("scare_crows") ? DrillProp.Kind.CROW : DrillProp.Kind.MOTE;
               props.put(i, spawn(level, kind, i, at, 73 * i, player.getUUID()));
            }
         }
      }
   }

   @Nullable
   private static Vec3 ownSpot(ServerLevel level, String drill, Vec3 c, int i, boolean hands) {
      double turn = (Math.PI * 2) * i / 5.0;
      byte var8 = -1;
      switch (drill.hashCode()) {
         case 1374778049:
            if (drill.equals("scare_crows")) {
               var8 = 0;
            }
         default:
            return switch (var8) {
               case 0 -> SiteGround.near(level, c.add(9.0 * Math.cos(turn), 0.0, 9.0 * Math.sin(turn)));
               default -> c.add(7.0 * Math.cos(turn), hands ? 0.8 : 4 + i % 3, 7.0 * Math.sin(turn));
            };
      }
   }

   @Nullable
   public static Vec3 guide(ServerPlayer player, String drill) {
      Drills.Session s = SESSIONS.get(player.getUUID());

      return switch (drill) {
         case "hill_loop" -> {
            Vec3 top = SiteGround.place(player.level(), "overlook");
            yield top == null ? null : SiteGround.firm(player.level(), top);
         }
         case "log_carry" -> SiteGround.anchor("yard", s != null && s.carried != null ? "log_drop" : "log_pickup");
         case "dummies" -> SiteGround.anchor("yard", "trainer_dummies");
         case "moving_target" -> SiteGround.anchor("yard", "swing_stand");
         case "cast_targets" -> {
            Vec3 sill = SiteGround.anchor("yard", "cast_stand");
            yield sill == null ? null : SiteGround.near(player.level(), sill.add(11.0, 0.0, 0.0), 2);
         }
         case "mana_rest", "cast_range" -> {
            Vec3 sill = SiteGround.anchor("yard", "cast_stand");
            yield sill == null ? null : sill.add(5.0, 0.0, 0.0);
         }
         case "scare_crows" -> s == null
            ? null
            : (Vec3)s.own
               .getOrDefault(drill, Map.of())
               .values()
               .stream()
               .filter(p -> !p.isRemoved() && !p.spent())
               .min(Comparator.comparingDouble(p -> p.distanceToSqr(player)))
               .map(Entity::position)
               .orElse(null);
         default -> null;
      };
   }

   static boolean struck(ServerPlayer player, DrillProp prop, Drills.Contact contact) {
      if (CloverTaskLock.sceneActive(player)) {
         return false;
      } else {
         QuestState state = QuestService.state(player);
         boolean story = state != null && state.started;
         if ((story || prop.kind() == DrillProp.Kind.DUMMY)
            && player.isAlive()
            && !player.isSpectator()
            && !prop.isRemoved()
            && !prop.spent()
            && prop.level() == player.level()
            && (prop.owner() == null || prop.owner().equals(player.getUUID()))) {
            Drills.Session s = SESSIONS.computeIfAbsent(player.getUUID(), id -> new Drills.Session());
            long now = player.level().getGameTime();
            if (s.contactTick != now) {
               s.contactTick = now;
               s.wantedAtContact = wanted(player);
               s.completedThisTick.clear();
            }

            if (prop.kind() == DrillProp.Kind.LOG && !DrillRules.canLiftLog(story, s.wantedAtContact.contains("log_carry"), carrying(player))) {
               return false;
            } else {
               Drills.Spot key = new Drills.Spot(prop.kind(), prop.spot());
               Long last = s.lastHit.get(key);
               int cooldown = DrillRules.hitCooldown(prop.kind() == DrillProp.Kind.DUMMY, contact == Drills.Contact.HAND);
               if (last != null && now - last < cooldown) {
                  return false;
               } else {
                  s.lastHit.values().removeIf(atx -> now - atx >= 8L);
                  s.lastHit.put(key, now);
                  Vec3 at = prop.getBoundingBox().getCenter();
                  boolean counts = contact != Drills.Contact.HAND || handsCount(player);
                  switch (prop.kind()) {
                     case DUMMY:
                        show(prop, SoundType.GRASS.getHitSound());
                        if (story) {
                           award(player, "dummies", prop.spot(), at);
                        }
                        break;
                     case TARGET:
                        show(prop, SoundType.GRASS.getPlaceSound());
                        if (counts) {
                           award(player, "cast_targets", prop.spot(), at);
                           award(player, "mana_rest", 0, at);
                           if (contact != Drills.Contact.SPELL || at.subtract(player.position()).horizontalDistance() >= 8.0) {
                              award(player, "cast_range", prop.spot(), at);
                           } else if (s.wantedAtContact.contains("cast_range")) {
                              hint(player, s, "too_close");
                           }

                           hint(player, s, DrillRules.bankHint(false, s.wantedAtContact));
                        }
                        break;
                     case SWING:
                        show(prop, SoundType.GRASS.getPlaceSound());
                        if (counts) {
                           award(player, "moving_target", prop.spot(), at);
                           award(player, "mana_rest", 0, at);
                           hint(player, s, DrillRules.bankHint(true, s.wantedAtContact));
                        }
                        break;
                     case CROW:
                        show(prop, SoundEvents.BAT_TAKEOFF);
                        award(player, "scare_crows", prop.spot(), at);
                        break;
                     case MOTE:
                        show(prop, SoundType.AMETHYST.getBreakSound());
                        award(player, "mana_storm", prop.spot(), at);
                        break;
                     case LOG:
                        lift(player, s);
                  }

                  return true;
               }
            }
         } else {
            return false;
         }
      }
   }

   private static void show(DrillProp prop, SoundEvent sound) {
      prop.showHit();
      Vec3 at = prop.getBoundingBox().getCenter();
      prop.level().playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, 1.0F, 0.9F + prop.getRandom().nextFloat() * 0.2F);
   }

   static void sweep(ServerPlayer caster, Vec3 from, Vec3 to, double radius, Drills.Contact contact) {
      if (caster.level().dimension() == HageWorld.LEVEL) {
         Drills.Session s = SESSIONS.get(caster.getUUID());
         Set<DrillProp> props = new HashSet<>(YARD_PROPS.values());
         if (s != null) {
            s.own.values().forEach(own -> props.addAll(own.values()));
         }

         for (DrillProp prop : props) {
            boolean board = prop.kind() == DrillProp.Kind.TARGET || prop.kind() == DrillProp.Kind.SWING;
            if (prop.kind() != DrillProp.Kind.LOG && (contact != Drills.Contact.SWORD || prop.kind() != DrillProp.Kind.DUMMY && !board)) {
               double reach = board && contact == Drills.Contact.SPELL
                  ? radius
                  : (QuestTargets.airborneDrill(prop) ? QuestTargets.personalReach(radius) : Math.max(radius, 0.75) + 0.25);
               if (HitShapes.swept(from, to, reach, prop.getBoundingBox())
                  && struck(caster, prop, contact)
                  && (contact == Drills.Contact.HAND || contact == Drills.Contact.SWORD)) {
                  CloverComboService.confirmedContact(caster, prop);
               }
            }
         }
      }
   }

   private static void award(ServerPlayer player, String drill, int spot, Vec3 at) {
      QuestData data = QuestLoader.data();
      QuestData.Drill def = data == null ? null : data.drill(drill);
      QuestState state = QuestService.state(player);
      if (def != null && state != null && state.started) {
         Drills.Session s = SESSIONS.computeIfAbsent(player.getUUID(), id -> new Drills.Session());
         if ((def.daily || s.wantedAtContact.contains(drill)) && (s.contactTick != player.level().getGameTime() || !s.completedThisTick.contains(drill))) {
            DrillRules.Spec spec = DrillRules.SPECS.get(drill);
            Map<Integer, Integer> hits = state.drillHits.computeIfAbsent(drill, d -> new HashMap<>());
            if (DrillRules.count(spec, hits, spot)) {
               int total = DrillRules.total(hits);
               boolean done = DrillRules.done(spec, hits);
               PacketDistributor.sendToPlayer(
                  player,
                  new QuestNoticesPayload(List.of(new QuestState.Notice("drill_progress", def.name, null, null, null, null, total, spec.need()))),
                  new CustomPacketPayload[0]
               );
               player.level()
                  .playSound(
                     null,
                     at.x,
                     at.y,
                     at.z,
                     SoundEvents.EXPERIENCE_ORB_PICKUP,
                     SoundSource.PLAYERS,
                     done ? 0.8F : 0.3F,
                     done ? 0.8F : 0.9F + 0.5F * total / spec.need()
                  );
               if (done) {
                  state.drillHits.remove(drill);
                  s.completedThisTick.add(drill);
                  QuestService.event(player, "drill", drill, false, def.place);
               } else {
                  QuestService.saveSiteState(player);
               }
            } else {
               if (drill.equals("cast_targets") || drill.equals("cast_range")) {
                  hint(player, s, "repeat_fixed");
               } else if (drill.equals("moving_target")) {
                  hint(player, s, "repeat_swing");
               }
            }
         }
      }
   }

   private static void hint(ServerPlayer player, Drills.Session s, @Nullable String reason) {
      if (reason != null) {
         long now = player.level().getGameTime();
         if (s.lastHint == Long.MIN_VALUE || now - s.lastHint >= 30L) {
            s.lastHint = now;
            PacketDistributor.sendToPlayer(
               player,
               new QuestNoticesPayload(List.of(new QuestState.Notice("drill_hint", "blockclover.quest.drill_hint." + reason, null, null, null, null, 0L, 0))),
               new CustomPacketPayload[0]
            );
         }
      }
   }

   private static boolean hasCarryModifier(ServerPlayer player) {
      AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
      return speed != null && speed.hasModifier(CARRY);
   }

   private static List<DrillProp> findStrayCarriedLogs(ServerPlayer player, double radius) {
      return player.level()
         .getEntitiesOfClass(
            DrillProp.class, player.getBoundingBox().inflate(radius), p -> p.kind() == DrillProp.Kind.LOG && !p.isRemoved() && p.carrier() == player
         );
   }

   private static void applyCarryModifier(ServerPlayer player) {
      AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
      if (speed != null) {
         speed.addOrUpdateTransientModifier(new AttributeModifier(CARRY, -0.4, Operation.ADD_MULTIPLIED_TOTAL));
      }
   }

   private static void clearCarryState(ServerPlayer player) {
      if (Boolean.TRUE.equals(player.getExistingDataOrNull(CloverAttachments.CARRYING_LOG))) {
         player.setData(CloverAttachments.CARRYING_LOG, false);
      }

      AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
      if (speed != null) {
         speed.removeModifier(CARRY);
      }
   }

   public static boolean carrying(Player player) {
      if (player instanceof ServerPlayer server) {
         Drills.Session s = SESSIONS.get(server.getUUID());
         return s != null && s.carried != null && !s.carried.isRemoved()
            ? true
            : hasCarryModifier(server) || Boolean.TRUE.equals(server.getExistingDataOrNull(CloverAttachments.CARRYING_LOG));
      } else {
         return Boolean.TRUE.equals(player.getExistingDataOrNull(CloverAttachments.CARRYING_LOG));
      }
   }

   public static boolean blocksSprint(Player player) {
      return !DrillRules.allowsSprint(carrying(player));
   }

   private static void lift(ServerPlayer player, Drills.Session s) {
      if (s.carried == null || s.carried.isRemoved()) {
         DrillProp log = spawn(player.level(), DrillProp.Kind.LOG, 0, player.position(), player.getYRot(), null);
         log.setCarrier(player);
         s.carried = log;
         player.setData(CloverAttachments.CARRYING_LOG, true);
         player.setSprinting(false);
         applyCarryModifier(player);
         show(log, SoundType.WOOD.getHitSound());
      }
   }

   public static boolean dropByPlayer(ServerPlayer player) {
      Drills.Session s = SESSIONS.get(player.getUUID());
      List<DrillProp> stray = findStrayCarriedLogs(player, 16.0);
      boolean active = DrillRules.canDropLog(carrying(player)) || !stray.isEmpty();
      if (!active) {
         return false;
      } else {
         if (s != null && s.carried != null) {
            s.carried.discard();
            s.carried = null;
         }

         for (DrillProp prop : stray) {
            prop.discard();
         }

         clearCarryState(player);
         player.level()
            .playSound(
               null,
               player.getX(),
               player.getY(),
               player.getZ(),
               SoundType.WOOD.getPlaceSound(),
               SoundSource.PLAYERS,
               0.9F,
               0.9F + player.getRandom().nextFloat() * 0.2F
            );
         return true;
      }
   }

   static void tickCarry(ServerPlayer player) {
      Drills.Session s = SESSIONS.get(player.getUUID());
      if (s == null || s.carried == null || s.carried.isRemoved()) {
         boolean flag = Boolean.TRUE.equals(player.getExistingDataOrNull(CloverAttachments.CARRYING_LOG));
         boolean mod = hasCarryModifier(player);
         List<DrillProp> stray = !flag && !mod && (player.tickCount + player.getId()) % 20 != 0 ? List.of() : findStrayCarriedLogs(player, 4.0);
         if (stray.isEmpty() && !flag && !mod) {
            if (s != null) {
               s.carried = null;
            }

            return;
         }

         if (!player.isAlive() || player.isSpectator()) {
            for (DrillProp prop : stray) {
               prop.discard();
            }

            if (s != null) {
               s.carried = null;
            }

            clearCarryState(player);
            return;
         }

         s = SESSIONS.computeIfAbsent(player.getUUID(), id -> new Drills.Session());
         if (!stray.isEmpty()) {
            s.carried = stray.get(0);

            for (int i = 1; i < stray.size(); i++) {
               stray.get(i).discard();
            }
         } else {
            DrillProp restored = spawn(player.level(), DrillProp.Kind.LOG, 0, player.position(), player.getYRot(), null);
            restored.setCarrier(player);
            s.carried = restored;
         }

         if (!flag) {
            player.setData(CloverAttachments.CARRYING_LOG, true);
         }

         if (!mod) {
            applyCarryModifier(player);
         }
      }

      if (!s.carried.isRemoved() && s.carried.level() == player.level() && player.isAlive() && !player.isSpectator()) {
         Vec3 c = player.level().dimension() == HageWorld.LEVEL ? SiteGround.place(player.level(), "yard") : null;
         boolean onMission = wanted(player).contains("log_carry");
         if (!onMission || c != null && !(c.distanceToSqr(player.position()) > 2304.0)) {
            if (player.isSprinting()) {
               player.setSprinting(false);
            }

            s.carried.setPos(player.position());
            if (c != null) {
               Vec3 rack = spot("log_drop", c.add(16.0, 0.0, 0.0));
               if (onMission && rack.distanceToSqr(player.position()) < 6.25) {
                  show(s.carried, SoundType.WOOD.getPlaceSound());
                  drop(player, s);
                  s.contactTick = player.level().getGameTime();
                  s.wantedAtContact = wanted(player);
                  award(player, "log_carry", 0, rack);
               }
            }
         } else {
            drop(player, s);
         }
      } else {
         drop(player, s);
      }
   }

   private static void drop(ServerPlayer player, Drills.Session s) {
      if (s.carried != null) {
         s.carried.discard();
         s.carried = null;
      }

      for (DrillProp prop : findStrayCarriedLogs(player, 16.0)) {
         prop.discard();
      }

      clearCarryState(player);
   }

   static void clear(ServerPlayer player, boolean forget) {
      Drills.Session s = SESSIONS.get(player.getUUID());
      if (s != null) {
         s.own.values().forEach(own -> own.values().forEach(Entity::discard));
         s.own.clear();
         drop(player, s);
         if (forget) {
            SESSIONS.remove(player.getUUID());
         }
      } else {
         for (DrillProp prop : findStrayCarriedLogs(player, 16.0)) {
            prop.discard();
         }

         clearCarryState(player);
      }
   }

   static void stop() {
      SESSIONS.clear();
      YARD_PROPS.clear();
   }

   public static List<DrillProp> props(ServerPlayer player, DrillProp.Kind kind) {
      Set<DrillProp> out = new HashSet<>(YARD_PROPS.values());
      Drills.Session s = SESSIONS.get(player.getUUID());
      if (s != null) {
         s.own.values().forEach(own -> out.addAll(own.values()));
      }

      return out.stream().filter(p -> p.kind() == kind && !p.isRemoved() && !p.spent() && p.spot() >= 0).toList();
   }

   public static void qaStageStrayCarriedLog(ServerPlayer player, boolean spawnStrayEntity) {
      Drills.Session s = SESSIONS.get(player.getUUID());
      if (s != null) {
         s.carried = null;
      }

      if (spawnStrayEntity) {
         DrillProp stray = spawn(player.level(), DrillProp.Kind.LOG, 0, player.position(), player.getYRot(), null);
         stray.setCarrier(player);
         applyCarryModifier(player);
      } else {
         player.setData(CloverAttachments.CARRYING_LOG, true);
         AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
         if (speed != null) {
            speed.addOrReplacePermanentModifier(new AttributeModifier(CARRY, -0.4, Operation.ADD_MULTIPLIED_TOTAL));
         }
      }
   }

   public static boolean qaHasCarryModifier(ServerPlayer player) {
      return hasCarryModifier(player);
   }

   public static int qaCarriedLogCount(ServerPlayer player) {
      return findStrayCarriedLogs(player, 24.0).size();
   }

   static enum Contact {
      HAND,
      SWORD,
      MAGIC_MELEE,
      SPELL;
   }

   private static final class Session {
      final Map<String, Map<Integer, DrillProp>> own = new HashMap<>();
      final Map<Drills.Spot, Long> lastHit = new HashMap<>();
      long contactTick = Long.MIN_VALUE;
      Set<String> wantedAtContact = Set.of();
      final Set<String> completedThisTick = new HashSet<>();
      long lastHint = Long.MIN_VALUE;
      @Nullable
      DrillProp carried;
   }

   private record Spot(DrillProp.Kind kind, int index) {
   }
}
