package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterLooks;
import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverClipCore;
import com.blockclover.magic.CloverComboDef;
import com.blockclover.magic.CloverComboService;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

final class BrawlNpcQa {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String KIT = "bandit_leader";
   private static final String OPTION = "string_long";
   private static final int FIVE = 31;
   private static final Set<String> BONES = Set.of("biped", "bipedBody", "bipedHead", "bipedRightArm", "bipedLeftArm", "bipedRightLeg", "bipedLeftLeg");
   private final long[] starts = new long[5];
   private final int[] blows = new int[5];
   private volatile int fighterId = -1;
   private volatile boolean active;
   private int drawn;

   static boolean approvedTracks(CloverComboDef combo) {
      if (combo != null && combo.steps().size() == 5 && !combo.steps().stream().anyMatch(step -> !step.hasOffArm() || !step.pose(0.0).keySet().equals(BONES))) {
         double lean = Math.toDegrees(combo.step(3).pose(5.0).get("biped").rot()[0]);
         double rearLeg = Math.toDegrees(combo.step(4).pose(0.0).get("bipedRightLeg").rot()[0]);
         return Math.abs(lean - 34.0) < 0.1 && Math.abs(rearLeg + 17.79) < 0.1;
      } else {
         return false;
      }
   }

   static boolean rendered(Minecraft mc, LivingEntity actor, ClientCombos.Run run) {
      double now = mc.level.getGameTime();
      if (run.combo.id().equals("basic_brawl") && !(run.local(now) < 2.0)) {
         EntityRenderer<? super LivingEntity, ?> renderer = mc.getEntityRenderDispatcher().getRenderer(actor);
         if (renderer instanceof LivingEntityRenderer<?, ?, ?> living
            && living.getModel() instanceof PlayerModel model
            && renderer.createRenderState(actor, 0.0F) instanceof AvatarRenderState state) {
            CloverPlayerAnimations.PoseFrame frame = (CloverPlayerAnimations.PoseFrame)state.getRenderData(CloverPlayerAnimations.POSE);
            if (frame != null && frame.cast() && frame.pose().keySet().equals(BONES)) {
               model.setupAnim(state);
               Map<String, CloverClipCore.BonePose> expected = run.pose(now);
               return Math.abs(model.rightLeg.xRot + expected.get("bipedRightLeg").rot()[0]) < 1.0E-4
                  && Math.abs(model.leftLeg.xRot + expected.get("bipedLeftLeg").rot()[0]) < 1.0E-4
                  && Math.abs(model.rightArm.xRot + expected.get("bipedRightArm").rot()[0]) < 1.0E-4
                  && Math.abs(model.body.yRot + expected.get("bipedBody").rot()[1]) < 1.0E-4;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   void add(ClientAudit.Script script, CloverComboDef combo, Supplier<Vec3> arena) {
      script.action("bandit_spawn", GAME, 0.2F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         NeoForge.EVENT_BUS.addListener(this::tick);
         NeoForge.EVENT_BUS.addListener(this::hurt);
         this.fighterId = HageQa.onServer(mc, player -> {
            Vec3 at = arena.get();
            player.teleportTo(player.level(), at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
            player.setHealth(player.getMaxHealth());
            CloverPerson fighter = CloverNpcs.spawnPerson(player.level(), "", at.add(0.0, 0.0, 2.0), 180.0F, true);
            if (fighter == null) {
               return -1;
            } else {
               fighter.setLook(FighterLooks.look("bandit_leader"));
               return fighter.getId();
            }
         });
      });
      script.waitFor("bandit_tracked", GAME, 0.5F, 8.0F, mc -> mc.level.getEntity(this.fighterId) instanceof CloverPerson);
      script.action(
         "bandit_five_hit_phase",
         GAME,
         0.8F,
         (mc, s) -> HageQa.result(
            s,
            "bandit_brain",
            HageQa.onServer(
               mc,
               player -> {
                  if (player.level().getEntity(this.fighterId) instanceof CloverPerson fighter
                     && FighterKits.attach(fighter, "bandit_leader", 1, player.getUUID())
                     && fighter.brain() instanceof McBrain brain) {
                     FighterDef kit = FighterDefs.get().kit("bandit_leader");
                     FighterDef.Option string = kit.option("string_long");
                     if (string != null && "basic_brawl".equals(string.combo()) && string.num("steps", 0.0) == 5.0) {
                        brain.kit()
                           .reload(
                              new FighterDef(
                                 kit.id(),
                                 kit.clips(),
                                 kit.scale(),
                                 kit.mode(),
                                 kit.senses(),
                                 kit.home(),
                                 kit.group(),
                                 kit.speeds(),
                                 kit.patience(),
                                 kit.breakout(),
                                 kit.bands(),
                                 List.of(string),
                                 kit.answers(),
                                 kit.phases()
                              )
                           );
                        fighter.setHealth(fighter.getMaxHealth() * 0.4F);
                        brain.kit().hurtBy(player.getUUID());
                        Arrays.fill(this.starts, -1L);
                        this.active = true;
                        return true;
                     } else {
                        return false;
                     }
                  } else {
                     return false;
                  }
               }
            ),
            "bandit leader with its authored five-hit option"
         )
      );
      script.waitFor(
         "bandit_plays_all_five",
         GAME,
         0.0F,
         24.0F,
         mc -> {
            if (mc.level.getEntity(this.fighterId) instanceof CloverPerson fighter) {
               Vec3 var6 = fighter.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
               mc.player.setYRot((float)Math.toDegrees(Math.atan2(-var6.x, var6.z)));
               mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(var6.y, var6.horizontalDistance()))));
               ClientCombos.Run run = ClientCombos.current(this.fighterId, mc.level.getGameTime());
               if (run != null
                  && (this.drawn & 1 << run.start.step()) == 0
                  && run.local(mc.level.getGameTime()) >= run.step.hits()[0]
                  && rendered(mc, fighter, run)) {
                  this.drawn = this.drawn | 1 << run.start.step();
                  Screenshot.grab(script.output().toFile(), "npc_step" + (run.start.step() + 1) + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> {});
               }

               return this.drawn == 31;
            } else {
               return false;
            }
         }
      );
      script.action(
         "bandit_contacts_and_cleanup",
         GAME,
         0.2F,
         (mc, s) -> {
            boolean passed = HageQa.onServer(mc, player -> {
               this.active = false;
               if (player.level().getEntity(this.fighterId) instanceof CloverPerson fighter) {
                  fighter.discard();
               }

               player.setHealth(player.getMaxHealth());

               for (int i = 0; i < 5; i++) {
                  if (this.starts[i] < 0L || this.blows[i] != 1 || i > 0 && this.starts[i] - this.starts[i - 1] != combo.step(i - 1).chain()) {
                     return false;
                  }
               }

               return true;
            });
            HageQa.result(
               s,
               "bandit_service_hits_and_render",
               passed && this.drawn == 31,
               "start ticks "
                  + Arrays.toString(this.starts)
                  + ", contact blows "
                  + Arrays.toString(this.blows)
                  + ", rendered steps "
                  + Integer.toBinaryString(this.drawn)
            );
         }
      );
   }

   private void tick(Post event) {
      if (this.active && !event.getServer().getPlayerList().getPlayers().isEmpty()) {
         ServerPlayer player = (ServerPlayer)event.getServer().getPlayerList().getPlayers().getFirst();
         if (player.level().getEntity(this.fighterId) instanceof CloverPerson fighter) {
            player.setHealth(player.getMaxHealth());
            CloverComboService.Running run = CloverComboService.running(fighter);
            if (run != null && run.comboId().equals("basic_brawl")) {
               this.starts[run.step()] = run.startTick();
               Vec3 at = fighter.position().add(Vec3.directionFromRotation(0.0F, run.yaw()).scale(1.6));
               player.teleportTo(player.level(), at.x, at.y, at.z, Set.of(), player.getYRot(), player.getXRot(), true);
               player.setDeltaMovement(Vec3.ZERO);
            }
         }
      }
   }

   private void hurt(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post event) {
      if (this.active
         && event.getEntity() instanceof ServerPlayer player
         && event.getSource().getEntity() instanceof CloverPerson fighter
         && fighter.getId() == this.fighterId
         && event.getSource().is(Combat.STRIKE)
         && !(event.getInflictedDamage() <= 0.0F)) {
         CloverComboService.Running run = CloverComboService.running(fighter);
         if (run != null
            && run.comboId().equals("basic_brawl")
            && player.level().getGameTime() == run.startTick() + CloverComboService.hitTick(run.comboId(), run.step())) {
            this.blows[run.step()]++;
         }
      }
   }
}
