package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyBookAppearance;
import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.network.CeremonyStatePayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageWorld;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

final class CeremonyLifecycleQa {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final List<ItemStack> inventory = new ArrayList<>();
   private CeremonyProgress original;
   private CloverPlayerGrimoire savedBooks;

   private CeremonyLifecycleQa() {
   }

   static void addSteps(ClientAudit.Script script) {
      new CeremonyLifecycleQa().build(script);
   }

   private void build(ClientAudit.Script script) {
      script.action("ceremony_preview_in_overworld", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         this.savedBooks = CloverPlayerGrimoire.of(p);
         this.original = CloverCeremony.progress(p);

         for (int slot = 0; slot < p.getInventory().getContainerSize(); slot++) {
            this.inventory.add(p.getInventory().getItem(slot).copy());
         }

         ServerLevel overworld = p.level().getServer().overworld();
         return p.teleportTo(overworld, 0.5, 128.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      }));
      script.waitFor("preview_outside_hage", GAME, 0.0F, 15.0F, mc -> mc.level != null && mc.level.dimension() == Level.OVERWORLD);
      script.action("choose_next_hage_visit", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         MinecraftServer server = p.level().getServer();
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(p), "clover ceremony preview 3");
         return null;
      }));
      script.waitFor("chosen_outside_hage", GAME, 0.0F, 8.0F, mc -> ClientCeremony.state() != null && ClientCeremony.state().preview());
      script.action("travel_to_armed_tower", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         Vec3 aisle = CeremonySite.TALKER.add(-1.0, 0.0, 0.0);
         return p.teleportTo(HageQa.hage(p), aisle.x, aisle.y, aisle.z, Set.of(), -90.0F, 0.0F, true);
      }));
      script.waitFor(
         "preview_crossed_dimensions",
         GAME,
         0.0F,
         20.0F,
         mc -> mc.level != null
            && mc.level.dimension() == HageWorld.LEVEL
            && ClientCeremony.state() != null
            && ClientCeremony.state().preview()
            && ClientCeremony.state().leaf() == 3
      );
      script.action(
         "pack_inventory_for_handoff",
         GAME,
         0.75F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               CloverCeremony.action(p, new CeremonyActionPayload(2, -1L));
               HageQa.result(
                  s,
                  "outside_preview_preserves_permanent_receipt",
                  this.original.leaveTower().equals(CloverCeremony.progress(p)) && !CloverCeremony.snapshot(p).preview(),
                  "Armed in the overworld, cancelled in Hage"
               );
               p.removeData(CloverAttachments.BOUND_GRIMOIRES);
               CloverCeremony.qaRestore(p, CeremonyProgress.NEW.converse().reserve(GrimoirePoolRules.entry("noelle")));

               int slot;
               while ((slot = p.getInventory().getFreeSlot()) >= 0) {
                  p.getInventory().setItem(slot, new ItemStack(Items.PAPER));
               }

               Vec3 mark = CeremonySite.MARK;
               p.teleportTo(p.level(), mark.x, mark.y, mark.z, Set.of(), -90.0F, 0.0F, true);
               CloverCeremony.action(p, new CeremonyActionPayload(3, -1L));
               concurrentParticipants(p, s);
               return null;
            }
         )
      );
      script.waitFor(
         "neighbor_scene_stays_private", GAME, 0.0F, 8.0F, mc -> ClientCeremony.active() && ClientCeremony.leaf() == 3 && !ClientCeremony.state().preview()
      );
      script.waitFor(
         "full_inventory_receipt_is_saved",
         GAME,
         0.0F,
         45.0F,
         mc -> ClientCeremony.state() != null && !ClientCeremony.state().deliveryPending() && ClientCeremony.state().received()
      );
      script.waitFor("full_inventory_handback", ClientAudit.AnyScreen.class, 0.0F, 8.0F, mc -> !ClientCeremony.active());
      HageQa.putAwayReveal(script, "full_inventory");
      script.action(
         "finish_full_inventory_check",
         GAME,
         0.7F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               boolean var7 = false /* VF: Semaphore variable */;

               try {
                  var7 = true;
                  CloverGrimoires.Book i = CloverPlayerGrimoire.owned(p);
                  HageQa.result(
                     s,
                     "full_inventory_book_bound_to_player",
                     i != null
                        && i.id().equals("noelle")
                        && p.getInventory().getFreeSlot() < 0
                        && CeremonyBookAppearance.matches(CloverPlayerGrimoire.stack(i), "noelle")
                        && !CloverCeremony.progress(p).canDeliver(),
                     "Full inventory and the player's Noelle edition"
                  );
                  var7 = false;
               } finally {
                  if (var7) {
                     for (int ix = 0; ix < this.inventory.size(); ix++) {
                        p.getInventory().setItem(ix, this.inventory.get(ix));
                     }

                     p.getInventory().setChanged();
                     CloverCeremony.qaRestore(p, this.original);
                     p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
                  }
               }

               for (int i = 0; i < this.inventory.size(); i++) {
                  p.getInventory().setItem(i, this.inventory.get(i));
               }

               p.getInventory().setChanged();
               CloverCeremony.qaRestore(p, this.original);
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
               return null;
            }
         )
      );
   }

   static void verifyBoundMigration(ServerPlayer real, ClientAudit.Script script) {
      FakePlayer peer = new FakePlayer(real.level(), new GameProfile(UUID.randomUUID(), "EarlierTowerSave"));
      Inventory pack = peer.getInventory();
      pack.setItem(0, CloverPlayerGrimoire.stack(CloverGrimoires.book("magna")));
      pack.setItem(1, new ItemStack(Items.PAPER, 17));
      CeremonyProgress story = CeremonyProgress.NEW.reserve(GrimoirePoolRules.entry("lotus")).receive(true);
      CeremonyProgress owed = CeremonyProgress.NEW.reserve(GrimoirePoolRules.entry("yuno")).receive(false);
      CloverCeremony.qaRestore(peer, story, owed);
      CloverPlayerGrimoire books = CloverPlayerGrimoire.of(peer);
      HageQa.result(
         script,
         "old_stacks_and_deferred_receipts_bound",
         books.books().size() == 3
            && books.books().containsAll(List.of("magna", "lotus", "yuno"))
            && CloverPlayerGrimoire.is(peer, "yuno")
            && pack.getItem(0).isEmpty()
            && pack.getItem(1).is(Items.PAPER)
            && pack.getItem(1).getCount() == 17
            && CloverCeremony.extraAward(peer) == null,
         books.toString()
      );
      CloverPages.selectBook(peer, "mars");
      HageQa.result(script, "unearned_edition_refused", books.equals(CloverPlayerGrimoire.of(peer)), books.toString());
      CloverPages.selectBook(peer, "magna");
      CloverCeremony.qaRestore(peer, story);
      HageQa.result(
         script,
         "equipped_edition_survives_reconnect",
         CloverPlayerGrimoire.is(peer, "magna") && CloverPlayerGrimoire.of(peer).books().size() == 3,
         CloverPlayerGrimoire.of(peer).toString()
      );

      for (int i = 0; i < 36; i++) {
         pack.setItem(i, new ItemStack(Items.PAPER, 17));
      }

      MinecraftServer server = real.level().getServer();
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(peer), "give @s blockclover:heath_grimoire");
      HageQa.result(
         script,
         "give_binds_through_full_inventory",
         CloverPlayerGrimoire.is(peer, "heath") && pack.getFreeSlot() < 0 && pack.getSelectedItem().is(Items.PAPER),
         CloverPlayerGrimoire.of(peer).toString()
      );
      ItemEntity ground = new ItemEntity(peer.level(), peer.getX(), peer.getY(), peer.getZ(), new ItemStack(UiPortScenario.grimoire("sekke")));
      ground.setDefaultPickUpDelay();
      ground.playerTouch(peer);
      boolean waited = !ground.isRemoved() && !CloverPlayerGrimoire.of(peer).books().contains("sekke");
      ground.setNoPickUpDelay();
      ground.playerTouch(peer);
      HageQa.result(
         script,
         "ground_pickup_obeys_delay_then_binds",
         waited && ground.isRemoved() && CloverPlayerGrimoire.is(peer, "sekke"),
         CloverPlayerGrimoire.of(peer).toString()
      );
      SimpleContainer chest = new SimpleContainer(27);
      chest.setItem(0, CloverPlayerGrimoire.stack(CloverGrimoires.book("lotus")));
      ChestMenu menu = ChestMenu.threeRows(1, pack, chest);
      menu.clicked(0, 0, ContainerInput.QUICK_MOVE, peer);
      HageQa.result(
         script,
         "stored_duplicate_claimed_with_all_slots_full",
         chest.getItem(0).isEmpty()
            && menu.getCarried().isEmpty()
            && CloverPlayerGrimoire.is(peer, "sekke")
            && pack.countItem(Items.PAPER) == 612
            && CloverPlayerGrimoire.of(peer).books().size() == 5,
         CloverPlayerGrimoire.of(peer).toString()
      );
      menu.removed(peer);
      pack.setItem(20, CloverPlayerGrimoire.stack(CloverGrimoires.book("mimosa")));
      pack.tick();
      HageQa.result(
         script,
         "legacy_chest_cursor_item_binds_on_its_own_tick",
         pack.getItem(20).isEmpty() && CloverPlayerGrimoire.is(peer, "mimosa") && pack.getItem(1).getCount() == 17,
         CloverPlayerGrimoire.of(peer).toString()
      );
   }

   private static void concurrentParticipants(ServerPlayer real, ClientAudit.Script script) {
      FakePlayer peer = new FakePlayer(real.level(), new GameProfile(UUID.randomUUID(), "TowerCandidate"));

      try {
         peer.setPos(CeremonySite.MARK);
         CloverCeremony.qaRestore(peer, CeremonyProgress.NEW.converse().reserve(GrimoirePoolRules.entry("yuno")));
         CeremonyStatePayload originalRun = CloverCeremony.snapshot(real);
         CloverCeremony.action(peer, new CeremonyActionPayload(3, -1L));
         CeremonyStatePayload otherRun = CloverCeremony.snapshot(peer);
         HageQa.result(
            script,
            "overlapping_server_participants",
            otherRun.startTick() >= 0L
               && originalRun.startTick() >= 0L
               && otherRun.leaf() == 4
               && originalRun.leaf() == 3
               && otherRun.feet().distanceTo(originalRun.feet()) < 0.01,
            "Both participants have independent clocks at the same mark"
         );
         CloverCeremony.action(peer, new CeremonyActionPayload(2, otherRun.startTick() - 1L));
         HageQa.result(script, "stale_cancel_ignored", CloverCeremony.snapshot(peer).equals(otherRun), "Previous clock token");
         CloverCeremony.action(peer, new CeremonyActionPayload(2, otherRun.startTick()));
         HageQa.result(
            script,
            "neighbor_interrupt_is_private",
            CloverCeremony.snapshot(real).equals(originalRun) && CloverCeremony.snapshot(peer).startTick() < 0L && CloverCeremony.progress(peer).leaf() == 4,
            "The neighbor kept their leaf and the original participant kept their scene"
         );
         CloverCeremony.action(peer, new CeremonyActionPayload(1, -1L));
         HageQa.result(script, "stale_automatic_restart_ignored", CloverCeremony.snapshot(peer).startTick() < 0L, "Still on the same mark");
         CloverCeremony.action(peer, new CeremonyActionPayload(3, -1L));
         CeremonyStatePayload replay = CloverCeremony.snapshot(peer);
         CloverCeremony.action(peer, new CeremonyActionPayload(2, otherRun.startTick()));
         HageQa.result(
            script,
            "explicit_rejoin_on_mark",
            replay.startTick() > otherRun.startTick() && CloverCeremony.snapshot(peer).equals(replay),
            "New clock rejects the interrupted participant's old cancellation"
         );
         NeoForge.EVENT_BUS.post(new LivingDeathEvent(peer, peer.damageSources().genericKill()));
         HageQa.result(
            script,
            "death_releases_only_its_participant",
            CloverCeremony.snapshot(peer).startTick() < 0L && CloverCeremony.progress(peer).leaf() == 4 && CloverCeremony.snapshot(real).equals(originalRun),
            "Native death event on the detached neighbor"
         );
      } finally {
         CloverCeremony.qaRestore(peer, CeremonyProgress.NEW);
      }
   }
}
