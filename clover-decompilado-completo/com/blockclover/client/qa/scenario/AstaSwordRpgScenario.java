package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.combat.ClientTakes;
import com.blockclover.client.combat.CloverAstaStrainAura;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.hud.CombatStatusMarks;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.blockclover.magic.CloverDemonSlayerRules;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverMovePickRules;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.TestSwordSwingPayload;
import com.blockclover.registry.CloverItems;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class AstaSwordRpgScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SLAM = "asta_demon_slayer_leap_slam";
   private static final String FLANK = "asta_demon_slayer_flank_lunge";
   private static final String BOLT = "hage_three_leaf_mana_bolt";
   private final Map<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);
   private final Map<String, Integer> heard = new ConcurrentHashMap<>();
   private final Consumer<PlaySoundSourceEvent> listen = e -> {
      Identifier id = e.getSound().getIdentifier();
      if (id.getNamespace().equals("blockclover") && id.equals(e.getSound().getSound().getLocation())) {
         this.heard.merge(id.getPath(), 1, Integer::sum);
      }
   };
   private ClientAudit.Script script;
   private CameraType oldCamera;
   private CloverGrimoires.Book book;
   private Vec3 arena;
   private Mob marked;
   private Mob fresh;
   private Mob boltCaster;
   private int markedId;
   private int boltCasterId;
   private long flankEnd;
   private float followYaw;
   private float slamCrosshair = Float.NaN;
   private float slamClientAim;
   private float slamHeading;
   private long slamImpact;
   private AstaSwordRpgScenario.Body slamBody;
   private double ordinarySpeed;
   private long ordinaryBodies;

   @Override
   public String description() {
      return "Demon-Slayer RPG, Fracture, low-health body and aura, activation and grimoire return audio";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      this.script = s;
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("observe", GAME, 0.0F, (mc, audit) -> {
         this.oldCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS)) {
            OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
            this.volumes.put(bus, (Double)knob.get());
            knob.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
         }

         NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.listen);
      });
      this.server(
         "draw",
         p -> {
            int x = 824;
            ServerLevel level = p.level().getServer().overworld();
            int y = level.getChunk(x >> 4, x >> 4).getHeight(Types.MOTION_BLOCKING, x, x) + 1;
            this.arena = new Vec3(x + 0.5, y, x + 0.5);
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.teleportTo(level, this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
            CloverGrimoireItem item = CloverItems.GRIMOIRES
               .stream()
               .map(entry -> (CloverGrimoireItem)entry.get())
               .filter(i -> "asta_demon_slayer_sword".equals(i.book().mode()))
               .findFirst()
               .orElseThrow();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            this.book = item.book();
            List<String> pages = this.book.moves().stream().map(CloverGrimoires.Move::id).toList();
            this.check(
               "equipped pages",
               pages.equals(GrimoirePathRules.order("asta", List.of("asta_demon_slayer_leap_slam", "asta_demon_slayer_flank_lunge"))),
               pages.toString()
            );
            p.getFoodData().setFoodLevel(6);
            p.setHealth(p.getMaxHealth());
            CloverModeService.keyToggle(p);
         }
      );
      s.waitFor("held", GAME, 0.0F, 15.0F, mc -> CloverUnrealSword.held(mc.player));
      s.capture("full_health", GAME, 0.3F);
      s.action("baseline", GAME, 0.0F, (mc, audit) -> {
         this.ordinaryBodies = CharacterRenderer.strainBodySubmits();
         this.check("full health", !CloverDemonSlayerRpg.active(mc.player), "passive off");
      });
      this.server("reach_threshold", p -> {
         this.ordinarySpeed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
         p.setHealth(0.15F * p.getMaxHealth());
         this.logStrain(p, "reached 15 percent");
      });
      s.waitFor(
         "world_strain",
         GAME,
         0.0F,
         10.0F,
         mc -> CloverDemonSlayerRpg.active(mc.player)
            && CharacterRenderer.strainBodySubmits() > this.ordinaryBodies
            && CloverAstaStrainAura.lastDrawn(mc.player.getId(), false)
      );
      s.capture("strained_front", GAME, 0.4F);
      s.action("turn", GAME, 0.0F, (mc, audit) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      s.capture("strained_back", GAME, 0.2F);
      HageQa.firstPersonRefused(s);
      this.server("sword_hit", p -> {
         double speed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
         this.logStrain(p, "first contact");
         this.check("ground movement", Math.abs(speed / this.ordinarySpeed - 1.15) < 0.001, "ratio " + speed / this.ordinarySpeed);
         this.check("first swing accepted", CloverUnrealSword.swing(p, 0.0F, 0), "drawn sword");
         this.check("swing snapshots strain", CloverUnrealSword.start(p).strained(), "first strike");
         this.marked = UnrealSwordEffectsScenario.targetAtContact(p, 0);
         prepareTarget(this.marked);
         this.markedId = this.marked.getId();
      });
      s.waitFor(
         "fracture_on_client",
         GAME,
         0.0F,
         8.0F,
         mc -> mc.level.getEntity(this.markedId) instanceof Mob m
            && CloverDemonSlayerRpg.fractures(mc.player, m) == 1
            && !CombatStatusMarks.row(m).cells().isEmpty()
      );
      s.capture("fracture", GAME, 0.0F);
      s.waitFor("swing_over", GAME, 0.0F, 10.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      this.server("flank_marked_opponent", p -> {
         p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 10.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         this.marked.snapTo(this.arena.x, this.arena.y, this.arena.z + 4.4, 180.0F, 0.0F);
         this.marked.setNoGravity(false);
         this.marked.setDeltaMovement(Vec3.ZERO);
         CloverAimServer.update(p, null, p.getEyePosition());
         CloverPages.pick(p, this.book.moves().indexOf(this.book.page("asta_demon_slayer_flank_lunge")));
         boolean cast = CloverCastService.tryCast(p, p.level(), InteractionHand.MAIN_HAND, this.book);
         this.check("flank accepts marked opponent", cast && CloverDemonSlayerRpg.fractures(p, this.marked) == 1, "target " + this.markedId);
         if (cast) {
            this.flankEnd = CloverCastService.casting(p).endTick();
         }
      });
      s.waitFor(
         "manual_flank_follow_up",
         GAME,
         0.0F,
         5.0F,
         mc -> {
            boolean ready = onServer(
               mc,
               p -> {
                  if (this.flankEnd != 0L && p.level().getGameTime() >= this.flankEnd) {
                     Vec3 to = this.marked.position().subtract(p.position());
                     this.followYaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z));
                     this.check(
                        "follow-up inside one second of recovery",
                        p.level().getGameTime() <= this.flankEnd + 20L,
                        "tick " + p.level().getGameTime() + ", recovery " + this.flankEnd
                     );
                     this.script.log("manual follow-up at separation " + to.horizontalDistance() + ", heading " + this.followYaw);
                     return true;
                  } else {
                     return false;
                  }
               }
            );
            if (ready) {
               press(mc, this.followYaw);
            }

            return ready;
         }
      );
      s.waitFor(
         "three_fractures", GAME, 0.0F, 6.0F, mc -> mc.level.getEntity(this.markedId) instanceof Mob m && CloverDemonSlayerRpg.fractures(mc.player, m) == 3
      );
      s.capture("flank_three_fractures", GAME, 0.0F);
      s.waitFor("follow_up_finished", GAME, 0.0F, 6.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      this.server(
         "stage_slam",
         p -> {
            p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            this.marked.snapTo(this.arena.x - 0.4, this.arena.y, this.arena.z + 4.4, 180.0F, 0.0F);
            this.marked.setDeltaMovement(Vec3.ZERO);
            this.marked.setHealth(this.marked.getMaxHealth());
            this.fresh = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
            this.fresh.setNoAi(true);
            prepareTarget(this.fresh);
            this.fresh.snapTo(this.arena.x + 0.4, this.arena.y, this.arena.z + 4.4, 180.0F, 0.0F);
            p.level().addFreshEntity(this.fresh);
            CloverMovePickRules.Refusal picked = CloverPages.pick(p, this.book.moves().indexOf(this.book.page("asta_demon_slayer_leap_slam")));
            this.check(
               "slam is picked",
               picked == CloverMovePickRules.Refusal.NONE && CloverPages.move(p, this.book) == this.book.page("asta_demon_slayer_leap_slam"),
               picked + ", now " + CloverPages.move(p, this.book)
            );
            this.check(
               "only the flanked target has three marks",
               CloverDemonSlayerRpg.fractures(p, this.marked) == 3 && CloverDemonSlayerRpg.fractures(p, this.fresh) == 0,
               "same slam circle"
            );
         }
      );
      s.waitFor("ground_slam", GAME, 0.0F, 6.0F, mc -> onServer(mc, p -> CloverCastService.tryCast(p, p.level(), InteractionHand.MAIN_HAND, this.book)));
      s.waitFor("slam_aim_locked", GAME, 0.0F, 2.0F, mc -> {
         float clientAim = CloverShoulderAim.serverYRot(mc.player);
         return onServer(mc, p -> {
            CloverCastService.Running slam = CloverCastService.casting(p);
            if (slam == null) {
               return false;
            } else {
               long lock = slam.startTick() + this.book.page("asta_demon_slayer_leap_slam").lockTick();
               this.slamImpact = slam.impactTick();
               Vec3 point = CloverAimServer.aimPoint(p);
               if (p.level().getGameTime() <= lock && point != null) {
                  this.slamCrosshair = CloverAimMath.rotation(point.subtract(p.getEyePosition()))[0];
                  this.slamClientAim = clientAim;
               }

               return p.level().getGameTime() > lock;
            }
         });
      });
      s.action(
         "slam_heading",
         GAME,
         0.0F,
         (mc, audit) -> {
            CastStartPayload slam = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
            this.check("slam still casting", slam != null && slam.moveId().equals("asta_demon_slayer_leap_slam"), String.valueOf(slam));
            if (slam != null) {
               this.slamHeading = slam.yaw();
               float off = Mth.wrapDegrees(this.slamHeading - this.slamCrosshair);
               this.check(
                  "slam heads for the crosshair",
                  Math.abs(off) <= 1.0F,
                  "heading " + this.slamHeading + ", crosshair " + this.slamCrosshair + " (client aim " + this.slamClientAim + "), off " + off
               );
               CharacterRenderer.observeSwordDraws(this::drawSlam);
            }
         }
      );
      s.waitFor("slam_targets_on_its_line", GAME, 0.0F, 2.0F, mc -> onServer(mc, p -> {
         CloverCastService.Running slam = CloverCastService.casting(p);
         if (slam != null && p.level().getGameTime() >= slam.startTick() + this.book.page("asta_demon_slayer_leap_slam").lockTick() + 1L) {
            double yaw = Math.toRadians(p.getYRot());
            Vec3 ahead = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
            Vec3 side = new Vec3(ahead.z, 0.0, -ahead.x).scale(0.4);
            Vec3 middle = new Vec3(this.arena.x, this.arena.y, this.arena.z).add(ahead.scale(4.4));
            this.marked.snapTo(middle.x + side.x, this.arena.y, middle.z + side.z, 180.0F, 0.0F);
            this.fresh.snapTo(middle.x - side.x, this.arena.y, middle.z - side.z, 180.0F, 0.0F);
            this.script.log("slam locked at yaw " + p.getYRot() + ", " + (slam.impactTick() - p.level().getGameTime()) + " ticks before impact");
            this.check("slam aim locked before its impact", p.level().getGameTime() < slam.impactTick() - 5L, slam.moveId());
            return true;
         } else {
            return false;
         }
      }));
      s.waitFor(
         "fracture_spent",
         GAME,
         0.0F,
         8.0F,
         mc -> mc.level.getEntity(this.markedId) instanceof Mob m && CloverDemonSlayerRpg.fractures(mc.player, m) == 0 && m.getHealth() < m.getMaxHealth()
      );
      s.action(
         "slam_body",
         GAME,
         0.0F,
         (mc, audit) -> {
            CharacterRenderer.observeSwordDraws(null);
            AstaSwordRpgScenario.Body b = this.slamBody;
            this.check("slam body drawn near impact", b != null && b.tick() >= this.slamImpact - 2L, b + ", impact " + this.slamImpact);
            if (b != null) {
               this.check(
                  "slam heading stays locked", Math.abs(Mth.wrapDegrees(b.heading() - this.slamHeading)) < 0.01, b.heading() + " after " + this.slamHeading
               );
               this.check("body root turns to the heading", Math.abs(Mth.wrapDegrees(b.body() - this.slamHeading)) <= 1.0F, "root " + b.body());
               this.check("drawn hips match the take", Math.abs(Mth.wrapDegrees(b.hips() - b.authoredHips())) <= 1.0F, b.toString());
               this.check(
                  "feet travel along the heading",
                  b.distance() > 1.0 && Math.abs(Mth.wrapDegrees(b.travel() - this.slamHeading)) <= 2.0F,
                  "heading " + this.slamHeading + ", travelled " + b.distance() + " toward " + b.travel()
               );
            }
         }
      );
      this.server(
         "compare_damage",
         p -> {
            float markedDamage = this.marked.getMaxHealth() - this.marked.getHealth();
            float freshDamage = this.fresh.getMaxHealth() - this.fresh.getHealth();
            this.check(
               "three marks spend for eighteen percent extra",
               freshDamage > 0.0F && this.marked.isAlive() && this.fresh.isAlive() && Math.abs(markedDamage / freshDamage - 1.18) < 0.002,
               "marked damage " + markedDamage + ", fresh damage " + freshDamage
            );
            p.setHealth(0.2F * p.getMaxHealth());
            this.logStrain(p, "healed to 20 percent");
         }
      );
      s.action(
         "at_20", GAME, 0.35F, (mc, audit) -> this.check("20 percent holds", CloverDemonSlayerRpg.active(mc.player), "activation count " + this.activations())
      );
      this.server("heal", p -> p.setHealth(0.25F * p.getMaxHealth()));
      s.waitFor("recovered", GAME, 0.0F, 6.0F, mc -> !CloverDemonSlayerRpg.active(mc.player));
      s.waitFor("slam_recovered", GAME, 0.0F, 7.0F, mc -> onServer(mc, p -> CloverCastService.casting(p) == null));
      this.server(
         "throw_enemy_bolt",
         p -> {
            this.marked.discard();
            this.fresh.discard();
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.teleportTo(p.level(), this.arena.x, this.arena.y, this.arena.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            this.boltCaster = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
            this.boltCaster.setNoAi(true);
            this.boltCaster.snapTo(this.arena.x, this.arena.y, this.arena.z + 8.0, 180.0F, 0.0F);
            p.level().addFreshEntity(this.boltCaster);
            this.boltCasterId = this.boltCaster.getId();
            this.check(
               "hostile caster fires bolt",
               CloverCastService.tryCastNpc(this.boltCaster, "hage_three_leaf_mana_bolt", () -> p.position().add(0.0, 1.0, 0.0)),
               "eight blocks from sword"
            );
         }
      );
      s.waitFor("manual_spell_cut", GAME, 0.0F, 6.0F, mc -> {
         boolean ready = onServer(mc, p -> {
            CloverCastService.Running cast = CloverCastService.casting(this.boltCaster);
            return cast != null && p.level().getGameTime() >= cast.impactTick() - ComboOneChain.contactFrame(0) / 3 - 2L;
         });
         if (ready) {
            press(mc, 0.0F);
         }

         return ready;
      });
      s.waitFor(
         "cut_marks_distant_caster",
         GAME,
         0.0F,
         6.0F,
         mc -> mc.level.getEntity(this.boltCasterId) instanceof Mob caster && CloverDemonSlayerRpg.fractures(mc.player, caster) == 1
      );
      this.server("reenter", p -> {
         this.check("bolt cut before reaching player", p.getHealth() == p.getMaxHealth(), "HP " + p.getHealth());
         p.setGameMode(GameType.CREATIVE);
         this.check("speed restored", p.getAttributeValue(Attributes.MOVEMENT_SPEED) == this.ordinarySpeed, "normal speed " + this.ordinarySpeed);
         this.check("one activation before healing", this.activations() == 1, this.heard.toString());
         p.setHealth(0.15F * p.getMaxHealth());
         this.logStrain(p, "second threshold entry");
      });
      s.waitFor("second_activation", GAME, 0.0F, 8.0F, mc -> CloverDemonSlayerRpg.active(mc.player) && this.activations() == 2);
      this.server("sheathe", CloverModeService::keyToggle);
      s.waitFor(
         "returned",
         GAME,
         0.0F,
         10.0F,
         mc -> !CloverDemonSlayerRpg.active(mc.player) && !CloverUnrealSword.held(mc.player) && this.heard.getOrDefault("moves/asta_draw_return", 0) > 0
      );
      s.action(
         "sounds",
         GAME,
         0.8F,
         (mc, audit) -> {
            this.check(
               "single return and two entries", this.heard.getOrDefault("moves/asta_draw_return", 0) == 1 && this.activations() == 2, this.heard.toString()
            );
            mc.options.setCameraType(this.oldCamera);
            this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
            NeoForge.EVENT_BUS.unregister(this.listen);
         }
      );
      this.server("clear_arena", p -> {
         if (this.marked != null) {
            this.marked.discard();
         }

         if (this.fresh != null) {
            this.fresh.discard();
         }

         if (this.boltCaster != null) {
            this.boltCaster.discard();
         }

         p.setHealth(p.getMaxHealth());
         p.getFoodData().setFoodLevel(20);
      });
      s.done(GAME, 0.1F);
   }

   private void drawSlam(double now, float yaw, String clip, ComboOneMotion.Pose pose, float partial) {
      if (!(now > this.slamImpact) && pose != null && "move:asta_demon_slayer_leap_slam".equals(clip)) {
         LocalPlayer player = Minecraft.getInstance().player;
         ClientTakes.Play play = ClientTakes.of(player, now);
         if (play != null && play.cast() != null) {
            float heading = play.cast().yaw();
            Vec3 moved = player.getPosition(partial).subtract(play.cast().origin());
            this.slamBody = new AstaSwordRpgScenario.Body(
               now,
               heading,
               yaw,
               yaw + turn(pose, 12.0F),
               heading + turn(play.body(player, now), 12.0F),
               yaw + turn(pose, 22.0F),
               CloverAimMath.rotation(moved)[0],
               moved.horizontalDistance()
            );
         }
      }
   }

   private static float turn(ComboOneMotion.Pose pose, float y) {
      Vector3f side = new Vector3f(1.0F, 0.0F, 0.0F);
      pose.transform("bipedBody", new Vector3f(0.0F, y, 0.0F), side);
      return (float)Math.toDegrees(Math.atan2(side.z, side.x));
   }

   private int activations() {
      return this.heard.getOrDefault("moves/asta_im_not_done", 0);
   }

   private static void prepareTarget(Mob target) {
      target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
      target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      target.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      target.getAttribute(Attributes.SCALE).setBaseValue(1.2);
      target.setHealth(target.getMaxHealth());
   }

   private void logStrain(ServerPlayer p, String beat) {
      boolean drawn = CloverModeService.demonSlayerDrawn(p);
      boolean active = CloverDemonSlayerRpg.active(p);
      boolean eligible = CloverDemonSlayerRules.strained(active, drawn, p.getHealth(), p.getMaxHealth());
      this.script
         .log(
            beat
               + " HP "
               + p.getHealth()
               + "/"
               + p.getMaxHealth()
               + ", drawn "
               + drawn
               + ", eligible "
               + eligible
               + ", server active "
               + active
               + ", ground "
               + p.onGround()
         );
   }

   private static void press(Minecraft mc, float yaw) {
      ClientPacketDistributor.sendToServer(
         new TestSwordSwingPayload(yaw, mc.player.getInventory().getSelectedSlot(), ClientComboOne.equipmentEpoch(mc.player)), new CustomPacketPayload[0]
      );
   }

   private static boolean onServer(Minecraft mc, Predicate<ServerPlayer> check) {
      try {
         return HageQa.onServer(mc, check::test);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private void check(String name, boolean pass, String detail) {
      HageQa.result(this.script, name, pass, detail);
   }

   private void server(String name, Consumer<ServerPlayer> action) {
      this.script.action(name, GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         action.accept(p);
         return true;
      }));
   }

   private record Body(double tick, float heading, float body, float hips, float authoredHips, float chest, float travel, double distance) {
   }
}
