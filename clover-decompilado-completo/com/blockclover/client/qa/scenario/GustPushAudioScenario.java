package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.FighterKits;
import com.blockclover.magic.CloverCastService;
import com.blockclover.npc.CloverFighter;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.google.gson.Gson;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class GustPushAudioScenario implements ClientQaScenario {
   private static final String MOVE = "mage_gust_push";
   private static final String SHOVE = "road/mage_gust_push_shove";
   private static final String LAND = "road/mage_gust_push_land";
   private final List<GustPushAudioScenario.Frame> frames = new ArrayList<>();
   private final List<GustPushAudioScenario.Blow> hits = new ArrayList<>();
   private final List<GustPushAudioScenario.Voice> dispatches = new ArrayList<>();
   private final List<GustPushAudioScenario.Voice> channels = new CopyOnWriteArrayList<>();
   private final Map<String, Object> result = new LinkedHashMap<>();
   private volatile long start = -1L;
   private ServerPlayer player;
   private Mob mage;
   private Vec3 site;
   private GustPushAudioScenario.Saved saved;
   private double master;
   private double neutral;
   private final Consumer<Post> observe = event -> {
      if (this.start >= 0L) {
         this.frames.add(new GustPushAudioScenario.Frame(this.player.level().getGameTime() - this.start, this.player.onGround(), this.player.position()));
      }
   };
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> hurt = event -> {
      if (this.start >= 0L && event.getEntity() == this.player && event.getSource().getEntity() == this.mage && event.getHealthDamage() > 0.0F) {
         this.hits.add(new GustPushAudioScenario.Blow(this.player.level().getGameTime() - this.start, event.getHealthDamage()));
      }
   };
   private final Consumer<AtPosition> sound = event -> {
      if (this.start >= 0L && event.getLevel() == this.player.level() && event.getSound() != null) {
         String id = BuiltInRegistries.SOUND_EVENT.getKey((SoundEvent)event.getSound().value()).getPath();
         if (id.equals("road/mage_gust_push_shove") || id.equals("road/mage_gust_push_land")) {
            this.dispatches
               .add(new GustPushAudioScenario.Voice(this.player.level().getGameTime() - this.start, id, event.getPosition(), event.getSource().name()));
         }
      }
   };
   private final Consumer<PlaySoundSourceEvent> heard = event -> {
      SoundInstance voice = event.getSound();
      ClientLevel level = Minecraft.getInstance().level;
      String id = voice.getIdentifier().getPath();
      if (this.start >= 0L && level != null && id.startsWith("road/mage_gust_push_") && !voice.isRelative() && !(voice.getVolume() <= 0.0F)) {
         this.channels
            .add(
               new GustPushAudioScenario.Voice(
                  level.getGameTime() - this.start, id, new Vec3(voice.getX(), voice.getY(), voice.getZ()), voice.getSource().name()
               )
            );
      }
   };

   @Override
   public String description() {
      return "Gale Mage Gust Push contact, airborne landing, grounded hit and miss";
   }

   @Override
   public void build(ClientAudit.Script s) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      s.waitFor("survival_world", any, 0.0F, 60.0F, mc -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.player != null && mc.gui.screen() == null && mc.getSingleplayerServer() != null;
         }
      });
      s.action(
         "field",
         any,
         0.0F,
         (mc, a) -> {
            OptionInstance<Double> m = mc.options.getSoundSourceOptionInstance(SoundSource.MASTER);
            OptionInstance<Double> n = mc.options.getSoundSourceOptionInstance(SoundSource.NEUTRAL);
            this.master = (Double)m.get();
            this.neutral = (Double)n.get();
            m.set(1.0);
            n.set(1.0);
            HageQa.onServer(
               mc,
               p -> {
                  this.player = p;
                  this.saved = new GustPushAudioScenario.Saved(
                     p.level(),
                     p.position(),
                     p.getYRot(),
                     p.getXRot(),
                     p.gameMode(),
                     p.getHealth(),
                     p.getFoodData().getFoodLevel(),
                     p.getAttribute(Attributes.KNOCKBACK_RESISTANCE).getBaseValue(),
                     (QuestSave)p.getData(CloverQuests.QUEST_SAVE)
                  );
                  p.setData(CloverQuests.QUEST_SAVE, QuestSave.EMPTY);
                  QuestQa.load(p, null);
                  p.setGameMode(GameType.SURVIVAL);
                  ServerLevel world = p.level().getServer().overworld();
                  int x = 1372;
                  int z = 1358;
                  world.getChunk(x >> 4, z >> 4);
                  this.site = new Vec3(x + 0.5, world.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5);
                  p.teleportTo(world, this.site.x, this.site.y, this.site.z + 2.0, Set.of(), 180.0F, 0.0F, true);
                  return null;
               }
            );
            NeoForge.EVENT_BUS.addListener(Post.class, this.observe);
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.hurt);
            NeoForge.EVENT_BUS.addListener(AtPosition.class, this.sound);
            NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.heard);
         }
      );
      s.waitFor(
         "field_client_tracking",
         any,
         0.7F,
         30.0F,
         mc -> mc.player.position().distanceTo(this.site) < 5.0 && mc.level.hasChunkAt(BlockPos.containing(this.site))
      );

      for (String kind : List.of("airborne", "standing", "whiff")) {
         s.action(kind + "_mage", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            p.teleportTo(this.site.x, this.site.y, this.site.z + (kind.equals("whiff") ? 6 : 2));
            p.setDeltaMovement(Vec3.ZERO);
            p.setHealth(p.getMaxHealth());
            p.invulnerableTime = 0;
            p.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(kind.equals("standing") ? 1.0 : 0.0);
            this.mage = FighterKits.spawn(p.level(), "road_mage_gale", this.site, 0.0F);
            if (this.mage != null && FighterKits.attach(this.mage, "road_mage_gale", 9, p.getUUID(), "", null, false)) {
               ((CloverFighter)this.mage).setBrain(null);
               this.mage.setNoAi(true);
               this.mage.setTarget(p);
               return null;
            } else {
               throw new IllegalStateException("Unable to attach Gale Mage");
            }
         }));
         s.waitFor(kind + "_tracking", any, 0.6F, 12.0F, mc -> mc.level.getEntity(this.mage.getId()) != null && mc.player.onGround());
         s.action(kind + "_cast", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            this.frames.clear();
            this.hits.clear();
            this.channels.clear();
            this.dispatches.clear();
            this.start = p.level().getGameTime();
            if (!CloverCastService.tryCastNpc(this.mage, "mage_gust_push", () -> p.position().add(0.0, 0.8, 0.0))) {
               throw new IllegalStateException("Gust Push refused");
            } else {
               return null;
            }
         }));
         s.waitFor(kind + "_physics", any, 0.0F, 12.0F, mc -> mc.level != null && mc.level.getGameTime() - this.start >= 60L);
         s.action(
            kind + "_results",
            any,
            0.0F,
            (mc, a) -> HageQa.onServer(
               mc,
               p -> {
                  List<GustPushAudioScenario.Voice> shoves = this.dispatches.stream().filter(v -> v.sound.equals("road/mage_gust_push_shove")).toList();
                  List<GustPushAudioScenario.Voice> lands = this.dispatches.stream().filter(v -> v.sound.equals("road/mage_gust_push_land")).toList();
                  long impact = this.hits.isEmpty() ? -1L : this.hits.getFirst().age;
                  Optional<GustPushAudioScenario.Frame> air = this.frames.stream().filter(f -> f.age >= impact && !f.ground).findFirst();
                  Optional<GustPushAudioScenario.Frame> touchdown = air.flatMap(
                     f -> this.frames.stream().filter(g -> g.age > f.age && g.ground && Math.abs(g.feet.y - this.site.y) < 0.03).findFirst()
                  );
                  boolean ok = kind.equals("whiff")
                     ? this.hits.isEmpty() && shoves.isEmpty() && lands.isEmpty()
                     : this.hits.size() == 1 && shoves.size() == 1 && shoves.getFirst().age == impact;
                  if (kind.equals("standing")) {
                     ok &= air.isEmpty() && lands.isEmpty();
                  }

                  if (kind.equals("airborne")) {
                     ok &= touchdown.isPresent()
                        && lands.size() == 1
                        && Math.abs(lands.getFirst().age - touchdown.get().age) <= 1L
                        && lands.getFirst().age > impact
                        && Math.abs(lands.getFirst().at.y - this.site.y) < 0.04
                        && lands.getFirst().at.distanceTo(touchdown.get().feet) < 0.35;
                  }

                  List<GustPushAudioScenario.Voice> heardContacts = this.channels
                     .stream()
                     .filter(c -> c.sound.equals("road/mage_gust_push_shove") || c.sound.equals("road/mage_gust_push_land"))
                     .toList();
                  ok &= this.dispatches.size() == heardContacts.size()
                     && this.dispatches
                        .stream()
                        .allMatch(
                           v -> heardContacts.stream()
                              .anyMatch(c -> c.sound.equals(v.sound) && c.bus.equals("NEUTRAL") && Math.abs(c.age - v.age) <= 6L && c.at.distanceTo(v.at) < 0.3)
                        );
                  ok &= this.channels.stream().anyMatch(c -> !c.sound.equals("road/mage_gust_push_land") && !c.sound.equals("road/mage_gust_push_shove"));
                  HageQa.result(
                     a,
                     kind,
                     ok,
                     "damage=" + this.hits + " airborne=" + air + " touchdown=" + touchdown + " dispatch=" + this.dispatches + " client=" + heardContacts
                  );
                  this.result
                     .put(
                        kind,
                        Map.of(
                           "passed",
                           ok,
                           "frames",
                           List.<GustPushAudioScenario.Frame>copyOf(this.frames),
                           "hits",
                           List.<GustPushAudioScenario.Blow>copyOf(this.hits),
                           "dispatches",
                           List.<GustPushAudioScenario.Voice>copyOf(this.dispatches),
                           "voices",
                           List.<GustPushAudioScenario.Voice>copyOf(this.channels)
                        )
                     );
                  this.start = -1L;
                  this.mage.discard();
                  this.mage = null;
                  return null;
               }
            )
         );
      }

      s.action("restore", any, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.unregister(this.observe);
         NeoForge.EVENT_BUS.unregister(this.hurt);
         NeoForge.EVENT_BUS.unregister(this.sound);
         NeoForge.EVENT_BUS.unregister(this.heard);
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(this.master);
         mc.options.getSoundSourceOptionInstance(SoundSource.NEUTRAL).set(this.neutral);
         HageQa.onServer(mc, p -> {
            p.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(this.saved.resistance);
            p.setData(CloverQuests.QUEST_SAVE, this.saved.quests);
            QuestQa.load(p, null);
            p.teleportTo(this.saved.level, this.saved.at.x, this.saved.at.y, this.saved.at.z, Set.of(), this.saved.yaw, this.saved.pitch, true);
            p.setGameMode(this.saved.mode);
            p.setHealth(this.saved.hp);
            p.getFoodData().setFoodLevel(this.saved.food);
            return null;
         });
         Files.writeString(a.output().resolve("gust-push-contacts.json"), new Gson().toJson(this.result));
      });
      s.done(any, 0.0F);
   }

   private record Blow(long age, float hp) {
   }

   private record Frame(long age, boolean ground, Vec3 feet) {
   }

   private record Saved(ServerLevel level, Vec3 at, float yaw, float pitch, GameType mode, float hp, int food, double resistance, QuestSave quests) {
   }

   private record Voice(long age, String sound, Vec3 at, String bus) {
   }
}
