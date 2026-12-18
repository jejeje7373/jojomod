package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientWorldInteract;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChestRules;
import com.blockclover.quest.QuestQa;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RewardChestQaScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final double BASE_X = -171.0;
   private static final double BASE_Z = -0.5;
   private final List<RewardChestEntity> spawned = new ArrayList<>();
   private final List<RewardChestQaScenario.RecordedCue> recordedCues = new CopyOnWriteArrayList<>();
   private final AtomicInteger interactCalls = new AtomicInteger();
   @Nullable
   private RewardChestEntity.SoundCueListener prevSoundCueListener;
   private boolean soundCueListenerInstalled;
   private boolean renderDistanceSaved;
   private long clientPhaseStartTick = Long.MIN_VALUE;
   private int savedRenderDistance = 12;

   @Override
   public String description() {
      return "Hage Reward Chest QA: verifies spawn rise, idle hold, closed rarity tints, custom RGB sync, owner privacy, non-combat safety, and RPG opening light (building, burst, holding glow across Common/Uncommon/Rare)";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 90.0F, mc -> {
         dismissOverlays(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      s.command("set_daytime", ANY, 0.05F, "execute in blockclover:hage run time set 3500");
      s.action(
         "prepare_road",
         ANY,
         0.05F,
         (mc, log) -> {
            this.savedRenderDistance = (Integer)mc.options.renderDistance().get();
            this.renderDistanceSaved = true;
            mc.options.renderDistance().set(8);
            mc.options.broadcastOptions();
            this.recordedCues.clear();
            this.prevSoundCueListener = RewardChestEntity.setSoundCueListener(
               (chest, cueKey, rarity, tick, seconds) -> this.recordedCues.add(new RewardChestQaScenario.RecordedCue(cueKey, rarity, tick, seconds))
            );
            this.soundCueListenerInstalled = true;
            HageQa.onServer(mc, p -> {
               p.setGameMode(GameType.SPECTATOR);
               QuestQa.reset(p);
               QuestQa.month(p, "may");
               ServerLevel hage = HageQa.hage(p);
               int sy = surfaceY(hage, -171.0, -0.5);
               tp(hage, p, new Vec3(-169.85, sy, 1.45), new Vec3(-171.0, sy + 0.42, -0.5));
               return null;
            });
         }
      );
      s.waitFor("road_settled", ANY, 0.25F, 45.0F, HageQa.settled(-169.85, 1.45, 3));
      s.action(
         "spawn_uncommon_chest",
         ANY,
         0.05F,
         (mc, log) -> {
            dismissOverlays(mc);
            this.clientPhaseStartTick = Long.MIN_VALUE;
            HageQa.onServer(
               mc,
               p -> {
                  this.clearChests();
                  ServerLevel hage = HageQa.hage(p);
                  int sy = surfaceY(hage, -171.0, -0.5);
                  RewardChestEntity chest = RewardChestEntity.spawn(hage, new Vec3(-171.0, sy, -0.5), 0.0F, "uncommon", null, true);
                  boolean spawnOk = chest != null
                     && chest.isSpawning()
                     && "uncommon".equals(chest.rarity())
                     && chest.resolvedTintRgb() == 5036388
                     && Math.abs(chest.getBbWidth() - 1.0F) < 0.05F
                     && Math.abs(chest.getBbHeight() - 0.85F) < 0.05F
                     && chest.isPickable()
                     && !chest.isAttackable()
                     && chest.skipAttackInteraction(p)
                     && chest.fireImmune();
                  if (chest != null) {
                     this.spawned.add(chest);
                  }

                  UUID foreignOwner = new UUID(1229782938247303441L, 2459565876494606882L);
                  RewardChestEntity foreign = RewardChestEntity.spawn(hage, new Vec3(-171.0, sy, -4.5), 45.0F, "rare", foreignOwner, false);
                  boolean ownerPrivacyOk = false;
                  if (foreign != null) {
                     boolean hidden = !foreign.broadcastToPlayer(p);
                     RewardChestEntity.InteractHandler prev = RewardChestEntity.setInteractHandler((pl, c) -> InteractionResult.SUCCESS);

                     try {
                        InteractionResult spectatorRejected = (InteractionResult)(chest != null
                           ? chest.interact(p, InteractionHand.MAIN_HAND, chest.position())
                           : InteractionResult.PASS);
                        p.setGameMode(GameType.CREATIVE);
                        InteractionResult foreignRejected = foreign.interact(p, InteractionHand.MAIN_HAND, foreign.position());
                        ownerPrivacyOk = hidden && !spectatorRejected.consumesAction() && !foreignRejected.consumesAction() && !foreign.isOpen();
                     } finally {
                        p.setGameMode(GameType.SPECTATOR);
                        RewardChestEntity.setInteractHandler(prev);
                        foreign.discard();
                     }
                  }

                  HageQa.result(
                     log,
                     "spawn_animation_and_non_combat_owner_rules",
                     spawnOk && ownerPrivacyOk,
                     chest == null
                        ? "null"
                        : String.format(
                           "state=%d rarity=%s tint=#%06X box=%.2fx%.2f ownerPrivacy=%s",
                           chest.state(),
                           chest.rarity(),
                           chest.resolvedTintRgb(),
                           chest.getBbWidth(),
                           chest.getBbHeight(),
                           ownerPrivacyOk
                        )
                  );
                  return null;
               }
            );
            mc.options.setCameraType(CameraType.FIRST_PERSON);
         }
      );
      s.waitFor("wait_spawn_mid", ANY, 0.02F, 10.0F, mc -> {
         if (mc.level != null && countClientChests(mc) >= 1) {
            long now = mc.level.getGameTime();
            if (this.clientPhaseStartTick == Long.MIN_VALUE) {
               this.clientPhaseStartTick = now;
            }

            return now - this.clientPhaseStartTick >= 2L;
         } else {
            return false;
         }
      });
      s.capture("chest_01_spawn_rising", ANY, 0.02F);
      s.waitFor("wait_spawn_to_idle", ANY, 0.05F, 15.0F, mc -> {
         if (mc.level == null) {
            return false;
         } else {
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof RewardChestEntity c && c.state() == 1) {
                  return true;
               }
            }

            return false;
         }
      });
      s.action(
         "verify_idle_transition",
         ANY,
         0.05F,
         (mc, log) -> {
            boolean clientInteractable = false;
            int clientState = -1;
            int clientTint = -1;
            if (mc.level != null) {
               for (Entity e : mc.level.entitiesForRendering()) {
                  if (e instanceof RewardChestEntity c) {
                     clientState = c.state();
                     clientTint = c.resolvedTintRgb();
                     clientInteractable = ClientWorldInteract.isInteractableEntity(mc.level, c);
                  }
               }
            }

            HageQa.result(
               log,
               "spawn_auto_transitions_to_idle",
               clientState == 1 && clientTint == 5036388 && clientInteractable,
               String.format("clientState=%d tint=#%06X interactable=%s", clientState, clientTint, clientInteractable)
            );
         }
      );
      s.capture("chest_02_idle_uncommon", ANY, 0.15F);
      s.action("spawn_three_rarities", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.clearChests();
         ServerLevel hage = HageQa.hage(p);
         String[] rarities = new String[]{"common", "uncommon", "rare"};
         double[] offsets = new double[]{-1.65, 0.0, 1.65};

         for (int i = 0; i < rarities.length; i++) {
            double cx = -171.0 + offsets[i];
            int sy = surfaceY(hage, cx, -0.5);
            RewardChestEntity chest = RewardChestEntity.spawn(hage, new Vec3(cx, sy, -0.5), 0.0F, rarities[i], null, false);
            if (chest != null) {
               this.spawned.add(chest);
            }
         }

         if (this.spawned.size() == 3) {
            this.spawned.get(1).setTintColor(11560703);
         }

         int sy = surfaceY(hage, -171.0, -0.5);
         tp(hage, p, new Vec3(-170.55, sy + 0.05, 2.75), new Vec3(-171.0, sy + 0.42, -0.5));
         return null;
      }));
      s.waitFor("custom_tint_synced_to_client", ANY, 0.05F, 15.0F, mc -> {
         if (mc.level != null && countClientChests(mc) >= 3) {
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof RewardChestEntity c && "uncommon".equals(c.rarity()) && c.resolvedTintRgb() == 11560703) {
                  return true;
               }
            }

            return false;
         } else {
            return false;
         }
      });
      s.action("clear_custom_tint_on_server", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, p -> {
         if (this.spawned.size() == 3) {
            this.spawned.get(1).clearTintColor();
         }

         return null;
      }));
      s.waitFor("three_rarities_synced", ANY, 0.05F, 15.0F, mc -> {
         if (mc.level != null && countClientChests(mc) >= 3) {
            boolean hasCommon = false;
            boolean hasUncommon = false;
            boolean hasRare = false;

            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof RewardChestEntity c) {
                  int tint = c.resolvedTintRgb();
                  if ("common".equals(c.rarity()) && tint == 13025974) {
                     hasCommon = true;
                  }

                  if ("uncommon".equals(c.rarity()) && tint == 5036388) {
                     hasUncommon = true;
                  }

                  if ("rare".equals(c.rarity()) && tint == 4099839) {
                     hasRare = true;
                  }
               }
            }

            return hasCommon && hasUncommon && hasRare;
         } else {
            return false;
         }
      });
      s.action("verify_three_rarities_client_sync", ANY, 0.05F, (mc, log) -> {
         List<String> seen = new ArrayList<>();
         boolean hasCommon = false;
         boolean hasUncommon = false;
         boolean hasRare = false;
         if (mc.level != null) {
            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof RewardChestEntity c) {
                  int tint = c.resolvedTintRgb();
                  seen.add(c.rarity() + String.format("(#%06X)", tint));
                  if ("common".equals(c.rarity()) && tint == 13025974) {
                     hasCommon = true;
                  }

                  if ("uncommon".equals(c.rarity()) && tint == 5036388) {
                     hasUncommon = true;
                  }

                  if ("rare".equals(c.rarity()) && tint == 4099839) {
                     hasRare = true;
                  }
               }
            }
         }

         HageQa.result(log, "client_rarity_tints_and_custom_override_synced", hasCommon && hasUncommon && hasRare, "chests=" + seen);
      });
      s.waitFor("settled_rarities_front", ANY, 0.15F, 15.0F, HageQa.settled(-170.55, 2.75, 2));
      s.action("force_fp_rarities", ANY, 0.02F, (mc, log) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      s.capture("chest_03_rarities_closed", ANY, 0.1F);
      s.action("aim_rarities_top", ANY, 0.05F, (mc, log) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            int sy = surfaceY(hage, -171.0, -0.5);
            tp(hage, p, new Vec3(-170.9, sy + 1.25, 1.15), new Vec3(-171.0, sy + 0.5, -0.5));
            return null;
         });
      });
      s.waitFor("settled_rarities_top", ANY, 0.15F, 15.0F, HageQa.settled(-170.9, 1.15, 2));
      s.capture("chest_04_rarities_top", ANY, 0.1F);
      s.action("aim_open_camera", ANY, 0.05F, (mc, log) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            int sy = surfaceY(hage, -171.0, -0.5);
            tp(hage, p, new Vec3(-170.6, sy + 0.65, 3.95), new Vec3(-171.0, sy + 1.15, -0.5));
            return null;
         });
      });
      s.waitFor("settled_open_camera", ANY, 0.1F, 15.0F, HageQa.settled(-170.6, 3.95, 2));
      s.action(
         "trigger_open_all_three",
         ANY,
         0.02F,
         (mc, log) -> {
            HageQa.onServer(
               mc,
               p -> {
                  this.interactCalls.set(0);
                  boolean hookOk = false;
                  boolean idempotentOk = false;
                  RewardChestEntity.InteractHandler previous = RewardChestEntity.setInteractHandler((player, chest) -> {
                     this.interactCalls.incrementAndGet();
                     chest.triggerOpen();
                     return InteractionResult.SUCCESS;
                  });

                  try {
                     p.setGameMode(GameType.CREATIVE);
                     if (this.spawned.size() == 3) {
                        InteractionResult res = this.spawned.get(2).interact(p, InteractionHand.MAIN_HAND, this.spawned.get(2).position());
                        hookOk = res.consumesAction() && this.interactCalls.get() == 1 && this.spawned.get(2).isOpen();
                        idempotentOk = !this.spawned.get(2).triggerOpen();
                        this.spawned.get(0).triggerOpen();
                        this.spawned.get(1).triggerOpen();
                     }
                  } finally {
                     p.setGameMode(GameType.SPECTATOR);
                     RewardChestEntity.setInteractHandler(previous);
                  }

                  HageQa.result(
                     log,
                     "interact_hook_and_open_triggered",
                     hookOk && idempotentOk,
                     "hookCalls=" + this.interactCalls.get() + " hookOk=" + hookOk + " idempotent=" + idempotentOk
                  );
                  return null;
               }
            );
            mc.options.setCameraType(CameraType.FIRST_PERSON);
         }
      );
      s.waitFor("wait_open_building", ANY, 0.02F, 10.0F, mc -> allOpenAtLeast(mc, 3, 5L));
      s.capture("chest_05_open_building_all_rarities", ANY, 0.01F);
      s.action("log_open_building_ticks", ANY, 0.01F, (mc, log) -> log.log("open_building_ticks_after=" + minOpenTicks(mc)));
      s.waitFor("wait_open_burst", ANY, 0.02F, 15.0F, mc -> allOpenAtLeast(mc, 3, 15L));
      s.capture("chest_06_open_burst_all_rarities", ANY, 0.01F);
      s.action("log_open_burst_ticks", ANY, 0.01F, (mc, log) -> log.log("open_burst_ticks_after=" + minOpenTicks(mc)));
      s.waitFor("wait_open_hold", ANY, 0.05F, 15.0F, mc -> allOpenAtLeast(mc, 3, 41L));
      s.action(
         "verify_open_stays_open",
         ANY,
         0.05F,
         (mc, log) -> {
            int openCount = 0;
            int nonPickableCount = 0;
            if (mc.level != null) {
               for (Entity e : mc.level.entitiesForRendering()) {
                  if (e instanceof RewardChestEntity c) {
                     if (c.isOpen() && c.ticksInState() >= 20L) {
                        openCount++;
                     }

                     if (!c.isPickable() && !ClientWorldInteract.isInteractableEntity(mc.level, c)) {
                        nonPickableCount++;
                     }
                  }
               }
            }

            HageQa.result(
               log,
               "open_holds_after_one_second",
               openCount == 3 && nonPickableCount == 3,
               "openHeld=" + openCount + "/3 nonPickable=" + nonPickableCount + "/3 minTicks=" + minOpenTicks(mc)
            );
         }
      );
      s.capture("chest_07_open_hold_all_rarities", ANY, 0.05F);
      s.action("aim_common_burst_closeup", ANY, 0.05F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            this.clearChests();
            ServerLevel hage = HageQa.hage(p);
            int sy = surfaceY(hage, -171.0, -0.5);
            RewardChestEntity chest = RewardChestEntity.spawn(hage, new Vec3(-171.0, sy, -0.5), 0.0F, "common", null, false);
            if (chest != null) {
               this.spawned.add(chest);
            }

            tp(hage, p, new Vec3(-170.05, sy + 0.45, 2.35), new Vec3(-171.0, sy + 1.15, -0.5));
            return null;
         });
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.waitFor("settled_common_closeup", ANY, 0.1F, 15.0F, HageQa.settled(-170.05, 2.35, 2));
      s.action("trigger_open_common_closeup", ANY, 0.02F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            if (!this.spawned.isEmpty()) {
               this.spawned.get(0).triggerOpen();
            }

            return null;
         });
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.waitFor("wait_common_burst", ANY, 0.02F, 15.0F, mc -> countClientChests(mc) == 1 && singleOpenRarityAtLeast(mc, "common", 15L));
      s.capture("chest_08_open_burst_common_closeup", ANY, 0.01F);
      s.action("spawn_and_open_uncommon_closeup", ANY, 0.05F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            this.clearChests();
            ServerLevel hage = HageQa.hage(p);
            int sy = surfaceY(hage, -171.0, -0.5);
            RewardChestEntity chest = RewardChestEntity.spawn(hage, new Vec3(-171.0, sy, -0.5), 0.0F, "uncommon", null, false);
            if (chest != null) {
               this.spawned.add(chest);
               chest.triggerOpen();
            }

            return null;
         });
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.waitFor("wait_uncommon_burst", ANY, 0.02F, 15.0F, mc -> countClientChests(mc) == 1 && singleOpenRarityAtLeast(mc, "uncommon", 15L));
      s.capture("chest_09_open_burst_uncommon_closeup", ANY, 0.01F);
      s.action("spawn_and_open_rare_closeup", ANY, 0.05F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            this.clearChests();
            ServerLevel hage = HageQa.hage(p);
            int sy = surfaceY(hage, -171.0, -0.5);
            RewardChestEntity chest = RewardChestEntity.spawn(hage, new Vec3(-171.0, sy, -0.5), 0.0F, "rare", null, false);
            if (chest != null) {
               this.spawned.add(chest);
               chest.triggerOpen();
            }

            return null;
         });
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.waitFor("wait_rare_burst", ANY, 0.02F, 15.0F, mc -> countClientChests(mc) == 1 && singleOpenRarityAtLeast(mc, "rare", 15L));
      s.capture("chest_10_open_burst_rare_closeup", ANY, 0.01F);
      s.action("cleanup_and_restore", ANY, 0.05F, (mc, log) -> {
         try {
            this.restoreSoundCueListener();
            this.verifyAndWriteCueTimes(log);
            HageQa.onServer(mc, p -> {
               this.clearChests();
               p.setGameMode(GameType.CREATIVE);
               return null;
            });
         } finally {
            this.cleanup(mc);
         }
      });
   }

   @Override
   public void cleanup(Minecraft mc) {
      this.restoreSoundCueListener();
      if (this.renderDistanceSaved) {
         this.renderDistanceSaved = false;
         mc.options.renderDistance().set(this.savedRenderDistance);
         mc.options.broadcastOptions();
      }
   }

   private void restoreSoundCueListener() {
      if (this.soundCueListenerInstalled) {
         this.soundCueListenerInstalled = false;
         RewardChestEntity.setSoundCueListener(this.prevSoundCueListener);
         this.prevSoundCueListener = null;
      }
   }

   private void verifyAndWriteCueTimes(ClientAudit.Script log) {
      boolean hasLand = this.recordedCues.stream().anyMatch(c -> "world/reward_chest_land".equals(c.cueKey()) && c.tick() == 8L);
      boolean hasLatch = this.recordedCues.stream().anyMatch(c -> "world/reward_chest_open".equals(c.cueKey()) && c.tick() == 0L);
      boolean hasSwell = this.recordedCues.stream().anyMatch(c -> "world/reward_chest_swell".equals(c.cueKey()) && c.tick() == 5L);
      boolean hasCommon = this.recordedCues
         .stream()
         .anyMatch(c -> "world/reward_chest_burst_common".equals(c.cueKey()) && "common".equals(c.rarity()) && c.tick() == 15L);
      boolean hasUncommon = this.recordedCues
         .stream()
         .anyMatch(c -> "world/reward_chest_burst_uncommon".equals(c.cueKey()) && "uncommon".equals(c.rarity()) && c.tick() == 12L);
      boolean hasRare = this.recordedCues
         .stream()
         .anyMatch(c -> "world/reward_chest_burst_rare".equals(c.cueKey()) && "rare".equals(c.rarity()) && c.tick() == 14L);
      boolean allOnSchedule = !this.recordedCues.isEmpty() && this.recordedCues.stream().allMatch(c -> {
         String s0$ = c.cueKey();

         return switch (s0$) {
            case "world/reward_chest_land" -> c.tick() == 8L;
            case "world/reward_chest_open" -> c.tick() == 0L;
            case "world/reward_chest_swell" -> c.tick() == 5L;
            case "world/reward_chest_burst_common" -> c.tick() == 15L && "common".equals(RewardChestRules.openBurstRarityTier(c.rarity()));
            case "world/reward_chest_burst_uncommon" -> c.tick() == 12L && "uncommon".equals(RewardChestRules.openBurstRarityTier(c.rarity()));
            case "world/reward_chest_burst_rare" -> c.tick() == 14L && "rare".equals(RewardChestRules.openBurstRarityTier(c.rarity()));
            default -> false;
         };
      });
      JsonObject root = new JsonObject();
      root.addProperty("entityId", "blockclover:reward_chest");
      JsonObject milestones = new JsonObject();
      milestones.addProperty("spawnLandBeatSeconds", 0.4);
      milestones.addProperty("openLidPeakSeconds", 0.68);
      milestones.addProperty("openLidSettledSeconds", 1.0);
      milestones.addProperty("openBurstPeakSeconds", 0.8);
      milestones.addProperty("openHoldSettledSeconds", 1.58);
      root.add("milestonesSeconds", milestones);
      JsonArray fired = new JsonArray();

      for (RewardChestQaScenario.RecordedCue cue : this.recordedCues) {
         JsonObject row = new JsonObject();
         row.addProperty("cue", cue.cueKey());
         row.addProperty("rarity", cue.rarity());
         row.addProperty("tick", cue.tick());
         row.addProperty("seconds", cue.seconds());
         fired.add(row);
      }

      root.add("observedServerCues", fired);
      boolean wroteFile = false;
      Path outFile = log.output().resolve("reward_chest_cue_times.json");

      try {
         Files.createDirectories(outFile.getParent());
         Files.writeString(outFile, new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n", StandardCharsets.UTF_8);
         wroteFile = Files.isRegularFile(outFile);
      } catch (IOException var15) {
         log.log("Failed to write reward_chest_cue_times.json: " + var15.getMessage());
      }

      HageQa.result(
         log,
         "unreal_sfx_cues_timed_and_written",
         hasLand && hasLatch && hasSwell && hasCommon && hasUncommon && hasRare && allOnSchedule && wroteFile,
         String.format(
            "land=%s latch=%s swell=%s common=%s uncommon=%s rare=%s onSchedule=%s count=%d file=%s",
            hasLand,
            hasLatch,
            hasSwell,
            hasCommon,
            hasUncommon,
            hasRare,
            allOnSchedule,
            this.recordedCues.size(),
            outFile.getFileName()
         )
      );
   }

   private void clearChests() {
      for (RewardChestEntity c : this.spawned) {
         if (!c.isRemoved()) {
            c.discard();
         }
      }

      this.spawned.clear();
   }

   private static int countClientChests(Minecraft mc) {
      if (mc.level == null) {
         return 0;
      } else {
         int n = 0;

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RewardChestEntity) {
               n++;
            }
         }

         return n;
      }
   }

   private static boolean allOpenAtLeast(Minecraft mc, int expected, long minTicks) {
      if (mc.level == null) {
         return false;
      } else {
         int ready = 0;

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RewardChestEntity c && c.isOpen() && c.ticksInState() >= minTicks) {
               ready++;
            }
         }

         return ready >= expected;
      }
   }

   private static boolean singleOpenRarityAtLeast(Minecraft mc, String rarity, long minTicks) {
      if (mc.level == null) {
         return false;
      } else {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RewardChestEntity c && c.isOpen() && rarity.equals(c.rarity()) && c.ticksInState() >= minTicks) {
               return true;
            }
         }

         return false;
      }
   }

   private static long minOpenTicks(Minecraft mc) {
      if (mc.level == null) {
         return -1L;
      } else {
         long min = Long.MAX_VALUE;

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RewardChestEntity c && c.isOpen()) {
               min = Math.min(min, c.ticksInState());
            }
         }

         return min == Long.MAX_VALUE ? -1L : min;
      }
   }

   private static int surfaceY(ServerLevel level, double x, double z) {
      level.getChunkAt(BlockPos.containing(x, 72.0, z));
      return level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(x), (int)Math.floor(z));
   }

   private static void tp(ServerLevel level, ServerPlayer p, Vec3 pos, Vec3 lookAt) {
      level.getChunkAt(BlockPos.containing(pos));
      level.getChunkAt(BlockPos.containing(lookAt));
      p.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), p.getYRot(), p.getXRot(), false);
      p.lookAt(Anchor.EYES, lookAt);
   }

   private static void dismissOverlays(Minecraft mc) {
      RoadQuestScenario.closeChapterCards(mc);
      if (UnlockMoment.active()) {
         try {
            ClientAudit.Script.tapKey(mc, 257);
         } catch (ReflectiveOperationException var2) {
         }
      }
   }

   private record RecordedCue(String cueKey, String rarity, long tick, double seconds) {
   }
}
