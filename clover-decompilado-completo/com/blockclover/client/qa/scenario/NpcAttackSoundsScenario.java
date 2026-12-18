package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.NpcAttackSounds;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class NpcAttackSoundsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 AT = new Vec3(760.5, -60.0, 760.5);
   private static final float GAP = 1.6F;
   private static final Gson JSON = new Gson();
   private final List<NpcAttackSoundsScenario.Call> calls = new CopyOnWriteArrayList<>();
   private final List<NpcAttackSoundsScenario.Heard> heard = new CopyOnWriteArrayList<>();
   private final Map<SoundSource, Double> buses = new EnumMap<>(SoundSource.class);
   private final Consumer<PlaySoundSourceEvent> listener = e -> {
      String id = e.getSound().getIdentifier().toString();
      if (id.startsWith("blockclover:")) {
         SoundInstance s = e.getSound();
         this.heard
            .add(
               new NpcAttackSoundsScenario.Heard(
                  System.currentTimeMillis(),
                  id.substring("blockclover:".length()),
                  s.getSource().name(),
                  s.getX(),
                  s.getY(),
                  s.getZ(),
                  s.getVolume(),
                  s.getPitch()
               )
            );
      }
   };
   private Mob npc;
   private float t;

   @Override
   public String description() {
      return "NPC attack sounds: every mapped npc / attack / phase heard at the npc on its bus";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 1.0F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 1.0F, (mc, a) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });

      for (String command : List.of(
         "gamerule spawn_mobs false",
         "weather clear",
         "time set noon",
         "difficulty normal",
         "execute in minecraft:overworld run fill 750 -60 750 770 -55 772 air",
         "execute in minecraft:overworld run fill 750 -61 750 770 -61 772 grass_block"
      )) {
         s.command(command, GAME, 1.0F, command);
      }

      s.action("setup", GAME, 1.5F, (mc, a) -> {
         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.HOSTILE, SoundSource.NEUTRAL)) {
            this.buses.put(bus, (Double)mc.options.getSoundSourceOptionInstance(bus).get());
            mc.options.getSoundSourceOptionInstance(bus).set(1.0);
         }

         NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.listener);
         server(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            p.teleportTo(p.level().getServer().overworld(), AT.x, AT.y, AT.z, Set.of(), 0.0F, 0.0F, true);
         });
      });
      this.t = 2.5F;

      for (Entry<String, NpcAttackSounds.Npc> npcEntry : NpcAttackSounds.NPCS.entrySet()) {
         String kit = npcEntry.getKey();
         s.action(kit + "_spawn", GAME, this.t, (mc, a) -> server(mc, p -> {
            this.npc = FighterKits.spawn(p.level().getServer().overworld(), kit, AT.add(0.0, 0.0, 5.0), 180.0F);
            if (this.npc != null) {
               FighterKits.attach(this.npc, kit, 3, p.getUUID());
               this.npc.setNoAi(true);
            }
         }));
         this.t++;

         for (Entry<String, Map<NpcAttackSounds.Phase, NpcAttackSounds.Row>> attack : npcEntry.getValue().attacks().entrySet()) {
            for (NpcAttackSounds.Phase phase : NpcAttackSounds.Phase.values()) {
               if (attack.getValue().containsKey(phase)) {
                  String step = kit + "_" + attack.getKey() + "_" + phase.name().toLowerCase(Locale.ROOT);
                  s.action(
                     step,
                     GAME,
                     this.t,
                     (mc, a) -> server(
                        mc,
                        p -> {
                           boolean played = this.npc != null && NpcAttackSounds.play(this.npc, attack.getKey(), phase);
                           this.calls
                              .add(
                                 new NpcAttackSoundsScenario.Call(
                                    System.currentTimeMillis(),
                                    kit,
                                    attack.getKey(),
                                    phase.name(),
                                    played,
                                    this.npc == null ? Vec3.ZERO : this.npc.getBoundingBox().getCenter()
                                 )
                              );
                        }
                     )
                  );
                  this.t++;
               }
            }
         }

         s.action(kit + "_remove", GAME, this.t, (mc, a) -> server(mc, p -> {
            if (this.npc != null) {
               this.npc.discard();
            }

            this.npc = null;
         }));
         this.t += 0.5F;
      }

      s.action(
         "verify",
         GAME,
         this.t + 1.0F,
         (mc, a) -> {
            NeoForge.EVENT_BUS.unregister(this.listener);
            int expected = 0;
            ArrayList<String> bad = new ArrayList<>();

            for (NpcAttackSoundsScenario.Call call : this.calls) {
               NpcAttackSounds.Row row = NpcAttackSounds.NPCS.get(call.npc()).attacks().get(call.attack()).get(NpcAttackSounds.Phase.valueOf(call.phase()));
               String bus = NpcAttackSounds.NPCS.get(call.npc()).bus().name();
               NpcAttackSoundsScenario.Heard match = this.heard
                  .stream()
                  .filter(h -> row.sounds().contains(h.sound()) && h.millis() >= call.millis() && (float)(h.millis() - call.millis()) < 1600.0F)
                  .findFirst()
                  .orElse(null);
               LinkedHashMap<String, Object> log = new LinkedHashMap<>();
               log.put("npc", call.npc());
               log.put("attack", call.attack());
               log.put("phase", call.phase());
               log.put("played", call.played());
               log.put("millis", call.millis());
               log.put("npcAt", List.of(call.at().x, call.at().y, call.at().z));
               log.put("heard", match);
               a.log("NPC_ATTACK_SOUND " + JSON.toJson(log));
               BlockClover.LOGGER.info("NPC_ATTACK_SOUND {}", JSON.toJson(log));
               expected++;
               if (!call.played() || match == null || !match.bus().equals(bus) || new Vec3(match.x(), match.y(), match.z()).distanceTo(call.at()) > 0.5) {
                  bad.add(call.npc() + "/" + call.attack() + "/" + call.phase());
               }
            }

            int mapped = NpcAttackSounds.NPCS.values().stream().mapToInt(n -> n.attacks().values().stream().mapToInt(Map::size).sum()).sum();
            HageQa.result(
               a,
               "every_phase_heard",
               bad.isEmpty() && expected == mapped,
               "calls=" + expected + " mapped=" + mapped + " heard=" + this.heard.size() + " bad=" + bad
            );
         }
      );
      s.action("restore", GAME, 0.5F, (mc, a) -> {
         this.buses.forEach((bus, v) -> mc.options.getSoundSourceOptionInstance(bus).set(v));
         server(mc, p -> p.setGameMode(GameType.SURVIVAL));
      });
      s.done(GAME, 1.0F);
   }

   private static void server(Minecraft mc, Consumer<ServerPlayer> work) {
      mc.getSingleplayerServer().execute(() -> work.accept((ServerPlayer)mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst()));
   }

   private record Call(long millis, String npc, String attack, String phase, boolean played, Vec3 at) {
   }

   private record Heard(long millis, String sound, String bus, double x, double y, double z, float volume, float pitch) {
   }
}
