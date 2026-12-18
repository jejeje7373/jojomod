package com.blockclover.client.combat;

import com.blockclover.magic.CloverSwordBrake;
import com.blockclover.magic.CloverUnrealSword;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientSwordBrake {
   @Nullable
   private static LocalPlayer owner;
   @Nullable
   private static CloverSwordBrake.Motion motion;
   private static Vec3 previous = Vec3.ZERO;
   private static boolean forward;
   private static int tick;
   private static int slot;

   private ClientSwordBrake() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ClientSwordBrake::input);
      NeoForge.EVENT_BUS.addListener(event -> reset());
   }

   private static void reset() {
      owner = null;
      motion = null;
      forward = false;
      tick = 0;
   }

   public static int step(LocalPlayer p) {
      return p == owner && motion != null ? tick : 0;
   }

   private static void input(MovementInputUpdateEvent event) {
      if (event.getEntity() instanceof LocalPlayer p) {
         if (!CloverUnrealSword.held(p)) {
            if (owner != null) {
               reset();
            }
         } else {
            int selected = p.getInventory().getSelectedSlot();
            if (owner != p || selected != slot) {
               reset();
               owner = p;
               slot = selected;
               previous = p.position();
            }

            Vec3 position = p.position();
            Vec3 incoming = position.subtract(previous);
            previous = position;
            Input keys = event.getInput().keyPresses;
            boolean released = forward && !CloverSwordBrake.locomotionInput(keys);
            forward = keys.forward() && !keys.backward();
            if (!CloverSwordBrake.locomotionInput(keys)
               && !keys.jump()
               && !keys.shift()
               && CloverSwordBrake.eligible(p)
               && !p.horizontalCollision
               && !ClientControlLock.locked()) {
               if (released && p.isSprinting() && CloverSwordBrake.validPace(p, incoming)) {
                  motion = new CloverSwordBrake.Motion(CloverUnrealSword.combatStance(p), incoming.x, incoming.z);
                  tick = 0;
               }

               if (motion != null) {
                  if (tick >= motion.duration()) {
                     motion = null;
                     return;
                  }

                  Vec3 delta = motion.step(tick++);
                  p.setDeltaMovement(delta.x, p.getDeltaMovement().y, delta.z);
               }
            } else {
               motion = null;
            }
         }
      }
   }
}
