package com.blockclover.quest.site;

import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.encounter.FightGroups;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.party.Parties;
import com.blockclover.quest.QuestEvents;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestServiceRules;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.StoryClock;
import com.blockclover.quest.WaypointGuideRules;
import com.blockclover.quest.people.NpcExit;
import com.blockclover.relic.reward.ScrollRewards;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class DynamicEncounterDirector {
   private static final double REACH_SLACK = 1.5;
   private static final double BLOCK_REACH = 2.5;
   private static final Map<UUID, DynamicEncounterDirector.Tracker> TRACKERS = new HashMap<>();
   private static final Map<UUID, DynamicEncounterDirector.Scene> SCENES = new HashMap<>();
   private static final Map<UUID, UUID> OWNER_OF = new HashMap<>();
   private static final Map<UUID, DynamicEncounterDirector.Leftover> LEFTOVERS = new LinkedHashMap<>();
   private static final Map<UUID, LinkedHashSet<UUID>> LEFTOVERS_BY_OWNER = new HashMap<>();
   private static DynamicEncounterDirector.QaBlock qaBlock = DynamicEncounterDirector.QaBlock.NONE;
   private static boolean registered;

   private DynamicEncounterDirector() {
   }

   static void register() {
      if (!registered) {
         registered = true;
         DynamicEncounterDialogue.register();
         FighterEvents.onEngaged((level, fighter, target, kit) -> {
            if (target instanceof ServerPlayer player) {
               touchGrace(player);
            }
         });
         FighterEvents.onDefeated((level, fighter, owner, killer, kit) -> enemyGone(level, fighter));
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, e -> {
            if (e.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel level) {
               enemyGone(level, mob);
            }
         });
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, DynamicEncounterDirector::onPropClick);
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, DynamicEncounterDirector::onBlockClick);
         QuestEvents.onDialogueEnd((player, npc, reason) -> touchGrace(player));
      }
   }

   static void tickPlayer(ServerPlayer player) {
      DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
      if (!roster.encounters().isEmpty()) {
         checkHold(player, roster);
         int phase = player.tickCount + player.getId();
         if (phase % Math.max(10, roster.config().pollTicks()) == 0) {
            maintain(player, roster);
         }

         if (phase % Math.max(20, roster.config().rollIntervalTicks()) == 0) {
            maybeRoll(player, roster);
         }
      }
   }

   private static void maintain(ServerPlayer player, DynamicEncounterRules.Roster roster) {
      DynamicEncounterDirector.Tracker t = tracker(player);
      DynamicEncounterRules.Save save = DynamicEncounterSave.get(player);
      DynamicEncounterRules.Open open = save.open();
      DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
      if (scene != null) {
         prune(scene);
      }

      DynamicEncounterRules.Encounter enc = open == null ? null : roster.encounter(open.id());
      if (open != null && (enc == null || open.step() >= enc.steps().size())) {
         DynamicEncounterSave.set(player, new DynamicEncounterRules.Save(save.flags(), null));
         open = null;
      }

      if (open != null && open.step() == -1) {
         DynamicEncounterRules.Save withdrawn = DynamicEncounterRules.withdrawOffer(roster, save, player.getX(), player.getZ());
         if (withdrawn != save) {
            DynamicEncounterSave.set(player, withdrawn);
            if (scene != null) {
               release(scene, player.level(), roster);
            }

            scene = null;
            open = null;
         }
      }

      if (open == null) {
         if (scene != null) {
            release(scene, player.level(), roster);
         }

         t.greeted = true;
         updateGuide(player, roster);
         tickLeftovers(player, roster);
      } else {
         if (!t.greeted) {
            t.greeted = true;
            sendNotice(player, roster.config().noticeTitleKey(), "blockclover.dynamic.common.still_open");
         }

         if (scene == null || !scene.encounterId.equals(open.id()) || !scene.site.equals(open.site())) {
            if (scene != null) {
               release(scene, player.level(), roster);
            }

            scene = new DynamicEncounterDirector.Scene(player.getUUID(), open.id(), open.site());
            SCENES.put(player.getUUID(), scene);
         }

         if (open.step() >= 0 && "reach".equals(enc.steps().get(open.step()).type())) {
            apply(player, roster, DynamicEncounterRules.Event.reach(player.getX(), player.getZ()));
         }

         DynamicEncounterRules.Save now = DynamicEncounterSave.get(player);
         if (now.open() != null) {
            reconcile(player, roster, now, scene, enc);
            DynamicEncounterRules.Save after = DynamicEncounterSave.get(player);
            if (after.open() != null) {
               chase(player, roster, after.open(), scene, enc);
            }
         }

         updateGuide(player, roster);
         tickLeftovers(player, roster);
      }
   }

   private static void maybeRoll(ServerPlayer player, DynamicEncounterRules.Roster roster) {
      DynamicEncounterDirector.Tracker t = tracker(player);
      DynamicEncounterRules.Save save = DynamicEncounterSave.get(player);
      DynamicEncounterRules.RollResult roll = DynamicEncounterRules.tryRoll(roster, context(player, t, save), seedFor(player), ++t.rollIndex);
      if (roll.encounter() != null && roll.anchor() != null) {
         begin(player, roster, roll.encounter(), roll.anchor());
      }
   }

   private static DynamicEncounterRules.EvalContext context(ServerPlayer player, DynamicEncounterDirector.Tracker t, DynamicEncounterRules.Save save) {
      ServerLevel level = player.level();
      return new DynamicEncounterRules.EvalContext(
         player.getX(),
         player.getZ(),
         player.getYRot(),
         CloverStats.stats(player).level(),
         QuestServiceRules.hour(StoryClock.timeOfDay(player)),
         t.mode,
         isSuppressed(player),
         save.open() != null,
         level.getGameTime(),
         t.lastEncounterTick,
         t.graceUntilTick,
         flagsOf(player, save)
      );
   }

   private static Map<String, Boolean> flagsOf(ServerPlayer player, DynamicEncounterRules.Save save) {
      Map<String, Boolean> flags = new HashMap<>(QuestService.flags(player));

      for (String f : save.flags()) {
         flags.put(f, true);
      }

      return flags;
   }

   private static void begin(ServerPlayer player, DynamicEncounterRules.Roster roster, DynamicEncounterRules.Encounter enc, DynamicEncounterRules.Site anchor) {
      DynamicEncounterDirector.Scene old = SCENES.get(player.getUUID());
      if (old != null) {
         release(old, player.level(), roster);
      }

      DynamicEncounterSave.set(player, DynamicEncounterRules.start(roster, DynamicEncounterSave.get(player), enc.id(), anchor.id()));
      DynamicEncounterDirector.Tracker t = tracker(player);
      t.lastEncounterTick = player.level().getGameTime();
      t.greeted = true;
      sendNotice(player, roster.config().noticeTitleKey(), enc.calloutKey());
      if (enc.shared()) {
         for (ServerPlayer other : Parties.members(player)) {
            if (other != player
               && other.level() == player.level()
               && other.isAlive()
               && !other.isSpectator()
               && dist(other.getX(), other.getZ(), anchor.x(), anchor.z()) <= roster.config().sharedCreditRadius()) {
               sendNotice(other, roster.config().noticeTitleKey(), enc.calloutKey());
            }
         }
      }

      maintain(player, roster);
   }

   private static boolean peerHosting(ServerPlayer player, DynamicEncounterDirector.Scene scene, DynamicEncounterRules.Site anchor) {
      return PartyEncounterSites.hostedByPeer(player, scene.enemies.values().stream().anyMatch(PartyEncounterSites::live), (id, actor) -> {
         DynamicEncounterDirector.Scene peer = SCENES.get(id);
         if (peer != null && peer.encounterId.equals(scene.encounterId) && peer.site.equals(scene.site) && peer.enemies.containsValue(actor)) {
            scene.fightRoster.inherit(FightGroups.roster(actor));
            return true;
         } else {
            return false;
         }
      });
   }

   private static void removeDuplicateEnemies(DynamicEncounterDirector.Scene scene) {
      for (Mob fighter : scene.enemies.values()) {
         OWNER_OF.remove(fighter.getUUID());
         fighter.discard();
      }

      scene.enemies.clear();
      scene.returning.clear();
   }

   private static void prune(DynamicEncounterDirector.Scene scene) {
      if (scene.npc != null && scene.npc.isRemoved()) {
         OWNER_OF.remove(scene.npc.getUUID());
         scene.npc = null;
      }

      scene.props.values().removeIf(p -> {
         if (!p.isRemoved()) {
            return false;
         } else {
            OWNER_OF.remove(p.getUUID());
            return true;
         }
      });
      scene.enemies.values().removeIf(m -> {
         if (!m.isRemoved()) {
            return false;
         } else {
            OWNER_OF.remove(m.getUUID());
            scene.returning.remove(m.getUUID());
            return true;
         }
      });
   }

   private static void reconcile(
      ServerPlayer player,
      DynamicEncounterRules.Roster roster,
      DynamicEncounterRules.Save save,
      DynamicEncounterDirector.Scene scene,
      DynamicEncounterRules.Encounter enc
   ) {
      Set<String> shown = new HashSet<>();
      DrillProp first = scene.props.isEmpty() ? null : scene.props.values().iterator().next();
      if (first != null) {
         for (DynamicEncounterRules.Restore r : DynamicEncounterRules.restore(roster, save, first.getX(), first.getZ())) {
            shown.add(r.key());
         }
      }

      Iterator<Entry<String, DrillProp>> it = scene.props.entrySet().iterator();

      while (it.hasNext()) {
         Entry<String, DrillProp> e = it.next();
         DrillProp prop = e.getValue();
         if (!shown.contains(e.getKey())) {
            long now = player.level().getGameTime();
            addLeftover(new DynamicEncounterDirector.Leftover(scene.owner, scene.encounterId, prop, false, enc.shared(), now));
            it.remove();
         }
      }

      List<DynamicEncounterRules.Restore> want = DynamicEncounterRules.restore(roster, save, player.getX(), player.getZ());
      List<DynamicEncounterRules.Restore> enemies = new ArrayList<>();
      List<DynamicEncounterRules.Restore> failed = new ArrayList<>();

      for (DynamicEncounterRules.Restore r : want) {
         String waiting = r.type();
         switch (waiting) {
            case "npc":
               if (scene.npc == null && !spawnNpc(player, roster, enc, scene, r)) {
                  failed.add(r);
               }
               break;
            case "prop":
               if (!scene.props.containsKey(r.key()) && !scene.skipped.contains(r.key()) && !spawnProp(player, roster, enc, scene, r)) {
                  failed.add(r);
               }
               break;
            default:
               enemies.add(r);
         }
      }

      DynamicEncounterRules.Site anchor = DynamicEncounterRules.findSite(roster, scene.site);
      if (!enemies.isEmpty() && anchor != null && peerHosting(player, scene, anchor)) {
         removeDuplicateEnemies(scene);
         enemies.clear();
      }

      int deficit = enemies.size() - scene.enemies.size();

      for (int i = enemies.size() - Math.max(0, deficit); i < enemies.size(); i++) {
         if (!spawnEnemy(player, roster, enc, scene, enemies.get(i), save.open())) {
            failed.add(enemies.get(i));
         }
      }

      scene.fails.keySet().removeIf(k -> failed.stream().noneMatch(rx -> rx.key().equals(k)));
      boolean waiting = false;

      for (DynamicEncounterRules.Restore r : failed) {
         String what = DynamicEncounterRules.spawnFailure(roster, enc, r, scene.fails.merge(r.key(), 1, Integer::sum));
         if ("skip".equals(what)) {
            scene.skipped.add(r.key());
         } else {
            if (!"retry".equals(what)) {
               DynamicEncounterSave.set(player, DynamicEncounterRules.abandon(roster, DynamicEncounterSave.get(player)));
               release(scene, player.level(), roster);
               return;
            }

            waiting = true;
         }
      }

      scene.waiting = waiting;
   }

   private static DynamicEncounterDirector.Placed ground(
      ServerLevel level, DynamicEncounterRules.Roster roster, DynamicEncounterRules.Restore r, @Nullable EntityDimensions dims
   ) {
      return ground(level, roster, r, dims, null);
   }

   private static DynamicEncounterDirector.Placed ground(
      ServerLevel level, DynamicEncounterRules.Roster roster, DynamicEncounterRules.Restore r, @Nullable EntityDimensions dims, @Nullable Vec3 playerFrom
   ) {
      boolean anyTicking = false;
      boolean anchor = true;

      for (int[] o : DynamicEncounterRules.spawnProbes(roster)) {
         boolean own = anchor;
         anchor = false;
         double x = Math.floor(r.x()) + o[0] + 0.5;
         double z = Math.floor(r.z()) + o[1] + 0.5;
         BlockPos probe = BlockPos.containing(x, r.y(), z);
         if (!level.isPositionEntityTicking(probe)) {
            if (own) {
               return new DynamicEncounterDirector.Placed(null, true);
            }
         } else {
            anyTicking = true;
            if (qaBlock != DynamicEncounterDirector.QaBlock.ALL && (qaBlock != DynamicEncounterDirector.QaBlock.ANCHOR || !own)) {
               int surface = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, probe.getX(), probe.getZ());

               for (int y : DynamicEncounterRules.groundStarts(roster, probe.getY(), surface)) {
                  Vec3 probePos = new Vec3(x, y, z);
                  Vec3 at = playerFrom == null
                     ? SiteGround.near(level, probePos, 4, dims)
                     : SiteGround.nearReachable(level, probePos, 4, dims, probePos, playerFrom);
                  if (at != null) {
                     return new DynamicEncounterDirector.Placed(at, false);
                  }
               }
            }
         }
      }

      return new DynamicEncounterDirector.Placed(null, !anyTicking);
   }

   private static boolean spawnNpc(
      ServerPlayer player,
      DynamicEncounterRules.Roster roster,
      DynamicEncounterRules.Encounter enc,
      DynamicEncounterDirector.Scene scene,
      DynamicEncounterRules.Restore r
   ) {
      ServerLevel level = player.level();
      if (enc.npc() == null) {
         return true;
      } else {
         DynamicEncounterDirector.Placed at = ground(level, roster, r, ((EntityType)CloverNpcs.PERSON.get()).getDimensions());
         if (at.pos() == null) {
            return at.unloaded();
         } else {
            Vec3 pos = at.pos();
            CloverPerson person = CloverNpcs.spawnPerson(level, enc.npc().id(), pos, yawToward(pos, player.position()), true, scene.owner, npc -> {
               if (enc.shared()) {
                  FightGroups.claim(npc, player);
               }
            });
            if (person == null) {
               return false;
            } else {
               person.setLook(enc.npc().look());
               person.setSilent(true);
               person.setCustomName(Component.translatable(enc.npc().nameKey()));
               scene.npc = person;
               OWNER_OF.put(person.getUUID(), scene.owner);
               return true;
            }
         }
      }
   }

   private static boolean spawnProp(
      ServerPlayer player,
      DynamicEncounterRules.Roster roster,
      DynamicEncounterRules.Encounter enc,
      DynamicEncounterDirector.Scene scene,
      DynamicEncounterRules.Restore r
   ) {
      ServerLevel level = player.level();
      DrillProp.Kind kind = propKind(r.ref());
      DynamicEncounterDirector.Placed at = ground(level, roster, r, EntityDimensions.scalable(kind.width, kind.height));
      if (at.pos() == null) {
         return at.unloaded();
      } else {
         DrillProp prop = new DrillProp((EntityType<? extends DrillProp>)QuestSites.PROPS.get(kind).get(), level);
         prop.setOwner(scene.owner);
         if (enc.shared()) {
            FightGroups.claim(prop, player);
         }

         prop.snapTo(at.pos().x, at.pos().y, at.pos().z, 0.0F, 0.0F);
         if (!level.addFreshEntity(prop)) {
            return false;
         } else {
            scene.props.put(r.key(), prop);
            OWNER_OF.put(prop.getUUID(), scene.owner);
            return true;
         }
      }
   }

   static DrillProp.Kind propKind(String model) {
      return DrillProp.Kind.valueOf(model);
   }

   private static boolean spawnEnemy(
      ServerPlayer player,
      DynamicEncounterRules.Roster roster,
      DynamicEncounterRules.Encounter enc,
      DynamicEncounterDirector.Scene scene,
      DynamicEncounterRules.Restore r,
      DynamicEncounterRules.Open open
   ) {
      if (enc.enemy() == null) {
         return true;
      } else {
         ServerLevel level = player.level();
         EntityDimensions dims = FighterKits.dimensions(enc.enemy().kit());
         Vec3 playerGround = SiteGround.groundOf(level, player.position());
         if (playerGround == null) {
            return false;
         } else {
            DynamicEncounterDirector.Placed at = ground(level, roster, r, dims, playerGround);
            if (at.pos() == null) {
               return at.unloaded();
            } else {
               Vec3 pos = at.pos();
               int lv = Math.max(enc.minLevel(), Math.min(enc.maxLevel(), CloverStats.stats(player).level() + enc.enemy().levelOffset()));
               DynamicEncounterRules.Site site = DynamicEncounterRules.resolveSite(roster, enc.enemy().site(), open.site());
               boolean hunt = player.isAlive()
                  && site != null
                  && !"return".equals(DynamicEncounterRules.chaseState(roster, pos.x, pos.z, player.getX(), player.getZ(), site.x(), site.z(), true, false));
               Mob mob = scene.fightRoster
                  .spawn(
                     player,
                     () -> FighterKits.spawnEncounter(
                        level,
                        enc.enemy().kit(),
                        lv,
                        pos,
                        yawToward(pos, player.position()),
                        scene.owner,
                        "dynamic_" + enc.id(),
                        Component.translatable(enc.enemy().nameKey()),
                        true,
                        hunt ? player : null
                     )
                  );
               if (mob == null) {
                  return false;
               } else {
                  scene.enemies.put(mob.getUUID(), mob);
                  OWNER_OF.put(mob.getUUID(), scene.owner);
                  return true;
               }
            }
         }
      }
   }

   private static void chase(
      ServerPlayer owner,
      DynamicEncounterRules.Roster roster,
      DynamicEncounterRules.Open open,
      DynamicEncounterDirector.Scene scene,
      DynamicEncounterRules.Encounter enc
   ) {
      if (enc.enemy() != null && !scene.enemies.isEmpty()) {
         DynamicEncounterRules.Site site = DynamicEncounterRules.resolveSite(roster, enc.enemy().site(), open.site());
         if (site != null) {
            int leash = (int)Math.ceil(roster.config().giveUpRadius());
            boolean lost = false;

            for (Mob mob : List.copyOf(scene.enemies.values())) {
               boolean returning = scene.returning.contains(mob.getUUID());
               String state = DynamicEncounterRules.chaseState(
                  roster, mob.getX(), mob.getZ(), owner.getX(), owner.getZ(), site.x(), site.z(), owner.isAlive() && owner.level() == mob.level(), returning
               );
               if ("return".equals(state)) {
                  if (!returning) {
                     goHome(mob, site);
                     scene.returning.add(mob.getUUID());
                     lost = true;
                  }
               } else {
                  scene.returning.remove(mob.getUUID());
                  if (!owner.getUUID().equals(FighterKits.targetId(mob))) {
                     FighterKits.pursue(mob, owner, roster.config().giveUpRadius());
                  }

                  mob.setHomeTo(owner.blockPosition(), leash);
               }
            }

            if (lost && owner.isAlive()) {
               sendNotice(owner, roster.config().noticeTitleKey(), "blockclover.dynamic.common.lost_trail");
            }
         }
      }
   }

   private static void goHome(Mob mob, DynamicEncounterRules.Site site) {
      FighterClaim claim = Combat.claimOf(mob);
      if (claim.present()) {
         float health = mob.getHealth();
         FighterKits.yieldFight(mob);
         mob.setHomeTo(BlockPos.containing(site.x(), site.y(), site.z()), 8);
         FighterKits.attach(mob, claim.kit(), claim.level(), claim.ownerId().orElse(null), claim.role(), null, claim.killXp());
         mob.setHealth(Math.min(health, mob.getMaxHealth()));
      }
   }

   private static void release(DynamicEncounterDirector.Scene scene, ServerLevel level, DynamicEncounterRules.Roster roster) {
      SCENES.remove(scene.owner, scene);
      DynamicEncounterRules.Encounter enc = roster.encounter(scene.encounterId);
      boolean shared = enc != null && enc.shared();
      long now = level.getGameTime();
      DynamicEncounterRules.Site anchor = DynamicEncounterRules.findSite(roster, scene.site);
      if (scene.npc != null && !scene.npc.isRemoved()) {
         CloverPerson npc = scene.npc;
         List<double[]> route = anchor == null ? List.of() : DynamicEncounterRules.exitRoute(roster, anchor.zone(), npc.getX(), npc.getZ());
         addLeftover(new DynamicEncounterDirector.Leftover(scene.owner, scene.encounterId, npc, true, shared, now));
         UUID owner = scene.owner;
         NpcExit.begin(npc, new NpcExit.Plan(route, DynamicEncounterRules.npcExit(roster), p -> npc.broadcastToPlayer(p), () -> talking(level, owner, npc)));
      }

      if (scene.npc != null && scene.npc.isRemoved()) {
         OWNER_OF.remove(scene.npc.getUUID());
      }

      for (DrillProp p : scene.props.values()) {
         if (!p.isRemoved()) {
            addLeftover(new DynamicEncounterDirector.Leftover(scene.owner, scene.encounterId, p, false, shared, now));
         } else {
            OWNER_OF.remove(p.getUUID());
         }
      }

      for (Mob m : scene.enemies.values()) {
         if (m.isRemoved()) {
            OWNER_OF.remove(m.getUUID());
         } else {
            FighterKits.yieldFight(m);
            m.getNavigation().stop();
            addLeftover(new DynamicEncounterDirector.Leftover(scene.owner, scene.encounterId, m, false, shared, now));
         }
      }

      scene.npc = null;
      scene.props.clear();
      scene.enemies.clear();
      scene.returning.clear();
      scene.holdKey = null;
   }

   private static void addLeftover(DynamicEncounterDirector.Leftover leftover) {
      UUID entityId = leftover.entity.getUUID();
      LEFTOVERS.put(entityId, leftover);
      LEFTOVERS_BY_OWNER.computeIfAbsent(leftover.owner, ignored -> new LinkedHashSet<>()).add(entityId);
   }

   private static void tickLeftovers(ServerPlayer owner, DynamicEncounterRules.Roster roster) {
      LinkedHashSet<UUID> owned = LEFTOVERS_BY_OWNER.get(owner.getUUID());
      if (owned != null && !owned.isEmpty()) {
         ServerLevel level = owner.level();
         long now = level.getGameTime();
         int props = 0;

         for (UUID id : owned) {
            DynamicEncounterDirector.Leftover l = LEFTOVERS.get(id);
            if (l != null && !l.npc) {
               props++;
            }
         }

         int cap = roster.config().exit().propCap();
         Iterator<UUID> it = owned.iterator();

         while (it.hasNext()) {
            UUID idx = it.next();
            DynamicEncounterDirector.Leftover l = LEFTOVERS.get(idx);
            if (l == null) {
               it.remove();
            } else {
               Entity e = l.entity;
               if (!e.isRemoved() && e.level() == level) {
                  if (l.npc) {
                     NpcExit.pollNow(e);
                     if (e.isRemoved()) {
                        OWNER_OF.remove(idx);
                        LEFTOVERS.remove(idx);
                        it.remove();
                     }
                  } else {
                     boolean overCap = !l.npc && props > cap;
                     String what = DynamicEncounterRules.exitDecision(roster, "prop", e.getX(), e.getZ(), viewers(level, l), now - l.since, false, overCap);
                     if ("remove".equals(what)) {
                        props--;
                        OWNER_OF.remove(idx);
                        LEFTOVERS.remove(idx);
                        e.discard();
                        it.remove();
                     }
                  }
               } else {
                  if (!l.npc) {
                     props--;
                  }

                  if (!e.isRemoved()) {
                     e.discard();
                  }

                  OWNER_OF.remove(idx);
                  LEFTOVERS.remove(idx);
                  it.remove();
               }
            }
         }

         if (owned.isEmpty()) {
            LEFTOVERS_BY_OWNER.remove(owner.getUUID());
         }
      }
   }

   private static List<DynamicEncounterRules.Viewer> viewers(ServerLevel level, DynamicEncounterDirector.Leftover l) {
      List<DynamicEncounterRules.Viewer> out = new ArrayList<>();
      ServerPlayer owner = level.getServer().getPlayerList().getPlayer(l.owner);
      if (owner == null) {
         return out;
      } else {
         for (ServerPlayer p : Parties.members(owner)) {
            if (p.level() == level && !p.isSpectator() && l.entity.broadcastToPlayer(p)) {
               out.add(new DynamicEncounterRules.Viewer(p.getX(), p.getZ(), p.getYRot()));
            }
         }

         return out;
      }
   }

   private static boolean talking(ServerLevel level, UUID owner, CloverPerson npc) {
      ServerPlayer o = level.getServer().getPlayerList().getPlayer(owner);
      return o != null && (DynamicEncounterDialogue.open(o) || QuestService.dialogueOpen(o)) && o.distanceTo(npc) < 8.0F;
   }

   private static void teardown(DynamicEncounterDirector.Scene scene) {
      SCENES.remove(scene.owner, scene);
      if (scene.npc != null) {
         OWNER_OF.remove(scene.npc.getUUID());
         if (!scene.npc.isRemoved()) {
            scene.npc.discard();
         }

         scene.npc = null;
      }

      for (DrillProp p : scene.props.values()) {
         OWNER_OF.remove(p.getUUID());
         if (!p.isRemoved()) {
            p.discard();
         }
      }

      scene.props.clear();

      for (Mob m : scene.enemies.values()) {
         OWNER_OF.remove(m.getUUID());
         if (!m.isRemoved()) {
            m.discard();
         }
      }

      scene.enemies.clear();
      scene.returning.clear();
   }

   private static String apply(ServerPlayer player, DynamicEncounterRules.Roster roster, DynamicEncounterRules.Event ev) {
      DynamicEncounterRules.Save before = DynamicEncounterSave.get(player);
      DynamicEncounterRules.Open open = before.open();
      DynamicEncounterRules.Advance a = DynamicEncounterRules.advance(roster, before, ev);
      if (!"none".equals(a.result()) && open != null) {
         DynamicEncounterSave.set(player, a.save());
         if ("complete".equals(a.result())) {
            complete(player, roster, roster.encounter(open.id()), open);
         }

         updateGuide(player, roster);
         return a.result();
      } else {
         return a.result();
      }
   }

   private static void complete(
      ServerPlayer player, DynamicEncounterRules.Roster roster, @Nullable DynamicEncounterRules.Encounter enc, DynamicEncounterRules.Open open
   ) {
      if (enc != null) {
         String title = roster.config().noticeTitleKey();
         QuestService.grantDynamicCompletion(player, enc.id(), false, enc.rewardEnemies(), title, enc.completeKey());
         ScrollRewards.firstClears(player);
         touchGrace(player);
         DynamicEncounterRules.Site anchor = DynamicEncounterRules.findSite(roster, open.site());
         DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
         if (enc.shared() && anchor != null) {
            for (ServerPlayer other : scene == null ? Parties.members(player) : scene.fightRoster.online(player)) {
               if (other != player && other.level() == player.level() && other.isAlive() && !other.isSpectator()) {
                  DynamicEncounterRules.Save theirs = DynamicEncounterSave.get(other);
                  if (DynamicEncounterRules.sharedCreditEligible(
                     roster, enc, CloverStats.stats(other).level(), dist(other.getX(), other.getZ(), anchor.x(), anchor.z()), flagsOf(other, theirs)
                  )) {
                     Set<String> flags = new HashSet<>(theirs.flags());
                     flags.add(DynamicEncounterRules.startedFlag(enc.id()));
                     flags.add(DynamicEncounterRules.doneFlag(enc.id()));
                     DynamicEncounterSave.set(other, new DynamicEncounterRules.Save(flags, theirs.open()));
                     QuestService.grantDynamicCompletion(other, enc.id(), false, enc.rewardEnemies(), title, enc.completeKey());
                     ScrollRewards.firstClears(other);
                  }
               }
            }
         }

         if (scene != null) {
            release(scene, player.level(), roster);
         }
      }
   }

   private static void enemyGone(ServerLevel level, Mob mob) {
      UUID owner = OWNER_OF.get(mob.getUUID());
      DynamicEncounterDirector.Scene scene = owner == null ? null : SCENES.get(owner);
      if (scene != null && scene.enemies.remove(mob.getUUID()) != null) {
         OWNER_OF.remove(mob.getUUID());
         scene.returning.remove(mob.getUUID());

         for (ServerPlayer member : FighterEvents.defeatParticipants(mob)) {
            DynamicEncounterRules.Open open = DynamicEncounterSave.get(member).open();
            if (open != null && open.step() >= 0 && open.id().equals(scene.encounterId) && open.site().equals(scene.site)) {
               DynamicEncounterDirector.Scene personal = SCENES.get(member.getUUID());
               if (personal != null) {
                  personal.fightRoster.inherit(FightGroups.roster(mob));
               }

               apply(member, DynamicEncounterRules.roster(), DynamicEncounterRules.Event.of("defeat"));
            }
         }
      }
   }

   private static void onPropClick(EntityInteract event) {
      if (event.getTarget() instanceof DrillProp prop && !event.getLevel().isClientSide()) {
         UUID owner = OWNER_OF.get(prop.getUUID());
         if (owner != null) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (event.getHand() == InteractionHand.MAIN_HAND
               && event.getEntity() instanceof ServerPlayer player
               && owner.equals(player.getUUID())
               && player.isAlive()
               && !player.isSpectator()) {
               DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
               DynamicEncounterDirector.Scene scene = SCENES.get(owner);
               String key = scene == null ? null : scene.keyOf(prop);
               DynamicEncounterRules.Open open = DynamicEncounterSave.get(player).open();
               DynamicEncounterRules.Encounter enc = open == null ? null : roster.encounter(open.id());
               if (key != null
                  && enc != null
                  && open.step() >= 0
                  && scene.encounterId.equals(open.id())
                  && !(player.distanceTo(prop) > roster.config().interactRange() + 1.5)) {
                  String name = key.substring(0, key.indexOf(58));
                  int index = Integer.parseInt(key.substring(key.indexOf(58) + 1));
                  DynamicEncounterRules.Step step = enc.steps().get(open.step());
                  if ("collect".equals(step.type())) {
                     if (!"none".equals(apply(player, roster, DynamicEncounterRules.Event.collect(name, index)))) {
                        OWNER_OF.remove(prop.getUUID());
                        scene.props.remove(key);
                        prop.discard();
                        player.level().playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
                     }
                  } else if ("interact".equals(step.type()) && name.equals(step.prop()) && scene.holdKey == null) {
                     scene.holdKey = key;
                     scene.holdBlock = null;
                     scene.holdUntil = player.level().getGameTime() + Math.max(1, step.holdTicks());
                     player.level().playSound(null, prop.blockPosition(), SoundEvents.WOOD_HIT, SoundSource.PLAYERS, 0.6F, 1.0F);
                  }
               }
            }
         }
      }
   }

   private static void onBlockClick(RightClickBlock event) {
      if (!event.getLevel().isClientSide()
         && event.getHand() == InteractionHand.MAIN_HAND
         && event.getEntity() instanceof ServerPlayer player
         && player.isAlive()
         && !player.isSpectator()
         && player.level().dimension() == HageWorld.LEVEL) {
         DynamicEncounterRules.Save save = DynamicEncounterSave.get(player);
         if (save.open() != null && save.open().step() >= 0) {
            DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
            BlockPos pos = event.getPos();
            Vec3 centre = Vec3.atCenterOf(pos);
            if (!(player.position().distanceTo(centre) > roster.config().interactRange() + 1.5 + 1.0)) {
               String blockId = BuiltInRegistries.BLOCK.getKey(event.getLevel().getBlockState(pos).getBlock()).toString();
               DynamicEncounterRules.Event ev = DynamicEncounterRules.blockEvent(roster, save, blockId, pos.getX(), pos.getY(), pos.getZ(), 2.5);
               if (ev != null) {
                  event.setCanceled(true);
                  event.setCancellationResult(InteractionResult.SUCCESS);
                  if ("collect".equals(ev.type())) {
                     if (!"none".equals(apply(player, roster, ev))) {
                        player.level().playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
                     }
                  } else {
                     DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
                     if (scene != null && scene.holdKey == null) {
                        DynamicEncounterRules.Step step = roster.encounter(save.open().id()).steps().get(save.open().step());
                        scene.holdKey = ev.prop() + ":0";
                        scene.holdBlock = centre;
                        scene.holdUntil = player.level().getGameTime() + Math.max(1, step.holdTicks());
                        player.level().playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.PLAYERS, 0.6F, 1.0F);
                     }
                  }
               }
            }
         }
      }
   }

   private static void checkHold(ServerPlayer player, DynamicEncounterRules.Roster roster) {
      DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
      if (scene != null && scene.holdKey != null) {
         DrillProp prop = scene.props.get(scene.holdKey);
         Vec3 at = scene.holdBlock != null ? scene.holdBlock : (prop != null && !prop.isRemoved() ? prop.position() : null);
         double range = roster.config().interactRange() + 1.5 + (scene.holdBlock != null ? 1 : 0);
         if (at == null || !player.isAlive() || player.position().distanceTo(at) > range) {
            scene.holdKey = null;
            scene.holdBlock = null;
         } else if (player.level().getGameTime() >= scene.holdUntil) {
            String name = scene.holdKey.substring(0, scene.holdKey.indexOf(58));
            scene.holdKey = null;
            scene.holdBlock = null;
            if (!"none".equals(apply(player, roster, DynamicEncounterRules.Event.interact(name)))) {
               player.level().playSound(null, BlockPos.containing(at), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.4F, 1.2F);
            }
         }
      }
   }

   public static boolean tryInteract(ServerPlayer player, CloverPerson person) {
      UUID owner = OWNER_OF.get(person.getUUID());
      if (owner == null) {
         return false;
      } else if (!owner.equals(player.getUUID())) {
         return true;
      } else {
         DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
         DynamicEncounterDirector.Scene scene = SCENES.get(owner);
         DynamicEncounterDirector.Leftover left = LEFTOVERS.get(person.getUUID());
         DynamicEncounterRules.Encounter enc = left != null ? roster.encounter(left.encounterId) : (scene == null ? null : roster.encounter(scene.encounterId));
         if (enc == null) {
            return true;
         } else if (left == null) {
            DynamicEncounterRules.Open open = DynamicEncounterSave.get(player).open();
            if (open == null || !open.id().equals(enc.id())) {
               String line = enc.thanksKey() != null ? enc.thanksKey() : enc.completeKey();
               DynamicEncounterDialogue.openLine(player, enc, person, line, "blockclover.dynamic.common.farewell");
               return true;
            } else if (open.step() == -1) {
               DynamicEncounterDialogue.openOffer(player, enc, person);
               return true;
            } else if ("report".equals(enc.steps().get(open.step()).type())) {
               apply(player, roster, DynamicEncounterRules.Event.of("report"));
               String line = enc.thanksKey() != null ? enc.thanksKey() : enc.completeKey();
               DynamicEncounterDialogue.openLine(player, enc, person, line, "blockclover.dynamic.common.farewell");
               return true;
            } else {
               String line = enc.acceptedAckKey() != null ? enc.acceptedAckKey() : "blockclover.dynamic.common.not_yet";
               DynamicEncounterDialogue.openLine(player, enc, person, line, "blockclover.dynamic.common.continue");
               return true;
            }
         } else {
            String line = enc.thanksKey() != null && DynamicEncounterSave.get(player).flag(DynamicEncounterRules.doneFlag(enc.id()))
               ? enc.thanksKey()
               : "blockclover.dynamic.common.farewell";
            DynamicEncounterDialogue.openLine(player, enc, person, line, "blockclover.dynamic.common.farewell");
            return true;
         }
      }
   }

   static boolean answerOffer(ServerPlayer player, String encounterId, boolean accept) {
      DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
      DynamicEncounterRules.Save save = DynamicEncounterSave.get(player);
      if (save.open() != null && save.open().id().equals(encounterId) && save.open().step() == -1) {
         DynamicEncounterSave.set(player, accept ? DynamicEncounterRules.accept(roster, save) : DynamicEncounterRules.decline(roster, save));
         touchGrace(player);
         DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
         if (!accept && scene != null) {
            release(scene, player.level(), roster);
         }

         if (accept) {
            maintain(player, roster);
         }

         updateGuide(player, roster);
         return true;
      } else {
         return false;
      }
   }

   @Nullable
   private static DynamicEncounterRules.Guide currentGuide(ServerPlayer player, DynamicEncounterRules.Roster roster, DynamicEncounterRules.Save save) {
      DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
      return DynamicEncounterRules.guide(roster, save, scene != null && scene.waiting);
   }

   private static void updateGuide(ServerPlayer player, DynamicEncounterRules.Roster roster) {
      DynamicEncounterDirector.Tracker t = tracker(player);
      DynamicEncounterRules.Guide g = currentGuide(player, roster, DynamicEncounterSave.get(player));
      if (!Objects.equals(g, t.guide)) {
         t.guide = g;
         QuestService.dynamicGuideChanged(player);
      }
   }

   public static QuestView trackerOverlay(ServerPlayer player, QuestView base) {
      DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
      DynamicEncounterRules.Save save = DynamicEncounterSave.get(player);
      DynamicEncounterRules.Guide g = currentGuide(player, roster, save);
      DynamicEncounterDirector.Tracker t = tracker(player);
      t.leads = g != null && (g.step() >= 0 || base.tracker() == null);
      if (!t.leads) {
         return base;
      } else {
         DynamicEncounterRules.Encounter enc = roster.encounter(save.open().id());
         String stepId = g.step() < 0 ? "offer" : enc.steps().get(g.step()).id();
         QuestView.TrackerView tracker = new QuestView.TrackerView(
            "dynamic/" + enc.id(),
            enc.titleKey(),
            "event",
            stepId,
            g.trackerKey(),
            g.count(),
            g.total(),
            placeKey(enc, g),
            null,
            0,
            null,
            false,
            0,
            "enemies".equals(g.kind()),
            g.trackerArgKey().isEmpty() ? null : g.trackerArgKey(),
            null,
            null
         );
         return new QuestView(
            base.started(),
            base.offer(),
            base.offerTitle(),
            base.untracked(),
            tracker,
            base.journal(),
            base.month(),
            base.monthIndex(),
            base.day(),
            base.periodId(),
            base.period(),
            base.montage(),
            base.marks(),
            base.chapterDone(),
            base.items(),
            base.waiting(),
            base.mainRest(),
            base.journalWait(),
            base.guidedTraining(),
            base.yardFaces()
         );
      }
   }

   public static QuestWaypointPayload waypointOverlay(ServerPlayer player, QuestWaypointPayload base) {
      DynamicEncounterDirector.Tracker t = TRACKERS.get(player.getUUID());
      if (t != null && t.leads) {
         DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
         DynamicEncounterRules.Save save = DynamicEncounterSave.get(player);
         DynamicEncounterRules.Guide g = currentGuide(player, roster, save);
         if (g == null) {
            return base;
         } else {
            DynamicEncounterRules.Encounter enc = roster.encounter(save.open().id());
            boolean here = player.level().dimension() == HageWorld.LEVEL;
            DynamicEncounterRules.Site site = "site".equals(g.kind()) ? DynamicEncounterRules.findSite(roster, g.id()) : null;
            DynamicEncounterRules.Site encSite = site != null ? site : DynamicEncounterRules.findSite(roster, save.open().site());
            float siteRadius = encSite != null ? (float)encSite.radius() : 9.0F;
            float radius = site != null ? (float)site.radius() : ("enemies".equals(g.kind()) ? 4.0F : 1.5F);
            WaypointGuideRules.Classification cls = WaypointGuideRules.classifyQuestWaypoint(
               "", "", false, false, false, true, g.kind(), false, false, siteRadius, radius
            );
            return new QuestWaypointPayload(
               here,
               !here,
               HageWorld.LEVEL.identifier().toString(),
               placeKey(enc, g),
               "",
               Math.floor(g.x()) + 0.5,
               g.y(),
               Math.floor(g.z()) + 0.5,
               radius,
               cls.pointTarget(),
               cls.areaRadius(),
               cls.leaveMargin()
            );
         }
      } else {
         return base;
      }
   }

   private static String placeKey(DynamicEncounterRules.Encounter enc, DynamicEncounterRules.Guide g) {
      String var2 = g.kind();

      return switch (var2) {
         case "npc" -> enc.npc() != null ? enc.npc().nameKey() : enc.titleKey();
         case "enemies" -> enc.enemy() != null ? enc.enemy().nameKey() : enc.titleKey();
         case "prop" -> {
            DynamicEncounterRules.Prop prop = enc.props().get(g.id().substring(0, g.id().indexOf(58)));
            yield prop != null ? prop.nameKey() : enc.titleKey();
         }
         default -> enc.titleKey();
      };
   }

   static void clear(ServerPlayer player, boolean forget) {
      DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
      boolean retained = scene != null && PartyEncounterSites.retain(scene, player, List.copyOf(scene.enemies.values()), () -> teardown(scene));
      if (!forget && player.isDeadOrDying()) {
         if (!retained) {
            onOwnerDeath(player);
         }
      } else {
         if (scene != null && !retained) {
            teardown(scene);
         }

         dropLeftovers(player.getUUID());
         if (forget) {
            TRACKERS.remove(player.getUUID());
         }
      }
   }

   private static void dropLeftovers(UUID owner) {
      LinkedHashSet<UUID> owned = LEFTOVERS_BY_OWNER.remove(owner);
      if (owned != null) {
         for (UUID id : owned) {
            DynamicEncounterDirector.Leftover l = LEFTOVERS.remove(id);
            if (l != null) {
               OWNER_OF.remove(id);
               if (!l.entity.isRemoved() && (!l.npc || !l.shared || !NpcExit.exiting(l.entity))) {
                  l.entity.discard();
               }
            }
         }
      }
   }

   private static void onOwnerDeath(ServerPlayer player) {
      DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
      DynamicEncounterRules.Open open = DynamicEncounterSave.get(player).open();
      DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
      DynamicEncounterRules.Encounter enc = open == null ? null : roster.encounter(open.id());
      if (scene != null && enc != null && enc.enemy() != null) {
         scene.holdKey = null;
         DynamicEncounterRules.Site site = DynamicEncounterRules.resolveSite(roster, enc.enemy().site(), open.site());
         if (site != null) {
            for (Mob mob : List.copyOf(scene.enemies.values())) {
               if (scene.returning.add(mob.getUUID())) {
                  goHome(mob, site);
               }
            }
         }
      }
   }

   public static boolean forceTrigger(ServerPlayer player, String encounterId) {
      if (player.level().dimension() == HageWorld.LEVEL && player.isAlive() && !player.isSpectator()) {
         DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
         DynamicEncounterRules.Encounter enc = roster.encounter(encounterId);
         DynamicEncounterRules.Save save = DynamicEncounterSave.get(player);
         if (enc != null && save.open() == null && !save.flag(DynamicEncounterRules.startedFlag(encounterId))) {
            DynamicEncounterRules.Site anchor = DynamicEncounterRules.pickAnchor(roster, enc, player.getX(), player.getZ(), player.getYRot());
            if (anchor == null) {
               double best = Double.MAX_VALUE;

               for (String id : enc.anchors()) {
                  DynamicEncounterRules.Site s = DynamicEncounterRules.findSite(roster, id);
                  double d = s == null ? Double.MAX_VALUE : dist(s.x(), s.z(), player.getX(), player.getZ());
                  if (d < best) {
                     best = d;
                     anchor = s;
                  }
               }
            }

            if (anchor == null) {
               return false;
            } else {
               begin(player, roster, enc, anchor);
               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean clearAllNear(ServerPlayer player) {
      DynamicEncounterRules.Save save = DynamicEncounterSave.get(player);
      DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
      if (scene != null) {
         teardown(scene);
      }

      if (save.open() == null) {
         return scene != null;
      } else {
         DynamicEncounterSave.set(player, new DynamicEncounterRules.Save(save.flags(), null));
         updateGuide(player, DynamicEncounterRules.roster());
         return true;
      }
   }

   public static void reset(ServerPlayer player) {
      DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
      if (scene != null) {
         teardown(scene);
      }

      dropLeftovers(player.getUUID());
      DynamicEncounterSave.set(player, DynamicEncounterRules.newSave());
      DynamicEncounterDirector.Tracker t = tracker(player);
      DynamicEncounterRules.Mode mode = t.mode;
      TRACKERS.remove(player.getUUID());
      tracker(player).mode = mode;
      updateGuide(player, DynamicEncounterRules.roster());
   }

   public static void releaseForQa(ServerPlayer player) {
      DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
      if (scene != null) {
         teardown(scene);
      }
   }

   public static void pollForQa(ServerPlayer player) {
      maintain(player, DynamicEncounterRules.roster());
   }

   public static List<DynamicEncounterDirector.LeftoverView> leftoversForQa(ServerPlayer player) {
      List<DynamicEncounterDirector.LeftoverView> out = new ArrayList<>();

      for (DynamicEncounterDirector.Leftover l : LEFTOVERS.values()) {
         if (l.owner.equals(player.getUUID())) {
            out.add(new DynamicEncounterDirector.LeftoverView(l.entity, l.npc, l.encounterId));
         }
      }

      return out;
   }

   public static void blockSpawnsForQa(DynamicEncounterDirector.QaBlock block) {
      qaBlock = block;
   }

   public static boolean waitingForQa(ServerPlayer player) {
      DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
      return scene != null && scene.waiting;
   }

   @Nullable
   public static DynamicEncounterDirector.Snapshot activeForQa(ServerPlayer player) {
      DynamicEncounterRules.Save save = DynamicEncounterSave.get(player);
      DynamicEncounterDirector.Scene scene = SCENES.get(player.getUUID());
      if (save.open() == null && scene == null) {
         return null;
      } else {
         DynamicEncounterDirector.Tracker t = TRACKERS.get(player.getUUID());
         return new DynamicEncounterDirector.Snapshot(
            save.open(),
            scene == null ? null : scene.npc,
            scene == null ? Map.of() : Map.copyOf(scene.props),
            scene == null ? List.of() : List.copyOf(scene.enemies.values()),
            scene == null ? 0 : scene.returning.size(),
            currentGuide(player, DynamicEncounterRules.roster(), save),
            t != null && t.leads
         );
      }
   }

   public static void touchGrace(ServerPlayer player) {
      DynamicEncounterDirector.Tracker t = tracker(player);
      t.graceUntilTick = Math.max(t.graceUntilTick, player.level().getGameTime() + DynamicEncounterRules.roster().config().graceAfterActivityTicks());
   }

   public static boolean isSuppressed(ServerPlayer player) {
      return CloverTaskLock.active(player)
         || QuestService.dialogueOpen(player)
         || Spars.hasActive(player)
         || HageFieldEncounters.hasActive(player)
         || CloverRaceRoll.held(player);
   }

   public static boolean hasActive(ServerPlayer player) {
      return DynamicEncounterSave.get(player).open() != null;
   }

   public static void setMode(ServerPlayer player, DynamicEncounterRules.Mode mode) {
      tracker(player).mode = mode;
   }

   public static DynamicEncounterRules.Mode mode(ServerPlayer player) {
      return tracker(player).mode;
   }

   public static String status(ServerPlayer player) {
      DynamicEncounterRules.Roster roster = DynamicEncounterRules.roster();
      DynamicEncounterDirector.Tracker t = tracker(player);
      DynamicEncounterRules.Save save = DynamicEncounterSave.get(player);
      long now = player.level().getGameTime();
      List<String> zones = DynamicEncounterRules.zonesAt(roster, player.getX(), player.getZ());
      DynamicEncounterRules.EvalResult eval = DynamicEncounterRules.evaluateEligibility(roster, context(player, t, save));
      long cdLeft = t.lastEncounterTick < 0L ? 0L : Math.max(0L, DynamicEncounterRules.effectiveGlobalCooldown(roster, t.mode) - (now - t.lastEncounterTick));
      DynamicEncounterRules.Open open = save.open();
      return "mode="
         + t.mode.id
         + " zones="
         + (zones.isEmpty() ? "none" : String.join(",", zones))
         + " open="
         + (open == null ? "none" : open.id() + "@" + open.site() + " step " + open.step() + " defeated " + open.defeated())
         + " started="
         + save.flags().stream().filter(f -> f.endsWith(".started")).count()
         + " cdLeft="
         + cdLeft / 20L
         + "s eligible="
         + (
            eval.blockedBy() != null
               ? "blocked(" + eval.blockedBy() + ")"
               : String.join(",", eval.candidates().stream().map(DynamicEncounterRules.Encounter::id).toList())
         );
   }

   static void stop() {
      for (DynamicEncounterDirector.Scene scene : List.copyOf(SCENES.values())) {
         teardown(scene);
      }

      for (DynamicEncounterDirector.Leftover l : LEFTOVERS.values()) {
         if (!l.entity.isRemoved()) {
            l.entity.discard();
         }
      }

      LEFTOVERS.clear();
      LEFTOVERS_BY_OWNER.clear();
      qaBlock = DynamicEncounterDirector.QaBlock.NONE;
      SCENES.clear();
      OWNER_OF.clear();
      TRACKERS.clear();
   }

   private static void sendNotice(ServerPlayer player, String titleKey, String lineKey) {
      PacketDistributor.sendToPlayer(
         player, new QuestNoticesPayload(List.of(new QuestState.Notice("said", lineKey, null, null, null, titleKey, 0L, 0))), new CustomPacketPayload[0]
      );
   }

   private static DynamicEncounterDirector.Tracker tracker(ServerPlayer player) {
      return TRACKERS.computeIfAbsent(player.getUUID(), ignored -> new DynamicEncounterDirector.Tracker());
   }

   private static int seedFor(ServerPlayer player) {
      return (int)(player.getUUID().getMostSignificantBits() ^ player.getUUID().getLeastSignificantBits());
   }

   private static double dist(double ax, double az, double bx, double bz) {
      double dx = ax - bx;
      double dz = az - bz;
      return Math.sqrt(dx * dx + dz * dz);
   }

   private static float yawToward(Vec3 from, Vec3 to) {
      return (float)Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
   }

   private static final class Leftover {
      final UUID owner;
      final String encounterId;
      final Entity entity;
      final boolean npc;
      final boolean shared;
      final long since;

      Leftover(UUID owner, String encounterId, Entity entity, boolean npc, boolean shared, long since) {
         this.owner = owner;
         this.encounterId = encounterId;
         this.entity = entity;
         this.npc = npc;
         this.shared = shared;
         this.since = since;
      }
   }

   public record LeftoverView(Entity entity, boolean npc, String encounterId) {
   }

   private record Placed(@Nullable Vec3 pos, boolean unloaded) {
   }

   public static enum QaBlock {
      NONE,
      ANCHOR,
      ALL;
   }

   private static final class Scene {
      final EncounterRoster fightRoster = new EncounterRoster();
      final UUID owner;
      final String encounterId;
      final String site;
      @Nullable
      CloverPerson npc;
      final Map<String, DrillProp> props = new LinkedHashMap<>();
      final Map<UUID, Mob> enemies = new LinkedHashMap<>();
      final Set<UUID> returning = new HashSet<>();
      @Nullable
      String holdKey;
      @Nullable
      Vec3 holdBlock;
      long holdUntil = -1L;
      final Map<String, Integer> fails = new HashMap<>();
      final Set<String> skipped = new HashSet<>();
      boolean waiting;

      Scene(UUID owner, String encounterId, String site) {
         this.owner = owner;
         this.encounterId = encounterId;
         this.site = site;
      }

      @Nullable
      String keyOf(DrillProp prop) {
         for (Entry<String, DrillProp> e : this.props.entrySet()) {
            if (e.getValue() == prop) {
               return e.getKey();
            }
         }

         return null;
      }
   }

   public record Snapshot(
      @Nullable DynamicEncounterRules.Open open,
      @Nullable CloverPerson npc,
      Map<String, DrillProp> props,
      List<Mob> enemies,
      int returning,
      @Nullable DynamicEncounterRules.Guide guide,
      boolean leads
   ) {
   }

   private static final class Tracker {
      DynamicEncounterRules.Mode mode = DynamicEncounterRules.Mode.NORMAL;
      long lastEncounterTick = -1L;
      long graceUntilTick = 0L;
      int rollIndex = 0;
      boolean greeted;
      boolean leads;
      @Nullable
      DynamicEncounterRules.Guide guide;
   }
}
