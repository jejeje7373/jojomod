package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.FighterPoses;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.Strike;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.npc.CloverFighter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class TempleKeeperCycleScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 STAGE = new Vec3(610.5, -60.0, 610.5);
   private final List<Entity> spawned = new ArrayList<>();
   private Mob keeper;
   private Mob opponent;
   private volatile int keeperId = -1;
   private volatile int phase = 0;
   private final Set<String> idleClips = Collections.synchronizedSet(new LinkedHashSet<>());
   private final Set<String> combatClips = Collections.synchronizedSet(new LinkedHashSet<>());
   private final Set<String> muralClips = Collections.synchronizedSet(new LinkedHashSet<>());
   private final Set<String> phase2Sources = Collections.synchronizedSet(new LinkedHashSet<>());
   private final Set<String> phase2Clips = Collections.synchronizedSet(new LinkedHashSet<>());
   private final Set<String> backIdleClips = Collections.synchronizedSet(new LinkedHashSet<>());
   private final AtomicBoolean idleSheathedOk = new AtomicBoolean();
   private final AtomicBoolean combatDrawnOk = new AtomicBoolean();
   private final AtomicBoolean muralSheathedOk = new AtomicBoolean();
   private final AtomicBoolean muralRedrawnOk = new AtomicBoolean();
   private final AtomicBoolean backTransitionSeen = new AtomicBoolean();
   private final AtomicBoolean backIdleSheathedOk = new AtomicBoolean();
   private final AtomicInteger greatbladeDraws = new AtomicInteger();
   private final AtomicInteger muralGreatbladeDraws = new AtomicInteger();
   private final AtomicReference<String> lastSource = new AtomicReference<>("");
   private long lastFrameTick = Long.MIN_VALUE;
   private ServerLevel previous;
   private Vec3 saved;
   private GameType mode;
   private Difficulty savedDifficulty = Difficulty.NORMAL;

   @Override
   public String description() {
      return "Temple Keeper full idle -> combat -> mural_wakes -> back-to-idle sword-hold and back-sheathe cycle";
   }

   @Override
   public long timeoutSeconds() {
      return 120L;
   }

   @Override
   public void cleanup(Minecraft mc) {
      CharacterRenderer.observeAvatarDraws(null);
      CharacterRenderer.observeFighterWeapons(null);
      FighterPoses.setTraceListener(null);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("stage", GAME, 0.5F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.installObservers();
         HageQa.onServer(mc, p -> {
            this.previous = p.level();
            this.saved = p.position();
            this.mode = p.gameMode();
            MinecraftServer server = p.level().getServer();
            this.savedDifficulty = server.getWorldData().getDifficulty();
            server.setDifficulty(Difficulty.NORMAL, true);
            p.setGameMode(GameType.CREATIVE);
            ServerLevel overworld = server.overworld();

            for (int dx = -8; dx <= 8; dx++) {
               for (int dz = -8; dz <= 8; dz++) {
                  if (Math.abs(dx) == 8 || Math.abs(dz) == 8) {
                     overworld.setBlockAndUpdate(BlockPos.containing(STAGE).offset(dx, 0, dz), Blocks.OAK_FENCE.defaultBlockState());
                  }
               }
            }

            p.teleportTo(overworld, STAGE.x, STAGE.y, STAGE.z - 5.2, Set.of(), 0.0F, 8.0F, true);
            return null;
         });
      });
      s.waitFor(
         "stage_loaded",
         GAME,
         0.0F,
         20.0F,
         mc -> mc.player != null && Math.abs(mc.player.getX() - STAGE.x) < 2.0 && mc.level.isLoaded(mc.player.blockPosition().offset(0, 0, 6))
      );
      s.action("spawn_idle_keeper", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.tidy();
         this.phase = 0;
         this.keeper = this.spawnFighter(p, "temple_keeper", STAGE, 180.0F, true);
         this.keeperId = this.keeper.getId();
         p.teleportTo(p.level(), STAGE.x, STAGE.y, STAGE.z - 5.2, Set.of(), 0.0F, 8.0F, true);
         return null;
      }));
      s.waitFor("idle_sheathed_observed", GAME, 0.0F, 12.0F, mc -> this.idleSheathedOk.get() && this.greatbladeDraws.get() >= 5);
      s.capture("01_idle_sheathed", GAME, 0.1F);
      s.action("engage_combat", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.phase = 1;
         this.opponent = this.spawnFighter(p, "road_bandit", STAGE.add(2.0, 0.0, 0.0), 90.0F, false);
         this.opponent.setNoAi(true);
         return null;
      }));
      s.waitFor("combat_drawn_observed", GAME, 0.0F, 15.0F, mc -> {
         this.keepOpponentAlive(mc);
         return this.combatDrawnOk.get();
      });
      s.capture("02_combat_drawn", GAME, 0.1F);
      s.action("trigger_mural_wakes", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.phase = 2;
         float drop = Math.max(1.0F, this.keeper.getHealth() - this.keeper.getMaxHealth() * 0.42F);
         Combat.strike(this.opponent, this.keeper, Strike.hand(drop, 1, 0.0));
         if (this.keeper.getHealth() >= this.keeper.getMaxHealth() * 0.49F) {
            this.keeper.setHealth(this.keeper.getMaxHealth() * 0.44F);
         }

         return null;
      }));
      s.waitFor("mural_wakes_sheathed", GAME, 0.0F, 25.0F, mc -> {
         this.keepOpponentAlive(mc);
         this.frameKeeper(mc);
         return this.muralSheathedOk.get();
      });
      s.capture("03_mural_wakes_sheathed", GAME, 0.05F);
      s.waitFor("mural_wakes_redrawn", GAME, 0.0F, 15.0F, mc -> {
         this.keepOpponentAlive(mc);
         this.frameKeeper(mc);
         return this.muralRedrawnOk.get();
      });
      s.capture("04_mural_wakes_redrawn", GAME, 0.05F);
      s.action("end_combat", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.phase = 3;
         if (this.opponent != null) {
            this.opponent.discard();
            this.spawned.remove(this.opponent);
            this.opponent = null;
         }

         return null;
      }));
      s.waitFor("back_to_idle_observed", GAME, 0.0F, 20.0F, mc -> {
         this.frameKeeper(mc);
         return this.backIdleSheathedOk.get();
      });
      s.capture("05_back_to_idle_sheathed", GAME, 0.1F);
      s.action(
         "verify_and_restore",
         GAME,
         0.0F,
         (mc, audit) -> {
            String history = HageQa.onServer(
               mc, p -> this.keeper instanceof CloverFighter cf && cf.brain() instanceof McBrain b ? b.kit().history().toString() : "no_brain"
            );
            audit.log("phase2Sources=" + this.phase2Sources + " phase2Clips=" + this.phase2Clips);
            audit.log("keeperHistory=" + history);
            Set<String> swordErrors = CloverUnrealMove.loggedSwordErrors();
            HageQa.result(audit, "live_render_non_strict", !CloverUnrealMove.strictSwordHold(), "strictSwordHold=" + CloverUnrealMove.strictSwordHold());
            HageQa.result(
               audit,
               "idle_sheathed",
               this.idleSheathedOk.get() && this.idleClips.contains("ue_great_sword_s2_idle"),
               "clips=" + this.idleClips + ", greatbladeDraws=" + this.greatbladeDraws.get()
            );
            HageQa.result(audit, "combat_drawn", this.combatDrawnOk.get(), "clips=" + this.combatClips);
            HageQa.result(
               audit,
               "mural_wakes_sheathe_and_redraw",
               this.muralSheathedOk.get() && this.muralRedrawnOk.get() && this.muralGreatbladeDraws.get() > 0,
               "clips="
                  + this.muralClips
                  + ", muralGreatbladeDraws="
                  + this.muralGreatbladeDraws.get()
                  + ", phase2Sources="
                  + this.phase2Sources
                  + ", phase2Clips="
                  + this.phase2Clips
            );
            HageQa.result(
               audit,
               "back_to_idle_sheathed",
               this.backIdleSheathedOk.get() && this.backIdleClips.contains("ue_great_sword_s2_idle"),
               "transitionSeen=" + this.backTransitionSeen.get() + ", clips=" + this.backIdleClips
            );
            HageQa.result(audit, "zero_sword_fallback_errors", swordErrors.isEmpty(), "errors=" + swordErrors);
            this.cleanup(mc);
            HageQa.onServer(mc, p -> {
               this.tidy();
               ServerLevel overworld = p.level().getServer().overworld();

               for (int dx = -8; dx <= 8; dx++) {
                  for (int dz = -8; dz <= 8; dz++) {
                     if (Math.abs(dx) == 8 || Math.abs(dz) == 8) {
                        overworld.setBlockAndUpdate(BlockPos.containing(STAGE).offset(dx, 0, dz), Blocks.AIR.defaultBlockState());
                     }
                  }
               }

               p.teleportTo(this.previous, this.saved.x, this.saved.y, this.saved.z, Set.of(), 0.0F, 0.0F, true);
               p.setGameMode(this.mode);
               p.level().getServer().setDifficulty(this.savedDifficulty, true);
               return null;
            });
         }
      );
      s.done(GAME, 0.2F);
   }

   private void installObservers() {
      FighterPoses.setTraceListener(sample -> {
         if (sample.entityId() == this.keeperId) {
            this.lastSource.set(sample.source());
            if (this.phase == 2) {
               this.phase2Sources.add(sample.source() + ":" + sample.clip());
            }
         }
      });
      CharacterRenderer.observeFighterWeapons((entityId, propId) -> {
         if (entityId == this.keeperId && "greatblade".equals(propId)) {
            this.greatbladeDraws.incrementAndGet();
            if (this.phase == 2 && this.lastSource.get().startsWith("mural_wakes@")) {
               this.muralGreatbladeDraws.incrementAndGet();
            }
         }
      });
      CharacterRenderer.observeAvatarDraws((entityId, gameTick, bodyYaw, clip, pose, partialTick, feet) -> {
         if (entityId == this.keeperId && clip != null && pose != null) {
            float hold = pose.weaponHoldWeight();
            boolean track = pose.hasWeaponTrack();
            int currentPhase = this.phase;
            if (currentPhase == 0) {
               this.idleClips.add(clip);
               if ("ue_great_sword_s2_idle".equals(clip) && track && hold <= 0.01F) {
                  this.idleSheathedOk.set(true);
               }
            } else if (currentPhase == 1) {
               this.combatClips.add(clip);
               if (track && hold >= 0.95F && (clip.contains("combat") || clip.contains("attack") || clip.contains("combo"))) {
                  this.combatDrawnOk.set(true);
               }
            } else if (currentPhase == 2) {
               this.phase2Clips.add(clip);
               if (this.lastSource.get().startsWith("mural_wakes@")) {
                  this.muralClips.add(clip);
                  if ("ue_great_sword_s2_idle_combat_to_idle".equals(clip) && track && hold <= 0.05F) {
                     this.muralSheathedOk.set(true);
                  }

                  if ("ue_great_sword_s2_idle_to_idle_combat".equals(clip) && track && hold >= 0.95F) {
                     this.muralRedrawnOk.set(true);
                  }
               }
            } else if (currentPhase == 3) {
               this.backIdleClips.add(clip);
               if (clip.contains("_combat_to_") && track) {
                  this.backTransitionSeen.set(true);
               }

               if ("ue_great_sword_s2_idle".equals(clip) && track && hold <= 0.01F) {
                  this.backIdleSheathedOk.set(true);
               }
            }
         }
      });
   }

   private void keepOpponentAlive(Minecraft mc) {
      try {
         HageQa.onServer(mc, p -> {
            if (this.opponent != null && this.opponent.isAlive() && this.opponent.getHealth() < this.opponent.getMaxHealth() * 0.6F) {
               this.opponent.setHealth(this.opponent.getMaxHealth());
            }

            return null;
         });
      } catch (Exception var3) {
      }
   }

   private void frameKeeper(Minecraft mc) {
      if (mc.level != null) {
         long now = mc.level.getGameTime();
         if (now - this.lastFrameTick >= 5L) {
            this.lastFrameTick = now;

            try {
               HageQa.onServer(mc, p -> {
                  if (this.keeper != null && this.keeper.isAlive()) {
                     Vec3 pos = this.keeper.position();
                     Vec3 desired = new Vec3(pos.x, pos.y, pos.z - 5.2);
                     if (p.position().distanceToSqr(desired) > 0.5) {
                        p.teleportTo(p.level(), desired.x, desired.y, desired.z, Set.of(), 0.0F, 8.0F, true);
                     }
                  }

                  return null;
               });
            } catch (Exception var5) {
            }
         }
      }
   }

   private Mob spawnFighter(ServerPlayer p, String kit, Vec3 pos, float yaw, boolean active) {
      Mob mob = FighterKits.spawn(p.level(), kit, pos, yaw);
      if (mob != null && FighterKits.attach(mob, kit, 13, p.getUUID(), "", null, false)) {
         this.spawned.add(mob);
         mob.setNoAi(!active);
         return mob;
      } else {
         throw new IllegalStateException("Could not spawn " + kit);
      }
   }

   private void tidy() {
      this.spawned.forEach(Entity::discard);
      this.spawned.clear();
      this.keeper = null;
      this.opponent = null;
      this.keeperId = -1;
   }
}
