package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.vfx.CloverActiveCasts;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverVfxHalo;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.FighterKits;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import com.blockclover.registry.CloverItems;
import com.blockclover.stats.CloverMana;
import com.mojang.blaze3d.systems.DeviceInfo;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

public final class RevchiShadersScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String TAG = "clover_qa_revchi_shaders";
   private static final double CASTER_X = 143.5;
   private static final double TARGET_X = 151.8;
   private static final double LANE_Z = -200.5;
   private static final double SIDE_EYE_X = 147.8;
   private static final double SIDE_EYE_Y_OFF = 2.4;
   private static final double SIDE_EYE_Z = -195.2;
   private static final double SIDE_AIM_X = 147.6;
   private static final double SIDE_AIM_Y_OFF = 1.15;
   private int bossId = -1;
   private int targetId = -1;
   private double groundY = 107.0;
   private Vec3 casterPos = Vec3.ZERO;
   private Vec3 targetPos = Vec3.ZERO;
   private long castStart = -1L;
   private int savedFov = 70;
   private CameraType savedCamera = CameraType.THIRD_PERSON_BACK;
   private boolean savedHudHidden;
   private boolean savedBattleMode;
   private boolean savedBob = true;
   private ItemStack savedHand = ItemStack.EMPTY;
   private volatile boolean strafeMove;

   @Override
   public String description() {
      return "Revchi chains in Hage Tower Lane: story boss vs playable grimoire, live motion and active vs fade under shaders";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 30.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         RoadQuestScenario.closeChapterCards(mc);
         return mc.level != null && mc.player != null && mc.gui.screen() == null;
      });
      s.action("go_to_hage_lane", GAME, 0.2F, (mc, audit) -> {
         this.savedFov = (Integer)mc.options.fov().get();
         this.savedCamera = mc.options.getCameraType();
         this.savedHudHidden = mc.gui.hud.isHidden();
         this.savedBattleMode = BattleMode.on();
         this.savedBob = (Boolean)mc.options.bobView().get();
         mc.options.bobView().set(true);
         if (!this.savedHudHidden) {
            mc.gui.hud.toggle();
         }

         logEnvironment(mc, audit);
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            ServerLevel hage = HageQa.hage(p);
            MinecraftServer server = p.level().getServer();
            hage.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            hage.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
            hage.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
            QuestQa.goTo(p, "lane");
            return null;
         });
      });
      s.command("resume_ticks", GAME, 0.0F, "tick unfreeze");
      s.command("noon_sun", GAME, 0.0F, "time set 6000");
      s.command("clear_sky", GAME, 0.0F, "weather clear");
      s.waitFor("lane_chunks_ready", GAME, 0.2F, 45.0F, HageQa.settled(147.0, -200.5, 4));
      s.action(
         "stage_story_lane",
         GAME,
         0.3F,
         (mc, audit) -> {
            HageQa.onServer(
               mc,
               p -> {
                  ServerLevel hage = HageQa.hage(p);

                  for (LivingEntity e : hage.getEntitiesOfClass(
                     LivingEntity.class, p.getBoundingBox().inflate(80.0), ent -> ent.entityTags().contains("clover_qa_revchi_shaders")
                  )) {
                     e.discard();
                  }

                  int cy = hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(143.5), (int)Math.floor(-200.5));
                  int ty = hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(151.8), (int)Math.floor(-200.5));
                  this.groundY = Math.max(cy, ty);
                  this.casterPos = new Vec3(143.5, this.groundY, -200.5);
                  this.targetPos = new Vec3(151.8, this.groundY, -200.5);
                  CloverPerson boss = CloverNpcs.spawnPerson(hage, "", this.casterPos, -90.0F, true);
                  if (boss == null) {
                     throw new IllegalStateException("Failed to spawn Revchi boss");
                  } else {
                     FighterKits.attach(boss, "chain_bandit", 5, null);
                     if (boss instanceof CloverFighter) {
                        boss.setBrain(null);
                     }

                     boss.setLook("revchi");
                     boss.addTag("clover_qa_revchi_shaders");
                     boss.setNoAi(true);
                     boss.setPersistenceRequired();
                     setMaxHealth(boss, 500.0);
                     face(boss, -90.0F);
                     this.bossId = boss.getId();
                     CloverPerson target = CloverNpcs.spawnPerson(hage, "", this.targetPos, 90.0F, true);
                     if (target == null) {
                        throw new IllegalStateException("Failed to spawn lane target");
                     } else {
                        FighterKits.attach(target, "yuno_ally", 5, null);
                        if (target instanceof CloverFighter) {
                           target.setBrain(null);
                        }

                        target.setLook("yuno");
                        target.addTag("clover_qa_revchi_shaders");
                        target.setNoAi(true);
                        target.setPersistenceRequired();
                        setMaxHealth(target, 500.0);
                        face(target, 90.0F);
                        this.targetId = target.getId();
                        p.teleportTo(hage, 153.60000000000002, this.groundY, -200.5, Set.of(), 90.0F, 3.0F, true);
                        return null;
                     }
                  }
               }
            );
            audit.log(String.format(Locale.ROOT, "lane staged groundY=%.1f caster=%s target=%s", this.groundY, this.casterPos, this.targetPos));
         }
      );
      s.waitFor(
         "actors_visible", GAME, 0.2F, 15.0F, mc -> mc.level != null && mc.level.getEntity(this.bossId) != null && mc.level.getEntity(this.targetId) != null
      );
      this.bossCast(
         s,
         "boss_bind_side",
         "revchi_iron_chain_binding",
         "side_tp",
         new int[]{18, 25, 27, 32, 46},
         new String[]{"boss_bind_tell_side", "boss_bind_active_side", "boss_bind_active_side_m2", "boss_bind_fade_side", "boss_bind_spent_side"}
      );
      this.bossCast(
         s,
         "boss_bind_player",
         "revchi_iron_chain_binding",
         "player_tp",
         new int[]{18, 25, 32},
         new String[]{"boss_bind_tell_player", "boss_bind_active_player", "boss_bind_fade_player"}
      );
      this.bossCast(s, "boss_bind_fp", "revchi_iron_chain_binding", "combat_fp", new int[]{25, 32}, new String[]{"boss_bind_active_fp", "boss_bind_fade_fp"});
      this.bossCast(
         s,
         "boss_viper_side",
         "revchi_pitless_viper",
         "side_tp",
         new int[]{18, 29, 31, 41, 49},
         new String[]{"boss_viper_tell_side", "boss_viper_active_side", "boss_viper_active_side_m2", "boss_viper_converge_side", "boss_viper_spent_side"}
      );
      this.bossCast(
         s, "boss_viper_player", "revchi_pitless_viper", "player_tp", new int[]{29, 41}, new String[]{"boss_viper_active_player", "boss_viper_converge_player"}
      );
      s.action("start_strafe_motion", GAME, 0.1F, (mc, audit) -> {
         this.strafeMove = true;
         HageQa.onServer(mc, p -> {
            p.teleportTo(HageQa.hage(p), 153.3, this.groundY, -198.7, Set.of(), 105.0F, 4.0F, true);
            return null;
         });
         mc.options.keyRight.setDown(true);
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
         mc.player.setSprinting(true);
      });
      this.bossCast(s, "boss_bind_moving", "revchi_iron_chain_binding", "player_moving_tp", new int[]{25}, new String[]{"boss_bind_moving_player"});
      this.bossCast(s, "boss_viper_moving", "revchi_pitless_viper", "player_moving_tp", new int[]{30}, new String[]{"boss_viper_moving_player"});
      s.action("stop_strafe_motion", GAME, 0.1F, (mc, audit) -> {
         this.strafeMove = false;
         mc.options.keyRight.setDown(false);
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.player.setSprinting(false);
         HageQa.onServer(mc, p -> {
            p.teleportTo(HageQa.hage(p), 153.60000000000002, this.groundY, -200.5, Set.of(), 90.0F, 3.0F, true);
            return null;
         });
      });
      this.bossCast(s, "boss_bind_occluded", "revchi_iron_chain_binding", "occluded_tp", new int[]{25}, new String[]{"boss_bind_occluded_side"});
      this.bossCast(s, "boss_viper_occluded", "revchi_pitless_viper", "occluded_tp", new int[]{30}, new String[]{"boss_viper_occluded_side"});
      s.command("midnight_light", GAME, 0.1F, "time set 18000");
      this.bossCast(
         s, "boss_bind_night", "revchi_iron_chain_binding", "side_tp", new int[]{25, 32}, new String[]{"boss_bind_night_side", "boss_bind_night_fade"}
      );
      this.bossCast(s, "boss_viper_night", "revchi_pitless_viper", "side_tp", new int[]{30}, new String[]{"boss_viper_night_side"});
      this.bossCast(s, "boss_viper_night_fp", "revchi_pitless_viper", "combat_fp", new int[]{30}, new String[]{"boss_viper_night_fp"});
      s.command("restore_noon_light", GAME, 0.1F, "time set 6000");
      s.action("prepare_player_revchi", GAME, 0.2F, (mc, audit) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.fov().set(70);
         HageQa.onServer(mc, p -> {
            Entity b = p.level().getEntity(this.bossId);
            if (b != null) {
               b.discard();
            }

            this.bossId = -1;
            LivingEntity t = (LivingEntity)p.level().getEntity(this.targetId);
            if (t != null) {
               CloverRevchiCombat.forget(t);
               t.setHealth(t.getMaxHealth());
               t.snapTo(this.targetPos.x, this.targetPos.y, this.targetPos.z, 90.0F, 0.0F);
               face(t, 90.0F);
            }

            this.savedHand = p.getMainHandItem().copy();
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("revchi_grimoire"))));
            p.teleportTo(HageQa.hage(p), this.casterPos.x, this.casterPos.y, this.casterPos.z, Set.of(), -90.0F, 2.0F, true);
            CloverMana.fill(p);
            return null;
         });
      });
      HageQa.drawBook(s, "player_revchi_book", "revchi");
      int hit = CloverRevchiKit.binding().impact();
      this.playerCast(
         s,
         "player_bind_tp",
         "revchi_iron_chain_binding",
         "player_caster_tp",
         new int[]{18, hit + 5, hit + 12, hit + 36},
         new String[]{"player_bind_tell_tp", "player_bind_active_tp", "player_bind_coil_tp", "player_bind_fade_tp"}
      );
      this.playerCast(
         s,
         "player_bind_side",
         "revchi_iron_chain_binding",
         "side_tp",
         new int[]{hit + 5, hit + 12, hit + 36},
         new String[]{"player_bind_active_side", "player_bind_coil_side", "player_bind_fade_side"}
      );
      this.playerCast(
         s,
         "player_viper_tp",
         "revchi_pitless_viper",
         "player_caster_tp",
         new int[]{30, 41},
         new String[]{"player_viper_active_tp", "player_viper_converge_tp"}
      );
      this.playerCast(
         s,
         "player_viper_side",
         "revchi_pitless_viper",
         "side_tp",
         new int[]{30, 41, 54},
         new String[]{"player_viper_active_side", "player_viper_converge_side", "player_viper_fade_side"}
      );
      s.action("cleanup", GAME, 0.2F, (mc, audit) -> {
         this.strafeMove = false;
         mc.options.keyRight.setDown(false);
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         mc.options.bobView().set(this.savedBob);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.savedCamera);
         mc.options.fov().set(this.savedFov);
         if (mc.gui.hud.isHidden() != this.savedHudHidden) {
            mc.gui.hud.toggle();
         }

         if (BattleMode.on() != this.savedBattleMode) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            ServerLevel hage = HageQa.hage(p);
            MinecraftServer server = p.level().getServer();
            hage.getGameRules().set(GameRules.ADVANCE_TIME, true, server);
            hage.getGameRules().set(GameRules.ADVANCE_WEATHER, true, server);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.savedHand);

            for (int id : new int[]{this.bossId, this.targetId}) {
               if (id >= 0) {
                  Entity e = hage.getEntity(id);
                  if (e != null) {
                     e.discard();
                  }
               }
            }

            return null;
         });
         audit.log("final haloFrames=" + CloverVfxHalo.INSTANCE.frames() + " packInUse=" + CloverMoveVfxRenderer.packInUse());
      });
      s.done(GAME, 0.25F);
   }

   private void bossCast(ClientAudit.Script s, String id, String move, String cameraMode, int[] ages, String[] shots) {
      boolean fp = "combat_fp".equals(cameraMode);
      s.action(id + "_mode", GAME, 0.1F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.setGameMode(fp ? GameType.SPECTATOR : GameType.CREATIVE);
         return null;
      }));
      s.waitFor(id + "_mode_sync", GAME, 0.0F, 5.0F, mc -> mc.player.isSpectator() == fp);
      s.action(id + "_camera_and_cast", GAME, 0.1F, (mc, audit) -> {
         this.setCamera(mc, cameraMode);
         boolean started = HageQa.onServer(mc, p -> {
            LivingEntity boss = (LivingEntity)p.level().getEntity(this.bossId);
            LivingEntity target = (LivingEntity)p.level().getEntity(this.targetId);
            if (boss != null && target != null) {
               CloverRevchiCombat.forget(target);
               target.setHealth(target.getMaxHealth());
               target.snapTo(this.targetPos.x, this.targetPos.y, this.targetPos.z, 90.0F, 0.0F);
               face(target, 90.0F);
               boss.snapTo(this.casterPos.x, this.casterPos.y, this.casterPos.z, -90.0F, 0.0F);
               face(boss, -90.0F);
               this.castStart = p.level().getGameTime();
               return CloverCastService.tryCastNpc(boss, move, () -> this.targetPos);
            } else {
               return false;
            }
         });
         HageQa.result(audit, id + "_started", started, move);
      });

      for (int i = 0; i < ages.length; i++) {
         int targetAge = ages[i];
         String shot = shots[i];
         s.waitFor(shot + "_tick", GAME, 0.0F, 12.0F, mc -> this.castStart >= 0L && mc.level.getGameTime() - this.castStart >= targetAge - 1);
         s.action(shot + "_stats", GAME, 0.0F, (mc, audit) -> this.logShotStats(mc, audit, shot, this.bossId, move));
         s.capture(shot, GAME, 0.0F);
      }

      s.waitFor(id + "_finish", GAME, 0.0F, 15.0F, mc -> ClientCasts.active(this.bossId, mc.level.getGameTime()) == null);
   }

   private void playerCast(ClientAudit.Script s, String id, String move, String cameraMode, int[] ages, String[] shots) {
      s.action(id + "_prepare", GAME, 0.2F, (mc, audit) -> {
         HageQa.onServer(mc, p -> {
            LivingEntity target = (LivingEntity)p.level().getEntity(this.targetId);
            if (target != null) {
               CloverRevchiCombat.forget(target);
               target.setHealth(target.getMaxHealth());
               target.snapTo(this.targetPos.x, this.targetPos.y, this.targetPos.z, 90.0F, 0.0F);
               face(target, 90.0F);
            }

            p.getCooldowns().removeCooldown(BlockClover.id(move));
            CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
            p.teleportTo(HageQa.hage(p), this.casterPos.x, this.casterPos.y, this.casterPos.z, Set.of(), -90.0F, 2.0F, true);
            CloverMana.fill(p);
            return null;
         });
         mc.player.setYRot(-90.0F);
         mc.player.setXRot(2.0F);
         this.setCamera(mc, cameraMode);
      });
      s.action(id + "_cast", GAME, 0.15F, (mc, audit) -> {
         this.castStart = -1L;
         HageQa.castPage(mc, move);
      });
      s.waitFor(id + "_started", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload c = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (c != null && move.equals(c.moveId())) {
            this.castStart = c.startTick();
            return true;
         } else {
            return false;
         }
      });

      for (int i = 0; i < ages.length; i++) {
         int targetAge = ages[i];
         String shot = shots[i];
         s.waitFor(shot + "_tick", GAME, 0.0F, 12.0F, mc -> this.castStart >= 0L && mc.level.getGameTime() - this.castStart >= targetAge - 1);
         s.action(shot + "_stats", GAME, 0.0F, (mc, audit) -> this.logShotStats(mc, audit, shot, mc.player.getId(), move));
         s.capture(shot, GAME, 0.0F);
      }

      s.waitFor(id + "_finish", GAME, 0.0F, 15.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
   }

   private void setCamera(Minecraft mc, String mode) {
      switch (mode) {
         case "side_tp": {
            Vec3 desiredEye = new Vec3(147.8, this.groundY + 2.4, -195.2);
            Vec3 aim = new Vec3(147.6, this.groundY + 1.15, -200.5);
            Vec3 dir = aim.subtract(desiredEye).normalize();
            Vec3 anchorEye = desiredEye.add(dir.scale(4.0));
            float yaw = (float)Math.toDegrees(Math.atan2(-dir.x, dir.z));
            float pitch = (float)(-Math.toDegrees(Math.atan2(dir.y, Math.hypot(dir.x, dir.z))));
            ArmorStand cam = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
            cam.setInvisible(true);
            cam.snapTo(anchorEye.x, anchorEye.y - cam.getEyeHeight(), anchorEye.z, yaw, pitch);
            cam.setYHeadRot(yaw);
            cam.yRotO = yaw;
            cam.xRotO = pitch;
            cam.yHeadRotO = yaw;
            mc.options.fov().set(55);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.setCameraEntity(cam);
            break;
         }
         case "combat_fp": {
            Vec3 eye = new Vec3(151.20000000000002, this.groundY + 1.65, -197.9);
            Vec3 aim = new Vec3(146.1, this.groundY + 1.25, -200.5);
            Vec3 dir = aim.subtract(eye).normalize();
            float yaw = (float)Math.toDegrees(Math.atan2(-dir.x, dir.z));
            float pitch = (float)(-Math.toDegrees(Math.atan2(dir.y, Math.hypot(dir.x, dir.z))));
            ArmorStand cam = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
            cam.setInvisible(true);
            cam.snapTo(eye.x, eye.y - cam.getEyeHeight(), eye.z, yaw, pitch);
            cam.setYHeadRot(yaw);
            cam.yRotO = yaw;
            cam.xRotO = pitch;
            cam.yHeadRotO = yaw;
            mc.options.fov().set(65);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setCameraEntity(cam);
            break;
         }
         case "occluded_tp": {
            Vec3 desiredEye = new Vec3(145.6, this.groundY + 1.35, -196.2);
            Vec3 aim = new Vec3(148.6, this.groundY + 1.05, -200.5);
            Vec3 dir = aim.subtract(desiredEye).normalize();
            Vec3 anchorEye = desiredEye.add(dir.scale(4.0));
            float yaw = (float)Math.toDegrees(Math.atan2(-dir.x, dir.z));
            float pitch = (float)(-Math.toDegrees(Math.atan2(dir.y, Math.hypot(dir.x, dir.z))));
            ArmorStand cam = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
            cam.setInvisible(true);
            cam.snapTo(anchorEye.x, anchorEye.y - cam.getEyeHeight(), anchorEye.z, yaw, pitch);
            cam.setYHeadRot(yaw);
            cam.yRotO = yaw;
            cam.xRotO = pitch;
            cam.yHeadRotO = yaw;
            mc.options.fov().set(55);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.setCameraEntity(cam);
            break;
         }
         case "player_tp":
            mc.setCameraEntity(mc.player);
            mc.player.setYRot(90.0F);
            mc.player.setXRot(3.0F);
            mc.options.fov().set(70);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            break;
         case "player_moving_tp":
            mc.setCameraEntity(mc.player);
            mc.player.setYRot(105.0F);
            mc.player.setXRot(4.0F);
            mc.options.fov().set(70);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.options.keyRight.setDown(true);
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
            mc.player.setSprinting(true);
            break;
         case "player_caster_tp":
            mc.setCameraEntity(mc.player);
            mc.player.setYRot(-90.0F);
            mc.player.setXRot(2.0F);
            mc.options.fov().set(70);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            break;
         default:
            throw new IllegalArgumentException("Unknown camera mode: " + mode);
      }
   }

   private void logShotStats(Minecraft mc, ClientAudit.Script audit, String shot, int entityId, String move) {
      long age = mc.level.getGameTime() - this.castStart;
      Vec3 camPos = mc.gameRenderer.mainCamera().position();
      boolean active = CloverActiveCasts.get(entityId, this.castStart, move) != null;
      audit.log(
         String.format(
            Locale.ROOT,
            "shot %s age=%d active=%s quads=%d haloFrames=%d pack=%s camType=%s camPos=(%.2f,%.2f,%.2f)",
            shot,
            age,
            active,
            CloverMoveVfxRenderer.lastQuads(),
            CloverVfxHalo.INSTANCE.frames(),
            CloverMoveVfxRenderer.packInUse(),
            mc.options.getCameraType(),
            camPos.x,
            camPos.y,
            camPos.z
         )
      );
   }

   private static void logEnvironment(Minecraft mc, ClientAudit.Script audit) {
      StringBuilder mods = new StringBuilder();

      for (String modId : List.of("iris", "sodium", "distanthorizons", "immediatelyfast", "geckolib")) {
         ModList.get().getModContainerById(modId).ifPresent(c -> mods.append(modId).append('=').append(c.getModInfo().getVersion()).append(' '));
      }

      DeviceInfo device = RenderSystem.getDevice().getDeviceInfo();
      String backend = device.backendName() + " / " + device.name() + " (" + device.vendorName() + ", " + device.driverInfo() + ")";
      String irisCfg = "none";

      try {
         Path props = mc.gameDirectory.toPath().resolve("config/iris.properties");
         if (Files.isRegularFile(props)) {
            irisCfg = String.join("; ", Files.readAllLines(props).stream().filter(l -> !l.startsWith("#") && !l.isBlank()).toList());
         }
      } catch (Exception var7) {
      }

      audit.log(
         "env packInUse=" + CloverMoveVfxRenderer.packInUse() + " mods=[" + mods.toString().trim() + "] backend=[" + backend + "] iris=[" + irisCfg + "]"
      );
   }

   private static void setMaxHealth(LivingEntity entity, double max) {
      AttributeInstance attr = entity.getAttribute(Attributes.MAX_HEALTH);
      if (attr != null) {
         attr.setBaseValue(max);
      }

      entity.setHealth((float)max);
   }

   private static void face(LivingEntity entity, float yaw) {
      entity.setYRot(yaw);
      entity.setYBodyRot(yaw);
      entity.setYHeadRot(yaw);
      entity.yRotO = yaw;
      entity.yBodyRotO = yaw;
      entity.yHeadRotO = yaw;
   }
}
