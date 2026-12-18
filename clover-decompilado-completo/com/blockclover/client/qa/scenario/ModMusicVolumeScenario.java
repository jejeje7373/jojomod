package com.blockclover.client.qa.scenario;

import com.blockclover.client.audio.CloverSceneMusic;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.exam.ClientKikka;
import com.blockclover.client.exam.KikkaSceneAudio;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.mojang.blaze3d.audio.Channel;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.ChannelAccess.ChannelHandle;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.neoforged.fml.loading.FMLPaths;
import org.lwjgl.openal.AL10;

public final class ModMusicVolumeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double MASTER = 0.5;
   private double master;
   private double music;
   private double mod;
   private SoundInstance score;
   private volatile float alGain = Float.NaN;

   @Override
   public String description() {
      return "Scene music volume: independent of vanilla Music, live slider, persisted";
   }

   @Override
   public long timeoutSeconds() {
      return 150L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("player_in_world", GAME, 0.0F, 15.0F, mc -> mc.player != null);
      s.action("land_player", GAME, 0.0F, (mc, audit) -> {
         UUID id = mc.player.getUUID();
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            ServerLevel level = p.level();
            int x = p.getBlockX();
            int z = p.getBlockZ();
            int y = level.getChunk(x >> 4, z >> 4).getHeight(Types.MOTION_BLOCKING, x, z) + 1;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.teleportTo(level, x + 0.5, y, z + 0.5, Set.of(), p.getYRot(), 0.0F, true);
         });
      });
      s.waitFor("participant_on_ground", GAME, 0.0F, 15.0F, mc -> mc.player.onGround());
      s.action("set_buses", GAME, 0.0F, (mc, audit) -> {
         this.master = bus(mc, SoundSource.MASTER);
         this.music = bus(mc, SoundSource.MUSIC);
         this.mod = CloverClientConfig.modMusicVolume();
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.5);
         mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(1.0);
         CloverSceneMusic.option().set(1.0);
      });
      s.action("play_arrival", GAME, 0.0F, (mc, audit) -> mc.player.connection.sendCommand("blockclover kikka play arrival"));
      s.waitFor("score_playing", GAME, 0.0F, 65.0F, mc -> ClientKikka.active() && KikkaSceneAudio.playing());
      s.action("remember_score", GAME, 0.0F, (mc, audit) -> {
         this.score = KikkaSceneAudio.sound();
         HageQa.result(audit, "score_on_master_bus", this.score.getSource() == CloverSceneMusic.SOURCE, "source " + this.score.getSource());
      });
      this.stage(s, "vanilla_music_off", mc -> mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0), 0.5, true);
      this.stage(s, "mod_music_off", mc -> {
         mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(1.0);
         CloverSceneMusic.option().set(0.0);
      }, 0.0, false);
      s.check("vanilla_music_unaffected", GAME, 0.0F, mc -> {
         float vanilla = mc.options.getFinalSoundSourceVolume(SoundSource.MUSIC);
         s.log("gain vanilla MUSIC final=" + vanilla + " (expect 0.5)");
         return Math.abs(vanilla - 0.5) < 1.0E-4;
      });
      this.stage(s, "mid_scene_40", mc -> CloverSceneMusic.option().set(0.4), 0.2, true);
      s.action("stop_scene", GAME, 0.0F, (mc, audit) -> mc.player.connection.sendCommand("blockclover kikka stop"));
      s.waitFor("scene_released", GAME, 0.0F, 12.0F, mc -> !ClientKikka.active() && !KikkaSceneAudio.playing());
      s.action("open_sound_options", GAME, 0.2F, (mc, audit) -> mc.gui.setScreen(new SoundOptionsScreen(null, mc.options)));
      s.check("slider_in_music_and_sounds", SoundOptionsScreen.class, 0.5F, mc -> slider(mc, 40));
      s.capture("music_and_sounds", SoundOptionsScreen.class, 0.6F);
      s.action("close_sound_options", SoundOptionsScreen.class, 0.8F, (mc, audit) -> mc.gui.screen().onClose());
      s.action("file_has_value", GAME, 0.3F, (mc, audit) -> {
         Path file = FMLPaths.CONFIGDIR.get().resolve("blockclover-client.toml");
         String line = Files.readAllLines(file).stream().filter(l -> l.trim().startsWith("modMusicVolume")).findFirst().orElse("missing");
         HageQa.result(audit, "persisted_in_config", line.replaceAll("\\s", "").equals("modMusicVolume=0.4"), file + ": " + line.trim());
      });
      s.action("reopen_sound_options", GAME, 0.2F, (mc, audit) -> mc.gui.setScreen(new SoundOptionsScreen(null, mc.options)));
      s.check("reopened_slider_reads_40", SoundOptionsScreen.class, 0.5F, mc -> slider(mc, 40));
      s.action("close_again", SoundOptionsScreen.class, 0.6F, (mc, audit) -> mc.gui.screen().onClose());
      s.action("restore", GAME, 0.2F, (mc, audit) -> {
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(this.master);
         mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(this.music);
         CloverSceneMusic.option().set(this.mod);
         CloverClientConfig.saveModMusicVolume();
      });
      s.done(GAME, 0.2F);
   }

   private void stage(ClientAudit.Script s, String name, Consumer<Minecraft> change, double expected, boolean audible) {
      s.action(name, GAME, 0.2F, (mc, audit) -> change.accept(mc));
      s.action(name + "_probe", GAME, 0.5F, (mc, audit) -> this.probe(mc));
      s.waitFor(name + "_probe_read", GAME, 0.0F, 3.0F, mc -> !Float.isNaN(this.alGain));
      s.action(
         name + "_gain",
         GAME,
         0.0F,
         (mc, audit) -> {
            float volume = this.score.getVolume();
            String detail = String.format(
               "al_gain=%.4f instance_volume=%.4f master=%.2f vanilla_music=%.2f mod_music=%.2f expected=%.4f same_instance=%s",
               this.alGain,
               volume,
               bus(mc, SoundSource.MASTER),
               bus(mc, SoundSource.MUSIC),
               CloverClientConfig.modMusicVolume(),
               expected,
               KikkaSceneAudio.sound() == this.score && KikkaSceneAudio.playing()
            );
            audit.log("gain " + name + " " + detail);
            boolean ok = Math.abs(this.alGain - expected) < 0.01
               && this.alGain > 0.0F == audible
               && KikkaSceneAudio.sound() == this.score
               && KikkaSceneAudio.playing();
            HageQa.result(audit, name, ok, detail);
         }
      );
   }

   private void probe(Minecraft mc) throws ReflectiveOperationException {
      this.alGain = Float.NaN;
      alGain(mc, this.score, gain -> this.alGain = gain);
   }

   static void alGain(Minecraft mc, SoundInstance sound, Consumer<Float> out) throws ReflectiveOperationException {
      SoundEngine engine = (SoundEngine)field(SoundManager.class, "soundEngine").get(mc.getSoundManager());
      Map<SoundInstance, ChannelHandle> channels = (Map<SoundInstance, ChannelHandle>)field(SoundEngine.class, "instanceToChannel").get(engine);
      ChannelHandle handle = sound == null ? null : channels.get(sound);
      if (handle == null) {
         out.accept(-1.0F);
      } else {
         Field source = field(Channel.class, "source");
         handle.execute(channel -> {
            try {
               out.accept(AL10.alGetSourcef(source.getInt(channel), 4106));
            } catch (IllegalAccessException var4x) {
               out.accept(-2.0F);
            }
         });
      }
   }

   private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
      Field field = owner.getDeclaredField(name);
      field.setAccessible(true);
      return field;
   }

   private static double bus(Minecraft mc, SoundSource source) {
      return (Double)mc.options.getSoundSourceOptionInstance(source).get();
   }

   private static boolean slider(Minecraft mc, int percent) {
      if (!(mc.gui.screen() instanceof SoundOptionsScreen screen)) {
         return false;
      } else {
         String var13 = Component.translatable("options.percent_value", new Object[]{Component.translatable("blockclover.options.scene_music"), percent})
            .getString();

         for (GuiEventListener child : screen.children()) {
            if (child instanceof OptionsList list) {
               for (Object entry : list.children()) {
                  if (entry instanceof ContainerEventHandler row) {
                     for (GuiEventListener widget : row.children()) {
                        if (widget instanceof AbstractWidget w && w.getMessage().getString().equals(var13)) {
                           return true;
                        }
                     }
                  }
               }
            }
         }

         return false;
      }
   }
}
