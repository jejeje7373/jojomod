package com.blockclover.magic;

import com.blockclover.aim.CloverMeleeFocus;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatSwings;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.FighterLooks;
import com.blockclover.combat.FighterTakes;
import com.blockclover.combat.GreatswordCues;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.MeleeComboSounds;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.combat.ai.RoadFighterAudio;
import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.network.BookBattlePayload;
import com.blockclover.network.CloverNetwork;
import com.blockclover.network.ComboStepPayload;
import com.blockclover.network.MeleeSwingPayload;
import com.blockclover.network.SwingPayload;
import com.blockclover.npc.CloverFighter;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.registry.CloverSounds;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillEvent;
import com.blockclover.stats.CloverRaceRoll;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jspecify.annotations.Nullable;

public final class CloverComboService {
   private static final int MAX_ACTIVE = 256;
   public static final String FISTS = "basic_brawl";
   static final int AFTER_CAST = 4;
   private static final Map<String, List<CloverComboService.MeleeListener>> BOOK_MELEE_LISTENERS = new HashMap<>();
   private static final List<CloverComboService.MeleeListener> GLOBAL_MELEE_LISTENERS = new ArrayList<>();
   private static final Map<UUID, CloverComboService.Run> RUNS = new HashMap<>();
   private static final Map<UUID, String> AFTER = new HashMap<>();

   public static void registerMeleeListener(String book, CloverComboService.MeleeListener listener) {
      if (book != null && !book.isEmpty() && listener != null) {
         List<CloverComboService.MeleeListener> list = BOOK_MELEE_LISTENERS.computeIfAbsent(book, ignored -> new ArrayList<>());
         if (!list.contains(listener)) {
            list.add(listener);
         }
      }
   }

   public static void unregisterMeleeListener(String book, CloverComboService.MeleeListener listener) {
      List<CloverComboService.MeleeListener> list = BOOK_MELEE_LISTENERS.get(book);
      if (list != null) {
         list.remove(listener);
      }
   }

   public static void registerMeleeListener(CloverComboService.MeleeListener listener) {
      if (listener != null && !GLOBAL_MELEE_LISTENERS.contains(listener)) {
         GLOBAL_MELEE_LISTENERS.add(listener);
      }
   }

   public static void unregisterMeleeListener(CloverComboService.MeleeListener listener) {
      GLOBAL_MELEE_LISTENERS.remove(listener);
   }

   public static boolean isFinisherStep(int step, int stepCount) {
      return stepCount > 0 && step == stepCount - 1;
   }

   public static void fireMeleeSwing(ServerPlayer attacker, String comboId, int step, int stepCount, Vec3 pos, long tick) {
      if (CloverSkills.enabled()) {
         SkillBuild build = CloverSkills.of(attacker);
         dispatchMelee(
            build.book(),
            new CloverComboService.MeleeEvent(attacker, build, comboId, step, stepCount, isFinisherStep(step, stepCount), null, false, false, pos, tick),
            CloverComboService.MeleeKind.SWING
         );
      }
   }

   public static void fireMeleeHit(
      ServerPlayer attacker, LivingEntity victim, String comboId, int step, int stepCount, boolean guarded, double damage, Vec3 pos, long tick
   ) {
      if (CloverSkills.enabled()) {
         SkillBuild build = CloverSkills.of(attacker);
         CloverComboService.MeleeEvent event = new CloverComboService.MeleeEvent(
            attacker, build, comboId, step, stepCount, isFinisherStep(step, stepCount), victim, guarded, true, pos, tick
         );
         dispatchMelee(build.book(), event, CloverComboService.MeleeKind.HIT);
         if (guarded) {
            dispatchMelee(build.book(), event, CloverComboService.MeleeKind.GUARD);
         } else if (!build.isEmpty()) {
            CloverSkills.fireHit(new SkillEvent.Hit(attacker, build, victim, comboId, step, damage, pos, false, tick));
         }

         if (victim instanceof ServerPlayer defender) {
            SkillBuild defBuild = CloverSkills.of(defender);
            if (!defBuild.isEmpty()) {
               CloverSkills.fireHitTaken(new SkillEvent.HitTaken(defender, defBuild, attacker, comboId, damage, true, guarded, guarded, pos, tick));
            }

            if (guarded) {
               CloverComboService.MeleeEvent defEvent = new CloverComboService.MeleeEvent(
                  defender, defBuild, comboId, step, stepCount, false, attacker, true, true, pos, tick
               );
               dispatchMelee(defBuild.book(), defEvent, CloverComboService.MeleeKind.GUARD);
            }
         }
      }
   }

