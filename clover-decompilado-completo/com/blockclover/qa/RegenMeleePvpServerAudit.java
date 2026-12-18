package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.HealthCombatActivity;
import com.blockclover.stats.PlayerStats;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jspecify.annotations.Nullable;

public final class RegenMeleePvpServerAudit {
   private static final String USER_A = "RegenQaA";
   private static final String USER_B = "RegenQaB";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final double[] EXPECTED_DAMAGE = new double[]{3.2, 3.2, 3.2, 4.0, 4.8};
   private static final double OUT_STEP = 0.02;
   private static final double IN_STEP = 6.25E-4;
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static MinecraftServer server;
   private static String phase = "waiting";
   private static long phaseStartTick;
   private static long regenAnchorTick = -1L;
   private static float regenStartHp;
   private static float regenPrevHp;
   private static float regenMaxHp;
   private static boolean npcBypassTriggered;
   private static int regenStartFood;
   private static int regenEndFood;
   private static boolean finished;
   private static long startedNs;
   private static final List<RegenMeleePvpServerAudit.HitRow> HITS = new ArrayList<>();
   private static final List<RegenMeleePvpServerAudit.GainRow> GAINS = new ArrayList<>();
   private static final List<String> LOG = new ArrayList<>();

   private RegenMeleePvpServerAudit() {
   }

