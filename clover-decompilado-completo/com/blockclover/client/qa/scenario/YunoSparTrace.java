package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.npc.CloverFighter;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

final class YunoSparTrace {
   private long lastSample = -1L;
   private long heldSince = -1L;
   private boolean capture;
   private boolean captured;
   private String pending;

   void sample(ServerPlayer player, Mob rival, Vec3 ring, boolean warning, int bout) {
      long now = player.level().getGameTime();
      if (this.lastSample == -1L || now >= this.lastSample + 10L) {
         if (this.lastSample == -1L || now - this.lastSample > 25L) {
            this.heldSince = -1L;
         }

         this.lastSample = now;
         Vec3 owner = player.position();
         Vec3 foe = rival.position();
         double distance = owner.distanceTo(foe);
         if (distance < 4.75 || distance > 7.25) {
            this.heldSince = -1L;
         } else if (this.heldSince == -1L) {
            this.heldSince = now;
         }

         this.capture = !this.captured && this.heldSince >= 0L && now - this.heldSince >= 120L;
         ServerLevel level = player.level();
         BlockHitResult hit = level.clip(new ClipContext(owner.add(0.0, 0.5, 0.0), foe.add(0.0, 0.5, 0.0), Block.COLLIDER, Fluid.NONE, player));
         String obstruction = hit.getType() == Type.MISS
            ? "clear"
            : level.getBlockState(hit.getBlockPos()).getBlock() + "@" + hit.getBlockPos().toShortString();
         String action = "none";
         if (rival instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain) {
            KitBrain.View view = brain.kit().view();
            action = view.state() + "/" + view.band() + "/" + view.option() + "/" + view.phase() + "/" + view.phaseTick();
         }

         this.pending = String.format(
            Locale.ROOT,
            "YUNO_SPACING tick=%d bout=%d owner=%s rival=%s ring=%s ownerRing=%.2f rivalRing=%.2f dxz=%.2f dy=%.2f los=%s feetRay=%s ownerCollision=%s rivalCollision=%s warning=%s action=%s",
            now,
            bout,
            pos(owner),
            pos(foe),
            pos(ring),
            owner.distanceTo(ring),
            foe.distanceTo(ring),
            foe.subtract(owner).horizontalDistance(),
            foe.y - owner.y,
            player.hasLineOfSight(rival),
            obstruction,
            player.horizontalCollision,
            rival.horizontalCollision,
            warning,
            action
         );
      }
   }

   void keys(ClientAudit.Script script, Minecraft mc, boolean returning) {
      if (this.pending != null) {
         String row = this.pending
            + " ringReturn="
            + returning
            + " up="
            + mc.options.keyUp.isDown()
            + " back="
            + mc.options.keyDown.isDown()
            + " left="
            + mc.options.keyLeft.isDown()
            + " right="
            + mc.options.keyRight.isDown()
            + " jump="
            + mc.options.keyJump.isDown();
         script.log(row);
         BlockClover.LOGGER.info("{}", row);
         if (this.capture) {
            this.captured = true;
            script.captureFrame(mc, "yuno_sustained_gap");
            script.log("YUNO_GAP_FRAME " + row);
         }

         this.pending = null;
      }
   }

   private static String pos(Vec3 p) {
      return String.format(Locale.ROOT, "(%.2f,%.2f,%.2f)", p.x, p.y, p.z);
   }
}
