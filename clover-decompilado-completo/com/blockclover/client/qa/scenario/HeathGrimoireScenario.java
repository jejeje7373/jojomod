package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.combat.ClientTakes;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientHeathEffects;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverVfxMove;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.client.ui.paint.CloverUiIcons;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverHeathScore;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.stats.CloverMana;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class HeathGrimoireScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1872;
   private Vec3 origin;
   private int enemy;
   private int ally;
   private int friendlyArrow;
   private int secondCaster;
   private long start;
   private long otherCast;
   private double stampPitch;
   private final HeathGrimoireScenario.FangBookHop fangHop = new HeathGrimoireScenario.FangBookHop();
   private float beforeImpact;
   private double mana;
   private final EnumMap<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
   private HeathGrimoireScenario.SavedPlayer saved;
   private CameraType oldView;
   private boolean oldBattle;
   private final boolean funeralRenderOnly;
   private final ArrayList<Mob> pausedMobs = new ArrayList<>();

   public HeathGrimoireScenario() {
      this(false);
   }

   public HeathGrimoireScenario(boolean funeralRenderOnly) {
      this.funeralRenderOnly = funeralRenderOnly;
   }

   @Override
   public String description() {
      return this.funeralRenderOnly
         ? "Rendered Ice Funeral swirl, backlash and return volley, followed by a Heavenly Ice Fang cast"
         : "Ice Magic pages, allied cover, Frost and Shatter, recorded audio and Funeral outcomes";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("loaded_player", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_needed", ClientAudit.AnyScreen.class, 0.0F, (mc, audit) -> {
         if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }
      });
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.2F, 25.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.gui.screen() == null;
      });
      s.action(
         "save_player",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.oldView = mc.options.getCameraType();
            this.oldBattle = BattleMode.on();
            this.saved = HageQa.onServer(
               mc,
               p -> {
                  MinecraftServer server = p.level().getServer();
                  GameRules rules = server.overworld().getGameRules();
                  HeathGrimoireScenario.SavedPlayer state = new HeathGrimoireScenario.SavedPlayer(
                     p.level().dimension(),
                     p.position(),
                     p.getYRot(),
                     p.getXRot(),
                     p.gameMode(),
                     p.getInventory().getSelectedSlot(),
                     p.getInventory().getItem(0).copy(),
                     p.getHealth(),
                     p.getFoodData().getFoodLevel(),
                     CloverMana.current(p),
                     p.getTeam() == null ? null : p.getTeam().getName(),
                     server.getWorldData().getDifficulty(),
                     (Boolean)rules.get(GameRules.SPAWN_MOBS)
                  );
                  rules.set(GameRules.SPAWN_MOBS, false, server);
                  server.setDifficulty(Difficulty.NORMAL, true);
                  return state;
               }
            );
         }
      );
      s.command("day", GAME, 0.0F, "time set noon");
      s.command("unfreeze_ticks", GAME, 0.0F, "tick unfreeze");
      s.command("site", GAME, 0.0F, "execute in minecraft:overworld run tp @a[limit=1] 1872.5 -60 1872.5");
      s.command("old_dummies", GAME, 0.0F, "kill @e[tag=clover_qa_heath]");
      s.action(
         "equip_ice_book",
         GAME,
         0.3F,
         (mc, audit) -> {
            CloverGrimoireItem item = (CloverGrimoireItem)BuiltInRegistries.ITEM.getValue(BlockClover.id("heath_grimoire"));
            HageQa.result(
               audit,
               "page_order",
               item.book().moves().stream().map(m -> m.id()).toList().equals(GrimoirePathRules.order("heath", CloverHeathKit.PAGES)),
               item.book().moves().toString()
            );
            this.origin = HageQa.onServer(mc, p -> {
               p.setGameMode(GameType.SURVIVAL);
               int y = p.level().getChunk(117, 117).getHeight(Types.MOTION_BLOCKING, 1872, 1872) + 1;
               Vec3 spot = new Vec3(1872.5, y, 1872.5);
               p.teleportTo(p.level(), spot.x, spot.y, spot.z, Set.of(), 0.0F, 0.0F, true);

               for (Mob mob : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48.0), m -> m instanceof Enemy && !m.isNoAi())) {
                  this.pausedMobs.add(mob);
                  mob.setNoAi(true);
               }

               p.getInventory().setSelectedSlot(0);
               p.getInventory().setItem(0, new ItemStack(item));
               p.setHealth(p.getMaxHealth());
               p.getFoodData().setFoodLevel(20);
               this.enemy = this.dummy(p, spot.add(0.0, 0.0, 7.0), false);
               this.ally = this.dummy(p, spot.add(1.5, 0.0, 6.5), true);
               return spot;
            });
            mc.player.getInventory().setSelectedSlot(0);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         }
      );
      s.command("team", GAME, 0.0F, "team add cloverQaIce");
      s.command("join_player", GAME, 0.0F, "team join cloverQaIce @a[limit=1]");
      s.command("join_ally", GAME, 0.0F, "team join cloverQaIce @e[tag=clover_qa_heath_ally]");
      s.waitFor("ally_on_casters_team", GAME, 0.0F, 5.0F, mc -> target(mc, this.ally) != null && target(mc, this.ally).isAlliedTo(mc.player));
      HageQa.drawBook(s, "heath_book", "heath");
      if (this.funeralRenderOnly) {
         this.funeralRender(s);
         this.restore(s);
      } else {
         s.waitFor("six_unique_pages", GAME, 0.0F, 12.0F, mc -> iconsReady());
         s.capture("ice_book_and_battle_pages", GAME, 0.0F);
         s.action("hold_guard", GAME, 0.0F, (mc, audit) -> mc.options.keyUse.setDown(true));
         s.waitFor("guard_raised", GAME, 0.0F, 5.0F, mc -> CloverHeathStatus.of(mc.player).guarding());
         s.action("let_go", GAME, 0.0F, (mc, audit) -> mc.options.keyUse.setDown(false));
         s.waitFor("guard_lowered", GAME, 0.0F, 5.0F, mc -> !CloverHeathStatus.of(mc.player).guarding());
         s.action("press_dodge", GAME, 0.0F, (mc, audit) -> KeyMapping.click(ClientMarsDefense.DODGE.getKey()));
         s.waitFor("dodge_displacement", GAME, 0.0F, 5.0F, mc -> mc.player.position().distanceTo(this.origin) > 2.0);
         s.action("return_to_firing_line", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), 0.0F, 0.0F, true);
            return null;
         }));
         s.action(
            "studio_recordings",
            GAME,
            0.0F,
            (mc, audit) -> {
               for (SoundSource bus : new SoundSource[]{SoundSource.MASTER, SoundSource.PLAYERS}) {
                  OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
                  this.volumes.put(bus, (Double)knob.get());
                  knob.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
               }

               Map<String, CloverHeathScore.Clip> clips = CloverHeathScore.BANK.clips();
               int decoded = 0;

               for (String key : clips.keySet()) {
                  try (InputStream in = mc.getResourceManager().open(BlockClover.id("sounds/" + key + ".ogg"))) {
                     JOrbisAudioStream stream = new JOrbisAudioStream(in);

                     try {
                        float[] peak = new float[]{0.0F};

                        while (stream.readChunk(sample -> peak[0] = Math.max(peak[0], Math.abs(sample)))) {
                        }

                        if (stream.getFormat().getChannels() == 1 && peak[0] > 1.0E-4F) {
                           decoded++;
                        }
                     } catch (Throwable var13) {
                        try {
                           stream.close();
                        } catch (Throwable var12) {
                           var13.addSuppressed(var12);
                        }

                        throw var13;
                     }

                     stream.close();
                  }
               }

               HageQa.result(
                  audit,
                  "six_scores",
                  CloverHeathScore.BANK.scores().keySet().containsAll(CloverHeathKit.PAGES) && clips.size() > 0 && decoded == clips.size(),
                  decoded + "/" + clips.size() + " recordings decoded"
               );
            }
         );
         s.action("six_native_frost_materials", GAME, 0.0F, HeathGrimoireScenario::checkSnow);
         s.action("observe_fang_book", GAME, 0.0F, (mc, audit) -> CloverBookFloatRenderer.observeMotion(sample -> {
            if (sample.entityId() == mc.player.getId()) {
               long now = mc.level.getGameTime();
               CastStartPayload cast = ClientCasts.active(mc.player.getId(), now);
               if (cast != null && "heath_heavenly_ice_fang".equals(cast.moveId())) {
                  double tick = now - cast.startTick() + (sample.holderTicks() - mc.player.tickCount);
                  this.fangHop.sample(cast.startTick(), tick, sample.book().y - sample.feet().y);
               }
            }
         }));
         HageQa.firstPersonRefused(s);
         this.cast(s, 0, "freeze");
         s.waitFor("cone_reaches_targets", GAME, 0.0F, 5.0F, mc -> this.age(mc) >= 36L);
         s.action(
            "cone_contacts",
            GAME,
            0.0F,
            (mc, audit) -> {
               audit.log(
                  "Cone "
                     + ClientHeathEffects.events(mc.player.getId(), this.start)
                        .stream()
                        .map(e -> e.event() + "@" + (e.tick() - this.start) + " " + e.pos() + " #" + e.targetId())
                        .toList()
               );

               for (int id : new int[]{this.enemy, this.ally}) {
                  LivingEntity fighter = target(mc, id);
                  if (fighter != null) {
                     audit.log(
                        "Fighter "
                           + id
                           + " at "
                           + fighter.position()
                           + " HP "
                           + fighter.getHealth()
                           + "/"
                           + fighter.getMaxHealth()
                           + " "
                           + CloverHeathStatus.of(fighter)
                           + " team "
                           + fighter.getTeam()
                     );
                  }
               }
            }
         );
         s.waitFor(
            "freeze_enemy_only",
            GAME,
            0.0F,
            10.0F,
            mc -> target(mc, this.enemy) != null
               && target(mc, this.ally) != null
               && CloverHeathStatus.of(target(mc, this.enemy)).frost() == 2
               && CloverHeathStatus.of(target(mc, this.ally)).frost() == 0
               && CombatStatusMarks.row(target(mc, this.enemy)).width() > 0
               && this.event(mc, "freeze")
               && target(mc, this.ally).getHealth() == target(mc, this.ally).getMaxHealth()
         );
         this.evidence(s, "ground_freeze", true);
         this.cast(s, 1, "fang");
         s.waitFor("three_frost", GAME, 0.0F, 10.0F, mc -> CloverHeathStatus.of(target(mc, this.enemy)).frost() == 3 && this.event(mc, "hit"));
         this.evidence(s, "heavenly_fang", false);
         this.cast(s, 2, "block");
         s.waitFor("gather_slows_caster", GAME, 0.0F, 5.0F, mc -> Math.abs(CloverHeathStatus.of(mc.player).castSpeed() - 0.45) < 0.001);
         s.waitFor(
            "rock_forming",
            GAME,
            0.0F,
            10.0F,
            mc -> this.age(mc) >= 47L && CloverHeathStatus.of(mc.player).castSpeed() == 0.0F && CloverMoveVfxRenderer.lastQuads() > 0
         );
         this.side(s, "ice_block_gather");
         s.waitFor("actual_shatter", GAME, 0.0F, 10.0F, mc -> this.event(mc, "shatter") && CloverHeathStatus.of(target(mc, this.enemy)).frost() == 0);
         this.evidence(s, "ice_block_impact", true);
         this.cast(s, 3, "cage");
         s.waitFor("hail_hits", GAME, 0.0F, 10.0F, mc -> this.event(mc, "hit") && CloverHeathStatus.of(target(mc, this.enemy)).frost() > 0);
         this.evidence(s, "cage_hail", true);
         this.cast(s, 4, "wall");
         s.waitFor("wall_solid", GAME, 0.0F, 9.0F, mc -> this.age(mc) >= 30L);
         s.action("hostile_arrow", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            Mob buddy = (Mob)p.level().getEntity(this.ally);
            buddy.snapTo(this.origin.x + 0.6, this.origin.y, this.origin.z + 0.3, 0.0F, 0.0F);
            Arrow arrow = (Arrow)EntityTypes.ARROW.create(p.level(), EntitySpawnReason.COMMAND);
            arrow.setOwner(p.level().getEntity(this.enemy));
            arrow.setNoGravity(true);
            arrow.setPos(buddy.position().add(0.0, 1.0, 5.0));
            arrow.setDeltaMovement(0.0, 0.0, -1.2);
            p.level().addFreshEntity(arrow);
            return null;
         }));
         s.waitFor(
            "intercept_before_ally",
            GAME,
            0.0F,
            7.0F,
            mc -> this.event(mc, "intercept") && target(mc, this.ally).getHealth() == target(mc, this.ally).getMaxHealth()
         );
         this.evidence(s, "ice_wall", true);
         s.action("ally_fires_out", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            Arrow arrow = (Arrow)EntityTypes.ARROW.create(p.level(), EntitySpawnReason.COMMAND);
            arrow.setOwner(p.level().getEntity(this.ally));
            arrow.setNoGravity(true);
            arrow.setPos(this.origin.add(0.6, 1.0, 0.8));
            arrow.setDeltaMovement(0.0, 0.0, 1.2);
            p.level().addFreshEntity(arrow);
            this.friendlyArrow = arrow.getId();
            return null;
         }));
         s.waitFor("allied_arrow_crosses_solid_wall", GAME, 0.0F, 4.0F, mc -> {
            Entity arrow = mc.level.getEntity(this.friendlyArrow);
            return arrow != null && arrow.getZ() > this.origin.z + 3.6;
         });
         s.action("clear_test_arrow", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            Entity arrow = p.level().getEntity(this.friendlyArrow);
            if (arrow != null) {
               arrow.discard();
            }

            return null;
         }));
         this.cast(s, 5, "funeral");
         s.waitFor("funeral_listening", GAME, 0.0F, 7.0F, mc -> this.age(mc) >= 13L && CloverHeathStatus.of(mc.player).funeralEnd() > mc.level.getGameTime());
         s.action("attacker_lands_hit", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            p.invulnerableTime = 0;
            p.hurtServer(p.level(), p.damageSources().mobAttack((LivingEntity)p.level().getEntity(this.enemy)), 8.0F);
            return null;
         }));
         s.waitFor("mantle_stores_damage", GAME, 0.0F, 7.0F, mc -> CloverHeathStatus.of(mc.player).charge() >= 4.0F && this.event(mc, "charge"));
         this.side(s, "ice_funeral_mantle");
         s.waitFor("return_volley_hits_attacker", GAME, 0.0F, 9.0F, mc -> this.event(mc, "impact"));
         s.action("charged_funeral_release_pose", GAME, 0.0F, (mc, audit) -> checkFuneralHand(mc, audit, false));
         this.evidence(s, "ice_funeral_volley", true);
         this.cast(s, 1, "fang_peel");
         s.waitFor("fang_keeps_caster_mobile", GAME, 0.0F, 5.0F, mc -> CloverHeathStatus.of(mc.player).castSpeed() == 1.0F);
         s.waitFor("fang_raises_enemy", GAME, 0.0F, 9.0F, mc -> this.event(mc, "lift") && target(mc, this.enemy).getY() > this.origin.y + 1.0);
         s.capture("heavenly_fang_launch", GAME, 0.0F);
         s.waitFor("fang_lands_enemy", GAME, 0.0F, 8.0F, mc -> this.event(mc, "land"));
         s.action("fang_book_follows_hop", GAME, 0.0F, (mc, audit) -> {
            CloverBookFloatRenderer.observeMotion(null);
            this.fangHop.verify(audit, "third_person");
         });
         s.waitFor("funeral_available_again", GAME, 0.0F, 23.0F, mc -> CloverHeathKit.cooldownLeft(mc.player, "heath_ice_funeral", 0.0F) == 0.0F);
         this.cast(s, 5, "failed_funeral");
         s.waitFor(
            "no_hit_backlash",
            GAME,
            0.0F,
            9.0F,
            mc -> this.event(mc, "backlash") && !this.event(mc, "launch") && CloverHeathStatus.of(mc.player).stunEnd() > mc.level.getGameTime()
         );
         this.evidence(s, "funeral_backlash", false);
         s.waitFor("backlash_recoil", GAME, 0.0F, 3.0F, mc -> this.age(mc) >= 57L && CloverHeathStatus.of(mc.player).stunEnd() > mc.level.getGameTime());
         s.action("failed_funeral_drops_hand", GAME, 0.0F, (mc, audit) -> checkFuneralHand(mc, audit, true));
         s.capture("ice_funeral_backlash", GAME, 0.0F);
         s.action("second_caster_launches_boulder", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            LivingEntity opponent = (LivingEntity)p.level().getEntity(this.enemy);
            this.secondCaster = this.dummy(p, opponent.position().add(5.0, 0.0, -8.0), false);
            Mob thrower = (Mob)p.level().getEntity(this.secondCaster);
            this.otherCast = p.level().getGameTime();
            this.beforeImpact = opponent.getHealth();
            HageQa.result(audit, "npc_can_cast_ice_block", CloverHeathCombat.npcCast(thrower, "heath_ice_block", opponent::position), "field spell");
            return null;
         }));
         s.waitFor(
            "boulder_left_caster",
            GAME,
            0.0F,
            7.0F,
            mc -> ClientHeathEffects.events(this.secondCaster, this.otherCast).stream().anyMatch(e -> e.event().equals("release"))
         );
         s.action("thrower_falls_during_flight", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            p.level().getEntity(this.secondCaster).kill(p.level());
            return null;
         }));
         s.waitFor(
            "launched_boulder_finishes",
            GAME,
            0.0F,
            5.0F,
            mc -> target(mc, this.enemy).getHealth() < this.beforeImpact
               && ClientHeathEffects.events(this.secondCaster, this.otherCast).stream().anyMatch(e -> e.event().equals("hit") && e.targetId() == this.enemy)
         );
         this.cast(s, 0, "freeze_profile");
         s.action("frame_heel_strike", GAME, 0.0F, (mc, audit) -> {
            setCamera(mc, this.origin.add(3.6, 0.1, 1.8), this.origin.add(0.0, 1.0, 0.5));
            this.stampPitch = Double.NaN;
            CharacterRenderer.observeSwordDraws((now, yaw, clip, pose, partial) -> {
               double tick = now - this.start;
               if (pose != null && "move:heath_ground_freeze".equals(clip) && !(tick < 16.0) && !(tick > 21.0)) {
                  Vector3f hip = pose.boneMatrix("bipedBody", 12.0F, new Matrix4f()).transformPosition(new Vector3f(0.0F, 12.0F, 0.0F));
                  Vector3f neck = pose.boneMatrix("bipedBody", 24.0F, new Matrix4f()).transformPosition(new Vector3f(0.0F, 24.0F, 0.0F));
                  this.stampPitch = Math.toDegrees(Math.atan2(hip.z - neck.z, neck.y - hip.y));
               }
            });
         });
         s.waitFor("forward_weight_on_stamp", GAME, 0.0F, 4.0F, mc -> Double.isFinite(this.stampPitch));
         s.capture("ground_freeze_stamp_profile", GAME, 0.0F);
         s.action(
            "widen_to_frost_banks",
            GAME,
            0.0F,
            (mc, audit) -> {
               CharacterRenderer.observeSwordDraws(null);
               HageQa.result(
                  audit, "forward_stamp", this.stampPitch > 5.0 && this.stampPitch < 15.0, "hip-to-neck angle " + this.stampPitch + " degrees toward the cast"
               );
               setCamera(mc, this.origin.add(6.5, 4.0, -2.5), this.origin.add(0.0, 0.4, 6.0));
            }
         );
         s.waitFor("ground_fog_drawn", GAME, 0.0F, 8.0F, mc -> this.age(mc) >= 72L && CloverMoveVfxRenderer.lastQuads("heath_ground_freeze/lanefog.png") > 0);
         s.capture("ground_freeze_blue_white_fog", GAME, 0.0F);
         this.restore(s);
      }
   }

   private void restore(ClientAudit.Script s) {
      s.command("remove_team", GAME, 0.0F, "team remove cloverQaIce");
      s.command("remove_dummies", GAME, 0.0F, "kill @e[tag=clover_qa_heath]");
      s.action("restore", GAME, 0.0F, (mc, audit) -> {
         this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
         if (BattleMode.on() != this.oldBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.oldView);
         HageQa.onServer(mc, p -> {
            MinecraftServer server = p.level().getServer();
            this.pausedMobs.stream().filter(LivingEntity::isAlive).forEach(m -> m.setNoAi(false));
            server.overworld().getGameRules().set(GameRules.SPAWN_MOBS, this.saved.spawns(), server);
            server.setDifficulty(this.saved.difficulty(), true);
            ServerScoreboard board = p.level().getScoreboard();
            if (this.saved.team() != null && board.getPlayerTeam(this.saved.team()) != null) {
               board.addPlayerToTeam(p.getScoreboardName(), board.getPlayerTeam(this.saved.team()));
            }

            p.getInventory().setItem(0, this.saved.first());
            p.getInventory().setSelectedSlot(this.saved.slot());
            p.setGameMode(this.saved.mode());
            p.setHealth(this.saved.hp());
            p.getFoodData().setFoodLevel(this.saved.food());
            CloverMana.set(p, this.saved.mana());
            Vec3 at = this.saved.position();
            return p.teleportTo(server.getLevel(this.saved.dimension()), at.x, at.y, at.z, Set.of(), this.saved.yaw(), this.saved.pitch(), true);
         });
      });
      s.done(GAME, 0.1F);
   }

   private void funeralRender(ClientAudit.Script s) {
      s.waitFor(
         "funeral_and_fang_ready",
         GAME,
         0.0F,
         18.0F,
         mc -> CloverHeathKit.cooldownLeft(mc.player, "heath_ice_funeral", 0.0F) == 0.0F
            && CloverHeathKit.cooldownLeft(mc.player, "heath_heavenly_ice_fang", 0.0F) == 0.0F
      );
      this.cast(s, 5, "unanswered_funeral");
      this.sheet(s, "unanswered_swirl", 27, "heath_ice_funeral/snow_streams.png");
      s.waitFor("backlash_received", GAME, 0.0F, 8.0F, mc -> this.event(mc, "backlash"));
      this.sheet(s, "backlash_rime", 57, "heath_ice_funeral/ankle_rime.png");
      s.waitFor("funeral_page_recovered", GAME, 0.0F, 22.0F, mc -> CloverHeathKit.cooldownLeft(mc.player, "heath_ice_funeral", 0.0F) == 0.0F);
      this.cast(s, 5, "charged_funeral");
      s.waitFor("counter_taking_damage", GAME, 0.0F, 6.0F, mc -> this.age(mc) >= 15L && CloverHeathStatus.of(mc.player).funeralEnd() > mc.level.getGameTime());
      s.action(
         "attacker_hits_caster",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               LivingEntity attacker = (LivingEntity)p.level().getEntity(this.enemy);
               attacker.snapTo(p.getX() - 1.7, p.getY(), p.getZ() + 0.6, -90.0F, 0.0F);
               MobEffectInstance resistance = p.getEffect(MobEffects.RESISTANCE);
               float hp = p.getHealth();
               float absorption = p.getAbsorptionAmount();
               CloverHeathStatus stance = CloverHeathStatus.of(p);
               long now = p.level().getGameTime();
               if (resistance != null) {
                  p.removeEffect(MobEffects.RESISTANCE);
               }

               boolean accepted;
               try {
                  p.invulnerableTime = 0;
                  accepted = p.hurtServer(p.level(), p.damageSources().mobAttack(attacker), 8.0F);
               } finally {
                  if (resistance != null) {
                     p.addEffect(resistance);
                  }
               }

               HageQa.result(
                  log,
                  "counter_received_melee_damage",
                  accepted && hp - p.getHealth() >= 4.0F && stance.funeralEnd() > now && CloverHeathStatus.of(p).charge() >= 4.0F,
                  "tick="
                     + now
                     + " castAge="
                     + (now - this.start)
                     + " stanceEnd="
                     + stance.funeralEnd()
                     + " attacker="
                     + attacker.getId()
                     + " allied="
                     + attacker.isAlliedTo(p)
                     + " distance="
                     + attacker.distanceTo(p)
                     + " accepted="
                     + accepted
                     + " hp="
                     + hp
                     + "->"
                     + p.getHealth()
                     + " absorption="
                     + absorption
                     + "->"
                     + p.getAbsorptionAmount()
                     + " charge="
                     + CloverHeathStatus.of(p).charge()
                     + " resistanceAmplifierAtSetup="
                     + (resistance == null ? -1 : resistance.getAmplifier())
               );
               return null;
            }
         )
      );
      s.waitFor("received_charge", GAME, 0.0F, 5.0F, mc -> this.event(mc, "charge"));
      this.sheet(s, "charged_mantle", 37, "heath_ice_funeral/rime_mantle.png");
      s.waitFor("return_shard_launched", GAME, 0.0F, 5.0F, mc -> this.event(mc, "launch"));
      this.sheet(s, "return_shard", 55, "heath_ice_funeral/lance.png");
      s.waitFor("returned_ice_hits_attacker", GAME, 0.0F, 7.0F, mc -> this.event(mc, "impact"));
      s.waitFor("recover_after_volley", GAME, 0.0F, 9.0F, mc -> this.age(mc) >= CloverHeathKit.page("heath_ice_funeral").end());
      this.cast(s, 1, "subsequent_fang");
      this.sheet(s, "fang_eruption_after_funeral", 35, "heath_heavenly_ice_fang/fang.png");
   }

   private void sheet(ClientAudit.Script s, String name, int tick, String texture) {
      s.waitFor(name + "_frame", GAME, 0.0F, 8.0F, mc -> this.age(mc) >= tick);
      s.action(
         name + "_draw",
         GAME,
         0.0F,
         (mc, log) -> {
            int drawn = CloverMoveVfxRenderer.lastQuads(texture);
            boolean disabled = CloverMoveVfxRenderer.suppressed();
            HageQa.result(
               log,
               name,
               !disabled && drawn > 0,
               "cast=" + this.start + " age=" + this.age(mc) + " texture=" + texture + " quads=" + drawn + " suppressed=" + disabled
            );
         }
      );
      s.capture(name, GAME, 0.0F);
   }

   private int dummy(ServerPlayer p, Vec3 pos, boolean friendly) {
      Husk mob = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      mob.setNoAi(true);
      mob.setPersistenceRequired();
      mob.addTag("clover_qa_heath");
      if (friendly) {
         mob.addTag("clover_qa_heath_ally");
      }

      mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(150.0);
      mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      mob.setHealth(150.0F);
      mob.snapTo(pos.x, pos.y, pos.z, 180.0F, 0.0F);
      p.level().addFreshEntity(mob);
      return mob.getId();
   }

   private static boolean iconsReady() {
      MoveBarPaint.Bar bar = BattleMode.bar();
      if (bar != null && bar.open() >= 6) {
         HashSet<String> distinct = new HashSet<>();
         List<String> pages = GrimoirePathRules.order("heath", CloverHeathKit.PAGES);

         for (int i = 0; i < pages.size(); i++) {
            String id = pages.get(i);
            String[] art = CloverUiIcons.get("moves", id);
            if (!id.equals(bar.slots().get(i).icon())
               || bar.slots().get(i).tint() == MoveBarPaint.Tint.LOCKED
               || art == null
               || art.length != 16
               || Arrays.stream(art).anyMatch(row -> row.length() != 16)
               || !distinct.add(String.join("", art))) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static LivingEntity target(Minecraft mc, int id) {
      return (LivingEntity)mc.level.getEntity(id);
   }

   private static void checkFuneralHand(Minecraft mc, ClientAudit.Script audit, boolean backlash) {
      ClientTakes.Play cast = ClientTakes.of(mc.player, mc.level.getGameTime());
      ClientSwordLocomotion.Frame shown = ClientSwordLocomotion.sample(mc.player, 0.0F);
      if (cast != null && "heath_ice_funeral".equals(cast.moveId()) && shown != null && shown.clipId().equals("move:heath_ice_funeral")) {
         ComboOneMotion.Pose volley = ComboOneMotion.take(cast.rig().takes(1).pose(cast.tick(), null, 0.0), false);
         float drop = gripY(volley) - gripY(shown.pose());
         HageQa.result(
            audit,
            backlash ? "backlash_lowers_grip" : "charged_grip_follows_volley",
            backlash ? drop > 4.0F : Math.abs(drop) < 0.5,
            "tick " + cast.tick() + ", right grip " + drop + " px below authored volley"
         );
      } else {
         audit.fail("Funeral outcome has no active cast pose");
      }
   }

   private static float gripY(ComboOneMotion.Pose pose) {
      return pose.boneMatrix("bipedRightForearm", 13.3F, new Matrix4f()).transformPosition(new Vector3f(6.0F, 13.3F, 0.0F)).y;
   }

   private static void checkSnow(Minecraft mc, ClientAudit.Script audit) throws IOException {
      String[] sheets = new String[]{"lanefog", "fracture_powder", "plume", "dryice", "wall_dry_ice", "funeral_vapour"};

      for (int i = 0; i < sheets.length; i++) {
         String id = CloverHeathKit.PAGES.get(i);
         String suffix = "/" + sheets[i] + ".png";
         CloverVfxMove move = CloverMoveVfxRenderer.move(id);
         if (move == null) {
            throw new IOException("Missing native move " + id);
         }

         CloverVfxMove.Tex tex = move.layers()
            .stream()
            .filter(layer -> layer.slot() >= 0)
            .map(layer -> move.textures().get(layer.slot()))
            .filter(t -> t.sheet().getPath().endsWith(suffix))
            .findFirst()
            .orElseThrow();
         long painted = 0L;
         long blue = 0L;
         long white = 0L;

         try (InputStream stream = mc.getResourceManager().open(tex.sheet())) {
            NativeImage img = NativeImage.read(stream);

            try {
               for (int y = 0; y < img.getHeight(); y++) {
                  for (int x = 0; x < img.getWidth(); x++) {
                     int argb = img.getPixel(x, y);
                     int a = argb >>> 24;
                     int r = argb >>> 16 & 0xFF;
                     int g = argb >>> 8 & 0xFF;
                     int b = argb & 0xFF;
                     painted += a;
                     if (b - r >= 55 && g > r && b >= g) {
                        blue += a;
                     }

                     int darkest = Math.min(r, Math.min(g, b));
                     if (darkest > 210 && Math.max(r, Math.max(g, b)) - darkest < 30) {
                        white += a;
                     }
                  }
               }
            } catch (Throwable var26) {
               if (img != null) {
                  try {
                     img.close();
                  } catch (Throwable var25) {
                     var26.addSuppressed(var25);
                  }
               }

               throw var26;
            }

            if (img != null) {
               img.close();
            }
         }

         HageQa.result(
            audit,
            id + "_snow",
            blue > painted * 0.25 && white > painted * 0.08,
            tex.sheet() + " visible blue " + blue * 100L / Math.max(1L, painted) + "%, white " + white * 100L / Math.max(1L, painted) + "%"
         );
      }
   }

   private long age(Minecraft mc) {
      return mc.level.getGameTime() - this.start;
   }

   private boolean event(Minecraft mc, String kind) {
      return ClientHeathEffects.events(mc.player.getId(), this.start).stream().anyMatch(e -> kind.equals(e.event()));
   }

   private void cast(ClientAudit.Script s, int slot, String name) {
      String id = CloverHeathKit.PAGES.get(slot);
      long[] draws = new long[]{0L};
      s.action(name + "_setup", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         draws[0] = CharacterRenderer.locomotionDraws().bodies();
         this.mana = HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return CloverMana.current(p);
         });
      });
      int[] steady = new int[]{0};
      s.waitFor(name + "_aim", GAME, 0.1F, 10.0F, mc -> {
         Vec3 point = this.origin.add(0.0, 0.12, 7.0);
         return ShoulderAimScenario.aimAt(mc, point, steady);
      });
      s.action(name + "_press", GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, id));
      s.waitFor(name + "_accepted", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload c = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (c == null || !id.equals(c.moveId()) || c.startTick() == this.start) {
            return false;
         } else if (!(CloverHeathKit.cooldownLeft(mc.player, id, 0.0F) <= 0.0F) && !(CloverMana.current(mc.player) >= this.mana)) {
            this.start = c.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor(name + "_authored_cast", GAME, 0.0F, 5.0F, mc -> {
         ClientTakes.Play play = ClientTakes.of(mc.player, mc.level.getGameTime());
         if (play != null && id.equals(play.moveId()) && play.cast() != null && play.cast().startTick() == this.start) {
            CloverUnrealMove.Pose pose = play.posed(mc.player, mc.level.getGameTime());
            if (!("mv_" + id + (id.equals("heath_heavenly_ice_fang") ? "_manny" : "")).equals(pose.take().id())) {
               return false;
            } else {
               CharacterRenderer.LocomotionDraws submitted = CharacterRenderer.locomotionDraws();
               return submitted.bodies() > draws[0] && ("move:" + id).equals(submitted.bodyClip());
            }
         } else {
            return false;
         }
      });
   }

   private void evidence(ClientAudit.Script s, String name, boolean shot) {
      s.waitFor(
         name + "_sound_and_art",
         GAME,
         0.0F,
         8.0F,
         mc -> ClientHeathEffects.submittedCues(mc.player.getId(), this.start) > 0
            && ClientHeathEffects.decodedCues(mc.player.getId(), this.start) > 0
            && CloverMoveVfxRenderer.lastQuads() > 0
      );
      if (shot) {
         s.capture(name, GAME, 0.0F);
      }
   }

   private void side(ClientAudit.Script s, String name) {
      s.action(name + "_camera", GAME, 0.0F, (mc, audit) -> setCamera(mc, this.origin.add(9.0, 1.1, 4.0), this.origin.add(0.0, 2.1, 3.5)));
      s.capture(name, GAME, 0.08F);
      s.action(name + "_normal_camera", GAME, 0.0F, (mc, audit) -> mc.setCameraEntity(mc.player));
   }

   private static void setCamera(Minecraft mc, Vec3 pos, Vec3 look) {
      float[] rot = CloverAimMath.rotation(look.subtract(pos.add(0.0, 1.6, 0.0)));
      ArmorStand camera = new ArmorStand(mc.level, pos.x, pos.y, pos.z);
      camera.snapTo(pos.x, pos.y, pos.z, rot[0], rot[1]);
      camera.setYHeadRot(rot[0]);
      mc.setCameraEntity(camera);
   }

   private static final class FangBookHop {
      private long start = Long.MIN_VALUE;
      private double rest = Double.NaN;
      private double expected;
      private double rise;

      void sample(long castStart, double tick, double bookHeight) {
         if (this.start != castStart) {
            this.start = castStart;
            this.rest = Double.NaN;
            this.expected = 0.0;
         }

         if (tick >= 8.0 && tick <= 21.0) {
            this.rest = bookHeight;
         }

         if (!(tick < 24.0) && !(tick > 32.0) && Double.isFinite(this.rest)) {
            CloverCastRigCore rig = CloverPlayerAnimations.rig("heath_heavenly_ice_fang");
            if (rig != null) {
               double lift = rig.takes(1).lift(tick);
               if (lift > this.expected) {
                  this.expected = lift;
                  this.rise = bookHeight - this.rest;
               }
            }
         }
      }

      void verify(ClientAudit.Script audit, String view) {
         HageQa.result(
            audit,
            view + "_fang_book_hop",
            this.expected > 0.8 && Math.abs(this.rise - this.expected) < 0.13,
            "rendered book rose " + this.rise + " blocks, take lift " + this.expected + " (includes the book's idle bob)"
         );
      }
   }

   private record SavedPlayer(
      ResourceKey<Level> dimension,
      Vec3 position,
      float yaw,
      float pitch,
      GameType mode,
      int slot,
      ItemStack first,
      float hp,
      int food,
      double mana,
      String team,
      Difficulty difficulty,
      boolean spawns
   ) {
   }
}
