package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverMeleeFocus;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.ComboOneCamera;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.MeleeContactShape;
import com.blockclover.magic.CloverMeleeCombo;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class UnrealMeleeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final float[] AIM = new float[]{0.0F, 95.0F, -165.0F, -60.0F, 60.0F};
   private static final Map<String, Integer> AIR = Map.of("melee_air_short", 2, "melee_air_sweep", 3);
   private final Map<String, Integer> channels = new ConcurrentHashMap<>();
   private final Map<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
   private final Mob[] targets = new Mob[5];
   private final float[] targetDamage = new float[5];
   private CameraType camera;
   private ItemStack item;
   private ItemStack offhand;
   private GameType mode;
   private boolean flying;
   private int food;
   private long baselineSwordDraws;
   private double savedEffectScale;
   private double sprintLaunchZ;
   private double strafeOriginX;
   private double repositionedX;
   private long movingStrikeStart;
   private final Map<String, Double> cameraMotion = new HashMap<>();
   private final Consumer<Post> observeCamera = event -> {
      String clip = ComboOneCamera.lastMeleeClip();
      if (!clip.isEmpty()) {
         this.cameraMotion.merge(clip, ComboOneCamera.thirdPersonDisplacement(), Math::max);
      }
   };
   private final Consumer<PlaySoundSourceEvent> listen = event -> {
      Identifier id = event.getSound().getIdentifier();
      if (id.getNamespace().equals("blockclover") && (id.getPath().startsWith("moves/melee_") || id.getPath().startsWith("moves/brawl_"))) {
         this.channels.merge(id.getPath().substring(6), 1, Integer::sum);
      }
   };

   @Override
   public String description() {
      return "Native empty-hand M1, aimed roots, four contacts, hit/miss audio and locomotion";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   private static int step(Minecraft mc) {
      MeleeComboChain.State state = CloverMeleeCombo.state(mc.player);
      return state.active(mc.level.getGameTime()) ? state.step() : -1;
   }

   private static void aim(Minecraft mc, float yaw) {
      mc.player.setYRot(yaw);
      mc.player.yRotO = yaw;
      mc.player.setYHeadRot(yaw);
      mc.player.setXRot(-30.0F);
      mc.player.xRotO = -30.0F;
   }

   private static void click(Minecraft mc, float yaw) {
      aim(mc, yaw);
      KeyMapping.click(mc.options.keyAttack.getKey());
   }

   private static String drawn() {
      return CharacterRenderer.locomotionDraws().bodyClip();
   }

   private void stageTarget(ServerPlayer p, int strike) {
      MeleeComboChain.State state = CloverMeleeCombo.state(p);
      if (state.step() != strike) {
         throw new IllegalStateException("Missing server strike " + strike);
      } else {
         Vector3f root = ComboOneMotion.locomotionTravel(MeleeComboChain.clip(strike), MeleeComboChain.contactFrame(strike) / 60.0, new Vector3f());
         double yaw = Math.toRadians(state.yaw());
         double scale = 0.9375 * p.getScale() / 16.0;
         Vec3 feet = new Vec3(
            state.x() - Math.cos(yaw) * scale * root.x + Math.sin(yaw) * scale * root.z,
            p.getY(),
            state.z() - Math.sin(yaw) * scale * root.x - Math.cos(yaw) * scale * root.z
         );
         Vec3 center = MeleeContactShape.at(strike, MeleeComboChain.contactFrame(strike) / 60.0, feet, state.yaw(), p.getScale()).center();
         Cow mob = (Cow)EntityTypes.COW.create(p.level(), EntitySpawnReason.COMMAND);
         mob.setNoAi(true);
         mob.setPersistenceRequired();
         mob.setNoGravity(true);
         AttributeInstance maxHealth = mob.getAttribute(Attributes.MAX_HEALTH);
         if (maxHealth != null) {
            maxHealth.setBaseValue(40.0);
         }

         mob.setHealth(40.0F);
         mob.snapTo(center.x, Math.max(p.getY(), center.y - mob.getBbHeight() * 0.5), center.z, 0.0F, 0.0F);
         p.level().addFreshEntity(mob);
         this.targets[strike] = mob;
      }
   }

   private void chain(ClientAudit.Script s, boolean withTargets) {
      String trial = withTargets ? "hit" : "miss";
      s.action(trial + "_first_click", GAME, 0.25F, (mc, script) -> {
         this.channels.clear();
         click(mc, AIM[0]);
      });

      for (int i = 0; i < 5; i++) {
         int strike = i;
         s.waitFor(trial + "_submitted_pose_" + i, GAME, 0.0F, 4.0F, mc -> step(mc) == strike && drawn().equals(MeleeComboChain.clip(strike)));
         s.action(
            trial + "_server_heading_" + i,
            GAME,
            0.0F,
            (mc, script) -> {
               float yaw = HageQa.onServer(mc, p -> {
                  if (withTargets) {
                     this.stageTarget(p, strike);
                  }

                  return CloverMeleeCombo.state(p).yaw();
               });
               HageQa.result(
                  script,
                  trial + "_click_heading_" + strike,
                  Math.abs(Mth.wrapDegrees(yaw - AIM[strike])) < 2.0F,
                  "requested " + AIM[strike] + ", accepted " + yaw
               );
               if (!withTargets && strike + 1 < AIM.length) {
                  click(mc, AIM[strike + 1]);
               }
            }
         );
         if (withTargets && strike + 1 < AIM.length) {
            s.waitFor(
               trial + "_contact_landed_" + strike,
               GAME,
               0.0F,
               2.0F,
               mc -> {
                  MeleeComboChain.State state = CloverMeleeCombo.state(mc.player);
                  return state.step() == strike
                     && CloverMeleeFocus.of(mc.player).strikeStart() == state.startFrame()
                     && state.localFrames(mc.level.getGameTime()) >= MeleeComboChain.chainFrames(strike);
               }
            );
            s.action(trial + "_next_click_" + strike, GAME, 0.0F, (mc, script) -> {
               if (strike >= 1) {
                  HageQa.onServer(mc, p -> {
                     Mob old = this.targets[strike - 1];
                     if (old != null) {
                        this.targetDamage[strike - 1] = old.getMaxHealth() - old.getHealth();
                        old.discard();
                        this.targets[strike - 1] = null;
                     }

                     return null;
                  });
               }

               CloverShoulderAim.meleeIndicatorTarget(mc.player);
               click(mc, AIM[strike + 1]);
            });
         }

         if (!withTargets && i >= 2) {
            s.waitFor(
               "contact_pose_" + i,
               GAME,
               0.0F,
               3.0F,
               mc -> step(mc) == strike && CloverMeleeCombo.state(mc.player).localFrames(mc.level.getGameTime()) >= MeleeComboChain.contactFrame(strike) - 5
            );
            s.capture("empty_hand_strike_" + (i + 1), GAME, 0.0F);
         }
      }

      s.waitFor(trial + "_settles", GAME, 0.0F, 6.0F, mc -> step(mc) < 0);
      s.action(trial + "_audio_and_damage", GAME, 0.25F, (mc, script) -> {
         HashMap<String, Integer> expected = new HashMap<>(AIR);
         if (withTargets) {
            for (String hit : List.of("melee_punch_snap", "melee_punch_body", "melee_punch_body", "melee_punch_body", "melee_punch_heavy")) {
               expected.merge(hit, 1, Integer::sum);
            }

            List<Float> damage = HageQa.onServer(mc, p -> {
               ArrayList<Float> list = new ArrayList<>(5);

               for (int k = 0; k < 5; k++) {
                  if (this.targets[k] != null) {
                     this.targetDamage[k] = this.targets[k].getMaxHealth() - this.targets[k].getHealth();
                     this.targets[k].discard();
                     this.targets[k] = null;
                  }

                  list.add(this.targetDamage[k]);
               }

               return list;
            });
            HageQa.result(script, "each_strike_damaged_its_own_target", damage.stream().allMatch(d -> d > 0.0F), damage.toString());
         }

         HageQa.result(script, trial + "_decoded_sounds", expected.equals(this.channels), this.channels.toString());
      });
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("respawn_if_needed", ClientAudit.AnyScreen.class, 0.2F, (mc, script) -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
         }
      });
      s.action("prepare_empty_main_hand", GAME, 0.3F, (mc, script) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.savedEffectScale = (Double)mc.options.screenEffectScale().get();
         mc.options.screenEffectScale().set(1.0);
         NeoForge.EVENT_BUS.addListener(Post.class, this.observeCamera);

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS)) {
            OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
            this.volumes.put(bus, (Double)knob.get());
            knob.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
         }

         NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.listen);
         HageQa.onServer(mc, p -> {
            ServerLevel level = p.level().getServer().overworld();
            this.item = p.getMainHandItem().copy();
            this.offhand = p.getOffhandItem().copy();
            this.mode = p.gameMode.getGameModeForPlayer();
            this.flying = p.getAbilities().flying;
            this.food = p.getFoodData().getFoodLevel();
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            int y = level.getChunk(27, 24).getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 0, 12) + 1;
            Vec3 arena = new Vec3(432.5, y, 396.5);

            for (Entity mob : level.getEntities(p, new AABB(arena, arena).inflate(48.0))) {
               mob.discard();
            }

            CloverMeleeFocus.clear(p);
            p.teleportTo(level, 432.5, y, 396.5, Set.of(), 0.0F, -30.0F, true);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.inventoryMenu.broadcastChanges();
            return null;
         });
      });
      s.waitFor("rendered_unarmed_idle", GAME, 0.0F, 16.0F, mc -> mc.player.onGround() && drawn().equals("ue_melee_s2_idle"));
      s.action("record_equipment_draws", GAME, 0.0F, (mc, script) -> this.baselineSwordDraws = CharacterRenderer.worldSwordSubmits());
      s.action("standing_jump", GAME, 0.0F, (mc, script) -> mc.options.keyJump.setDown(true));
      s.waitFor("standing_upright_push_off", GAME, 0.0F, 4.0F, mc -> !mc.player.onGround() && drawn().equals("ue_melee_s2_jump_0_start"));
      s.action("release_standing_jump", GAME, 0.0F, (mc, script) -> mc.options.keyJump.setDown(false));
      s.waitFor("standing_upright_landing", GAME, 0.0F, 4.0F, mc -> mc.player.onGround() && drawn().equals("ue_melee_s2_jump_0_end"));
      s.action("walk_forward", GAME, 0.0F, (mc, script) -> mc.options.keyUp.setDown(true));
      s.waitFor("walk_cycle_in_motion", GAME, 0.0F, 5.0F, mc -> drawn().contains("walk_f_0_loop"));
      s.action("sprint", GAME, 0.0F, (mc, script) -> mc.options.keySprint.setDown(true));
      s.waitFor("fast_sprint_cycle", GAME, 0.0F, 5.0F, mc -> mc.player.isSprinting() && drawn().contains("run_fast_loop"));
      s.action("jump_during_sprint", GAME, 0.0F, (mc, script) -> {
         this.sprintLaunchZ = mc.player.getZ();
         mc.options.keyJump.setDown(true);
      });
      s.waitFor("sprint_uses_upright_push_off", GAME, 0.0F, 4.0F, mc -> !mc.player.onGround() && drawn().equals("ue_melee_s2_jump_0_start"));
      s.action("release_jump", GAME, 0.0F, (mc, script) -> mc.options.keyJump.setDown(false));
      s.waitFor("grounded_feet_resume", GAME, 0.0F, 5.0F, mc -> mc.player.onGround() && drawn().contains("run_fast_loop"));
      s.check("sprint_jump_kept_forward_travel", GAME, 0.0F, mc -> mc.player.getZ() - this.sprintLaunchZ > 1.0);
      s.action("release_movement", GAME, 0.0F, (mc, script) -> {
         mc.options.keySprint.setDown(false);
         mc.options.keyUp.setDown(false);
      });
      s.waitFor("movement_settled", GAME, 0.0F, 5.0F, mc -> drawn().equals("ue_melee_s2_idle"));
      s.action("one_press", GAME, 0.0F, (mc, script) -> {
         this.channels.clear();
         click(mc, 0.0F);
      });
      s.waitFor("first_strike", GAME, 0.0F, 4.0F, mc -> step(mc) == 0);
      s.action("keep_attack_down", GAME, 0.0F, (mc, script) -> mc.player.setXRot(83.0F));
      s.waitFor("hold_does_not_chain", GAME, 0.0F, 5.0F, mc -> {
         mc.options.keyAttack.setDown(true);
         if (mc.hitResult != null && mc.hitResult.getType() == Type.BLOCK) {
            ClientHooks.onClickInput(0, mc.options.keyAttack, InteractionHand.MAIN_HAND);
         }

         return step(mc) < 0;
      });
      s.action("release_held_attack", GAME, 0.1F, (mc, script) -> {
         mc.options.keyAttack.setDown(false);
         HageQa.result(script, "one_air_pass_for_one_held_click", this.channels.equals(Map.of("melee_air_short", 1)), this.channels.toString());
      });
      this.chain(s, false);
      this.chain(s, true);
      s.action("click_and_hold_strafe", GAME, 0.0F, (mc, script) -> {
         this.strafeOriginX = mc.player.getX();
         click(mc, 0.0F);
         mc.options.keyRight.setDown(true);
      });
      s.waitFor("moving_attack_starts", GAME, 0.0F, 3.0F, mc -> step(mc) == 0);
      s.action("record_strafe_strike", GAME, 0.0F, (mc, script) -> this.movingStrikeStart = CloverMeleeCombo.state(mc.player).startFrame());
      s.waitFor("release_into_combat_strafe", GAME, 0.0F, 5.0F, mc -> drawn().contains("walk_combat") && Math.abs(mc.player.getX() - this.strafeOriginX) > 0.1);
      s.action(
         "measure_early_strafe",
         GAME,
         0.0F,
         (mc, script) -> {
            double frames = 3L * mc.level.getGameTime() - this.movingStrikeStart;
            double travel = HageQa.onServer(mc, p -> Math.abs(p.getX() - this.strafeOriginX));
            HageQa.result(
               script,
               "strafe_before_full_recovery",
               frames < MeleeComboChain.durationFrames(0) && travel > 0.04,
               "forward punch, lateral server travel " + travel + " blocks at frame " + frames + " of " + MeleeComboChain.durationFrames(0)
            );
            this.repositionedX = mc.player.getX();
            mc.options.keyRight.setDown(false);
            click(mc, 90.0F);
         }
      );
      s.waitFor("reaim_after_recovering_movement", GAME, 0.0F, 3.0F, mc -> step(mc) == 1 && drawn().equals(MeleeComboChain.clip(1)));
      s.action(
         "new_strike_uses_repositioned_origin",
         GAME,
         0.0F,
         (mc, script) -> {
            MeleeComboChain.State next = HageQa.onServer(mc, CloverMeleeCombo::state);
            HageQa.result(
               script,
               "reaimed_second_strike_after_strafe",
               next.step() == 1 && Math.abs(next.x() - this.repositionedX) < 0.65 && Math.abs(Mth.wrapDegrees(next.yaw() - 90.0F)) < 2.0F,
               "next origin " + next.x() + ", input origin " + this.repositionedX + ", yaw " + next.yaw()
            );
         }
      );
      s.waitFor("stance_returns_to_neutral", GAME, 0.0F, 10.0F, mc -> drawn().equals("ue_melee_s2_idle"));
      s.check("empty_hands_through_all_strikes_and_gaits", GAME, 0.0F, mc -> this.baselineSwordDraws == CharacterRenderer.worldSwordSubmits());
      s.action(
         "bounded_melee_camera_reaches_attacks_gait_and_jump",
         GAME,
         0.0F,
         (mc, script) -> {
            boolean sampled = true;

            for (int i = 0; i < 5; i++) {
               sampled &= this.cameraMotion.getOrDefault(MeleeComboChain.clip(i), 0.0) > 5.0E-5;
            }

            sampled &= this.cameraMotion.entrySet().stream().anyMatch(e -> e.getKey().contains("run_fast_loop") && e.getValue() > 5.0E-5);
            sampled &= this.cameraMotion.entrySet().stream().anyMatch(e -> e.getKey().contains("jump_0_") && e.getValue() > 5.0E-5);
            HageQa.result(
               script, "camera_on_authored_motion", sampled && this.cameraMotion.values().stream().allMatch(v -> v <= 0.216), this.cameraMotion.toString()
            );
            mc.options.screenEffectScale().set(0.0);
         }
      );
      s.check("screen_effects_off_restores_camera", GAME, 0.25F, mc -> ComboOneCamera.thirdPersonDisplacement() < 1.0E-5);
      s.action("restore_test_player", GAME, 0.2F, (mc, script) -> {
         NeoForge.EVENT_BUS.unregister(this.observeCamera);
         mc.options.screenEffectScale().set(this.savedEffectScale);
         NeoForge.EVENT_BUS.unregister(this.listen);
         this.volumes.forEach((b, v) -> mc.options.getSoundSourceOptionInstance(b).set(v));
         mc.options.setCameraType(this.camera);
         HageQa.onServer(mc, p -> {
            p.setGameMode(this.mode);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.item);
            p.setItemInHand(InteractionHand.OFF_HAND, this.offhand);
            p.getAbilities().flying = this.flying;
            p.onUpdateAbilities();
            p.getFoodData().setFoodLevel(this.food);
            p.inventoryMenu.broadcastChanges();
            return null;
         });
      });
      s.done(GAME, 0.0F);
   }
}