   public static void fireMeleeMiss(ServerPlayer attacker, String comboId, int step, int stepCount, Vec3 pos, long tick) {
      if (CloverSkills.enabled()) {
         SkillBuild build = CloverSkills.of(attacker);
         dispatchMelee(
            build.book(),
            new CloverComboService.MeleeEvent(attacker, build, comboId, step, stepCount, isFinisherStep(step, stepCount), null, false, false, pos, tick),
            CloverComboService.MeleeKind.MISS
         );
      }
   }

   public static void fireMeleeGuard(
      ServerPlayer defender, @Nullable LivingEntity attacker, String sourceId, double damage, boolean frontal, Vec3 pos, long tick
   ) {
      if (CloverSkills.enabled()) {
         SkillBuild defBuild = CloverSkills.of(defender);
         CloverComboService.MeleeEvent event = new CloverComboService.MeleeEvent(defender, defBuild, sourceId, 0, 0, false, attacker, true, true, pos, tick);
         dispatchMelee(defBuild.book(), event, CloverComboService.MeleeKind.GUARD);
         if (!defBuild.isEmpty()) {
            CloverSkills.fireHitTaken(new SkillEvent.HitTaken(defender, defBuild, attacker, sourceId, damage, true, true, frontal, pos, tick));
         }
      }
   }

   private static void dispatchMelee(String book, CloverComboService.MeleeEvent event, CloverComboService.MeleeKind kind) {
      if (book != null && !book.isEmpty()) {
         List<CloverComboService.MeleeListener> scoped = BOOK_MELEE_LISTENERS.get(book);
         if (scoped != null && !scoped.isEmpty()) {
            for (CloverComboService.MeleeListener l : List.copyOf(scoped)) {
               deliverMelee(l, event, kind);
            }
         }
      }

      if (!GLOBAL_MELEE_LISTENERS.isEmpty()) {
         for (CloverComboService.MeleeListener l : List.copyOf(GLOBAL_MELEE_LISTENERS)) {
            deliverMelee(l, event, kind);
         }
      }
   }

   private static void deliverMelee(CloverComboService.MeleeListener l, CloverComboService.MeleeEvent event, CloverComboService.MeleeKind kind) {
      switch (kind) {
         case SWING:
            l.onSwing(event);
            break;
         case HIT:
            l.onHit(event);
            break;
         case MISS:
            l.onMiss(event);
            break;
         case GUARD:
            l.onGuard(event);
      }
   }

   private CloverComboService() {
   }

