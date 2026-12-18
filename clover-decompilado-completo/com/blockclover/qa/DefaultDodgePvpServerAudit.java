package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverDefaultDodge;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.ServerSkillTwoPlayerDirector;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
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
import java.util.Map.Entry;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jspecify.annotations.Nullable;

public final class DefaultDodgePvpServerAudit {
   public static final String USER_A = "DodgeQaA";
   public static final String USER_B = "DodgeQaB";
   private static final int PAD_Y = 150;
   private static final double FLOOR_Y = 151.0;
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
   private static final List<String> PHASES = List.of(
      "bookless_hint",
      "cooldown_refuse_70t",
      "book_swap_refuse_70t",
      "pvp_control_stand",
      "pvp_default_evade",
      "pvp_late_zero_iframes",
      "terrain_stairs",
      "terrain_door",
      "terrain_ledge",
      "terrain_shallow_water",
      "terrain_deep_water",
      "hud_asta_fp_observer",
      "hud_lefthand_respawn",
      "eight_way"
   );
   private static final String PVP_SPELL = "heath_ice_block";
   private static final String[] DIR8_BOOKS = new String[]{"", "mars", "heath", "luck"};
   private static final int[][] DIR8 = new int[][]{{0, 1}, {1, 1}, {1, 0}, {1, -1}, {0, -1}, {-1, -1}, {-1, 0}, {-1, 1}};
   private static final String[] DIR8_NAMES = new String[]{"W", "WD", "D", "SD", "S", "SA", "A", "WA"};
   private static final Vec3 DIR8_OPEN = new Vec3(0.5, 151.0, -14.5);
   private static final Vec3 DIR8_PEN = new Vec3(18.5, 151.0, -14.5);
   private static final double DIR8_HEADING_TOL = 4.0;
   private static final double DIR8_PEN_FLUSH = 1.2;
   private static MinecraftServer server;
   private static int phaseIdx = -1;
   private static long phaseStartTick;
   private static Vec3 startPosB = Vec3.ZERO;
   private static double startManaB;
   private static long yunoDodgeTick = -1L;
   private static boolean swappedToMarsEarly;
   private static boolean swappedToHeathEarly;
   private static boolean swappedToMarsLate;
   private static boolean heathJudged;
   private static int tapsAtSwap;
   private static long swapTapTick = -1L;
   private static long marsBaseline = Long.MIN_VALUE;
   private static long marsAcceptTick = -1L;
   private static Vec3 swapCheckPos = Vec3.ZERO;
   private static boolean swapRefusedMars = true;
   private static boolean swapRefusedHeath = true;
   private static boolean marsAcceptedAfter70;
   private static double marsManaAfter;
   private static double swapManaBefore;
   private static long castAcceptedTick = -1L;
   private static boolean trialHit;
   private static double trialDamage;
   private static double maxFallSeen;
   private static boolean diedAndRespawned;
   private static boolean finished;
   private static String phaseLine = "";
   private static long tapTick = -1L;
   private static long acceptTick = -1L;
   private static long baselineReady = Long.MIN_VALUE;
   private static final int SETTLE = 10;
   private static final int TAP_GRACE = 20;
   private static final int PHASE_TIMEOUT = 200;
   private static long startedNs;
   private static int dir8Trial = -1;
   private static long dir8Start;
   private static long dir8Tap;
   private static long dir8Accept;
   private static long dir8Baseline;
   private static int dir8TapsAt;
   private static float dir8ServerYaw;
   private static Vec3 dir8From = Vec3.ZERO;
   private static final Map<String, List<String>> DIR8_ROWS = new LinkedHashMap<>();
   private static final Map<String, Boolean> DIR8_PASS = new LinkedHashMap<>();
   private static double dir8MaxYawGap;
   private static boolean dir8GapTrialsPassed = true;
   private static long phasesStartedNs;
   private static final Map<String, Object> CHECKS = new LinkedHashMap<>();
   private static final List<String> FAILURES = new ArrayList<>();
   private static final List<String> LOG = new ArrayList<>();

   private DefaultDodgePvpServerAudit() {
   }

   public static void register() {
      startedNs = System.nanoTime();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         server = e.getServer();
         buildArena(server.overworld());
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set noon");
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "weather clear");
         writeText(DIR.resolve("ready"), "ok");
         log("DefaultDodgePvpServerAudit ready (phases=" + PHASES.size() + ")");
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            String var3 = p.getPlainTextName();
            if ("DodgeQaA".equals(var3) || "DodgeQaB".equals(var3)) {
               if (!CloverStats.rollDone(p)) {
                  CloverStats.set(p, PlayerStats.UNROLLED.withRoll("human", "commoner"));
               }

               p.setData(CloverAttachments.HAGE_PLACED, true);
               p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
               CloverStats.setLevel(p, 1);
               p.setGameMode(GameType.SURVIVAL);
               p.setHealth(p.getMaxHealth());
               p.getFoodData().setFoodLevel(20);
               p.getInventory().clearContent();
               if ("DodgeQaA".equals(var3)) {
                  equipBook(p, "heath", true);
                  p.setData(CloverAttachments.DODGE_HINT_SEEN, true);
               } else {
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
                  p.setData(CloverAttachments.DODGE_HINT_SEEN, false);
                  p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(Set.of("heath", "mars", "yuno", "asta"), Set.of(), List.of(), List.of()));
                  CloverPages.refresh(p);
                  CloverMana.fill(p);
               }

