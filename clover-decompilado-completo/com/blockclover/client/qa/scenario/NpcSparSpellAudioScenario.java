package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.NpcSpellContacts;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.npc.CloverFighter;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class NpcSparSpellAudioScenario implements ClientQaScenario {
   private final List<NpcSparSpellAudioScenario.Voice> voices = new CopyOnWriteArrayList<>();
   private final List<NpcSparSpellAudioScenario.Hit> hits = new ArrayList<>();
   private final Map<SoundSource, Double> sliders = new EnumMap<>(SoundSource.class);
   private volatile long start = -1L;
   private NpcSparSpellAudioScenario.Case test;
   private Vec3 site;
   private ServerLevel home;
   private Vec3 homeAt;
   private GameType oldMode;
   private PlayerStats oldStats;
   private QuestSave oldQuest;
   private ItemStack oldHand;
   private float oldHealth;
   private int oldFood;
   private Mob actor;
   private Mob foe;
   private LivingEntity target;
   private boolean escaped;
   private boolean cancelled;
   private long grounded;
   private int drawAttempts;
   private Vec3 landedAt;
   private final Consumer<PlaySoundSourceEvent> channel = event -> {
      SoundInstance s = event.getSound();
      Minecraft mc = Minecraft.getInstance();
      Identifier id = s.getIdentifier();
      if (this.start >= 0L && mc.level != null && id.getNamespace().equals("blockclover")) {
         this.voices
            .add(
               new NpcSparSpellAudioScenario.Voice(
                  id.getPath(), mc.level.getGameTime() - this.start, s.getX(), s.getY(), s.getZ(), s.getSource().name(), s.isRelative()
               )
            );
      }
   };
   private final Consumer<Post> damage = e -> {
      if (this.start >= 0L && e.getEntity() == this.target && e.getSource().getEntity() == this.actor && !(e.getHealthDamage() <= 0.0F)) {
         Vec3 at = this.target.getBoundingBox().getCenter();
         this.hits.add(new NpcSparSpellAudioScenario.Hit(this.target.level().getGameTime() - this.start, e.getHealthDamage(), at.x, at.y, at.z));
      }
   };
   private final Consumer<Pre> control = e -> {
      if (this.start >= 0L && this.actor != null) {
         long age = this.actor.level().getGameTime() - this.start;
         int dodge = this.test.move().equals("asta_demon_slayer_leap_slam") ? 13 : CloverGrimoires.move(this.test.move()).launchTick() + 1;
         if (this.test.outcome().equals("miss") && age == dodge) {
            this.target.teleportTo(this.site.x + 11.0, this.site.y, this.site.z + 4.0);
            this.escaped = true;
         }

         int interrupt = this.test.move().equals("asta_demon_slayer_leap_slam") ? 2 : 8;
         if (this.test.outcome().equals("interrupt") && age == interrupt) {
            this.cancelled = CloverCastService.cancel(this.actor);
         }

         if (this.test.move().equals("yuno_towering_tornado") && !this.hits.isEmpty() && age > 51L && this.target.onGround() && this.grounded < 0L) {
            this.grounded = age;
            this.landedAt = this.target.position();
         }
      }
   };

   @Override
   public String description() {
      return "Sparring NPC spell damage, physical landing and decoded positional audio";
   }

   @Override
   public long timeoutSeconds() {
      return 305L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      HageQa.allPages(s);
      s.waitFor("world_ready", any, 0.0F, 60.0F, mc -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.level != null && mc.player != null && mc.gui.screen() == null;
         }
      });
      s.action("open_sound_observers", any, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.addListener(PlaySoundSourceEvent.class, this.channel);
         NeoForge.EVENT_BUS.addListener(Post.class, this.damage);
         NeoForge.EVENT_BUS.addListener(Pre.class, this.control);

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.NEUTRAL, SoundSource.PLAYERS)) {
            OptionInstance<Double> slider = mc.options.getSoundSourceOptionInstance(bus);
            this.sliders.put(bus, (Double)slider.get());
            slider.set(1.0);
         }

         HageQa.onServer(mc, p -> {
            ServerLevel world = p.level().getServer().overworld();
            this.home = p.level();
            this.homeAt = p.position();
            this.oldMode = p.gameMode();
            this.oldStats = CloverStats.stats(p);
            this.oldQuest = (QuestSave)p.getData(CloverQuests.QUEST_SAVE);
            this.oldHealth = p.getHealth();
            this.oldFood = p.getFoodData().getFoodLevel();
            this.oldHand = p.getMainHandItem().copy();
            p.setData(CloverQuests.QUEST_SAVE, QuestSave.EMPTY);
            QuestQa.load(p, null);
            int x = 1372;
            int z = 1358;
            world.getChunk(x >> 4, z >> 4);
            int floor = world.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            this.site = new Vec3(x + 0.5, floor, z + 0.5);

            for (int dx = -2; dx <= 12; dx++) {
               for (int dz = 0; dz <= 8; dz++) {
                  BlockPos support = new BlockPos(x + dx, floor - 1, z + dz);
                  if (!world.getBlockState(support).isFaceSturdy(world, support, Direction.UP)) {
                     throw new IllegalStateException("Missing stage floor at " + support);
                  }
               }
            }

            a.log("QA field and dodge lane have solid support at y=" + (floor - 1));
            p.teleportTo(world, this.site.x, this.site.y, this.site.z, Set.of(), 0.0F, 0.0F, true);
            return null;
         });
      });
      s.waitFor(
         "participant_and_field_loaded",
         any,
         0.5F,
         25.0F,
         mc -> mc.player != null
            && mc.player.isAlive()
            && mc.player.position().distanceTo(this.site) < 4.0
            && mc.level.hasChunkAt(BlockPos.containing(this.site))
      );
      ArrayList<NpcSparSpellAudioScenario.Case> cases = new ArrayList<>();

      for (String move : List.of("asta_demon_slayer_leap_slam", "yuno_swift_white_hawk", "yuno_towering_tornado")) {
         String kit = move.equals("asta_demon_slayer_leap_slam") ? "asta" : "yuno";

         for (String outcome : List.of("hit", "miss", "interrupt")) {
            cases.add(new NpcSparSpellAudioScenario.Case(kit, move, outcome));
         }

         if (kit.equals("yuno")) {
            cases.add(new NpcSparSpellAudioScenario.Case("yuno_ally", move, "hit"));
         }
      }

      cases.add(new NpcSparSpellAudioScenario.Case("player", "yuno_swift_white_hawk", "empty"));
      cases.add(new NpcSparSpellAudioScenario.Case("player", "yuno_towering_tornado", "empty"));

      for (NpcSparSpellAudioScenario.Case c : cases) {
         s.action(c.name() + "_set", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            this.setup(p, c);
            return null;
         }));
         s.waitFor(c.name() + "_tracking", any, 1.65F, 16.0F, mc -> {
            if (c.player()) {
               return true;
            } else if (mc.level.getEntity(this.actor.getId()) == null) {
               return false;
            } else if (!c.move().equals("asta_demon_slayer_leap_slam")) {
               return true;
            } else {
               try {
                  return HageQa.onServer(mc, p -> {
                     String sword = CloverSwordAbility.of(c.move()).requiresMode();
                     if (!CloverModeService.in(this.actor, sword) && CloverModeService.setNpcMode(this.actor, sword, true)) {
                        this.drawAttempts++;
                     }

                     return CloverModeService.held(this.actor, sword);
                  });
               } catch (Exception var4) {
                  throw new IllegalStateException(var4);
               }
            }
         });
         s.action(
            c.name() + "_cast",
            any,
            0.0F,
            (mc, a) -> HageQa.onServer(
               mc,
               p -> {
                  this.voices.clear();
                  this.hits.clear();
                  this.start = p.level().getGameTime();
                  if (c.player()) {
                     CloverGrimoires.Book book = CloverGrimoires.book("yuno");
                     if (!CloverPages.cast(p, book.moves().indexOf(book.page(c.move())))) {
                        throw new IllegalStateException("Page refused " + c);
                     }
                  } else if (!CloverCastService.tryCastNpc(this.actor, c.move(), () -> this.target.position().add(0.0, 0.85, 0.0))) {
                     a.fail(
                        "NPC cast refused "
                           + c
                           + " position="
                           + this.actor.position()
                           + " hp="
                           + this.actor.getHealth()
                           + " removed="
                           + this.actor.isRemoved()
                           + " target="
                           + this.target.position()
                           + " targetHP="
                           + this.target.getHealth()
                           + " mode="
                           + CloverModeService.in(this.actor, "asta_demon_slayer_sword")
                           + " held="
                           + CloverModeService.held(this.actor, "asta_demon_slayer_sword")
                           + " tick="
                           + p.level().getGameTime()
                     );
                  }

                  return null;
               }
            )
         );
         s.waitFor(c.name() + "_complete", any, 0.0F, 20.0F, mc -> mc.level.getGameTime() - this.start >= (c.move().equals("yuno_towering_tornado") ? 125 : 88));
         s.action(c.name() + "_read", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            this.verify(a);
            return null;
         }));
      }

      s.action("release_observers", any, 0.0F, (mc, a) -> {
         NeoForge.EVENT_BUS.unregister(this.channel);
         NeoForge.EVENT_BUS.unregister(this.damage);
         NeoForge.EVENT_BUS.unregister(this.control);
         this.sliders.forEach((k, v) -> mc.options.getSoundSourceOptionInstance(k).set(v));
         HageQa.onServer(mc, p -> {
            p.setData(CloverQuests.QUEST_SAVE, this.oldQuest);
            QuestQa.load(p, null);
            CloverStats.set(p, this.oldStats);
            p.setGameMode(this.oldMode);
            p.setHealth(this.oldHealth);
            p.getFoodData().setFoodLevel(this.oldFood);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.oldHand);
            if (this.homeAt.y >= this.home.getMinY()) {
               p.teleportTo(this.home, this.homeAt.x, this.homeAt.y, this.homeAt.z, Set.of(), 0.0F, 0.0F, true);
            }

            return null;
         });
      });
      s.done(any, 0.0F);
   }

   private void setup(ServerPlayer p, NpcSparSpellAudioScenario.Case next) {
      this.start = -1L;
      this.test = next;
      this.escaped = this.cancelled = false;
      this.grounded = -1L;
      this.landedAt = null;
      this.drawAttempts = 0;
      Vec3 spot = this.site.add(0.0, 0.0, 6.0);
      if (next.move().equals("asta_demon_slayer_leap_slam")) {
         CloverSwordAbility page = CloverSwordAbility.of(next.move());
         spot = page.impactPoint(this.site.add(0.0, 0.0, page.distance()), 0.0F);
      }

      p.setGameMode(next.kit().equals("yuno_ally") ? GameType.CREATIVE : GameType.SURVIVAL);
      Vec3 pos = next.player() ? this.site : (next.kit().equals("yuno_ally") ? this.site.add(2.0, 0.0, 3.0) : spot);
      p.teleportTo(p.level(), pos.x, pos.y, pos.z, Set.of(), 0.0F, 0.0F, true);
      CloverStats.setLevel(p, 8);
      p.setHealth(p.getMaxHealth());
      p.getFoodData().setFoodLevel(14);
      if (next.player()) {
         CloverGrimoires.Book book = CloverGrimoires.book("yuno");
         CloverPlayerGrimoire.bind(p, book);
         p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(book));
         CloverPages.qaOpenAll(p);
         CloverMana.fill(p);
         this.target = null;
      } else {
         this.actor = body(p, next.kit(), this.site);
         ((CloverFighter)this.actor).setBrain(null);
         this.foe = next.kit().equals("yuno_ally") ? body(p, "bandit", spot) : null;
         if (this.foe != null) {
            McBrain brain = (McBrain)((CloverFighter)this.foe).brain();
            brain.kit().reload(NpcAudioTrials.only(new NpcAudioTrials.Trial("bandit", "jab", "cue", 6.0, 125, "", ""), true));
            this.foe.setNoAi(false);
         }

         this.target = (LivingEntity)(this.foe == null ? p : this.foe);
         this.actor.setTarget(this.target);
         if (!Combat.canHarm(this.actor, this.target)) {
            throw new IllegalStateException("Actor cannot fight owner/foe " + next);
         }
      }
   }

   private static Mob body(ServerPlayer owner, String kit, Vec3 at) {
      Mob body = FighterKits.spawn(owner.level(), kit, at, 0.0F);
      if (body != null && FighterKits.attach(body, kit, 8, owner.getUUID(), "", null, false)) {
         body.setNoAi(true);
         body.setYRot(0.0F);
         body.setYHeadRot(0.0F);
         return body;
      } else {
         throw new IllegalStateException(kit);
      }
   }

   private void verify(ClientAudit.Script audit) {
      String move = this.test.move();
      List<NpcSparSpellAudioScenario.Voice> heard = this.voices
         .stream()
         .filter(
            v -> v.sound.startsWith("yuno/")
               || v.sound.startsWith("moves/asta_slam")
               || v.sound.startsWith("greatsword/")
               || v.sound.equals("road/mage_gust_push_shove")
         )
         .toList();
      NpcSpellContacts.Cue contact = NpcSpellContacts.forCast(move.equals("asta_demon_slayer_leap_slam") ? "asta" : "yuno", move);
      List<NpcSparSpellAudioScenario.Voice> body = heard.stream().filter(v -> v.sound.equals(contact.sound())).toList();
      boolean tornado = move.equals("yuno_towering_tornado");
      boolean slam = move.equals("asta_demon_slayer_leap_slam");
      boolean hit = this.test.outcome().equals("hit");
      boolean cut = this.test.outcome().equals("interrupt");
      boolean ok;
      if (this.test.player()) {
         String original = tornado ? "yuno/tornado_land" : "yuno/hawk_talon";
         ok = heard.stream().filter(v -> v.sound.equals(original) && v.bus.equals("PLAYERS")).count() == 1L
            && heard.stream().noneMatch(v -> v.sound.contains("_npc_"));
      } else {
         ok = hit == !this.hits.isEmpty()
            && body.size() == (hit ? 1 : 0)
            && (cut || !heard.isEmpty())
            && (!cut || this.cancelled)
            && (!this.test.outcome().equals("miss") || this.escaped);
         if (hit && !body.isEmpty()) {
            NpcSparSpellAudioScenario.Voice v = body.getFirst();
            NpcSparSpellAudioScenario.Hit h = this.hits.getFirst();
            ok &= Math.abs(v.age - h.age) <= 4L && !v.relative && v.bus.equals("NEUTRAL") && new Vec3(v.x, v.y, v.z).distanceTo(new Vec3(h.x, h.y, h.z)) < 1.6;
         }

         if (tornado) {
            long land = heard.stream().filter(v -> v.sound.equals("yuno/tornado_npc_body_land")).count();
            boolean physicallyLanded = this.landedAt != null;
            ok &= heard.stream().noneMatch(v -> v.sound.equals("yuno/tornado_land"))
               && heard.stream().filter(v -> v.sound.equals("yuno/tornado_npc_clods")).count() == (cut ? 0 : 1)
               && land == (physicallyLanded ? 1 : 0)
               && (!hit || physicallyLanded);
            if (physicallyLanded) {
               ok &= heard.stream()
                  .filter(v -> v.sound.equals("yuno/tornado_npc_body_land"))
                  .allMatch(v -> Math.abs(v.age - this.grounded) <= 4L && new Vec3(v.x, v.y, v.z).distanceTo(this.landedAt.add(0.0, 0.9, 0.0)) < 1.6);
            }
         }

         if (slam) {
            ok &= heard.stream().filter(v -> v.sound.equals("moves/asta_slam_impact")).count() == (cut ? 0 : 1);
         }
      }

      audit.log(
         "SPAR_SPELL "
            + new Gson()
               .toJson(
                  Map.of(
                     "case",
                     this.test,
                     "voices",
                     heard,
                     "damage",
                     List.<NpcSparSpellAudioScenario.Hit>copyOf(this.hits),
                     "escaped",
                     this.escaped,
                     "cancelled",
                     this.cancelled,
                     "groundedAfterThrow",
                     this.grounded,
                     "landingFeet",
                     this.landedAt == null ? List.of() : List.<Double>of(this.landedAt.x, this.landedAt.y, this.landedAt.z),
                     "finalTarget",
                     this.target == null ? List.of() : List.<Double>of(this.target.getX(), this.target.getY(), this.target.getZ()),
                     "finalOnGround",
                     this.target != null && this.target.onGround(),
                     "draws",
                     this.drawAttempts
                  )
               )
      );
      HageQa.result(audit, this.test.name(), ok, "damage=" + this.hits + " voices=" + heard.stream().map(NpcSparSpellAudioScenario.Voice::sound).toList());
      this.start = -1L;
      if (this.actor != null) {
         this.actor.discard();
      }

      if (this.foe != null) {
         this.foe.discard();
      }

      this.actor = null;
      this.foe = null;
      this.target = null;
   }

   private record Case(String kit, String move, String outcome) {
      boolean player() {
         return this.kit.equals("player");
      }

      String name() {
         return this.kit + "_" + this.move + "_" + this.outcome;
      }
   }

   private record Hit(long age, float hp, double x, double y, double z) {
   }

   private record Voice(String sound, long age, double x, double y, double z, String bus, boolean relative) {
   }
}
