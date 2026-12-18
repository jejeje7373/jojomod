package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterLooks;
import com.blockclover.combat.Strike;
import com.blockclover.encounter.FightGroups;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.FighterBrain;
import com.blockclover.party.Parties;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.jspecify.annotations.Nullable;

public final class HealthBarsMultiServerAudit {
   private static final String USER_A = "BarsQaA";
   private static final String USER_B = "BarsQaB";
   private static final String USER_C = "BarsQaC";
   private static final Vec3 AT = new Vec3(700.5, -60.0, 700.5);
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Path REPORT = Path.of(System.getProperty("blockclover.serverAuditOutput", "server-audit.json"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
   private static MinecraftServer server;
   private static HealthBarsMultiServerAudit.Phase phase = HealthBarsMultiServerAudit.Phase.WAIT_CLIENTS;
   private static long phaseStart;
   private static long tick;
   private static int keepaliveHits;
   @Nullable
   private static Mob publicBoss;
   @Nullable
   private static Mob privateLeader;
   @Nullable
   private static Mob dotBoar;
   private static boolean finished;
   private static final Map<String, String> CHECKS = new LinkedHashMap<>();
   private static final List<String> LOG = new ArrayList<>();

   private HealthBarsMultiServerAudit() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "gamerule spawn_mobs false");
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "weather clear");
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "gamerule advance_time false");
         writeText(DIR.resolve("ready"), "ok");
         log("HealthBarsMultiServerAudit ready");
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            if (!CloverStats.rollDone(p)) {
               CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
            }

            p.setData(CloverAttachments.HAGE_PLACED, true);
            p.setGameMode(GameType.SURVIVAL);
         }
      });
      NeoForge.EVENT_BUS.addListener(Post.class, e -> onTick());
   }

   private static void onTick() {
      if (!finished && server != null) {
         tick++;
         if (tick > 6000L) {
            fail("timeout", "phase=" + phase);
            finish();
         } else {
            ServerLevel level = server.overworld();
            ServerPlayer a = server.getPlayerList().getPlayerByName("BarsQaA");
            ServerPlayer b = server.getPlayerList().getPlayerByName("BarsQaB");
            ServerPlayer c = server.getPlayerList().getPlayerByName("BarsQaC");
            switch (phase) {
               case WAIT_CLIENTS:
                  if (a != null && b != null && c != null && view("A") != null && view("B") != null && view("C") != null) {
                     placePlayers(level, a, b, c, false);
                     enter(HealthBarsMultiServerAudit.Phase.FORM_PARTY);
                  }
                  break;
               case FORM_PARTY:
                  if (elapsed() < 20L) {
                     return;
                  }

                  sendCmd("A", "party_invite " + b.getUUID());
                  enter(HealthBarsMultiServerAudit.Phase.WAIT_PARTY);
                  break;
               case WAIT_PARTY:
                  if (elapsed() == 15L) {
                     sendCmd("B", "party_accept " + a.getUUID());
                  }

                  if (Parties.together(a, b) && elapsed() >= 30L) {
                     pass("party_formed", "A+B in party, C outside");
                     enter(HealthBarsMultiServerAudit.Phase.PUBLIC_FIGHT_STAGE);
                  } else if (elapsed() > 200L) {
                     fail("party_formed", "Parties.together(A,B)=" + Parties.together(a, b));
                     enter(HealthBarsMultiServerAudit.Phase.PUBLIC_FIGHT_STAGE);
                  }
                  break;
               case PUBLIC_FIGHT_STAGE:
                  placePlayers(level, a, b, c, false);
                  clearMobs(level);
                  publicBoss = spawn(level, "boar_matriarch", 7, AT.add(0.0, 0.0, 7.5), null);
                  enter(HealthBarsMultiServerAudit.Phase.PUBLIC_FIGHT_CHECK);
                  break;
               case PUBLIC_FIGHT_CHECK:
                  if (elapsed() == 20L && publicBoss != null) {
                     Combat.strike(a, publicBoss, Strike.hand(publicBoss.getMaxHealth() * 0.15, 0, 0.0));
                  }

                  if (elapsed() == 45L) {
                     sendCmd("A", "capture pub_A");
                     sendCmd("B", "capture pub_B");
                     sendCmd("C", "capture pub_C");
                  }

                  if (elapsed() >= 60L) {
                     int idx = publicBoss == null ? -1 : publicBoss.getId();
                     boolean aSees = seesBar("A", idx);
                     boolean bSees = seesBar("B", idx);
                     boolean cSees = seesBar("C", idx);
                     boolean bPartyHud = partyFramesVisible("B") >= 1 && hudDrawn("B");
                     boolean aPipeline = pipelineHealthy("A");
                     boolean bPipeline = pipelineHealthy("B");
                     boolean cPipeline = pipelineHealthy("C");
                     record("public_attacker_sees", aSees, barsSummary("A"));
                     record("public_party_member_sees_without_hitting", bSees, barsSummary("B"));
                     record("public_bystander_sees_without_hitting", cSees, barsSummary("C"));
                     record("party_frames_and_vitals_visible", bPartyHud, "B partyFrames=" + partyFramesVisible("B") + " hud=" + hudDrawn("B"));
                     record("all_clients_pipeline_healthy", aPipeline && bPipeline && cPipeline, "A=" + aPipeline + " B=" + bPipeline + " C=" + cPipeline);
                     keepaliveHits = 0;
                     enter(HealthBarsMultiServerAudit.Phase.TEAMMATE_KEEPALIVE);
                  }
                  break;
               case TEAMMATE_KEEPALIVE:
                  if (publicBoss != null && elapsed() % 60L == 20L && keepaliveHits < 3) {
                     publicBoss.setHealth(publicBoss.getMaxHealth() * 0.85F);
                     Combat.strike(a, publicBoss, Strike.hand(publicBoss.getMaxHealth() * 0.05, 0, 0.0));
                     keepaliveHits++;
                  }

                  if (elapsed() >= 200L) {
                     enter(HealthBarsMultiServerAudit.Phase.TEAMMATE_KEEPALIVE_CHECK);
                  }
                  break;
               case TEAMMATE_KEEPALIVE_CHECK: {
                  int id = publicBoss == null ? -1 : publicBoss.getId();
                  boolean bStillSees = seesBar("B", id);
                  record("passive_teammate_keeps_bar_past_8s", bStillSees, barsSummary("B"));
                  c.teleportTo(level, AT.x, AT.y, AT.z - 180.0, Set.of(), 0.0F, 4.0F, true);
                  enter(HealthBarsMultiServerAudit.Phase.LATE_JOIN_AWAY);
                  break;
               }
               case LATE_JOIN_AWAY:
                  if (elapsed() == 30L && publicBoss != null) {
                     publicBoss.setHealth(publicBoss.getMaxHealth() * 0.8F);
                     Combat.strike(a, publicBoss, Strike.hand(publicBoss.getMaxHealth() * 0.1, 0, 0.0));
                  }

                  if (elapsed() >= 55L) {
                     int idx = publicBoss == null ? -1 : publicBoss.getId();
                     record("away_player_clears_bar", !seesBar("C", idx), barsSummary("C"));
                     c.teleportTo(level, AT.x + 2.4, AT.y, AT.z, Set.of(), 8.0F, 4.0F, true);
                     enter(HealthBarsMultiServerAudit.Phase.LATE_JOIN_RETURN);
                  }
                  break;
               case LATE_JOIN_RETURN:
                  if (elapsed() == 25L) {
                     sendCmd("C", "capture late_join_C");
                  }

                  if (elapsed() >= 35L) {
                     enter(HealthBarsMultiServerAudit.Phase.LATE_JOIN_CHECK);
                  }
                  break;
               case LATE_JOIN_CHECK: {
                  int id = publicBoss == null ? -1 : publicBoss.getId();
                  record("late_joiner_returning_tracker_sees_bar", seesBar("C", id), barsSummary("C"));
                  enter(HealthBarsMultiServerAudit.Phase.PRIVATE_FIGHT_STAGE);
                  break;
               }
               case PRIVATE_FIGHT_STAGE:
                  placePlayers(level, a, b, c, false);
                  clearMobs(level);
                  privateLeader = spawn(level, "bandit_leader", 8, AT.add(0.0, 0.0, 7.0), a);
                  enter(HealthBarsMultiServerAudit.Phase.PRIVATE_FIGHT_CHECK);
                  break;
               case PRIVATE_FIGHT_CHECK:
                  if (elapsed() == 25L && privateLeader != null) {
                     Combat.strike(a, privateLeader, Strike.hand(privateLeader.getMaxHealth() * 0.2, 0, 0.0));
                  }

                  if (elapsed() == 50L) {
                     sendCmd("B", "capture priv_B");
                     sendCmd("C", "capture priv_C");
                  }

                  if (elapsed() >= 65L) {
                     int id = privateLeader == null ? -1 : privateLeader.getId();
                     record("private_owner_sees", seesBar("A", id), barsSummary("A"));
                     record("private_party_member_sees_without_hitting", seesBar("B", id), barsSummary("B"));
                     record("private_outsider_isolated", !seesBar("C", id), barsSummary("C"));
                     enter(HealthBarsMultiServerAudit.Phase.DOT_FIGHT_STAGE);
                  }
                  break;
               case DOT_FIGHT_STAGE:
                  clearMobs(level);
                  dotBoar = spawn(level, "boar", 3, AT.add(0.0, 0.0, 6.5), null);
                  enter(HealthBarsMultiServerAudit.Phase.DOT_FIGHT_CHECK);
                  break;
               case DOT_FIGHT_CHECK:
                  if (elapsed() == 20L && dotBoar != null) {
                     DamageSource burn = new DamageSource(
                        level.registryAccess()
                           .lookupOrThrow(Registries.DAMAGE_TYPE)
                           .getOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, BlockClover.id("magna_burn"))),
                        a
                     );
                     dotBoar.hurtServer(level, burn, 3.0F);
                  }

                  if (elapsed() >= 45L) {
                     int id = dotBoar == null ? -1 : dotBoar.getId();
                     record("dot_burn_shows_bar_attacker", seesBar("A", id), barsSummary("A"));
                     record("dot_burn_shows_bar_teammate", seesBar("B", id), barsSummary("B"));
                     enter(HealthBarsMultiServerAudit.Phase.FINISH);
                  }
                  break;
               case FINISH:
                  finish();
            }
         }
      }
   }

   private static void placePlayers(ServerLevel level, ServerPlayer a, ServerPlayer b, ServerPlayer c, boolean farC) {
      a.setGameMode(GameType.SURVIVAL);
      b.setGameMode(GameType.SURVIVAL);
      c.setGameMode(GameType.SURVIVAL);
      a.setHealth(a.getMaxHealth());
      b.setHealth(b.getMaxHealth());
      c.setHealth(c.getMaxHealth());
      a.teleportTo(level, AT.x, AT.y, AT.z, Set.of(), 0.0F, 4.0F, true);
      b.teleportTo(level, AT.x - 2.4, AT.y, AT.z, Set.of(), -8.0F, 4.0F, true);
      c.teleportTo(level, AT.x + 2.4, AT.y, farC ? AT.z - 180.0 : AT.z, Set.of(), 8.0F, 4.0F, true);
   }

   private static Mob spawn(ServerLevel level, String kit, int lv, Vec3 pos, @Nullable ServerPlayer privateOwner) {
      Mob mob;
      if (FighterLooks.look(kit) == null) {
         CloverBeast beast = CloverNpcs.spawnBeast(
            level, (EntityType<CloverBeast>)(FighterLooks.wolf(kit) ? CloverNpcs.WOLF : CloverNpcs.BOAR).get(), pos, 180.0F, true
         );
         mob = beast;
      } else {
         CloverPerson person = CloverNpcs.spawnPerson(level, "", pos, 180.0F, true);
         person.setLook(FighterLooks.look(kit));
         mob = person;
      }

      FighterKits.attach(mob, kit, lv, privateOwner == null ? null : privateOwner.getUUID());
      if (privateOwner != null) {
         FightGroups.claim(mob, privateOwner);
      }

      ((CloverFighter)mob).setBrain(new HealthBarsMultiServerAudit.Still());
      return mob;
   }

   private static void clearMobs(ServerLevel level) {
      for (Entity e : level.getEntities(
         (Entity)null, new AABB(AT.x - 40.0, AT.y - 10.0, AT.z - 40.0, AT.x + 40.0, AT.y + 30.0, AT.z + 40.0), x -> x instanceof Mob
      )) {
         e.discard();
      }
   }

   private static void enter(HealthBarsMultiServerAudit.Phase next) {
      phase = next;
      phaseStart = tick;
      log("phase -> " + next + " at tick " + tick);
   }

   private static long elapsed() {
      return tick - phaseStart;
   }

   private static void sendCmd(String role, String line) {
      try {
         Files.writeString(DIR.resolve("cmd_" + role + ".txt"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   @Nullable
   private static JsonObject view(String role) {
      Path path = DIR.resolve("view_" + role + ".json");
      if (!Files.exists(path)) {
         return null;
      } else {
         try {
            return (JsonObject)JSON.fromJson(Files.readString(path), JsonObject.class);
         } catch (Exception var3) {
            return null;
         }
      }
   }

   private static boolean seesBar(String role, int entityId) {
      if (entityId < 0) {
         return false;
      } else {
         JsonObject v = view(role);
         if (v != null && v.has("bars")) {
            for (JsonElement el : v.getAsJsonArray("bars")) {
               JsonObject b = el.getAsJsonObject();
               if (b.get("entity").getAsInt() == entityId && b.get("cover").getAsDouble() > 0.9) {
                  return true;
               }
            }

            return false;
         } else {
            return false;
         }
      }
   }

   private static int partyFramesVisible(String role) {
      JsonObject v = view(role);
      return v != null && v.has("partyFramesVisible") ? v.get("partyFramesVisible").getAsInt() : 0;
   }

   private static boolean hudDrawn(String role) {
      JsonObject v = view(role);
      return v != null && v.has("vitalsTexel") && v.get("vitalsTexel").getAsInt() >= 1;
   }

   private static boolean pipelineHealthy(String role) {
      JsonObject v = view(role);
      return v != null && v.has("pipelineHealthy") && v.get("pipelineHealthy").getAsBoolean();
   }

   private static String barsSummary(String role) {
      JsonObject v = view(role);
      return v == null ? "no-view" : String.valueOf(v.get("bars"));
   }

   private static void record(String name, boolean ok, String detail) {
      if (ok) {
         pass(name, detail);
      } else {
         fail(name, detail);
      }
   }

   private static void pass(String name, String detail) {
      CHECKS.put(name, "pass");
      log("PASS " + name + ": " + detail);
   }

   private static void fail(String name, String detail) {
      CHECKS.put(name, "FAIL: " + detail);
      log("FAIL " + name + ": " + detail);
   }

   private static void log(String line) {
      LOG.add(line);
      BlockClover.LOGGER.info("[HealthBarsMulti] {}", line);
   }

   private static void finish() {
      if (!finished) {
         finished = true;
         writeText(DIR.resolve("done"), "ok");
         long failed = CHECKS.values().stream().filter(v -> !v.equals("pass")).count();
         Map<String, Object> out = new LinkedHashMap<>();
         out.put("status", failed == 0L && !CHECKS.isEmpty() ? "passed" : "failed");
         out.put("passed", CHECKS.size() - failed);
         out.put("failed", failed);
         out.put("checks", CHECKS);
         out.put("log", LOG);

         try {
            if (REPORT.getParent() != null) {
               Files.createDirectories(REPORT.getParent());
            }

            Files.writeString(REPORT, JSON.toJson(out) + "\n");
         } catch (IOException var4) {
            throw new UncheckedIOException(var4);
         }

         server.halt(false);
      }
   }

   private static void writeText(Path path, String text) {
      try {
         if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
         }

         Files.writeString(path, text);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static enum Phase {
      WAIT_CLIENTS,
      FORM_PARTY,
      WAIT_PARTY,
      PUBLIC_FIGHT_STAGE,
      PUBLIC_FIGHT_CHECK,
      TEAMMATE_KEEPALIVE,
      TEAMMATE_KEEPALIVE_CHECK,
      LATE_JOIN_AWAY,
      LATE_JOIN_RETURN,
      LATE_JOIN_CHECK,
      PRIVATE_FIGHT_STAGE,
      PRIVATE_FIGHT_CHECK,
      DOT_FIGHT_STAGE,
      DOT_FIGHT_CHECK,
      FINISH;
   }

   private static final class Still implements FighterBrain {
      @Override
      public void tick() {
      }

      @Override
      public boolean onHurt(DamageSource source, float amount) {
         return true;
      }

      @Override
      public void stop() {
      }
   }
}
