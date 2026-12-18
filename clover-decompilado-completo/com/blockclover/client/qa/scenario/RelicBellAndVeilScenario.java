package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.ClientVeilOfNight;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverCastService;
import com.blockclover.registry.CloverSounds;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.spell.FallingBellSpell;
import com.blockclover.relic.spell.VeilOfNightSpell;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class RelicBellAndVeilScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String BELL = "scroll_falling_bell";
   private static final String VEIL = "scroll_veil_of_night";
   private static final int HOME_X = 1380;
   private static final int HOME_Z = -1288;
   private final List<Mob> spawned = new ArrayList<>();
   private final List<AbstractArrow> arrows = new ArrayList<>();
   private final int[] aimStreak = new int[]{0};
   private int floorY;
   private long castStart = Long.MIN_VALUE;
   private float playerHealthBefore;
   private RelicState beforeDeath;
   private Mob bellHusk;
   private Mob wallHusk;
   private Mob bossHusk;
   private Mob npcBell;
   private AbstractArrow foeCoverArrow;
   private AbstractArrow casterCoverArrow;
   private Mob veilFoeOut;
   private Mob veilFoeIn;
   private Mob veilBossIn;
   private Mob veilTarget;
   private Mob npcVeil;
   private AbstractArrow baseArrow;
   private AbstractArrow enemyVeilArrow;
   private AbstractArrow casterVeilArrow;
   private AbstractArrow insideVeilArrow;
   private float baselineArrowDamage = -1.0F;
   private float cutArrowDamage = -1.0F;
   private float casterArrowDamage = -1.0F;

   @Override
   public String description() {
      return "Falling Bell and Veil of Night scrolls: looks, sounds, ceiling/wall safety, both-ways cover, blind fog, 50% projectile cut, boss resist, NPC casts, cleanup";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void run(ServerPlayer p, String command) {
      MinecraftServer server = p.level().getServer();
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
   }

   private long age(Minecraft mc) {
      return mc.level.getGameTime() - this.castStart;
   }

   private void stepTo(ClientAudit.Script s, String tag, int targetAge) {
      s.action("step_" + tag, GAME, 0.0F, (mc, a) -> server(mc, p -> {
         long left = this.castStart + targetAge - p.level().getServer().overworld().getGameTime();
         if (left > 0L) {
            run(p, "tick step " + left);
         }

         return null;
      }));
      s.waitForTicks("at_" + tag, GAME, 0.0F, 60, 10.0F, mc -> this.age(mc) >= targetAge);
   }

   private void aimPlayer(Minecraft mc, Vec3 target) {
      float[] rot = server(mc, p -> {
         float[] r = CloverAimMath.rotation(target.subtract(p.getEyePosition()));
         p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(), Set.of(), r[0], r[1], true);
         return r;
      });
      if (mc.player != null) {
         mc.player.setYRot(rot[0]);
         mc.player.setXRot(rot[1]);
         mc.player.yRotO = rot[0];
         mc.player.xRotO = rot[1];
         mc.player.setYHeadRot(rot[0]);
      }
   }

   private void castScroll(ClientAudit.Script s, String name, String scrollId, Supplier<Vec3> aimTarget) {
      s.action(name + "_ready", GAME, 0.15F, (mc, a) -> server(mc, p -> {
         long now = p.level().getServer().overworld().getGameTime();
         RelicService.set(p, RelicService.get(p).equip(Slot.SCROLL, scrollId).startCooldown(Slot.SCROLL, now, 0));
         return null;
      }));
      s.waitFor(
         name + "_idle",
         GAME,
         0.15F,
         20.0F,
         mc -> server(
            mc, p -> CloverCastService.casting(p) == null && RelicService.get(p).isReady(Slot.SCROLL, p.level().getServer().overworld().getGameTime())
         )
      );
      s.action(name + "_aim_reset", GAME, 0.0F, (mc, a) -> {
         this.aimStreak[0] = 0;
         this.aimPlayer(mc, aimTarget.get());
      });
      s.waitFor(name + "_aim", GAME, 0.1F, 6.0F, mc -> ShoulderAimScenario.aimAt(mc, aimTarget.get(), this.aimStreak));
      s.action(name + "_aim_sync", GAME, 0.0F, (mc, a) -> {
         if (mc.player != null) {
            CloverShoulderAim.resend(mc.player);
         }
      });
      s.action(name + "_press", GAME, 0.1F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      s.waitForTicks(name + "_started", GAME, 0.0F, 20, 5.0F, mc -> server(mc, p -> {
         CloverCastService.Running running = CloverCastService.casting(p);
         if (running != null && running.slot() == Slot.SCROLL && scrollId.equals(running.moveId())) {
            this.castStart = running.startTick();
            return true;
         } else {
            return false;
         }
      }));
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.5F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_and_dismiss", ClientAudit.AnyScreen.class, 0.4F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         } else if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }

         server(mc, p -> {
            ServerLevel overworld = p.level().getServer().overworld();
            int y = overworld.getChunk(86, -81).getHeight(Types.MOTION_BLOCKING, 1380, -1288) + 1;
            p.teleportTo(overworld, 1380.5, y, -1287.5, Set.of(), 0.0F, 14.0F, true);
            return null;
         });
         if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
         }
      });
      s.waitFor("alive", ClientAudit.AnyScreen.class, 0.3F, 20.0F, mc -> {
         if (mc.gui.screen() != null && !(mc.gui.screen() instanceof DeathScreen)) {
            mc.gui.setScreen(null);
         }

         return mc.player.isAlive() && mc.gui.screen() == null;
      });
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
         s.command("stage_" + n[0]++, GAME, 0.25F, c);
      }

      s.action("stage_arena", GAME, 0.5F, (mc, a) -> server(mc, p -> {
         ServerLevel level = p.level().getServer().overworld();
         this.floorY = level.getChunk(86, -81).getHeight(Types.MOTION_BLOCKING, 1380, -1288) + 1;

         for (int x = 1368; x <= 1398; x++) {
            for (int z = -1300; z <= -1268; z++) {
               level.setBlockAndUpdate(new BlockPos(x, this.floorY - 1, z), Blocks.GRASS_BLOCK.defaultBlockState());

               for (int h = 0; h < 14; h++) {
                  level.setBlockAndUpdate(new BlockPos(x, this.floorY + h, z), Blocks.AIR.defaultBlockState());
               }
            }
         }

         for (int x = 1388; x <= 1397; x++) {
            for (int z = -1284; z <= -1277; z++) {
               level.setBlockAndUpdate(new BlockPos(x, this.floorY + 7, z), Blocks.STONE_BRICKS.defaultBlockState());
            }

            for (int h = 0; h <= 7; h++) {
               level.setBlockAndUpdate(new BlockPos(x, this.floorY + h, -1277), Blocks.STONE_BRICKS.defaultBlockState());
            }
         }

         p.teleportTo(level, 1380.5, this.floorY, -1287.5, Set.of(), 0.0F, 14.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         p.resetFallDistance();
         p.setHealth(p.getMaxHealth());
         RelicService.set(p, RelicState.EMPTY.grant("scroll_falling_bell", 4).grant("scroll_veil_of_night", 4).equip(Slot.SCROLL, "scroll_falling_bell"));
         this.bellHusk = this.spawnHusk(p, 1380.5, this.floorY, -1280.5, 180.0F, false);
         return null;
      }));
      s.action("shoulder_cam", GAME, 0.0F, (mc, a) -> {
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      s.check(
         "sounds_registered",
         GAME,
         0.0F,
         mc -> {
            List<String> missing = new ArrayList<>();

            for (String sound : new String[]{
               "scroll_bell_gather",
               "scroll_bell_form",
               "scroll_bell_whistle",
               "scroll_bell_whistle_metal",
               "scroll_bell_slam",
               "scroll_bell_thud",
               "scroll_bell_clang",
               "scroll_bell_rumble",
               "scroll_bell_toll",
               "scroll_bell_toll_body",
               "scroll_bell_toll_crack",
               "scroll_bell_toll_tail",
               "scroll_bell_hum",
               "scroll_bell_hum_2",
               "scroll_bell_creak",
               "scroll_bell_break",
               "scroll_bell_shards",
               "scroll_bell_plates",
               "scroll_veil_well",
               "scroll_veil_swell",
               "scroll_veil_tide",
               "scroll_veil_rise",
               "scroll_veil_close",
               "scroll_veil_night",
               "scroll_veil_bed",
               "scroll_veil_hum",
               "scroll_veil_glint",
               "scroll_veil_collapse",
               "scroll_veil_slump",
               "scroll_veil_drain"
            }) {
               if (CloverSounds.move("road/" + sound) == null) {
                  missing.add(sound);
               }
            }

            s.log("missing bell/veil sounds: " + missing);
            return missing.isEmpty();
         }
      );
      s.check("relics_switch_gates_both", GAME, 0.0F, mc -> server(mc, p -> {
         RelicSwitch.qaForceOff(true);
         boolean bellBlocked = !CloverCastService.tryCastNpc(this.bellHusk, "scroll_falling_bell", p::position);
         boolean veilBlocked = !CloverCastService.tryCastNpc(this.bellHusk, "scroll_veil_of_night", p::position);
         RelicSwitch.qaForceOff(false);
         return bellBlocked && veilBlocked;
      }));
      s.waitFor(
         "client_has_scrolls",
         GAME,
         0.25F,
         10.0F,
         mc -> RelicClientState.scrollCount("scroll_falling_bell") == 4 && RelicClientState.scrollCount("scroll_veil_of_night") == 4 && mc.player.onGround()
      );
      s.action("bell_health_before", GAME, 0.0F, (mc, a) -> this.playerHealthBefore = server(mc, LivingEntity::getHealth));
      this.castScroll(s, "bell_cast1", "scroll_falling_bell", () -> new Vec3(1380.5, this.floorY + 0.9, -1280.5));
      s.command("bell_freeze", GAME, 0.0F, "tick freeze");
      this.stepTo(s, "bell_t024", 24);
      s.capture("bell_t024_shadow", GAME, 0.05F);
      s.check("bell_following_before_lock", GAME, 0.0F, mc -> server(mc, p -> {
         FallingBellSpell.QaView q = FallingBellSpell.qa(p);
         s.log("bell t24: " + q);
         return q != null && !q.locked();
      }));
      this.stepTo(s, "bell_t036", 36);
      s.check("bell_locked_and_spent", GAME, 0.0F, mc -> server(mc, p -> {
         FallingBellSpell.QaView q = FallingBellSpell.qa(p);
         int count = RelicService.get(p).count("scroll_falling_bell");
         s.log("bell t36: " + q + " serverCount=" + count);
         return q != null && q.locked() && q.released() && count == 3;
      }));
      this.stepTo(s, "bell_t044", 44);
      s.capture("bell_t044_impact", GAME, 0.05F);
      s.action("bell_fp_on", GAME, 0.15F, (mc, a) -> {
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.waitForTicks("bell_fp_ready", GAME, 0.0F, 10, 3.0F, mc -> mc.options.getCameraType().isFirstPerson());
      s.capture("bell_t044_fp", GAME, 0.05F);
      s.action("bell_fp_off", GAME, 0.15F, (mc, a) -> {
         CloverTaskCamera.setQaAllowFirstPerson(false);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.check("bell_impact_16hp_and_safe_pushout", GAME, 0.0F, mc -> server(mc, p -> {
         FallingBellSpell.QaView q = FallingBellSpell.qa(p);
         double dist = q == null ? 0.0 : Math.hypot(this.bellHusk.getX() - q.x(), this.bellHusk.getZ() - q.z());
         boolean clear = p.level().noCollision(this.bellHusk);
         float hp = this.bellHusk.getHealth();
         s.log(String.format(Locale.ROOT, "bell impact: hp=%.1f dist=%.2f clear=%s casterHp=%.1f", hp, dist, clear, p.getHealth()));
         return q != null && q.impacted() && q.standing() && hp <= 84.05F && hp >= 76.0F && p.getHealth() >= this.playerHealthBefore && dist >= 2.0 && clear;
      }));
      this.stepTo(s, "bell_t054", 54);
      s.capture("bell_t054_toll", GAME, 0.05F);
      s.check("bell_toll_stagger_and_immunity", GAME, 0.0F, mc -> server(mc, p -> {
         boolean stag = FallingBellSpell.isStaggered(this.bellHusk);
         boolean castBlocked = !CloverCastService.tryCastNpc(this.bellHusk, "scroll_falling_bell", p::position);
         boolean imm = FallingBellSpell.qaImmune(this.bellHusk);
         s.log("bell toll: staggered=" + stag + " castBlocked=" + castBlocked + " immune=" + imm);
         return stag && castBlocked && imm;
      }));
      this.stepTo(s, "bell_t058", 58);
      s.capture("bell_t058_toll_ring", GAME, 0.05F);
      this.stepTo(s, "bell_t112", 112);
      s.capture("bell_t112_shatter", GAME, 0.05F);
      s.command("bell_unfreeze", GAME, 0.0F, "tick unfreeze");
      s.waitForTicks("bell_cast1_done", GAME, 0.0F, 120, 10.0F, mc -> server(mc, p -> FallingBellSpell.qa(p) == null));
      s.action("stage_bell_room", GAME, 0.15F, (mc, a) -> server(mc, p -> {
         ServerLevel level = p.level();
         p.teleportTo(level, 1392.5, this.floorY, -1285.5, Set.of(), 0.0F, 10.0F, true);
         this.wallHusk = this.spawnHusk(p, 1392.5, this.floorY, -1277.8, 180.0F, false);
         this.bossHusk = this.spawnHusk(p, 1395.0, this.floorY, -1279.5, 180.0F, true);
         return null;
      }));
      s.waitForTicks("bell_room_player_ready", GAME, 0.0F, 15, 4.0F, mc -> mc.player != null && mc.player.distanceToSqr(1392.5, this.floorY, -1285.5) < 1.0);
      this.castScroll(s, "bell_cast2_room", "scroll_falling_bell", () -> new Vec3(1392.5, this.floorY + 0.5, -1278.8));
      s.waitForTicks("bell_room_tolled", GAME, 0.0F, 90, 8.0F, mc -> server(mc, p -> {
         FallingBellSpell.QaView q = FallingBellSpell.qa(p);
         return q != null && q.standing() && q.tolled();
      }));
      s.capture("bell_room_standing", GAME, 0.05F);
      s.check(
         "bell_ceiling_wall_and_boss_resist",
         GAME,
         0.0F,
         mc -> server(
            mc,
            p -> {
               FallingBellSpell.QaView q = FallingBellSpell.qa(p);
               boolean clamped = q != null && q.skyHeight() < 10.3;
               boolean wallSafe = p.level().noCollision(this.wallHusk) && this.wallHusk.getZ() < -1277.0;
               boolean bossResisted = !FallingBellSpell.isStaggered(this.bossHusk) && FallingBellSpell.qaResisted(this.bossHusk.getUUID());
               s.log(
                  String.format(
                     Locale.ROOT,
                     "room bell: skyH=%.2f wallSafe=%s wallZ=%.2f bossResisted=%s",
                     q == null ? -1.0F : q.skyHeight(),
                     wallSafe,
                     this.wallHusk.getZ(),
                     bossResisted
                  )
               );
               return clamped && wallSafe && bossResisted;
            }
         )
      );
      s.action("bell_shoot_both_ways", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         FallingBellSpell.QaView q = FallingBellSpell.qa(p);
         if (q == null) {
            return null;
         } else {
            this.foeCoverArrow = this.shootArrow(p, this.wallHusk, q.x() + 3.2, this.floorY + 1.5, q.z(), -1.0, 0.0, 0.0, 1.5F);
            this.casterCoverArrow = this.shootArrow(p, p, q.x() - 3.2, this.floorY + 1.5, q.z(), 1.0, 0.0, 0.0, 1.5F);
            return null;
         }
      }));
      s.waitForTicks(
         "bell_arrows_stopped",
         GAME,
         0.1F,
         20,
         4.0F,
         mc -> this.foeCoverArrow != null && this.casterCoverArrow != null && this.foeCoverArrow.isRemoved() && this.casterCoverArrow.isRemoved()
      );
      s.check("bell_cover_stops_both_ways", GAME, 0.0F, mc -> {
         s.log("cover arrows removed: foe=" + this.foeCoverArrow.isRemoved() + " caster=" + this.casterCoverArrow.isRemoved());
         return this.foeCoverArrow.isRemoved() && this.casterCoverArrow.isRemoved();
      });
      s.action("bell_npc_spawn", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         this.npcBell = this.spawnHusk(p, 1380.5, this.floorY, -1272.5, 180.0F, false);
         return null;
      }));
      s.check("bell_npc_cast_starts", GAME, 0.0F, mc -> server(mc, p -> CloverCastService.tryCastNpc(this.npcBell, "scroll_falling_bell", p::position)));
      s.waitForTicks("bell_npc_released", GAME, 0.0F, 50, 6.0F, mc -> server(mc, p -> {
         FallingBellSpell.QaView q = FallingBellSpell.qa(this.npcBell);
         return q != null && q.released();
      }));
      s.action("bell_npc_discard", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         this.npcBell.discard();
         return null;
      }));
      s.waitForTicks("bell_npc_cleaned", GAME, 0.0F, 15, 3.0F, mc -> server(mc, p -> FallingBellSpell.qa(this.npcBell) == null));
      s.waitForTicks("bell_room_done", GAME, 0.0F, 140, 12.0F, mc -> server(mc, p -> FallingBellSpell.qa(p) == null));
      s.action("stage_veil", GAME, 0.2F, (mc, a) -> server(mc, p -> {
         ServerLevel level = p.level();
         p.teleportTo(level, 1376.0, this.floorY, -1287.5, Set.of(), 0.0F, 8.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         RelicService.set(p, RelicService.get(p).equip(Slot.SCROLL, "scroll_veil_of_night"));
         this.veilFoeOut = this.spawnHusk(p, 1380.5, this.floorY, -1277.5, 180.0F, false);
         this.veilFoeIn = this.spawnHusk(p, 1377.4, this.floorY, -1285.8, 180.0F, false);
         this.veilBossIn = this.spawnHusk(p, 1377.4, this.floorY, -1288.0, 180.0F, true);
         this.veilTarget = this.spawnDummy(p, 1380.5, this.floorY, -1289.5);
         this.baseArrow = this.shootArrow(p, this.veilFoeOut, 1380.5, this.floorY + 1.4, -1280.5, 0.0, 0.04, -1.0, 1.8F);
         return null;
      }));
      s.waitForTicks("veil_base_arrow_hit", GAME, 0.1F, 30, 5.0F, mc -> server(mc, p -> this.veilTarget.getHealth() < 99.9F));
      s.action("veil_record_base", GAME, 0.15F, (mc, a) -> server(mc, p -> {
         this.baselineArrowDamage = 100.0F - this.veilTarget.getHealth();
         this.veilTarget.setHealth(100.0F);
         this.veilTarget.invulnerableTime = 0;
         p.teleportTo(p.level(), 1380.5, this.floorY, -1287.5, Set.of(), 0.0F, 8.0F, true);
         return null;
      }));
      s.waitForTicks("veil_center_ready", GAME, 0.0F, 15, 4.0F, mc -> mc.player != null && mc.player.distanceToSqr(1380.5, this.floorY, -1287.5) < 1.0);
      this.castScroll(s, "veil_cast1", "scroll_veil_of_night", () -> new Vec3(1380.5, this.floorY + 1.0, -1282.5));
      s.command("veil_freeze", GAME, 0.0F, "tick freeze");
      this.stepTo(s, "veil_t020", 20);
      s.capture("veil_t020_tide", GAME, 0.05F);
      this.stepTo(s, "veil_t038", 38);
      s.capture("veil_t038_close", GAME, 0.05F);
      this.stepTo(s, "veil_t055", 55);
      s.capture("veil_t055_caster_3p", GAME, 0.05F);
      s.action("veil_fp_on", GAME, 0.15F, (mc, a) -> {
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.waitForTicks("veil_fp_ready", GAME, 0.0F, 10, 3.0F, mc -> mc.options.getCameraType().isFirstPerson());
      s.action("veil_fp_log", GAME, 0.05F, (mc, a) -> s.log("veil fp: " + ClientVeilOfNight.qaDebug()));
      s.capture("veil_t055_caster_fp", GAME, 0.05F);
      s.check("veil_caster_not_blinded", GAME, 0.0F, mc -> !ClientVeilOfNight.qaLocalBlinded());
      s.action("veil_fp_off", GAME, 0.15F, (mc, a) -> {
         CloverTaskCamera.setQaAllowFirstPerson(false);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.command("veil_unfreeze", GAME, 0.0F, "tick unfreeze");
      s.action("veil_step_outside_view", GAME, 0.15F, (mc, a) -> {
         server(mc, p -> {
            p.teleportTo(p.level(), 1380.5, this.floorY, -1296.5, Set.of(), 0.0F, 8.0F, true);
            return null;
         });
         this.aimPlayer(mc, new Vec3(1380.5, this.floorY + 2.0, -1287.5));
      });
      s.waitForTicks("veil_outside_settled", GAME, 0.1F, 10, 4.0F, mc -> true);
      s.capture("veil_t065_outside", GAME, 0.05F);
      s.action("veil_shoot_enemy_in", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         this.veilTarget.setHealth(100.0F);
         this.veilTarget.invulnerableTime = 0;
         this.enemyVeilArrow = this.shootArrow(p, this.veilFoeOut, 1380.5, this.floorY + 1.4, -1280.5, 0.0, 0.04, -1.0, 1.8F);
         return null;
      }));
      s.waitForTicks("veil_enemy_arrow_hit", GAME, 0.1F, 30, 5.0F, mc -> server(mc, p -> this.veilTarget.getHealth() < 99.9F));
      s.check(
         "veil_enemy_arrow_halved_once",
         GAME,
         0.0F,
         mc -> server(
            mc,
            p -> {
               this.cutArrowDamage = 100.0F - this.veilTarget.getHealth();
               boolean cut = VeilOfNightSpell.qaProjectileCut(this.enemyVeilArrow.getUUID());
               double ratio = this.baselineArrowDamage > 0.0F ? this.cutArrowDamage / this.baselineArrowDamage : 0.0;
               s.log(
                  String.format(
                     Locale.ROOT, "veil enemy arrow: base=%.2f cut=%.2f ratio=%.2f marked=%s", this.baselineArrowDamage, this.cutArrowDamage, ratio, cut
                  )
               );
               return cut && ratio >= 0.38 && ratio <= 0.62;
            }
         )
      );
      s.action("veil_shoot_caster_in", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         this.veilTarget.setHealth(100.0F);
         this.veilTarget.invulnerableTime = 0;
         this.casterVeilArrow = this.shootArrow(p, p, 1380.5, this.floorY + 1.4, -1280.5, 0.0, 0.04, -1.0, 1.8F);
         return null;
      }));
      s.waitForTicks("veil_caster_arrow_hit", GAME, 0.1F, 30, 5.0F, mc -> server(mc, p -> this.veilTarget.getHealth() < 99.9F));
      s.check(
         "veil_caster_arrow_untouched",
         GAME,
         0.0F,
         mc -> server(
            mc,
            p -> {
               this.casterArrowDamage = 100.0F - this.veilTarget.getHealth();
               boolean cut = VeilOfNightSpell.qaProjectileCut(this.casterVeilArrow.getUUID());
               double ratio = this.baselineArrowDamage > 0.0F ? this.casterArrowDamage / this.baselineArrowDamage : 0.0;
               s.log(
                  String.format(
                     Locale.ROOT, "veil caster arrow: base=%.2f dmg=%.2f ratio=%.2f marked=%s", this.baselineArrowDamage, this.casterArrowDamage, ratio, cut
                  )
               );
               return !cut && ratio >= 0.8;
            }
         )
      );
      s.action("veil_shoot_inside", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         this.veilTarget.setHealth(100.0F);
         this.veilTarget.invulnerableTime = 0;
         this.insideVeilArrow = this.shootArrow(p, this.veilFoeIn, 1380.5, this.floorY + 1.2, -1285.5, 0.0, 0.01, -1.0, 1.8F);
         return null;
      }));
      s.waitForTicks("veil_inside_arrow_hit", GAME, 0.1F, 25, 4.0F, mc -> server(mc, p -> this.veilTarget.getHealth() < 99.9F));
      s.check("veil_inside_arrow_untouched", GAME, 0.0F, mc -> server(mc, p -> !VeilOfNightSpell.qaProjectileCut(this.insideVeilArrow.getUUID())));
      s.check("veil_mob_blind_and_boss_resist", GAME, 0.0F, mc -> server(mc, p -> {
         boolean foeBlind = !VeilOfNightSpell.canTarget(this.veilFoeIn, this.veilTarget);
         boolean foeNear = VeilOfNightSpell.canTarget(this.veilFoeIn, this.veilBossIn);
         boolean bossMid = VeilOfNightSpell.canTarget(this.veilBossIn, this.veilTarget);
         boolean bossFar = !VeilOfNightSpell.canTarget(this.veilBossIn, this.veilFoeOut);
         s.log("veil mob blind: foeBlind=" + foeBlind + " foeNear=" + foeNear + " bossMid=" + bossMid + " bossFar=" + bossFar);
         return foeBlind && foeNear && bossMid && bossFar;
      }));
      s.waitForTicks("veil_at_fall", GAME, 0.0F, 140, 10.0F, mc -> this.age(mc) >= 162L);
      s.capture("veil_t164_fall", GAME, 0.05F);
      s.waitForTicks("veil_cast1_done", GAME, 0.0F, 60, 8.0F, mc -> server(mc, p -> VeilOfNightSpell.qa(p) == null));
      s.action("veil_npc_stage", GAME, 0.15F, (mc, a) -> server(mc, p -> {
         p.teleportTo(p.level(), 1380.5, this.floorY, -1287.5, Set.of(), 0.0F, 5.0F, true);
         this.npcVeil = this.spawnHusk(p, 1380.5, this.floorY, -1285.8, 180.0F, false);
         return null;
      }));
      s.waitForTicks("veil_npc_player_ready", GAME, 0.0F, 15, 4.0F, mc -> mc.player != null && mc.player.distanceToSqr(1380.5, this.floorY, -1287.5) < 1.0);
      s.check("veil_npc_cast_starts", GAME, 0.0F, mc -> server(mc, p -> CloverCastService.tryCastNpc(this.npcVeil, "scroll_veil_of_night", p::position)));
      s.waitForTicks("veil_npc_standing", GAME, 0.0F, 70, 8.0F, mc -> server(mc, p -> {
         VeilOfNightSpell.QaView q = VeilOfNightSpell.qa(this.npcVeil);
         return q != null && q.standing();
      }));
      s.action(
         "veil_npc_debug",
         GAME,
         0.05F,
         (mc, a) -> s.log("veil npc: " + ClientVeilOfNight.qaDebug() + " serverQa=" + server(mc, p -> VeilOfNightSpell.qa(this.npcVeil)))
      );
      s.waitForTicks("veil_local_blinded_3p", GAME, 0.1F, 20, 4.0F, mc -> ClientVeilOfNight.qaLocalBlinded());
      s.capture("veil_t060_enemy_blind_3p", GAME, 0.05F);
      s.action("veil_enemy_fp", GAME, 0.1F, (mc, a) -> {
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.waitForTicks("veil_enemy_fp_ready", GAME, 0.0F, 10, 3.0F, mc -> mc.options.getCameraType().isFirstPerson());
      s.waitForTicks("veil_local_blinded", GAME, 0.1F, 20, 4.0F, mc -> ClientVeilOfNight.qaLocalBlinded());
      s.capture("veil_t060_enemy_blind", GAME, 0.05F);
      s.action("veil_enemy_fp_off", GAME, 0.05F, (mc, a) -> {
         CloverTaskCamera.setQaAllowFirstPerson(false);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      s.action("veil_walk_out", GAME, 0.1F, (mc, a) -> server(mc, p -> {
         p.teleportTo(p.level(), 1380.5, this.floorY, -1295.5, Set.of(), 0.0F, 5.0F, true);
         return null;
      }));
      s.waitForTicks("veil_sight_restored", GAME, 0.1F, 15, 4.0F, mc -> !ClientVeilOfNight.qaLocalBlinded());
      s.action("veil_npc_discard", GAME, 0.0F, (mc, a) -> server(mc, p -> {
         this.npcVeil.discard();
         return null;
      }));
      s.waitForTicks(
         "veil_npc_cleaned", GAME, 0.1F, 15, 4.0F, mc -> server(mc, p -> VeilOfNightSpell.qa(this.npcVeil) == null) && ClientVeilOfNight.qaActiveCount() == 0
      );
      s.action("veil_death_prep", GAME, 0.1F, (mc, a) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         server(mc, p -> {
            p.teleportTo(p.level(), 1380.5, this.floorY, -1287.5, Set.of(), 0.0F, 8.0F, true);
            return null;
         });
      });
      s.waitForTicks("veil_death_player_ready", GAME, 0.0F, 15, 4.0F, mc -> mc.player != null && mc.player.distanceToSqr(1380.5, this.floorY, -1287.5) < 1.0);
      this.castScroll(s, "veil_cast_death", "scroll_veil_of_night", () -> new Vec3(1380.5, this.floorY + 1.0, -1282.5));
      s.waitForTicks("veil_death_standing", GAME, 0.0F, 70, 8.0F, mc -> server(mc, p -> {
         VeilOfNightSpell.QaView q = VeilOfNightSpell.qa(p);
         return q != null && q.standing();
      }));
      s.action("remember_relics", GAME, 0.0F, (mc, a) -> this.beforeDeath = server(mc, RelicService::get));
      s.command("die", GAME, 0.0F, "kill @p");
      s.waitForTicks(
         "veil_death_cleaned",
         ClientAudit.AnyScreen.class,
         0.2F,
         15,
         4.0F,
         mc -> server(mc, p -> VeilOfNightSpell.qa(p) == null) && ClientVeilOfNight.qaActiveCount() == 0
      );
      s.action("respawn", ClientAudit.AnyScreen.class, 0.5F, (mc, a) -> {
         if (mc.player != null && !mc.player.isAlive()) {
            mc.player.respawn();
         }
      });
      s.waitFor("alive_again", GAME, 0.3F, 20.0F, mc -> mc.player.isAlive() && mc.gui.screen() == null);
      s.waitFor(
         "store_survived_death",
         GAME,
         0.0F,
         5.0F,
         mc -> this.beforeDeath.count("scroll_veil_of_night") > 0
            && this.beforeDeath.equals(server(mc, RelicService::get))
            && this.beforeDeath.equals(RelicClientState.state())
      );
      s.action("cleanup", GAME, 0.2F, (mc, a) -> this.cleanup(mc));
      s.done(GAME, 0.3F);
   }

   private Mob spawnHusk(ServerPlayer p, double x, double y, double z, float yaw, boolean boss) {
      Husk m = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(true);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(100.0F);
      if (boss) {
         m.addTag("blockclover_relic_boss");
      }

      m.snapTo(x, y, z, yaw, 0.0F);
      p.level().addFreshEntity(m);
      Combat.claim(m, "road_mage_fire", 11, null);
      this.spawned.add(m);
      return m;
   }

   private Mob spawnDummy(ServerPlayer p, double x, double y, double z) {
      Villager m = (Villager)EntityTypes.VILLAGER.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(true);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(100.0F);
      m.snapTo(x, y, z, 0.0F, 0.0F);
      p.level().addFreshEntity(m);
      this.spawned.add(m);
      return m;
   }

   private AbstractArrow shootArrow(ServerPlayer p, Entity owner, double x, double y, double z, double dx, double dy, double dz, float speed) {
      AbstractArrow a = (AbstractArrow)EntityTypes.ARROW.create(p.level(), EntitySpawnReason.COMMAND);
      a.setOwner(owner);
      a.setBaseDamage(4.0);
      a.snapTo(x, y, z, 0.0F, 0.0F);
      a.shoot(dx, dy, dz, speed, 0.0F);
      p.level().addFreshEntity(a);
      this.arrows.add(a);
      return a;
   }

   @Override
   public void cleanup(Minecraft mc) {
      CloverTaskCamera.setQaAllowFirstPerson(false);
      List<Mob> mobs = List.copyOf(this.spawned);
      List<AbstractArrow> shots = List.copyOf(this.arrows);
      this.spawned.clear();
      this.arrows.clear();
      IntegratedServer server = mc.getSingleplayerServer();
      if (server != null) {
         server.execute(() -> {
            RelicSwitch.qaForceOff(false);

            for (Mob m : mobs) {
               if (m != null) {
                  m.discard();
               }
            }

            for (AbstractArrow a : shots) {
               if (a != null) {
                  a.discard();
               }
            }

            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "tick unfreeze");
         });
      }
   }
}