   static void register() {
      CloverUnrealSword.register();
      CloverMeleeCombo.register();
      NeoForge.EVENT_BUS.addListener(CloverComboService::onServerTick);
      NeoForge.EVENT_BUS.addListener(e -> {
         CloverComboService.Run run = RUNS.get(e.getTarget().getUUID());
         if (run != null && e.getEntity() instanceof ServerPlayer tracker) {
            PacketDistributor.sendToPlayer(tracker, run.payload, new CustomPacketPayload[0]);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (!e.getLevel().isClientSide()) {
            RUNS.remove(e.getEntity().getUUID());
            AFTER.remove(e.getEntity().getUUID());
            if (e.getEntity() instanceof ServerPlayer player) {
               CloverMeleeFocus.clear(player);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, e -> {
         if (!e.getEntity().level().isClientSide()) {
            stop(e.getEntity());
            if (e.getEntity() instanceof ServerPlayer player) {
               CloverMeleeFocus.clear(player);
            }
         }
      });
      NeoForge.EVENT_BUS
         .addListener(
            e -> {
               if (e.getEntity() instanceof ServerPlayer player
                  && brawls(player)
                  && fistTarget(e.getTarget())
                  && (RUNS.containsKey(player.getUUID()) || CloverMeleeCombo.state(player).step() >= 0)) {
                  e.setCanceled(true);
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(e -> {
         RUNS.clear();
         AFTER.clear();
      });
   }

   public static void payloads(PayloadRegistrar registrar) {
      registrar.playToServer(BookBattlePayload.TYPE, BookBattlePayload.CODEC, CloverNetwork.fromPlayer(BookBattlePayload::handle));
      registrar.playToClient(ComboStepPayload.TYPE, ComboStepPayload.STREAM_CODEC);
      registrar.playToServer(SwingPayload.TYPE, SwingPayload.STREAM_CODEC, CloverNetwork.fromPlayer(SwingPayload::handle));
      registrar.playToServer(MeleeSwingPayload.TYPE, MeleeSwingPayload.CODEC, CloverNetwork.fromPlayer(MeleeSwingPayload::handle));
   }

   public static int hitTick(String comboId, int step) {
      CloverComboDef.Step s = stepOf(comboId, step);
      return s == null ? -1 : s.hits()[0];
   }

   @Nullable
   private static CloverComboDef.Step stepOf(String comboId, int step) {
      CloverComboDef combo = CloverComboDef.get(comboId);
      return combo == null ? null : combo.step(step);
   }

   public static boolean play(LivingEntity fighter, String comboId, int step) {
      return play(fighter, comboId, step, 1.0);
   }

   public static boolean play(LivingEntity fighter, String comboId, int step, double travel) {
      if (!(fighter instanceof Player) && CloverMarsCombat.mounted(fighter)) {
         return CloverMarsCombat.punch(fighter);
      } else {
         CloverComboDef combo = CloverComboDef.get(comboId);
         if (combo != null
            && combo.step(step) != null
            && fighter.level() instanceof ServerLevel level
            && fighter.isAlive()
            && !fighter.isRemoved()
            && (RUNS.size() < 256 || RUNS.containsKey(fighter.getUUID()))) {
            if (fighter instanceof ServerPlayer player) {
               CloverMeleeCombo.stop(player);
            }

            CloverLotusCombat.swing(fighter);
            long now = level.getGameTime();
            float yaw = fighter instanceof ServerPlayer ? fighter.getYRot() : fighter.yBodyRot;
            if (step == 0) {
               yaw = CloverCastService.followUpYaw(fighter, yaw);
            }

            ComboStepPayload payload = new ComboStepPayload(fighter.getId(), comboId, step, now, fighter.position(), yaw);
            CloverComboService.Run run = new CloverComboService.Run(fighter, combo, new CloverComboService.Running(comboId, step, now, yaw), payload);
            run.travel = Math.clamp(travel, 0.0, 1.0);
            RUNS.put(fighter.getUUID(), run);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(fighter, payload, new CustomPacketPayload[0]);
            if (fighter instanceof ServerPlayer player) {
               fireMeleeSwing(player, comboId, step, combo.steps().size(), player.position(), now);
            }

            return true;
         } else {
            return false;
         }
      }
   }

   @Nullable
   public static CloverComboService.Running running(LivingEntity fighter) {
      CloverComboService.Run run = RUNS.get(fighter.getUUID());
      return run == null ? null : run.at;
   }

   public static void confirmedContact(LivingEntity fighter, Entity victim) {
      confirmedContact(fighter, victim, false);
   }

   public static void confirmedContact(LivingEntity fighter, Entity victim, boolean guarded) {
      if (fighter instanceof ServerPlayer player && CloverCastService.meleeFree(player)) {
         if (CloverUnrealSword.held(player)) {
            CloverUnrealSword.Start sword = CloverUnrealSword.start(player);
            if (sword.strike() >= 0) {
               CloverMeleeFocus.onConfirmedContact(player, victim, true, sword.strikeTick(), sword.targetId());
            }
         } else if (CloverMeleeCombo.supported(player)) {
            MeleeComboChain.State fist = CloverMeleeCombo.state(player);
            if (fist.step() >= 0) {
               CloverMeleeFocus.onConfirmedContact(player, victim, false, fist.startFrame(), fist.targetId());
            } else {
               CloverComboService.Run active = RUNS.get(player.getUUID());
               if (active != null && "basic_brawl".equals(active.at.comboId())) {
                  CloverMeleeFocus.onConfirmedContact(player, victim, false, active.at.startTick(), -1);
               }
            }
         }
      }

      if (fighter instanceof ServerPlayer playerx && victim instanceof LivingEntity living && CloverSkills.enabled()) {
         long contactTick = fighter.level().getGameTime();
         String comboId = "basic_brawl";
         int step = 0;
         int stepCount = 5;
         if (CloverUnrealSword.held(playerx)) {
            CloverUnrealSword.Start sword = CloverUnrealSword.start(playerx);
            comboId = "asta_demon_slayer";
            step = Math.max(0, sword.strike());
            stepCount = ComboOneChain.COUNT;
         } else if (CloverLuckCombat.handlesMelee(playerx)) {
            comboId = "luck_melee";
            stepCount = 4;
         } else if (CloverMeleeCombo.state(playerx).step() >= 0) {
            step = CloverMeleeCombo.state(playerx).step();
         } else {
            CloverComboService.Run active = RUNS.get(playerx.getUUID());
            if (active != null) {
               comboId = active.at.comboId();
               step = active.at.step();
               stepCount = active.combo.steps().size();
            }
         }

         fireMeleeHit(playerx, living, comboId, step, stepCount, guarded, 0.0, living.getBoundingBox().getCenter(), contactTick);
      } else if (guarded && victim instanceof ServerPlayer defender && CloverSkills.enabled()) {
         fireMeleeGuard(defender, fighter, "basic_brawl", 0.0, true, defender.position(), fighter.level().getGameTime());
      }

      CloverComboService.Run run = RUNS.get(fighter.getUUID());
      long now = fighter.level().getGameTime();
      if ((run == null || "fighter_lunge".equals(run.at.comboId())) && hageBanditLunging(fighter)) {
         if (!guarded && (run == null || run.lastHitSound != now)) {
            if (run != null) {
               run.lastHitSound = now;
            }

            MeleeComboSounds.hit(fighter, 1, victim.getBoundingBox().getCenter());
         }
      } else if (run != null) {
         long age = now - run.at.startTick();
         if (run.lastHitSound != now) {
            for (int hit : run.step().hits()) {
               if (age == hit) {
                  run.lastHitSound = now;
                  CloverComboDef.Native take = run.step().take();
                  if (take == null) {
                     CloverMoveSounds.comboContact(fighter, run.step().clip().name, hit, victim.getBoundingBox().getCenter());
                  } else if (take.sword() && npcAstaSword(run) && !guarded) {
                     playNpcSword(fighter, GreatswordCues.strike(take.strike()).hit(), victim.getBoundingBox().getCenter());
                  } else if (!take.sword() && !FighterLooks.road(Combat.claimOf(fighter).kit())) {
                     MeleeComboSounds.hit(fighter, take.strike(), victim.getBoundingBox().getCenter());
                  }

                  return;
               }
            }
         }
      }
   }

   private static boolean hageBanditLunging(LivingEntity fighter) {
      if (fighter instanceof CloverFighter npc && npc.brain() instanceof McBrain brain && "lunge".equals(brain.kit().option())) {
         String kit = Combat.claimOf(fighter).kit();
         return "bandit".equals(kit) || "bandit_leader".equals(kit);
      } else {
         return false;
      }
   }

   private static boolean npcAstaSword(CloverComboService.Run run) {
      return FighterTakes.astaSword(Combat.claimOf(run.fighter).kit(), run.at.comboId());
   }

   private static void playNpcSword(LivingEntity actor, GreatswordCues.Cue cue, Vec3 at) {
      if (!actor.isSilent() && actor.level() instanceof ServerLevel level) {
         FightCueOrigin.sound(level, actor, at, CloverSounds.greatsword(cue.recording(), false), SoundSource.NEUTRAL, cue.volume(), 1.0F);
      }
   }

   public static boolean any(Set<String> combos) {
      return !RUNS.isEmpty() && RUNS.values().stream().anyMatch(run -> combos.contains(run.at.comboId()));
   }

   public static boolean stop(LivingEntity fighter) {
      boolean melee = fighter instanceof ServerPlayer p && CloverMeleeCombo.stop(p);
      AFTER.remove(fighter.getUUID());
      CloverComboService.Run run = RUNS.remove(fighter.getUUID());
      if (run == null) {
         return melee;
      } else {
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            fighter, ComboStepPayload.stop(fighter.getId(), run.at.comboId(), run.at.startTick()), new CustomPacketPayload[0]
         );
         return true;
      }
   }

   public static boolean committed(LivingEntity fighter) {
      if (fighter instanceof ServerPlayer p && CloverMeleeCombo.state(p).step() >= 0) {
         MeleeComboChain.State melee = CloverMeleeCombo.state(p);
         return 3L * p.level().getGameTime() < melee.handoffFrame();
      } else {
         CloverComboService.Run run = RUNS.get(fighter.getUUID());
         return run != null && fighter.level().getGameTime() - run.at.startTick() < run.step().chain();
      }
   }

   public static boolean fists(Player player) {
      return player.getMainHandItem().isEmpty() && !player.isPassenger() && !player.isSpectator();
   }

   private static boolean brawls(Player player) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
      boolean freeHand = fists(player) || CloverMeleeCombo.bookBattle(player) || player.getMainHandItem().getItem() instanceof CloverGrimoireItem;
      return freeHand
         && !player.isPassenger()
         && !player.isSpectator()
         && (
            book == null
               || CloverGrimoires.combo(book.mode()) == null && !"asta_demon_slayer_sword".equals(book.mode())
               || !CloverModeService.in(player, book.mode())
         );
   }

   static boolean mayFight(LivingEntity fighter) {
      return HitStun.canAct(fighter)
         && !(fighter instanceof ServerPlayer player && (CloverCeremony.planted(player) || CloverRaceRoll.held(player) || CloverTaskLock.active(player)));
   }

   public static boolean fistTarget(Entity target) {
      return target instanceof LivingEntity && !(target instanceof ArmorStand) || target instanceof DrillProp prop && prop.kind() != DrillProp.Kind.LOG;
   }

   public static void swing(ServerPlayer player) {
      if (CloverMarsCombat.mounted(player)) {
         if (mayFight(player)) {
            CloverMarsCombat.punch(player);
         }
      } else if (!CloverMarsCombat.busy(player)
         && !CloverHeathCombat.busy(player)
         && !CloverLuckCombat.busy(player)
         && !CloverMagnaCombat.dashBusy(player)
         && (!CloverSkills.enabled() || !CloverRevchiCombat.busy(player))
         && !CloverAstaKit.busy(player)) {
         if (CloverMeleeCombo.supported(player) && !CloverModeService.active(player.getUUID()) && CloverCastService.meleeFree(player)) {
            CloverMeleeCombo.press(player, player.getYRot());
         } else {
            boolean fists = brawls(player);
            CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
            String mode = !fists && book != null ? book.mode() : null;
            String combo = fists ? "basic_brawl" : CloverGrimoires.combo(mode);
            if (combo != null && player.isAlive() && !player.isSpectator() && mayFight(player) && (fists || CloverModeService.held(player, mode))) {
               CloverCastService.Running cast = CloverCastService.casting(player);
               if (cast != null && !CloverCastService.meleeFree(player)) {
                  if (CloverCastService.meleeFreeAt(player) - player.level().getGameTime() <= 4L) {
                     AFTER.put(player.getUUID(), combo);
                  }
               } else {
                  CloverComboService.Run run = RUNS.get(player.getUUID());
                  if (run == null) {
                     play(player, combo, 0);
                  } else if (!run.at.comboId().equals(combo)) {
                     if (!committed(player)) {
                        play(player, combo, 0);
                     }
                  } else if (player.level().getGameTime() - run.at.startTick() < run.step().chain()) {
                     run.queued = true;
                  } else {
                     next(run);
                  }
               }
            }
         }
      }
   }

   private static void next(CloverComboService.Run run) {
      play(run.fighter, run.at.comboId(), (run.at.step() + 1) % run.combo.steps().size());
   }

   private static void onServerTick(Post event) {
      if (!AFTER.isEmpty()) {
         for (Entry<UUID, String> e : List.copyOf(AFTER.entrySet())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(e.getKey());
            if (player == null || CloverCastService.meleeFree(player)) {
               AFTER.remove(e.getKey());
               if (player != null) {
                  swing(player);
               }
            }
         }
      }

      if (!RUNS.isEmpty()) {
         for (CloverComboService.Run run : List.copyOf(RUNS.values())) {
            if (RUNS.get(run.fighter.getUUID()) == run) {
               tick(run);
            }
         }
      }
   }

   private static void tick(CloverComboService.Run run) {
      LivingEntity fighter = run.fighter;
      int t = (int)(fighter.level().getGameTime() - run.at.startTick());
      if (!fighter.isRemoved()
         && fighter.isAlive()
         && mayFight(fighter)
         && !(fighter instanceof Player player && run.at.comboId().equals("basic_brawl") && !brawls(player))) {
         if (!(fighter instanceof ServerPlayer)) {
            int[] stepHits = run.step().hits();
            int lastHit = stepHits.length == 0 ? 0 : stepHits[stepHits.length - 1];
            if (t <= lastHit + 2) {
               fighter.setYRot(run.at.yaw());
               fighter.setYBodyRot(run.at.yaw());
               if (fighter instanceof Mob mob) {
                  mob.getNavigation().stop();
               }
            }

            run.motion.carry(fighter, run.at.yaw(), run.step().travel(t) * run.travel, 0.0);
         }

         CloverComboDef.Native take = run.step().take();
         if (take == null) {
            long var10002 = run.seen;
            CloverMoveSounds.timed(fighter, run.step().clip().name, var10002, t, run.at.yaw());
         } else if (take.sword()) {
            List<GreatswordCues.Cue> airs = GreatswordCues.strike(take.strike()).airs();

            for (GreatswordCues.Cue air : airs) {
               int onset = GreatswordCues.npcSoundTick(air, take.sourceStart());
               if (run.seen < onset && onset <= t) {
                  if (npcAstaSword(run)) {
                     playNpcSword(fighter, air, fighter.getBoundingBox().getCenter());
                  } else if (run.at.step() > 0 && air == airs.getFirst() && RoadFighterAudio.comboSwing(fighter, run.at.step())) {
                     break;
                  }
               }
            }
         } else if (!take.sword()) {
            int lead = MeleeComboSounds.contactTick(take.strike()) - MeleeComboSounds.swingTick(take.strike());
            int swing = Math.max(0, run.step().hits()[0] - lead);
            if (swing > run.seen && swing <= t && !RoadFighterAudio.comboSwing(fighter, run.at.step())) {
               MeleeComboSounds.swing(fighter, take.strike());
            }
         }

         for (int hit : run.step().hits()) {
            if (hit > run.seen && hit <= t && RUNS.get(fighter.getUUID()) == run) {
               CombatSwings.contact(fighter, run.at);
            }
         }

         run.seen = t;
         if (RUNS.get(fighter.getUUID()) == run) {
            if (run.queued && t >= run.step().chain()) {
               next(run);
            } else if (t >= run.step().length()) {
               RUNS.remove(fighter.getUUID(), run);
            }
         }
      } else {
         stop(fighter);
      }
   }

   public record MeleeEvent(
      ServerPlayer attacker,
      SkillBuild build,
      String comboId,
      int step,
      int stepCount,
      boolean finisher,
      @Nullable LivingEntity victim,
      boolean guarded,
      boolean hit,
      Vec3 pos,
      long tick
   ) {
      public MeleeEvent(
         ServerPlayer attacker,
         SkillBuild build,
         String comboId,
         int step,
         int stepCount,
         boolean finisher,
         @Nullable LivingEntity victim,
         boolean guarded,
         boolean hit,
         Vec3 pos,
         long tick
      ) {
         build = build == null ? SkillBuild.EMPTY : build;
         comboId = comboId == null ? "" : comboId;
         pos = pos == null ? attacker.position() : pos;
         this.attacker = attacker;
         this.build = build;
         this.comboId = comboId;
         this.step = step;
         this.stepCount = stepCount;
         this.finisher = finisher;
         this.victim = victim;
         this.guarded = guarded;
         this.hit = hit;
         this.pos = pos;
         this.tick = tick;
      }
   }

   private static enum MeleeKind {
      SWING,
      HIT,
      MISS,
      GUARD;
   }

   public interface MeleeListener {
      default void onSwing(CloverComboService.MeleeEvent event) {
      }

      default void onHit(CloverComboService.MeleeEvent event) {
      }

      default void onMiss(CloverComboService.MeleeEvent event) {
      }

      default void onGuard(CloverComboService.MeleeEvent event) {
      }
   }

   private static final class Run {
      final LivingEntity fighter;
      final CloverComboDef combo;
      final CloverComboService.Running at;
      final ComboStepPayload payload;
      final CloverRootMotion motion = new CloverRootMotion();
      int seen = -1;
      long lastHitSound = Long.MIN_VALUE;
      double travel = 1.0;
      boolean queued;

      Run(LivingEntity fighter, CloverComboDef combo, CloverComboService.Running at, ComboStepPayload payload) {
         this.fighter = fighter;
         this.combo = combo;
         this.at = at;
         this.payload = payload;
      }

      CloverComboDef.Step step() {
         return this.combo.steps().get(this.at.step());
      }
   }

   public record Running(String comboId, int step, long startTick, float yaw) {
   }
}
