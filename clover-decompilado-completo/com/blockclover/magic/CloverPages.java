package com.blockclover.magic;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.HitStun;
import com.blockclover.network.CastPagePayload;
import com.blockclover.network.CloverNetwork;
import com.blockclover.network.NewBookMomentPayload;
import com.blockclover.network.PickMovePayload;
import com.blockclover.network.SelectGrimoirePayload;
import com.blockclover.network.UnlockDisplayPayload;
import com.blockclover.network.UnlockShownPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestStage;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jspecify.annotations.Nullable;

public final class CloverPages {
   private static final Map<UUID, Long> LAST_PICK = new HashMap<>();
   private static final Map<UUID, Long> LAST_CAST = new HashMap<>();
   private static final Set<UUID> QA_OPEN = new HashSet<>();

   private CloverPages() {
   }

   public static void qaOpenAll(ServerPlayer player) {
      if (!Boolean.getBoolean("blockclover.clientAudit") && !Boolean.getBoolean("blockclover.serverAudit")) {
         throw new IllegalStateException("qaOpenAll is for QA runs only");
      } else {
         QA_OPEN.add(player.getUUID());
         refresh(player);
      }
   }

   static void register() {
      PagePresentation.register();
      NeoForge.EVENT_BUS.addListener(e -> onJoin(e.getEntity()));
      NeoForge.EVENT_BUS.addListener(e -> onJoin(e.getEntity()));
      NeoForge.EVENT_BUS.addListener(e -> onJoin(e.getEntity()));
      NeoForge.EVENT_BUS.addListener(e -> {
         LAST_PICK.remove(e.getEntity().getUUID());
         LAST_CAST.remove(e.getEntity().getUUID());
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         LAST_PICK.clear();
         LAST_CAST.clear();
         QA_OPEN.clear();
      });
      NeoForge.EVENT_BUS
         .addListener(
            e -> {
               if (e.getSlot() == EquipmentSlot.MAINHAND
                  && e.getEntity() instanceof ServerPlayer player
                  && (e.getFrom().getItem() instanceof CloverGrimoireItem || e.getTo().getItem() instanceof CloverGrimoireItem)) {
                  refresh(player);
               }
            }
         );
   }

   public static void payloads(PayloadRegistrar registrar) {
      registrar.playToServer(SelectGrimoirePayload.TYPE, SelectGrimoirePayload.CODEC, CloverNetwork.fromPlayer(SelectGrimoirePayload::handle));
      registrar.playToServer(PickMovePayload.TYPE, PickMovePayload.STREAM_CODEC, CloverNetwork.fromPlayer(PickMovePayload::handle));
      registrar.playToServer(CastPagePayload.TYPE, CastPagePayload.STREAM_CODEC, CloverNetwork.fromPlayer(CastPagePayload::handle));
      registrar.playToServer(UnlockShownPayload.TYPE, UnlockShownPayload.STREAM_CODEC, UnlockShownPayload::handle);
      registrar.playToServer(UnlockDisplayPayload.TYPE, UnlockDisplayPayload.CODEC, UnlockDisplayPayload::handle);
      registrar.playToServer(NewBookMomentPayload.TYPE, NewBookMomentPayload.CODEC, NewBookMomentPayload::handle);
   }

   private static void onJoin(Player player) {
      if (player instanceof ServerPlayer server) {
         refresh(server);
      }
   }

   public static boolean unlocked(Player player, String moveId) {
      String book = GrimoirePathRules.bookOf(moveId);
      if (book == null) {
         CloverGrimoires.Book owner = owner(moveId);
         if (owner != null) {
            book = owner.id();
         }
      }

      return player instanceof ServerPlayer server
         ? unlocked(server, book, book == null ? List.of() : steps(server, book), moveId)
         : ((PageLocks)player.getData(CloverAttachments.PAGE_LOCKS)).allows(book, moveId);
   }

   private static boolean unlocked(ServerPlayer player, @Nullable String book, List<GrimoireUnlockRules.StepState> steps, String moveId) {
      if (QA_OPEN.contains(player.getUUID())) {
         return true;
      } else if (!steps.isEmpty() || book != null && GrimoirePoolRules.entry(book) != null) {
         GrimoireUnlockRules.StepState step = GrimoireUnlockRules.of(steps, moveId);
         return step != null && step.open();
      } else {
         return QuestStage.pageUnlocked(player, moveId);
      }
   }

   public static boolean isQaOpen(ServerPlayer player) {
      return QA_OPEN.contains(player.getUUID());
   }

   public static List<GrimoireUnlockRules.StepState> steps(ServerPlayer player, String book) {
      return GrimoireUnlockRules.pathState(
         GrimoirePathRules.steps(book),
         CloverStats.stats(player).level(),
         quest -> QuestService.finished(player, quest),
         book.equals("mimosa") ? ((UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS)).known() : Set.of()
      );
   }

