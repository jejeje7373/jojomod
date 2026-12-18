package com.blockclover.magic;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.cutscene.HageOverlookCutscene;
import com.blockclover.cutscene.RevchiAmbushCutscene;
import com.blockclover.farming.CloverFarming;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.people.RevchiFarewell;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverRaceRoll;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

public final class PagePresentation {
   private static final Map<UUID, PagePresentation.Run> ACTIVE = new HashMap<>();
   private static final Map<UUID, String> ACCEPTED = new HashMap<>();
   private static long nextToken;

   private PagePresentation() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LivingIncomingDamageEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && active(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p && active(p)) {
            tick(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            pause(p);
            ACCEPTED.remove(p.getUUID());
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            pause(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getOriginal() instanceof ServerPlayer p && e.getEntity() instanceof ServerPlayer next && active(p)) {
            pause(p);
            next.setData(CloverAttachments.PAGE_BOOKMARKS, (Map)p.getData(CloverAttachments.PAGE_BOOKMARKS));
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         ACTIVE.clear();
         ACCEPTED.clear();
      });
   }

   public static void accepted(ServerPlayer p, String book) {
      ACCEPTED.put(p.getUUID(), book);
   }

   public static void presentBook(ServerPlayer p) {
      String book = ACCEPTED.remove(p.getUUID());
      CloverGrimoires.Book bound = CloverPlayerGrimoire.owned(p);
      if (book != null && !active(p) && bound != null && bound.id().equals(book)) {
         List<String> pages = CloverPages.queueWritten(p, book);
         if (!pages.isEmpty()) {
            bookmark(p, book, new PagePresentation.Clock(book, pages, 0, -1L, CloverMeleeCombo.bookBattle(p), false, 0L, true));
            CloverPages.refresh(p);
         }
      }
   }