               p.teleportTo(server.overworld(), "DodgeQaA".equals(var3) ? -3.5 : 0.5, 151.0, 0.5, Set.of(), 0.0F, 0.0F, true);
               log("Joined " + var3);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Post.class, e -> {
         if (phaseIdx >= 0 && !finished) {
            if (e.getEntity() instanceof ServerPlayer p && "DodgeQaB".equals(p.getPlainTextName())) {
               trialDamage = trialDamage + e.getInflictedDamage();
               if (e.getInflictedDamage() > 0.0F) {
                  trialHit = true;
               }
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> tick());
   }

   private static void equipBook(ServerPlayer p, @Nullable String bookId, boolean holdItem) {
      if (bookId != null && !bookId.isEmpty()) {
         p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
         CloverPages.qaOpenAll(p);
         CloverGrimoires.Book def = CloverGrimoires.book(bookId);
         if (def != null) {
            CloverPlayerGrimoire.acquire(p, def);
            CloverPlayerGrimoire.bind(p, def);
         }

         p.getInventory().setSelectedSlot(0);
         if (holdItem) {
            p.getInventory().setItem(0, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id(bookId + "_grimoire"))));
         } else {
            p.getInventory().setItem(0, ItemStack.EMPTY);
         }

         CloverPages.refresh(p);
         UnlockMarks marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
         if (!marks.pending().isEmpty()) {
            p.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(marks.books(), marks.known(), marks.fresh(), List.of()));
            CloverPages.refresh(p);
         }