   public static Set<String> openIds(ServerPlayer player, String book, Predicate<String> finished) {
      Set<String> out = new LinkedHashSet<>();
      boolean qa = QA_OPEN.contains(player.getUUID());
      List<GrimoireUnlockRules.StepState> steps = GrimoireUnlockRules.pathState(
         GrimoirePathRules.steps(book),
         CloverStats.stats(player).level(),
         finished,
         book.equals("mimosa") ? ((UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS)).known() : Set.of()
      );

      for (GrimoireUnlockRules.StepState step : steps) {
         if (qa || step.open()) {
            out.add(step.move());
         }
      }

      CloverGrimoires.Book def = CloverGrimoires.book(book);
      if (def != null) {
         boolean useQuestStage = !qa && steps.isEmpty() && GrimoirePoolRules.entry(book) == null;
         if (qa || useQuestStage) {
            for (CloverGrimoires.Move move : def.moves()) {
               if (qa || QuestStage.pageUnlocked(player, move.id())) {
                  out.add(move.id());
               }
            }

            if (def.mode() != null && (qa || QuestStage.pageUnlocked(player, def.mode()))) {
               out.add(def.mode());
            }
         }
      }

      return Set.copyOf(out);
   }

   @Nullable
   private static CloverGrimoires.Book owner(String moveId) {
      for (CloverGrimoires.Book book : CloverGrimoires.books()) {
         if (book.page(moveId) != null || moveId.equals(book.mode())) {
            return book;
         }
      }

      return null;
   }

