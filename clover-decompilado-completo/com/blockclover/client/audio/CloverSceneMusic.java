package com.blockclover.client.audio;

import com.blockclover.client.config.CloverClientConfig;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.OptionInstance.UnitDouble;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.client.event.ScreenEvent.Closing;
import net.neoforged.neoforge.client.event.ScreenEvent.Init.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class CloverSceneMusic extends AbstractTickableSoundInstance {
   public static final SoundSource SOURCE = SoundSource.MASTER;

   public CloverSceneMusic(SoundEvent event, double gain, boolean loop) {
      super(event, SOURCE, SoundInstance.createUnseededRandom());
      this.looping = loop;
      this.relative = true;
      this.attenuation = Attenuation.NONE;
      this.volume = (float)gain;
   }

   public void gain(double value) {
      this.volume = (float)value;
   }

   public float gain() {
      return this.volume;
   }

   public float getVolume() {
      return super.getVolume() * (float)CloverClientConfig.modMusicVolume();
   }

   public boolean canStartSilent() {
      return true;
   }

   public void tick() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (e.getScreen() instanceof SoundOptionsScreen) {
            for (GuiEventListener child : e.getListenersList()) {
               if (child instanceof OptionsList list) {
                  list.addBig(option());
               }
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(Closing.class, e -> {
         if (e.getScreen() instanceof SoundOptionsScreen) {
            CloverClientConfig.saveModMusicVolume();
         }
      });
   }

   public static OptionInstance<Double> option() {
      return new OptionInstance(
         "blockclover.options.scene_music",
         OptionInstance.cachedConstantTooltip(Component.translatable("blockclover.options.scene_music.tooltip")),
         (caption, value) -> (Component)(value == 0.0
            ? Options.genericValueLabel(caption, CommonComponents.OPTION_OFF)
            : Component.translatable("options.percent_value", new Object[]{caption, (int)(value * 100.0)})),
         UnitDouble.INSTANCE,
         CloverClientConfig.modMusicVolume(),
         CloverClientConfig::setModMusicVolume
      );
   }
}