   static boolean presentingBound(Player p) {
      List<String> books = CloverPlayerGrimoire.of(p).books();
      if (books.isEmpty()) {
         return false;
      } else {
         String bound = books.getFirst();
         PagePresentation.Clock clock = (PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK);
         if (clock.newBook() && clock.book().equals(bound)) {
            return true;
         } else if (p.level().isClientSide()) {
            return false;
         } else {
            PagePresentation.Clock saved = (PagePresentation.Clock)((Map)p.getData(CloverAttachments.PAGE_BOOKMARKS)).get(bound);
            return saved != null
               && saved.newBook()
               && saved.moves().stream().anyMatch(((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).pending()::contains);
         }
      }
   }

   public static boolean active(ServerPlayer player) {
      return ACTIVE.containsKey(player.getUUID());
   }

   public static void clear(ServerPlayer p) {
      ACTIVE.remove(p.getUUID());
      ACCEPTED.remove(p.getUUID());
      p.removeData(CloverAttachments.PAGE_CLOCK);
      p.removeData(CloverAttachments.PAGE_BOOKMARKS);
   }

   private static boolean available(ServerPlayer p) {
      return p.isAlive()
         && !p.isSpectator()
         && !p.isSleeping()
         && !p.isPassenger()
         && p.containerMenu == p.inventoryMenu
         && !CloverRaceRoll.held(p)
         && !CloverFarming.inKitchenTask(p)
         && !CloverCeremony.scheduled(p)
         && !QuestService.dialogueOpen(p)
         && !RevchiFarewell.presenting(p)
         && !RevchiAmbushCutscene.active(p)
         && !HageOverlookCutscene.active(p);
   }

   public static void ready(ServerPlayer p) {
      ready(p, false);
   }

   public static void ready(ServerPlayer p, boolean frontView) {
      if (!active(p) && available(p)) {
         CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(p);
         if (book != null) {
            PageLocks pending = (PageLocks)p.getData(CloverAttachments.PAGE_LOCKS);
            if (book.id().equals(pending.book()) && !pending.pending().isEmpty()) {
               PagePresentation.Clock offered = (PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK);
               if (offered.token() == 0L || !offered.matches(book.id(), pending.pending())) {
                  PagePresentation.Clock saved = (PagePresentation.Clock)((Map)p.getData(CloverAttachments.PAGE_BOOKMARKS)).get(book.id());
                  PagePresentation.Clock clock = saved != null && saved.matches(book.id(), pending.pending())
                     ? saved
                     : new PagePresentation.Clock(book.id(), pending.pending(), 0, -1L, CloverMeleeCombo.bookBattle(p), frontView);
                  p.setData(CloverAttachments.PAGE_CLOCK, clock.offer(++nextToken));
               }
            }
         }
      }
   }

   public static void display(ServerPlayer p, long token, boolean visible) {
      PagePresentation.Clock offered = (PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK);
      if (token != 0L && token == offered.token()) {
         if (visible) {
            if (!active(p)) {
               PageLocks pending = (PageLocks)p.getData(CloverAttachments.PAGE_LOCKS);
               if (available(p) && CloverPlayerGrimoire.is(p, offered.book()) && offered.matches(pending.book(), pending.pending())) {
                  PagePresentation.Clock clock = offered.at(offered.elapsed(), p.level().getGameTime());
                  UnlockMomentMotion.Plan plan = UnlockMomentMotion.momentPlan(UnlockMomentMotion.data(clock.newBook()), clock.moves().size());
                  ACTIVE.put(p.getUUID(), new PagePresentation.Run(p.position(), plan));
                  p.setData(CloverAttachments.PAGE_CLOCK, clock);
                  bookmark(p, clock.book(), clock.at(clock.elapsed(), -1L));
                  CloverTaskLock.enter(p);
                  tick(p);
               } else {
                  p.removeData(CloverAttachments.PAGE_CLOCK);
               }
            }
         } else {
            if (!active(p) || !available(p) || !CloverPlayerGrimoire.is(p, offered.book())) {
               pause(p);
            }
         }
      }
   }

   public static void advance(ServerPlayer p, String move) {
      PagePresentation.Run run = ACTIVE.get(p.getUUID());
      if (run != null) {
         PagePresentation.Clock clock = (PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK);
         int index = clock.moves().indexOf(move);
         if (index >= 0) {
            UnlockMomentMotion.Page page = run.plan().pages().get(index);
            long now = p.level().getGameTime();
            double seconds = clock.age(now) / 20.0;
            UnlockMomentMotion.Data data = UnlockMomentMotion.data(clock.newBook());
            double to = data.skipAll()
               ? UnlockMomentMotion.continueAt(data, run.plan(), seconds)
               : (UnlockMomentMotion.canContinue(data, page, seconds) && seconds < page.hold() ? page.hold() : Double.NaN);
            if (!Double.isNaN(to)) {
               PagePresentation.Clock advanced = clock.at((int)Math.ceil(to * 20.0), now);
               p.setData(CloverAttachments.PAGE_CLOCK, advanced);
               bookmark(p, clock.book(), advanced.at(advanced.elapsed(), -1L));
               tick(p);
            }
         }
      }
   }

   private static void tick(ServerPlayer p) {
      PagePresentation.Run run = ACTIVE.get(p.getUUID());
      PagePresentation.Clock clock = (PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK);
      if (clock.token() != 0L && available(p) && CloverPlayerGrimoire.is(p, clock.book())) {
         int elapsed = clock.age(p.level().getGameTime());
         double seconds = elapsed / 20.0;

         for (int i = 0; i < clock.moves().size(); i++) {
            double at = i + 1 == clock.moves().size() ? run.plan().end() : run.plan().pages().get(i).hold();
            if (seconds < at) {
               break;
            }

            CloverPages.shown(p, clock.moves().get(i));
         }

         if (seconds >= run.plan().end()) {
            ACTIVE.remove(p.getUUID());
            bookmark(p, clock.book(), null);
            p.removeData(CloverAttachments.PAGE_CLOCK);
            if (clock.newBook()) {
               CloverPages.refresh(p);
            }
         } else {
            if (elapsed > clock.elapsed() && elapsed % 20 == 0) {
               bookmark(p, clock.book(), clock.at(elapsed, -1L));
            }

            p.setSprinting(false);
            p.setDeltaMovement(Vec3.ZERO);
            if (p.position().distanceToSqr(run.feet()) > 0.0025) {
               p.connection.teleport(new PositionMoveRotation(run.feet(), Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT));
            }
         }
      } else {
         pause(p);
      }
   }

   private static void pause(ServerPlayer p) {
      PagePresentation.Clock clock = (PagePresentation.Clock)p.getData(CloverAttachments.PAGE_CLOCK);
      if (ACTIVE.remove(p.getUUID()) != null) {
         int age = Math.max(clock.elapsed() + 1, clock.age(p.level().getGameTime()));
         bookmark(p, clock.book(), clock.at(age, -1L));
      }

      if (clock.token() != 0L) {
         p.removeData(CloverAttachments.PAGE_CLOCK);
      }
   }

   private static void bookmark(ServerPlayer p, String book, PagePresentation.Clock clock) {
      HashMap<String, PagePresentation.Clock> saved = new HashMap<>(
         (Map<? extends String, ? extends PagePresentation.Clock>)p.getData(CloverAttachments.PAGE_BOOKMARKS)
      );
      if (clock == null) {
         saved.remove(book);
      } else {
         saved.put(book, clock.offer(0L));
      }

      if (saved.isEmpty()) {
         p.removeData(CloverAttachments.PAGE_BOOKMARKS);
      } else {
         p.setData(CloverAttachments.PAGE_BOOKMARKS, Map.copyOf(saved));
      }
   }

   public record Clock(String book, List<String> moves, int elapsed, long since, boolean battle, boolean frontView, long token, boolean newBook) {
      public static final PagePresentation.Clock NONE = new PagePresentation.Clock("", List.of(), 0, -1L, false, false);
      public static final Codec<PagePresentation.Clock> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("book").forGetter(PagePresentation.Clock::book),
               Codec.STRING.listOf().fieldOf("moves").forGetter(PagePresentation.Clock::moves),
               Codec.INT.fieldOf("elapsed").forGetter(PagePresentation.Clock::elapsed),
               Codec.LONG.fieldOf("since").forGetter(PagePresentation.Clock::since),
               Codec.BOOL.optionalFieldOf("battle", false).forGetter(PagePresentation.Clock::battle),
               Codec.BOOL.optionalFieldOf("front_view", false).forGetter(PagePresentation.Clock::frontView),
               Codec.LONG.optionalFieldOf("token", 0L).forGetter(PagePresentation.Clock::token),
               Codec.BOOL.optionalFieldOf("new_book", false).forGetter(PagePresentation.Clock::newBook)
            )
            .apply(i, PagePresentation.Clock::new)
      );