   public static void used(ServerPlayer player, String moveId) {
      UnlockMarks marks = (UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS);
      if (marks.fresh().contains(moveId)) {
         player.setData(
            CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), GrimoireUnlockRules.remove(marks.fresh(), moveId), marks.pending())
         );
         refresh(player);
      }
   }

   static void shown(ServerPlayer player, String moveId) {
      UnlockMarks marks = (UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS);
      if (marks.pending().contains(moveId)) {
         player.setData(
            CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), marks.fresh(), GrimoireUnlockRules.remove(marks.pending(), moveId))
         );
         refresh(player);
      }
   }

   static List<String> queueWritten(ServerPlayer player, String book) {
      List<String> written = steps(player, book).stream().filter(GrimoireUnlockRules.StepState::open).map(GrimoireUnlockRules.StepState::move).toList();
      if (!written.isEmpty()) {
         UnlockMarks marks = (UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS);
         List<String> path = GrimoirePathRules.paths().getOrDefault(book, List.of());
         List<String> pending = new ArrayList<>(marks.pending());
         pending.removeAll(path);
         pending.addAll(written);
         player.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), marks.fresh(), pending));
      }

      return written;
   }

   public static int page(Player player, CloverGrimoires.Book book) {
      return CloverMovePickRules.page(
         ((MovePicks)player.getData(CloverAttachments.MOVE_PICKS)).page(book.id()), book.moves().size(), page -> unlocked(player, book.moves().get(page).id())
      );
   }

   @Nullable
   public static CloverGrimoires.Move move(Player player, CloverGrimoires.Book book) {
      int page = page(player, book);
      return page < 0 ? null : book.moves().get(page);
   }

   public static CloverMovePickRules.Refusal pick(ServerPlayer player, int page) {
      return pick(player, page, CloverPlayerGrimoire.equipped(player), LAST_PICK);
   }

   public static boolean cast(ServerPlayer player, int page) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
      boolean cast = pick(player, page, book, LAST_CAST) == CloverMovePickRules.Refusal.NONE
         && free(player)
         && CloverCastService.tryCast(player, player.level(), InteractionHand.MAIN_HAND, book, book.moves().get(page));
      if (cast) {
         used(player, book.moves().get(page).id());
      }

      return cast;
   }

   public static boolean free(ServerPlayer player) {
      return freeOfLocks(player)
         && (
            !player.getMainHandItem().isEmpty() && !(player.getMainHandItem().getItem() instanceof CloverGrimoireItem)
               || CommonHooks.onItemRightClick(player, InteractionHand.MAIN_HAND) == null
         );
   }

   public static boolean freeOfLocks(ServerPlayer player) {
      QuestState story = QuestService.state(player);
      return !player.isUsingItem()
         && !player.isSleeping()
         && player.containerMenu == player.inventoryMenu
         && (story == null || story.session == null)
         && HitStun.canAct(player)
         && !CloverCeremony.planted(player)
         && !CloverRaceRoll.held(player)
         && !CloverTaskLock.active(player);
   }

   public static boolean canChangeBook(ServerPlayer player) {
      return player.isAlive()
         && !player.isSpectator()
         && free(player)
         && !CloverModeService.active(player.getUUID())
         && !CloverCastService.drawing(player.getUUID(), player.level().getGameTime())
         && !CloverMarsCombat.busy(player)
         && !CloverHeathCombat.busy(player)
         && !CloverLuckCombat.busy(player);
   }

   public static void selectBook(ServerPlayer player, String id) {
      CloverGrimoires.Book book = CloverGrimoires.book(id);
      if (book != null && CloverPlayerGrimoire.of(player).books().contains(id) && book != CloverPlayerGrimoire.owned(player) && canChangeBook(player)) {
         long now = player.level().getGameTime();
         Long previous = LAST_PICK.get(player.getUUID());
         if (previous == null || now - previous >= 4L) {
            LAST_PICK.put(player.getUUID(), now);
            CloverPlayerGrimoire.bind(player, book);
         }
      }
   }

   private static CloverMovePickRules.Refusal pick(ServerPlayer player, int page, @Nullable CloverGrimoires.Book book, Map<UUID, Long> last) {
      if (CloverTaskLock.sceneActive(player)) {
         return CloverMovePickRules.Refusal.LOCKED;
      } else {
         long now = player.level().getGameTime();
         CloverMovePickRules.Refusal refusal = CloverMovePickRules.check(
            player.isAlive(),
            player.isSpectator(),
            book == null ? -1 : book.moves().size(),
            page,
            i -> unlocked(player, book.moves().get(i).id()),
            now,
            last.getOrDefault(player.getUUID(), Long.MIN_VALUE)
         );
         if (refusal == CloverMovePickRules.Refusal.NONE) {
            last.put(player.getUUID(), now);
            MovePicks picks = (MovePicks)player.getData(CloverAttachments.MOVE_PICKS);
            if (picks.page(book.id()) != page) {
               player.setData(CloverAttachments.MOVE_PICKS, picks.with(book.id(), page));
            }
         }

         return refusal;
      }
   }

   public static void refresh(ServerPlayer player) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
      PageLocks locks = PageLocks.NONE;
      if (book != null) {
         List<GrimoireUnlockRules.StepState> steps = steps(player, book.id());
         UnlockMarks marks = (UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS);
         if (!steps.isEmpty()) {
            if (book.id().equals("mimosa") && marks.known().contains("mimosa_flower_of_truth") && !marks.known().contains("mimosa_flowerbud_shot")) {
               MovePicks picks = (MovePicks)player.getData(CloverAttachments.MOVE_PICKS);
               int pick = CloverMovePickRules.migrateMimosa(picks.page(book.id()), book.moves().stream().map(CloverGrimoires.Move::id).toList());
               player.setData(CloverAttachments.MOVE_PICKS, picks.with(book.id(), pick));
            }

            UnlockMarks next = marks;
            List<String> opened = GrimoireUnlockRules.newlyOpen(steps, marks.known());
            if (!marks.books().contains(book.id())) {
               Set<String> books = new HashSet<>(marks.books());
               books.add(book.id());
               next = new UnlockMarks(books, plus(marks.known(), opened), marks.fresh(), marks.pending());
            } else if (!opened.isEmpty()) {
               next = new UnlockMarks(
                  marks.books(),
                  plus(marks.known(), opened),
                  GrimoireUnlockRules.append(marks.fresh(), opened),
                  GrimoireUnlockRules.append(marks.pending(), opened)
               );
            }

            if (!next.equals(marks)) {
               player.setData(CloverAttachments.UNLOCK_MARKS, next);
               marks = next;
            }
         }

         locks = snapshot(player, book, steps, marks);
      }

      if (!locks.equals(player.getData(CloverAttachments.PAGE_LOCKS))) {
         player.setData(CloverAttachments.PAGE_LOCKS, locks);
      }

      CloverSkills.onContextChanged(player);
   }

   public static PageLocks snapshot(ServerPlayer player, CloverGrimoires.Book book) {
      return snapshot(player, book, steps(player, book.id()), (UnlockMarks)player.getData(CloverAttachments.UNLOCK_MARKS));
   }

   private static PageLocks snapshot(ServerPlayer player, CloverGrimoires.Book book, List<GrimoireUnlockRules.StepState> steps, UnlockMarks marks) {
      Set<String> locked = new HashSet<>();

      for (CloverGrimoires.Move move : book.moves()) {
         if (!unlocked(player, book.id(), steps, move.id())) {
            locked.add(move.id());
         }
      }

      if (book.mode() != null && !unlocked(player, book.id(), steps, book.mode())) {
         locked.add(book.mode());
      }

      List<String> onPath = GrimoirePathRules.paths().getOrDefault(book.id(), List.of());
      Set<String> quests = new HashSet<>();
      steps.stream().filter(GrimoireUnlockRules.StepState::questDone).forEach(s -> quests.add(s.step().quest()));
      return new PageLocks(
         book.id(), locked, quests, marks.fresh().stream().filter(onPath::contains).toList(), marks.pending().stream().filter(onPath::contains).toList()
      );
   }

   private static Set<String> plus(Set<String> set, List<String> more) {
      Set<String> out = new HashSet<>(set);
      out.addAll(more);
      return out;
   }
}
