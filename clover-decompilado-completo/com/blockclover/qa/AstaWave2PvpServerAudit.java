package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.DodgeLog;
import com.blockclover.combat.FighterKits;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.magic.CloverAntiMagicStrain;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverDemonSlayerRules;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.npc.CloverFighter;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.ServerSkillTwoPlayerDirector;
import com.blockclover.stats.CloverMana;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jspecify.annotations.Nullable;

public final class AstaWave2PvpServerAudit {
   private static final String USER_A = "AstaQaA";
   private static final String USER_B = "AstaQaB";
   private static final String FLANK = "asta_demon_slayer_flank_lunge";
   private static final String BEAM = "knight_piercing_ray";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final int REPS = Math.max(1, Integer.parseInt(System.getenv().getOrDefault("CLOVER_QA_REPS", "20")));
   private static final int SAFE_REPS = Math.max(3, REPS / 4);
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static final List<AstaWave2PvpServerAudit.Trial> TRIALS = List.of(
      new AstaWave2PvpServerAudit.Trial("sword_close", "flat", "mars", 0.5, 151.0, -1.2, 0.0F, 0.5, 46, REPS, 0.95, "B damaged by the strike"),
      new AstaWave2PvpServerAudit.Trial("sword_strafe", "flat", "mars", -2.0, 151.0, -2.0, -90.0F, 0.4, 46, REPS, 0.8, "B damaged by the strike"),
      new AstaWave2PvpServerAudit.Trial("sword_sprint_away", "flat", "mars", 0.5, 151.0, -1.7, 180.0F, 0.3, 40, REPS, 0.0, "B damaged (report only)"),
      new AstaWave2PvpServerAudit.Trial("sword_sprint_start", "flat", "mars", 0.5, 151.0, -1.7, 180.0F, 0.3, 40, REPS, 0.8, "B damaged by the strike"),
      new AstaWave2PvpServerAudit.Trial("sword_sprint_start_far", "flat", "mars", 0.5, 151.0, -2.3, 180.0F, 0.3, 40, REPS, 0.8, "B damaged by the strike"),
      new AstaWave2PvpServerAudit.Trial("sword_sprint_outside", "flat", "mars", 0.5, 151.0, -3.6, 180.0F, 0.3, 40, REPS, 0.0, "B damaged (report only)"),
      new AstaWave2PvpServerAudit.Trial("sword_jump", "flat", "mars", 0.5, 151.0, -1.9, 0.0F, 0.4, 40, REPS, 0.8, "B damaged by the strike"),
      new AstaWave2PvpServerAudit.Trial("sword_fly", "flat", "mars", -1.0, 152.65, -1.9, 0.0F, 0.3, 40, REPS, 0.6, "B damaged by the strike"),
      new AstaWave2PvpServerAudit.Trial(
         "sword_close_cone_wall", "wall_close", "mars", 0.5, 151.0, -0.8, 0.0F, 0.0, 34, SAFE_REPS, 1.0, "no damage through the wall"
      ),
      new AstaWave2PvpServerAudit.Trial("flank_sprint", "flat", "mars", -2.5, 151.0, -7.8, -90.0F, 0.6, 50, REPS, 0.85, "cast and B cut"),
      new AstaWave2PvpServerAudit.Trial("flank_turn", "flat", "mars", -2.5, 151.0, -7.5, -90.0F, 0.6, 50, REPS, 0.8, "cast and B cut"),
      new AstaWave2PvpServerAudit.Trial("flank_jump", "flat", "mars", -2.5, 151.0, -7.5, -90.0F, 0.6, 50, REPS, 0.8, "cast and B cut"),
      new AstaWave2PvpServerAudit.Trial("flank_dodge", "flat", "mars", 0.5, 151.0, -7.0, -90.0F, 0.6, 50, REPS, 0.9, "cast, B dodged, B not cut"),
      new AstaWave2PvpServerAudit.Trial("flank_wall", "flank_pillars", "mars", 0.5, 151.0, -6.5, 0.0F, 0.0, 50, SAFE_REPS, 1.0, "cast, never inside a block"),
      new AstaWave2PvpServerAudit.Trial(
         "flank_ledge", "flank_pit", "mars", 0.5, 151.0, -7.5, 0.0F, 0.0, 50, SAFE_REPS, 1.0, "cast, never below the floor or in a block"
      ),
      new AstaWave2PvpServerAudit.Trial("ward_bolt_45", "flat", "magna", 4.5, 151.0, -4.5, 45.0F, 0.0, 85, REPS, 0.9, "A unhurt, strain rose"),
      new AstaWave2PvpServerAudit.Trial(
         "ward_chains_45", "flat", "revchi", 3.5, 151.0, -3.5, 45.0F, 0.0, 85, REPS, 0.8, "A free at the end, chains cut or never bound"
      ),
      new AstaWave2PvpServerAudit.Trial("ward_beam_45", "flat", "mars", 4.5, 151.0, -4.5, 45.0F, 0.0, 85, REPS, 0.0, "A unhurt by the beam (report only)"),
      new AstaWave2PvpServerAudit.Trial("ward_back_135", "flat", "magna", 4.5, 151.0, 4.5, 135.0F, 0.0, 85, SAFE_REPS, 0.9, "A hit from behind (not cut)"),
      new AstaWave2PvpServerAudit.Trial("ward_burnout_off", "flat", "magna", 4.5, 151.0, -4.5, 45.0F, 0.0, 85, SAFE_REPS, 1.0, "A hit in Burnout"),
      new AstaWave2PvpServerAudit.Trial("hilt_reach", "flat", "mars", 0.5, 151.0, -2.85, 0.0F, 0.15, 40, REPS, 0.95, "B hit, inside the warning"),
      new AstaWave2PvpServerAudit.Trial("hilt_slab", "slab_step", "mars", 0.5, 151.5, -2.6, 0.0F, 0.1, 40, REPS, 0.9, "B hit, A stepped up"),
      new AstaWave2PvpServerAudit.Trial("hilt_dodge", "flat", "mars", 0.5, 151.0, -2.6, 0.0F, 0.1, 40, REPS, 0.9, "B dodged, not hit"),
      new AstaWave2PvpServerAudit.Trial("hilt_ledge", "ledge_pit", "mars", 0.5, 151.0, -5.5, 0.0F, 0.0, 40, SAFE_REPS, 1.0, "A stopped before the drop")
   );
   private static final List<AstaWave2PvpServerAudit.Run> RUNS = new ArrayList<>();
   private static MinecraftServer server;
   private static int runIdx;
   private static long phaseStartTick;
   private static boolean finished;
   private static long startedNs;
   private static double tellReach;
   private static int bHitCount;
   private static int aHitCount;
   @Nullable
   private static Vec3 bAtHit;
   private static boolean castSeen;
   private static long castStart;
   @Nullable
   private static Vec3 castOrigin;
   private static double minDistToB;
   private static boolean aClipped;
   private static boolean hintWritten;
   private static double maxStrainHeat;
   private static double maxAY;
   private static double minAY;
   private static double minAZ;
   private static boolean hiltSeen;
   private static boolean bDodged;
   private static boolean aBoundEver;
   private static int chainBreaksAtStart;
   @Nullable
   private static String probe9;
   @Nullable
   private static String probe12;
   @Nullable
   private static Mob knight;
   private static final StringBuilder TRACE;
   private static final StringBuilder HURT;
   private static String wardHint;
   private static final Map<String, int[]> TALLY;
   private static final Map<String, Integer> TRACES;
   private static final List<Map<String, Object>> ROWS;
   private static final List<String> FAILURES;
   private static final List<String> LOG;

