package com.blockclover.client.magic.unlock;

import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.magic.GrimoireUnlockRules;
import com.blockclover.magic.PageLocks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public final class ClientUnlocks {
   private ClientUnlocks() {
   }

   public static PageLocks locks(Player player) {
      return (PageLocks)player.getData(CloverAttachments.PAGE_LOCKS);
   }

   public static boolean isNew(Player player, String moveId) {
      return locks(player).fresh().contains(moveId);
   }

   public static List<GrimoireUnlockRules.StepState> steps(Player player, String bookId) {
      PageLocks locks = locks(player);
      return !bookId.equals(locks.book()) ? List.of() : steps(locks, CloverStats.stats(player).level());
   }

   public static List<GrimoireUnlockRules.StepState> steps(PageLocks locks, int level) {
      return GrimoireUnlockRules.pathState(GrimoirePathRules.steps(locks.book()), level, locks.quests()::contains)
         .stream()
         .map(step -> new GrimoireUnlockRules.StepState(step.step(), step.levelDone(), step.questDone(), step.later(), !locks.moves().contains(step.move())))
         .toList();
   }

   @Nullable
   public static GrimoireUnlockRules.StepState next(Player player, String bookId) {
      return GrimoireUnlockRules.nextStep(steps(player, bookId));
   }

   public static List<ClientUnlocks.Need> needs(Player player, String bookId, String moveId) {
      GrimoireUnlockRules.StepState step = GrimoireUnlockRules.of(steps(player, bookId), moveId);
      return step != null && !step.open() ? needs(step, CloverStats.stats(player).level()) : List.of();
   }

   public static List<ClientUnlocks.Need> needs(GrimoireUnlockRules.StepState step, int level) {
      ClientUnlocks.Need lvl = new ClientUnlocks.Need(
         step.levelDone(),
         I18n.get("blockclover.hud.unlock.need.level", new Object[]{step.step().level()}),
         step.levelDone() ? null : I18n.get("blockclover.hud.unlock.need.you_are", new Object[]{level})
      );
      ClientUnlocks.Need story = step.later()
         ? new ClientUnlocks.Need(step.questDone(), I18n.get("blockclover.hud.unlock.need.later", new Object[0]), null)
         : new ClientUnlocks.Need(step.questDone(), I18n.get("blockclover.hud.unlock.need.finish", new Object[]{questTitle(step.step().quest())}), null);
      return List.of(lvl, story);
   }

   public static String questTitle(String quest) {
      return I18n.get(GrimoirePathRules.questTitleKey(quest), new Object[0]).toUpperCase(Locale.ROOT);
   }

   public static String line(String moveId) {
      return I18n.get("blockclover.move." + moveId + ".line", new Object[0]);
   }

   public record Need(boolean done, String text, @Nullable String note) {
   }
}