         CloverMana.fill(p);
         p.setData(CloverSkills.SKILL_SAVE, CloverSkills.saveOf(p).withBook(bookId, List.of()));
      } else {
         p.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
         p.getInventory().setItem(0, ItemStack.EMPTY);
         CloverPages.refresh(p);
      }
   }

   private static void buildArena(ServerLevel level) {
      MutableBlockPos pos = new MutableBlockPos();

      for (int x = -22; x <= 22; x++) {
         for (int z = -22; z <= 22; z++) {
            level.setBlock(pos.set(x, 150, z), (x + z & 1) == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState(), 2);

            for (int y = 151; y <= 162; y++) {
               level.setBlock(pos.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
         }
      }

      for (int x = -6; x <= 6; x++) {
         level.setBlock(pos.set(x, 151, 6), (Math.abs(x) == 6 ? Blocks.STRIPPED_OAK_LOG : Blocks.OAK_FENCE).defaultBlockState(), 2);
      }

      for (int x = 8; x <= 10; x++) {
         level.setBlock(pos.set(x, 151, 2), (BlockState)Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH), 2);
         level.setBlock(pos.set(x, 151, 3), Blocks.OAK_PLANKS.defaultBlockState(), 2);
         level.setBlock(pos.set(x, 152, 3), (BlockState)Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH), 2);
         level.setBlock(pos.set(x, 151, 4), Blocks.OAK_PLANKS.defaultBlockState(), 2);
         level.setBlock(pos.set(x, 152, 4), Blocks.OAK_PLANKS.defaultBlockState(), 2);
         level.setBlock(pos.set(x, 153, 4), (BlockState)Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH), 2);

         for (int z = 5; z <= 7; z++) {
            for (int y = 151; y <= 153; y++) {
               level.setBlock(pos.set(x, y, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
            }
         }
      }

      for (int dx = -1; dx <= 1; dx++) {
         for (int y = 151; y <= 153; y++) {
            if (dx != 0 || y > 152) {
               level.setBlock(pos.set(14 + dx, y, 3), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
         }
      }

      level.setBlock(
         pos.set(14, 151, 3),
         (BlockState)((BlockState)((BlockState)Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH))
               .setValue(DoorBlock.OPEN, false))
            .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER),
         2
      );
      level.setBlock(
         pos.set(14, 152, 3),
         (BlockState)((BlockState)((BlockState)Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH))
               .setValue(DoorBlock.OPEN, false))
            .setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER),
         2
      );

      for (int x = -14; x <= -10; x++) {
         for (int z = 2; z <= 5; z++) {
            for (int yx = 151; yx <= 154; yx++) {
               level.setBlock(pos.set(x, yx, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
         }
      }

      for (int x = -13; x <= -1; x++) {
         for (int z = 11; z <= 15; z++) {
            boolean rim = x == -13 || x == -1 || z == 11 || z == 15;
            level.setBlock(pos.set(x, 151, z), rim ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
         }
      }

      for (int z = 12; z <= 14; z++) {
         level.setBlock(pos.set(-12, 151, z), Blocks.WATER.defaultBlockState(), 3);
      }

      for (int x = 5; x <= 13; x++) {
         for (int z = 11; z <= 17; z++) {
            boolean wall = x == 5 || x == 13 || z == 11 || z == 17;
            if (wall) {
               level.setBlock(pos.set(x, 148, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
               level.setBlock(pos.set(x, 149, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
               level.setBlock(pos.set(x, 150, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            } else {
               level.setBlock(pos.set(x, 148, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
               level.setBlock(pos.set(x, 149, z), Blocks.WATER.defaultBlockState(), 2);
               level.setBlock(pos.set(x, 150, z), Blocks.WATER.defaultBlockState(), 2);
            }
         }
      }

      buildPen(level, pos);
   }

   private static void buildPen(ServerLevel level, MutableBlockPos pos) {
      for (int x = 16; x <= 20; x++) {
         for (int z = -17; z <= -13; z++) {
            boolean wall = x == 16 || x == 20 || z == -17 || z == -13;

            for (int y = 151; y <= 153; y++) {
               level.setBlock(pos.set(x, y, z), wall ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
            }
         }
      }
   }

   @Nullable
   private static ServerPlayer player(String name) {
      return server == null ? null : server.getPlayerList().getPlayerByName(name);
   }

   private static void tick() {
      if (!finished && server != null) {
         long nowNs = System.nanoTime();
         if (nowNs - startedNs <= 600000000000L && (phasesStartedNs <= 0L || nowNs - phasesStartedNs <= 360000000000L)) {
            ServerPlayer a = player("DodgeQaA");
            ServerPlayer b = player("DodgeQaB");
            if (a != null && b != null) {
               ServerLevel level = server.overworld();
               long now = level.getGameTime();
               if (phaseIdx < 0) {
                  if (Files.exists(DIR.resolve("readyA")) && Files.exists(DIR.resolve("readyB"))) {
                     phasesStartedNs = nowNs;
                     startPhase(0, a, b, level, now);
                  }
               } else if (phaseIdx >= PHASES.size()) {
                  finish("complete");
               } else {
                  String phase = PHASES.get(phaseIdx);
                  long age = now - phaseStartTick;
                  if (tapTick < 0L && readQuiet(DIR.resolve("dodge_tap.txt")).startsWith(phaseLine + "|")) {
                     tapTick = now;
                     log("B tapped Dodge at tick " + now);
                  }

                  if (acceptTick < 0L && CloverDefaultDodge.sharedReadyAt(b) != baselineReady) {
                     acceptTick = now;
                     log("B dodge accepted at tick " + now + " readyAt=" + CloverDefaultDodge.sharedReadyAt(b));
                  }

                  switch (phase) {
                     case "bookless_hint":
                        if (moveDone(age, 10)) {
                           double dz = b.getZ() - startPosB.z;
                           double manaDrop = startManaB - CloverMana.current(b);
                           boolean hintSeen = (Boolean)b.getData(CloverAttachments.DODGE_HINT_SEEN);
                           recordCheck("bookless_neutral_backwards_travel", dz <= -1.8 && dz >= -2.55, "dz=" + r2(dz) + " end=" + vec(b.position()));
                           recordCheck("bookless_zero_mana_cost", Math.abs(manaDrop) < 0.05, "manaDrop=" + r2(manaDrop));
                           recordCheck("bookless_hint_persisted_on_server", hintSeen, "seen=" + hintSeen);
                           advance(a, b, level, now);
                        }
                        break;
                     case "cooldown_refuse_70t":
                        if (refuseDone(age)) {
                           double moved = b.position().subtract(startPosB).horizontalDistance();
                           boolean stillCooling = !CloverDefaultDodge.sharedReady(b);
                           recordCheck("second_dodge_within_70t_refused", moved < 0.12 && stillCooling, "moved=" + r2(moved) + " stillCooling=" + stillCooling);
                           advance(a, b, level, now);
                        }
                        break;
                     case "book_swap_refuse_70t":
                        int taps = tapCount();
                        if (yunoDodgeTick < 0L && !CloverDefaultDodge.sharedReady(b)) {
                           yunoDodgeTick = now;
                           swapCheckPos = b.position();
                           log("Yuno dodge accepted at tick " + now + " sharedReadyAt=" + CloverDefaultDodge.sharedReadyAt(b));
                        }

                        if (yunoDodgeTick >= 0L) {
                           long since = now - yunoDodgeTick;
                           if (!swappedToMarsEarly && since >= 12L) {
                              swappedToMarsEarly = true;
                              swap(b, level, "mars", "swap_try_mars", now, taps);
                           }

                           if (swappedToMarsEarly && !swappedToHeathEarly && swapTapTick < 0L && taps > tapsAtSwap) {
                              swapTapTick = now;
                           }

                           if (swappedToMarsEarly && !swappedToHeathEarly && swapTapTick >= 0L && now >= swapTapTick + 8L) {
                              swapRefusedMars = refusedSinceSwap(b) && swapTapTick - yunoDodgeTick < 70L;
                              log("Mars swap tap at since=" + (swapTapTick - yunoDodgeTick) + " refused=" + swapRefusedMars);
                              swappedToHeathEarly = true;
                              swap(b, level, "heath", "swap_try_heath", now, taps);
                           }

                           if (swappedToHeathEarly && !heathJudged && swapTapTick < 0L && taps > tapsAtSwap) {
                              swapTapTick = now;
                           }

                           if (swappedToHeathEarly && !heathJudged && swapTapTick >= 0L && now >= swapTapTick + 8L) {
                              heathJudged = true;
                              swapRefusedHeath = refusedSinceSwap(b) && swapTapTick - yunoDodgeTick < 70L;
                              log("Heath swap tap at since=" + (swapTapTick - yunoDodgeTick) + " refused=" + swapRefusedHeath);
                           }

                           if (heathJudged && !swappedToMarsLate && since >= 73L) {
                              swappedToMarsLate = true;
                              swap(b, level, "mars", "swap_mars_ready", now, taps);
                              marsBaseline = CloverDefaultDodge.sharedReadyAt(b);
                           }

                           if (swappedToMarsLate && marsAcceptTick < 0L && CloverDefaultDodge.sharedReadyAt(b) != marsBaseline) {
                              marsAcceptTick = now;
                           }

                           boolean stuck = age >= 200L;
                           if (swappedToMarsLate && marsAcceptTick >= 0L && now >= marsAcceptTick + 10L || stuck) {
                              double moved = b.position().subtract(swapCheckPos).horizontalDistance();
                              marsManaAfter = CloverMana.current(b);
                              marsAcceptedAfter70 = marsAcceptTick >= 0L && moved >= 1.65 && marsManaAfter < CloverMana.max(b) - 4.0;
                              recordCheck("book_swap_mars_refused_within_70t", swappedToHeathEarly && swapRefusedMars, "refused=" + swapRefusedMars);
                              recordCheck("book_swap_heath_refused_within_70t", heathJudged && swapRefusedHeath, "refused=" + swapRefusedHeath);
                              recordCheck(
                                 "mars_accepted_after_70t_floor",
                                 marsAcceptedAfter70,
                                 "moved=" + r2(moved) + " manaAfter=" + r2(marsManaAfter) + " accepted=" + (marsAcceptTick >= 0L)
                              );
                              advance(a, b, level, now);
                           }
                        } else if (tapTick >= 0L && now >= tapTick + 20L || age >= 200L) {
                           recordCheck("book_swap_yuno_started", false, "Yuno dodge never accepted");
                           advance(a, b, level, now);
                        }
                        break;
                     case "pvp_control_stand":
                     case "pvp_default_evade":
                     case "pvp_late_zero_iframes":
                        int impact = CloverHeathKit.page("heath_ice_block").beat("impact");
                        if (castAcceptedTick < 0L) {
                           long start = CloverHeathCombat.qaCastStart(a, "heath_ice_block");
                           if (start >= phaseStartTick) {
                              castAcceptedTick = start;
                              log("Ice Block cast start tick " + start);
                           }
                        }

                        if (castAcceptedTick >= 0L && Math.abs(now - castAcceptedTick - impact) <= 2L) {
                           log(phase + " castAge " + (now - castAcceptedTick) + " posB=" + vec(b.position()) + " hit=" + trialHit);
                        }

                        if (castAcceptedTick >= 0L && now >= castAcceptedTick + impact + 10L || age >= 200L) {
                           double moved = b.position().subtract(startPosB).horizontalDistance();
                           if ("pvp_control_stand".equals(phase)) {
                              recordCheck(
                                 "pvp_control_stand_takes_damage",
                                 castAcceptedTick >= 0L && trialHit && trialDamage >= 8.0,
                                 "cast=" + (castAcceptedTick >= 0L) + " hit=" + trialHit + " dmg=" + r2(trialDamage)
                              );
                           } else if ("pvp_default_evade".equals(phase)) {
                              recordCheck(
                                 "pvp_default_dodge_evades_telegraph_zero_damage",
                                 castAcceptedTick >= 0L && !trialHit && trialDamage == 0.0 && moved >= 1.8,
                                 "cast=" + (castAcceptedTick >= 0L) + " hit=" + trialHit + " dmg=" + r2(trialDamage) + " moved=" + r2(moved)
                              );
                           } else {
                              recordCheck(
                                 "pvp_late_dodge_takes_damage_zero_iframes",
                                 castAcceptedTick >= 0L && trialHit && trialDamage >= 8.0,
                                 "cast=" + (castAcceptedTick >= 0L) + " hit=" + trialHit + " dmg=" + r2(trialDamage) + " moved=" + r2(moved)
                              );
                           }

                           advance(a, b, level, now);
                        }
                        break;
                     case "terrain_stairs":
                        if (moveDone(age, 10)) {
                           double dz = b.getZ() - startPosB.z;
                           double dy = b.getY() - startPosB.y;
                           recordCheck("terrain_stairs_climb", dy >= 0.45 && dz >= 1.35, "dz=" + r2(dz) + " dy=" + r2(dy) + " end=" + vec(b.position()));
                           advance(a, b, level, now);
                        }
                        break;
                     case "terrain_door":
                        if (moveDone(age, 10)) {
                           double dz = b.getZ() - startPosB.z;
                           recordCheck("terrain_closed_door_flush_stop", dz >= -0.05 && dz <= 0.8 && b.getZ() < 3.0, "dz=" + r2(dz) + " endZ=" + r2(b.getZ()));
                           advance(a, b, level, now);
                        }
                        break;
                     case "terrain_ledge":
                        if (b.fallDistance > maxFallSeen) {
                           maxFallSeen = b.fallDistance;
                        }

                        if (acceptTick >= 0L && now <= acceptTick + 24L) {
                           log(
                              "ledge t+"
                                 + (now - acceptTick)
                                 + " pos="
                                 + vec(b.position())
                                 + " fall="
                                 + r2(b.fallDistance)
                                 + " ground="
                                 + b.onGround()
                                 + " vy="
                                 + r2(b.getDeltaMovement().y)
                           );
                        }

                        if (moveDone(age, 24)) {
                           double dy = b.getY() - startPosB.y;
                           double horiz = b.position().subtract(startPosB).horizontalDistance();
                           boolean fellProperly = dy <= -3.5 && horiz <= 1.9 && maxFallSeen >= 3.5 && trialDamage > 0.0;
                           recordCheck(
                              "terrain_cliff_ledge_gravity_and_taper",
                              fellProperly,
                              "dy=" + r2(dy) + " horiz=" + r2(horiz) + " maxFall=" + r2(maxFallSeen) + " dmg=" + r2(trialDamage)
                           );
                           advance(a, b, level, now);
                        }
                        break;
                     case "terrain_shallow_water":
                        if (moveDone(age, 10)) {
                           double moved = b.position().subtract(startPosB).horizontalDistance();
                           recordCheck("terrain_shallow_water_65pct_wade", moved >= 0.9 && moved <= 1.8, "moved=" + r2(moved) + " end=" + vec(b.position()));
                           advance(a, b, level, now);
                        }
                        break;
                     case "terrain_deep_water":
                        if (refuseDone(age)) {
                           double moved = b.position().subtract(startPosB).horizontalDistance();
                           recordCheck("terrain_deep_water_refused", moved < 0.25, "moved=" + r2(moved) + " end=" + vec(b.position()));
                           advance(a, b, level, now);
                        }
                        break;
                     case "hud_asta_fp_observer":
                        if (moveDone(age, 10)) {
                           double moved = b.position().subtract(startPosB).horizontalDistance();
                           recordCheck("asta_default_dodge_works_with_strain", moved >= 1.8, "moved=" + r2(moved));
                           advance(a, b, level, now);
                        }
                        break;
                     case "eight_way":
                        tickEightWay(a, b, level, now);
                        break;
                     case "hud_lefthand_respawn":
                        if (!diedAndRespawned && age >= 4L) {
                           diedAndRespawned = true;
                           b.kill(level);
                        }

                        if (diedAndRespawned && b.isAlive() && age >= 28L) {
                           boolean hintStillSeen = (Boolean)b.getData(CloverAttachments.DODGE_HINT_SEEN);
                           recordCheck("dodge_hint_persists_after_death_respawn", hintStillSeen, "seen=" + hintStillSeen);
                           advance(a, b, level, now);
                        } else if (age >= 70L) {
                           recordCheck(
                              "dodge_hint_persists_after_death_respawn", (Boolean)b.getData(CloverAttachments.DODGE_HINT_SEEN), "timeout alive=" + b.isAlive()
                           );
                           advance(a, b, level, now);
                        }
                  }
               }
            }
         } else {
            finish("timeout");
         }
      }
   }

   private static void tickEightWay(ServerPlayer a, ServerPlayer b, ServerLevel level, long now) {
      if (dir8Trial < 0) {
         startDir8(0, b, level, now);
      } else {
         int taps = tapCount();
         if (dir8Tap < 0L && taps > dir8TapsAt) {
            dir8Tap = now;
         }

         if (dir8Accept < 0L && CloverDefaultDodge.sharedReadyAt(b) != dir8Baseline) {
            dir8Accept = now;
            dir8ServerYaw = b.getYRot();
         }

         boolean done = dir8Accept >= 0L && now >= dir8Accept + 12L || dir8Accept < 0L && dir8Tap >= 0L && now >= dir8Tap + 20L || now - dir8Start >= 100L;
         if (done) {
            judgeDir8(b, level);
            if (dir8Trial + 1 < DIR8_BOOKS.length * 16) {
               startDir8(dir8Trial + 1, b, level, now);
            } else {
               for (Entry<String, List<String>> row : DIR8_ROWS.entrySet()) {
                  recordCheck("eight_way_" + row.getKey(), DIR8_PASS.get(row.getKey()), String.join(" ", row.getValue()));
               }

               recordCheck(
                  "eight_way_travels_client_yaw_not_server_aim",
                  dir8MaxYawGap >= 5.0 && dir8GapTrialsPassed,
                  "maxServerVsCameraYawGap=" + r2(dir8MaxYawGap) + " gapTrialsPassed=" + dir8GapTrialsPassed
               );
               advance(a, b, level, now);
            }
         }
      }
   }

   private static void startDir8(int trial, ServerPlayer b, ServerLevel level, long now) {
      dir8Trial = trial;
      String book = DIR8_BOOKS[trial / 16];
      if (trial % 16 == 0) {
         equipBook(b, book.isEmpty() ? null : book, !book.isEmpty());
      }

      CloverDefaultDodge.clearCooldown(b);
      CloverMarsCombat.clearCooldowns(b);
      CloverHeathCombat.clearCooldowns(b);
      CloverLuckCombat.clearCooldowns(b);
      CloverMana.fill(b);
      b.setHealth(b.getMaxHealth());
      b.setDeltaMovement(Vec3.ZERO);
      b.resetFallDistance();
      Vec3 spot = trial / 8 % 2 == 0 ? DIR8_OPEN : DIR8_PEN;
      b.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), 0.0F, 8.0F, true);
      dir8From = b.position();
      dir8Start = now;
      dir8Accept = -1L;
      dir8Tap = -1L;
      dir8TapsAt = tapCount();
      dir8Baseline = CloverDefaultDodge.sharedReadyAt(b);
      int[] d = DIR8[trial % 8];
      writeText(DIR.resolve("subphase.txt"), "dir8:" + trial + ":" + d[0] + ":" + d[1] + ":" + now);
   }

   private static void judgeDir8(ServerPlayer b, ServerLevel level) {
      int trial = dir8Trial;
      String book = DIR8_BOOKS[trial / 16];
      boolean pen = trial / 8 % 2 == 1;
      String key = (book.isEmpty() ? "default" : book) + (pen ? "_wall" : "_open");
      int[] d = DIR8[trial % 8];
      float cameraYaw = Float.NaN;
      String raw = readQuiet(DIR.resolve("dir8_cam.txt"));
      int bar = raw.indexOf(124);
      if (bar > 0 && raw.substring(0, bar).equals(Integer.toString(trial))) {
         try {
            cameraYaw = Float.parseFloat(raw.substring(bar + 1));
         } catch (NumberFormatException var28) {
         }
      }

      Vec3 delta = b.position().subtract(dir8From);
      double moved = delta.horizontalDistance();
      double heading = Math.toDegrees(Math.atan2(-delta.x, delta.z));
      double expected = cameraYaw + Math.toDegrees(Math.atan2(d[0], d[1]));
      double err = Math.abs(Mth.wrapDegrees(heading - expected));
      double gap = Math.abs(Mth.wrapDegrees(dir8ServerYaw - cameraYaw));
      boolean clear = level.noCollision(b, b.getBoundingBox().deflate(1.0E-4));
      boolean ok = dir8Accept >= 0L && Float.isFinite(cameraYaw) && moved >= 1.0 && err <= 4.0 && clear;
      if (pen) {
         for (double axis : new double[]{delta.x, delta.z}) {
            if (Math.abs(axis) > 0.3 && Math.abs(Math.abs(axis) - 1.2) > 0.02) {
               ok = false;
            }
         }
      }

      if (dir8Accept >= 0L && gap >= 5.0 && !ok) {
         dir8GapTrialsPassed = false;
      }

      if (dir8Accept >= 0L && Float.isFinite(cameraYaw)) {
         dir8MaxYawGap = Math.max(dir8MaxYawGap, gap);
      }

      DIR8_ROWS.computeIfAbsent(key, k -> new ArrayList<>())
         .add(
            DIR8_NAMES[trial % 8]
               + ":"
               + (ok ? "ok" : "FAIL")
               + "(err="
               + r2(err)
               + " moved="
               + r2(moved)
               + " d="
               + r2(delta.x)
               + ","
               + r2(delta.z)
               + " cam="
               + r2(cameraYaw)
               + " srv="
               + r2(dir8ServerYaw)
               + (dir8Accept < 0L ? " refused" : "")
               + ")"
         );
      DIR8_PASS.merge(key, ok, Boolean::logicalAnd);
      log(
         "dir8 "
            + key
            + " "
            + DIR8_NAMES[trial % 8]
            + " ok="
            + ok
            + " heading="
            + r2(heading)
            + " expected="
            + r2(expected)
            + " moved="
            + r2(moved)
            + " gap="
            + r2(gap)
            + " clear="
            + clear
      );
   }

   private static void swap(ServerPlayer b, ServerLevel level, String book, String sub, long now, int taps) {
      equipBook(b, book, true);
      b.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      swapCheckPos = b.position();
      swapManaBefore = CloverMana.current(b);
      tapsAtSwap = taps;
      swapTapTick = -1L;
      writeText(DIR.resolve("subphase.txt"), sub + ":" + now);
   }

   private static boolean refusedSinceSwap(ServerPlayer b) {
      return b.position().subtract(swapCheckPos).horizontalDistance() < 0.25 && CloverMana.current(b) >= swapManaBefore - 1.0;
   }

   private static int tapCount() {
      String raw = readQuiet(DIR.resolve("dodge_tap.txt"));
      if (!raw.startsWith(phaseLine + "|")) {
         return 0;
      } else {
         try {
            return Integer.parseInt(raw.substring(phaseLine.length() + 1));
         } catch (NumberFormatException var2) {
            return 0;
         }
      }
   }

   private static boolean moveDone(long age, int settle) {
      long now = server.overworld().getGameTime();
      return acceptTick >= 0L && now >= acceptTick + settle || acceptTick < 0L && tapTick >= 0L && now >= tapTick + 20L || age >= 200L;
   }

   private static boolean refuseDone(long age) {
      long now = server.overworld().getGameTime();
      return tapTick >= 0L && now >= tapTick + 20L || age >= 200L;
   }

   private static void advance(ServerPlayer a, ServerPlayer b, ServerLevel level, long now) {
      int next = phaseIdx + 1;
      if (next >= PHASES.size()) {
         finish("complete");
      } else {
         startPhase(next, a, b, level, now);
      }
   }

   private static void startPhase(int idx, ServerPlayer a, ServerPlayer b, ServerLevel level, long now) {
      phaseIdx = idx;
      phaseStartTick = now;
      castAcceptedTick = -1L;
      trialHit = false;
      trialDamage = 0.0;
      maxFallSeen = 0.0;
      yunoDodgeTick = -1L;
      heathJudged = false;
      swappedToMarsLate = false;
      swappedToHeathEarly = false;
      swappedToMarsEarly = false;
      marsAcceptTick = -1L;
      swapTapTick = -1L;
      swapRefusedHeath = true;
      swapRefusedMars = true;
      marsAcceptedAfter70 = false;
      diedAndRespawned = false;
      String phase = PHASES.get(idx);
      boolean keepCooldown = "cooldown_refuse_70t".equals(phase);
      if (!keepCooldown) {
         CloverHeathCombat.qaReset(a, b);
         ServerSkillTwoPlayerDirector.clearCooldowns(a);
         ServerSkillTwoPlayerDirector.clearCooldowns(b);
         CloverCastService.clearReady(a);
         CloverCastService.clearReady(b);
         CloverDefaultDodge.clearCooldown(a);
         CloverDefaultDodge.clearCooldown(b);
      }

      a.setGameMode("hud_asta_fp_observer".equals(phase) ? GameType.SPECTATOR : GameType.SURVIVAL);
      b.setGameMode(GameType.SURVIVAL);
      a.setHealth(a.getMaxHealth());
      b.setHealth(b.getMaxHealth());
      CloverMana.fill(a);
      CloverMana.fill(b);
      a.setDeltaMovement(Vec3.ZERO);
      b.setDeltaMovement(Vec3.ZERO);
      b.resetFallDistance();
      switch (phase) {
         case "bookless_hint":
            equipBook(b, null, false);
            b.setData(CloverAttachments.DODGE_HINT_SEEN, false);
            b.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            a.teleportTo(level, -3.5, 151.0, -0.5, Set.of(), -80.0F, 8.0F, true);
            b.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 0.0F, 8.0F, true);
            break;
         case "cooldown_refuse_70t":
            b.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 0.0F, 8.0F, true);
            break;
         case "book_swap_refuse_70t":
            equipBook(b, "yuno", true);
            a.teleportTo(level, -3.5, 151.0, -0.5, Set.of(), -80.0F, 8.0F, true);
            b.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 0.0F, 8.0F, true);
            break;
         case "pvp_control_stand":
         case "pvp_default_evade":
         case "pvp_late_zero_iframes":
            equipBook(a, "heath", true);
            equipBook(b, "yuno", true);
            a.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 180.0F, 0.0F, true);
            b.teleportTo(level, 0.5, 151.0, -8.5, Set.of(), 0.0F, 5.0F, true);
            break;
         case "terrain_stairs":
            equipBook(b, null, false);
            b.teleportTo(level, 9.5, 151.0, 1.4, Set.of(), 0.0F, 8.0F, true);
            a.teleportTo(level, 6.0, 152.0, 2.5, Set.of(), -90.0F, 8.0F, true);
            break;
         case "terrain_door":
            equipBook(b, null, false);
            b.teleportTo(level, 14.5, 151.0, 2.15, Set.of(), 0.0F, 8.0F, true);
            a.teleportTo(level, 11.5, 151.0, 2.5, Set.of(), -90.0F, 8.0F, true);
            break;
         case "terrain_ledge":
            equipBook(b, null, false);
            b.teleportTo(level, -12.0, 155.0, 2.45, Set.of(), 0.0F, 8.0F, true);
            a.teleportTo(level, -8.5, 153.0, 1.5, Set.of(), 90.0F, 8.0F, true);
            break;
         case "terrain_shallow_water":
            equipBook(b, null, false);
            b.teleportTo(level, -6.5, 151.0, 13.5, Set.of(), -90.0F, 8.0F, true);
            a.teleportTo(level, -6.5, 152.0, 10.5, Set.of(), 0.0F, 15.0F, true);
            break;
         case "terrain_deep_water":
            equipBook(b, null, false);
            b.teleportTo(level, 9.5, 149.0, 14.5, Set.of(), 0.0F, 8.0F, true);
            a.teleportTo(level, 9.5, 152.0, 10.5, Set.of(), 0.0F, 20.0F, true);
            break;
         case "hud_asta_fp_observer":
            equipBook(b, "asta", true);
            b.setData(CloverAttachments.ANTI_MAGIC_STRAIN, new CloverAntiMagicRules.Meter(0.62, now, now));
            b.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 0.0F, 8.0F, true);
            a.teleportTo(level, 0.5, 151.5, -2.5, Set.of(), 0.0F, 8.0F, true);
            break;
         case "eight_way":
            dir8Trial = -1;
            b.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            a.teleportTo(level, -6.5, 151.0, -20.5, Set.of(), -45.0F, 8.0F, true);
            break;
         case "hud_lefthand_respawn":
            equipBook(b, null, false);
            b.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
            b.teleportTo(level, 0.5, 151.0, 0.5, Set.of(), 0.0F, 8.0F, true);
            a.teleportTo(level, -3.5, 151.0, 0.5, Set.of(), -90.0F, 8.0F, true);
      }

      startPosB = b.position();
      startManaB = CloverMana.current(b);
      tapTick = -1L;
      acceptTick = -1L;
      baselineReady = CloverDefaultDodge.sharedReadyAt(b);
      phaseLine = idx + ":" + phase + ":" + now;
      writeText(DIR.resolve("phase.txt"), phaseLine);
      log("Started phase " + idx + " " + phase + " at tick " + now + " posB=" + vec(startPosB));
   }

   private static void recordCheck(String name, boolean passed, String detail) {
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("passed", passed);
      row.put("detail", detail);
      CHECKS.put(name, row);
      if (!passed) {
         FAILURES.add(name + ": " + detail);
      }

      log((passed ? "PASS " : "FAIL ") + name + " | " + detail);
   }

   private static void finish(String reason) {
      if (!finished) {
         finished = true;
         if (!"complete".equals(reason)) {
            FAILURES.add("Audit ended early: " + reason);
         }

         writeText(DIR.resolve("phase.txt"), "DONE:" + reason);
         Map<String, Object> summary = new LinkedHashMap<>();
         summary.put("status", FAILURES.isEmpty() ? "passed" : "failed");
         summary.put("reason", reason);
         summary.put("failures", FAILURES);
         summary.put("checks", CHECKS);
         summary.put("log", LOG);
         String json = JSON.toJson(summary);
         writeText(DIR.resolve("server-audit.json"), json);
         if (server != null) {
            Path audit = server.getWorldPath(LevelResource.ROOT).getParent().resolve("audit");
            writeText(audit.resolve("server-audit.json"), json);
         }

         writeText(DIR.resolve("done"), "ok");
         log("DefaultDodgePvpServerAudit finished: " + summary.get("status") + " failures=" + FAILURES);
         if (server != null) {
            server.halt(false);
         }
      }
   }

   private static double r2(double v) {
      return Math.round(v * 100.0) / 100.0;
   }

   private static String vec(Vec3 v) {
      return "(" + r2(v.x) + "," + r2(v.y) + "," + r2(v.z) + ")";
   }

   private static void log(String s) {
      LOG.add(s);
      BlockClover.LOGGER.info("[DefaultDodgePvpQA] {}", s);
   }

   private static String readQuiet(Path p) {
      try {
         return Files.exists(p) ? Files.readString(p).trim() : "";
      } catch (IOException var2) {
         return "";
      }
   }

   private static void writeText(Path p, String s) {
      try {
         Files.createDirectories(p.getParent());
         Files.writeString(p, s);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }
}
