package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.camera.CloverFacing;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class GrimoireCastRigScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int[] ARM_JOINTS = new int[]{3, 4, 5, 6};
   private static final int[] LOWER_JOINTS = new int[]{4, 6, 8, 10};
   private final Quaternionf[] initialArm = new Quaternionf[ARM_JOINTS.length];
   private CameraType camera;
   private boolean combat;
   private CloverPlayerGrimoire books;
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private float yaw;
   private float pitch;
   private GameType mode;
   private ItemStack hand;
   private double mana;
   private String move;
   private String expected;
   private String lastClip;
   private long firstTick;
   private long lastTick;
   private int samples;
   private double motion;
   private double bend;
   private int alignedTicks;
   private boolean turned;
   private double bestSoleError;
   private double bestLookError;

   @Override
   public String description() {
      return "Articulated casts for all nine tower grimoires, and real footwork and look during both mobile keyed spells";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.action("save_and_stage", GAME, 0.4F, (mc, audit) -> {
         this.camera = mc.options.getCameraType();
         this.combat = BattleMode.on();
         HageQa.onServer(mc, p -> {
            this.books = CloverPlayerGrimoire.of(p);
            this.mode = p.gameMode();
            this.hand = p.getMainHandItem().copy();
            this.mana = CloverMana.current(p);
            this.home = p.position();
            this.dimension = p.level().dimension();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            ServerLevel flat = p.level().getServer().overworld();
            int y = flat.getChunk(60, 60).getHeight(Types.MOTION_BLOCKING, 964, 964) + 1;
            p.teleportTo(flat, 964.5, y, 964.5, Set.of(), 0.0F, 15.0F, true);
            p.setGameMode(GameType.ADVENTURE);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            return null;
         });
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         CharacterRenderer.observeSwordDraws(this::draw);
      });

      for (GrimoirePoolRules.Entry entry : GrimoirePoolRules.pool()) {
         this.book(s, CloverGrimoires.book(entry.id()), true);
      }

      this.book(s, CloverGrimoires.book("hage_three_leaf"), false);
      this.book(s, CloverGrimoires.book("luck"), false);
      s.action("restore", GAME, 0.0F, (mc, audit) -> {
         CharacterRenderer.observeSwordDraws(null);
         mc.options.setCameraType(this.camera);
         if (BattleMode.on() != this.combat) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
            CloverMana.set(p, this.mana);
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      s.done(GAME, 0.3F);
   }

   private void book(ClientAudit.Script s, CloverGrimoires.Book book, boolean nativeTake) {
      String id = book.id();
      String attack = book.moves().getFirst().id();
      boolean sword = "asta_demon_slayer_sword".equals(book.mode());
      s.action(id + "_bind", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, book);
         CloverMana.fill(p);
         return null;
      }));
      s.waitFor(
         id + "_equipped", GAME, 0.0F, 8.0F, mc -> CloverPlayerGrimoire.is(mc.player, id) && mc.player.getMainHandItem().isEmpty() && mc.player.onGround()
      );
      s.action(id + "_open_combat", GAME, 0.0F, (mc, audit) -> {
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      s.waitFor(id + "_attack_pages_visible", GAME, 0.0F, 5.0F, mc -> {
         MoveBarPaint.Bar bar = BattleMode.bar();
         return BattleMode.bookBar() && bar != null && bar.look() == MoveBarPaint.look(id) && bar.open() == 6;
      });
      if (sword) {
         s.action("asta_draw", GAME, 0.0F, (mc, audit) -> KeyMapping.click(mc.options.keyHotbarSlots[0].getKey()));
         s.waitFor("asta_sword_in_hand", GAME, 0.0F, 12.0F, mc -> CloverUnrealSword.held(mc.player));
      }

      if (!nativeTake) {
         s.action(id + "_strafe", GAME, 0.0F, (mc, audit) -> {
            mc.player.setYRot(0.0F);
            mc.player.setXRot(0.0F);
            mc.options.keyRight.setDown(true);
         });
         s.waitFor(
            id + "_walking_before_cast",
            GAME,
            0.0F,
            5.0F,
            mc -> mc.player.walkAnimation.speed() >= 0.2F && mc.player.getDeltaMovement().horizontalDistance() > 0.05
         );
      }

      s.action(
         id + "_attack_key",
         GAME,
         0.2F,
         (mc, audit) -> {
            this.move = attack;
            this.expected = nativeTake ? "move:" + attack : "player/keyed_cast";
            this.lastClip = "";
            this.firstTick = this.lastTick = -1L;
            this.samples = 0;
            this.motion = this.bend = 0.0;
            this.alignedTicks = 0;
            this.turned = false;
            this.bestSoleError = this.bestLookError = Double.POSITIVE_INFINITY;
            CloverCastRigCore rig = CloverPlayerAnimations.rig(attack);
            HageQa.result(
               audit, id + "_source", rig != null && rig.hasTakes() == nativeTake, attack + (nativeTake ? " imports native takes" : " uses authored keys")
            );
            HageQa.castPage(mc, attack);
         }
      );
      s.waitFor(id + "_server_cast", GAME, 0.0F, 6.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return cast != null && this.move.equals(cast.moveId());
      });
      if (!nativeTake) {
         s.action(id + "_turn_while_strafing", GAME, 0.0F, (mc, audit) -> {
            mc.player.setYRot(30.0F);
            mc.player.setXRot(-23.0F);
            this.turned = true;
         });
         s.waitFor(id + "_submitted_gait_and_head_match", GAME, 0.0F, 5.0F, mc -> this.alignedTicks >= 2);
      }

      s.waitFor(id + "_animated_body", GAME, 0.0F, 8.0F, mc -> this.samples >= 3 && this.bend > 1.0 && this.motion > 0.25);
      s.action(
         id + "_report",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.result(
            audit,
            id + "_jointed_body",
            this.samples >= 3 && this.bend > 1.0 && this.motion > 0.25,
            String.format(
               Locale.ROOT,
               "%s, expected %s, last submitted %s, %d different cast ticks (%d to %d), arm motion %.2f°, max elbow/knee bend %.2f°",
               attack,
               this.expected,
               this.lastClip,
               this.samples,
               this.firstTick,
               this.lastTick,
               this.motion,
               this.bend
            )
         )
      );
      s.capture(id + "_attack_f5", GAME, 0.0F);
      if (!nativeTake) {
         s.action(
            id + "_release_strafe",
            GAME,
            0.0F,
            (mc, audit) -> {
               HageQa.result(
                  audit,
                  id + "_walk_and_look",
                  this.alignedTicks >= 2,
                  String.format(
                     Locale.ROOT,
                     "%d cast ticks matched both soles and aim, closest sole distance %.3f model pixels, closest look error %.2f°",
                     this.alignedTicks,
                     this.bestSoleError,
                     this.bestLookError
                  )
               );
               mc.options.keyRight.setDown(false);
            }
         );
      }

      s.waitFor(id + "_cast_finished", GAME, 0.0F, 25.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      if (sword) {
         s.action("asta_sheathe", GAME, 0.0F, (mc, audit) -> KeyMapping.click(mc.options.keyHotbarSlots[0].getKey()));
         s.waitFor("asta_sheathed", GAME, 0.0F, 12.0F, mc -> ClientModes.get(mc.player.getId(), mc.level.getGameTime()) == null);
      }
   }

   private void draw(double now, float bodyYaw, String clip, ComboOneMotion.Pose pose, float partialTick) {
      if (this.move != null) {
         Minecraft mc = Minecraft.getInstance();
         long tick = (long)Math.floor(now);
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), tick);
         if (cast != null && this.move.equals(cast.moveId()) && tick >= cast.startTick() + 2L) {
            this.lastClip = clip;
            if (pose != null && this.expected.equals(clip) && tick != this.lastTick) {
               for (int joint : LOWER_JOINTS) {
                  Quaternionf rotation = pose.boneRotation(joint);
                  if (!rotation.isFinite() || Math.abs(rotation.lengthSquared() - 1.0F) > 0.01) {
                     return;
                  }

                  this.bend = Math.max(this.bend, degrees(rotation.w()));
               }

               for (int i = 0; i < ARM_JOINTS.length; i++) {
                  Quaternionf current = pose.boneRotation(ARM_JOINTS[i]);
                  if (this.samples == 0) {
                     this.initialArm[i] = new Quaternionf(current);
                  } else {
                     this.motion = Math.max(this.motion, degrees(current.dot(this.initialArm[i])));
                  }
               }

               if (this.samples++ == 0) {
                  this.firstTick = tick;
               }

               this.lastTick = tick;
               if (this.turned && mc.options.keyRight.isDown()) {
                  this.measureMovement(now, bodyYaw, pose, partialTick);
               }
            }
         }
      }
   }

   private void measureMovement(double now, float yaw, ComboOneMotion.Pose pose, float partial) {
      LocalPlayer player = Minecraft.getInstance().player;
      ClientSwordLocomotion.Frame gait = ClientMeleeLocomotion.observedGait(player, now);
      if (gait != null
         && gait.clipId().startsWith("ue_melee_s2_walk_combat")
         && !(player.walkAnimation.speed(partial) < 0.2F)
         && !(Math.abs(player.getXRot() + 23.0F) > 0.01)) {
         double feet = 0.0;

         for (boolean right : new boolean[]{false, true}) {
            String bone = right ? "bipedRightShin" : "bipedLeftShin";
            Vector3f sole = new Vector3f(right ? 2.0F : -2.0F, 0.0F, 0.0F);
            Vector3f stride = new Vector3f(sole);
            pose.transform(bone, sole, new Vector3f());
            gait.pose().transform(bone, stride, new Vector3f());
            stride.rotateY((float)Math.toRadians(yaw - gait.bodyYaw()));
            feet = Math.max(feet, (double)sole.distance(stride));
         }

         Vector3f facing = new Vector3f(0.0F, 0.0F, -1.0F);
         pose.transform("bipedHead", new Vector3f(0.0F, 24.0F, 0.0F), facing);
         CloverFacing.Aim aim = CloverFacing.swordAim(player, partial);
         float head = aim == null ? Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot) : aim.headYaw();
         float pitch = aim == null ? Mth.lerp(partial, player.xRotO, player.getXRot()) : aim.pitch();
         double actualYaw = Math.toDegrees(Math.atan2(facing.x, -facing.z));
         double actualPitch = Math.toDegrees(Math.atan2(-facing.y, Math.hypot(facing.x, facing.z)));
         double look = Math.max(Math.abs(Mth.wrapDegrees(head - yaw - actualYaw)), Math.abs(pitch - actualPitch));
         this.bestSoleError = Math.min(this.bestSoleError, feet);
         this.bestLookError = Math.min(this.bestLookError, look);
         if (feet < 0.12 && look < 3.0) {
            this.alignedTicks++;
         }
      }
   }

   private static double degrees(double dot) {
      return Math.toDegrees(2.0 * Math.acos(Math.min(1.0, Math.abs(dot))));
   }
}
