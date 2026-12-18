package com.blockclover.client.combat;

import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverMeleeCombo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientMeleeCombo {
   private static LocalPlayer owner;
   private static MeleeComboChain.State last = MeleeComboChain.State.NONE;
   private static CloverMeleeCombo.Travel travel;

   private ClientMeleeCombo() {
   }

   static MeleeComboChain.State displayState(AbstractClientPlayer player, double tick) {
      MeleeComboChain.State state = CloverMeleeCombo.state(player);
      if (state.queued() && tick * 3.0 >= state.handoffFrame()) {
         state = CloverMeleeCombo.buffered(player, state);
      }

      return state.released() ? MeleeComboChain.State.NONE : state;
   }

   @Nullable
   public static ClientSwordLocomotion.Frame frame(AbstractClientPlayer player, float partialTick) {
      if (ClientMeleeLocomotion.eligible(player) && CloverMeleeCombo.supported(player)) {
         double tick = (double)player.level().getGameTime() + partialTick;
         MeleeComboChain.State state = displayState(player, tick);
         if (!state.active(tick)) {
            return null;
         } else {
            double age = state.localFrames(tick);
            double seconds = age / 60.0;
            String id = MeleeComboChain.clip(state.step());
            float facing = state.bodyYaw(tick);
            ComboOneMotion.Pose pose = ComboOneMotion.sampleLocomotion(id, seconds);
            int blend = Math.min(9, Math.max(4, MeleeComboChain.contactFrame(state.step()) - 1));
            if (state.previousStep() >= 0 && age < blend && (state.step() == 0 || state.previousAge() != MeleeComboChain.chainFrames(state.previousStep()))) {
               ComboOneMotion.Pose outgoing = ComboOneMotion.sampleLocomotion(MeleeComboChain.clip(state.previousStep()), (state.previousAge() + age) / 60.0);
               outgoing = ComboOneMotion.rebaseYaw(outgoing, state.previousYaw() - facing);
               float u = (float)age / blend;
               pose = ComboOneMotion.blend(outgoing, pose, u * u * (3.0F - 2.0F * u));
            }

            return ClientMeleeLocomotion.attackFrame(player, partialTick, id, seconds, facing, pose);
         }
      } else {
         return null;
      }
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ClientMeleeCombo::tick);
   }

   private static void tick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      if (!mc.isPaused()) {
         LocalPlayer player = mc.player;
         MeleeComboChain.State state = player == null ? MeleeComboChain.State.NONE : CloverMeleeCombo.state(player);
         if (player != null && CloverMeleeCombo.supported(player) && state.step() >= 0) {
            long frame = (player.level().getGameTime() + 1L) * 3L;
            if (state.released()) {
               if (state.queued() && frame >= state.handoffFrame()) {
                  if (last.startFrame() != state.handoffFrame() || owner != player) {
                     owner = player;
                     last = CloverMeleeCombo.buffered(player, state);
                     travel = new CloverMeleeCombo.Travel(player, last);
                  }

                  travel.advance(MeleeComboChain.takeFrames(Math.max(0L, frame - last.startFrame())));
               }
            } else {
               boolean projected = state.queued()
                  && frame >= state.handoffFrame()
                  && last.startFrame() == state.handoffFrame()
                  && last.step() == (state.step() + 1) % 5;
               if (owner != player
                  || travel == null
                  || !projected
                     && (
                        last.startFrame() != state.startFrame()
                           || last.step() != state.step()
                           || last.x() != state.x()
                           || last.z() != state.z()
                           || last.targetId() != state.targetId()
                           || last.yaw() != state.yaw()
                     )) {
                  owner = player;
                  player.move(MoverType.SELF, new Vec3(state.x() - player.getX(), 0.0, state.z() - player.getZ()));
                  travel = new CloverMeleeCombo.Travel(player, state);
                  last = state;
               }

               if (!projected && state.queued() && frame >= state.handoffFrame()) {
                  travel.advance(MeleeComboChain.chainFrames(state.step()));
                  last = CloverMeleeCombo.buffered(player, state);
                  travel = new CloverMeleeCombo.Travel(player, last);
               }

               travel.advance(MeleeComboChain.takeFrames(Math.max(0L, frame - last.startFrame())));
            }
         } else {
            owner = null;
            travel = null;
            last = MeleeComboChain.State.NONE;
         }
      }
   }
}
