package net.samuel.softandwet.fabric.client;

import dev.architectury.networking.NetworkManager;
import dev.architectury.networking.NetworkManager.Side;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.arna.jcraft.common.util.IJCraftAnimatedPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.samuel.softandwet.SoftAndWetAddon;
import net.samuel.softandwet.util.SoftAndWetNetworking;

public final class SoftAndWetPlayerAnimations {
   private static final Map<Integer, SoftAndWetPlayerAnimations.Active> ACTIVE = new HashMap<>();

   private SoftAndWetPlayerAnimations() {
   }

   public static void register() {
      NetworkManager.registerReceiver(Side.S2C, SoftAndWetNetworking.S2C_PLAYER_ANIMATION, (buf, context) -> {
         int id = buf.readVarInt();
         String name = buf.readUtf();
         int duration = buf.readVarInt();
         context.queue(() -> play(id, name, duration));
      });
   }

   private static void play(int id, String name, int duration) {
      Minecraft client = Minecraft.getInstance();
      if (client.level != null && client.level.getEntity(id) instanceof Player player) {
         if (duration == 0) {
            SoftAndWetPlayerAnimations.Active active = ACTIVE.get(id);
            if (active != null && active.name.equals(name)) {
               stop(active);
               ACTIVE.remove(id);
            }
         } else {
            KeyframeAnimation animation = PlayerAnimationRegistry.getAnimation(SoftAndWetAddon.jcraftId(name));
            if (animation != null && player instanceof IJCraftAnimatedPlayer animated) {
               ModifierLayer layer = animated.jcraft_getModAnimation();

               while (layer.size() > 0) {
                  layer.removeModifier(0);
               }

               KeyframeAnimationPlayer playback = new KeyframeAnimationPlayer(animation);
               layer.setAnimation(playback);
               ACTIVE.put(id, new SoftAndWetPlayerAnimations.Active(player, name, playback, duration));
               return;
            }
         }
      }
   }

   public static void tick(Minecraft client) {
      if (client.level == null) {
         ACTIVE.clear();
      } else {
         Iterator<SoftAndWetPlayerAnimations.Active> iterator = ACTIVE.values().iterator();

         while (iterator.hasNext()) {
            SoftAndWetPlayerAnimations.Active active = iterator.next();
            if (--active.remaining <= 0 || active.player.isRemoved()) {
               stop(active);
               iterator.remove();
            }
         }
      }
   }

   private static void stop(SoftAndWetPlayerAnimations.Active active) {
      ModifierLayer<IAnimation> layer = ((IJCraftAnimatedPlayer)active.player).jcraft_getModAnimation();
      if (layer.getAnimation() == active.playback) {
         layer.setAnimation(null);
      }
   }

   private static final class Active {
      private final Player player;
      private final String name;
      private final KeyframeAnimationPlayer playback;
      private int remaining;

      private Active(Player player, String name, KeyframeAnimationPlayer playback, int remaining) {
         this.player = player;
         this.name = name;
         this.playback = playback;
         this.remaining = remaining;
      }
   }
}
