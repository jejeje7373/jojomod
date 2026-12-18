package com.blockclover.ceremony;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.network.CeremonyStatePayload;
import com.blockclover.network.GrimoireRevealPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.people.StoryHooks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageWorld;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverCeremony {
   private static final Map<UUID, CloverCeremony.Visit> VISITS = new HashMap<>();
   private static final Map<UUID, Long> LAST_START = new HashMap<>();
   private static final Set<UUID> RUNNING = new HashSet<>();
   private static final Set<UUID> WAITING_FOR_REENTRY = new HashSet<>();
   private static final Set<UUID> AWAITING_DEPARTURE = new HashSet<>();

   private CloverCeremony() {
   }

   public static void register() {
      BlockClover.LOGGER.info("Loaded Hage grimoire ceremony at {}", CeremonySite.MARK);
      NeoForge.EVENT_BUS.addListener(ServerStartingEvent.class, e -> {
         if (CloverServerConfig.updateInitialTowerTable()) {
            BlockClover.LOGGER.info("Updated the Dec 11 tower preview to the final tier weights");
         }
      });
      NeoForge.EVENT_BUS.addListener(CloverCeremony::tick);
      NeoForge.EVENT_BUS.addListener(PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            reconnect(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(PlayerRespawnEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            reconnect(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(PlayerChangedDimensionEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            CloverCeremony.Visit v = VISITS.get(p.getUUID());
            if (v == null || v.rehearsal == null || v.rehearsal.spoken() || v.startTick >= 0L) {
               clear(p);
            }

            checkDeparture(p);
            sync(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(LivingDeathEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            clear(p);
            sync(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(PlayerLoggedOutEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            checkDeparture(p);
            clear(p);
            LAST_START.remove(p.getUUID());
            AWAITING_DEPARTURE.remove(p.getUUID());
         }
      });
      NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> {
         RUNNING.clear();
         VISITS.clear();
         WAITING_FOR_REENTRY.clear();
         LAST_START.clear();
         AWAITING_DEPARTURE.clear();
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RightClickBlock.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && planted(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RightClickItem.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && planted(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LeftClickBlock.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && planted(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, EntityInteract.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && planted(p)) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, AttackEntityEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && planted(p)) {
            e.setCanceled(true);
         }
      });
   }

   public static CeremonyProgress progress(ServerPlayer p) {
      return (CeremonyProgress)p.getData(CloverAttachments.HAGE_CEREMONY);
   }

   @Nullable
   public static CeremonyProgress extraAward(ServerPlayer p) {
      return (CeremonyProgress)p.getExistingDataOrNull(CloverAttachments.HAGE_CEREMONY_AWARD);
   }

   private static CeremonyProgress paidProgress(ServerPlayer p) {
      CeremonyProgress award = extraAward(p);
      return award == null ? progress(p) : award;
   }

   private static CeremonyProgress effective(ServerPlayer p, CloverCeremony.Visit v) {
      return v != null && v.rehearsal != null ? v.rehearsal : paidProgress(p);
   }

   private static void save(ServerPlayer p, CloverCeremony.Visit v, CeremonyProgress state) {
      if (v != null && v.rehearsal != null) {
         v.rehearsal = state;
      } else {
         p.setData(p.hasData(CloverAttachments.HAGE_CEREMONY_AWARD) ? CloverAttachments.HAGE_CEREMONY_AWARD : CloverAttachments.HAGE_CEREMONY, state);
      }
   }

   public static CeremonyStatePayload snapshot(ServerPlayer p) {
      CloverCeremony.Visit v = VISITS.get(p.getUUID());
      CeremonyProgress state = effective(p, v);
      return new CeremonyStatePayload(
         state.spoken(),
         state.received(),
         state.leaf(),
         state.book(),
         v == null ? -1L : v.talkTick,
         v == null ? -1L : v.startTick,
         v == null ? Vec3.ZERO : v.feet,
         v == null ? 0.0F : v.yaw,
         state.deliveryPending(),
         v != null && v.rehearsal != null,
         state.departed()
      );
   }

   private static void sync(ServerPlayer p) {
      PacketDistributor.sendToPlayer(p, snapshot(p), new CustomPacketPayload[0]);
   }

   private static void clear(ServerPlayer p) {
      RUNNING.remove(p.getUUID());
      VISITS.remove(p.getUUID());
      WAITING_FOR_REENTRY.remove(p.getUUID());
      closeDeliveredAward(p);
   }

   private static void closeDeliveredAward(ServerPlayer p) {
      CeremonyProgress award = extraAward(p);
      if (award != null && award.received() && !award.deliveryPending()) {
         p.removeData(CloverAttachments.HAGE_CEREMONY_AWARD);
      }
   }

   private static void awaitReentry(ServerPlayer p) {
      if (!paidProgress(p).received() && eligible(p) && CeremonySite.near(p.position(), CeremonySite.MARK, 1.35)) {
         WAITING_FOR_REENTRY.add(p.getUUID());
      }
   }

   private static void migrate(ServerPlayer p) {
      CeremonyProgress story = progress(p);
      CeremonyProgress migrated = story.migrate(() -> rollLeaf(p, 3));
      if (migrated != story) {
         p.setData(CloverAttachments.HAGE_CEREMONY, migrated);
      }

      CeremonyProgress extra = extraAward(p);
      if (extra != null) {
         CeremonyProgress next = extra.migrate(() -> rollLeaf(p, 3));
         if (next != extra) {
            p.setData(CloverAttachments.HAGE_CEREMONY_AWARD, next);
         }
      }
   }

   private static void reconnect(ServerPlayer p) {
      migrate(p);
      restoreBooks(p);
      clear(p);
      if (!checkDeparture(p)) {
         AWAITING_DEPARTURE.add(p.getUUID());
      } else {
         AWAITING_DEPARTURE.remove(p.getUUID());
      }

      if (CeremonyProgress.validLeaf(paidProgress(p).leaf())) {
         awaitReentry(p);
      }

      sync(p);
   }

   private static boolean checkDeparture(ServerPlayer p) {
      CeremonyProgress receipt = progress(p);
      if (receipt.received() && !receipt.departed() && receipt.schema() == 2) {
         boolean outside = p.level().dimension() != HageWorld.LEVEL || !CeremonySite.insideCeremonyDoors(p.position());
         if (!outside && p.tickCount % 20 == 0) {
            QuestState story = QuestService.state(p);
            outside = story != null && story.started && QuestRules.isDone(story, "prelude/m6");
         }

         if (!outside) {
            return false;
         } else {
            p.setData(CloverAttachments.HAGE_CEREMONY, receipt.leaveTower());
            return true;
         }
      } else {
         return true;
      }
   }

   private static void restoreBooks(ServerPlayer p) {
      CeremonyProgress story = progress(p);
      CeremonyProgress extra = extraAward(p);
      CloverGrimoires.Book previous = CloverPlayerGrimoire.owned(p);
      ItemStack hand = p.getMainHandItem();
      String heldEdition = hand.getItem() instanceof CloverGrimoireItem held && CeremonyBookAppearance.matches(hand, held.book().id())
         ? held.book().id()
         : null;
      Inventory inventory = p.getInventory();

      for (int i = 0; i < inventory.getContainerSize(); i++) {
         ItemStack stack = inventory.getItem(i);
         if (stack.getItem() instanceof CloverGrimoireItem item && CeremonyBookAppearance.matches(stack, item.book().id())) {
            CloverPlayerGrimoire.bind(p, item.book());
            inventory.setItem(i, ItemStack.EMPTY);
            inventory.setChanged();
         }
      }

      if (story.schema() == 2 && story.received()) {
         CloverGrimoires.Book book = CloverGrimoires.book(story.book());
         if (book != null) {
            CloverPlayerGrimoire.acquire(p, book);
         }

         if (story.canDeliver()) {
            p.setData(CloverAttachments.HAGE_CEREMONY, story.delivered());
         }
      }

      if (previous != null) {
         CloverPlayerGrimoire.bind(p, previous);
      } else if (heldEdition != null) {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book(heldEdition));
      }

      if (extra != null && extra.schema() == 2 && extra.received()) {
         CloverGrimoires.Book bookx = CloverGrimoires.book(extra.book());
         if (bookx != null) {
            CloverPlayerGrimoire.acquire(p, bookx);
         }

         if (extra.canDeliver()) {
            p.setData(CloverAttachments.HAGE_CEREMONY_AWARD, extra.delivered());
         }
      }
   }

   public static boolean planted(ServerPlayer p) {
      CloverCeremony.Visit v = VISITS.get(p.getUUID());
      return v != null && v.planted;
   }

   public static boolean storyActive(ServerPlayer p) {
      CloverCeremony.Visit v = VISITS.get(p.getUUID());
      return v != null && v.planted && v.rehearsal == null;
   }

   public static boolean scheduled(ServerPlayer p) {
      return RUNNING.contains(p.getUUID());
   }

   public static boolean preview(ServerPlayer p, int leaf) {
      return CeremonyProgress.validLeaf(leaf) && preview(p, rollLeaf(p, leaf));
   }

   public static boolean preview(ServerPlayer p, GrimoirePoolRules.Entry book) {
      if (RUNNING.contains(p.getUUID())) {
         return false;
      } else {
         CloverCeremony.Visit v = new CloverCeremony.Visit();
         v.rehearsal = CeremonyProgress.NEW.reserve(book);
         WAITING_FOR_REENTRY.remove(p.getUUID());
         VISITS.put(p.getUUID(), v);
         sync(p);
         return true;
      }
   }

   static CloverCeremony.AwardResult awardEligibility(CeremonyProgress story, @Nullable CeremonyProgress extra, boolean running) {
      if (story.schema() == 2 && (extra == null || extra.schema() == 2)) {
         if (!story.canDeliver() && (extra == null || !extra.canDeliver())) {
            if (running) {
               return CloverCeremony.AwardResult.BUSY;
            } else {
               return extra != null && !extra.received() ? CloverCeremony.AwardResult.RESERVED : CloverCeremony.AwardResult.ARMED;
            }
         } else {
            return CloverCeremony.AwardResult.PENDING;
         }
      } else {
         return CloverCeremony.AwardResult.UNSUPPORTED;
      }
   }

   public static CloverCeremony.AwardResult award(ServerPlayer p, int leaf) {
      if (!CeremonyProgress.validLeaf(leaf)) {
         throw new IllegalArgumentException("Invalid grimoire leaf count");
      } else {
         return award(p, rollLeaf(p, leaf));
      }
   }

   public static CloverCeremony.AwardResult award(ServerPlayer p, GrimoirePoolRules.Entry book) {
      CeremonyProgress story = progress(p);
      CloverCeremony.AwardResult result = awardEligibility(story, extraAward(p), RUNNING.contains(p.getUUID()));
      if (result != CloverCeremony.AwardResult.ARMED) {
         return result;
      } else {
         clear(p);
         if (story.received()) {
            p.setData(CloverAttachments.HAGE_CEREMONY_AWARD, CeremonyProgress.NEW.reserveAward(book));
         } else {
            p.setData(CloverAttachments.HAGE_CEREMONY, story.reserveAward(book));
         }

         sync(p);
         return CloverCeremony.AwardResult.ARMED;
      }
   }

   public static void qaRestore(ServerPlayer p, CeremonyProgress state) {
      qaRestore(p, state, null);
   }

   public static void qaRestore(ServerPlayer p, CeremonyProgress state, @Nullable CeremonyProgress extra) {
      clear(p);
      LAST_START.remove(p.getUUID());
      p.setData(CloverAttachments.HAGE_CEREMONY, state);
      if (extra == null) {
         p.removeData(CloverAttachments.HAGE_CEREMONY_AWARD);
      } else {
         p.setData(CloverAttachments.HAGE_CEREMONY_AWARD, extra);
      }

      reconnect(p);
   }

   private static boolean eligible(ServerPlayer p) {
      return p.level().dimension() == HageWorld.LEVEL
         && p.isAlive()
         && !p.isSpectator()
         && !p.isPassenger()
         && !p.isSleeping()
         && !p.isChangingDimension()
         && CeremonySite.inHall(p.position());
   }

   public static void action(ServerPlayer p, CeremonyActionPayload request) {
      UUID id = p.getUUID();
      CloverCeremony.Visit v = VISITS.get(id);
      if (request.action() == 2) {
         if (v != null && v.startTick == request.startTick() && (v.rehearsal != null || v.startTick >= 0L && p.level().getGameTime() < v.startTick)) {
            clear(p);
            awaitReentry(p);
            sync(p);
         }
      } else if (eligible(p) && !RUNNING.contains(id) && !CloverTaskLock.active(p)) {
         CeremonyProgress state = effective(p, v);
         if (state.schema() == 2 && !state.received()) {
            long now = p.level().getGameTime();
            if (request.action() == 0 && !state.spoken()) {
               if (!CeremonySite.near(p.position(), CeremonySite.TALKER, 3.6)) {
                  return;
               }

               Vec3 face = CeremonySite.TALKER.add(0.0, 1.55, 0.0);
               if (p.level().clip(new ClipContext(p.getEyePosition(), face, Block.COLLIDER, Fluid.NONE, p)).getType() != Type.MISS) {
                  return;
               }

               v = VISITS.computeIfAbsent(id, ignored -> new CloverCeremony.Visit());
               v.talkTick = now;
               save(p, v, state.converse());
               sync(p);
            } else if (state.spoken()
               && (
                  request.action() == 1 && !WAITING_FOR_REENTRY.contains(id) && CeremonySite.near(p.position(), CeremonySite.MARK, 1.15)
                     || request.action() == 3 && CeremonySite.near(p.position(), CeremonySite.MARK, 1.35)
               )) {
               WAITING_FOR_REENTRY.remove(id);
               v = VISITS.computeIfAbsent(id, ignored -> new CloverCeremony.Visit());
               if (!CeremonyProgress.validLeaf(state.leaf())) {
                  save(p, v, state.reserve(roll(p)));
               }

               long captionEnds = v.talkTick < 0L ? now : v.talkTick + CeremonySite.CANDIDATE_TICKS;
               long scheduled = Math.max(now, captionEnds) + CeremonySite.ANTICIPATION_TICKS;
               v.startTick = Math.max(scheduled, LAST_START.getOrDefault(id, -1L) + 1L);
               LAST_START.put(id, v.startTick);
               v.feet = p.position();
               v.yaw = p.getYRot();
               RUNNING.add(id);
               sync(p);
            }
         }
      }
   }

   public static GrimoirePoolRules.Entry roll(ServerPlayer p) {
      return GrimoirePoolRules.roll(p.getRandom()::nextInt, rarityWeights());
   }

   public static int[] rarityWeights() {
      return CloverServerConfig.rarityWeights();
   }

   private static GrimoirePoolRules.Entry rollLeaf(ServerPlayer p, int leaf) {
      return GrimoirePoolRules.rollLeaf(p.getRandom()::nextInt, leaf, rarityWeights());
   }

   private static void tick(Post event) {
      Iterator<UUID> active = RUNNING.iterator();

      while (active.hasNext()) {
         UUID id = active.next();
         CloverCeremony.Visit v = VISITS.get(id);
         ServerPlayer p = event.getServer().getPlayerList().getPlayer(id);
         if (p == null || v == null || !eligible(p) || !advance(p, v)) {
            active.remove();
            VISITS.remove(id);
            if (p != null) {
               closeDeliveredAward(p);
               awaitReentry(p);
               sync(p);
            }
         }
      }

      WAITING_FOR_REENTRY.removeIf(idx -> {
         ServerPlayer px = event.getServer().getPlayerList().getPlayer(idx);
         return px == null || !eligible(px) || !CeremonySite.near(px.position(), CeremonySite.MARK, 1.35);
      });
      AWAITING_DEPARTURE.removeIf(idx -> {
         ServerPlayer px = event.getServer().getPlayerList().getPlayer(idx);
         if (px == null) {
            return true;
         } else if (!checkDeparture(px)) {
            return false;
         } else {
            sync(px);
            return true;
         }
      });
   }

   private static boolean advance(ServerPlayer p, CloverCeremony.Visit v) {
      long time = p.level().getGameTime() - v.startTick;
      if (!v.planted) {
         if (!CeremonySite.near(p.position(), CeremonySite.MARK, 1.35)) {
            return false;
         }

         if (time < 0L) {
            return true;
         }

         v.feet = p.position();
         v.yaw = p.getYRot();
         v.planted = true;
         if (v.rehearsal == null) {
            CloverTaskLock.enter(p);
         } else {
            p.stopUsingItem();
         }

         sync(p);
      }

      double displacement = p.position().distanceToSqr(v.feet);
      if (displacement > 64.0) {
         return false;
      } else {
         p.setDeltaMovement(Vec3.ZERO);
         p.fallDistance = 0.0;
         if (displacement > 1.0E-4) {
            p.connection.teleport(v.feet.x, v.feet.y, v.feet.z, p.getYRot(), p.getXRot());
         }

         CeremonyProgress state = effective(p, v);
         if (!state.received() && time >= CeremonySite.receiptTicks(state.leaf())) {
            if (v.rehearsal == null) {
               CloverPlayerGrimoire.acquire(p, CloverGrimoires.book(state.book()));
            }

            save(p, v, state.receive(true));
            if (v.rehearsal == null && extraAward(p) == null) {
               AWAITING_DEPARTURE.add(p.getUUID());
            }

            sync(p);
            if (v.rehearsal == null) {
               StoryHooks.received(p);
               PacketDistributor.sendToPlayer(
                  p,
                  GrimoireRevealPayload.forPlayer(p, state.book(), GrimoirePoolRules.tierChanceForBook(state.book(), rarityWeights())),
                  new CustomPacketPayload[0]
               );
            }
         }

         return time < CeremonySite.durationTicks(state.leaf());
      }
   }

   public static enum AwardResult {
      ARMED,
      BUSY,
      PENDING,
      RESERVED,
      UNSUPPORTED;
   }

   private static final class Visit {
      CeremonyProgress rehearsal;
      long talkTick = -1L;
      long startTick = -1L;
      Vec3 feet = Vec3.ZERO;
      float yaw;
      boolean planted;
   }
}
