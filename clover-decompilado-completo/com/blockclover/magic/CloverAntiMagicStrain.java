package com.blockclover.magic;

import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class CloverAntiMagicStrain {
   private CloverAntiMagicStrain() {
   }

   public static CloverAntiMagicRules.Meter state(Player player) {
      CloverAntiMagicRules.Meter meter = (CloverAntiMagicRules.Meter)player.getExistingDataOrNull(CloverAttachments.ANTI_MAGIC_STRAIN);
      return meter == null ? CloverAntiMagicRules.Meter.EMPTY : meter;
   }

   public static CloverAntiMagicStrain.Cut tryCut(ServerPlayer player, ClashContacts.Key piece, long swingStart, boolean zone) {
      long tick = player.level().getGameTime();
      CloverAntiMagicRules.Meter old = state(player);
      if (old.burnoutTicks(tick) > 0L) {
         return CloverAntiMagicStrain.Cut.DENIED;
      } else {
         CloverAntiMagicRules.Cuts cuts = (CloverAntiMagicRules.Cuts)player.getData(CloverAttachments.ANTI_MAGIC_CUTS);
         CloverAntiMagicRules.CutCharge charge = cuts.charge(tick, swingStart, piece, zone);
         if (charge.normalCost() == 0) {
            return CloverAntiMagicStrain.Cut.DENIED;
         } else {
            SkillBuild build = CloverSkills.of(player);
            String wielderId = String.valueOf(player.getId());
            AstaSkillRules.StrainBeforeResult before = zone
               ? new AstaSkillRules.StrainBeforeResult(charge.normalCost(), false, List.of())
               : AstaSkillRules.onStrainCutBefore(build, tick, charge.pieceIndex(), charge.normalCost(), wielderId);
            CloverAntiMagicRules.Meter provisional = old.spend(tick, before.cost(), 0);
            boolean burnout = provisional.burnoutTicks(tick) > 0L;
            AstaSkillRules.StrainAfterResult after = AstaSkillRules.onStrainCutAfter(build, tick, charge.heavy(), burnout, wielderId);
            CloverAntiMagicRules.Meter committed = old.spend(tick, before.cost(), after.recoveryEarlyTicks());
            player.setData(CloverAttachments.ANTI_MAGIC_STRAIN, committed);
            CloverAstaKit.emitCues(player, player, before.cues(), player.position().add(0.0, 1.0, 0.0), player.getYRot());
            CloverAstaKit.emitCues(player, player, after.cues(), player.position().add(0.0, 1.0, 0.0), player.getYRot());
            return cuts.firstMark(piece) ? CloverAntiMagicStrain.Cut.FRACTURE : CloverAntiMagicStrain.Cut.CUT;
         }
      }
   }

   public static CloverAntiMagicStrain.Cut tryDashCut(ServerPlayer player, ClashContacts.Key piece) {
      long tick = player.level().getGameTime();
      CloverAntiMagicRules.Meter old = state(player);
      SkillBuild build = CloverSkills.of(player);
      AstaSkillRules.DashCutResult dash = CloverAstaKit.dashCut(player, build, tick, old.burnoutTicks(tick) > 0L);
      if (!dash.cut()) {
         return CloverAntiMagicStrain.Cut.DENIED;
      } else {
         String wielderId = String.valueOf(player.getId());
         boolean burnout = old.spend(tick, dash.cost(), 0).burnoutTicks(tick) > 0L;
         AstaSkillRules.StrainAfterResult after = AstaSkillRules.onStrainCutAfter(build, tick, false, burnout, wielderId);
         player.setData(CloverAttachments.ANTI_MAGIC_STRAIN, old.spend(tick, dash.cost(), after.recoveryEarlyTicks()));
         CloverAstaKit.emitCues(player, player, dash.cues(), player.position().add(0.0, 1.0, 0.0), player.getYRot());
         CloverAstaKit.emitCues(player, player, after.cues(), player.position().add(0.0, 1.0, 0.0), player.getYRot());
         CloverAntiMagicRules.Cuts cuts = (CloverAntiMagicRules.Cuts)player.getData(CloverAttachments.ANTI_MAGIC_CUTS);
         cuts.charge(tick, Long.MIN_VALUE, piece, false);
         return cuts.firstMark(piece) ? CloverAntiMagicStrain.Cut.FRACTURE : CloverAntiMagicStrain.Cut.CUT;
      }
   }

   public static boolean burnout(Player player) {
      return state(player).burnoutTicks(player.level().getGameTime()) > 0L;
   }

   public static void shed(ServerPlayer player, int amount) {
      CloverAntiMagicRules.Meter old = state(player);
      CloverAntiMagicRules.Meter next = old.shed(player.level().getGameTime(), amount);
      if (next != old) {
         player.setData(CloverAttachments.ANTI_MAGIC_STRAIN, next);
      }
   }

   public static boolean tryDeflect(ServerPlayer player, ClashContacts.Key piece) {
      long tick = player.level().getGameTime();
      CloverAntiMagicRules.Meter old = state(player);
      if (old.burnoutTicks(tick) > 0L) {
         return false;
      } else {
         player.setData(CloverAttachments.ANTI_MAGIC_STRAIN, old.spend(tick, CloverAntiMagicRules.deflectCost(piece.move()), 0));
         return true;
      }
   }

   public static enum Cut {
      DENIED,
      CUT,
      FRACTURE;
   }
}
