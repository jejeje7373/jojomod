package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientLuckSound;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class LuckEquipmentAudioScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final List<LuckEquipmentAudioScenario.Mark> marks = new ArrayList<>();
   private final List<LuckEquipmentAudioScenario.Channel> channels = new CopyOnWriteArrayList<>();
   private final List<SoundInstance> loops = new CopyOnWriteArrayList<>();
   private final Consumer<PlaySoundSourceEvent> opened = event -> {
      SoundInstance voice = event.getSound();
      if (voice.getIdentifier().getNamespace().equals("blockclover")) {
         this.channels
            .add(new LuckEquipmentAudioScenario.Channel(voice.getIdentifier().getPath(), System.currentTimeMillis(), voice.isLooping(), voice.getVolume()));
         if (voice.isLooping()) {
            this.loops.add(voice);
         }
      }
   };
   private long stageTick;
   private double targetHealth;

   @Override
   public String description() {
      return "Thunder God equipment ambience across wear, state refresh, contact, removal, logout and fresh equip";
   }

   static void requireWaveDevice(Minecraft mc, ClientAudit.Script audit) throws Exception {
      List<String> devices = mc.getSoundManager().getAvailableSoundDevices();
      if ("wave".equals(System.getenv("ALSOFT_DRIVERS"))
         && !devices.isEmpty()
         && devices.stream().allMatch(name -> name.toLowerCase(Locale.ROOT).contains("wave"))
         && Files.size(capture()) >= 64L) {
         audit.log("OpenAL file-only devices " + devices);
      } else {
         throw new IllegalStateException("File-only capture required before raising volume. Devices " + devices);
      }
   }

   private static Path capture() {
      return Path.of(System.getenv("CLOVER_LUCK_CAPTURE"));
   }

   @Override
   public void build(ClientAudit.Script s) {
      LuckMeleeAudioScenario arena = new LuckMeleeAudioScenario();
      arena.buildArena(s, true);
      s.action("observe_channels", GAME, 0.0F, (mc, a) -> NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.opened));
      this.dwell(s, "quiet", 0, 20);
      this.page(s, "equip_boots", "luck_thunder_god_boots");
      this.dwell(s, "boots", 1, 245);
      s.action("refresh_owned_attachment", GAME, 0.0F, (mc, a) -> {
         this.mark(mc, "refresh");
         HageQa.onServer(mc, p -> {
            p.syncData(CloverAttachments.LUCK_STATUS.get());
            return null;
         });
      });
      this.dwell(s, "boots_refreshed", 1, 45);
      s.action("add_gloves_with_full_charge_key", GAME, 0.0F, (mc, a) -> {
         this.mark(mc, "press_full_charge");
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
      });
      this.dwell(s, "both", 3, 240);
      int[] aim = new int[]{0};
      s.waitFor(
         "aim_at_opponent",
         GAME,
         0.0F,
         12.0F,
         mc -> arena.enemy(mc) != null && MagnaGrimoireScenario.aimAt(mc, arena.enemy(mc).getBoundingBox().getCenter(), aim)
      );
      s.action("click_contact", GAME, 0.0F, (mc, a) -> {
         this.mark(mc, "press_attack");
         this.targetHealth = arena.enemy(mc).getHealth();
         ClientLuckSound.clearMeleeTelemetry(mc.player.getId());
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor(
         "primary_hit_and_both_decoded_layers",
         GAME,
         0.0F,
         6.0F,
         mc -> arena.enemy(mc) != null
            && arena.enemy(mc).getHealth() < this.targetHealth
            && ClientLuckSound.meleeHitCount(mc.player.getId()) == 1
            && ClientLuckSound.meleeHitDecoded(mc.player.getId()) == 2
      );
      this.dwell(s, "both_contact_tail", 3, 42);
      this.page(s, "remove_boots", "luck_thunder_god_boots");
      this.dwell(s, "gloves", 2, 245);
      this.page(s, "remove_gloves", "luck_thunder_god_gloves");
      this.dwell(s, "both_removed", 0, 105);
      s.action("fresh_full_charge", GAME, 0.0F, (mc, a) -> {
         this.mark(mc, "press_fresh_full_charge");
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
      });
      this.dwell(s, "simultaneous_equip", 3, 55);
      s.action(
         "exit_while_charged",
         GAME,
         0.0F,
         (mc, a) -> {
            HageQa.onServer(
               mc,
               p -> {
                  p.level()
                     .getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(8.0), mob -> mob.entityTags().contains("clover_qa_luck_sfx"))
                     .forEach(Entity::discard);
                  return null;
               }
            );
            this.mark(mc, "exit");
            mc.disconnectFromWorld(Component.empty());
         }
      );
      s.waitFor("fully_logged_out", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action("menu_has_no_old_channels", ANY, 0.0F, (mc, a) -> {
         this.mark(mc, "menu");
         HageQa.result(a, "menu_cleared", this.activeLoops(mc).isEmpty(), this.activeLoops(mc).toString());
      });
      s.action(
         "rejoin_same_save",
         ANY,
         2.0F,
         (mc, a) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      s.waitFor("rejoined_world", ANY, 0.0F, 120.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.level != null && mc.player != null && mc.gui.screen() == null;
      });
      this.dwell(s, "rejoined", 0, 55);
      HageQa.allPages(s);
      HageQa.drawBook(s, "redrawn_book", "luck");
      this.page(s, "re_equip_after_login", "luck_thunder_god_gloves");
      this.dwell(s, "gloves_after_login", 2, 60);
      this.page(s, "final_removal", "luck_thunder_god_gloves");
      this.dwell(s, "final_quiet", 0, 50);
      s.action("save_equipment_recording_timeline", GAME, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.unregister(this.opened);
         Gson gson = new Gson();
         Files.writeString(a.output().resolve("equipment-marks.json"), gson.toJson(this.marks));
         Files.writeString(a.output().resolve("equipment-channels.json"), gson.toJson(this.channels));
      });
      arena.restore(s);
   }

   private void page(ClientAudit.Script s, String name, String move) {
      s.action(name, GAME, 0.0F, (mc, a) -> {
         this.mark(mc, name);
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         HageQa.castPage(mc, move);
      });
   }

   private void dwell(ClientAudit.Script s, String name, int wanted, int ticks) {
      s.waitFor(name + "_state", GAME, 0.0F, 12.0F, mc -> form(mc) == wanted);
      s.action(name + "_start", GAME, 0.0F, (mc, a) -> {
         this.mark(mc, name + "_start");
         this.stageTick = mc.level.getGameTime();
      });
      s.waitFor(name + "_dwell", GAME, 0.0F, ticks / 20 + 15, mc -> mc.level.getGameTime() - this.stageTick >= ticks);
      s.action(name + "_end", GAME, 0.0F, (mc, a) -> {
         this.mark(mc, name + "_end");
         HageQa.result(a, name + "_equipment", form(mc) == wanted, "form=" + form(mc) + " loops=" + this.activeLoops(mc));
         if (wanted == 0) {
            HageQa.result(a, name + "_silent", this.activeLoops(mc).isEmpty(), this.activeLoops(mc).toString());
         }
      });
   }

   private static int form(Minecraft mc) {
      if (mc.player == null) {
         return 0;
      } else {
         CloverLuckStatus st = CloverLuckStatus.of(mc.player);
         return (st.boots() ? 1 : 0) | (st.gloves() ? 2 : 0);
      }
   }

   private List<String> activeLoops(Minecraft mc) {
      return this.loops.stream().filter(mc.getSoundManager()::isActive).map(v -> v.getIdentifier().getPath()).toList();
   }

   private void mark(Minecraft mc, String name) throws Exception {
      this.marks
         .add(
            new LuckEquipmentAudioScenario.Mark(
               name, System.currentTimeMillis(), Files.size(capture()), mc.level == null ? -1L : mc.level.getGameTime(), form(mc), this.activeLoops(mc)
            )
         );
   }

   private record Channel(String sound, long millis, boolean loop, float gain) {
   }

   private record Mark(String stage, long millis, long waveBytes, long tick, int form, List<String> activeLoops) {
   }
}
