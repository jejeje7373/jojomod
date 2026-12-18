package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.combat.Binds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.spell.TomeBindingRules;
import com.blockclover.relic.spell.TomeConfinementRules;
import com.blockclover.relic.spell.TomePowersServer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RelicTomeCastScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int HOME_X = 1410;
   private static final int HOME_Z = -1288;
   private final List<Mob> spawned = new ArrayList<>();
   private Mob targetA;
   private Mob targetB;
   private Mob edgeTarget;
   private Mob wallTarget;
   private Mob armouredTarget;
   private Vec3 aimSpot = Vec3.ZERO;
   private final int[] aimStreak = new int[]{0};
   private int arenaY;
   private long castStart = Long.MIN_VALUE;
   private long confineHoldEnd = Long.MIN_VALUE;
   private int sentBefore;
   private int standingBeforeBreak;
   private double targetBStartDist;
   private double wallTargetStartX;
   private final List<Double> targetBDragDists = new ArrayList<>();
   private final List<Long> targetBDragTicks = new ArrayList<>();
   private boolean wallTargetNudged;
   private float armouredStartHp;
   private float shooterStartHp;
   private long soundCuesBefore;

   @Override
   public String description() {
      return "Tome powers end-to-end via V key: Confinement walls/gap/break, Binding drag/root/armour-resist/immunity, Reversal catch/press-release/pulse, switch gate";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   private static RelicTomeCastScenario.Probe probe(Minecraft mc) {
      try {
         return HageQa.onServer(
            mc,
            p -> {
               long now = p.level().getServer().overworld().getGameTime();
               CloverCastService.Running running = CloverCastService.casting(p);
               RelicState st = RelicService.get(p);
               return new RelicTomeCastScenario.Probe(
                  st.isReady(Slot.TOME, now),
                  now,
                  running == null ? null : running.slot(),
                  running == null ? Long.MIN_VALUE : running.startTick(),
                  st.equippedTome()
               );
            }
         );
      } catch (Exception var2) {
         throw new IllegalStateException(var2);
      }
   }

   private void pressV(ClientAudit.Script s, String name, float at) {
      s.action(name, GAME, at, (mc, audit) -> {
         this.sentBefore = RelicKeys.sent();
         ClientAudit.Script.tapKey(mc, RelicKeys.TOME);
      });
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.5F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 0.5F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("alive", GAME, 0.3F, 20.0F, mc -> mc.player.isAlive() && mc.gui.screen() == null);
      int[] n = new int[]{0};

      for (String c : new String[]{
         "tick unfreeze",
         "time set noon",
         "weather clear",
         "gamerule advance_time false",
         "gamemode adventure @p",
         "clear @p",
         "effect give @p minecraft:resistance 600 4 true"
      }) {
         s.command("stage_" + n[0]++, GAME, 0.3F, c);
      }

      s.action(
         "stage_confinement",
         GAME,
         0.4F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               TomePowersServer.clear();
               ServerLevel level = p.level().getServer().overworld();
               this.arenaY = level.getChunk(88, -81).getHeight(Types.MOTION_BLOCKING, 1410, -1288) + 1;

               for (int x = 1398; x <= 1422; x++) {
                  for (int z = -1294; z <= -1268; z++) {
                     for (int dy = -4; dy <= -1; dy++) {
                        level.setBlockAndUpdate(
                           new BlockPos(x, this.arenaY + dy, z), dy == -1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState()
                        );
                     }

                     for (int h = 0; h < 7; h++) {
                        level.setBlockAndUpdate(new BlockPos(x, this.arenaY + h, z), Blocks.AIR.defaultBlockState());
                     }
                  }
               }

               for (int x = 1407; x <= 1413; x++) {
                  for (int z = -1276; z <= -1274; z++) {
                     level.setBlockAndUpdate(new BlockPos(x, this.arenaY, z), Blocks.GRASS_BLOCK.defaultBlockState());
                  }
               }

               for (int x = 1413; x <= 1416; x++) {
                  for (int z = -1282; z <= -1277; z++) {
                     level.setBlockAndUpdate(new BlockPos(x, this.arenaY + 3, z), Blocks.STONE_BRICKS.defaultBlockState());
                  }
               }

               for (int h = 0; h < 3; h++) {
                  level.setBlockAndUpdate(new BlockPos(1416, this.arenaY + h, -1282), Blocks.STONE_BRICKS.defaultBlockState());
                  level.setBlockAndUpdate(new BlockPos(1416, this.arenaY + h, -1277), Blocks.STONE_BRICKS.defaultBlockState());
               }

               for (int x = 1405; x <= 1407; x++) {
                  for (int z = -1282; z <= -1277; z++) {
                     for (int dy = -3; dy <= -1; dy++) {
                        level.setBlockAndUpdate(new BlockPos(x, this.arenaY + dy, z), Blocks.AIR.defaultBlockState());
                     }
                  }
               }

               p.teleportTo(level, 1410.5, this.arenaY, -1287.5, Set.of(), 0.0F, 14.0F, true);
               p.setDeltaMovement(Vec3.ZERO);
               p.resetFallDistance();
               p.setHealth(p.getMaxHealth());
               this.targetA = this.spawnHusk(p, 1410.5, this.arenaY, -1279.5);
               this.edgeTarget = this.spawnHusk(p, 1410.5, this.arenaY, -1284.0);
               this.aimSpot = new Vec3(1410.5, this.arenaY + 0.9, -1279.5);
               this.soundCuesBefore = CloverMoveSounds.timedCueCount();
               RelicState state = RelicState.EMPTY
                  .grantTome("tome_confinement")
                  .grantTome("tome_binding")
                  .grantTome("tome_reversal")
                  .equip(Slot.TOME, "tome_confinement");
               RelicService.set(p, state);
               return null;
            }
         )
      );
      s.action("shoulder", GAME, 0.0F, (mc, a) -> {
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      s.waitFor("client_confine_ready", GAME, 0.2F, 10.0F, mc -> "tome_confinement".equals(RelicClientState.equippedTome()) && mc.player.onGround());
      s.waitFor("aim_confine", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimSpot, this.aimStreak));
      this.pressV(s, "press_v_confinement", 0.3F);
      s.waitForTicks("confine_started", GAME, 0.0F, 20, 5.0F, mc -> {
         RelicTomeCastScenario.Probe pr = probe(mc);
         if (pr.casting() != Slot.TOME) {
            return false;
         } else {
            this.castStart = pr.start();
            return true;
         }
      });
      s.check("confine_key_sent", GAME, 0.0F, mc -> RelicKeys.sent() == this.sentBefore + 1);
      s.waitForTicks(
         "confine_risen",
         GAME,
         0.0F,
         40,
         6.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc, p -> TomePowersServer.standingSegments(p.getUUID()) >= 4 && p.level().getServer().overworld().getGameTime() - this.castStart >= 27L
               );
            } catch (Exception var3) {
               throw new IllegalStateException(var3);
            }
         }
      );
      s.check(
         "confine_terrain_ceiling_drop_never_stuck",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     ServerLevel level = p.level().getServer().overworld();
                     long now = level.getGameTime();
                     boolean cooling = !RelicService.get(p).isReady(Slot.TOME, now);
                     int up = TomePowersServer.standingSegments(p.getUUID());
                     int gaps = TomePowersServer.gapSegments(p.getUUID());
                     int ceilingGaps = TomePowersServer.gapSegments(p.getUUID(), TomeConfinementRules.GapReason.TERRAIN);
                     int dropGaps = TomePowersServer.gapSegments(p.getUUID(), TomeConfinementRules.GapReason.DROP);
                     double[] ys = TomePowersServer.standingSegmentElevations(p.getUUID());
                     boolean hasStepTower = false;

                     for (double y : ys) {
                        if (Math.abs(y - (this.arenaY + 1.0)) < 0.15) {
                           hasStepTower = true;
                        }
                     }

                     boolean targetClear = level.noCollision(this.targetA) && level.noCollision(this.edgeTarget);
                     long sounds = CloverMoveSounds.timedCueCount() - this.soundCuesBefore;
                     TomePowersServer.ArenaSnapshot snap = TomePowersServer.activeConfinementOf(p.getUUID());
                     this.confineHoldEnd = snap != null ? snap.holdEnd() : Long.MIN_VALUE;
                     this.standingBeforeBreak = up;
                     s.log(
                        String.format(
                           Locale.ROOT,
                           "Confinement risen: up=%d gaps=%d(terrain=%d drop=%d) stepTower=%s clear=%s sounds=%d holdEnd=%d",
                           up,
                           gaps,
                           ceilingGaps,
                           dropGaps,
                           hasStepTower,
                           targetClear,
                           sounds,
                           this.confineHoldEnd
                        )
                     );
                     return cooling && up >= 4 && ceilingGaps >= 1 && dropGaps >= 1 && hasStepTower && targetClear && sounds >= 5L && snap != null;
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      s.capture("confinement_up", GAME, 0.0F);
      s.waitForTicks("confine_caster_freed", GAME, 0.0F, 20, 5.0F, mc -> probe(mc).casting() == null);
      s.check(
         "confine_break_and_refuse_second",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     TomePowersServer.ArenaSnapshot snap = TomePowersServer.activeConfinementOf(p.getUUID());
                     if (snap == null) {
                        return false;
                     } else {
                        RelicService.set(p, RelicService.get(p).startCooldown(Slot.TOME, p.level().getServer().overworld().getGameTime(), 0));
                        boolean secondRefused = !CloverCastService.tryCastRelic(p, Slot.TOME, "tome_confinement");
                        Vec3 from = p.getEyePosition();
                        Vec3 to = snap.centre().add(0.0, 1.2, 0.0);
                        TomePowersServer.WallContact hit1 = TomePowersServer.hitWallOnLine(p, from, to, 0.25, 12.0);
                        TomePowersServer.WallContact hit2 = TomePowersServer.hitWallOnLine(p, from, to, 0.25, 12.0);
                        int upAfter = TomePowersServer.standingSegments(p.getUUID());
                        s.log(
                           String.format(
                              Locale.ROOT,
                              "Confinement break: secondRefused=%s broke=%s up=%d->%d",
                              secondRefused,
                              hit2 != null && hit2.broke(),
                              this.standingBeforeBreak,
                              upAfter
                           )
                        );
                        return secondRefused && hit1 != null && !hit1.broke() && hit2 != null && hit2.broke() && upAfter == this.standingBeforeBreak - 1;
                     }
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      s.waitForTicks("confine_hold_expired", GAME, 0.0F, 120, 15.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> p.level().getServer().overworld().getGameTime() >= this.confineHoldEnd + 2L);
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.check(
         "confine_released_on_hold_end",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     boolean standing = TomePowersServer.hasStandingConfinement(p.getUUID());
                     int up = TomePowersServer.standingSegments(p.getUUID());
                     boolean blocked = TomePowersServer.blocksLine(p, p.getEyePosition(), this.aimSpot);
                     s.log(
                        String.format(
                           Locale.ROOT,
                           "Confinement post-hold: standing=%s up=%d blocked=%s fading=%s",
                           standing,
                           up,
                           blocked,
                           TomePowersServer.isConfinementFading(p.getUUID())
                        )
                     );
                     TomePowersServer.forget(p);
                     return !standing && up == 0 && !blocked;
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      s.action(
         "stage_binding",
         GAME,
         0.3F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               this.clearSpawned();
               TomePowersServer.clear();
               this.targetBDragDists.clear();
               this.targetBDragTicks.clear();
               this.wallTargetNudged = false;
               ServerLevel level = p.level().getServer().overworld();

               for (int x = 1398; x <= 1422; x++) {
                  for (int z = -1294; z <= -1268; z++) {
                     for (int dy = -3; dy <= -1; dy++) {
                        level.setBlockAndUpdate(
                           new BlockPos(x, this.arenaY + dy, z), dy == -1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState()
                        );
                     }

                     for (int h = 0; h < 6; h++) {
                        level.setBlockAndUpdate(new BlockPos(x, this.arenaY + h, z), Blocks.AIR.defaultBlockState());
                     }
                  }
               }

               for (int z = -1283; z <= -1282; z++) {
                  level.setBlockAndUpdate(new BlockPos(1408, this.arenaY, z), Blocks.STONE_BRICKS.defaultBlockState());
                  level.setBlockAndUpdate(new BlockPos(1408, this.arenaY + 1, z), Blocks.STONE_BRICKS.defaultBlockState());
               }

               p.teleportTo(level, 1410.5, this.arenaY, -1287.5, Set.of(), 0.0F, 14.0F, true);
               long now = level.getGameTime();
               this.targetA = this.spawnHusk(p, 1410.5, this.arenaY, -1280.5);
               this.targetB = this.spawnHusk(p, 1410.5, this.arenaY, -1276.2);
               this.wallTarget = this.spawnHusk(p, 1406.2, this.arenaY, -1280.55);
               this.armouredTarget = this.spawnHusk(p, 1412.5, this.arenaY, -1278.5);
               HitStun.hyperArmour(this.armouredTarget, now + 240L);
               this.targetBStartDist = Math.hypot(this.targetB.getX() - this.targetA.getX(), this.targetB.getZ() - this.targetA.getZ());
               this.wallTargetStartX = this.wallTarget.getX();
               this.armouredStartHp = this.armouredTarget.getHealth();
               this.soundCuesBefore = CloverMoveSounds.timedCueCount();
               this.aimSpot = new Vec3(1410.5, this.arenaY + 0.9, -1280.5);
               this.aimStreak[0] = 0;
               RelicService.set(p, RelicService.get(p).equip(Slot.TOME, "tome_binding").startCooldown(Slot.TOME, now, 0));
               return null;
            }
         )
      );
      s.waitFor("client_binding_ready", GAME, 0.2F, 10.0F, mc -> "tome_binding".equals(RelicClientState.equippedTome()) && probe(mc).ready());
      s.waitFor("aim_binding", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimSpot, this.aimStreak));
      this.pressV(s, "press_v_binding", 0.3F);
      s.waitForTicks("binding_started", GAME, 0.0F, 20, 5.0F, mc -> {
         RelicTomeCastScenario.Probe pr = probe(mc);
         if (pr.casting() != Slot.TOME) {
            return false;
         } else {
            this.castStart = pr.start();
            return true;
         }
      });
      s.waitForTicks("binding_mid_drag", GAME, 0.0F, 50, 8.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               long now = p.level().getServer().overworld().getGameTime();
               long age = now - this.castStart;
               if (!this.wallTargetNudged && age >= 24L && this.wallTarget != null) {
                  this.wallTargetNudged = true;
                  this.wallTarget.setPos(this.wallTarget.getX(), this.wallTarget.getY(), -1281.15);
               }

               if (this.targetB != null && TomePowersServer.isBoundByTome(this.targetB.getUUID())) {
                  double d = Math.hypot(this.targetB.getX() - this.aimSpot.x, this.targetB.getZ() - this.aimSpot.z);
                  if (this.targetBDragTicks.isEmpty() || this.targetBDragTicks.getLast() != now) {
                     this.targetBDragDists.add(d);
                     this.targetBDragTicks.add(now);
                  }
               }

               return age >= 32L && this.targetB != null && TomePowersServer.isBoundByTome(this.targetB.getUUID());
            });
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.capture("binding_drag", GAME, 0.0F);
      s.waitForTicks("binding_rooted", GAME, 0.0F, 40, 8.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> {
               long now = p.level().getServer().overworld().getGameTime();
               if (this.targetB != null && TomePowersServer.isBoundByTome(this.targetB.getUUID())) {
                  double d = Math.hypot(this.targetB.getX() - this.aimSpot.x, this.targetB.getZ() - this.aimSpot.z);
                  if (this.targetBDragTicks.isEmpty() || this.targetBDragTicks.getLast() != now) {
                     this.targetBDragDists.add(d);
                     this.targetBDragTicks.add(now);
                  }
               }

               return this.targetB != null && TomePowersServer.isBoundByTome(this.targetB.getUUID()) && now - this.castStart >= 43L;
            });
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.check(
         "binding_smooth_drag_wall_stop_armour_resist",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     ServerLevel level = p.level().getServer().overworld();
                     double endDist = Math.hypot(this.targetB.getX() - this.aimSpot.x, this.targetB.getZ() - this.aimSpot.z);
                     boolean dragged = endDist < this.targetBStartDist - 1.5;
                     boolean smooth = this.targetBDragDists.size() >= 3;
                     double maxPerTick = 0.0;

                     for (int i = 1; i < this.targetBDragDists.size(); i++) {
                        long dt = Math.max(1L, this.targetBDragTicks.get(i) - this.targetBDragTicks.get(i - 1));
                        double step = (this.targetBDragDists.get(i - 1) - this.targetBDragDists.get(i)) / dt;
                        if (step < -0.05) {
                           smooth = false;
                        }

                        maxPerTick = Math.max(maxPerTick, step);
                     }

                     if (maxPerTick > 0.55) {
                        smooth = false;
                     }

                     double wallPulled = this.wallTarget.getX() - this.wallTargetStartX;
                     boolean stoppedBeforeWall = this.wallTarget.getX() <= 1407.85
                        && wallPulled >= 0.8
                        && level.noCollision(this.wallTarget)
                        && TomePowersServer.lastDragStop(p.getUUID(), this.wallTarget.getUUID()) == TomeBindingRules.DragStopReason.TERRAIN;
                     boolean targetAHurt = this.targetA.getHealth() < 98.0F;
                     boolean armouredHurt = this.armouredTarget.getHealth() < this.armouredStartHp;
                     boolean armouredResisted = !TomePowersServer.isBoundByTome(this.armouredTarget.getUUID());
                     long sounds = CloverMoveSounds.timedCueCount() - this.soundCuesBefore;
                     s.log(
                        String.format(
                           Locale.ROOT,
                           "Binding: targetB %.2f->%.2f (samples=%d maxPerTick=%.2f smooth=%s) wallX=%.2f->%.2f wallHp=%.1f stop=%s clear=%s sounds=%d armoured=%.1f->%.1f dbg=%s",
                           this.targetBStartDist,
                           endDist,
                           this.targetBDragDists.size(),
                           maxPerTick,
                           smooth,
                           this.wallTargetStartX,
                           this.wallTarget.getX(),
                           this.wallTarget.getHealth(),
                           TomePowersServer.lastDragStop(p.getUUID(), this.wallTarget.getUUID()),
                           level.noCollision(this.wallTarget),
                           sounds,
                           this.armouredStartHp,
                           this.armouredTarget.getHealth(),
                           TomePowersServer.bindingDebug(p.getUUID())
                        )
                     );
                     return dragged && smooth && stoppedBeforeWall && targetAHurt && armouredHurt && armouredResisted && sounds >= 5L;
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      s.capture("binding_rooted", GAME, 0.0F);
      s.waitForTicks(
         "binding_immunity_granted",
         GAME,
         0.0F,
         65,
         8.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc, p -> this.targetB != null && !TomePowersServer.isBoundByTome(this.targetB.getUUID()) && Binds.isBindImmune(this.targetB)
               );
            } catch (Exception var3) {
               throw new IllegalStateException(var3);
            }
         }
      );
      s.action("stage_reversal", GAME, 0.3F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.clearSpawned();
         TomePowersServer.clear();
         ServerLevel level = p.level().getServer().overworld();

         for (int z = -1283; z <= -1278; z++) {
            level.setBlockAndUpdate(new BlockPos(1408, this.arenaY, z), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(1408, this.arenaY + 1, z), Blocks.AIR.defaultBlockState());
         }

         p.teleportTo(level, 1410.5, this.arenaY, -1287.5, Set.of(), 0.0F, 10.0F, true);
         long now = level.getGameTime();
         this.targetA = this.spawnHusk(p, 1410.5, this.arenaY, -1279.5);
         this.targetB = this.spawnHusk(p, 1408.5, this.arenaY, -1279.5);
         this.shooterStartHp = this.targetA.getHealth();
         this.soundCuesBefore = CloverMoveSounds.timedCueCount();
         this.aimSpot = new Vec3(1410.5, this.arenaY + 1.1, -1279.5);
         this.aimStreak[0] = 0;
         RelicService.set(p, RelicService.get(p).equip(Slot.TOME, "tome_reversal").startCooldown(Slot.TOME, now, 0));
         return null;
      }));
      s.waitFor("client_reversal_ready", GAME, 0.2F, 10.0F, mc -> "tome_reversal".equals(RelicClientState.equippedTome()) && probe(mc).ready());
      s.waitFor("aim_reversal", GAME, 0.0F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimSpot, this.aimStreak));
      this.pressV(s, "press_v_reversal_open", 0.3F);
      s.waitForTicks("reversal_started", GAME, 0.0F, 20, 5.0F, mc -> {
         RelicTomeCastScenario.Probe pr = probe(mc);
         if (pr.casting() != Slot.TOME) {
            return false;
         } else {
            this.castStart = pr.start();
            return true;
         }
      });
      s.waitForTicks("reversal_window_open", GAME, 0.0F, 40, 6.0F, mc -> mc.level.getGameTime() - this.castStart >= 23L);
      s.action("fire_hostile_spells", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.shooterStartHp = this.targetA.getHealth();
         boolean firedA = CloverCastService.tryCastNpc(this.targetA, "hage_three_leaf_mana_bolt", () -> p.getEyePosition());
         boolean firedB = CloverCastService.tryCastNpc(this.targetB, "hage_three_leaf_mana_bolt", () -> p.getEyePosition());
         if (!firedA) {
            a.fail("targetA failed to cast hostile hage_three_leaf_mana_bolt");
         }

         if (!firedB) {
            a.fail("targetB failed to cast hostile hage_three_leaf_mana_bolt");
         }

         return null;
      }));
      s.waitForTicks("reversal_caught_missile", GAME, 0.0F, 30, 6.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> TomePowersServer.heldCount(p.getUUID()) >= 2);
         } catch (Exception var2x) {
            throw new IllegalStateException(var2x);
         }
      });
      s.capture("reversal_holding", GAME, 0.0F);
      s.action("reversal_to_fp", GAME, 0.0F, (mc, a) -> {
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.capture("reversal_first_person", GAME, 0.05F);
      s.action("reversal_back_shoulder", GAME, 0.0F, (mc, a) -> {
         CloverTaskCamera.setQaAllowFirstPerson(false);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.aimStreak[0] = 0;
      });
      s.waitFor("reaim_reversal", GAME, 0.0F, 3.0F, mc -> ShoulderAimScenario.aimAt(mc, this.aimSpot, this.aimStreak));
      this.pressV(s, "press_v_reversal_release", 0.05F);
      s.waitForTicks("reversal_released_early", GAME, 0.0F, 20, 5.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> TomePowersServer.lastReleaseCount(p.getUUID()) >= 1 && CloverCastService.casting(p) == null);
         } catch (Exception var2x) {
            throw new IllegalStateException(var2x);
         }
      });
      s.capture("reversal_release_burst", GAME, 0.1F);
      s.waitForTicks("reversal_returned_hit_shooter", GAME, 0.0F, 40, 6.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> this.targetA != null && this.targetA.getHealth() < this.shooterStartHp - 0.5F);
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.check(
         "reversal_sounds_played",
         GAME,
         0.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     long played = CloverMoveSounds.timedCueCount() - this.soundCuesBefore;
                     s.log(
                        String.format(
                           Locale.ROOT,
                           "Reversal returned volley damaged shooter %.1f -> %.1f/%.1f; soundCuesFired=%d",
                           this.shooterStartHp,
                           this.targetA.getHealth(),
                           this.targetA.getMaxHealth(),
                           played
                        )
                     );
                     return played >= 5L;
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      );
      s.action("reset_for_empty_pulse", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         long now = p.level().getServer().overworld().getGameTime();
         this.shooterStartHp = this.targetA.getHealth();
         RelicService.set(p, RelicService.get(p).startCooldown(Slot.TOME, now, 0));
         return null;
      }));
      s.waitFor("ready_for_pulse", GAME, 0.1F, 8.0F, mc -> probe(mc).ready());
      this.pressV(s, "press_v_pulse_open", 0.2F);
      s.waitForTicks("pulse_started", GAME, 0.0F, 20, 5.0F, mc -> {
         RelicTomeCastScenario.Probe pr = probe(mc);
         if (pr.casting() != Slot.TOME) {
            return false;
         } else {
            this.castStart = pr.start();
            return true;
         }
      });
      s.waitForTicks("pulse_window_open", GAME, 0.0F, 40, 6.0F, mc -> mc.level.getGameTime() - this.castStart >= 23L);
      this.pressV(s, "press_v_pulse_release", 0.1F);
      s.waitForTicks("pulse_fired_no_damage", GAME, 0.0F, 20, 5.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> TomePowersServer.lastPulseTick(p.getUUID()) >= this.castStart && this.targetA.getHealth() == this.shooterStartHp);
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.capture("reversal_empty_pulse", GAME, 0.1F);
      s.action("force_switch_off", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         long now = p.level().getServer().overworld().getGameTime();
         RelicService.set(p, RelicService.get(p).startCooldown(Slot.TOME, now, 0));
         RelicSwitch.qaForceOff(true);
         return null;
      }));
      this.pressV(s, "press_v_switch_off", 0.2F);
      s.check("switch_off_refused", GAME, 0.2F, mc -> RelicKeys.sent() == this.sentBefore && probe(mc).casting() == null);
      s.action("restore_switch_and_cleanup", GAME, 0.1F, (mc, a) -> this.cleanup(mc));
      s.done(GAME, 0.2F);
   }

   private Mob spawnHusk(ServerPlayer p, double x, double y, double z) {
      Husk m = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(true);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(100.0F);
      m.snapTo(x, y, z, 180.0F, 0.0F);
      p.level().addFreshEntity(m);
      Combat.claim(m, "road_mage_fire", 11, null);
      this.spawned.add(m);
      return m;
   }

   private void clearSpawned() {
      for (Mob m : this.spawned) {
         if (m != null && !m.isRemoved()) {
            m.discard();
         }
      }

      this.spawned.clear();
      this.targetA = null;
      this.targetB = null;
      this.edgeTarget = null;
      this.wallTarget = null;
      this.armouredTarget = null;
   }

   @Override
   public void cleanup(Minecraft mc) {
      CloverTaskCamera.setQaAllowFirstPerson(false);
      RelicSwitch.qaForceOff(false);
      if (mc.getSingleplayerServer() != null) {
         mc.getSingleplayerServer().execute(() -> {
            TomePowersServer.clear();
            this.clearSpawned();
         });
      }
   }

   private record Probe(boolean ready, long now, @Nullable Slot casting, long start, String equipped) {
   }
}