      public Clock(String book, List<String> moves, int elapsed, long since, boolean battle, boolean frontView, long token, boolean newBook) {
         moves = List.copyOf(moves);
         this.book = book;
         this.moves = moves;
         this.elapsed = elapsed;
         this.since = since;
         this.battle = battle;
         this.frontView = frontView;
         this.token = token;
         this.newBook = newBook;
      }

      public Clock(String book, List<String> moves, int elapsed, long since, boolean battle, boolean frontView) {
         this(book, moves, elapsed, since, battle, frontView, 0L, false);
      }

      public int age(long tick) {
         return (int)Math.min(2147483647L, this.elapsed + (this.since < 0L ? 0L : Math.max(0L, tick - this.since)));
      }

      PagePresentation.Clock at(int offset, long tick) {
         return new PagePresentation.Clock(this.book, this.moves, offset, tick, this.battle, this.frontView, this.token, this.newBook);
      }

      PagePresentation.Clock offer(long id) {
         return new PagePresentation.Clock(this.book, this.moves, this.elapsed, -1L, this.battle, this.frontView, id, this.newBook);
      }

      public boolean matches(String edition, List<String> pending) {
         return this.book.equals(edition) && this.moves.stream().anyMatch(pending::contains);
      }
   }

   private record Run(Vec3 feet, UnlockMomentMotion.Plan plan) {
   }
}
