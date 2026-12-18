package com.blockclover.client.qa.scenario;

import com.blockclover.client.bench.ClientPacingSampler;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.farming.FieldArtwork;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.skilltree.SkillTreeScreen;
import com.blockclover.combat.FighterKits;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.people.TownResidentDirector;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldevent.WitchFlight;
import com.blockclover.worldevent.WorldEventPerfBridge;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientFpsPacingScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final double SAMPLE_SECONDS = Double.parseDouble(System.getProperty("blockclover.fpsSampleSeconds", "10"));
   private static final double SETTLE_SECONDS = Double.parseDouble(System.getProperty("blockclover.fpsSettleSeconds", "2.5"));
   private static final boolean RUN_ABLATION = Boolean.getBoolean("blockclover.fpsAblation");
   private final Set<String> sceneFilter = parseFilter(System.getProperty("blockclover.fpsScenes", ""));
   private final List<ClientPacingSampler.WindowResult> results = new ArrayList<>();
   private final List<Mob> spawned = new ArrayList<>();
   private final List<CloverPerson> witches = new ArrayList<>();
   private final KitchenBot kitchenBot = new KitchenBot();
   private volatile String activeDriver = "";
   private int driverTick;
   private int windowTargetFps;
   private boolean listenerAdded;
   private final Consumer<Post> tickDriver = this::onClientTick;

   private static Set<String> parseFilter(String raw) {
      if (raw != null && !raw.isBlank()) {
         Set<String> set = new LinkedHashSet<>();

         for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
               set.add(trimmed);
            }
         }

         return set;
      } else {
         return Set.of();
      }
   }

   private boolean want(String id) {
      return this.sceneFilter.isEmpty() || this.sceneFilter.contains(id);
   }

   @Override
   public String description() {
      return "Client FPS & frame-pacing benchmark across 9 real-play Hage routes + optional ablation";
   }

   @Override
   public long timeoutSeconds() {
      return 900L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("world_ready", ANY, 0.0F, 120.0F, mc -> {
         dismissPopups(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      s.action(
         "prepare_hage_env",
         ANY,
         0.1F,
         (mc, log) -> {
            dismissPopups(mc);
            Options opts = mc.options;
            opts.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
            opts.setCameraType(CameraType.THIRD_PERSON_BACK);
            int limit = (Integer)opts.framerateLimit().get();
            this.windowTargetFps = limit >= 260 ? 0 : limit;
            if (!this.listenerAdded) {
               NeoForge.EVENT_BUS.addListener(Post.class, this.tickDriver);
               this.listenerAdded = true;
            }

            HageQa.onServer(mc, p -> {
               ServerLevel hage = HageQa.hage(p);
               p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
               HageQa.pastTower(p);
               QuestQa.month(p, "may");
               CloverGrimoires.Book magna = CloverGrimoires.book("magna");
               if (magna != null) {
                  CloverPlayerGrimoire.bind(p, magna);
               }

               p.setGameMode(GameType.SURVIVAL);
               p.setHealth(p.getMaxHealth());
               p.getFoodData().setFoodLevel(20);
               p.teleportTo(hage, 56.5, 73.0, 37.5, Set.of(), 90.0F, 4.0F, true);
               return null;
            });
            log.log(
               String.format(
                  Locale.ROOT,
                  "env: fb=%dx%d rd=%d sim=%d maxFps=%d vsync=%b shaders=%b targetFps=%d sample=%.1fs",
                  mc.getWindow().getWidth(),
                  mc.getWindow().getHeight(),
                  opts.renderDistance().get(),
                  opts.simulationDistance().get(),
                  opts.framerateLimit().get(),
                  opts.enableVsync().get(),
                  CharacterOutline.shaderPackInUse(),
                  this.windowTargetFps,
                  SAMPLE_SECONDS
               )
            );
         }
      );
      s.command("hage_day", ANY, 0.05F, "execute in blockclover:hage run time set 6000");
      s.command("hage_still_time", ANY, 0.05F, "gamerule advance_time false");
      s.command("hage_clear_weather", ANY, 0.05F, "weather clear");
      Predicate<Minecraft> initialSettled = HageQa.settled(56.5, 37.5, 8);
      s.waitFor("hage_initial_settle", ANY, 0.1F, 45.0F, mc -> {
         dismissPopups(mc);
         return initialSettled.test(mc);
      });
      if (this.want("hage_walk_sprint")) {
         s.action("setup_walk_sprint", ANY, 0.0F, (mc, log) -> {
            this.resetState(mc);
            HageQa.teleport(mc, 56.5, 73.0, 37.5, 90.0F, 5.0F, GameType.SURVIVAL);
            this.activeDriver = "walk_sprint";
            this.driverTick = 0;
         });
         waitSeconds(s, "settle_walk_sprint", SETTLE_SECONDS);
         this.measureWindow(s, "1_hage_walk_sprint", SAMPLE_SECONDS);
         s.action("stop_walk_sprint", ANY, 0.0F, (mc, log) -> this.stopDriver(mc));
      }

      if (this.want("enter_buildings")) {
         s.action("setup_enter_buildings", ANY, 0.0F, (mc, log) -> {
            this.resetState(mc);
            HageQa.teleport(mc, 62.5, 73.0, 37.5, -90.0F, 4.0F, GameType.SURVIVAL);
            this.activeDriver = "enter_buildings";
            this.driverTick = 0;
         });
         waitSeconds(s, "settle_enter_buildings", SETTLE_SECONDS);
         this.measureWindow(s, "2_enter_buildings", SAMPLE_SECONDS);
         s.action("stop_enter_buildings", ANY, 0.0F, (mc, log) -> this.stopDriver(mc));
      }

      if (this.want("kitchen_cooking")) {
         s.action("setup_kitchen", ANY, 0.0F, (mc, log) -> {
            this.resetState(mc);
            Vec3 stand = KitchenParts.STAND;
            HageQa.onServer(mc, p -> {
               p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, List.of("tato", "carrot", "tato", "wheat")));
               return null;
            });
            HageQa.teleport(mc, stand.x, stand.y, stand.z, 180.0F, 22.0F, GameType.SURVIVAL);
         });
         s.waitFor("kitchen_chunks", ANY, 0.1F, 40.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
         s.waitFor("kitchen_started", ANY, 0.1F, 15.0F, mc -> {
            if (KitchenCooks.own() == null) {
               this.kitchenBot.tick(mc, "stewed_tatoes");
            }

            return KitchenCooks.own() != null;
         });
         s.action("drive_kitchen", ANY, 0.0F, (mc, log) -> {
            this.activeDriver = "kitchen_cooking";
            this.driverTick = 0;
         });
         waitSeconds(s, "settle_kitchen", 1.5);
         this.measureWindow(s, "3_kitchen_cooking", SAMPLE_SECONDS);
         s.action("stop_kitchen", ANY, 0.0F, (mc, log) -> {
            this.stopDriver(mc);
            KitchenBot.release(mc);
            mc.options.keyShift.setDown(true);
         });
         s.waitFor("kitchen_closed", ANY, 0.2F, 5.0F, mc -> KitchenCooks.own() == null);
         s.action("kitchen_sneak_up", ANY, 0.0F, (mc, log) -> mc.options.keyShift.setDown(false));
      }

      if (this.want("training_yard")) {
         s.action("setup_yard", ANY, 0.0F, (mc, log) -> {
            this.resetState(mc);
            HageQa.teleport(mc, 118.5, 73.0, 56.5, -90.0F, 4.0F, GameType.SURVIVAL);
            if (!BattleMode.on()) {
               ClientAudit.Script.tapKey(mc, BattleMode.KEY);
            }

            this.activeDriver = "training_yard";
            this.driverTick = 0;
         });
         s.waitFor("yard_chunks", ANY, 0.1F, 40.0F, HageQa.settled(118.5, 56.5, 2));
         waitSeconds(s, "settle_yard", SETTLE_SECONDS);
         this.measureWindow(s, "4_training_yard", SAMPLE_SECONDS);
         s.action("stop_yard", ANY, 0.0F, (mc, log) -> this.stopDriver(mc));
      }

      if (this.want("menus_e_skill_tree")) {
         s.action("setup_menus", ANY, 0.0F, (mc, log) -> {
            this.resetState(mc);
            HageQa.teleport(mc, 24.5, 74.0, -10.5, 0.0F, 5.0F, GameType.SURVIVAL);
            this.activeDriver = "menus";
            this.driverTick = 0;
         });
         waitSeconds(s, "settle_menus", 1.5);
         this.measureWindow(s, "5_menus_e_skill_tree", SAMPLE_SECONDS);
         s.action("stop_menus", ANY, 0.0F, (mc, log) -> {
            this.stopDriver(mc);
            if (mc.gui.screen() != null) {
               mc.gui.setScreen(null);
            }
         });
      }

      if (this.want("bandit_group_fight")) {
         s.action("setup_bandits", ANY, 0.0F, (mc, log) -> {
            this.resetState(mc);
            HageQa.teleport(mc, 24.5, 74.0, -16.5, 0.0F, 5.0F, GameType.SURVIVAL);
            HageQa.onServer(mc, p -> {
               ServerLevel hage = HageQa.hage(p);
               this.clearSpawned();
               double[][] offsets = new double[][]{{-4.5, 6.0}, {-2.0, 7.5}, {0.5, 8.0}, {3.0, 7.5}, {5.0, 6.0}, {-1.0, 10.0}};

               for (int i = 0; i < offsets.length; i++) {
                  Vec3 pos = new Vec3(24.5 + offsets[i][0], 74.0, -16.5 + offsets[i][1]);
                  Mob bandit = FighterKits.spawn(hage, "bandit", pos, 180.0F);
                  if (bandit != null && FighterKits.attach(bandit, "bandit", 6, p.getUUID(), "fps_bandits", null, false)) {
                     bandit.setTarget(p);
                     FighterKits.engage(bandit, p);
                     this.spawned.add(bandit);
                  }
               }

               return null;
            });
            if (!BattleMode.on()) {
               ClientAudit.Script.tapKey(mc, BattleMode.KEY);
            }

            this.activeDriver = "combat_bandits";
            this.driverTick = 0;
         });
         waitSeconds(s, "settle_bandits", SETTLE_SECONDS);
         this.measureWindow(s, "6_bandit_group_fight", SAMPLE_SECONDS);
         s.action("stop_bandits", ANY, 0.0F, (mc, log) -> {
            this.stopDriver(mc);
            HageQa.onServer(mc, p -> {
               this.clearSpawned();
               return null;
            });
         });
      }

      if (this.want("final_boss")) {
         s.action("setup_boss", ANY, 0.0F, (mc, log) -> {
            this.resetState(mc);
            HageQa.teleport(mc, 24.5, 74.0, -16.5, 0.0F, 5.0F, GameType.SURVIVAL);
            HageQa.onServer(mc, p -> {
               ServerLevel hage = HageQa.hage(p);
               this.clearSpawned();
               Mob boss = FighterKits.spawn(hage, "hage_trial_knight", new Vec3(24.5, 74.0, -8.5), 180.0F);
               if (boss != null && FighterKits.attach(boss, "hage_trial_knight", 10, p.getUUID(), "fps_boss", null, false)) {
                  boss.setTarget(p);
                  FighterKits.engage(boss, p);
                  this.spawned.add(boss);
               }

               return null;
            });
            if (!BattleMode.on()) {
               ClientAudit.Script.tapKey(mc, BattleMode.KEY);
            }

            this.activeDriver = "combat_boss";
            this.driverTick = 0;
         });
         waitSeconds(s, "settle_boss", SETTLE_SECONDS);
         this.measureWindow(s, "7_final_boss", SAMPLE_SECONDS);
         s.action("stop_boss", ANY, 0.0F, (mc, log) -> {
            this.stopDriver(mc);
            HageQa.onServer(mc, p -> {
               this.clearSpawned();
               return null;
            });
         });
      }

      if (this.want("witch_raid")) {
         s.action(
            "setup_witch_raid",
            ANY,
            0.0F,
            (mc, log) -> {
               this.resetState(mc);
               HageQa.teleport(mc, 24.5, 74.0, -17.5, 0.0F, -10.0F, GameType.SURVIVAL);
               HageQa.onServer(
                  mc,
                  p -> {
                     ServerLevel hage = HageQa.hage(p);
                     this.clearSpawned();
                     long now = hage.getGameTime();
                     Vec3 center = new Vec3(24.5, 74.0, -9.5);

                     for (int i = 0; i < 6; i++) {
                        double angle = i * Math.PI * 2.0 / 6.0;
                        Vec3 pos = center.add(Math.cos(angle) * 10.0, 5.5, Math.sin(angle) * 10.0);
                        if (FighterKits.spawn(hage, "witch_raider", pos, (float)Math.toDegrees(-angle)) instanceof CloverPerson witch
                           && FighterKits.attach(witch, "witch_raider", 8, null, "fps_witch", null, false)) {
                           witch.setNoAi(true);
                           witch.setNoGravity(true);
                           witch.setWitchFlight(i * 2, now - i * 15L);
                           witch.setWitchMounted(true);
                           this.spawned.add(witch);
                           this.witches.add(witch);
                        }
                     }

                     return null;
                  }
               );
               if (!BattleMode.on()) {
                  ClientAudit.Script.tapKey(mc, BattleMode.KEY);
               }

               this.activeDriver = "witch_raid";
               this.driverTick = 0;
            }
         );
         waitSeconds(s, "settle_witch_raid", SETTLE_SECONDS);
         this.measureWindow(s, "8_witch_raid", SAMPLE_SECONDS);
         s.action("stop_witch_raid", ANY, 0.0F, (mc, log) -> {
            this.stopDriver(mc);
            HageQa.onServer(mc, p -> {
               this.clearSpawned();
               return null;
            });
         });
      }

      if (this.want("fly_new_chunks")) {
         s.action("setup_fly_chunks", ANY, 0.0F, (mc, log) -> {
            this.resetState(mc);
            HageQa.onServer(mc, p -> {
               p.setGameMode(GameType.CREATIVE);
               p.getAbilities().mayfly = true;
               p.getAbilities().flying = true;
               p.onUpdateAbilities();
               p.teleportTo(HageQa.hage(p), 120.5, 114.0, 60.5, Set.of(), -90.0F, 12.0F, true);
               return null;
            });
            this.activeDriver = "fly_new_chunks";
            this.driverTick = 0;
         });
         waitSeconds(s, "settle_fly_chunks", 1.5);
         this.measureWindow(s, "9_fly_new_chunks", SAMPLE_SECONDS);
         s.action("stop_fly_chunks", ANY, 0.0F, (mc, log) -> this.stopDriver(mc));
      }

      if (RUN_ABLATION) {
         double ablSecs = Math.min(8.0, SAMPLE_SECONDS);
         s.action("setup_ablation", ANY, 0.0F, (mc, log) -> {
            this.resetState(mc);
            HageQa.teleport(mc, 52.5, 73.0, 42.5, 130.0F, 6.0F, GameType.SURVIVAL);
            if (!BattleMode.on()) {
               ClientAudit.Script.tapKey(mc, BattleMode.KEY);
            }
         });
         s.waitFor("ablation_settled", ANY, 0.1F, 40.0F, HageQa.settled(52.5, 42.5, 6));
         this.ablationWindow(s, "ablate_full", ablSecs, true, false, false, false);
         this.ablationWindow(s, "ablate_no_outline", ablSecs, false, false, false, false);
         this.ablationWindow(s, "ablate_no_field_art", ablSecs, true, false, true, false);
         this.ablationWindow(s, "ablate_no_hud", ablSecs, true, false, false, true);
         this.ablationWindow(s, "ablate_all_off", ablSecs, false, true, true, true);
         s.action("restore_ablation", ANY, 0.0F, (mc, log) -> {
            CloverClientConfig.clearCharacterOutlinePreview();
            CloverMoveVfxRenderer.qaHide(false);
            FieldArtwork.qaHidden = false;
            if (mc.gui.hud.isHidden()) {
               mc.gui.hud.toggle();
            }
         });
      }

      s.action("write_report", ANY, 0.1F, (mc, log) -> this.writeJsonReport(mc, log));
      s.done(ANY, 0.2F);
   }

   private void ablationWindow(ClientAudit.Script s, String name, double seconds, boolean outline, boolean hideVfx, boolean hideFieldArt, boolean hideHud) {
      s.action("cfg_" + name, ANY, 0.0F, (mc, log) -> {
         CloverClientConfig.previewCharacterOutline(outline);
         CloverMoveVfxRenderer.qaHide(hideVfx);
         FieldArtwork.qaHidden = hideFieldArt;
         if (mc.gui.hud.isHidden() != hideHud) {
            mc.gui.hud.toggle();
         }
      });
      waitSeconds(s, "settle_" + name, 1.5);
      this.measureWindow(s, name, seconds);
   }

   private void measureWindow(ClientAudit.Script s, String name, double seconds) {
      s.action("start_" + name, ANY, 0.0F, (mc, log) -> ClientPacingSampler.startWindow(name, this.windowTargetFps, log.output().resolve("jfr")));
      waitSeconds(s, "run_" + name, seconds);
      s.action("end_" + name, ANY, 0.0F, (mc, log) -> {
         ClientPacingSampler.WindowResult r = ClientPacingSampler.stopWindow();
         this.results.add(r);
         log.log(formatSummary(r));
      });
   }

   private static void waitSeconds(ClientAudit.Script s, String name, double seconds) {
      long[] start = new long[]{-1L};
      long durationNs = Math.round(seconds * 1.0E9);
      s.waitFor(name, ANY, 0.0F, (float)(seconds + 45.0), mc -> {
         dismissPopups(mc);
         if (start[0] < 0L) {
            start[0] = System.nanoTime();
         }

         return System.nanoTime() - start[0] >= durationNs;
      });
   }

   private void onClientTick(Post event) {
      String mode = this.activeDriver;
      if (!mode.isEmpty()) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null && mc.level != null) {
            this.driverTick++;
            switch (mode) {
               case "walk_sprint":
                  mc.options.keyUp.setDown(true);
                  mc.options.keySprint.setDown(this.driverTick / 40 % 2 == 1);
                  float yaw = 90.0F + (float)Math.sin(this.driverTick * 0.04) * 35.0F;
                  mc.player.setYRot(yaw);
                  mc.player.setXRot(5.0F);
                  break;
               case "enter_buildings":
                  if (this.driverTick == 90) {
                     mc.getSingleplayerServer().execute(() -> {
                        ServerPlayer sp = firstPlayer(mc);
                        if (sp != null) {
                           sp.teleportTo(HageQa.hage(sp), 192.5, 107.0, -200.5, Set.of(), -90.0F, 4.0F, true);
                        }
                     });
                  } else if (this.driverTick == 180) {
                     mc.getSingleplayerServer().execute(() -> {
                        ServerPlayer sp = firstPlayer(mc);
                        if (sp != null) {
                           sp.teleportTo(HageQa.hage(sp), 72.5, 73.0, 66.5, Set.of(), -90.0F, 4.0F, true);
                        }
                     });
                  }

                  mc.options.keyUp.setDown(true);
                  mc.options.keySprint.setDown(false);
                  break;
               case "kitchen_cooking":
                  if (KitchenCooks.own() != null) {
                     this.kitchenBot.tick(mc, "stewed_tatoes");
                  }
                  break;
               case "training_yard":
                  mc.player.setYRot(-90.0F + (float)Math.sin(this.driverTick * 0.08) * 14.0F);
                  mc.player.setXRot(4.0F);
                  if (this.driverTick % 30 == 5) {
                     castBookOnServer(mc, "magna", 0);
                  }
                  break;
               case "menus":
                  int phase = this.driverTick / 25 % 8;
                  int offset = this.driverTick % 25;
                  if (offset == 0) {
                     switch (phase) {
                        case 0:
                           mc.gui.setScreen(new CloverStatSheetScreen());
                           break;
                        case 1:
                           if (mc.gui.screen() instanceof CloverStatSheetScreen sheet) {
                              sheet.setTab("equipment");
                           }
                           break;
                        case 2:
                           if (mc.gui.screen() instanceof CloverStatSheetScreen sheet) {
                              sheet.setTab("grimoire");
                           }
                           break;
                        case 3:
                           if (mc.gui.screen() instanceof CloverStatSheetScreen sheet) {
                              sheet.setTab("party");
                           }
                           break;
                        case 4:
                           mc.gui.setScreen(null);
                           break;
                        case 5:
                           SkillTreeScreen.openFromSheet();
                           break;
                        case 6:
                           mc.gui.setScreen(null);
                           break;
                        default:
                           mc.gui.setScreen(new CloverStatSheetScreen());
                     }
                  }
                  break;
               case "combat_bandits":
               case "combat_boss":
                  mc.options.keyLeft.setDown(this.driverTick / 20 % 2 == 0);
                  mc.options.keyRight.setDown(this.driverTick / 20 % 2 == 1);
                  if (this.driverTick % 10 == 0) {
                     mc.getSingleplayerServer().execute(() -> {
                        ServerPlayer sp = firstPlayer(mc);
                        if (sp != null) {
                           sp.setHealth(sp.getMaxHealth());

                           for (Mob m : this.spawned) {
                              if (!m.isRemoved() && m.isAlive()) {
                                 m.setHealth(m.getMaxHealth());
                              }
                           }
                        }
                     });
                  }

                  if (this.driverTick % 35 == 10) {
                     castBookOnServer(mc, "magna", 0);
                  }
                  break;
               case "witch_raid":
                  if (this.driverTick % 10 == 0) {
                     int tickSnapshot = this.driverTick;
                     mc.getSingleplayerServer().execute(() -> {
                        ServerPlayer sp = firstPlayer(mc);
                        if (sp != null) {
                           sp.setHealth(sp.getMaxHealth());
                           ServerLevel hage = HageQa.hage(sp);
                           long now = hage.getGameTime();
                           Vec3 center = new Vec3(24.5, 74.0, -9.5);
                           String[] spells = new String[]{"witch_ash_volley", "witch_thread_snare", "witch_cinder_rake", "witch_curse_bloom"};

                           for (int i = 0; i < this.witches.size(); i++) {
                              CloverPerson witch = this.witches.get(i);
                              if (!witch.isRemoved()) {
                                 witch.setHealth(witch.getMaxHealth());
                                 WitchFlight.Sample sample = WitchFlight.sample(i * 2, now - i * 15L);
                                 Vec3 orbit = center.add(sample.x(), Math.max(4.5, sample.altitude()), sample.z());
                                 witch.setPos(orbit.x, orbit.y, orbit.z);
                                 witch.setYRot(sample.yaw());
                                 if ((tickSnapshot / 10 + i) % 4 == 0) {
                                    String move = spells[(tickSnapshot / 10 + i) % spells.length];
                                    WorldEventPerfBridge.witchCast(witch, move, sp.position());
                                 }
                              }
                           }
                        }
                     });
                  }

                  mc.player.setYRot((float)Math.sin(this.driverTick * 0.05) * 20.0F);
                  mc.player.setXRot(-10.0F);
                  break;
               case "fly_new_chunks":
                  mc.getSingleplayerServer().execute(() -> {
                     ServerPlayer sp = firstPlayer(mc);
                     if (sp != null) {
                        sp.getAbilities().flying = true;
                        Vec3 next = sp.position().add(0.85, 0.0, 0.0);
                        sp.teleportTo(HageQa.hage(sp), next.x, 114.0, next.z, Set.of(), -90.0F, 12.0F, true);
                     }
                  });
            }
         }
      }
   }

   private static void castBookOnServer(Minecraft mc, String bookId, int page) {
      IntegratedServer server = mc.getSingleplayerServer();
      if (server != null) {
         server.execute(() -> {
            ServerPlayer sp = firstPlayer(mc);
            if (sp != null) {
               CloverGrimoires.Book book = CloverGrimoires.book(bookId);
               if (book != null) {
                  CloverPlayerGrimoire.bind(sp, book);
                  CloverCastService.tryCast(sp, sp.level(), InteractionHand.MAIN_HAND, book);
               }
            }
         });
      }
   }

   @Nullable
   private static ServerPlayer firstPlayer(Minecraft mc) {
      IntegratedServer server = mc.getSingleplayerServer();
      return server != null && !server.getPlayerList().getPlayers().isEmpty() ? (ServerPlayer)server.getPlayerList().getPlayers().getFirst() : null;
   }

   private void stopDriver(Minecraft mc) {
      this.activeDriver = "";
      mc.options.keyUp.setDown(false);
      mc.options.keyDown.setDown(false);
      mc.options.keyLeft.setDown(false);
      mc.options.keyRight.setDown(false);
      mc.options.keySprint.setDown(false);
      mc.options.keyShift.setDown(false);
   }

   private void resetState(Minecraft mc) {
      this.stopDriver(mc);
      if (mc.gui.screen() != null) {
         mc.gui.setScreen(null);
      }

      mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
   }

   private void clearSpawned() {
      for (Mob m : this.spawned) {
         if (!m.isRemoved()) {
            m.discard();
         }
      }

      this.spawned.clear();
      this.witches.clear();
   }

   private static void dismissPopups(Minecraft mc) {
      if (mc.gui.screen() instanceof QuestMonthScreen month) {
         month.onClose();
      }
   }

   private static String formatSummary(ClientPacingSampler.WindowResult r) {
      return String.format(
         Locale.ROOT,
         "fps_window %s: n=%d avg=%.1ffps p50=%.2f p95=%.2f p99=%.2f p99.9=%.2f max=%.2f ms | hitch1.5x(>%.1fms)=%d >16ms=%d >33ms=%d | cpu p50=%.2f p99=%.2f max=%.2f | gpu p50=%.2f p99=%.2f (%d) | srv p50=%.2f p99=%.2f max=%.2f (>50ms=%d) | gc=%d tot=%dms max=%dms | draws=%.0f ent=%.0f chunkBusy=%d uiUp=%d outPass=%d",
         r.name(),
         r.wall().count(),
         r.wall().avgFps(),
         r.wall().p50Ms(),
         r.wall().p95Ms(),
         r.wall().p99Ms(),
         r.wall().p999Ms(),
         r.wall().maxMs(),
         r.hitchThresholdMs(),
         r.hitches15x(),
         r.over16ms(),
         r.over33ms(),
         r.renderCpu().p50Ms(),
         r.renderCpu().p99Ms(),
         r.renderCpu().maxMs(),
         r.gpu().p50Ms(),
         r.gpu().p99Ms(),
         r.gpu().count(),
         r.serverTick().p50Ms(),
         r.serverTick().p99Ms(),
         r.serverTick().maxMs(),
         r.serverOver50ms(),
         r.gcPauseCount(),
         r.gcTotalMs(),
         r.gcMaxMs(),
         r.drawCallsAvg(),
         r.renderedEntitiesAvg(),
         r.chunkBusyFrames(),
         r.uiTextureUploads(),
         r.outlinePasses()
      );
   }

   private void writeJsonReport(Minecraft mc, ClientAudit.Script log) throws IOException {
      Map<String, Object> root = new LinkedHashMap<>();
      Options opts = mc.options;
      Map<String, Object> env = new LinkedHashMap<>();
      env.put("width", mc.getWindow().getWidth());
      env.put("height", mc.getWindow().getHeight());
      env.put("renderDistance", opts.renderDistance().get());
      env.put("simulationDistance", opts.simulationDistance().get());
      env.put("maxFps", opts.framerateLimit().get());
      env.put("vsync", opts.enableVsync().get());
      env.put("shaders", CharacterOutline.shaderPackInUse());
      env.put("targetFps", this.windowTargetFps);
      env.put("sampleSeconds", SAMPLE_SECONDS);
      env.put("hageResidentsActive", TownResidentDirector.activeResidents("hage").size());
      root.put("environment", env);
      root.put("windows", this.results);
      Path out = log.output().resolve("fps-pacing-report.json");
      Files.createDirectories(out.getParent());
      Files.writeString(out, new GsonBuilder().setPrettyPrinting().create().toJson(root));
      log.log("wrote " + out);
   }

   @Override
   public void cleanup(Minecraft mc) {
      this.stopDriver(mc);
      ClientPacingSampler.stopQuietly();
      CloverClientConfig.clearCharacterOutlinePreview();
      CloverMoveVfxRenderer.qaHide(false);
      FieldArtwork.qaHidden = false;
      if (mc.gui.hud.isHidden()) {
         mc.gui.hud.toggle();
      }

      IntegratedServer server = mc.getSingleplayerServer();
      if (server != null) {
         server.execute(this::clearSpawned);
      }
   }
}
