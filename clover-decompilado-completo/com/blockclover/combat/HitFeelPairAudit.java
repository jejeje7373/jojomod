package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverPages;
import com.blockclover.network.HitFeelPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.ServerSkillTwoPlayerDirector;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class HitFeelPairAudit {
   public static final List<String> PASSES = List.of("harpe_strafe", "harpe_sprint", "brawl", "bystander", "slider_off", "harpe_kill");
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final int PAD_Y = 150;
   private static final int PASS_TICKS = 800;
   private static final Map<String, Object> report = new LinkedHashMap<>();
   private static final List<String> issues = new ArrayList<>();
   private static final List<Map<String, Object>> sent = new ArrayList<>();
   private static final Set<String> pairTicks = new HashSet<>();
   private static final List<String> landedTicks = new ArrayList<>();
   private static MinecraftServer server;
   private static int step;
   private static int pass = -1;
   private static int passAt;
   private static int duplicates;
   private static final Set<String> killedB = new HashSet<>();
   private static boolean finished;
   private static boolean castSeen;
   private static boolean settled;
   private static Mob dummy;

   private HitFeelPairAudit() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         ServerLevel level = server.overworld();
         level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
         level.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, true, server);
         MutableBlockPos pos = new MutableBlockPos();

         for (int x = -16; x <= 16; x++) {
            for (int z = -12; z <= 20; z++) {
               level.setBlock(pos.set(x, 150, z), Blocks.STONE.defaultBlockState(), 2);

               for (int y = 151; y <= 158; y++) {
                  level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
               }
            }
         }

         signal("server_ready.txt");
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && role(p) != null) {
            if (!CloverStats.rollDone(p)) {
               CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
            }

            p.setData(CloverAttachments.HAGE_PLACED, true);
            p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
            ServerSkillTwoPlayerDirector.stagePlayerAllProgress(p);
            CloverPages.qaOpenAll(p);
            if (role(p).equals("A")) {
               ServerSkillTwoPlayerDirector.equipAndApplyNodes(p, "mars", List.of());
            }

            place(p, 0.0, role(p).equals("A") ? 0.0 : 7.0, role(p).equals("A") ? 0.0F : 180.0F);
         }
      });
      HitFeelSend.qaSent = HitFeelPairAudit::sent;
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (pass >= 0 && e.getSource().getEntity() instanceof ServerPlayer by && "A".equals(role(by))) {
            landedTicks.add(PASSES.get(pass) + "|" + server.getTickCount() + "|" + e.getEntity().getId());
         }
      });
      NeoForge.EVENT_BUS.addListener(LivingDeathEvent.class, e -> {
         if (pass >= 0 && e.getEntity() instanceof ServerPlayer p && "B".equals(role(p))) {
            killedB.add(PASSES.get(pass));
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> {
         if (!finished) {
            try {
               tick();
            } catch (RuntimeException var2) {
               BlockClover.LOGGER.error("Hit feel pair QA failed in step {}", step, var2);
               issues.add(var2.toString());
               finish();
            }
         }
      });
   }

   private static void sent(HitFeelPayload p, List<ServerPlayer> to) {
      int now = server.getTickCount();
      if (!pairTicks.add(now + "|" + p.attacker() + "|" + p.victim())) {
         duplicates++;
      }

      Map<String, Object> row = new LinkedHashMap<>();
      row.put("pass", pass < 0 ? "none" : PASSES.get(pass));
      row.put("tick", now);
      row.put("attacker", name(p.attacker()));
      row.put("victim", name(p.victim()));
      row.put("move", p.move());
      row.put("contact", p.contact() == 255 ? "last" : String.valueOf(p.contact()));
      row.put("tier", HitFeelRules.TIERS.get(p.tier()));
      row.put("flags", p.flags());
      row.put("to", to.stream().map(x -> role(x) == null ? x.getScoreboardName() : role(x)).sorted().toList());
      sent.add(row);
   }

   private static void tick() {
      int now = server.getTickCount();
      ServerPlayer a = server.getPlayerList().getPlayerByName("CloverQaA");
      ServerPlayer b = server.getPlayerList().getPlayerByName("CloverQaB");
      if (step > 0 && step < 3 && (a == null || b == null) && pass < 0) {
         throw new IllegalStateException("a client left in step " + step);
      } else {
         switch (step) {
            case 0:
               if (a == null || a.tickCount < 40) {
                  return;
               }

               if (!has("launch_b.txt")) {
                  signal("launch_b.txt");
               }

               if (b == null || b.tickCount < 40) {
                  return;
               }

               signal("base");
               step++;
               break;
            case 1:
               if (!has("ready_A") || !has("ready_B")) {
                  return;
               }

               startPass(a, b, 0, now);
               step++;
               break;
            case 2:
               String name = PASSES.get(pass);
               if (a == null || b == null) {
                  throw new IllegalStateException("a client left during " + name);
               }

               if (!castSeen && CloverMarsCombat.busy(a)) {
                  castSeen = true;
                  signal("cast_" + pass);
               }

               CloverMana.fill(a);
               a.setHealth(a.getMaxHealth());
               if (!name.equals("harpe_kill") && b.isAlive()) {
                  b.setHealth(b.getMaxHealth());
               }

               if (name.equals("brawl") && Math.abs(b.distanceTo(a) - 1.3) > 0.4) {
                  Vec3 at = a.position().add(a.getLookAngle().multiply(1.0, 0.0, 1.0).normalize().scale(1.3));
                  b.teleportTo(server.overworld(), at.x, at.y, at.z, Set.of(), a.getYRot() + 180.0F, 0.0F, true);
               }

               boolean over = has(pass + "_done_A") && has(pass + "_done_B");
               if (!over && now - passAt < 800) {
                  return;
               }

               if (!settled) {
                  settled = true;
                  return;
               }

               settled = false;
               if (!over) {
                  issues.add(name + ": the clients did not finish the pass in 40 s");
               }

               judge(name);
               if (dummy != null) {
                  dummy.discard();
               }

               dummy = null;
               if (pass + 1 < PASSES.size()) {
                  startPass(a, b, pass + 1, now);
               } else {
                  pass = -1;
                  signal("done");
                  step++;
               }
               break;
            case 3:
               if (has("done_A") && has("done_B")) {
                  finish();
               } else if (a == null && b == null) {
                  throw new IllegalStateException("both clients left before writing done");
               }
               break;
            default:
               throw new IllegalStateException("step " + step);
         }
      }
   }

   private static void startPass(ServerPlayer a, ServerPlayer b, int next, int now) {
      pass = next;
      passAt = now;
      castSeen = false;
      String name = PASSES.get(pass);
      CloverMarsCombat.clearCooldowns(a);
      place(a, 0.0, 0.0, 0.0F);
      switch (name) {
         case "brawl":
            place(b, 0.0, 1.3, 180.0F);
            break;
         case "bystander":
            place(b, 8.0, 6.5, 90.0F);
            dummy = (Mob)EntityTypes.PIG.create(a.level(), EntitySpawnReason.COMMAND);
            dummy.snapTo(0.5, 151.0, 6.5, 180.0F, 0.0F);
            dummy.setNoAi(true);
            dummy.setSilent(true);
            dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
            dummy.setHealth(1000.0F);
            a.level().addFreshEntity(dummy);
            break;
         case "harpe_kill":
            place(b, 0.0, 7.0, 180.0F);
            b.setHealth(2.0F);
            break;
         default:
            place(b, 0.0, 7.0, 180.0F);
      }

      try {
         Files.writeString(DIR.resolve("pass_" + pass), name);
      } catch (IOException var7) {
         throw new IllegalStateException(var7);
      }
   }

   private static void judge(String name) {
      List<Map<String, Object>> rows = sent.stream().filter(rx -> name.equals(rx.get("pass"))).toList();
      List<String> tiers = rows.stream().map(rx -> rx.get("tier") + "@" + rx.get("contact")).toList();
      String victim = name.equals("bystander") ? "dummy" : "B";
      List<Map<String, Object>> onVictim = rows.stream().filter(rx -> "A".equals(rx.get("attacker")) && victim.equals(rx.get("victim"))).toList();
      long landed = landedTicks.stream().filter(t -> t.startsWith(name + "|")).map(t -> t.split("\\|")[1]).distinct().count();
      Set<String> payloadTicks = new HashSet<>();
      onVictim.forEach(rx -> payloadTicks.add(String.valueOf(rx.get("tick"))));
      long unsent = landedTicks.stream()
         .filter(t -> t.startsWith(name + "|"))
         .map(t -> t.split("\\|")[1])
         .distinct()
         .filter(t -> !payloadTicks.contains(t))
         .count();
      boolean finisher = onVictim.stream().anyMatch(rx -> "finisher".equals(rx.get("tier")) && "last".equals(rx.get("contact")));
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("payloads", rows.size());
      out.put("payloads_on_" + victim, onVictim.size());
      out.put("ticks_with_a_landed_hit", landed);
      out.put("landed_ticks_without_payload", unsent);
      out.put("tiers", tiers);
      out.put("finisher_on_last_contact", finisher);
      out.put("recipients", onVictim.stream().map(rx -> rx.get("to")).distinct().toList());
      report.put(name, out);
      require(!onVictim.isEmpty(), name + ": A's hits on " + victim + " sent hit feel");
      if (!onVictim.isEmpty()) {
         require(unsent == 0L, name + ": every tick a hit landed sent a payload (" + unsent + " did not)");

         for (Map<String, Object> r : onVictim) {
            List<String> to = (List<String>)r.get("to");
            require(to.containsAll(List.of("A", "B")), name + ": both clients received the hit (attacker, victim or bystander) " + to);
         }

         if (name.startsWith("harpe") || name.equals("bystander") || name.equals("slider_off")) {
            require("heavy".equals(onVictim.getFirst().get("tier")) || name.equals("harpe_kill"), name + ": Harpe's first landed blade is heavy " + tiers);
            require(onVictim.stream().allMatch(rx -> "mars_harpe".equals(rx.get("move"))), name + ": every payload is keyed mars_harpe");
         }

         if (name.equals("bystander") || name.equals("slider_off")) {
            require(finisher, name + ": the last blade on a still target is the finisher " + tiers);
         }

         if (name.equals("brawl")) {
            require(
               onVictim.size() >= 3
                  && onVictim.stream()
                     .allMatch(rx -> "basic_brawl".equals(rx.get("move")) && ("light".equals(rx.get("tier")) || "heavy".equals(rx.get("tier")))),
               "brawl: a hand string of light and heavy hits " + tiers
            );
         }

         if (name.equals("harpe_kill")) {
            require(killedB.contains(name), "harpe_kill: B died in this pass");
            require(onVictim.stream().anyMatch(rx -> "kill".equals(rx.get("tier"))), "harpe_kill: the killing blade is the kill tier " + tiers);
         }
      }
   }

   private static void place(ServerPlayer p, double right, double ahead, float yaw) {
      p.setGameMode(GameType.SURVIVAL);
      p.setHealth(p.getMaxHealth());
      p.teleportTo(server.overworld(), 0.5 + right, 151.0, 0.5 + ahead, Set.of(), yaw, 0.0F, true);
   }

   private static String role(ServerPlayer p) {
      String var1 = p.getScoreboardName();

      return switch (var1) {
         case "CloverQaA" -> "A";
         case "CloverQaB" -> "B";
         default -> null;
      };
   }

   private static String name(int id) {
      if (dummy != null && dummy.getId() == id) {
         return "dummy";
      } else {
         return server.overworld().getEntity(id) instanceof ServerPlayer p && role(p) != null ? role(p) : "#" + id;
      }
   }

   private static void require(boolean good, String label) {
      if (!good) {
         issues.add(label);
      }
   }

   private static boolean has(String file) {
      return Files.exists(DIR.resolve(file));
   }

   private static void signal(String file) {
      try {
         Files.writeString(DIR.resolve(file), "ok");
      } catch (IOException var2) {
         throw new IllegalStateException(var2);
      }
   }

   private static void finish() {
      finished = true;
      HitFeelSend.qaSent = null;
      require(duplicates == 0, "one payload per attacker and victim per tick (" + duplicates + " duplicates)");
      report.put("one_payload_per_pair_per_tick", duplicates == 0);
      report.put("payloads", sent);
      report.put("dedicated", server.isDedicatedServer());
      report.put("failures", issues);
      report.put("status", issues.isEmpty() ? "passed" : "failed");

      try {
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report));
      } catch (IOException var4) {
         throw new IllegalStateException(var4);
      } finally {
         server.halt(false);
      }
   }
}
