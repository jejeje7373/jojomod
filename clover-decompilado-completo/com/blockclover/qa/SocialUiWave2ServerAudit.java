package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.party.Parties;
import com.blockclover.squad.Squads;
import com.blockclover.stats.CloverStats;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.jspecify.annotations.Nullable;

public final class SocialUiWave2ServerAudit {
   private static final String USER_A = "SocialQaA";
   private static final String USER_B = "SocialQaB";
   private static final Identifier SYNC_MOD = BlockClover.id("qa_social_level_sync");
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "coord"));
   private static final Path REPORT = Path.of(System.getProperty("blockclover.serverAuditOutput", "server-audit.json"));
   private static final int W2560 = 2560;
   private static final int H2560 = 1369;
   private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
   private static MinecraftServer server;
   private static SocialUiWave2ServerAudit.Phase phase = SocialUiWave2ServerAudit.Phase.WAIT_CLIENTS;
   private static long phaseStart;
   private static boolean finished;
   private static long deadlineNanos;
   private static final Map<String, String> checks = new LinkedHashMap<>();
   private static final Map<String, JsonObject> lastViews = new LinkedHashMap<>();
   private static long partyJoinedTick = -1L;
   private static int passed;
   private static int failed;

   private SocialUiWave2ServerAudit() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, event -> {
         server = event.getServer();
         CommandSourceStack src = server.createCommandSourceStack().withSuppressedOutput();

         for (String cmd : List.of("difficulty peaceful", "gamerule spawn_mobs false", "gamerule advance_time false", "time set noon", "weather clear")) {
            server.getCommands().performPrefixedCommand(src, cmd);
         }

         ServerLevel level = server.overworld();

         for (int x = 492; x <= 508; x++) {
            for (int z = 494; z <= 536; z++) {
               level.setBlockAndUpdate(new BlockPos(x, 79, z), Blocks.GRASS_BLOCK.defaultBlockState());

               for (int y = 80; y <= 84; y++) {
                  level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
               }
            }
         }

         deadlineNanos = System.nanoTime() + 900000000000L;
         enter(SocialUiWave2ServerAudit.Phase.WAIT_CLIENTS);
         write("ready", "ok");
      });
      NeoForge.EVENT_BUS.addListener(Post.class, event -> tick(event.getServer()));
   }

   private static void enter(SocialUiWave2ServerAudit.Phase next) {
      phase = next;
      phaseStart = server.getTickCount();
   }

   private static long elapsed() {
      return server.getTickCount() - phaseStart;
   }

   private static void record(String name, boolean ok, String detail) {
      if (ok) {
         passed++;
      } else {
         failed++;
      }

      checks.put(name, (ok ? "PASS: " : "FAIL: ") + detail);
   }

   private static void tick(MinecraftServer srv) {
      if (!finished) {
         if (System.nanoTime() > deadlineNanos) {
            record("timeout", false, "timed out in phase " + phase);
            finish(srv);
         } else {
            ServerPlayer a = srv.getPlayerList().getPlayerByName("SocialQaA");
            ServerPlayer b = srv.getPlayerList().getPlayerByName("SocialQaB");
            if (phase == SocialUiWave2ServerAudit.Phase.WAIT_CLIENTS || phase == SocialUiWave2ServerAudit.Phase.FINISH || a != null && b != null) {
               ServerLevel level = srv.overworld();
               switch (phase) {
                  case WAIT_CLIENTS:
                     if (a != null && b != null && a.tickCount > 25 && b.tickCount > 25) {
                        enter(SocialUiWave2ServerAudit.Phase.STAGE_WORLD);
                     }
                     break;
                  case STAGE_WORLD:
                     preparePlayer(level, a, "human", "royal", "golden_dawn", 500.5, 500.5, 0.0F);
                     preparePlayer(level, b, "human", "peasant", "black_bulls", 500.5, 506.5, 180.0F);
                     setHealthShare(b, 1.0F);
                     setHealthShare(a, 1.0F);
                     sendCmd("A", "look 0 2");
                     sendCmd("A", "clear_chat");
                     sendCmd("B", "look 180 0");
                     enter(SocialUiWave2ServerAudit.Phase.DAY_FULL_STRANGER);
                     break;
                  case DAY_FULL_STRANGER:
                     if (elapsed() >= 40L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p != null && p.get("cover").getAsDouble() == 0.0 && p.get("lift").getAsDouble() == 0.0;
                        record("day_full_health_hidden", ok, String.valueOf(p));
                        setHealthShare(b, 0.55F);
                        enter(SocialUiWave2ServerAudit.Phase.DAY_STRANGER_HIT);
                     }
                     break;
                  case DAY_STRANGER_HIT:
                     if (elapsed() == 8L) {
                        sendCmd("A", "capture plate_day_stranger_hit");
                     }

                     if (elapsed() >= 18L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p != null
                           && p.get("cover").getAsDouble() > 0.9
                           && p.get("lift").getAsDouble() > 0.9
                           && !p.get("party").getAsBoolean()
                           && !p.get("low").getAsBoolean()
                           && p.get("fill").getAsDouble() > 0.45
                           && p.get("fill").getAsDouble() < 0.65;
                        record("day_stranger_hit_bar_shown", ok, String.valueOf(p));
                        setHealthShare(b, 0.18F);
                        enter(SocialUiWave2ServerAudit.Phase.DAY_STRANGER_LOW);
                     }
                     break;
                  case DAY_STRANGER_LOW:
                     if (elapsed() == 8L) {
                        sendCmd("A", "capture plate_day_low_amber");
                     }

                     if (elapsed() >= 18L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p != null && p.get("cover").getAsDouble() > 0.9 && p.get("low").getAsBoolean();
                        record("day_low_amber_tone", ok, String.valueOf(p));
                        setHealthShare(b, 1.0F);
                        enter(SocialUiWave2ServerAudit.Phase.DAY_HEAL_HIDE);
                     }
                     break;
                  case DAY_HEAL_HIDE:
                     if (elapsed() >= 95L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p != null && p.get("cover").getAsDouble() == 0.0 && p.get("lift").getAsDouble() == 0.0;
                        record("full_health_hides_after_3s", ok, String.valueOf(p));
                        applyLevelSync(b, true, 1.0F);
                        enter(SocialUiWave2ServerAudit.Phase.DAY_LEVEL_SYNC_FULL);
                     }
                     break;
                  case DAY_LEVEL_SYNC_FULL:
                     if (elapsed() >= 15L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p != null && p.get("cover").getAsDouble() == 0.0 && p.get("lift").getAsDouble() == 0.0;
                        record("level_sync_full_no_phantom_bar", ok, String.valueOf(p));
                        setHealthShare(b, 0.75F);
                        enter(SocialUiWave2ServerAudit.Phase.DAY_LEVEL_SYNC_HURT);
                     }
                     break;
                  case DAY_LEVEL_SYNC_HURT:
                     if (elapsed() == 16L) {
                        applyLevelSync(b, false, 0.75F);
                     }

                     if (elapsed() >= 28L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p != null
                           && p.get("cover").getAsDouble() > 0.9
                           && Math.abs(p.get("trail").getAsDouble() - p.get("fill").getAsDouble()) < 0.02;
                        record("level_sync_hurt_no_fake_trail", ok, String.valueOf(p));
                        setHealthShare(b, 0.6F);
                        setWall(level, true);
                        enter(SocialUiWave2ServerAudit.Phase.DAY_WALL_BUILD);
                     }
                     break;
                  case DAY_WALL_BUILD:
                     if (elapsed() == 14L) {
                        sendCmd("A", "capture plate_day_wall_occluded");
                     }

                     if (elapsed() >= 22L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p != null && p.get("occluded").getAsBoolean() && p.get("cover").getAsDouble() == 0.0;
                        record("wall_cuts_bar_keeps_dim_name", ok, String.valueOf(p));
                        setWall(level, false);
                        enter(SocialUiWave2ServerAudit.Phase.DAY_WALL_CLEAR);
                     }
                     break;
                  case DAY_WALL_CLEAR:
                     if (elapsed() >= 16L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p != null && !p.get("occluded").getAsBoolean() && p.get("cover").getAsDouble() > 0.9;
                        record("wall_clear_restores_bar", ok, String.valueOf(p));
                        sendCmd("B", "sneak on");
                        enter(SocialUiWave2ServerAudit.Phase.DAY_SNEAK);
                     }
                     break;
                  case DAY_SNEAK:
                     if (elapsed() >= 18L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p == null || p.get("cover").getAsDouble() == 0.0;
                        record("sneaking_hides_bar", ok, String.valueOf(p));
                        sendCmd("B", "sneak off");
                        b.setGameMode(GameType.CREATIVE);
                        enter(SocialUiWave2ServerAudit.Phase.DAY_CREATIVE);
                     }
                     break;
                  case DAY_CREATIVE:
                     if (elapsed() >= 18L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p == null || p.get("cover").getAsDouble() == 0.0;
                        record("creative_hides_bar", ok, String.valueOf(p));
                        b.setGameMode(GameType.SURVIVAL);
                        setHealthShare(b, 0.6F);
                        b.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 100, 0, false, false));
                        enter(SocialUiWave2ServerAudit.Phase.DAY_INVISIBLE);
                     }
                     break;
                  case DAY_INVISIBLE:
                     if (elapsed() >= 18L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p == null || p.get("cover").getAsDouble() == 0.0;
                        record("invisible_hides_bar", ok, String.valueOf(p));
                        b.removeAllEffects();
                        b.teleportTo(level, 500.5, 80.0, 512.5, Set.of(), 180.0F, 0.0F, true);
                        enter(SocialUiWave2ServerAudit.Phase.DAY_DISTANCE_12);
                     }
                     break;
                  case DAY_DISTANCE_12:
                     if (elapsed() >= 18L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p != null && p.get("cover").getAsDouble() > 0.9;
                        record("distance_12b_shown", ok, String.valueOf(p));
                        b.teleportTo(level, 500.5, 80.0, 524.0, Set.of(), 180.0F, 0.0F, true);
                        enter(SocialUiWave2ServerAudit.Phase.DAY_DISTANCE_24);
                     }
                     break;
                  case DAY_DISTANCE_24:
                     if (elapsed() >= 18L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p != null && p.get("cover").getAsDouble() > 0.9;
                        record("distance_24b_shown", ok, String.valueOf(p));
                        b.teleportTo(level, 500.5, 80.0, 528.5, Set.of(), 180.0F, 0.0F, true);
                        enter(SocialUiWave2ServerAudit.Phase.DAY_DISTANCE_28);
                     }
                     break;
                  case DAY_DISTANCE_28:
                     if (elapsed() >= 22L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p == null || p.get("cover").getAsDouble() == 0.0;
                        record("distance_28b_hidden", ok, String.valueOf(p));
                        b.teleportTo(level, 500.5, 80.0, 506.5, Set.of(), 180.0F, 0.0F, true);
                        sendCmd("A", "party_invite " + b.getUUID());
                        enter(SocialUiWave2ServerAudit.Phase.FORM_PARTY);
                     }
                     break;
                  case FORM_PARTY:
                     if (elapsed() == 15L) {
                        sendCmd("B", "party_accept " + a.getUUID());
                     }

                     if (Parties.together(a, b)) {
                        if (partyJoinedTick < 0L) {
                           partyJoinedTick = server.getTickCount();
                        }

                        if (server.getTickCount() - partyJoinedTick >= 100L) {
                           setHealthShare(b, 0.92F);
                           enter(SocialUiWave2ServerAudit.Phase.DAY_PARTY_HIT);
                        }
                     } else if (elapsed() > 160L) {
                        record("party_formed", false, "Parties.together(A,B)=false");
                        enter(SocialUiWave2ServerAudit.Phase.NIGHT_PARTY_HIT);
                     }
                     break;
                  case DAY_PARTY_HIT:
                     if (elapsed() == 8L) {
                        setHealthShare(b, 0.62F);
                     }

                     if (elapsed() == 18L) {
                        sendCmd("A", "capture plate_day_party_hit");
                     }

                     if (elapsed() >= 28L) {
                        JsonObject viewA = readView("A");
                        JsonObject p = plateOf(viewA, b.getId());
                        int pf = viewA != null && viewA.has("partyFrames") ? viewA.get("partyFrames").getAsInt() : 0;
                        boolean ok = p != null && p.get("party").getAsBoolean() && p.get("cover").getAsDouble() > 0.9 && pf >= 1;
                        record("day_party_gold_rim_and_frames", ok, "pf=" + pf + " " + p);
                        runCmd(srv, "time set midnight");
                        setHealthShare(b, 0.9F);
                        enter(SocialUiWave2ServerAudit.Phase.NIGHT_PARTY_HIT);
                     }
                     break;
                  case NIGHT_PARTY_HIT:
                     if (elapsed() == 8L) {
                        setHealthShare(b, 0.58F);
                     }

                     if (elapsed() == 18L) {
                        sendCmd("A", "capture plate_night_party_hit");
                     }

                     if (elapsed() >= 26L) {
                        JsonObject p = plateOf(readView("A"), b.getId());
                        boolean ok = p != null && p.get("party").getAsBoolean() && p.get("cover").getAsDouble() > 0.9;
                        record("night_party_bar_visible", ok, String.valueOf(p));
                        setHealthShare(b, 0.18F);
                        enter(SocialUiWave2ServerAudit.Phase.NIGHT_LOW_AMBER);
                     }
                     break;
                  case NIGHT_LOW_AMBER:
                     if (elapsed() == 10L) {
                        sendCmd("A", "capture plate_night_low_amber");
                     }

                     if (elapsed() >= 18L) {
                        runCmd(srv, "time set noon");
                        sendCmd("A", "tab_live_open");
                        enter(SocialUiWave2ServerAudit.Phase.TAB_LIVE_2);
                     }
                     break;
                  case TAB_LIVE_2:
                     if (elapsed() == 30L) {
                        sendCmd("A", "capture tab_game_2_players");
                     }

                     if (elapsed() >= 38L) {
                        JsonObject vx = readView("A");
                        JsonObject tab = vx != null && vx.has("tab") && vx.get("tab").isJsonObject() ? vx.getAsJsonObject("tab") : null;
                        int pf = vx != null && vx.has("partyFrames") ? vx.get("partyFrames").getAsInt() : 0;
                        boolean pfHidden = vx != null && vx.has("partyHiddenByTab") && vx.get("partyHiddenByTab").getAsBoolean();
                        boolean ok = tab != null && tab.get("open").getAsBoolean() && tab.get("players").getAsInt() == 2 && pf >= 1 && !pfHidden;
                        record("tab_live_2_players_party_frames_clear", ok, "pf=" + pf + " pfHidden=" + pfHidden + " tab=" + tab);
                        sendCmd("A", "tab_live_close");
                        sendCmd("A", "tab_stage 12");
                        enter(SocialUiWave2ServerAudit.Phase.TAB_STAGED_12);
                     }
                     break;
                  case TAB_STAGED_12:
                     if (elapsed() == 35L) {
                        sendCmd("A", "capture tab_game_12_players");
                     }

                     if (elapsed() >= 44L) {
                        JsonObject vx = readView("A");
                        JsonObject tab = vx != null && vx.has("tab") && vx.get("tab").isJsonObject() ? vx.getAsJsonObject("tab") : null;
                        boolean pfHidden = vx != null && vx.has("partyHiddenByTab") && vx.get("partyHiddenByTab").getAsBoolean();
                        boolean ok = tab != null && tab.get("players").getAsInt() == 12 && !pfHidden && tab.get("foreignRuns").getAsInt() > 0;
                        record("tab_12_players_party_frames_clear_and_non_ascii", ok, "pfHidden=" + pfHidden + " tab=" + tab);
                        sendCmd("A", "tab_stage 60");
                        enter(SocialUiWave2ServerAudit.Phase.TAB_STAGED_60);
                     }
                     break;
                  case TAB_STAGED_60:
                     if (elapsed() == 40L) {
                        sendCmd("A", "capture tab_game_60_players");
                     }

                     if (elapsed() >= 50L) {
                        JsonObject vx = readView("A");
                        JsonObject tab = vx != null && vx.has("tab") && vx.get("tab").isJsonObject() ? vx.getAsJsonObject("tab") : null;
                        boolean pfHidden = vx != null && vx.has("partyHiddenByTab") && vx.get("partyHiddenByTab").getAsBoolean();
                        boolean ok = tab != null && tab.get("players").getAsInt() == 60 && pfHidden;
                        record("tab_60_players_party_frames_step_aside", ok, "pfHidden=" + pfHidden + " tab=" + tab);
                        sendCmd("A", "tab_stage 194");
                        enter(SocialUiWave2ServerAudit.Phase.TAB_STAGED_194);
                     }
                     break;
                  case TAB_STAGED_194:
                     tab1080(194, 300, SocialUiWave2ServerAudit.Phase.TAB_STAGED_300);
                     break;
                  case TAB_STAGED_300:
                     tab1080(300, 600, SocialUiWave2ServerAudit.Phase.TAB_STAGED_600_P1);
                     break;
                  case TAB_STAGED_600_P1:
                     if (elapsed() == 50L) {
                        sendCmd("A", "capture tab_game_600_p1");
                     }

                     if (elapsed() >= 60L) {
                        JsonObject vx = readView("A");
                        JsonObject tab = vx != null && vx.has("tab") && vx.get("tab").isJsonObject() ? vx.getAsJsonObject("tab") : null;
                        boolean ok = tab != null
                           && tab.get("players").getAsInt() == 600
                           && tab.get("placed").getAsInt() == 600
                           && tab.get("drawn").getAsInt() > 0
                           && tab.get("pages").getAsInt() >= 2
                           && tab.get("page").getAsInt() == 0;
                        record("tab_600_players_page_1", ok, String.valueOf(tab));
                        sendCmd("A", "tab_page 1");
                        enter(SocialUiWave2ServerAudit.Phase.TAB_STAGED_600_P2);
                     }
                     break;
                  case TAB_STAGED_600_P2:
                     if (elapsed() == 40L) {
                        sendCmd("A", "capture tab_game_600_p2");
                     }

                     if (elapsed() >= 50L) {
                        JsonObject vx = readView("A");
                        JsonObject tab = vx != null && vx.has("tab") && vx.get("tab").isJsonObject() ? vx.getAsJsonObject("tab") : null;
                        boolean ok = tab != null
                           && tab.get("players").getAsInt() == 600
                           && tab.get("placed").getAsInt() == 600
                           && tab.get("drawn").getAsInt() > 0
                           && tab.get("pages").getAsInt() >= 2
                           && tab.get("page").getAsInt() == 1;
                        record("tab_600_players_page_2", ok, String.valueOf(tab));
                        sendCmd("A", "window 2560 1369 1440");
                        enter(SocialUiWave2ServerAudit.Phase.WIN_2560);
                     }
                     break;
                  case WIN_2560:
                     JsonObject v = readView("A");
                     boolean sized = v != null
                        && v.has("window")
                        && v.getAsJsonArray("window").get(0).getAsInt() == 2560
                        && v.getAsJsonArray("window").get(1).getAsInt() == 1369;
                     if (sized && elapsed() >= 10L || elapsed() >= 200L) {
                        record("window_2560x1369", sized, String.valueOf(v == null ? null : v.get("window")));
                        sendCmd("A", "tab_live_open");
                        enter(SocialUiWave2ServerAudit.Phase.TAB_2560_2);
                     }
                     break;
                  case TAB_2560_2:
                     tab2560(2, true, "tab_game_2_players_2560", "tab_stage 12", SocialUiWave2ServerAudit.Phase.TAB_2560_12);
                     break;
                  case TAB_2560_12:
                     tab2560(12, true, "tab_game_12_players_2560", "tab_stage 60", SocialUiWave2ServerAudit.Phase.TAB_2560_60);
                     break;
                  case TAB_2560_60:
                     tab2560(60, false, "tab_game_60_players_2560", "tab_stage 300", SocialUiWave2ServerAudit.Phase.TAB_2560_300);
                     break;
                  case TAB_2560_300:
                     tab2560(300, false, "tab_game_300_players_2560", "tab_toggle_off_check", SocialUiWave2ServerAudit.Phase.TAB_TOGGLE_OFF);
                     break;
                  case TAB_TOGGLE_OFF:
                     if (elapsed() >= 25L) {
                        JsonObject v = readView("A");
                        boolean ok = v != null && v.has("vanillaFallbackOk") && v.get("vanillaFallbackOk").getAsBoolean();
                        record("status_labels_off_vanilla_tab_fallback", ok, String.valueOf(v == null ? null : v.get("vanillaFallbackOk")));
                        enter(SocialUiWave2ServerAudit.Phase.FINISH);
                     }
                     break;
                  case FINISH:
                     finish(srv);
               }
            } else {
               record("clients_connected", false, "dropped in phase " + phase);
               finish(srv);
            }
         }
      }
   }

   private static void tab1080(int count, int nextCount, SocialUiWave2ServerAudit.Phase nextPhase) {
      if (elapsed() == 50L) {
         sendCmd("A", "capture tab_game_" + count + "_players_1080");
      }

      if (elapsed() >= 60L) {
         JsonObject v = readView("A");
         JsonObject tab = v != null && v.has("tab") && v.get("tab").isJsonObject() ? v.getAsJsonObject("tab") : null;
         boolean ok = tab != null
            && tab.get("open").getAsBoolean()
            && tab.get("players").getAsInt() == count
            && tab.get("placed").getAsInt() == count
            && tab.get("drawn").getAsInt() == count
            && tab.get("pages").getAsInt() == 1
            && tab.get("page").getAsInt() == 0
            && tab.get("rowHeight").getAsInt() >= 10;
         if (ok) {
            int[] b = box(tab.getAsJsonArray("bounds"));
            ok = b[0] >= 0 && b[1] >= 0 && b[2] <= 1920 && b[3] <= 1080;
         }

         record("tab_" + count + "_players_one_page_1080", ok, String.valueOf(tab));
         sendCmd("A", "tab_stage " + nextCount);
         enter(nextPhase);
      }
   }

   private static void tab2560(int count, boolean hudClear, String capture, String next, SocialUiWave2ServerAudit.Phase nextPhase) {
      if (elapsed() == 40L) {
         sendCmd("A", "capture " + capture);
      }

      if (elapsed() >= 50L) {
         JsonObject v = readView("A");
         JsonObject tab = v != null && v.has("tab") && v.get("tab").isJsonObject() ? v.getAsJsonObject("tab") : null;
         JsonObject hud = v != null && v.has("hud") ? v.getAsJsonObject("hud") : new JsonObject();
         boolean pfHidden = v != null && v.has("partyHiddenByTab") && v.get("partyHiddenByTab").getAsBoolean();
         int pf = v != null && v.has("partyFrames") ? v.get("partyFrames").getAsInt() : 0;
         boolean ok = tab != null
            && tab.get("open").getAsBoolean()
            && tab.get("texel").getAsInt() == 2
            && tab.get("players").getAsInt() == count
            && tab.get("drawn").getAsInt() == count
            && tab.get("placed").getAsInt() == count
            && tab.get("pages").getAsInt() == 1;
         String clash = "";
         if (ok) {
            int[] b = box(tab.getAsJsonArray("bounds"));
            ok = b[0] >= 0 && b[1] >= 0 && b[2] <= 2560 && b[3] <= 1369;

            for (String part : List.of("vitals", "tracker", "party")) {
               if (hud.has(part) && hud.get(part).isJsonArray()) {
                  int[] r = box(hud.getAsJsonArray(part));
                  boolean over = b[0] < r[2] && r[0] < b[2] && b[1] < r[3] && r[1] < b[3];
                  if (over && (hudClear || part.equals("party"))) {
                     ok = false;
                  }

                  clash = clash + " " + part + (over ? "=under" : "=clear");
               }
            }

            if (hudClear) {
               ok &= pf >= 1 && !pfHidden;
            }
         }

         record("tab_" + count + "_players_2560", ok, "pf=" + pf + " pfHidden=" + pfHidden + clash + " tab=" + tab);
         sendCmd("A", next);
         enter(nextPhase);
      }
   }

   private static int[] box(JsonArray a) {
      return new int[]{a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt()};
   }

   private static void preparePlayer(ServerLevel level, ServerPlayer p, String race, String cls, String squad, double x, double z, float yaw) {
      p.setGameMode(GameType.SURVIVAL);
      CloverStats.setRace(p, race, cls);
      Squads.set(p, squad);
      CloverAppearances.raceChanged(p);
      p.teleportTo(level, x, 80.0, z, Set.of(), yaw, 0.0F, true);
   }

   private static void setHealthShare(ServerPlayer p, float share) {
      p.setHealth(Math.max(1.0F, p.getMaxHealth() * share));
   }

   private static void applyLevelSync(ServerPlayer p, boolean enable, float keepShare) {
      AttributeInstance attr = p.getAttribute(Attributes.MAX_HEALTH);
      if (attr != null) {
         attr.removeModifier(SYNC_MOD);
         if (enable) {
            attr.addTransientModifier(new AttributeModifier(SYNC_MOD, -0.7, Operation.ADD_MULTIPLIED_TOTAL));
         }

         setHealthShare(p, keepShare);
      }
   }

   private static void setWall(ServerLevel level, boolean build) {
      BlockState state = build ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState();

      for (int x = 499; x <= 502; x++) {
         for (int y = 80; y <= 83; y++) {
            level.setBlockAndUpdate(new BlockPos(x, y, 503), state);
         }
      }
   }

   private static void runCmd(MinecraftServer srv, String cmd) {
      srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), cmd);
   }

   @Nullable
   private static JsonObject readView(String role) {
      Path p = DIR.resolve("view_" + role + ".json");
      if (!Files.exists(p)) {
         return lastViews.get(role);
      } else {
         for (int attempt = 0; attempt < 6; attempt++) {
            try {
               String raw = Files.readString(p);
               if (!raw.isBlank()) {
                  JsonObject parsed = (JsonObject)JSON.fromJson(raw, JsonObject.class);
                  if (parsed != null) {
                     lastViews.put(role, parsed);
                     return parsed;
                  }
               }
            } catch (Exception var5) {
            }

            try {
               Thread.sleep(12L);
            } catch (InterruptedException var6) {
               Thread.currentThread().interrupt();
               break;
            }
         }

         return lastViews.get(role);
      }
   }

   @Nullable
   private static JsonObject plateOf(@Nullable JsonObject view, int entityId) {
      if (view != null && view.has("plates")) {
         for (JsonElement elem : view.getAsJsonArray("plates")) {
            JsonObject o = elem.getAsJsonObject();
            if (o.get("entity").getAsInt() == entityId) {
               return o;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static void sendCmd(String role, String line) {
      try {
         Files.writeString(DIR.resolve("cmd_" + role + ".txt"), line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void write(String name, String text) {
      try {
         Files.createDirectories(DIR);
         Files.writeString(DIR.resolve(name), text);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void finish(MinecraftServer srv) {
      finished = true;
      sendCmd("A", "quit");
      sendCmd("B", "quit");
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("status", failed == 0 && passed > 0 ? "passed" : "failed");
      report.put("dedicated", srv.isDedicatedServer());
      report.put("passed", passed);
      report.put("failed", failed);
      report.put("checks", checks);

      try {
         Files.createDirectories(REPORT.getParent());
         Files.writeString(REPORT, JSON.toJson(report));
         write("done", failed == 0 ? "passed" : "failed");
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      } finally {
         srv.halt(false);
      }
   }

   private static enum Phase {
      WAIT_CLIENTS,
      STAGE_WORLD,
      DAY_FULL_STRANGER,
      DAY_STRANGER_HIT,
      DAY_STRANGER_LOW,
      DAY_HEAL_HIDE,
      DAY_LEVEL_SYNC_FULL,
      DAY_LEVEL_SYNC_HURT,
      DAY_WALL_BUILD,
      DAY_WALL_CLEAR,
      DAY_SNEAK,
      DAY_CREATIVE,
      DAY_INVISIBLE,
      DAY_DISTANCE_12,
      DAY_DISTANCE_24,
      DAY_DISTANCE_28,
      FORM_PARTY,
      DAY_PARTY_HIT,
      NIGHT_PARTY_HIT,
      NIGHT_LOW_AMBER,
      TAB_LIVE_2,
      TAB_STAGED_12,
      TAB_STAGED_60,
      TAB_STAGED_194,
      TAB_STAGED_300,
      TAB_STAGED_600_P1,
      TAB_STAGED_600_P2,
      WIN_2560,
      TAB_2560_2,
      TAB_2560_12,
      TAB_2560_60,
      TAB_2560_300,
      TAB_TOGGLE_OFF,
      FINISH;
   }
}
