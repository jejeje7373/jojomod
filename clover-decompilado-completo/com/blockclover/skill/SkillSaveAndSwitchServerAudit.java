package com.blockclover.skill;

import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.stats.CloverStats;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class SkillSaveAndSwitchServerAudit {
   private SkillSaveAndSwitchServerAudit() {
   }

   public static Map<String, Object> run(MinecraftServer server) {
      Map<String, Object> report = new LinkedHashMap<>();
      Map<String, Boolean> checks = new LinkedHashMap<>();
      List<String> failures = new ArrayList<>();
      Boolean priorOverride = CloverSkills.runtimeOverride();
      ServerLevel overworld = server.overworld();
      List<SkillSaveAndSwitchServerAudit.AuditPlayer> created = new ArrayList<>();

      try {
         UUID legacyId = UUID.randomUUID();
         SkillSaveAndSwitchServerAudit.AuditPlayer legacy = new SkillSaveAndSwitchServerAudit.AuditPlayer(overworld, new GameProfile(legacyId, "LegacyLv8"));
         created.add(legacy);
         stageLegacyPreTreePlayer(legacy, 8, List.of("noelle", "magna"));
         boolean absentBefore = !legacy.hasData(CloverSkills.SKILL_SAVE) || CloverSkills.saveOf(legacy).isEmpty();
         CloverSkills.setRuntimeOverride(Boolean.TRUE);
         CloverSkills.syncAllOnline(server);
         CloverSkills.handleLogin(legacy);
         boolean openOnClean = CloverSkills.saveOf(legacy).isEmpty()
            && CloverSkills.of(legacy).isEmpty()
            && SkillTreeRules.pointsAt(CloverStats.stats(legacy).level(), 0) == 8;
         check(checks, failures, "legacy_pre_tree_open_on", absentBefore && openOnClean, "absentBefore=" + absentBefore + " openOnClean=" + openOnClean);
         SkillTreeDef.Tree magnaTree = SkillTrees.get("magna");
         SkillTreeDef.Tree noelleTree = SkillTrees.get("noelle");
         List<String> magnaLegal = legalPrefix(magnaTree, legacy, "magna", 6);
         CloverSkills.handleConfirm(legacy, "magna", magnaLegal, CloverSkills.saveOf(legacy).revision());
         CloverSkills.startCooldown(legacy, "legacy_cd", 400);
         CloverPlayerGrimoire.bind(legacy, CloverGrimoires.book("noelle"));
         CloverPages.refresh(legacy);
         List<String> noelleLegal = legalPrefix(noelleTree, legacy, "noelle", 4);
         CloverSkills.handleConfirm(legacy, "noelle", noelleLegal, CloverSkills.saveOf(legacy).revision());
         CloverPlayerGrimoire.bind(legacy, CloverGrimoires.book("magna"));
         CloverPages.refresh(legacy);
         SkillSave savedOn = CloverSkills.saveOf(legacy);
         check(
            checks,
            failures,
            "legacy_confirm_two_books",
            savedOn.nodesOf("magna").size() == magnaLegal.size()
               && savedOn.nodesOf("noelle").size() == noelleLegal.size()
               && CloverSkills.of(legacy).nodes().size() == magnaLegal.size()
               && CloverSkills.onCooldown(legacy, "legacy_cd"),
            "magna=" + savedOn.nodesOf("magna").size() + " noelle=" + savedOn.nodesOf("noelle").size()
         );
         Tag nbtAfterOn = encodeSave(savedOn);
         CloverSkills.setRuntimeOverride(Boolean.FALSE);
         CloverSkills.syncAllOnline(server);
         CloverSkills.handleLogin(legacy);
         CloverSkills.onContextChanged(legacy);
         CloverSkills.handleConfirm(legacy, "magna", List.of(), savedOn.revision());
         SkillSave savedWhileOff = CloverSkills.saveOf(legacy);
         Tag nbtWhileOff = encodeSave(savedWhileOff);
         boolean offEmptyGameplay = CloverSkills.of(legacy).isEmpty() && !CloverSkills.enabled();
         boolean offPreservedAll = savedWhileOff.equals(savedOn)
            && nbtWhileOff.equals(nbtAfterOn)
            && CloverStats.stats(legacy).level() == 8
            && CloverPlayerGrimoire.of(legacy).books().containsAll(List.of("magna", "noelle"));
         check(
            checks,
            failures,
            "legacy_off_hides_gameplay_preserves_save",
            offEmptyGameplay && offPreservedAll,
            "offEmptyGameplay=" + offEmptyGameplay + " offPreservedAll=" + offPreservedAll
         );
         CloverSkills.setRuntimeOverride(Boolean.TRUE);
         CloverSkills.syncAllOnline(server);
         SkillSaveAndSwitchServerAudit.AuditPlayer reopened = new SkillSaveAndSwitchServerAudit.AuditPlayer(overworld, new GameProfile(legacyId, "LegacyLv8"));
         created.add(reopened);
         stageLegacyPreTreePlayer(reopened, 8, List.of("noelle", "magna"));
         reopened.setData(CloverSkills.SKILL_SAVE, decodeSave(nbtWhileOff));
         CloverSkills.handleLogin(reopened);
         SkillBuild restoredMagna = CloverSkills.of(reopened);
         CloverPlayerGrimoire.bind(reopened, CloverGrimoires.book("noelle"));
         CloverPages.refresh(reopened);
         SkillBuild restoredNoelle = CloverSkills.of(reopened);
         check(
            checks,
            failures,
            "legacy_on_off_on_restores_exact_save",
            restoredMagna.book().equals("magna")
               && restoredMagna.nodes().containsAll(magnaLegal)
               && restoredMagna.nodes().size() == magnaLegal.size()
               && restoredNoelle.book().equals("noelle")
               && restoredNoelle.nodes().containsAll(noelleLegal)
               && CloverSkills.saveOf(reopened).revision() == savedOn.revision()
               && CloverSkills.onCooldown(reopened, "legacy_cd"),
            "magna=" + restoredMagna.nodes().size() + " noelle=" + restoredNoelle.nodes().size() + " cd=" + CloverSkills.cooldownLeft(reopened, "legacy_cd")
         );
         int deathCastId = CloverSkills.castId(overworld.getGameTime() + 10L);
         CloverSkills.snapshotCast(reopened, deathCastId, "noelle_sea_dragons_waterball");
         CloverSkills.cue(reopened, "audit_death_cue", reopened, new SkillCue(120, reopened.position(), 0.0F, false, Map.of()));
         CloverSkills.markCombatForAudit(reopened);
         CloverSkills.startCooldown(reopened, "death_cd", 450);
         boolean lockedBeforeDeath = !CloverSkills.canRespec(reopened)
            && !CloverSkills.ofCast(reopened, deathCastId).isEmpty()
            && !CloverSkills.cuesVisibleTo(reopened, reopened).isEmpty();
         SkillSave preDeathSave = CloverSkills.saveOf(reopened);
         CloverSkills.handleDeath(reopened);
         SkillSaveAndSwitchServerAudit.AuditPlayer respawned = new SkillSaveAndSwitchServerAudit.AuditPlayer(overworld, new GameProfile(legacyId, "LegacyLv8"));
         created.add(respawned);
         stageLegacyPreTreePlayer(respawned, 8, List.of("magna", "noelle"));
         respawned.setData(CloverSkills.SKILL_SAVE, preDeathSave);
         CloverSkills.handleRespawn(respawned);
         check(
            checks,
            failures,
            "death_survives_save_and_clears_transient",
            lockedBeforeDeath
               && CloverSkills.of(respawned).book().equals("noelle")
               && CloverSkills.of(respawned).nodes().containsAll(noelleLegal)
               && CloverSkills.onCooldown(respawned, "death_cd")
               && CloverSkills.inCombat(respawned)
               && !CloverSkills.canRespec(respawned)
               && CloverSkills.ofCast(respawned, deathCastId).isEmpty()
               && CloverSkills.cuesVisibleTo(respawned, respawned).isEmpty(),
            "lockedBefore="
               + lockedBeforeDeath
               + " build="
               + CloverSkills.of(respawned).nodes().size()
               + " cd="
               + CloverSkills.cooldownLeft(respawned, "death_cd")
               + " canRespec="
               + CloverSkills.canRespec(respawned)
               + " oldCastCleared="
               + CloverSkills.ofCast(respawned, deathCastId).isEmpty()
         );
         CloverSkills.endCast(respawned, deathCastId);
         CloverSkills.cue(respawned, "audit_dim_cue", respawned, new SkillCue(120, respawned.position(), 0.0F, false, Map.of()));
         CloverSkills.startCooldown(respawned, "dim_cd", 350);
         boolean cueBeforeDim = !CloverSkills.cuesVisibleTo(respawned, respawned).isEmpty();
         CloverSkills.handleChangedDimension(respawned);
         check(
            checks,
            failures,
            "dimension_change_preserves_save_clears_cues",
            cueBeforeDim
               && CloverSkills.cuesVisibleTo(respawned, respawned).isEmpty()
               && CloverSkills.of(respawned).nodes().containsAll(noelleLegal)
               && CloverSkills.onCooldown(respawned, "dim_cd"),
            "cueBefore=" + cueBeforeDim + " cuesAfter=" + CloverSkills.cuesVisibleTo(respawned, respawned).size()
         );
         long worldNow = overworld.getGameTime();
         SkillSave withMixedCd = new SkillSave(
            1,
            CloverSkills.saveOf(respawned).revision(),
            CloverSkills.saveOf(respawned).books(),
            Map.of("relog_keep", worldNow + 500L, "relog_expired", Math.max(0L, worldNow - 20L)),
            2
         );
         respawned.setData(CloverSkills.SKILL_SAVE, withMixedCd);
         int relogCast = CloverSkills.castId(worldNow + 20L);
         CloverSkills.snapshotCast(respawned, relogCast, "noelle_sea_dragons_waterball");
         CloverSkills.cue(respawned, "audit_relog_cue", respawned, new SkillCue(120, respawned.position(), 0.0F, false, Map.of()));
         CloverSkills.handleLogout(respawned);
         Tag relogNbt = encodeSave(CloverSkills.saveOf(respawned));
         SkillSaveAndSwitchServerAudit.AuditPlayer relogged = new SkillSaveAndSwitchServerAudit.AuditPlayer(overworld, new GameProfile(legacyId, "LegacyLv8"));
         created.add(relogged);
         stageLegacyPreTreePlayer(relogged, 8, List.of("magna", "noelle"));
         relogged.setData(CloverSkills.SKILL_SAVE, decodeSave(relogNbt));
         CloverSkills.handleLogin(relogged);
         check(
            checks,
            failures,
            "relog_persists_prunes_and_clears_runtime",
            CloverSkills.of(relogged).nodes().containsAll(noelleLegal)
               && CloverSkills.inCombat(relogged)
               && !CloverSkills.canRespec(relogged)
               && CloverSkills.saveOf(relogged).bankedPoints() == 2
               && CloverSkills.onCooldown(relogged, "relog_keep")
               && !CloverSkills.saveOf(relogged).cooldownUntil().containsKey("relog_expired")
               && CloverSkills.ofCast(relogged, relogCast).isEmpty()
               && CloverSkills.cuesVisibleTo(relogged, relogged).isEmpty(),
            "cdKeys=" + CloverSkills.saveOf(relogged).cooldownUntil().keySet() + " banked=" + CloverSkills.saveOf(relogged).bankedPoints()
         );
         int crashCast = CloverSkills.castId(worldNow + 30L);
         CloverSkills.snapshotCast(relogged, crashCast, "noelle_sea_dragons_waterball");
         CloverSkills.cue(relogged, "audit_crash_cue", relogged, new SkillCue(200, relogged.position(), 0.0F, false, Map.of()));
         CloverSkills.markCombatForAudit(relogged);
         CloverSkills.startCooldown(relogged, "crash_cd", 400);
         Tag crashNbt = encodeSave(CloverSkills.saveOf(relogged));
         CloverSkills.handleServerStopped();
         Map<String, Integer> afterCrashMaps = CloverSkills.diagnosticSizes();
         CloverSkills.setRuntimeOverride(Boolean.TRUE);
         SkillSaveAndSwitchServerAudit.AuditPlayer afterCrash = new SkillSaveAndSwitchServerAudit.AuditPlayer(overworld, new GameProfile(legacyId, "LegacyLv8"));
         created.add(afterCrash);
         stageLegacyPreTreePlayer(afterCrash, 8, List.of("magna", "noelle"));
         afterCrash.setData(CloverSkills.SKILL_SAVE, decodeSave(crashNbt));
         CloverSkills.handleLogin(afterCrash);
         boolean canRespecAfterCrash = CloverSkills.canRespec(afterCrash);
         int preRespecRev = CloverSkills.saveOf(afterCrash).revision();
         CloverSkills.cue(afterCrash, "audit_before_respec", afterCrash, new SkillCue(100, afterCrash.position(), 0.0F, false, Map.of()));
         boolean cueBeforeReset = !CloverSkills.cuesVisibleTo(afterCrash, afterCrash).isEmpty();
         CloverSkills.handleConfirm(afterCrash, "noelle", List.of(), preRespecRev);
         check(
            checks,
            failures,
            "accepted_removal_clears_old_cues",
            cueBeforeReset && CloverSkills.cuesVisibleTo(afterCrash, afterCrash).isEmpty(),
            "respec cue survived"
         );
         boolean respecAccepted = CloverSkills.saveOf(afterCrash).revision() == preRespecRev + 1 && CloverSkills.of(afterCrash).isEmpty();
         CloverSkills.handleConfirm(afterCrash, "noelle", noelleLegal, preRespecRev + 1);
         int postCrashCast = CloverSkills.castId(worldNow + 40L);
         CloverSkills.snapshotCast(afterCrash, postCrashCast, "noelle_sea_dragons_waterball");
         boolean canCastAfterCrash = !CloverSkills.ofCast(afterCrash, postCrashCast).isEmpty();
         CloverSkills.endCast(afterCrash, postCrashCast);
         check(
            checks,
            failures,
            "crash_mid_cast_clean_recovery",
            afterCrashMaps.getOrDefault("castSnapshotEntries", -1) == 0
               && afterCrashMaps.getOrDefault("activeCueEntries", -1) == 0
               && CloverSkills.ofCast(afterCrash, crashCast).isEmpty()
               && CloverSkills.cuesVisibleTo(afterCrash, afterCrash).isEmpty()
               && canRespecAfterCrash
               && CloverSkills.onCooldown(afterCrash, "crash_cd")
               && respecAccepted
               && canCastAfterCrash,
            "afterCrashMaps="
               + afterCrashMaps
               + " canRespecAfter="
               + canRespecAfterCrash
               + " respecAccepted="
               + respecAccepted
               + " canCastAfter="
               + canCastAfterCrash
               + " rev="
               + CloverSkills.saveOf(afterCrash).revision()
         );
         SkillSaveAndSwitchServerAudit.AuditPlayer fighterA = new SkillSaveAndSwitchServerAudit.AuditPlayer(
            overworld, new GameProfile(UUID.randomUUID(), "SwitchFighterA")
         );
         SkillSaveAndSwitchServerAudit.AuditPlayer fighterB = new SkillSaveAndSwitchServerAudit.AuditPlayer(
            overworld, new GameProfile(UUID.randomUUID(), "SwitchFighterB")
         );
         created.add(fighterA);
         created.add(fighterB);
         stageLegacyPreTreePlayer(fighterA, 10, List.of("magna"));
         stageLegacyPreTreePlayer(fighterB, 10, List.of("yuno"));
         CloverSkills.setRuntimeOverride(Boolean.TRUE);
         CloverSkills.syncAllOnline(server);
         List<String> presetA = SkillTrees.get("magna").builds().getFirst().order();
         List<String> presetB = SkillTrees.get("yuno").builds().getFirst().order();
         CloverSkills.handleConfirm(fighterA, "magna", presetA, 0);
         CloverSkills.handleConfirm(fighterB, "yuno", presetB, 0);
         int liveCastA = CloverSkills.castId(worldNow + 50L);
         int liveCastB = CloverSkills.castId(worldNow + 51L);
         CloverSkills.snapshotCast(fighterA, liveCastA, "magna_exploding_fireball");
         CloverSkills.snapshotCast(fighterB, liveCastB, "yuno_towering_tornado");
         CloverSkills.cue(fighterA, "live_toggle_a", fighterB, new SkillCue(200, fighterB.position(), 0.0F, false, Map.of()));
         CloverSkills.cue(fighterB, "live_toggle_b", fighterA, new SkillCue(200, fighterA.position(), 0.0F, false, Map.of()));
         CloverSkills.startCooldown(fighterA, "live_cd_a", 500);
         CloverSkills.markCombatForAudit(fighterA);
         SkillSave beforeOffA = CloverSkills.saveOf(fighterA);
         SkillSave beforeOffB = CloverSkills.saveOf(fighterB);
         boolean activeBeforeFlip = CloverSkills.of(fighterA).nodes().size() == presetA.size()
            && CloverSkills.of(fighterB).nodes().size() == presetB.size()
            && !CloverSkills.ofCast(fighterA, liveCastA).isEmpty()
            && !CloverSkills.cuesVisibleTo(fighterA, fighterB).isEmpty();
         CloverSkills.setRuntimeOverride(Boolean.FALSE);
         CloverSkills.checkLiveSwitch(server);
         Map<String, Integer> mapsWhileOff = CloverSkills.diagnosticSizes();
         CloverSkills.cue(fighterA, "blocked_while_off", fighterB, new SkillCue(100, fighterB.position(), 0.0F, false, Map.of()));
         CloverSkills.handleConfirm(fighterA, "magna", List.of(), beforeOffA.revision());
         boolean offClean = activeBeforeFlip
            && !CloverSkills.enabled()
            && CloverSkills.of(fighterA).isEmpty()
            && CloverSkills.of(fighterB).isEmpty()
            && CloverSkills.ofCast(fighterA, liveCastA).isEmpty()
            && CloverSkills.ofCast(fighterB, liveCastB).isEmpty()
            && CloverSkills.cuesVisibleTo(fighterA, fighterB).isEmpty()
            && mapsWhileOff.getOrDefault("activeCueEntries", -1) == 0
            && mapsWhileOff.getOrDefault("castSnapshotEntries", -1) == 0
            && mapsWhileOff.getOrDefault("activeBuildCache", -1) == 0
            && CloverSkills.saveOf(fighterA).equals(beforeOffA)
            && CloverSkills.saveOf(fighterB).equals(beforeOffB);
         check(checks, failures, "live_switch_off_mid_fight_clean", offClean, "activeBefore=" + activeBeforeFlip + " mapsWhileOff=" + mapsWhileOff);
         CloverSkills.setRuntimeOverride(Boolean.TRUE);
         CloverSkills.checkLiveSwitch(server);
         boolean onRestoredClean = CloverSkills.enabled()
            && CloverSkills.of(fighterA).nodes().size() == presetA.size()
            && CloverSkills.of(fighterB).nodes().size() == presetB.size()
            && CloverSkills.onCooldown(fighterA, "live_cd_a")
            && CloverSkills.ofCast(fighterA, liveCastA).isEmpty()
            && CloverSkills.ofCast(fighterB, liveCastB).isEmpty()
            && CloverSkills.cuesVisibleTo(fighterA, fighterB).isEmpty()
            && CloverSkills.cuesVisibleTo(fighterB, fighterA).isEmpty()
            && CloverSkills.diagnosticSizes().getOrDefault("activeCueEntries", -1) == 0
            && CloverSkills.diagnosticSizes().getOrDefault("castSnapshotEntries", -1) == 0;
         check(
            checks,
            failures,
            "live_switch_back_on_restores_without_phantoms",
            onRestoredClean,
            "A=" + CloverSkills.of(fighterA).nodes().size() + " B=" + CloverSkills.of(fighterB).nodes().size() + " maps=" + CloverSkills.diagnosticSizes()
         );
      } catch (Throwable var62) {
         failures.add("uncaught: " + var62.getClass().getSimpleName() + ": " + var62.getMessage());
      } finally {
         for (SkillSaveAndSwitchServerAudit.AuditPlayer p : created) {
            CloverSkills.cleanupAuditPlayer(p);
            Combat.forgetKits(p);
         }

         CloverSkills.setRuntimeOverride(priorOverride);
         CloverSkills.syncAllOnline(server);
      }

      report.put("checks", checks);
      report.put("failures", failures);
      report.put("post_cleanup_maps", CloverSkills.diagnosticSizes());
      report.put("status", failures.isEmpty() ? "passed" : "failed");
      return report;
   }

   private static List<String> legalPrefix(SkillTreeDef.Tree tree, ServerPlayer player, String book, int count) {
      SkillTreeRules.BuildContext ctx = CloverSkills.contextOf(player, book, 0);
      SkillTreeRules.BuildState state = SkillTreeRules.emptyBuild(ctx);

      for (String id : tree.builds().getFirst().order()) {
         if (state.selected().size() >= count) {
            break;
         }

         if (SkillTreeRules.canAllocate(tree, state, id).ok()) {
            state = SkillTreeRules.allocate(tree, state, id);
         }
      }

      return state.selected();
   }

   private static Tag encodeSave(SkillSave save) {
      return (Tag)SkillSave.CODEC.codec().encodeStart(NbtOps.INSTANCE, save).getOrThrow(msg -> new IllegalStateException("Failed to encode SkillSave: " + msg));
   }

   private static SkillSave decodeSave(Tag tag) {
      return (SkillSave)SkillSave.CODEC.codec().parse(NbtOps.INSTANCE, tag).getOrThrow(msg -> new IllegalStateException("Failed to decode SkillSave: " + msg));
   }

   private static void stageLegacyPreTreePlayer(ServerPlayer player, int level, List<String> books) {
      QuestState story = new QuestState();
      story.schema = 12;
      story.level = level;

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
      QuestService.state(player);
      CloverStats.setLevel(player, level);

      for (String book : books) {
         CloverGrimoires.Book def = CloverGrimoires.book(book);
         if (def != null) {
            CloverPlayerGrimoire.acquire(player, def);
         }
      }

      CloverPages.refresh(player);
   }

   private static void check(Map<String, Boolean> checks, List<String> failures, String name, boolean ok, String detail) {
      checks.put(name, ok);
      if (!ok) {
         failures.add(name + ": " + detail);
      }
   }

   private static final class AuditPlayer extends FakePlayer {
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