   public static void register() {
      startedNs = System.nanoTime();
      NeoForge.EVENT_BUS.addListener(RegenMeleePvpServerAudit::onStarted);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, RegenMeleePvpServerAudit::onLogin);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RegenMeleePvpServerAudit::onTick);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RegenMeleePvpServerAudit::onDamage);
      BlockClover.LOGGER.info("[RegenMeleePvpAudit] Registered (coord={})", DIR.toAbsolutePath());
   }

   private static void onLogin(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer p) {
         String var3 = p.getPlainTextName();
         if ("RegenQaA".equals(var3) || "RegenQaB".equals(var3)) {
            if (!CloverStats.rollDone(p)) {
               CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
            }

            p.setData(CloverAttachments.HAGE_PLACED, true);
            p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
            prepare(p, "RegenQaA".equals(var3) ? new Vec3(0.5, 151.0, 0.5) : new Vec3(0.5, 151.0, 1.75), "RegenQaA".equals(var3) ? 0.0F : 180.0F);
            LOG.add("Logged in " + var3);
         }
      }
   }

   private static void onStarted(ServerStartedEvent event) {
      server = event.getServer();
      ServerLevel level = server.overworld();
      level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
      level.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
      level.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
      level.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, true, server);
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "difficulty normal");
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set 6000");

      for (int x = -12; x <= 12; x++) {
         for (int z = -34; z <= 12; z++) {
            level.setBlockAndUpdate(new BlockPos(x, 150, z), Blocks.STONE_BRICKS.defaultBlockState());

            for (int y = 1; y <= 5; y++) {
               level.setBlockAndUpdate(new BlockPos(x, 150 + y, z), Blocks.AIR.defaultBlockState());
            }
         }
      }

      try {
         Files.createDirectories(DIR);
         Files.writeString(DIR.resolve("ready"), "ok");
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   @Nullable
   private static ServerPlayer player(String name) {
      return server == null ? null : server.getPlayerList().getPlayerByName(name);
   }

   private static void prepare(ServerPlayer p, Vec3 pos, float yaw) {
      p.setGameMode(GameType.SURVIVAL);
      p.getAbilities().flying = false;
      p.onUpdateAbilities();
      p.removeAllEffects();
      p.setAbsorptionAmount(0.0F);
      p.removeData(CloverAttachments.ROAD_TRINKETS);
      p.removeData(CloverAttachments.BOUND_GRIMOIRES);
      CloverStats.setRace(p, "human", "commoner");
      CloverStats.resetPoints(p);
      CloverStats.setLevel(p, 1);
      p.getInventory().setSelectedSlot(0);
      p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
      p.setHealth(p.getMaxHealth());
      p.getFoodData().setFoodLevel(20);
      p.getFoodData().setSaturation(5.0F);
      p.teleportTo(server.overworld(), pos.x, pos.y, pos.z, Set.of(), yaw, 0.0F, true);
      p.setYHeadRot(yaw);
      p.setYBodyRot(yaw);
      p.setDeltaMovement(Vec3.ZERO);
   }

   private static void onDamage(Post event) {
      if (!finished && "m1_pvp".equals(phase)) {
         ServerPlayer a = player("RegenQaA");
         ServerPlayer b = player("RegenQaB");
         if (a != null && b != null && event.getEntity() == b && event.getSource().getEntity() == a) {
            if (!(event.getInflictedDamage() <= 0.0F)) {
               MeleeComboChain.State st = CloverMeleeCombo.state(a);
               long now = b.level().getGameTime();
               HITS.add(new RegenMeleePvpServerAudit.HitRow(st.step(), now, st.startFrame(), (double)event.getInflictedDamage(), (double)b.getHealth()));
               LOG.add(
                  "PVP_M1_HIT step="
                     + st.step()
                     + " tick="
                     + now
                     + " startFrame="
                     + st.startFrame()
                     + " dmg="
                     + String.format("%.3f", event.getInflictedDamage())
                     + " hpAfter="
                     + String.format("%.3f", b.getHealth())
               );
            }
         }
      }
   }

   private static void onTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      if (!finished && server != null) {
         if ((System.nanoTime() - startedNs) / 1000000000L > 260L) {
            finish("failed", List.of("Timeout waiting in phase " + phase));
         } else {
            ServerPlayer a = player("RegenQaA");
            ServerPlayer b = player("RegenQaB");
            if (a != null && b != null) {
               long now = server.overworld().getGameTime();
               String var5 = phase;
               switch (var5) {
                  case "waiting":
                     if (Files.exists(DIR.resolve("readyA")) && Files.exists(DIR.resolve("readyB"))) {
                        prepare(a, new Vec3(0.5, 151.0, 0.5), 0.0F);
                        prepare(b, new Vec3(0.5, 151.0, 1.75), 180.0F);
                        phase = "m1_pvp";
                        phaseStartTick = now;
                        writePhase("1:m1_pvp:" + now);
                        LOG.add("Started m1_pvp at tick " + now + " maxHp=" + b.getMaxHealth());
                     }
                     break;
                  case "m1_pvp":
                     Vec3 hold = new Vec3(0.5, 151.0, 1.75);
                     if (b.position().distanceTo(hold) > 0.2) {
                        b.teleportTo(server.overworld(), hold.x, hold.y, hold.z, Set.of(), 180.0F, 0.0F, true);
                        b.setDeltaMovement(Vec3.ZERO);
                     }

                     long age = now - phaseStartTick;
                     if (HITS.size() >= 5 && age >= 55L || age >= 120L) {
                        regenAnchorTick = HITS.isEmpty() ? now : HITS.getLast().tick();
                        a.teleportTo(server.overworld(), 0.5, 151.0, -28.5, Set.of(), 180.0F, 0.0F, true);
                        b.getFoodData().setFoodLevel(20);
                        b.getFoodData().setSaturation(0.0F);
                        b.causeFoodExhaustion(7.2F);
                        regenStartFood = b.getFoodData().getFoodLevel();
                        regenStartHp = b.getHealth();
                        regenPrevHp = regenStartHp;
                        regenMaxHp = b.getMaxHealth();
                        npcBypassTriggered = false;
                        phase = "pvp_regen";
                        phaseStartTick = now;
                        writePhase("2:pvp_regen:" + regenAnchorTick);
                        LOG.add(
                           "Started pvp_regen at tick "
                              + now
                              + " anchor="
                              + regenAnchorTick
                              + " bHp="
                              + regenStartHp
                              + "/"
                              + regenMaxHp
                              + " hits="
                              + HITS.size()
                        );
                     }
                     break;
                  case "pvp_regen":
                     int rel = (int)(now - regenAnchorTick);
                     if (!npcBypassTriggered && rel >= 20) {
                        npcBypassTriggered = true;
                        HealthCombatActivity.pursued(b);
                        LOG.add("Triggered NPC pursued(B) anti-bypass check at relTick=" + rel);
                     }

                     float hp = b.getHealth();
                     if (hp > regenPrevHp + 1.0E-4F) {
                        GAINS.add(new RegenMeleePvpServerAudit.GainRow(rel, (double)hp, (double)(hp - regenPrevHp)));
                     }

                     regenPrevHp = hp;
                     if (rel >= 330 || hp >= regenMaxHp - 0.001F && rel >= 275) {
                        regenEndFood = b.getFoodData().getFoodLevel();
                        evaluate();
                     }
               }
            }
         }
      }
   }

   private static void evaluate() {
      List<String> failures = new ArrayList<>();
      if (HITS.size() != 5) {
         failures.add("Expected 5 PvP M1 hits, got " + HITS.size());
      } else {
         double totalDmg = 0.0;
         double baseHit = HITS.getFirst().damage();

         for (int i = 0; i < 5; i++) {
            RegenMeleePvpServerAudit.HitRow h = HITS.get(i);
            totalDmg += h.damage();
            if (h.step() != i) {
               failures.add("Hit " + i + " had step " + h.step());
            }

            double expectedRatio = EXPECTED_DAMAGE[i] / EXPECTED_DAMAGE[0];
            if (Math.abs(h.damage() - baseHit * expectedRatio) > 0.08) {
               failures.add("Step " + i + " damage " + h.damage() + " ratio mismatch vs step 0 " + baseHit);
            }

            if (h.damage() > EXPECTED_DAMAGE[i] + 0.15 || h.damage() < EXPECTED_DAMAGE[i] * 0.8) {
               failures.add("Step " + i + " damage " + h.damage() + " outside -20% range around " + EXPECTED_DAMAGE[i]);
            }

            if (i > 0) {
               long frameGap = h.startFrame() - HITS.get(i - 1).startFrame();
               long minGap = MeleeComboChain.playerFrames(MeleeComboChain.chainFrames(i - 1));
               if (frameGap < minGap) {
                  failures.add("Step " + i + " startFrame gap " + frameGap + " < scaled handoff " + minGap);
               }
            }
         }

         if (totalDmg > 19.0 || totalDmg < 15.0) {
            failures.add("Total 5-hit PvP damage " + totalDmg + " expected ~18.4 (-20% from 23.0)");
         }
      }

      double fastThresh = regenMaxHp * 0.02 * 0.5;
      double trickleTarget = regenMaxHp * 6.25E-4;
      List<RegenMeleePvpServerAudit.GainRow> before3s = GAINS.stream().filter(g -> g.relTick() < 59).toList();
      List<RegenMeleePvpServerAudit.GainRow> bypassFast = GAINS.stream().filter(g -> g.relTick() < 199 && g.delta() >= fastThresh).toList();
      List<RegenMeleePvpServerAudit.GainRow> trickleWindow = GAINS.stream()
         .filter(g -> g.relTick() >= 60 && g.relTick() < 200 && Math.abs(g.delta() - trickleTarget) <= Math.max(0.006, trickleTarget * 0.15))
         .toList();
      List<RegenMeleePvpServerAudit.GainRow> fastWindow = GAINS.stream().filter(g -> g.relTick() >= 199 && g.delta() >= fastThresh).toList();
      if (!before3s.isEmpty()) {
         failures.add("Heal before 3 s no-damage trickle: " + before3s);
      }

      if (!npcBypassTriggered) {
         failures.add("NPC anti-bypass trigger did not run");
      }

      if (!bypassFast.isEmpty()) {
         failures.add("Fast out-of-combat regen fired before 10 s PvP delay: " + bypassFast);
      }

      if (trickleWindow.size() < 20) {
         failures.add("Expected >=20 in-combat trickle pulses in 3-10 s, got " + trickleWindow.size());
      }

      if (fastWindow.isEmpty() || Math.abs(fastWindow.getFirst().relTick() - 200) > 2) {
         failures.add("First fast PvP out-of-combat pulse did not land at tick 200 (10 s): " + (fastWindow.isEmpty() ? "none" : fastWindow.getFirst()));
      }

      if (regenPrevHp < regenMaxHp - 0.01F) {
         failures.add("Defender did not reach full HP after PvP out-of-combat refill: " + regenPrevHp + "/" + regenMaxHp);
      }

      if (regenEndFood >= regenStartFood) {
         failures.add("Heal exhaustion did not spend primed hunger point: food " + regenStartFood + " -> " + regenEndFood);
      }

      finish(failures.isEmpty() ? "passed" : "failed", failures);
   }

   private static void writePhase(String text) {
      try {
         Files.writeString(DIR.resolve("phase.txt"), text);
      } catch (IOException var2) {
         throw new UncheckedIOException(var2);
      }
   }

   private static void finish(String status, List<String> failures) {
      if (!finished) {
         finished = true;
         Map<String, Object> out = new LinkedHashMap<>();
         out.put("status", status);
         out.put("playerRate", MeleeComboChain.playerRate());
         out.put("pvpHits", HITS);
         out.put("regenStartHp", regenStartHp);
         out.put("regenEndHp", regenPrevHp);
         out.put("regenMaxHp", regenMaxHp);
         out.put("regenStartFood", regenStartFood);
         out.put("regenEndFood", regenEndFood);
         out.put("npcBypassTriggered", npcBypassTriggered);
         out.put("gainCount", GAINS.size());
         out.put("firstGain", GAINS.isEmpty() ? null : GAINS.getFirst());
         out.put("firstFastGain", GAINS.stream().filter(g -> g.delta() >= regenMaxHp * 0.02 * 0.5).findFirst().orElse(null));
         out.put("failures", failures);
         out.put("log", LOG);

         try {
            Files.createDirectories(DIR);
            Files.writeString(DIR.resolve("server-audit.json"), JSON.toJson(out));
            Files.writeString(DIR.resolve("phase.txt"), "DONE:" + status);
            Files.writeString(DIR.resolve("done"), status);
         } catch (IOException var4) {
            throw new UncheckedIOException(var4);
         }

         BlockClover.LOGGER.info("[RegenMeleePvpAudit] Finished: {} (failures={})", status, failures);
         server.halt(false);
      }
   }

   private record GainRow(int relTick, double hp, double delta) {
   }

   private record HitRow(int step, long tick, long startFrame, double damage, double hpAfter) {
   }
}
