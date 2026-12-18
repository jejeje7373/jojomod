package com.blockclover.client.magic;

import com.blockclover.aim.SpellClip;
import com.blockclover.client.CloverPressGate;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.network.MimosaActionPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientMimosa {
   private static final Map<ClientMimosa.Cast, ClientMimosa.Plant> PLANTS = new HashMap<>();
   private static ClientLevel level;

   private ClientMimosa() {
   }

   public static void register(IEventBus bus) {
      bus.addListener(RegisterClientPayloadHandlersEvent.class, e -> e.register(CloverMimosaEventPayload.TYPE, (p, ctx) -> receive(p)));
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, ClientMimosa::tick);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ClientMimosa::attack);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> reset(null));
   }

   private static void reset(ClientLevel next) {
      PLANTS.clear();
      level = next;
   }

   private static void receive(CloverMimosaEventPayload p) {
      ClientLevel current = Minecraft.getInstance().level;
      if (level != current) {
         reset(current);
      }

      if (level != null) {
         ClientMimosaEffects.accept(p);
         ClientMimosaSound.accept(p);
         ClientMimosa.Cast key = new ClientMimosa.Cast(p.casterId(), p.start(), p.move(), p.event().startsWith("sprout_") ? p.targetId() : -1);
         String var3 = p.event();
         switch (var3) {
            case "plant":
               boolean basket = p.move().equals("mimosa_dream_healing_flower_basket");
               CloverMimosaKit.Page rule = basket ? CloverMimosaKit.placed() : CloverMimosaKit.page(p.move());
               long opens = p.tick() + (basket ? rule.growTicks() : 0);
               PLANTS.put(key, new ClientMimosa.Plant(p.pos(), -1, basket, opens, opens + rule.ticks()));
               break;
            case "bind":
            case "sprout_bind":
               PLANTS.put(key, new ClientMimosa.Plant(p.pos(), p.targetId(), false, p.tick(), p.tick() + CloverMimosaKit.page(p.move()).bloomTicks()));
               break;
            case "shelter":
               PLANTS.put(key, new ClientMimosa.Plant(p.pos(), p.targetId(), false, p.tick(), p.tick() + CloverMimosaKit.page(p.move()).ticks()));
               break;
            case "bloom":
            case "end":
            case "break":
            case "miss":
            case "sprout_bloom":
            case "sprout_end":
            case "sprout_break":
               PLANTS.remove(key);
         }
      }
   }

   private static void tick(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (level != mc.level) {
         reset(mc.level);
      }

      if (level != null && !mc.isPaused()) {
         long now = level.getGameTime();
         PLANTS.values().removeIf(p -> now >= p.expires);
         if (mc.gui.screen() == null
            && mc.player != null
            && !mc.player.isSpectator()
            && !CloverTaskCamera.blocksCombat()
            && aimed(mc.player, true)
            && CloverPressGate.fresh(mc.options.keySwapOffhand)) {
            send(mc.player, MimosaActionPayload.Action.ENTER);
         }
      }
   }

   private static void attack(InteractionKeyMappingTriggered e) {
      Minecraft mc = Minecraft.getInstance();
      if (e.isAttack()
         && mc.player != null
         && !mc.player.isSpectator()
         && mc.gui.screen() == null
         && !CloverTaskCamera.blocksCombat()
         && aimed(mc.player, false)) {
         send(mc.player, MimosaActionPayload.Action.STRIKE);
         e.setCanceled(true);
      }
   }

   private static void send(LocalPlayer player, MimosaActionPayload.Action action) {
      CloverShoulderAim.resend(player);
      ClientPacketDistributor.sendToServer(new MimosaActionPayload(action), new CustomPacketPayload[0]);
   }

   private static boolean aimed(LocalPlayer player, boolean entering) {
      if (level != null && !PLANTS.isEmpty()) {
         Vec3 eye = player.getEyePosition();
         Vec3 look = CloverShoulderAim.look(player, 1.0F);
         CloverMimosaKit.Page placement = CloverMimosaKit.placed();
         Vec3 end = eye.add(look.scale(player.entityInteractionRange()));
         if (!entering) {
            BlockHitResult wall = SpellClip.clip(level, eye, end, player);
            if (wall.getType() == Type.BLOCK) {
               end = wall.getLocation();
            }

            if (Minecraft.getInstance().hitResult instanceof EntityHitResult hit && eye.distanceToSqr(hit.getLocation()) < eye.distanceToSqr(end)) {
               end = hit.getLocation();
            }
         }

         for (Entry<ClientMimosa.Cast, ClientMimosa.Plant> entry : PLANTS.entrySet()) {
            ClientMimosa.Plant p = entry.getValue();
            if (level.getEntity(entry.getKey().owner) instanceof LivingEntity owner) {
               boolean ally = CloverLotusCombat.ally(player, owner);
               if (entering == ally && (!entering || p.open && level.getGameTime() >= p.opens)) {
                  if (!entering) {
                     String move = entry.getKey().move();
                     if (!move.equals("mimosa_flower_of_truth")
                        || p.target != player.getId() && level.getEntity(p.target) instanceof LivingEntity patient && CloverLotusCombat.ally(player, patient)) {
                        double radius = move.equals("mimosa_magic_flower_guidepost")
                           ? 0.65
                           : (entry.getKey().sprout >= 0 ? CloverMimosaKit.page(move).sproutRadius() : CloverMimosaKit.page(move).radius());
                        AABB box = AABB.ofSize(p.point.add(0.0, 0.9, 0.0), radius * 2.0, 1.8, radius * 2.0);
                        if (box.contains(eye) || box.clip(eye, end).isPresent()) {
                           return true;
                        }
                     }
                  } else {
                     Vec3 center = p.point.add(0.0, 0.7, 0.0);
                     if (player.position().distanceToSqr(p.point) <= placement.enterRange() * placement.enterRange()
                        && look.dot(center.subtract(eye).normalize()) >= Math.cos(Math.toRadians(placement.aimCone()))
                        && SpellClip.clear(level, eye, center, player)) {
                        return true;
                     }
                  }
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private record Cast(int owner, long start, String move, int sprout) {
   }

   private record Plant(Vec3 point, int target, boolean open, long opens, long expires) {
   }
}
