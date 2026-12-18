package com.blockclover.farming;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Strike;
import com.blockclover.encounter.FightGroups;
import com.blockclover.network.FarmActionPayload;
import com.blockclover.network.KitchenActPayload;
import com.blockclover.party.FightLoadParties;
import com.blockclover.party.Parties;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class StoveGhostsAudit {
   public static final Vec3 A_SPOT = FarmSites.STAND;
   public static final Vec3 C_SPOT = A_SPOT.add(-2.0, 0.0, 0.0);
   public static final Vec3 B_SPOT = A_SPOT.add(-1.0, 0.0, 1.8);
   private static final Vec3 AWAY = A_SPOT.add(0.0, 0.0, 9.0);
   private static final String RECIPE = "boiled_tatoes";
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "."));
   private static final Map<String, Object> measurements = new LinkedHashMap<>();
   private static final List<String> failures = new ArrayList<>();
   private static int phase;
   private static boolean bListOpen;
   private static long start;
   private static long since;
   private static boolean finished;
   private static ServerPlayer dead;

   private StoveGhostsAudit() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         MinecraftServer server = e.getServer();

         for (ServerLevel level : List.of(server.overworld(), hage(server))) {
            level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            level.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, true, server);
            level.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, server);
         }

         server.setDifficulty(Difficulty.NORMAL, true);
         start = server.overworld().getGameTime();
         signal("server_ready.txt");
      });
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!finished) {
            try {
               tick(e.getServer());
            } catch (RuntimeException var2) {
               failures.add("phase " + phase + ": " + var2);
               finish(e.getServer());
            }
         }
      });
   }

   private static void tick(MinecraftServer server) {
      ServerLevel hage = hage(server);
      long now = server.overworld().getGameTime();
      if (now - start > 36000L) {
         throw new IllegalStateException("Timed out");
      } else {
         ServerPlayer a = player(server, "A");
         ServerPlayer b = player(server, "B");
         ServerPlayer c = player(server, "C");
         switch (phase) {
            case 0:
               if (a == null || a.tickCount < 20) {
                  return;
               }

               signal("launch_b.txt");
               break;
            case 1:
               if (a == null || b == null || c == null || b.tickCount < 40 || c.tickCount < 40) {
                  return;
               }

               prepare(a, hage, A_SPOT);
               prepare(b, hage, B_SPOT);
               prepare(c, hage, C_SPOT);
               break;
            case 2:
               if (now - since < 40L) {
                  return;
               }

               check("stove_present", FarmSites.stovePresent(hage), FarmSites.stovePresent(hage));
               check("baseline_views", views(a, b, c), views(a, b, c).values().stream().allMatch(v -> v == FightGroups.PlayerView.FULL));
               check("baseline_b_can_hit_a", FightGroups.canInteract(b, a), FightGroups.canInteract(b, a));
               ids(a, b, c);
               signal("staged");
               break;
            case 3:
               if (!acked("staged", "A", "B", "C")) {
                  return;
               }

               cook(a);
               check(
                  "a_cooking_views",
                  views(a, b, c),
                  view(b, a) == FightGroups.PlayerView.GHOST
                     && view(c, a) == FightGroups.PlayerView.GHOST
                     && view(a, b) == FightGroups.PlayerView.HIDDEN
                     && view(a, c) == FightGroups.PlayerView.HIDDEN
                     && view(b, c) == FightGroups.PlayerView.FULL
               );
               check("a_cooking_b_cannot_track_a", FightGroups.canTrack(b, a), !FightGroups.canTrack(b, a));
               signal("a_cooking");
               break;
            case 4:
               if (!acked("a_cooking", "A", "B", "C")) {
                  return;
               }

               cook(c);
               check(
                  "two_cooks_views",
                  views(a, b, c),
                  view(a, c) == FightGroups.PlayerView.HIDDEN
                     && view(c, a) == FightGroups.PlayerView.HIDDEN
                     && view(b, a) == FightGroups.PlayerView.GHOST
                     && view(b, c) == FightGroups.PlayerView.GHOST
                     && view(a, b) == FightGroups.PlayerView.HIDDEN
                     && view(c, b) == FightGroups.PlayerView.HIDDEN
               );
               signal("c_cooking");
               break;
            case 5:
               if (!acked("c_cooking", "A", "B", "C")) {
                  return;
               }

               float before = a.getHealth();
               boolean struck = Combat.strike(b, a, Strike.hand(6.0, 1, 0.0));
               a.invulnerableTime = 0;
               b.attack(a);
               check("pvp_onlooker_cannot_interact_cook", FightGroups.canInteract(b, a), !FightGroups.canInteract(b, a));
               check("pvp_strike_rejected", struck, !struck);
               check("pvp_cook_health_unchanged", a.getHealth() + " of " + before, a.getHealth() == before);
               check("pvp_cook_still_cooking", CloverFarming.inKitchenTask(a), CloverFarming.inKitchenTask(a));
               Mob foe = dummy(hage, a.position().add(1.2, 0.0, 0.0));
               a.invulnerableTime = 0;
               a.hurtServer(hage, a.damageSources().mobAttack(foe), 6.0F);
               foe.discard();
               check("mob_hit_damages_cook", a.getHealth() + " of " + before, a.getHealth() < before);
               check("mob_hit_closes_session", CloverFarming.inKitchenTask(a), !CloverFarming.inKitchenTask(a));
               check(
                  "mob_hit_cook_full_again",
                  views(a, b, c),
                  view(b, a) == FightGroups.PlayerView.FULL && view(a, b) == FightGroups.PlayerView.FULL && view(a, c) == FightGroups.PlayerView.GHOST
               );
               signal("a_hurt");
               break;
            case 6:
               if (!bListOpen) {
                  if (!acked("a_hurt", "A", "B", "C")) {
                     return;
                  }

                  Mob foe = dummy(hage, b.position().add(1.2, 0.0, 0.0));
                  boolean hit = Combat.strike(b, foe, Strike.hand(2.0, 1, 0.0));
                  foe.discard();
                  boolean combat = CloverStats.recentCombat(b);
                  open(b);
                  check("combat_guard_b_hit_mob", hit + ", recentCombat " + combat, hit && combat);
                  check(
                     "combat_guard_stove_refused", CloverFarming.visit(b).screen, !CloverFarming.inKitchenTask(b) && view(a, b) == FightGroups.PlayerView.FULL
                  );
                  clearCombat(b);
                  open(b);
                  check("combat_guard_control_opens", CloverFarming.visit(b).screen, CloverFarming.inKitchenTask(b));
                  check(
                     "b_list_open_sees_nobody",
                     views(a, b, c),
                     view(b, a) == FightGroups.PlayerView.HIDDEN
                        && view(b, c) == FightGroups.PlayerView.HIDDEN
                        && view(a, b) == FightGroups.PlayerView.GHOST
                        && view(c, b) == FightGroups.PlayerView.HIDDEN
                        && !FightGroups.canTrack(b, a)
                  );
                  signal("b_list_open");
                  bListOpen = true;
                  return;
               }

               if (!acked("b_list_open", "A", "B", "C")) {
                  return;
               }

               finishC(a, b, c);
               break;
            case 7:
               if (!acked("c_closed", "A", "B", "C")) {
                  return;
               }

               clearCombat(a);
               a.setHealth(a.getMaxHealth());
               cook(a);
               check("cancel_cooking_ghost", view(b, a), view(b, a) == FightGroups.PlayerView.GHOST);
               KitchenService.act(a, new KitchenActPayload((byte)3, "", 0));
               check("cancel_full_again", view(b, a), !CloverFarming.inKitchenTask(a) && view(b, a) == FightGroups.PlayerView.FULL);
               cook(a);
               check("walk_cooking_ghost", view(b, a), view(b, a) == FightGroups.PlayerView.GHOST);
               teleport(a, hage, AWAY);
               break;
            case 8:
               if (now - since < 10L) {
                  return;
               }

               check(
                  "walk_away_full_again",
                  views(a, b, c),
                  !CloverFarming.inKitchenTask(a) && view(b, a) == FightGroups.PlayerView.FULL && view(a, b) == FightGroups.PlayerView.FULL
               );
               signal("a_walked");
               break;
            case 9:
               if (!acked("a_walked", "A", "B", "C")) {
                  return;
               }

               teleport(a, hage, A_SPOT);
               cook(c);
               signal("c_cooking2");
               break;
            case 10:
               if (!acked("c_cooking2", "A", "B", "C")) {
                  return;
               }

               signal("c_disconnect");
               break;
            case 11:
               if (c != null) {
                  return;
               }

               check("disconnect_a_full_to_b", view(b, a), view(b, a) == FightGroups.PlayerView.FULL);
               signal("c_gone");
               break;
            case 12:
               if (!acked("c_gone", "A", "B")) {
                  return;
               }

               signal("c_reconnect");
               break;
            case 13:
               if (c == null || c.tickCount < 40) {
                  return;
               }

               check("reconnect_not_cooking", CloverFarming.inKitchenTask(c), !CloverFarming.inKitchenTask(c));
               prepare(c, hage, C_SPOT);
               check("reconnect_views", views(a, b, c), views(a, b, c).values().stream().allMatch(v -> v == FightGroups.PlayerView.FULL));
               ids(a, b, c);
               signal("c_back");
               break;
            case 14:
               if (!acked("c_back", "A", "B", "C")) {
                  return;
               }

               FightLoadParties.form(a, b, c);
               cook(a);
               check("party_formed", Parties.members(a).size(), Parties.together(a, b) && Parties.together(a, c));
               check(
                  "party_cook_hides_members",
                  views(a, b, c),
                  view(a, b) == FightGroups.PlayerView.HIDDEN
                     && view(a, c) == FightGroups.PlayerView.HIDDEN
                     && view(b, a) == FightGroups.PlayerView.GHOST
                     && view(c, a) == FightGroups.PlayerView.GHOST
               );
               check("party_member_cannot_interact_cook", FightGroups.canInteract(b, a), !FightGroups.canInteract(b, a));
               signal("party_cooking");
               break;
            case 15:
               if (!acked("party_cooking", "A", "B", "C")) {
                  return;
               }

               dead = a;
               a.setHealth(0.0F);
               a.die(a.damageSources().generic());
               check("death_not_cooking", views(a, b, c), !CloverFarming.inKitchenTask(a) && view(b, a) != FightGroups.PlayerView.GHOST);
               break;
            case 16:
               if (a == null || a == dead && !a.isAlive() || a.getHealth() <= 0.0F || a.tickCount < 20) {
                  if (now - since > 600L) {
                     throw new IllegalStateException("A did not respawn");
                  }

                  return;
               }

               teleport(a, hage, A_SPOT);
               check(
                  "respawn_full",
                  views(a, b, c),
                  !CloverFarming.inKitchenTask(a) && view(b, a) == FightGroups.PlayerView.FULL && view(a, b) == FightGroups.PlayerView.FULL
               );
               ids(a, b, c);
               signal("a_respawned");
               break;
            case 17:
               if (!acked("a_respawned", "A", "B", "C")) {
                  return;
               }

               signal("complete");
               break;
            case 18:
               if ((a != null || b != null || c != null) && now - since < 1200L) {
                  return;
               }

               finish(server);
               return;
            default:
               throw new IllegalStateException("Unexpected phase " + phase);
         }

         BlockClover.LOGGER.info("Stove ghosts QA phase {} done at {}; failures {}", new Object[]{phase, now, failures});
         phase++;
         since = now;
      }
   }

   private static ServerLevel hage(MinecraftServer server) {
      return Objects.requireNonNull(server.getLevel(HageWorld.LEVEL), "Hage level");
   }

   private static ServerPlayer player(MinecraftServer server, String role) {
      return server.getPlayerList().getPlayerByName("CloverQa" + role);
   }

   private static FightGroups.PlayerView view(ServerPlayer viewer, ServerPlayer subject) {
      return FightGroups.playerView(viewer, subject);
   }

   private static Map<String, FightGroups.PlayerView> views(ServerPlayer a, ServerPlayer b, ServerPlayer c) {
      Map<String, FightGroups.PlayerView> out = new LinkedHashMap<>();
      ServerPlayer[] all = new ServerPlayer[]{a, b, c};
      String[] names = new String[]{"A", "B", "C"};

      for (int i = 0; i < 3; i++) {
         for (int j = 0; j < 3; j++) {
            if (i != j && all[i] != null && all[j] != null) {
               out.put(names[i] + " sees " + names[j], view(all[i], all[j]));
            }
         }
      }

      return out;
   }

   private static void prepare(ServerPlayer p, ServerLevel hage, Vec3 spot) {
      p.setGameMode(GameType.SURVIVAL);
      CloverStats.setRace(p, "human", "commoner");
      p.setHealth(p.getMaxHealth());
      p.getFoodData().setFoodLevel(20);
      p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("tato", "tato", "tato")));
      clearCombat(p);
      teleport(p, hage, spot);
   }

   private static void teleport(ServerPlayer p, ServerLevel hage, Vec3 spot) {
      BlockPos feet = BlockPos.containing(spot);

      for (int i = 0; i < 6 && (!free(hage, feet) || !free(hage, feet.above())); i++) {
         feet = feet.above();
      }

      Vec3 at = new Vec3(spot.x, Math.max(spot.y, (double)feet.getY()), spot.z);
      Vec3 to = Vec3.atCenterOf(FarmSites.STOVE).subtract(at.add(0.0, p.getEyeHeight(), 0.0));
      float yaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
      p.teleportTo(hage, at.x, at.y, at.z, Set.of(), yaw, pitch, true);
   }

   private static boolean free(ServerLevel level, BlockPos pos) {
      return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
   }

   private static void finishC(ServerPlayer a, ServerPlayer b, ServerPlayer c) {
      close(b);
      CloverFarming.serve(c, "boiled_tatoes");
      check("finish_dish_packed", CloverFarming.basket(c).countOf("boiled_tatoes"), CloverFarming.basket(c).countOf("boiled_tatoes") > 0);
      check("finish_list_open_still_ghost", view(b, c), CloverFarming.inKitchenTask(c) && view(b, c) == FightGroups.PlayerView.GHOST);
      close(c);
      check(
         "finish_close_full",
         views(a, b, c),
         !CloverFarming.inKitchenTask(c) && view(b, c) == FightGroups.PlayerView.FULL && view(c, a) == FightGroups.PlayerView.FULL
      );
      signal("c_closed");
   }

   private static void open(ServerPlayer p) {
      visit(p).lastUse = -1L;
      CloverFarming.use(p, FarmSites.STOVE);
   }

   private static void cook(ServerPlayer p) {
      open(p);
      if (!visit(p).screen.equals("stove")) {
         throw new IllegalStateException(p.getPlainTextName() + " stove did not open: '" + visit(p).screen + "', near " + CloverFarming.nearStove(p));
      } else {
         CloverFarming.action(p, new FarmActionPayload("cook", "boiled_tatoes", 0, visit(p).revision));
         if (visit(p).cook == null) {
            throw new IllegalStateException(p.getPlainTextName() + " dish did not start");
         }
      }
   }

   private static void close(ServerPlayer p) {
      CloverFarming.action(p, new FarmActionPayload("close", "", 0, visit(p).revision));
      CloverFarming.sync(p, "closed", "");
   }

   private static FarmVisit visit(ServerPlayer p) {
      return CloverFarming.visit(p);
   }

   private static void clearCombat(ServerPlayer p) {
      p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
   }

   private static Mob dummy(ServerLevel level, Vec3 at) {
      Mob mob = Objects.requireNonNull((Zombie)EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND));
      mob.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
      mob.setNoAi(true);
      mob.setPersistenceRequired();
      level.addFreshEntity(mob);
      return mob;
   }

   private static void ids(ServerPlayer a, ServerPlayer b, ServerPlayer c) {
      write("A.id", Integer.toString(a.getId()));
      write("B.id", Integer.toString(b.getId()));
      write("C.id", Integer.toString(c.getId()));
   }

   private static boolean acked(String signal, String... roles) {
      if (Files.exists(DIR.resolve("client_failure.txt"))) {
         throw new IllegalStateException("A client failed at " + signal);
      } else {
         for (String role : roles) {
            if (!Files.exists(DIR.resolve(signal + "." + role))) {
               return false;
            }
         }

         return true;
      }
   }

   private static void check(String name, Object observed, boolean passed) {
      measurements.put(name, String.valueOf(observed));
      if (!passed) {
         failures.add(name + " observed " + observed);
      }
   }

   private static void signal(String name) {
      write(name, "ok");
   }

   private static void write(String name, String value) {
      try {
         Files.writeString(DIR.resolve(name), value);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void finish(MinecraftServer server) {
      finished = true;
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("status", failures.isEmpty() && phase >= 18 ? "passed" : "failed");
      report.put("dedicated", server.isDedicatedServer());
      report.put("phase", phase);
      report.put("measurements", measurements);
      report.put("failures", failures);
      if (!failures.isEmpty()) {
         write("failure.txt", failures.toString());
      }

      try {
         Files.writeString(
            Path.of(System.getProperty("blockclover.serverAuditOutput", "server-audit.json")), new GsonBuilder().setPrettyPrinting().create().toJson(report)
         );
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      } finally {
         signal("complete");
         server.halt(false);
      }
   }
}
