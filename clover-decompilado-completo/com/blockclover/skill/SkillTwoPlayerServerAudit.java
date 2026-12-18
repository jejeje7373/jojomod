package com.blockclover.skill;

import com.blockclover.combat.Combat;
import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.network.CastPageReplyPayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestState;
import com.blockclover.stats.CloverStats;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class SkillTwoPlayerServerAudit {
   private static final String AUDIT_TEAM = "clover_skill_qa_team";

   private SkillTwoPlayerServerAudit() {
   }

   public static Map<String, Object> run(MinecraftServer server) {
      Map<String, Object> report = new LinkedHashMap<>();
      Map<String, Boolean> checks = new LinkedHashMap<>();
      List<String> failures = new ArrayList<>();
      int books = SkillTrees.all().size();
      int nodes = SkillTrees.all().values().stream().mapToInt(tx -> tx.nodes().size()).sum();
      report.put("enabled", CloverSkills.enabled());
      report.put("books", books);
      report.put("nodes", nodes);
      check(
         checks,
         failures,
         "trees_loaded",
         CloverSkills.enabled() && books == 11 && nodes == 224,
         "expected enabled=true, books=11, nodes=224, got enabled=" + CloverSkills.enabled() + " books=" + books + " nodes=" + nodes
      );
      ServerLevel level = server.overworld();
      SkillTwoPlayerServerAudit.AuditPlayer peerA = new SkillTwoPlayerServerAudit.AuditPlayer(level, new GameProfile(UUID.randomUUID(), "SkillAuditPeerA"));
      SkillTwoPlayerServerAudit.AuditPlayer peerB = new SkillTwoPlayerServerAudit.AuditPlayer(level, new GameProfile(UUID.randomUUID(), "SkillAuditPeerB"));
      PlayerTeam team = null;

      try {
         stagePlayer(peerA, List.of("noelle", "magna"));
         stagePlayer(peerB, List.of("sekke", "yuno"));
         checkMoveDispatch(checks, failures, peerA);
         Set<String> milestonesA = CloverSkills.milestonesOf(peerA);
         Set<String> milestonesB = CloverSkills.milestonesOf(peerB);
         Set<String> openMagna = CloverSkills.openPagesOf(peerA, "magna");
         Set<String> openYuno = CloverSkills.openPagesOf(peerB, "yuno");
         check(
            checks,
            failures,
            "progression_unlocks",
            milestonesA.containsAll(SkillTreeRules.MILESTONES)
               && milestonesB.containsAll(SkillTreeRules.MILESTONES)
               && !openMagna.isEmpty()
               && !openYuno.isEmpty(),
            "milestonesA=" + milestonesA + " openMagna=" + openMagna.size() + " openYuno=" + openYuno.size()
         );
         SkillTreeDef.Tree magnaTree = SkillTrees.get("magna");
         SkillTreeDef.Tree yunoTree = SkillTrees.get("yuno");
         SkillTreeDef.Tree noelleTree = SkillTrees.get("noelle");
         List<String> magnaPreset = magnaTree.builds().getFirst().order();
         List<String> yunoPreset = yunoTree.builds().getFirst().order();
         int revA0 = CloverSkills.saveOf(peerA).revision();
         int revB0 = CloverSkills.saveOf(peerB).revision();
         CloverSkills.handleConfirmRequest(peerA, "magna", magnaPreset, revA0);
         int revA1 = CloverSkills.saveOf(peerA).revision();
         CloverSkills.handleConfirmRequest(peerA, "magna", List.of(), revA1);
         check(
            checks,
            failures,
            "rapid_valid_confirm_keeps_accepted_revision",
            CloverSkills.saveOf(peerA).revision() == revA1 && Set.copyOf(CloverSkills.saveOf(peerA).nodesOf("magna")).equals(Set.copyOf(magnaPreset)),
            "second confirm changed the accepted build"
         );
         SkillBuild buildA1 = CloverSkills.of(peerA);
         SkillBuild buildB0 = CloverSkills.of(peerB);
         check(
            checks,
            failures,
            "peer_a_confirm_isolated",
            revA1 == revA0 + 1 && buildA1.book().equals("magna") && buildA1.nodes().size() == magnaPreset.size() && buildB0.isEmpty(),
            "revA1=" + revA1 + " buildA=" + buildA1.nodes().size() + " buildB=" + buildB0.nodes().size()
         );
         CloverSkills.handleConfirmRequest(peerB, "yuno", yunoPreset, revB0);
         int revB1 = CloverSkills.saveOf(peerB).revision();
         SkillBuild buildB1 = CloverSkills.of(peerB);
         check(
            checks,
            failures,
            "peer_b_confirm_isolated",
            revB1 == revB0 + 1
               && buildB1.book().equals("yuno")
               && buildB1.nodes().size() == yunoPreset.size()
               && CloverSkills.of(peerA).nodes().equals(buildA1.nodes()),
            "revB1=" + revB1 + " buildB=" + buildB1.nodes().size()
         );
         CloverSkills.handleConfirm(peerA, "magna", List.of(), revA0);
         check(
            checks,
            failures,
            "stale_revision_refused",
            CloverSkills.saveOf(peerA).revision() == revA1 && CloverSkills.of(peerA).nodes().equals(buildA1.nodes()),
            "rev=" + CloverSkills.saveOf(peerA).revision() + " nodes=" + CloverSkills.of(peerA).nodes().size()
         );
         CloverSkills.handleConfirm(peerA, "magna", magnaPreset, revA1);
         check(
            checks,
            failures,
            "duplicate_confirm_idempotent",
            CloverSkills.of(peerA).nodes().equals(buildA1.nodes()),
            "nodes=" + CloverSkills.of(peerA).nodes().size()
         );
         int castId = CloverSkills.castId(level.getGameTime());
         CloverSkills.snapshotCast(peerA, castId, "magna_exploding_fireball");
         check(
            checks,
            failures,
            "combat_flag_isolated",
            CloverSkills.inCombat(peerA) && !CloverSkills.inCombat(peerB),
            "inCombatA=" + CloverSkills.inCombat(peerA) + " inCombatB=" + CloverSkills.inCombat(peerB)
         );
         int revBeforeCombatRespec = CloverSkills.saveOf(peerA).revision();
         CloverSkills.handleConfirm(peerA, "magna", List.of(), revBeforeCombatRespec);
         check(
            checks,
            failures,
            "combat_respec_refused",
            CloverSkills.of(peerA).nodes().equals(buildA1.nodes()),
            "nodesAfterRefusedRespec=" + CloverSkills.of(peerA).nodes().size()
         );
         CloverPlayerGrimoire.bind(peerA, CloverGrimoires.book("noelle"));
         SkillBuild liveNoelle = CloverSkills.of(peerA);
         SkillBuild frozenMagna = CloverSkills.ofCast(peerA, castId);
         check(
            checks,
            failures,
            "mid_cast_swap_preserves_snapshot",
            liveNoelle.isEmpty() && frozenMagna.book().equals("magna") && frozenMagna.nodes().equals(buildA1.nodes()),
            "liveNoelleEmpty=" + liveNoelle.isEmpty() + " frozenBook=" + frozenMagna.book() + " frozenNodes=" + frozenMagna.nodes().size()
         );
         String noelleRoot = noelleTree.nodes().stream().filter(n -> n.requires().isEmpty() && n.level() <= 1).findFirst().orElseThrow().id();
         int revOnNoelle = CloverSkills.saveOf(peerA).revision();
         CloverSkills.handleConfirm(peerA, "noelle", List.of(noelleRoot), revOnNoelle);
         check(
            checks,
            failures,
            "combat_add_node_allowed",
            CloverSkills.of(peerA).active(noelleRoot),
            "noelleRoot=" + noelleRoot + " active=" + CloverSkills.of(peerA).active(noelleRoot)
         );
         CloverSkills.endCast(peerA, castId);
         check(
            checks,
            failures,
            "end_cast_releases_snapshot",
            CloverSkills.ofCast(peerA, castId).isEmpty(),
            "remaining=" + CloverSkills.ofCast(peerA, castId).nodes().size()
         );
         CloverPlayerGrimoire.bind(peerA, CloverGrimoires.book("magna"));
         check(
            checks,
            failures,
            "swap_back_restores_saved_book",
            CloverSkills.of(peerA).book().equals("magna") && CloverSkills.of(peerA).nodes().equals(buildA1.nodes()),
            "restored=" + CloverSkills.of(peerA).nodes().size()
         );
         CloverSkills.startCooldown(peerA, "audit_family", 200);
         int cdInitial = CloverSkills.cooldownLeft(peerA, "audit_family");
         CloverSkills.reduceCooldown(peerA, "audit_family", 50);
         int cdReduced = CloverSkills.cooldownLeft(peerA, "audit_family");
         CloverSkills.adminReset(peerA, "magna");
         CloverPlayerGrimoire.bind(peerA, CloverGrimoires.book("noelle"));
         int cdAfterResetAndSwap = CloverSkills.cooldownLeft(peerA, "audit_family");
         check(
            checks,
            failures,
            "durable_cooldowns_survive_respec_and_swap",
            cdInitial == 200 && cdReduced == 150 && cdAfterResetAndSwap == 150 && !CloverSkills.onCooldown(peerB, "audit_family"),
            "initial=" + cdInitial + " reduced=" + cdReduced + " after=" + cdAfterResetAndSwap + " peerB=" + CloverSkills.cooldownLeft(peerB, "audit_family")
         );
         CloverSkills.cue(peerA, "audit_public", peerA, new SkillCue(100, Vec3.ZERO, 0.0F, false, Map.of()));
         CloverSkills.cue(peerA, "audit_own", peerA, new SkillCue(100, Vec3.ZERO, 0.0F, true, Map.of()));
         CloverSkills.cue(peerA, "audit_recipient", peerB, new SkillCue(100, Vec3.ZERO, 0.0F, false, Map.of("recipient", Integer.toString(peerB.getId()))));
         CloverSkills.cue(peerA, "audit_wearer", peerB, new SkillCue(100, Vec3.ZERO, 0.0F, false, Map.of("visibleTo", "wearer")));
         CloverSkills.cue(peerA, "audit_observers", peerA, new SkillCue(100, Vec3.ZERO, 0.0F, false, Map.of("visibleTo", "observers")));
         CloverSkills.cue(peerA, "audit_party", peerA, new SkillCue(100, Vec3.ZERO, 0.0F, false, Map.of("visibility", "party")));
         CloverSkills.cue(peerA, "audit_friendly", peerA, new SkillCue(100, Vec3.ZERO, 0.0F, false, Map.of("friendly", "true")));
         CloverSkills.cue(peerA, "audit_others", peerA, new SkillCue(100, Vec3.ZERO, 0.0F, false, Map.of("visibility", "others")));
         Set<String> selfKinds = cueKinds(peerA, peerA);
         Set<String> hostilePeerBKinds = cueKinds(peerA, peerB);
         peerB.auditSpectator = true;
         check(
            checks,
            failures,
            "spectator_stranger_has_no_party_cues",
            !cueKinds(peerA, peerB).contains("audit_party") && !cueKinds(peerA, peerB).contains("audit_friendly"),
            "spectator received a private ally cue"
         );
         peerB.auditSpectator = false;
         check(
            checks,
            failures,
            "cue_visibility_self",
            selfKinds.equals(Set.of("audit_public", "audit_own", "audit_party", "audit_friendly")),
            "selfKinds=" + selfKinds
         );
         check(
            checks,
            failures,
            "cue_visibility_hostile_peer",
            hostilePeerBKinds.equals(Set.of("audit_public", "audit_recipient", "audit_wearer", "audit_observers", "audit_others")),
            "hostilePeerBKinds=" + hostilePeerBKinds
         );
         ServerScoreboard scoreboard = level.getScoreboard();
         team = scoreboard.getPlayerTeam("clover_skill_qa_team");
         if (team == null) {
            team = scoreboard.addPlayerTeam("clover_skill_qa_team");
         }

         team.setAllowFriendlyFire(false);
         scoreboard.addPlayerToTeam(peerA.getScoreboardName(), team);
         scoreboard.addPlayerToTeam(peerB.getScoreboardName(), team);
         Set<String> alliedPeerBKinds = cueKinds(peerA, peerB);
         check(
            checks,
            failures,
            "cue_visibility_allied_peer",
            alliedPeerBKinds.equals(
               Set.of("audit_public", "audit_recipient", "audit_wearer", "audit_observers", "audit_party", "audit_friendly", "audit_others")
            ),
            "alliedPeerBKinds=" + alliedPeerBKinds
         );
         CloverSkills.endCue(peerA, "audit_public", peerA);
         check(
            checks,
            failures,
            "cue_end_removes_for_both",
            !cueKinds(peerA, peerA).contains("audit_public") && !cueKinds(peerA, peerB).contains("audit_public"),
            "self=" + cueKinds(peerA, peerA) + " peerB=" + cueKinds(peerA, peerB)
         );
         SkillTwoPlayerServerAudit.AuditPlayer freshReroll = new SkillTwoPlayerServerAudit.AuditPlayer(
            level, new GameProfile(UUID.randomUUID(), "SkillAuditReroll")
         );

         try {
            CloverStats.setLevel(freshReroll, 1);
            CloverPlayerGrimoire.bind(freshReroll, CloverGrimoires.book("magna"));
            SkillSave original = CloverSkills.saveOf(freshReroll);
            SkillSave gated = original.withBankedPoints(2).withBook("magna", List.of("cold_cuff", "loose_laces"));
            freshReroll.setData(CloverSkills.SKILL_SAVE, gated);
            check(
               checks,
               failures,
               "admin_grant_preserves_temporarily_gated_purchase",
               !CloverSkills.adminLearn(freshReroll, "hot_stitch").ok() && CloverSkills.saveOf(freshReroll).equals(gated),
               "admin grant rewrote a hidden paid node"
            );
            freshReroll.setData(CloverSkills.SKILL_SAVE, original);
            SkillTreeRules.CheckResult learnHot = CloverSkills.adminLearn(freshReroll, "hot_stitch");
            check(
               checks,
               failures,
               "bound_book_lv1_zero_quests_learns_root",
               learnHot.ok() && CloverSkills.of(freshReroll).active("hot_stitch"),
               "ok="
                  + learnHot.ok()
                  + " reason="
                  + learnHot.reason()
                  + " active="
                  + CloverSkills.of(freshReroll).active("hot_stitch")
                  + " milestones="
                  + CloverSkills.milestonesOf(freshReroll)
                  + " openPages="
                  + CloverSkills.openPagesOf(freshReroll, "magna")
            );
            freshReroll.auditSpectator = true;
            checkIneligible(checks, failures, "spectating", freshReroll);
            freshReroll.auditSpectator = false;
            freshReroll.setHealth(0.0F);
            checkIneligible(checks, failures, "dead", freshReroll);
            freshReroll.setHealth(freshReroll.getMaxHealth());
            freshReroll.discard();
            checkIneligible(checks, failures, "removed", freshReroll);
         } finally {
            CloverSkills.cleanupAuditPlayer(freshReroll);
            Combat.forgetKits(freshReroll);
         }
      } catch (Throwable var52) {
         failures.add("exception: " + var52.getClass().getSimpleName() + ": " + var52.getMessage());
      } finally {
         if (team != null) {
            level.getScoreboard().removePlayerTeam(team);
         }

         CloverSkills.cleanupAuditPlayer(peerA);
         CloverSkills.cleanupAuditPlayer(peerB);
         Combat.forgetKits(peerA);
         Combat.forgetKits(peerB);
      }

      report.put("status", failures.isEmpty() ? "passed" : "failed");
      report.put("checks", checks);
      report.put("failures", failures);
      return report;
   }

   private static void checkMoveDispatch(Map<String, Boolean> checks, List<String> failures, ServerPlayer player) {
      List<Integer> replies = new ArrayList<>();
      Entity caller = FightCueOrigin.current();
      IPayloadContext context = (IPayloadContext)Proxy.newProxyInstance(
         IPayloadContext.class.getClassLoader(), new Class[]{IPayloadContext.class}, (proxy, method, args) -> {
            String s0$ = method.getName();

            return switch (s0$) {
               case "player" -> player;
               case "enqueueWork" -> {
                  ((Runnable)args[0]).run();
                  yield CompletableFuture.completedFuture(null);
               }
               case "reply" -> {
                  check(checks, failures, "skill_move_authenticated_cue_origin", FightCueOrigin.current() == player, "reply ran without the caster's origin");
                  replies.add(((CastPageReplyPayload)args[0]).request());
                  yield null;
               }
               default -> throw new UnsupportedOperationException(method.getName());
            };
         }
      );
      CastSkillMovePayload.GAMEPLAY_HANDLER.handle(new CastSkillMovePayload("magna_cinder_step", 1), context);
      CastSkillMovePayload.GAMEPLAY_HANDLER.handle(new CastSkillMovePayload("magna_cinder_step", 2), context);
      check(checks, failures, "refused_move_reply_bounded", replies.equals(List.of(1)), "replies=" + replies);
      check(checks, failures, "skill_move_cue_origin_restored", FightCueOrigin.current() == caller, "origin escaped handler");
   }

   private static void checkIneligible(Map<String, Boolean> checks, List<String> failures, String state, ServerPlayer player) {
      SkillSave before = CloverSkills.saveOf(player);
      CloverSkills.handleConfirm(player, "magna", List.of(), before.revision());
      check(
         checks,
         failures,
         state + "_cannot_respec_or_request_move",
         !CloverSkills.canRespec(player) && !CloverSkills.admitMoveRequest(player) && CloverSkills.saveOf(player).equals(before),
         "ineligible player could change skills"
      );
   }

   private static void stagePlayer(ServerPlayer player, List<String> books) {
      QuestState story = new QuestState();
      story.schema = 12;
      story.level = 10;

      for (String quest : SkillTreeRules.MILESTONE_QUESTS.values()) {
         story.flags.put(QuestRules.doneFlag(quest), true);
      }

      for (String book : books) {
         for (GrimoirePathRules.Step step : GrimoirePathRules.steps(book)) {
            if (step.quest() != null && !step.quest().isEmpty()) {
               story.flags.put(QuestRules.doneFlag(step.quest()), true);
            }
         }
      }

      player.setData(CloverQuests.QUEST_SAVE, new QuestSave(story.toJson()));
      CloverStats.setLevel(player, 10);

      for (String book : books) {
         CloverGrimoires.Book def = CloverGrimoires.book(book);
         if (def != null) {
            CloverPlayerGrimoire.acquire(player, def);
         }
      }

      CloverPages.refresh(player);
   }

   private static Set<String> cueKinds(ServerPlayer caster, ServerPlayer viewer) {
      return CloverSkills.cuesVisibleTo(caster, viewer).stream().map(SkillCueState::kind).collect(Collectors.toSet());
   }

   private static void check(Map<String, Boolean> checks, List<String> failures, String name, boolean ok, String detail) {
      checks.put(name, ok);
      if (!ok) {
         failures.add(name + ": " + detail);
      }
   }

   private static final class AuditPlayer extends FakePlayer {
      private boolean auditSpectator;

      public boolean isSpectator() {
         return this.auditSpectator || super.isSpectator();
      }

      AuditPlayer(ServerLevel level, GameProfile profile) {
         super(level, profile);
      }

      public boolean canHarmPlayer(Player other) {
         PlayerTeam team = this.getTeam();
         PlayerTeam otherTeam = other.getTeam();
         return team == null ? true : !team.isAlliedTo(otherTeam) || team.isAllowFriendlyFire();
      }
   }
}
