package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.ClientYunoSound;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverYunoShowerSource;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverYunoCast;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMoveImpact;
import com.blockclover.magic.CloverYunoKit;
import com.blockclover.network.CastStartPayload;
import com.blockclover.stats.CloverMana;
import java.util.EnumMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;

public final class YunoGrimoireScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1280;
   private Vec3 home;
   private int target;
   private long start;
   private long modeStart;
   private boolean trackingAim;
   private String casting = "";
   private int launches;
   private int hits;
   private int audio;
   private int arm;
   private int spellQuads;
   private int heldAudio;
   private boolean stride;
   private final YunoCastPoseTrace poses = new YunoCastPoseTrace();
   private double maxLift;
   private double minHealth;
   private double strafe;
   private final int[] steady = new int[]{0};
   private final EnumMap<SoundSource, Double> savedVolume = new EnumMap<>(SoundSource.class);

   @Override
   public String description() {
      return "Yuno wind grimoire, casting movement, live barrage and sustained Spirit Dive";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.command("overworld", GAME, 0.0F, "execute in minecraft:overworld run tp @a 1280.5 -60 1280.5");
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.command("resume_ticks", GAME, 0.0F, "tick unfreeze");
      s.command("clear_previous_dummy", GAME, 0.0F, "kill @e[tag=clover_qa_yuno]");
      s.action(
         "equip_illustrated_wind_grimoire",
         GAME,
         0.3F,
         (mc, audit) -> {
            for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS, SoundSource.NEUTRAL)) {
               OptionInstance<Double> volume = mc.options.getSoundSourceOptionInstance(bus);
               this.savedVolume.put(bus, (Double)volume.get());
               volume.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
            }

            CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("yuno_grimoire"));
            HageQa.result(
               audit,
               "released_slots",
               item.book().moves().stream().map(m -> m.id()).toList().equals(CloverYunoKit.PAGES) && "yuno_spirit_dive".equals(item.book().mode()),
               item.book().moves().toString()
            );
            String ark = "yuno_heavenly_wind_ark";
            HageQa.result(
               audit,
               "wind_ark_excluded",
               !CloverYunoKit.isPage(ark) && mc.getResourceManager().getResource(BlockClover.id("moves/" + ark + ".json")).isEmpty(),
               ark
            );

            for (String asset : List.of(
               "textures/grimoire/yuno.png",
               "textures/grimoire/yuno_glow.png",
               "textures/item/yuno_grimoire.png",
               "geckolib/models/grimoire/yuno.geo.json",
               "geckolib/animations/grimoire/yuno.animation.json"
            )) {
               HageQa.result(audit, "edition_asset", mc.getResourceManager().getResource(BlockClover.id(asset)).isPresent(), asset);
            }

            this.home = HageQa.onServer(mc, p -> {
               p.setGameMode(GameType.SURVIVAL);
               p.getInventory().clearContent();
               p.getInventory().setSelectedSlot(0);
               p.getInventory().setItem(0, new ItemStack(item));
               p.setHealth(p.getMaxHealth());
               p.getFoodData().setFoodLevel(20);
               int y = p.level().getChunk(80, 80).getHeight(Types.MOTION_BLOCKING, 1280, 1280) + 1;
               p.teleportTo(p.level(), 1280.5, y, 1280.5, Set.of(), 0.0F, 6.0F, true);
               Husk mob = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
               mob.addTag("clover_qa_yuno");
               mob.setNoAi(true);
               mob.setPersistenceRequired();
               mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(180.0);
               mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
               mob.setHealth(180.0F);
               mob.snapTo(p.getX(), y, p.getZ() + 8.0, 180.0F, 0.0F);
               p.level().addFreshEntity(mob);
               this.target = mob.getId();
               CloverMana.fill(p);
               return p.position();
            });
            mc.player.getInventory().setSelectedSlot(0);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         }
      );
      NeoForge.EVENT_BUS.addListener(this::observe);
      s.action("enter_battle_mode", GAME, 0.0F, (mc, audit) -> {
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      s.waitFor(
         "floating_edition",
         GAME,
         0.35F,
         12.0F,
         mc -> mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem book
            && book.book().id().equals("yuno")
            && CloverBookFloatRenderer.drawn(mc.player.getId())
      );
      this.key(s, "tornado", "yuno_towering_tornado");
      s.waitFor("tornado_plants", GAME, 0.0F, 8.0F, mc -> speed(mc) == 0.0);
      s.waitFor("006_windup", GAME, 0.0F, 5.0F, mc -> this.poses.tornadoLoad);
      s.capture("tornado_006_windup", GAME, 0.0F);
      s.waitFor(
         "funnel_lifts_target_and_releases_caster",
         GAME,
         0.0F,
         8.0F,
         mc -> this.age(mc) >= 24L && speed(mc) == 1.0 && this.maxLift > 0.65 && this.minHealth < 180.0
      );
      s.capture("towering_tornado_third_person", GAME, 0.0F);
      this.audio(s, "tornado");
      this.recover(s, "tornado", 85);
      this.resetTarget(s, "hawk");
      this.key(s, "hawk", "yuno_swift_white_hawk");
      s.waitFor("002_driving_knee", GAME, 0.0F, 6.0F, mc -> this.poses.hawkKnee > 1.0);
      s.capture("hawk_002_knee_drive", GAME, 0.0F);
      s.waitFor("hawk_physically_aloft_and_rooted", GAME, 0.0F, 7.0F, mc -> speed(mc) == 0.0 && mc.player.getY() > this.home.y + 2.0);
      s.capture("hawk_aloft_third_person", GAME, 0.0F);
      s.action("aim_hawk_from_elevated_eyes", GAME, 0.0F, (mc, audit) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      s.waitFor("hawk_commits", GAME, 0.0F, 5.0F, mc -> this.age(mc) >= 39L);
      s.action("hawk_side_view", GAME, 0.0F, (mc, audit) -> {
         this.trackingAim = false;
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         ArmorStand camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
         camera.snapTo(this.home.x - 4.0, this.home.y + 2.0, this.home.z + 2.0, -90.0F, 6.0F);
         camera.setYHeadRot(-90.0F);
         mc.setCameraEntity(camera);
      });
      s.capture("hawk_side", GAME, 0.0F);
      s.waitFor("hawk_hits", GAME, 0.0F, 5.0F, mc -> this.minHealth < 180.0);
      s.capture("hawk_dive_impact", GAME, 0.0F);
      s.action("return_to_player", GAME, 0.0F, (mc, audit) -> mc.setCameraEntity(mc.player));
      s.waitFor(
         "hawk_lands_and_releases",
         GAME,
         0.0F,
         8.0F,
         mc -> this.age(mc) >= 56L
            && speed(mc) == 1.0
            && Math.abs(mc.player.getY() - this.home.y) < 0.15
            && mc.player.position().subtract(this.home).horizontalDistance() < 0.15
      );
      this.audio(s, "hawk");
      this.recover(s, "hawk", 85);
      this.resetTarget(s, "ordinary_shower");
      s.action("frame_ordinary_shower", GAME, 0.0F, (mc, audit) -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
      this.key(s, "ordinary_shower", "yuno_wind_blades_shower");
      s.waitFor("007_standing_alternating_volley", GAME, 0.0F, 8.0F, mc -> this.poses.rightLead > 2.0 && this.poses.leftLead > 2.0);
      s.capture("shower_007_standing_volley", GAME, 0.0F);
      s.waitFor("ordinary_shower_hits_target", GAME, 0.0F, 6.0F, mc -> this.hits > 0 && this.minHealth < 180.0);
      this.audio(s, "ordinary_shower");
      this.recover(s, "ordinary_shower", 91);
      this.resetTarget(s, "shower");
      s.action("activate_spirit_dive", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
      });
      s.waitFor("spirit_activation", GAME, 0.0F, 8.0F, mc -> phase(mc, ClientModes.Phase.ACTIVATION) && speed(mc) == 1.0);
      s.waitFor("003_left_hand_at_crown", GAME, 0.0F, 5.0F, mc -> this.poses.crown);
      s.capture("spirit_dive_activation", GAME, 0.0F);
      s.waitFor(
         "spirit_sustained_crown_and_wing",
         GAME,
         0.0F,
         10.0F,
         mc -> phase(mc, ClientModes.Phase.HELD)
            && this.poses.ring
            && this.poses.sustain
            && CloverMoveVfxRenderer.lastQuads("/wing.png") > 0
            && CloverMoveVfxRenderer.lastQuads("/crown.png") > 0
            && ClientYunoSound.decoded(mc.player.getId(), ClientModes.get(mc.player.getId(), now(mc)).state().startTick()) >= 2
      );
      s.action("sustained_audio", GAME, 0.0F, (mc, audit) -> {
         this.modeStart = ClientModes.get(mc.player.getId(), now(mc)).state().startTick();
         HageQa.result(audit, "spirit_sound", ClientYunoSound.decoded(mc.player.getId(), this.modeStart) > 0, "activation/held");
         this.heldAudio = ClientYunoSound.decoded(mc.player.getId(), this.modeStart);
         this.stride = true;
      });
      this.key(s, "shower", "yuno_wind_blades_shower");
      s.waitFor("shower_65_percent", GAME, 0.0F, 8.0F, mc -> Math.abs(speed(mc) - 0.65) < 0.001);
      s.action("test_shower_server_jump", GAME, 0.0F, (mc, audit) -> HageQa.result(audit, "shower_server_jump", HageQa.onServer(mc, p -> {
         Vec3 before = p.getDeltaMovement();
         p.jumpFromGround();
         boolean denied = before.equals(p.getDeltaMovement()) && CloverYunoCast.rejectPredictedJump(p, p.position().add(0.0, 0.42, 0.0));

         Boolean var3;
         try {
            p.setDeltaMovement(before.x, 0.25, before.z);
            var3 = denied && !CloverYunoCast.rejectPredictedJump(p, p.position().add(0.0, 0.25, 0.0));
         } finally {
            p.setDeltaMovement(before);
         }

         return var3;
      }), "new ground jump denied; existing upward motion retained"));
      s.waitFor(
         "007_moving_lower_body",
         GAME,
         0.0F,
         8.0F,
         mc -> this.poses.movingSamples >= 3 && this.poses.gaitDifference > 3.0 && this.poses.standingDifference > 3.0
      );
      s.capture("shower_007_strafing_in_spirit_dive", GAME, 0.0F);
      s.action("watch_volley_in_first_person", GAME, 0.0F, (mc, audit) -> mc.options.setCameraType(CameraType.FIRST_PERSON));
      s.waitFor("shower_in_flight", GAME, 0.0F, 6.0F, mc -> this.age(mc) >= 37L && this.launches > 0 && this.arm > 0);
      s.capture("shower_first_person_in_spirit_dive", GAME, 0.0F);
      s.waitFor(
         "shower_hits_under_half_form", GAME, 0.0F, 6.0F, mc -> this.hits > 0 && this.minHealth < 180.0 && phase(mc, ClientModes.Phase.HELD) && this.arm > 0
      );
      s.waitFor("all_sixty_launches", GAME, 0.0F, 8.0F, mc -> this.launches == 60 && speed(mc) == 1.0);
      s.check("strafed_during_live_fire", GAME, 0.0F, mc -> this.strafe > 0.25);
      this.audio(s, "shower");
      this.recover(s, "shower", 91);
      s.action(
         "release_half_form",
         GAME,
         0.0F,
         (mc, audit) -> {
            HageQa.result(
               audit, "continuous_mode_clock", ClientModes.get(mc.player.getId(), now(mc)).state().startTick() == this.modeStart, "before and after Shower"
            );
            HageQa.result(
               audit,
               "007_enters_and_returns_to_003",
               this.poses.showerEntry && this.poses.showerReturn,
               "held Spirit Dive pose blended into Shower at entry and back during recovery"
            );
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
         }
      );
      s.waitFor("half_form_releases", GAME, 0.0F, 8.0F, mc -> phase(mc, ClientModes.Phase.END));
      s.capture("spirit_dive_release", GAME, 0.0F);
      s.waitFor(
         "003_dismissal_pose_effect_and_audio",
         GAME,
         0.0F,
         6.0F,
         mc -> this.poses.dismissal
            && ClientYunoSound.decoded(mc.player.getId(), this.modeStart) > this.heldAudio
            && (CloverMoveVfxRenderer.lastQuads("/gale_off_a.png") > 0 || CloverMoveVfxRenderer.lastQuads("/ground_off.png") > 0)
      );
      s.waitFor("half_form_ends", GAME, 0.0F, 6.0F, mc -> ClientModes.get(mc.player.getId(), now(mc)) == null);
      s.action("cleanup", GAME, 0.0F, (mc, audit) -> {
         this.savedVolume.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            Entity entity = p.level().getEntity(this.target);
            if (entity != null) {
               entity.discard();
            }

            return null;
         });
      });
      s.done(GAME, 0.2F);
   }

   private void key(ClientAudit.Script s, String name, String move) {
      s.action(name + "_prepare_aim", GAME, 0.0F, (mc, audit) -> {
         this.trackingAim = true;
         this.steady[0] = 0;
         this.launches = this.hits = this.audio = this.arm = this.spellQuads = 0;
         if ("yuno_wind_blades_shower".equals(move)) {
            this.poses.resetShower();
         }

         this.maxLift = this.strafe = 0.0;
         this.minHealth = 180.0;
         this.casting = "";
      });
      s.waitFor(name + "_crosshair", GAME, 0.0F, 10.0F, mc -> this.steady[0] >= 10 && !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()));
      s.action(name + "_battle_key", GAME, 0.0F, (mc, audit) -> {
         HageQa.castPage(mc, move);
         this.casting = move;
      });
      s.waitFor(name + "_started", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), now(mc));
         if (cast != null && move.equals(cast.moveId())) {
            this.start = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
   }

   private void observe(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.player != null && this.home != null) {
         LivingEntity mob = this.dummy(mc);
         if (mob != null) {
            this.poses.sample(mc);
            if (this.trackingAim) {
               MagnaGrimoireScenario.aimAt(mc, mob.getBoundingBox().getCenter(), this.steady);
            }

            if (!this.casting.isEmpty()) {
               CastStartPayload cast = ClientCasts.active(mc.player.getId(), now(mc));
               if (cast != null && cast.moveId().equals(this.casting)) {
                  this.start = cast.startTick();
                  this.maxLift = Math.max(this.maxLift, mob.getY() - this.home.y);
                  this.minHealth = Math.min(this.minHealth, (double)mob.getHealth());
                  this.audio = Math.max(this.audio, ClientYunoSound.decoded(mc.player.getId(), this.start));
                  String t = this.casting;

                  String texture = switch (t) {
                     case "yuno_towering_tornado" -> "/tornado.png";
                     case "yuno_swift_white_hawk" -> "/hawk.png";
                     default -> "/knife.png";
                  };
                  this.spellQuads = Math.max(this.spellQuads, CloverMoveVfxRenderer.lastQuads(texture));
                  if ("yuno_wind_blades_shower".equals(this.casting)) {
                     long t = this.age(mc);
                     mc.options.keyRight.setDown(this.stride && t >= 38L && t < 53L);
                     if (t >= 38L && t <= 65L) {
                        this.strafe = Math.max(this.strafe, mc.player.position().subtract(this.home).horizontalDistance());
                     }

                     this.launches = Math.max(this.launches, this.knives(mc, -1));
                     this.hits = Math.max(this.hits, this.knives(mc, 1));
                     this.arm = Math.max(this.arm, CloverMoveVfxRenderer.lastHandQuads("/arm.png"));
                  }
               }
            }
         }
      }
   }

   private void audio(ClientAudit.Script s, String name) {
      s.waitFor(name + "_studio_audio", GAME, 0.0F, 5.0F, mc -> this.audio > 0);
   }

   private void recover(ClientAudit.Script s, String name, int ticks) {
      s.waitFor(name + "_recovered", GAME, 0.0F, 10.0F, mc -> this.age(mc) >= ticks);
      s.action(
         name + "_observed",
         GAME,
         0.0F,
         (mc, audit) -> {
            HageQa.result(audit, name + "_drawn_vfx", this.spellQuads > 0, this.spellQuads + " spell-textured quads");
            if (this.casting.equals("yuno_towering_tornado")) {
               HageQa.result(
                  audit,
                  "006_windup_to_eruption",
                  this.poses.tornadoLoad && this.poses.tornadoLift > 5.0,
                  "right palm above shoulder " + this.poses.tornadoLift + " px"
               );
            }

            if (this.casting.equals("yuno_swift_white_hawk")) {
               HageQa.result(audit, "002_raised_right_knee", this.poses.hawkKnee > 1.0, "right knee above left " + this.poses.hawkKnee + " px");
            }

            if (this.casting.equals("yuno_wind_blades_shower")) {
               this.poses.reportShower(audit, this.stride);
            }

            audit.log(
               name
                  + " measured health "
                  + this.minHealth
                  + ", target lift "
                  + this.maxLift
                  + ", sounds "
                  + this.audio
                  + ", impact "
                  + CloverMoveImpact.lastPos()
                  + ", dummy "
                  + this.dummy(mc).position()
                  + ", knives "
                  + this.launches
                  + ", hits "
                  + this.hits
                  + ", arm quads "
                  + this.arm
                  + ", strafe "
                  + this.strafe
            );
            this.trackingAim = false;
            this.casting = "";
            mc.options.keyRight.setDown(false);
         }
      );
   }

   private void resetTarget(ClientAudit.Script s, String name) {
      s.action(name + "_reset_dummy", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         LivingEntity mob = (LivingEntity)p.level().getEntity(this.target);
         mob.snapTo(this.home.x, this.home.y, this.home.z + 8.0, 180.0F, 0.0F);
         mob.setDeltaMovement(Vec3.ZERO);
         mob.setHealth(180.0F);
         CloverMana.fill(p);
         return null;
      }));
   }

   private static long now(Minecraft mc) {
      return mc.level.getGameTime();
   }

   private long age(Minecraft mc) {
      return now(mc) - this.start;
   }

   private LivingEntity dummy(Minecraft mc) {
      return (LivingEntity)mc.level.getEntity(this.target);
   }

   private int knives(Minecraft mc, int contact) {
      return CloverYunoShowerSource.receivedKnives(mc.player.getId(), this.start, contact);
   }

   private static boolean phase(Minecraft mc, ClientModes.Phase phase) {
      ClientModes.Mode mode = ClientModes.get(mc.player.getId(), now(mc));
      return mode != null && mode.phase(now(mc)) == phase;
   }

   private static double speed(Minecraft mc) {
      AttributeModifier modifier = mc.player.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(BlockClover.id("yuno_cast_speed"));
      return modifier == null ? 1.0 : 1.0 + modifier.amount();
   }
}
