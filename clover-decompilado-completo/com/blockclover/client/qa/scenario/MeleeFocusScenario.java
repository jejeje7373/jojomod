package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.GreatswordContacts;
import com.blockclover.combat.GreatswordCues;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.MeleeFooting;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLotusEventPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class MeleeFocusScenario implements ClientQaScenario {
   private static final double[] PREVIOUS_FISTS = new double[]{0.56, 0.56, 0.18, 0.18};
   private static final double[] PREVIOUS_SWORD = new double[]{0.26, 0.2, 0.16, 0.12, 0.1, 0.54};
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 1644;
   private static final String FIXTURE_TAG = "clover_qa_melee_focus";
   private int trial;
   private final Consumer<Post> observe = this::sample;
   private final Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> followReticle = this::followReticle;
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> observeDamage = this::recordDamage;
   private final boolean spacing;
   private boolean tracking;
   private boolean thrust;
   private boolean followingFistCombo;
   private float firstFistLook;
   private DrillProp yardDummy;
   private long previousDummyHit;
   private volatile int recoverySamples;
   private int contactSamples;
   private double minGap;
   private double minContactGap;
   private double minRecoveryGap;
   private double minContactFront;
   private double openingGap;
   private double pressGap;
   private final double[] stepGaps = new double[ComboOneChain.COUNT + 1];
   private final double[] strikeContactGaps = new double[ComboOneChain.COUNT + 1];
   private final int[] strikeContacts = new int[ComboOneChain.COUNT + 1];
   private final List<String> bladeSamples = new ArrayList<>();
   private final int[] aimSteady = new int[]{0};
   private ServerPlayer owner;
   private Mob enemy;
   private Mob other;
   private volatile int enemyId;
   private volatile int otherId;
   private volatile int hits;
   private volatile int samples;
   private double closestFront;
   private double closestSeparation;
   private float previousHealth;
   private boolean measuring;
   private boolean withSword;
   private boolean drift;
   private double shifted;
   private Vec3 arena;
   private Vec3 floorPoint;
   private Vec3 home;
   private long gardenStart;
   private GameType initialMode;
   private ResourceKey<Level> homeLevel;
   private ItemStack hand;
   private ItemStack offhand;
   private CloverPlayerGrimoire books;
   private boolean battle;
   private boolean flying;
   private int food;
   private float initialYaw;
   private float initialPitch;
   private double mana;
   private Difficulty difficulty;
   private CameraType camera;
   private CloverClientConfig.Framing priorFraming;

   public MeleeFocusScenario() {
      this(false);
   }

   public MeleeFocusScenario(boolean spacing) {
      this.spacing = spacing;
   }

   @Override
   public String description() {
      return this.spacing
         ? "Measure actual hand, foot and blade contacts and hitbox gaps while holding forward through recovery in F5"
         : "Hold W and chain actual M1 punches and sword strikes at one enemy, then place a spell away from it";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.action("stage_on_flat_ground", GAME, 0.2F, (mc, audit) -> {
         this.camera = mc.options.getCameraType();
         this.battle = BattleMode.on();
         if (this.battle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.setCameraType(this.spacing ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.save(p);
            return null;
         });
         NeoForge.EVENT_BUS.addListener(this.observe);
         if (this.spacing) {
            NeoForge.EVENT_BUS.addListener(this.followReticle);
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.observeDamage);
         }
      });
      this.chain(s, "fists", false, this.spacing ? 4 : 3);
      if (this.spacing) {
         this.chain(s, "fist_close_repeat", false, 2, MeleeFocusScenario.Trial.CLOSE_REPEAT);
         this.chain(s, "fist_side_view", false, 1, MeleeFocusScenario.Trial.SIDE_REPLAY);
      }

      s.action("earn_lotus_and_select_tool", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("lotus"));
         p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
         CloverMana.fill(p);
         return null;
      }));
      HageQa.drawBook(s, "lotus", "lotus");
      this.chain(s, "grimoire", false, 2);
      if (!this.spacing) {
         s.action("switch_to_shoulder_melee", GAME, 0.0F, (mc, a) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
         this.chain(s, "shoulder_grimoire", false, 2);
         this.castArea(s);
      }

      s.action("draw_asta_sword", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(this.spacing ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
            CloverModeService.keyToggle(p);
            return null;
         });
      });
      s.waitFor("sword_draw_complete", GAME, 0.1F, 9.0F, mc -> CloverUnrealSword.held(mc.player));
      this.chain(s, "sword", true, this.spacing ? 5 : 3);
      if (this.spacing) {
         this.chain(s, "sword_close_repeat", true, 2, MeleeFocusScenario.Trial.CLOSE_REPEAT);
         this.chain(s, "sword_side_view", true, 5, MeleeFocusScenario.Trial.SIDE_REPLAY);
      }

      this.sprint(s);
      if (this.spacing) {
         this.chain(s, "yard_dummy", true, 2);
      } else {
         this.escape(s);
         this.retarget(s);
      }

      s.action("restore", GAME, 0.0F, (mc, audit) -> {
         NeoForge.EVENT_BUS.unregister(this.observe);
         if (this.spacing) {
            NeoForge.EVENT_BUS.unregister(this.followReticle);
            NeoForge.EVENT_BUS.unregister(this.observeDamage);
         }

         mc.options.keyUp.setDown(false);
         mc.options.setCameraType(this.camera);
         if (BattleMode.on() != this.battle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            this.restore(p);
            return null;
         });
      });
      s.done(GAME, 0.25F);
   }

   private void chain(ClientAudit.Script s, String label, boolean sword, int blows) {
      this.chain(s, label, sword, blows, MeleeFocusScenario.Trial.NORMAL);
   }

   private void chain(ClientAudit.Script s, String label, boolean sword, int blows, MeleeFocusScenario.Trial trialType) {
      boolean yard = label.equals("yard_dummy");
      boolean close = trialType == MeleeFocusScenario.Trial.CLOSE_REPEAT;
      boolean sideView = trialType == MeleeFocusScenario.Trial.SIDE_REPLAY;
      if (yard) {
         this.yard(s);
      } else {
         this.prepare(s, label, sword);
      }

      if (close) {
         s.action(label + "_stand_inside_strike_distance", GAME, 0.0F, (mc, audit) -> {
            this.priorFraming = CloverClientConfig.savedFraming();
            CloverClientConfig.saveFraming(new CloverClientConfig.Framing(this.priorFraming.distance(), 0.0, this.priorFraming.height()));
            HageQa.onServer(mc, p -> {
               this.enemy.snapTo(this.arena.x, this.arena.y, this.arena.z + 0.75, 180.0F, 0.0F);
               this.drift = false;
               return null;
            });
         });
      }

      int[] steady = new int[]{0};
      int[] steadyPick = new int[]{0};
      s.waitFor(
         label + "_center_target",
         GAME,
         0.15F,
         6.0F,
         mc -> {
            Entity foe = mc.level.getEntity(this.enemyId);
            if (foe != null
               && (yard || mc.level.getEntity(this.otherId) != null)
               && mc.player.onGround()
               && !(mc.player.position().distanceTo(this.arena) > 1.0)) {
               Vec3 point = foe.getBoundingBox().getCenter().add(0.0, close ? -0.35 : 0.18, 0.0);
               if (mc.options.getCameraType().isFirstPerson()) {
                  look(mc, point);
               } else if (!ShoulderAimScenario.aimAt(mc, point, steady) && this.spacing && !yard) {
                  return false;
               }

               boolean targetPicked = mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == this.enemyId;
               if (!yard) {
                  return targetPicked;
               } else {
                  steadyPick[0] = targetPicked && CloverShoulderAim.strikeAim(mc.player).targetId() == this.enemyId ? steadyPick[0] + 1 : 0;
                  return steadyPick[0] >= 5;
               }
            } else {
               return false;
            }
         }
      );
      if (sideView) {
         s.action(label + "_clear_backdrop", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
            this.other.discard();
            return null;
         }));
      }

      if (this.spacing && !yard && !close) {
         s.action(label + "_walk_towards_marked_opponent", GAME, 0.0F, (mc, audit) -> {
            mc.options.keyUp.setDown(true);
            this.tracking = true;
         });
         s.waitFor(label + "_reach_while_aimed", GAME, 0.0F, 4.0F, mc -> {
            Entity foe = mc.level.getEntity(this.enemyId);
            return foe != null && foe.distanceTo(mc.player) <= (sword ? 2.15 : 1.82) && CloverShoulderAim.strikeAim(mc.player).targetId() == this.enemyId;
         });
      }

      s.action(
         label + "_first_press_while_moving",
         GAME,
         0.0F,
         (mc, audit) -> {
            audit.log(
               label
                  + " before click: owner "
                  + String.valueOf(mc.player.position())
                  + ", arena "
                  + String.valueOf(this.arena)
                  + ", enemy "
                  + String.valueOf(mc.level.getEntity(this.enemyId))
                  + ", yaw "
                  + mc.player.getYRot()
                  + ", pitch "
                  + mc.player.getXRot()
                  + ", under reticle "
                  + (mc.hitResult instanceof EntityHitResult pick ? pick.getEntity().getId() : -1)
                  + ", intended "
                  + this.enemyId
                  + ", pick "
                  + (mc.hitResult instanceof EntityHitResult picked ? picked.getEntity() : mc.hitResult)
            );
            mc.options.keyUp.setDown(true);
            this.followingFistCombo = this.spacing && !sword && blows > 2;
            this.firstFistLook = mc.player.getYRot();
            this.tracking = this.followingFistCombo;
            logAim(mc, audit, label + " press 1");
            if (this.spacing) {
               this.pressGap = HageQa.onServer(mc, p -> gap(p.getBoundingBox(), p.level().getEntity(this.enemyId).getBoundingBox()));
            }

            KeyMapping.click(mc.options.keyAttack.getKey());
         }
      );

      for (int i = 0; i < blows; i++) {
         int index = i;
         s.waitFor(label + "_accepted_" + (i + 1), GAME, 0.0F, 3.0F, mc -> strike(mc, sword) == index);
         s.action(
            label + "_read_strike_" + (i + 1),
            GAME,
            0.0F,
            (mc, audit) -> {
               HageQa.onServer(
                  mc,
                  p -> {
                     int id = sword ? CloverUnrealSword.start(p).targetId() : CloverMeleeCombo.state(p).targetId();
                     float yaw = sword ? CloverUnrealSword.start(p).yaw() : CloverMeleeCombo.state(p).yaw();
                     HageQa.result(
                        audit,
                        label + "_strike_" + (index + 1) + "_kept_opponent",
                        id == this.enemyId,
                        "accepted target " + id + ", intended " + this.enemyId + ", strike yaw " + yaw + ", server look " + p.getYRot() + "/" + p.getXRot()
                     );
                     return null;
                  }
               );
               if (index + 1 < blows) {
                  logAim(mc, audit, label + " buffer " + (index + 2));
                  KeyMapping.click(mc.options.keyAttack.getKey());
               } else {
                  this.followingFistCombo = this.tracking = false;
               }
            }
         );
      }

      if (sideView) {
         s.action(label + "_observe_committed_swing", GAME, 0.0F, (mc, audit) -> {
            Entity target = mc.level.getEntity(this.enemyId);
            Vec3 to = target.position().subtract(mc.player.position());
            Vec3 across = new Vec3(to.z, 0.0, -to.x).normalize();
            Vec3 center = mc.player.position().lerp(target.position(), 0.5).add(0.0, 1.05, 0.0);
            float yaw = CloverAimMath.rotation(across)[0];
            ArmorStand eye = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
            eye.snapTo(center.x, center.y - eye.getEyeHeight(), center.z, yaw, 0.0F);
            eye.setYHeadRot(yaw);
            eye.yRotO = eye.yHeadRotO = yaw;
            mc.setCameraEntity(eye);
         });
      }

      if (sideView) {
         s.waitFor(
            label + "_impact_frame",
            GAME,
            0.0F,
            3.0F,
            mc -> {
               long now = mc.level.getGameTime();
               int step = blows - 1;
               return sword
                  ? CloverUnrealSword.start(mc.player).sourceAge(now) * 3.0 >= ComboOneChain.contactFrame(step) - ComboOneChain.startFrame(step)
                  : now * 3L - CloverMeleeCombo.state(mc.player).startFrame() >= MeleeComboChain.contactFrame(step);
            }
         );
         s.capture(label + "_contact", GAME, 0.0F);
      }

      s.waitFor(label + "_last_contact", GAME, 0.0F, 3.0F, mc -> this.hits >= blows);
      if (sideView) {
         s.action(label + "_restore_player_camera", GAME, 0.0F, (mc, audit) -> {
            mc.setCameraEntity(mc.player);
            mc.options.keyUp.setDown(false);
            HageQa.onServer(mc, p -> {
               this.measuring = false;
               return null;
            });
         });
         s.waitFor(label + "_recovered", GAME, 0.0F, 7.0F, mc -> strike(mc, sword) < 0);
      } else if (this.spacing) {
         this.finishSpacing(s, label, blows, close);
         if (close) {
            s.action(label + "_restore_shoulder", GAME, 0.0F, (mc, audit) -> CloverClientConfig.saveFraming(this.priorFraming));
         }
      } else {
         s.action(
            label + "_release_and_read_contact",
            GAME,
            0.0F,
            (mc, audit) -> {
               mc.options.keyUp.setDown(false);
               HageQa.onServer(
                  mc,
                  p -> {
                     this.measuring = false;
                     HageQa.result(
                        audit,
                        label + "_connected_and_stayed_in_front",
                        this.hits == blows
                           && this.samples >= 3
                           && this.closestFront > 0.0
                           && this.closestSeparation >= (p.getBbWidth() + this.enemy.getBbWidth()) * 0.5 - 0.08,
                        this.hits
                           + "/"
                           + blows
                           + " damage contacts, minimum front separation "
                           + this.closestFront
                           + ", minimum horizontal box-axis separation "
                           + this.closestSeparation
                           + ", "
                           + this.samples
                           + " server samples, enemy lateral travel "
                           + this.shifted
                           + ", remaining health "
                           + this.enemy.getHealth()
                           + ", bystander "
                           + this.other.getHealth()
                     );
                     HageQa.result(
                        audit, label + "_other_enemy_unharmed", this.other.getHealth() == this.other.getMaxHealth(), "second enemy 2.75 blocks to the side"
                     );
                     return null;
                  }
               );
            }
         );
         s.capture(label + "_last_contact", GAME, 0.0F);
         s.waitFor(label + "_recovery", GAME, 0.0F, 6.0F, mc -> strike(mc, sword) < 0);
      }
   }

   private void finishSpacing(ClientAudit.Script s, String label, int blows, boolean close) {
      s.capture(label + "_physical_contact", GAME, 0.0F);
      s.waitFor(label + "_forward_during_recovery", GAME, 0.0F, 5.0F, mc -> this.recoverySamples >= 4);
      s.capture(label + "_moving_recovery", GAME, 0.0F);
      s.waitFor(label + "_full_swing_finished_with_forward_held", GAME, 0.0F, 7.0F, mc -> strike(mc, this.withSword) < 0);
      s.action(
         label + "_measure_spacing",
         GAME,
         0.0F,
         (mc, audit) -> {
            boolean held = mc.options.keyUp.isDown();
            this.tracking = false;
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            HageQa.onServer(
               mc,
               p -> {
                  this.measuring = false;
                  if (!this.bladeSamples.isEmpty()) {
                     audit.log(label + " painted-blade samples: " + this.bladeSamples);
                  }

                  for (int n = 0; n < blows; n++) {
                     int step = this.thrust ? ComboOneChain.COUNT : n;
                     double configured = this.withSword ? MeleeFooting.swordGap(step) : MeleeFooting.fistGap(step);
                     double previous = (this.withSword ? PREVIOUS_SWORD : PREVIOUS_FISTS)[step] * p.getScale();
                     double threshold = Math.max(configured * p.getScale(), previous) - 0.003;
                     if (close && n == 0) {
                        threshold = Math.min(threshold, this.pressGap + 0.1 * p.getScale());
                     }

                     double windupFloor = !this.withSword && n > 0 ? Math.min(threshold, MeleeFooting.fistGap(step - 1) * p.getScale() - 0.003) : threshold;
                     HageQa.result(
                        audit,
                        label + "_step_" + (n + 1) + "_body_clearance",
                        configured * p.getScale() > previous
                           && (close || this.stepGaps[step] >= windupFloor)
                           && this.strikeContacts[step] == 1
                           && this.strikeContactGaps[step] >= threshold,
                        "minimum surface gap "
                           + this.stepGaps[step]
                           + ", actual contacts "
                           + this.strikeContacts[step]
                           + ", gap at contact "
                           + this.strikeContactGaps[step]
                           + ", configured "
                           + configured * p.getScale()
                           + ", previous release "
                           + previous
                     );
                  }

                  double openingMinimum = (this.thrust ? 0.72 : (this.withSword ? MeleeFooting.swordGap(0) : MeleeFooting.fistGap(0))) * p.getScale();
                  int last = this.thrust ? ComboOneChain.COUNT : blows - 1;
                  double recoveryMinimum = (this.withSword ? MeleeFooting.swordGap(last) : MeleeFooting.fistGap(last)) * p.getScale();
                  HageQa.result(
                     audit,
                     label + "_surface_spacing_and_contact",
                     held
                        && this.samples >= 5
                        && this.hits == blows
                        && this.contactSamples == blows
                        && this.recoverySamples >= 4
                        && (close ? this.pressGap >= 0.0 && this.pressGap < openingMinimum - 0.08 : this.openingGap > openingMinimum)
                        && this.minRecoveryGap >= recoveryMinimum - 0.003
                        && this.minContactFront > 0.0,
                     "contacts "
                        + this.hits
                        + "/"
                        + blows
                        + ", pre-click gap "
                        + this.pressGap
                        + ", opened at "
                        + this.openingGap
                        + ", minimum surface gap "
                        + this.minGap
                        + ", contact gap "
                        + this.minContactGap
                        + ", recovery gap "
                        + this.minRecoveryGap
                        + ", forward component at contact "
                        + this.minContactFront
                        + ", recovery ticks "
                        + this.recoverySamples
                        + "/"
                        + this.samples
                        + ", lateral target travel "
                        + this.shifted
                        + ", camera "
                        + mc.options.getCameraType()
                        + ", forward held "
                        + held
                  );
                  if (this.other != null) {
                     HageQa.result(
                        audit, label + "_bystander_unharmed", this.other.getHealth() == this.other.getMaxHealth(), "health " + this.other.getHealth()
                     );
                  }

                  return null;
               }
            );
         }
      );
   }

   private void followReticle(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
      Minecraft mc = Minecraft.getInstance();
      if (this.tracking && mc.level != null && mc.player != null) {
         Entity target = mc.level.getEntity(this.enemyId);
         if (target != null) {
            float yaw = mc.player.getYRot();
            float pitch = mc.player.getXRot();
            Vec3 point = target.getBoundingBox().getCenter().add(0.0, 0.18, 0.0);
            if (this.followingFistCombo) {
               Vec3 radial = new Vec3(point.x - mc.player.getX(), 0.0, point.z - mc.player.getZ()).normalize();
               point = point.add(radial.scale(target.getBbWidth() * 0.36));
            }

            ShoulderAimScenario.aimAt(mc, point, this.aimSteady);
            float turn = this.followingFistCombo ? 1.6F : 4.0F;
            float nextYaw = yaw + Mth.clamp(Mth.wrapDegrees(mc.player.getYRot() - yaw), -turn, turn);
            if (this.followingFistCombo) {
               nextYaw = this.firstFistLook + Mth.clamp(Mth.wrapDegrees(nextYaw - this.firstFistLook), -14.0F, 14.0F);
            }

            float nextPitch = pitch + Mth.clamp(mc.player.getXRot() - pitch, -4.0F, 4.0F);
            mc.player.setYRot(nextYaw);
            mc.player.yRotO = nextYaw;
            mc.player.setYHeadRot(nextYaw);
            mc.player.setXRot(nextPitch);
            mc.player.xRotO = nextPitch;
         }
      }
   }

   private void yard(ClientAudit.Script s) {
      s.action("enter_original_hage_training_yard", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.removeMobs();
         this.enemy = this.other = null;
         Vec3 post = SiteGround.anchor("yard", "dummy_1");
         this.arena = post.add(0.0, 0.0, -2.0);
         p.teleportTo(HageQa.hage(p), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         return null;
      }));
      s.waitFor(
         "yard_and_sword_tracked",
         GAME,
         0.25F,
         20.0F,
         mc -> {
            if (mc.player.onGround() && !(mc.player.position().distanceTo(this.arena) > 1.0)) {
               Vec3 post = this.arena.add(0.0, 0.0, 2.0);
               List<DrillProp> props = mc.level
                  .getEntitiesOfClass(
                     DrillProp.class,
                     new AABB(post, post).inflate(0.6),
                     prop -> prop.kind() == DrillProp.Kind.DUMMY && prop.position().distanceToSqr(post) < 0.01
                  );
               if (props.size() != 1) {
                  return false;
               } else {
                  this.enemyId = props.getFirst().getId();
                  return true;
               }
            } else {
               return false;
            }
         }
      );
      s.action("ready_regular_yard_sword", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.yardDummy = (DrillProp)p.level().getEntity(this.enemyId);
         if (!CloverUnrealSword.held(p)) {
            CloverModeService.keyToggle(p);
         }

         this.withSword = true;
         this.drift = false;
         this.shifted = 0.0;
         this.resetSpacing();
         this.previousDummyHit = this.yardDummy.sinceHit() < 0L ? -1L : p.level().getGameTime() - this.yardDummy.sinceHit();
         this.measuring = true;
         return null;
      }));
      s.waitFor("yard_sword_drawn", GAME, 0.0F, 8.0F, mc -> CloverUnrealSword.held(mc.player));
   }

   private void castArea(ClientAudit.Script s) {
      int[] steady = new int[]{0};
      s.action("turn_from_melee_to_ground", GAME, 0.0F, (mc, audit) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.floorPoint = this.arena.add(-4.5, 0.0, 5.4);
      });
      s.waitFor("shoulder_reticle_on_chosen_ground", GAME, 0.0F, 9.0F, mc -> ShoulderAimScenario.aimAt(mc, this.floorPoint, steady));
      s.action("press_actual_smoke_garden_page", GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, "lotus_smoke_garden"));
      s.waitFor("garden_started", GAME, 0.0F, 4.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (cast != null && cast.moveId().equals("lotus_smoke_garden")) {
            this.gardenStart = cast.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor(
         "server_placed_garden_at_chosen_floor",
         GAME,
         0.0F,
         6.0F,
         mc -> mc.level.getEntity(this.enemyId) instanceof LivingEntity marked
            && ClientLotusEffects.events(mc.player.getId(), this.gardenStart)
               .stream()
               .anyMatch(e -> e.event().equals("tell") && e.pos().distanceTo(this.floorPoint) < 0.4 && e.pos().distanceTo(marked.position()) > 3.0)
      );
      s.capture("garden_placed_away_from_melee", GAME, 0.0F);
      s.action(
         "read_ground_and_turn_camera",
         GAME,
         0.0F,
         (mc, audit) -> {
            Optional<CloverLotusEventPayload> tell = ClientLotusEffects.events(mc.player.getId(), this.gardenStart)
               .stream()
               .filter(e -> e.event().equals("tell"))
               .findFirst();
            audit.log("Requested bare ground " + this.floorPoint + ", server Garden marker " + tell.<Vec3>map(e -> e.pos()).orElse(null));
            mc.player.setYRot(105.0F);
         }
      );
      s.check("free_camera_after_commit", GAME, 0.2F, mc -> Math.abs(Mth.wrapDegrees(mc.player.getYRot() - 105.0F)) < 0.1);
      s.waitFor("garden_finished", GAME, 0.0F, 15.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
   }

   private void sprint(ClientAudit.Script s) {
      this.prepare(s, "sprint", true);
      s.action("set_up_running_sword_strike", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.enemy.snapTo(this.arena.x, this.arena.y, this.arena.z + 6.0, 180.0F, 0.0F);
         this.drift = false;
         this.thrust = true;
         p.getFoodData().setFoodLevel(20);
         return null;
      }));
      s.waitFor(
         "sprint_lane_ready",
         GAME,
         0.2F,
         5.0F,
         mc -> mc.level.getEntity(this.enemyId) instanceof LivingEntity && mc.player.position().distanceTo(this.arena) < 1.0
      );
      if (this.spacing) {
         s.waitFor(
            "sight_sprint_lane_in_shoulder_view",
            GAME,
            0.0F,
            6.0F,
            mc -> mc.level.getEntity(this.enemyId) instanceof LivingEntity foe
               && ShoulderAimScenario.aimAt(mc, foe.getBoundingBox().getCenter(), this.aimSteady)
         );
      }

      s.action("hold_sprint_and_advance", GAME, 0.0F, (mc, audit) -> {
         if (this.spacing) {
            this.tracking = true;
         } else if (mc.level.getEntity(this.enemyId) instanceof LivingEntity foe) {
            look(mc, foe.getBoundingBox().getCenter());
         }

         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      s.waitFor(
         "running_into_thrust_reach",
         GAME,
         0.0F,
         5.0F,
         mc -> {
            Entity target = mc.level.getEntity(this.enemyId);
            return mc.player.isSprinting()
               && target != null
               && (this.spacing ? target.distanceTo(mc.player) <= 2.45 : target.getZ() - mc.player.getZ() <= 2.85)
               && (!this.spacing || CloverShoulderAim.strikeAim(mc.player).targetId() == this.enemyId);
         }
      );
      s.action("click_sprinting_on_target", GAME, 0.0F, (mc, audit) -> {
         this.tracking = false;
         if (mc.level.getEntity(this.enemyId) instanceof LivingEntity foe) {
            audit.log("Sprint press at " + (foe.getZ() - mc.player.getZ()) + " blocks");
         }

         if (this.spacing) {
            this.pressGap = HageQa.onServer(mc, p -> gap(p.getBoundingBox(), this.enemy.getBoundingBox()));
         }

         SwordQaInput.lunge(mc);
      });
      s.waitFor("running_sword_clip_accepted", GAME, 0.0F, 3.0F, mc -> CloverUnrealSword.start(mc.player).runAttack());
      if (this.spacing) {
         s.check("running_hit_purchased_against_opponent", GAME, 0.0F, mc -> CloverUnrealSword.start(mc.player).targetId() == this.enemyId);
      }

      if (this.spacing) {
         s.waitFor("running_native_contact_window", GAME, 0.0F, 2.0F, mc -> {
            CloverUnrealSword.Start swing = CloverUnrealSword.start(mc.player);
            return swing.runAttack() && swing.sourceAge(mc.level.getGameTime()) * 3.0 >= 14.0;
         });
         s.capture("running_thrust_steel_window", GAME, 0.0F);
      }

      s.waitFor("running_sword_makes_real_contact", GAME, 0.0F, 3.0F, mc -> this.hits > 0);
      if (this.spacing) {
         this.finishSpacing(s, "running_thrust", 1, false);
      } else {
         s.action(
            "read_running_thrust_contact",
            GAME,
            0.0F,
            (mc, audit) -> {
               mc.options.keyUp.setDown(false);
               mc.options.keySprint.setDown(false);
               HageQa.onServer(
                  mc,
                  p -> {
                     HageQa.result(
                        audit,
                        "running_thrust_hits_without_crossing",
                        this.hits == 1 && this.closestFront >= 0.48,
                        "damage contacts " + this.hits + ", minimum center separation " + this.closestFront + ", health " + this.enemy.getHealth()
                     );
                     this.measuring = false;
                     return null;
                  }
               );
            }
         );
         s.waitFor("running_strike_recovery", GAME, 0.0F, 6.0F, mc -> strike(mc, true) < 0);
      }
   }

   private void retarget(ClientAudit.Script s) {
      this.prepare(s, "switch", true);
      s.action("set_two_sword_targets", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.drift = false;
         this.other.snapTo(this.arena.x + 1.45, this.arena.y, this.arena.z - 0.35, 90.0F, 0.0F);
         return null;
      }));
      s.waitFor("choose_first_enemy", GAME, 0.2F, 4.0F, mc -> underReticle(mc, this.enemyId));
      s.action("hit_first_enemy", GAME, 0.0F, (mc, audit) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor("first_opponent_confirmed", GAME, 0.0F, 3.0F, mc -> strike(mc, true) == 0 && this.hits > 0);
      s.waitFor("choose_the_second_enemy", GAME, 0.0F, 3.0F, mc -> underReticle(mc, this.otherId));
      s.action("click_second_enemy", GAME, 0.0F, (mc, audit) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor(
         "second_strike_connects_to_new_target",
         GAME,
         0.0F,
         5.0F,
         mc -> mc.level.getEntity(this.otherId) instanceof LivingEntity foe && foe.getHealth() < foe.getMaxHealth()
      );
      s.capture("deliberate_target_switch", GAME, 0.0F);
      s.waitFor("target_switch_recovers", GAME, 0.0F, 5.0F, mc -> strike(mc, true) < 0);
   }

   private static void logAim(Minecraft mc, ClientAudit.Script audit, String label) {
      int nativePick = mc.hitResult instanceof EntityHitResult pick ? pick.getEntity().getId() : -1;
      CloverShoulderAim.StrikeAim aim = CloverShoulderAim.strikeAim(mc.player);
      audit.log(
         label
            + ": native pick "
            + nativePick
            + ", strike pick "
            + aim.targetId()
            + ", strike yaw "
            + aim.yaw()
            + ", view "
            + mc.player.getYRot()
            + "/"
            + mc.player.getXRot()
      );
   }

   private static boolean underReticle(Minecraft mc, int id) {
      if (!(mc.level.getEntity(id) instanceof LivingEntity foe)) {
         return false;
      } else {
         look(mc, foe.getBoundingBox().getCenter().add(0.0, 0.15, 0.0));
         return mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == id;
      }
   }

   private void escape(ClientAudit.Script s) {
      this.prepare(s, "escape", true);
      s.waitFor("aim_at_fleeing_target", GAME, 0.25F, 5.0F, mc -> {
         if (mc.level.getEntity(this.enemyId) instanceof LivingEntity foe && !(mc.player.position().distanceTo(this.arena) > 1.0)) {
            look(mc, foe.getBoundingBox().getCenter());
            return mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == this.enemyId;
         } else {
            return false;
         }
      });
      s.action("press_sword_before_escape", GAME, 0.0F, (mc, a) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.waitFor("committed_strike", GAME, 0.0F, 3.0F, mc -> strike(mc, true) == 0);
      s.action("target_dodges_out_and_camera_turns", GAME, 0.0F, (mc, a) -> {
         mc.player.setYRot(89.0F);
         HageQa.onServer(mc, p -> {
            this.drift = false;
            this.enemy.snapTo(this.arena.x + 9.0, this.arena.y, this.arena.z + 6.0, 0.0F, 0.0F);
            return null;
         });
      });
      s.check("camera_free_during_swing", GAME, 0.12F, mc -> Math.abs(Mth.wrapDegrees(mc.player.getYRot() - 89.0F)) < 0.1);
      s.waitFor("escaped_strike_finished", GAME, 0.0F, 5.0F, mc -> strike(mc, true) < 0);
      s.action(
         "escaped_target_takes_no_damage",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               this.measuring = false;
               HageQa.result(
                  audit,
                  "escaped_target_beats_reach",
                  this.hits == 0 && this.enemy.getHealth() == this.enemy.getMaxHealth() && p.position().distanceTo(this.arena) < 4.0,
                  "contacts " + this.hits + ", owner travel " + p.position().distanceTo(this.arena)
               );
               return null;
            }
         )
      );
   }

   private static void look(Minecraft mc, Vec3 at) {
      float[] aim = CloverAimMath.rotation(at.subtract(mc.player.getEyePosition()));
      mc.player.setYRot(aim[0]);
      mc.player.yRotO = aim[0];
      mc.player.setXRot(aim[1]);
      mc.player.xRotO = aim[1];
   }

   private static int strike(Minecraft mc, boolean sword) {
      if (sword) {
         return CloverUnrealSword.start(mc.player).strike();
      } else {
         MeleeComboChain.State state = CloverMeleeCombo.state(mc.player);
         return state.active(mc.level.getGameTime()) ? state.step() : -1;
      }
   }

   private void prepare(ClientAudit.Script s, String label, boolean sword) {
      s.action(label + "_move_to_arena", GAME, 0.12F, (mc, audit) -> HageQa.onServer(mc, p -> {
         this.removeMobs();
         ServerLevel level = p.level().getServer().overworld();
         int x = 1644 + 12 * this.trial++;
         int y = level.getChunk(x >> 4, 102).getHeight(Types.MOTION_BLOCKING, x & 15, 12) + 1;
         this.arena = new Vec3(x + 0.5, y, 1644.5);
         p.teleportTo(level, this.arena.x, y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         return null;
      }));
      s.waitFor(
         label + "_ground_and_chunks_ready",
         GAME,
         0.25F,
         12.0F,
         mc -> mc.player.onGround() && mc.player.position().distanceTo(this.arena) < 1.0 && mc.level.hasChunkAt(mc.player.blockPosition())
      );
      s.action(
         label + "_place_opponents",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               for (Mob old : p.level()
                  .getEntitiesOfClass(Mob.class, new AABB(this.arena, this.arena).inflate(7.0), entity -> entity.entityTags().contains("clover_qa_melee_focus"))) {
                  old.discard();
               }

               this.createTargets(p, sword);
               return null;
            }
         )
      );
      s.waitFor(
         label + "_opponents_tracked",
         GAME,
         0.15F,
         6.0F,
         mc -> mc.level.getEntity(this.enemyId) instanceof LivingEntity && mc.level.getEntity(this.otherId) instanceof LivingEntity
      );
   }

   private void createTargets(ServerPlayer p, boolean sword) {
      this.yardDummy = null;
      this.enemy = this.target(p, 0.0, this.spacing ? 2.5 : (sword ? 1.75 : 1.23));
      this.enemyId = this.enemy.getId();
      this.other = this.target(p, 2.75, 2.3);
      this.otherId = this.other.getId();
      this.withSword = sword;
      this.drift = true;
      this.shifted = 0.0;
      this.resetSpacing();
      this.previousHealth = this.enemy.getHealth();
      this.measuring = true;
   }

   private void resetSpacing() {
      this.hits = this.samples = this.recoverySamples = this.contactSamples = 0;
      Arrays.fill(this.stepGaps, Double.POSITIVE_INFINITY);
      Arrays.fill(this.strikeContactGaps, Double.NaN);
      Arrays.fill(this.strikeContacts, 0);
      this.bladeSamples.clear();
      this.closestFront = this.closestSeparation = this.minGap = this.minContactGap = this.minRecoveryGap = this.minContactFront = Double.POSITIVE_INFINITY;
      this.openingGap = this.pressGap = -1.0;
      this.thrust = false;
   }

   private Mob target(ServerPlayer p, double x, double z) {
      Husk mob = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      mob.addTag("clover_qa_melee_focus");
      mob.setNoAi(true);
      mob.setPersistenceRequired();
      mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0);
      mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      mob.setHealth(mob.getMaxHealth());
      mob.snapTo(this.arena.x + x, this.arena.y, this.arena.z + z, 180.0F, 0.0F);
      p.level().addFreshEntity(mob);
      return mob;
   }

   private static double gap(AABB a, AABB b) {
      double dx = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
      double dz = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
      return Math.hypot(dx, dz);
   }

   private void recordDamage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
      if (this.measuring
         && this.enemy != null
         && event.getEntity() == this.enemy
         && event.getSource().getEntity() == this.owner
         && !(event.getInflictedDamage() <= 0.0F)) {
         int step = this.withSword ? CloverUnrealSword.start(this.owner).strike() : CloverMeleeCombo.state(this.owner).step();
         if (step >= 0 && step < this.strikeContacts.length) {
            this.strikeContacts[step]++;
            this.strikeContactGaps[step] = gap(this.owner.getBoundingBox(), this.enemy.getBoundingBox());
         }
      }
   }

   private void recordedSteel(CloverUnrealSword.Start stroke, int first, int last, Entity target) {
      try {
         Field runs = CloverUnrealSword.class.getDeclaredField("ACTIVE");
         runs.setAccessible(true);
         Object run = ((Map)runs.get(null)).get(this.owner.getUUID());
         Field travelField = run.getClass().getDeclaredField("travel");
         travelField.setAccessible(true);
         Field feetField = CloverUnrealSword.Travel.class.getDeclaredField("contactFeet");
         feetField.setAccessible(true);
         Vec3[] contactFeet = (Vec3[])feetField.get(travelField.get(run));

         for (int f = first; f <= last; f++) {
            Vec3 feet = contactFeet[f - first];
            if (feet != null) {
               GreatswordContacts.Blade blade = GreatswordContacts.blade(this.owner, stroke, f);
               Vec3 offset = feet.subtract(this.owner.position());
               boolean found = GreatswordContacts.contactsAt(this.owner, stroke, f, f, ignored -> feet).stream().anyMatch(hit -> hit.entity() == target);
               this.bladeSamples
                  .add(
                     "recorded f"
                        + f
                        + " feet "
                        + feet
                        + " target relative "
                        + target.position().subtract(feet)
                        + " base/tip relative "
                        + blade.start().add(offset).subtract(target.position())
                        + "/"
                        + blade.end().add(offset).subtract(target.position())
                        + " native steel hit "
                        + found
                  );
            }
         }
      } catch (ReflectiveOperationException var15) {
         throw new IllegalStateException("Cannot inspect stored swing samples", var15);
      }
   }

   private void sample(Post e) {
      Entity target = (Entity)(this.yardDummy == null ? this.enemy : this.yardDummy);
      if (this.measuring && this.owner != null && target != null && !target.isRemoved()) {
         long now = this.owner.level().getGameTime();
         boolean active = this.withSword ? CloverUnrealSword.start(this.owner).strike() >= 0 : CloverMeleeCombo.state(this.owner).active(now);
         boolean contact;
         if (this.yardDummy == null) {
            float health = this.enemy.getHealth();
            contact = health < this.previousHealth;
            this.previousHealth = health;
         } else {
            long stamp = this.yardDummy.sinceHit() < 0L ? -1L : now - this.yardDummy.sinceHit();
            contact = stamp > this.previousDummyHit;
            this.previousDummyHit = stamp;
         }

         if (contact) {
            this.hits++;
         }

         if (active) {
            this.samples++;
            double x = Math.abs(target.getX() - this.owner.getX());
            double z = target.getZ() - this.owner.getZ();
            this.closestFront = Math.min(this.closestFront, z);
            this.closestSeparation = Math.min(this.closestSeparation, Math.max(x, Math.abs(z)));
            if (this.spacing) {
               AABB a = this.owner.getBoundingBox();
               AABB b = target.getBoundingBox();
               double gap = gap(a, b);
               int step = this.withSword ? CloverUnrealSword.start(this.owner).strike() : CloverMeleeCombo.state(this.owner).step();
               this.stepGaps[step] = Math.min(this.stepGaps[step], gap);
               if (this.yardDummy != null && contact) {
                  this.strikeContacts[step]++;
                  this.strikeContactGaps[step] = gap;
               }

               if (this.withSword && (this.thrust || step == ComboOneChain.COUNT - 1)) {
                  CloverUnrealSword.Start stroke = CloverUnrealSword.start(this.owner);
                  int frame = GreatswordCues.firstFrame(step) + (int)Math.floor(stroke.sourceAge(now) * 3.0);
                  int first = this.thrust ? 14 : GreatswordCues.strike(step).hit().frame() - 2;
                  int last = GreatswordCues.strike(step).hit().frame();
                  if (!this.thrust && frame >= last && frame < last + 3) {
                     this.recordedSteel(stroke, first, last, target);
                  }

                  if (!this.thrust && frame < GreatswordCues.firstFrame(step) + 4) {
                     this.bladeSamples
                        .add(
                           "start feet "
                              + new Vec3(stroke.x(), this.owner.getY(), stroke.z())
                              + " enemy "
                              + target.position()
                              + " opening target relative "
                              + target.position().subtract(stroke.x(), this.owner.getY(), stroke.z())
                              + " strike yaw "
                              + stroke.yaw()
                              + " prior yaw "
                              + stroke.previousYaw()
                        );
                  }

                  if (frame >= first - (this.thrust ? 0 : 4) && frame <= last + (this.thrust ? 0 : 3)) {
                     GreatswordContacts.Blade blade = GreatswordContacts.blade(this.owner, stroke, frame);
                     double closest = Double.POSITIVE_INFINITY;

                     for (int sample = 0; sample <= 64; sample++) {
                        Vec3 point = blade.start().lerp(blade.end(), sample / 64.0);
                        closest = Math.min(
                           closest,
                           point.distanceTo(
                              new Vec3(Mth.clamp(point.x, b.minX, b.maxX), Mth.clamp(point.y, b.minY, b.maxY), Mth.clamp(point.z, b.minZ, b.maxZ))
                           )
                        );
                     }

                     this.bladeSamples
                        .add(
                           "f"
                              + frame
                              + " yaw "
                              + stroke.yaw()
                              + " body yaw "
                              + stroke.bodyYaw(now)
                              + " victim box "
                              + b
                              + " feet "
                              + this.owner.position()
                              + " target relative "
                              + target.position().subtract(this.owner.position())
                              + " box gap "
                              + gap
                              + " steel centerline distance "
                              + closest
                              + " base/tip relative "
                              + blade.start().subtract(target.position())
                              + "/"
                              + blade.end().subtract(target.position())
                              + " painted edge intersects here "
                              + GreatswordContacts.contactsAt(this.owner, stroke, frame, frame, ignored -> this.owner.position())
                                 .stream()
                                 .anyMatch(hit -> hit.entity() == target)
                              + " roots from press "
                              + this.owner.position().subtract(stroke.x(), this.owner.getY(), stroke.z())
                              + " victim width/height "
                              + target.getBbWidth()
                              + "/"
                              + target.getBbHeight()
                              + " scale "
                              + this.owner.getScale()
                        );
                  }
               }

               if (this.openingGap < 0.0) {
                  this.openingGap = gap;
               }

               this.minGap = Math.min(this.minGap, gap);
               if (contact) {
                  this.contactSamples++;
                  this.minContactGap = Math.min(this.minContactGap, gap);
                  this.minContactFront = Math.min(this.minContactFront, z);
               }

               if (this.withSword ? CloverUnrealSword.start(this.owner).released() : CloverMeleeCombo.state(this.owner).released()) {
                  this.recoverySamples++;
                  this.minRecoveryGap = Math.min(this.minRecoveryGap, gap);
               }
            }

            if (this.drift && this.shifted < 0.3) {
               this.enemy.setPos(this.enemy.getX() + 0.015, this.enemy.getY(), this.enemy.getZ());
               this.shifted += 0.015;
            }
         }
      }
   }

   private void save(ServerPlayer p) {
      this.owner = p;
      this.books = CloverPlayerGrimoire.of(p);
      this.hand = p.getMainHandItem().copy();
      this.offhand = p.getOffhandItem().copy();
      this.home = p.position();
      this.homeLevel = p.level().dimension();
      this.initialYaw = p.getYRot();
      this.initialPitch = p.getXRot();
      this.food = p.getFoodData().getFoodLevel();
      this.initialMode = p.gameMode();
      this.flying = p.getAbilities().flying;
      this.mana = CloverMana.current(p);
      this.difficulty = p.level().getServer().getWorldData().getDifficulty();
      p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
      p.setGameMode(GameType.SURVIVAL);
      p.getAbilities().flying = false;
      p.onUpdateAbilities();
      p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
      p.removeData(CloverAttachments.BOUND_GRIMOIRES);
   }

   private void removeMobs() {
      if (this.enemy != null) {
         this.enemy.discard();
      }

      if (this.other != null) {
         this.other.discard();
      }
   }

   private void restore(ServerPlayer p) {
      this.measuring = false;
      this.removeMobs();
      if (CloverModeService.in(p, "asta_demon_slayer_sword")) {
         CloverModeService.keyToggle(p);
      }

      p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
      p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
      p.setItemInHand(InteractionHand.OFF_HAND, this.offhand);
      p.getFoodData().setFoodLevel(this.food);
      p.setGameMode(this.initialMode);
      p.getAbilities().flying = this.flying;
      p.onUpdateAbilities();
      p.level().getServer().setDifficulty(this.difficulty, true);
      CloverMana.set(p, this.mana);
      p.teleportTo(p.level().getServer().getLevel(this.homeLevel), this.home.x, this.home.y, this.home.z, Set.of(), this.initialYaw, this.initialPitch, true);
   }

   private static enum Trial {
      NORMAL,
      SIDE_REPLAY,
      CLOSE_REPEAT;
   }
}
