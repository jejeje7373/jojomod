package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketLoot;
import com.blockclover.loot.WorldEventRewards;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.quest.site.DynamicEncounterRules;
import com.blockclover.quest.site.DynamicEncounterSave;
import com.blockclover.registry.CloverItems;
import com.blockclover.relic.LegacyRelicItem;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicDefs;
import com.blockclover.relic.RelicItemIds;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicRunRules;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicSpells;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.ScrollDef;
import com.blockclover.relic.place.PlaceDef;
import com.blockclover.relic.place.PlaceDefs;
import com.blockclover.relic.place.PlaceRun;
import com.blockclover.relic.place.SecretRules;
import com.blockclover.relic.reward.ScrollRewardPools;
import com.blockclover.relic.reward.ScrollRewardRules;
import com.blockclover.relic.reward.ScrollRewardState;
import com.blockclover.relic.reward.ScrollRewards;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class ScrollRewardAudit {
   private final List<Map<String, Object>> steps = new ArrayList<>();
   private final List<String> failures = new ArrayList<>();
   private GroupScalingPeers peers;
   private ServerPlayer p;
   private int age;
   private long occurrence;
   private String pendingScrollId;
   private boolean done;

   static void register() {
      ScrollRewardAudit audit = new ScrollRewardAudit();
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Post.class, e -> {
         if (!audit.done) {
            try {
               audit.tick(e.getServer());
            } catch (AssertionError | Exception var3) {
               BlockClover.LOGGER.error("Scroll reward audit", var3);
               audit.finish(e.getServer(), var3.toString());
            }
         }
      });
   }

   private void tick(MinecraftServer server) {
      if (this.peers == null) {
         this.peers = GroupScalingPeers.open(server.overworld(), 1, 70);
         this.p = this.peers.players().getFirst();
         this.p.setGameMode(GameType.SURVIVAL);
         this.occurrence = System.currentTimeMillis();
      } else {
         this.peers.tick();
         this.p = this.peers.players().getFirst();
         if (++this.age > 1200) {
            throw new IllegalStateException("Timed out at age " + this.age);
         } else {
            if (this.age == 10) {
               RelicService.set(this.p, RelicState.EMPTY);
               this.p.getInventory().clearContent();
               server.getCommands()
                  .performPrefixedCommand(
                     server.createCommandSourceStack().withSuppressedOutput(), "give " + this.p.getPlainTextName() + " blockclover:scroll_judgment_pillars 3"
                  );
            } else if (this.age == 15) {
               int count = RelicService.get(this.p).count("scroll_judgment_pillars");
               this.row("late_stack_without_fake_toss_credit", count == 3 && this.noRelicItems()).put("copies", count);
            } else if (this.age == 20) {
               this.livePoolsAndSources();
            } else if (this.age == 25) {
               this.realMissionCrate();
            } else if (this.age == 30) {
               this.realWorldEventCrates();
            } else if (this.age == 35) {
               this.realHideoutPools();
            } else if (this.age == 40) {
               this.vaultSecretChest();
            } else if (this.age == 45) {
               this.firstClears();
            } else if (this.age == 50) {
               this.switchOffSafety();
            } else if (this.age == 55) {
               this.fullStage();
            } else if (this.age == 175) {
               RelicState state = RelicService.get(this.p);
               ScrollRewardState rewards = ScrollRewards.state(this.p);
               boolean ok = this.pendingScrollId != null
                  && state.count(this.pendingScrollId) == 3
                  && rewards.pending().isEmpty()
                  && rewards.crateMisses() == 4
                  && this.p.getInventory().countItem(Items.IRON_SWORD) == 36
                  && this.noRelicItems();
               this.row("legacy_pending_paid_once_without_inventory_space", ok).put("counts", state.counts());
               this.persistence();
               this.legacyLogin(server);
            } else if (this.age == 180) {
               RelicState before = RelicService.get(this.p);
               this.p = server.getPlayerList().respawn(this.p, false, RemovalReason.KILLED);
               this.p.connection.markClientLoaded();
               this.row("store_kept_on_death", before.equals(RelicService.get(this.p)) && before.count("scroll_judgment_pillars") == 11)
                  .put("counts", RelicService.get(this.p).counts());
               this.finish(server, null);
            }
         }
      }
   }

   private void legacyLogin(MinecraftServer server) {
      String scroll = "scroll_judgment_pillars";
      String tome = "tome_reversal";
      RelicService.set(this.p, RelicState.EMPTY);
      ScrollRewards.set(this.p, ScrollRewardState.EMPTY);
      this.p.getInventory().clearContent();
      this.p.getEnderChestInventory().clearContent();
      this.p.getInventory().setItem(5, new ItemStack((ItemLike)CloverItems.RELIC_ITEMS.get(scroll).get(), 8));
      this.p.getEnderChestInventory().setItem(7, new ItemStack((ItemLike)CloverItems.RELIC_ITEMS.get(scroll).get(), 3));
      this.p.getEnderChestInventory().setItem(8, new ItemStack((ItemLike)CloverItems.RELIC_ITEMS.get(tome).get()));
      this.p.getEnderChestInventory().setItem(9, new ItemStack(Items.STONE, 6));

      for (int i = 1; i <= 2; i++) {
         this.peers.close();
         this.peers = GroupScalingPeers.reopen(server.overworld(), 70);
         this.p = this.peers.players().getFirst();
         this.p.setGameMode(GameType.SURVIVAL);
         RelicState state = RelicService.get(this.p);
         boolean ok = this.noRelicItems()
            && this.p.getEnderChestInventory().getItem(7).isEmpty()
            && this.p.getEnderChestInventory().getItem(8).isEmpty()
            && this.p.getEnderChestInventory().countItem(Items.STONE) == 6
            && state.count(scroll) == 11
            && state.count(tome) == 1
            && state.owns(tome);
         this.row(i == 1 ? "old_player_file_on_login" : "saved_store_second_login", ok).put("counts", state.counts());
      }
   }

   private void livePoolsAndSources() {
      RelicDefs defs = RelicData.defs();
      List<String> live = ScrollRewards.inGameIds();
      ScrollRewardRules.Table filtered = ScrollRewards.inGame();
      LinkedHashMap<String, List<String>> sources = new LinkedHashMap<>();
      if (defs != null) {
         defs.scrolls().forEach((id, defx) -> sources.put(id, defx.source()));
      }

      List<String> mismatches = ScrollRewardPools.sourceMismatches(ScrollRewardRules.table(), sources);
      boolean noEmber = !ScrollRewards.isInGame("scroll_ember_tide")
         && !live.contains("scroll_ember_tide")
         && !filtered.toString().contains("scroll_ember_tide");
      ScrollRewardRules.Table table = ScrollRewardRules.table();
      Set<String> all18 = new LinkedHashSet<>();
      all18.addAll(table.crate().pool());
      all18.addAll(table.event().pool());
      all18.addAll(table.event().own().values());
      table.hideout().values().forEach(all18::addAll);
      List<String> excludedUnfinished = new ArrayList<>();
      boolean readinessExact = all18.size() == 18;

      for (String id : all18) {
         ScrollDef def = defs == null ? null : defs.scrolls().get(id);
         boolean ready = def != null && CloverGrimoires.move(def.move()) != null && RelicSpells.get(def.move()) != null;
         if (!ready) {
            excludedUnfinished.add(id);
         }

         if (ScrollRewards.isInGame(id) != ready) {
            readinessExact = false;
         }
      }

      boolean ok = defs != null
         && !live.isEmpty()
         && !filtered.crate().pool().isEmpty()
         && !filtered.event().pool().isEmpty()
         && noEmber
         && readinessExact
         && mismatches.isEmpty();
      Map<String, Object> r = this.row("live_pools_and_ember_tide_excluded", ok);
      r.put("in_game_ids", live);
      r.put("excluded_unfinished", excludedUnfinished);
      r.put("crate_live", filtered.crate().pool());
      r.put("event_live", filtered.event().pool());
      r.put("first_clear_live", filtered.firstClear());
      r.put("hideout_live", filtered.hideout());
      r.put("source_mismatches", mismatches);
   }

   private void realMissionCrate() {
      int guarantee = ScrollRewardRules.table().crate().guaranteeAfter();
      ScrollRewards.set(this.p, ScrollRewardState.EMPTY.withMisses(guarantee - 1));
      RelicService.set(this.p, RelicState.EMPTY);
      this.p.getInventory().clearContent();
      String token = this.openMission("prelude/apr_water");
      List<String> held = storedScrolls(this.p);
      ScrollRewardState s = ScrollRewards.state(this.p);
      String got = held.size() == 1 ? held.getFirst() : null;
      boolean ok = token != null
         && got != null
         && ScrollRewardRules.table().crate().pool().contains(got)
         && !RelicItemIds.PLACEHOLDER_SCROLLS.contains(got)
         && s.crateMisses() == 0
         && s.pending().isEmpty()
         && this.noRelicItems()
         && RelicService.get(this.p).seenScrolls().contains(got);
      Map<String, Object> r = this.row("real_mission_crate_at_guarantee", ok);
      r.put("scroll", got);
      r.put("state", String.valueOf(s));
      r.put("seen", RelicService.get(this.p).seenScrolls());
   }

   private void realWorldEventCrates() {
      ScrollRewardRules.Table table = ScrollRewardRules.table();
      Set<String> valid = new HashSet<>(table.event().pool());
      valid.addAll(table.event().own().values());
      List<String> dropped = new ArrayList<>();
      boolean ok = true;

      for (String kind : List.of("witch_raid", "hold_point", "herd_break", "road_relief")) {
         this.p.getInventory().clearContent();
         RelicService.set(this.p, RelicState.EMPTY);
         String token = this.openEvent(kind);
         List<String> held = storedScrolls(this.p);
         String got = held.size() == 1 ? held.getFirst() : null;
         boolean each = token != null
            && got != null
            && valid.contains(got)
            && !RelicItemIds.PLACEHOLDER_SCROLLS.contains(got)
            && ScrollRewards.state(this.p).pending().isEmpty()
            && this.noRelicItems()
            && RelicService.get(this.p).seenScrolls().contains(got);
         if (!each) {
            ok = false;
         }

         dropped.add(kind + ":" + got);
      }

      Map<String, Object> r = this.row("real_world_event_crates_guaranteed", ok);
      r.put("dropped", dropped);
   }

   private void realHideoutPools() {
      RelicDefs defs = RelicData.defs();
      RelicRun kilnRun = new RelicRun(
         "qa-kiln",
         "hideout_cinder_kiln",
         RelicRun.Kind.HIDEOUT,
         Set.of(this.p.getUUID()),
         Set.of(this.p.getUUID()),
         Map.of(),
         Set.of(),
         0L,
         RelicRun.State.RUNNING
      );
      RelicRun belfryRun = new RelicRun(
         "qa-belfry",
         "hideout_hollow_belfry",
         RelicRun.Kind.HIDEOUT,
         Set.of(this.p.getUUID()),
         Set.of(this.p.getUUID()),
         Map.of(),
         Set.of(),
         0L,
         RelicRun.State.RUNNING
      );
      RelicRun vaultRun = new RelicRun(
         "qa-vault", "vault_three_vows", RelicRun.Kind.TOME, Set.of(this.p.getUUID()), Set.of(this.p.getUUID()), Map.of(), Set.of(), 0L, RelicRun.State.RUNNING
      );
      List<String> kiln = ScrollRewards.rewardPool(defs, kilnRun);
      List<String> belfry = ScrollRewards.rewardPool(defs, belfryRun);
      List<String> vault = ScrollRewards.rewardPool(defs, vaultRun);
      RelicState seenMeteor = RelicState.EMPTY.seeScroll("scroll_crimson_meteor");
      List<String> kilnOffer = RelicRunRules.offer(kiln, seenMeteor, defs.rules().pickOfferCount());
      boolean ok = kiln.contains("scroll_crimson_meteor")
         && ScrollRewardRules.table().hideout().get("hideout_cinder_kiln").containsAll(kiln)
         && kilnOffer.equals(kiln)
         && !kiln.contains("scroll_ember_tide")
         && !belfry.contains("scroll_ember_tide")
         && ScrollRewardRules.table().hideout().get("hideout_hollow_belfry").containsAll(belfry)
         && vault.equals(List.of("tome_binding", "tome_confinement", "tome_reversal"));
      Map<String, Object> r = this.row("real_hideout_and_vault_boss_pools", ok);
      r.put("cinder_kiln", kiln);
      r.put("hollow_belfry", belfry);
      r.put("vault_tomes", vault);
   }

   private void vaultSecretChest() {
      PlaceDefs places = RelicData.places();
      PlaceDef vault = places == null ? null : places.places().get("vault_three_vows");
      boolean ok = false;
      Map<String, Object> r = this.row("vault_secret_chest_loot_and_lockout", false);
      if (vault != null && !vault.shelf().isEmpty() && !vault.chest().isEmpty()) {
         PlaceRun closed = PlaceRun.fresh("qa-vault-secret", vault, 7L);
         long now = System.currentTimeMillis();
         SecretRules.Claim beforeShelf = SecretRules.claim(vault, places.rules(), closed, RelicState.EMPTY, now);
         PlaceRun open = SecretRules.useShelf(vault, closed);
         SecretRules.Claim claimed = SecretRules.claim(vault, places.rules(), open, RelicState.EMPTY, now);
         int guarantee = ScrollRewardRules.table().crate().guaranteeAfter();
         ScrollRewards.set(this.p, ScrollRewardState.EMPTY.withMisses(guarantee - 1));
         RelicService.set(this.p, RelicState.EMPTY);
         this.p.getInventory().clearContent();
         int piecesBefore = RoadTrinkets.of(this.p).pieces().size();
         if (claimed.granted()) {
            RelicService.set(this.p, claimed.state());
         }

         ScrollRewards.SecretRoll roll = ScrollRewards.secretChest(this.p, vault.id());
         SecretRules.Claim second = SecretRules.claim(vault, places.rules(), open, RelicService.get(this.p), now + 1000L);
         List<String> held = storedScrolls(this.p);
         ok = !beforeShelf.granted()
            && claimed.granted()
            && roll != null
            && "major".equals(roll.pool())
            && "secret:vault_three_vows".equals(roll.source())
            && roll.pieces().size() == 2
            && roll.pieces().stream().allMatch(o -> "secret:vault_three_vows".equals(o.source()))
            && RoadTrinkets.of(this.p).pieces().size() == piecesBefore + 2
            && roll.scroll() != null
            && ScrollRewardRules.table().crate().pool().contains(roll.scroll())
            && !RelicItemIds.PLACEHOLDER_SCROLLS.contains(roll.scroll())
            && held.equals(List.of(roll.scroll()))
            && this.noRelicItems()
            && roll.reveal().size() == 1
            && !roll.reveal().getFirst().waiting()
            && ScrollRewards.state(this.p).crateMisses() == 0
            && RelicService.get(this.p).seenScrolls().contains(roll.scroll())
            && !second.granted()
            && second.remainingMs() > 0L
            && RelicService.get(this.p).lockedOut("vault_three_vows", now).isEmpty();
         r.put("ok", ok);
         if (ok) {
            this.failures.remove("vault_secret_chest_loot_and_lockout");
         }

         r.put("pool", roll == null ? null : roll.pool());
         r.put("source", roll == null ? null : roll.source());
         r.put("pieces", roll == null ? 0 : roll.pieces().size());
         r.put("scroll", roll == null ? null : roll.scroll());
         r.put("lockout_remaining_ms", second.remainingMs());
      } else {
         r.put("error", "vault_three_vows place def missing shelf or chest");
      }
   }

   private void firstClears() {
      this.p.getInventory().clearContent();
      RelicService.set(this.p, RelicState.EMPTY);
      ScrollRewards.set(this.p, ScrollRewardState.EMPTY);
      HashSet<String> flags = new HashSet<>(DynamicEncounterSave.get(this.p).flags());
      flags.add(DynamicEncounterRules.doneFlag("event_cornered_farmhand"));
      flags.add(DynamicEncounterRules.doneFlag("event_cart_looters"));
      DynamicEncounterSave.set(this.p, new DynamicEncounterRules.Save(flags, DynamicEncounterSave.get(this.p).open()));
      Map<String, String> expected = ScrollRewardRules.table().firstClear();
      ScrollRewards.firstClears(this.p);
      RelicState first = RelicService.get(this.p);
      ScrollRewards.firstClears(this.p);
      ScrollRewardState rewards = ScrollRewards.state(this.p);
      boolean ok = first.equals(RelicService.get(this.p))
         && first.counts().size() == expected.size()
         && expected.values().stream().allMatch(id -> first.count(id) == 1)
         && Set.copyOf(rewards.firstClears()).equals(expected.keySet())
         && rewards.pending().isEmpty()
         && this.noRelicItems();
      Map<String, Object> r = this.row("first_clear_roadside_encounters", ok);
      r.put("counts", first.counts());
      r.put("state", String.valueOf(rewards));
   }

   private void switchOffSafety() {
      RelicService.set(this.p, RelicState.EMPTY);
      ScrollRewards.set(this.p, ScrollRewardState.EMPTY.withMisses(7));
      this.p.getInventory().clearContent();

      String crate;
      String event;
      ScrollRewards.SecretRoll secret;
      try {
         RelicSwitch.qaForceOff(true);
         crate = ScrollRewards.crate(this.p, "major", "prelude/m7");
         event = ScrollRewards.event(this.p, "witch_raid", 999L);
         secret = ScrollRewards.secretChest(this.p, "vault_three_vows");
      } finally {
         RelicSwitch.qaForceOff(false);
      }

      ScrollRewardState s = ScrollRewards.state(this.p);
      boolean ok = crate == null && event == null && secret == null && s.crateMisses() == 7 && storedScrolls(this.p).isEmpty();
      Map<String, Object> r = this.row("relic_switch_off_does_nothing", ok);
      r.put("state", String.valueOf(s));
   }

   private void fullStage() {
      ScrollRewards.set(this.p, ScrollRewardState.EMPTY);
      RelicService.set(this.p, RelicState.EMPTY);
      Inventory inv = this.p.getInventory();
      inv.clearContent();

      for (int i = 0; i < 36; i++) {
         inv.setItem(i, new ItemStack(Items.IRON_SWORD));
      }

      String token = this.openEvent("hold_point");
      List<String> stored = storedScrolls(this.p);
      this.pendingScrollId = stored.size() == 1 ? stored.getFirst() : null;
      boolean ok = token != null
         && this.pendingScrollId != null
         && ScrollRewards.state(this.p).pending().isEmpty()
         && !RelicItemIds.PLACEHOLDER_SCROLLS.contains(this.pendingScrollId)
         && inv.countItem(Items.IRON_SWORD) == 36
         && this.noRelicItems();
      this.row("full_inventory_immediate_relic_store_credit", ok).put("stored", stored);
      if (this.pendingScrollId != null) {
         ScrollRewards.set(this.p, ScrollRewards.state(this.p).withMisses(4).plusPending(this.pendingScrollId).plusPending(this.pendingScrollId));
      }
   }

   private void persistence() {
      ScrollRewardState s = ScrollRewardState.EMPTY.withMisses(3).plusPending("scroll_desert_coffin").cleared("event_cart_looters");
      JsonElement json = (JsonElement)ScrollRewardState.CODEC.codec().encodeStart(JsonOps.INSTANCE, s).getOrThrow();
      ScrollRewardState back = (ScrollRewardState)ScrollRewardState.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
      this.row("state_codec_round_trip", back.equals(s)).put("json", json.toString());
   }

   private String openMission(String quest) {
      String token = TrinketLoot.awardChest(this.p, quest).orElse(null);
      if (token != null) {
         TrinketLoot.openChest(this.p, token);
      }

      return token;
   }

   private String openEvent(String kind) {
      long occ = ++this.occurrence;
      WorldEventRewards.award(this.p.level().getServer(), occ, kind, Map.of(this.p.getUUID(), 4));
      String token = Long.toString(occ);
      if (!RoadTrinkets.of(this.p).chests().containsKey(token)) {
         return null;
      } else {
         TrinketLoot.openChest(this.p, token);
         return RoadTrinkets.of(this.p).chests().containsKey(token) ? null : token;
      }
   }

   private static List<String> storedScrolls(ServerPlayer player) {
      RelicState state = RelicService.get(player);
      List<String> out = new ArrayList<>();

      for (String id : RelicItemIds.SCROLLS) {
         for (int i = 0; i < state.count(id); i++) {
            out.add(id);
         }
      }

      return out;
   }

   private boolean noRelicItems() {
      Inventory inv = this.p.getInventory();

      for (int i = 0; i < inv.getContainerSize(); i++) {
         if (inv.getItem(i).getItem() instanceof LegacyRelicItem) {
            return false;
         }
      }

      return true;
   }

   private Map<String, Object> row(String name, boolean ok) {
      LinkedHashMap<String, Object> row = new LinkedHashMap<>();
      row.put("step", name);
      row.put("ok", ok);
      this.steps.add(row);
      if (!ok) {
         this.failures.add(name);
      }

      return row;
   }

   private void finish(MinecraftServer server, String failure) {
      this.done = true;
      RelicSwitch.qaForceOff(false);
      if (this.peers != null) {
         this.peers.close();
      }

      LinkedHashMap<String, Object> report = new LinkedHashMap<>();
      report.put("status", failure == null && this.failures.isEmpty() ? "passed" : "failed");
      report.put("dedicated", server.isDedicatedServer());
      report.put(
         "method",
         "One loopback ServerPlayer on dedicated server; real scrolls (no stand-in on live pools) via TrinketLoot.awardChest/openChest, WorldEventRewards.award, RelicRunService.rewardPool, SecretRules + ScrollRewards.secretChest (secret:vault_three_vows), and ScrollRewards.firstClears."
      );
      report.put("failures", this.failures);
      report.put("steps", this.steps);
      if (failure != null) {
         report.put("failure", failure);
      }

      try {
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report));
      } catch (Exception var8) {
         throw new IllegalStateException(var8);
      } finally {
         server.halt(false);
      }
   }
}