   private AstaWave2PvpServerAudit() {
   }

   public static void register() {
      startedNs = System.nanoTime();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         server.setDifficulty(Difficulty.NORMAL, true);
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "weather clear");
         resetArena(server.overworld(), "flat");
         tellReach = hiltTellReach();
         writeText(DIR.resolve("ready"), "ok");
         log("AstaWave2PvpServerAudit ready (trials=" + TRIALS.size() + ", runs=" + RUNS.size() + ", reps=" + REPS + ", hilt warning reach=" + tellReach + ")");
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            String var3 = p.getPlainTextName();
            if ("AstaQaA".equals(var3) || "AstaQaB".equals(var3)) {
               if (!CloverStats.rollDone(p)) {
                  CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
               }

               p.setData(CloverAttachments.HAGE_PLACED, true);
               p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
               ServerSkillTwoPlayerDirector.stagePlayerAllProgress(p);
               CloverPages.qaOpenAll(p);
               if ("AstaQaA".equals(var3)) {
                  ServerSkillTwoPlayerDirector.equipAndApplyNodes(p, "asta", List.of("braced_wrists", "hilt_check"));
                  p.getInventory().setSelectedSlot(0);
                  if (!CloverUnrealSword.held(p)) {
                     CloverModeService.keyToggle(p);
                  }
               } else {
                  ServerSkillTwoPlayerDirector.equipAndApplyNodes(p, "mars", List.of());
               }

               p.setGameMode(GameType.SURVIVAL);
               p.setInvulnerable(false);
               p.teleportTo(server.overworld(), 0.5, 151.0, "AstaQaA".equals(var3) ? 0.5 : -4.5, Set.of(), "AstaQaA".equals(var3) ? 180.0F : 0.0F, 0.0F, true);
               log("Logged in " + var3 + " held=" + CloverUnrealSword.held(p));
            }
         }
      });
      NeoForge.EVENT_BUS
         .addListener(
            Post.class,
            e -> {
               if (!finished && runIdx >= 0 && !e.getEntity().level().isClientSide()) {
                  if (e.getEntity() instanceof ServerPlayer p) {
                     boolean isB = "AstaQaB".equals(p.getPlainTextName());
                     if (isB) {
                        bHitCount++;
                        if (bAtHit == null) {
                           bAtHit = p.position();
                        }
                     } else if ("AstaQaA".equals(p.getPlainTextName())) {
                        aHitCount++;
                     }

                     if ((isB || "AstaQaA".equals(p.getPlainTextName())) && HURT.length() < 400) {
                        HURT.append(
                           String.format(
                              Locale.ROOT,
                              " %s@%d:%s/%s:%.1f",
                              isB ? "B" : "A",
                              p.level().getGameTime() - phaseStartTick,
                              e.getSource().getMsgId(),
                              Combat.resolvingMove(),
                              e.getHealthDamage()
                           )
                        );
                     }
                  }
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> tick());
   }

   private static double hiltTellReach() {
      try {
         for (JsonElement layer : CloverMoveDef.load("asta_hilt_check").json().getAsJsonArray("layers")) {
            JsonObject o = layer.getAsJsonObject();
            if (o.has("hiltClip") && o.get("hiltClip").getAsBoolean()) {
               return o.getAsJsonObject("params").get("reach").getAsDouble();
            }
         }
      } catch (RuntimeException | IOException var3) {
      }

      return Double.NaN;
   }

   private static void resetArena(ServerLevel level, String arena) {
      MutableBlockPos pos = new MutableBlockPos();

      for (int x = -16; x <= 16; x++) {
         for (int z = -16; z <= 16; z++) {
            for (int y = 145; y < 150; y++) {
               level.setBlock(pos.set(x, y, z), Blocks.STONE.defaultBlockState(), 2);
            }

            level.setBlock(pos.set(x, 150, z), Blocks.STONE.defaultBlockState(), 2);

            for (int y = 151; y <= 157; y++) {
               level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
         }
      }

      switch (arena) {
         case "wall_close":
            for (int x = -3; x <= 3; x++) {
               for (int y = 151; y <= 153; y++) {
                  level.setBlock(pos.set(x, y, 0), Blocks.STONE_BRICKS.defaultBlockState(), 2);
               }
            }
            break;
         case "flank_pillars":
            for (int z = -8; z <= -5; z++) {
               for (int y = 151; y <= 153; y++) {
                  level.setBlock(pos.set(2, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                  level.setBlock(pos.set(-1, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
               }
            }
            break;
         case "flank_pit":
            for (int x = 1; x <= 6; x++) {
               for (int z = -10; z <= -5; z++) {
                  for (int y = 145; y <= 150; y++) {
                     level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                  }
               }
            }
            break;
         case "slab_step":
            BlockState slab = (BlockState)Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);

            for (int x = -3; x <= 3; x++) {
               for (int z = -5; z <= -1; z++) {
                  level.setBlock(pos.set(x, 151, z), slab, 2);
               }
            }
            break;
         case "ledge_pit":
            for (int x = -4; x <= 4; x++) {
               for (int z = -6; z <= -1; z++) {
                  for (int y = 145; y <= 150; y++) {
                     level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                  }
               }
            }
      }
   }

   private static void tick() {
      if (!finished && server != null) {
         long budgetS = 240L + RUNS.stream().mapToLong(r -> r.trial().maxTicks() + 10).sum() / 20L * 2L;
         if (System.nanoTime() - startedNs > budgetS * 1000000000L) {
            FAILURES.add("timeout after " + budgetS + " s at run " + runIdx);
            finish(false);
         } else {
            ServerPlayer a = find("AstaQaA");
            ServerPlayer b = find("AstaQaB");
            if (a != null && b != null) {
               if (Files.exists(DIR.resolve("readyA")) && Files.exists(DIR.resolve("readyB"))) {
                  long now = server.overworld().getGameTime();
                  clearStrays(server.overworld());
                  if (runIdx < 0) {
                     beginRun(0, a, b, now);
                  } else {
                     AstaWave2PvpServerAudit.Run run = RUNS.get(runIdx);
                     AstaWave2PvpServerAudit.Trial tr = run.trial();
                     String id = tr.id();
                     long age = now - phaseStartTick;
                     if ("sword_fly".equals(id)) {
                        b.getAbilities().mayfly = true;
                        b.getAbilities().flying = true;
                        b.setDeltaMovement(Vec3.ZERO);
                        double x = tr.bx() + jitter(run.rep(), 1, tr.jitter()) + Math.min(age, 30L) * 0.08;
                        b.setPos(x, tr.by(), tr.bz() + jitter(run.rep(), 2, tr.jitter()));
                     }

                     if (DodgeLog.since(b, phaseStartTick)) {
                        bDodged = true;
                     }

                     if (Binds.isBound(a)) {
                        aBoundEver = true;
                     }

                     CloverCastService.Running aCast = CloverCastService.casting(a);
                     if (id.startsWith("flank_")) {
                        if (aCast != null && "asta_demon_slayer_flank_lunge".equals(aCast.moveId())) {
                           if (!castSeen) {
                              castSeen = true;
                              castStart = aCast.startTick();
                              castOrigin = a.position();
                           }

                           long castAge = now - castStart;
                           if (castAge == 9L) {
                              probe9 = CloverCastService.flankProbe(a);
                           }

                           if (castAge == 12L) {
                              probe12 = CloverCastService.flankProbe(a);
                           }
                        }

                        if (castSeen) {
                           minDistToB = Math.min(minDistToB, a.position().distanceTo(b.position()));
                           if (a.level().getBlockCollisions(a, a.getBoundingBox().deflate(0.08)).iterator().hasNext()) {
                              aClipped = true;
                           }

                           minAY = Math.min(minAY, a.getY());
                           if (now - castStart <= 16L) {
                              trace(now - castStart, a, b);
                           }
                        }
                     }

                     if (id.startsWith("ward_")) {
                        maxStrainHeat = Math.max(maxStrainHeat, CloverAntiMagicStrain.state(a).heat());
                        writeWardHint(id, b, now);
                     }

                     if (id.startsWith("hilt_")) {
                        maxAY = Math.max(maxAY, a.getY());
                        minAZ = Math.min(minAZ, a.getZ());
                        if (!hiltSeen && CloverSkills.onCooldown(a, "asta_hilt_check")) {
                           hiltSeen = true;
                           castStart = now;
                           castOrigin = a.position();
                        }

                        if (hiltSeen && now - castStart <= 14L) {
                           trace(now - castStart, a, b);
                        }
                     }

                     if (id.startsWith("sword_") && age <= tr.maxTicks() && age % 2L == 0L) {
                        CloverUnrealSword.Start st = CloverUnrealSword.start(a);
                        if (st.strike() >= 0 && TRACE.length() <= 1400) {
                           TRACE.append(
                              String.format(Locale.ROOT, " s%d@%d yaw%.0f tgt%d", st.strike(), st.strikeTick() - phaseStartTick, st.yaw(), st.targetId())
                           );
                        }

                        trace(age, a, b);
                     }

                     if (age >= tr.maxTicks()) {
                        evaluateRun(run, a, b);
                        if (knight != null) {
                           knight.discard();
                           knight = null;
                        }

                        if (runIdx + 1 >= RUNS.size()) {
                           summarize();
                           finish(FAILURES.isEmpty());
                        } else {
                           beginRun(runIdx + 1, a, b, now);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void clearStrays(ServerLevel level) {
      AABB near = new AABB(-40.0, 130.0, -40.0, 40.0, 180.0, 40.0);

      for (Mob mob : level.getEntitiesOfClass(Mob.class, near, m -> m != knight && m.isAlive())) {
         log(
            "Removed stray "
               + BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType())
               + " at "
               + fmt(mob.getX())
               + ","
               + fmt(mob.getY())
               + ","
               + fmt(mob.getZ())
               + " run "
               + runIdx
         );
         mob.discard();
      }
   }

   private static void writeWardHint(String id, ServerPlayer b, long now) {
      if (!hintWritten) {
         int contactLead = (int)Math.ceil((ComboOneChain.contactFrame(0) - ComboOneChain.startFrame(0)) / 3.0 / CloverDemonSlayerRules.STRING_RATE - 1.0E-9);
         long meet;
         if ("ward_beam_45".equals(id)) {
            if (knight == null) {
               return;
            }

            CloverCastService.Running kCast = CloverCastService.casting(knight);
            if (kCast == null) {
               return;
            }

            meet = kCast.startTick() + 27L;
         } else {
            CloverCastService.Running bCast = CloverCastService.casting(b);
            if (bCast == null) {
               return;
            }

            meet = bCast.impactTick();
         }

         hintWritten = true;
         wardHint = " hint@" + (now - phaseStartTick) + " press@" + (meet - contactLead - phaseStartTick) + " meet@" + (meet - phaseStartTick);
         writeText(DIR.resolve("ward_fire.txt"), id + ":" + runIdx + ":" + (meet - contactLead) + ":" + meet);
      }
   }

   private static void trace(long t, ServerPlayer a, ServerPlayer b) {
      if (TRACE.length() <= 1400) {
         TRACE.append(String.format(Locale.ROOT, " t%d A%.2f,%.2f,%.2f B%.2f,%.2f,%.2f", t, a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ()));
      }
   }

   private static double jitter(int rep, int salt, double amp) {
      if (amp <= 0.0) {
         return 0.0;
      } else {
         long h = (rep * 7919L + salt * 104729L + 17L) % 1000L;
         return amp * (h / 500.0 - 1.0);
      }
   }

   private static void beginRun(int idx, ServerPlayer a, ServerPlayer b, long now) {
      runIdx = idx;
      AstaWave2PvpServerAudit.Run run = RUNS.get(idx);
      AstaWave2PvpServerAudit.Trial tr = run.trial();
      phaseStartTick = now;
      bHitCount = 0;
      aHitCount = 0;
      bAtHit = null;
      castSeen = false;
      castStart = -1L;
      castOrigin = null;
      minDistToB = 999.0;
      aClipped = false;
      hintWritten = false;
      maxStrainHeat = 0.0;
      maxAY = 151.0;
      minAY = 999.0;
      minAZ = 999.0;
      hiltSeen = false;
      bDodged = false;
      aBoundEver = false;
      chainBreaksAtStart = CloverRevchiCombat.qaChainBreaks();
      probe9 = null;
      probe12 = null;
      TRACE.setLength(0);
      HURT.setLength(0);
      wardHint = "";

      try {
         Files.deleteIfExists(DIR.resolve("ward_fire.txt"));
      } catch (IOException var15) {
      }

      ServerLevel level = server.overworld();
      boolean newArena = idx == 0 || !RUNS.get(idx - 1).trial().arena().equals(tr.arena()) || run.rep() == 0;
      if (newArena) {
         resetArena(level, tr.arena());
      }

      CloverUnrealSword.stopSwing(a);
      CloverCastService.clearReady(a);
      CloverCastService.clearReady(b);
      CloverSkills.reduceCooldown(a, "asta_hilt_check", 9999);
      a.getCooldowns().removeCooldown(BlockClover.id("asta_hilt_check"));
      a.getCooldowns().removeCooldown(BlockClover.id("asta_demon_slayer_flank_lunge"));
      b.getCooldowns().removeCooldown(BlockClover.id("magna_exploding_fireball"));
      b.getCooldowns().removeCooldown(BlockClover.id("revchi_iron_chain_binding"));
      a.setData(
         CloverAttachments.ANTI_MAGIC_STRAIN,
         "ward_burnout_off".equals(tr.id()) ? new CloverAntiMagicRules.Meter(100.0, now, now + 120L) : CloverAntiMagicRules.Meter.EMPTY
      );
      a.getInventory().setSelectedSlot(0);
      if (!CloverUnrealSword.held(a)) {
         CloverModeService.keyToggle(a);
      }

      if (idx == 0 || !RUNS.get(idx - 1).trial().bookB().equals(tr.bookB())) {
         ServerSkillTwoPlayerDirector.equipAndApplyNodes(b, tr.bookB(), List.of());
      }

      b.getInventory().setSelectedSlot(0);
      boolean flyB = "sword_fly".equals(tr.id());
      b.getAbilities().mayfly = flyB;
      b.getAbilities().flying = flyB;
      b.onUpdateAbilities();
      a.setHealth(a.getMaxHealth());
      b.setHealth(b.getMaxHealth());
      CloverMana.fill(a);
      CloverMana.fill(b);
      a.setDeltaMovement(Vec3.ZERO);
      b.setDeltaMovement(Vec3.ZERO);
      a.setSprinting(false);
      b.setSprinting(false);
      a.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 180.0F, 0.0F, true);
      double bx = tr.bx() + jitter(run.rep(), 1, tr.jitter());
      double bz = tr.bz() + jitter(run.rep(), 2, tr.jitter());
      b.teleportTo(level, bx, tr.by(), bz, Set.of(), tr.yawB(), 0.0F, true);
      if ("ward_beam_45".equals(tr.id())) {
         Vec3 at = new Vec3(-4.5, 151.0, -4.5);
         knight = FighterKits.spawn(level, "hage_trial_knight", at, -45.0F, a.getUUID(), "fighter_knight");
         if (knight != null && FighterKits.attach(knight, "hage_trial_knight", 9, a.getUUID())) {
            ((CloverFighter)knight).setBrain(null);
            knight.setNoAi(true);
            if (!CloverCastService.tryCastNpc(knight, "knight_piercing_ray", () -> a.position().add(0.0, 1.2, 0.0))) {
               log("ward_beam_45 rep " + run.rep() + ": knight refused the beam");
            }
         } else {
            log("ward_beam_45 rep " + run.rep() + ": no knight");
         }
      }

      writeText(DIR.resolve("phase.txt"), idx + ":" + tr.id() + ":" + now + ":" + run.rep());
      if (run.rep() == 0) {
         log("Started " + tr.id() + " x" + tr.reps());
      }
   }

   private static void evaluateRun(AstaWave2PvpServerAudit.Run run, ServerPlayer a, ServerPlayer b) {
      AstaWave2PvpServerAudit.Trial tr = run.trial();
      String t = tr.id();
      boolean ok;
      String detail;
      switch (t) {
         case "sword_close":
         case "sword_strafe":
         case "sword_sprint_away":
         case "sword_sprint_start":
         case "sword_sprint_start_far":
         case "sword_sprint_outside":
         case "sword_jump":
         case "sword_fly":
            ok = bHitCount >= 1;
            detail = "bHits=" + bHitCount;
            break;
         case "sword_close_cone_wall":
            ok = bHitCount == 0;
            detail = "bHitsThroughWall=" + bHitCount;
            break;
         case "flank_sprint":
         case "flank_turn":
         case "flank_jump":
            ok = castSeen && bHitCount >= 1 && minDistToB <= 2.6;
            detail = "cast=" + castSeen + " bHits=" + bHitCount + " minDist=" + fmt(minDistToB) + " dodged=" + bDodged;
            break;
         case "flank_dodge":
            ok = castSeen && bDodged && bHitCount == 0;
            detail = "cast=" + castSeen + " dodged=" + bDodged + " bHits=" + bHitCount;
            break;
         case "flank_wall":
            ok = castSeen && !aClipped;
            detail = "cast=" + castSeen + " clipped=" + aClipped;
            break;
         case "flank_ledge":
            ok = castSeen && !aClipped && minAY >= 150.8;
            detail = "cast=" + castSeen + " clipped=" + aClipped + " minAY=" + fmt(minAY) + " bHits=" + bHitCount;
            break;
         case "ward_bolt_45":
            ok = aHitCount == 0 && maxStrainHeat >= 20.0;
            detail = "aHits=" + aHitCount + " strain=" + maxStrainHeat + " hint=" + hintWritten;
            break;
         case "ward_chains_45":
            int breaks = CloverRevchiCombat.qaChainBreaks() - chainBreaksAtStart;
            ok = !Binds.isBound(a) && (breaks > 0 || !aBoundEver) && hintWritten;
            detail = "bound=" + aBoundEver + " breaks=" + breaks + " aHits=" + aHitCount + " strain=" + maxStrainHeat + " hint=" + hintWritten;
            break;
         case "ward_beam_45":
            ok = aHitCount == 0 && hintWritten;
            detail = "aHits=" + aHitCount + " strain=" + maxStrainHeat + " hint=" + hintWritten;
            break;
         case "ward_back_135":
         case "ward_burnout_off":
            ok = aHitCount >= 1;
            detail = "aHits=" + aHitCount;
            break;
         case "hilt_reach":
         case "hilt_slab":
            boolean inside = true;
            if (bAtHit != null && castOrigin != null) {
               inside = castOrigin.z - bAtHit.z - 0.3 <= tellReach + 0.05;
            }

            boolean stepped = !"hilt_slab".equals(tr.id()) || maxAY >= 151.4;
            ok = hiltSeen && bHitCount >= 1 && inside && stepped;
            detail = "cast=" + hiltSeen + " bHits=" + bHitCount + " insideWarning=" + inside + " maxAY=" + fmt(maxAY) + " minAZ=" + fmt(minAZ);
            break;
         case "hilt_dodge":
            ok = hiltSeen && bDodged && bHitCount == 0;
            detail = "cast=" + hiltSeen + " dodged=" + bDodged + " bHits=" + bHitCount;
            break;
         case "hilt_ledge":
            ok = hiltSeen && a.getY() >= 150.85 && minAZ > -1.0;
            detail = "cast=" + hiltSeen + " aY=" + fmt(a.getY()) + " minAZ=" + fmt(minAZ);
            break;
         default:
            ok = false;
            detail = "unknown";
      }

      int[] t = TALLY.computeIfAbsent(tr.id(), k -> new int[2]);
      t[1]++;
      if (ok) {
         t[0]++;
      }

      if (!ok) {
         int shown = TRACES.merge(tr.id(), 1, Integer::sum);
         if (shown <= 3) {
            log(
               tr.id()
                  + " rep "
                  + run.rep()
                  + " miss: "
                  + detail
                  + (probe9 != null ? " | t9 " + probe9 : "")
                  + (probe12 != null ? " | t12 " + probe12 : "")
                  + wardHint
                  + " | hurt"
                  + HURT
                  + " |"
                  + TRACE
            );
         }
      }
   }

   private static void summarize() {
      for (AstaWave2PvpServerAudit.Trial tr : TRIALS) {
         int[] t = TALLY.getOrDefault(tr.id(), new int[2]);
         if (t[1] != 0 || !RUNS.stream().noneMatch(r -> r.trial() == tr)) {
            double rate = t[1] == 0 ? 0.0 : (double)t[0] / t[1];
            boolean ok = t[1] > 0 && rate + 1.0E-9 >= tr.need();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("trial", tr.id());
            row.put("passed", ok);
            row.put("rate", Math.round(rate * 1000.0) / 10.0);
            row.put("success", t[0]);
            row.put("runs", t[1]);
            row.put("need", tr.need() * 100.0);
            row.put("counts", tr.success());
            ROWS.add(row);
            String line = String.format(Locale.ROOT, "%s: %d/%d = %.0f%% (need %.0f%%)", tr.id(), t[0], t[1], rate * 100.0, tr.need() * 100.0);
            if (!ok) {
               FAILURES.add(line);
            }

            log("RATE " + line + (ok ? "" : "  FAIL"));
         }
      }
   }

   private static String fmt(double v) {
      return String.format(Locale.ROOT, "%.2f", v);
   }

   private static void finish(boolean passed) {
      if (!finished) {
         finished = true;
         writeText(DIR.resolve("phase.txt"), "DONE:" + (passed ? "passed" : "failed"));
         writeText(DIR.resolve("done"), passed ? "passed" : "failed");
         Map<String, Object> report = new LinkedHashMap<>();
         report.put("status", passed ? "passed" : "failed");
         report.put("reps", REPS);
         report.put("hiltWarningReach", tellReach);
         report.put("trials", ROWS);
         report.put("failures", FAILURES);
         report.put("log", LOG);
         String body = JSON.toJson(report);
         writeText(DIR.resolve("server-audit.json"), body);
         String outProp = System.getProperty("blockclover.serverAuditOutput");
         if (outProp != null && !outProp.isBlank()) {
            writeText(Path.of(outProp), body);
         }

         if (server != null) {
            server.halt(false);
         }
      }
   }

   @Nullable
   private static ServerPlayer find(String name) {
      return server == null ? null : server.getPlayerList().getPlayerByName(name);
   }

   private static void log(String msg) {
      LOG.add(msg);
      BlockClover.LOGGER.info("[AstaWave2Pvp] {}", msg);
   }

   private static void writeText(Path p, String text) {
      try {
         if (p.getParent() != null) {
            Files.createDirectories(p.getParent());
         }

         Files.writeString(p, text);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   static {
      List<String> only = List.of(System.getenv().getOrDefault("CLOVER_QA_TRIALS", "").split(","));

      for (AstaWave2PvpServerAudit.Trial t : TRIALS) {
         if (only.size() == 1 && only.getFirst().isBlank() || only.contains(t.id())) {
            for (int r = 0; r < t.reps(); r++) {
               RUNS.add(new AstaWave2PvpServerAudit.Run(t, r));
            }
         }
      }

      runIdx = -1;
      tellReach = Double.NaN;
      castStart = -1L;
      minDistToB = 999.0;
      minAZ = 999.0;
      TRACE = new StringBuilder();
      HURT = new StringBuilder();
      wardHint = "";
      TALLY = new LinkedHashMap<>();
      TRACES = new LinkedHashMap<>();
      ROWS = new ArrayList<>();
      FAILURES = new ArrayList<>();
      LOG = new ArrayList<>();
   }

   private record Run(AstaWave2PvpServerAudit.Trial trial, int rep) {
   }

   private record Trial(
      String id, String arena, String bookB, double bx, double by, double bz, float yawB, double jitter, int maxTicks, int reps, double need, String success
   ) {
   }
}
