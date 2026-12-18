package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.magic.vfx.CloverClashEffects;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.Combat;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.combat.clash.ClashRules;
import com.blockclover.combat.clash.ClashTraits;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.SpellContactPayload;
import com.blockclover.network.TestSwordSwingPayload;
import com.blockclover.registry.CloverItems;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class GrimoireClashScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 2600;
   private static final String TAG = "clover_qa_clash";
   private static final String WATER = "noelle_sea_dragons_waterball";
   private static final String NEST = "noelle_sea_dragons_nest";
   private static final String FIRE = "magna_exploding_fireball";
   private static final String SLAM = "magna_grand_slam";
   private static final String ORB = "luck_thunderclap_crumbling_orb";
   private static final String FREEZE = "heath_ground_freeze";
   private static final String MAGES = "road_mage_fire";
   private static final String GUARDS = "portal_warden";
   private static final String ALLY = "asta_ally";
   private final Set<SpellContactPayload> sent = ConcurrentHashMap.newKeySet();
   private final Set<SpellContactPayload> drawn = ConcurrentHashMap.newKeySet();
   private final List<GrimoireClashScenario.Hit> hits = new CopyOnWriteArrayList<>();
   private final List<GrimoireClashScenario.Task> tasks = new CopyOnWriteArrayList<>();
   private final Map<String, Integer> ids = new ConcurrentHashMap<>();
   private final Map<String, Set<Integer>> beats = new ConcurrentHashMap<>();
   private final Map<String, Long> marks = new ConcurrentHashMap<>();
   private final Map<String, Boolean> casts = new ConcurrentHashMap<>();
   private ClientAudit.Script script;
   private volatile Vec3 base = Vec3.ZERO;
   private volatile int playerId;
   private ArmorStand camera;
   private CameraType oldCamera;
   private boolean oldHideGui;
   private Difficulty oldDifficulty;
   private ItemStack oldHand = ItemStack.EMPTY;
   private Field recent;
   private Field recentPacket;
   private Field live;
   private Field vfxOff;
   private Object vfxRenderer;
   private final Consumer<Post> serverTick = e -> this.serverTick(e.getServer().overworld().getGameTime());
   private final Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post> damage = e -> {
      LivingEntity v = e.getEntity();
      if (!v.level().isClientSide()) {
         this.hits.add(new GrimoireClashScenario.Hit(v.getId(), e.getInflictedDamage(), v.level().getGameTime()));
      }
   };
   private final Consumer<net.neoforged.neoforge.client.event.ClientTickEvent.Post> clientTick = e -> this.clientTick();

   @Override
   public String description() {
      return "Grimoire clashes: counter WIN/TIE, no-counter pass, Nest pool, Union Cannon, Ground Freeze area contacts, Asta CUT";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.script = s;
      HageQa.allPages(s);
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("respawn_if_dead", ClientAudit.AnyScreen.class, 1.0F, (mc, x) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      s.waitFor("alive", ClientAudit.AnyScreen.class, 0.0F, 20.0F, mc -> mc.player != null && mc.player.isAlive() && mc.gui.screen() == null);
      s.action("observe", GAME, 0.0F, (mc, audit) -> {
         this.oldCamera = mc.options.getCameraType();
         this.oldHideGui = mc.gui.hud.isHidden();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         this.recent = ClashIndex.class.getDeclaredField("RECENT");
         this.recent.setAccessible(true);
         this.live = CloverClashEffects.class.getDeclaredField("LIVE");
         this.live.setAccessible(true);
         this.vfxOff = CloverMoveVfxRenderer.class.getDeclaredField("disabled");
         this.vfxOff.setAccessible(true);
         Field instance = CloverMoveVfxRenderer.class.getDeclaredField("INSTANCE");
         instance.setAccessible(true);
         this.vfxRenderer = instance.get(null);
         NeoForge.EVENT_BUS.addListener(Post.class, this.serverTick);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, this.damage);
         NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, this.clientTick);
         HageQa.onServer(mc, p -> {
            MinecraftServer server = p.level().getServer();
            this.oldDifficulty = server.getWorldData().getDifficulty();
            server.setDifficulty(Difficulty.NORMAL, true);
            this.clearArena(p);
            ServerLevel level = server.overworld();
            int y = level.getChunk(162, 162).getHeight(Types.MOTION_BLOCKING, 2600, 2600) + 1;
            this.base = new Vec3(2600.5, y, 2600.5);
            this.playerId = p.getId();
            this.oldHand = p.getMainHandItem().copy();
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.setHealth(p.getMaxHealth());
            this.stand(p, 1);
            return null;
         });
      });
      s.command("noon", GAME, 0.0F, "time set noon");
      s.command("clear_sky", GAME, 0.0F, "weather clear");
      s.waitFor(
         "site_loaded", GAME, 0.0F, 20.0F, mc -> mc.player.position().distanceTo(this.lane(1)) < 20.0 && mc.level.hasChunkAt(BlockPos.containing(this.lane(1)))
      );
      this.server("b1_stage", 1.5F, p -> {
         Vec3 o = this.lane(1);
         this.spawn(p, "b1", "n1", "portal_warden", 11, null, o, o.add(0.0, 0.0, 10.0));
         this.spawn(p, "b1", "m1", "road_mage_fire", 11, null, o.add(0.0, 0.0, 10.0), o);
         this.spawn(p, "b1", "c1", "portal_warden", 11, null, o.add(6.0, 0.0, 0.0), o.add(6.0, 0.0, 10.0));
         this.spawn(p, "b1", "v1", "road_mage_fire", 11, null, o.add(6.0, 0.0, 10.0), o.add(6.0, 0.0, 0.0));
         long t = this.mark(p, "b1");
         this.cast(t, "n1", "noelle_sea_dragons_waterball", "m1", 1.0);
         this.cast(t, "m1", "magna_exploding_fireball", "n1", 1.0);
         this.cast(t, "c1", "noelle_sea_dragons_waterball", "v1", 1.0);
      });
      this.shots("b1", 1, 5.0, SpellContactPayload.Kind.WIN);
      this.assertAt(
         "b1_check",
         "b1",
         70,
         p -> {
            SpellContactPayload c = this.only("b1", SpellContactPayload.Kind.WIN, "n1", "noelle_sea_dragons_waterball", "m1", "magna_exploding_fireball");
            this.check("b1_drawn", c != null && this.drawn.contains(c), "client drew the WIN");
            this.check("b1_fireball_ended", this.hitsOn("n1", 0L).isEmpty(), "Noelle hits " + this.hitsOn("n1", 0L));
            List<GrimoireClashScenario.Hit> landed = this.hitsOn("m1", 0L);
            List<GrimoireClashScenario.Hit> control = this.hitsOn("v1", 0L);
            this.check(
               "b1_waterball_full_damage",
               !landed.isEmpty() && !control.isEmpty() && Math.abs(landed.getFirst().amount - control.getFirst().amount) < 0.001,
               "after the clash " + landed + ", control " + control
            );
         }
      );
      this.server("b2_stage", 0.0F, p -> {
         Vec3 o = this.lane(2);
         this.stand(p, 2);
         this.spawn(p, "b2", "n2", "portal_warden", 1, null, o, o.add(0.0, 0.0, 10.0));
         this.spawn(p, "b2", "m2", "road_mage_fire", 60, null, o.add(0.0, 0.0, 10.0), o);
         long t = this.mark(p, "b2");
         this.cast(t, "n2", "noelle_sea_dragons_waterball", "m2", 1.0);
         this.cast(t, "m2", "magna_exploding_fireball", "n2", 1.0);
      });
      this.shots("b2", 2, 5.0, SpellContactPayload.Kind.WIN);
      this.assertAt(
         "b2_check",
         "b2",
         60,
         p -> {
            SpellContactPayload c = this.only("b2", SpellContactPayload.Kind.WIN, "m2", "magna_exploding_fireball", "n2", "noelle_sea_dragons_waterball");
            this.check("b2_drawn", c != null && this.drawn.contains(c), "client drew the WIN");
            this.check(
               "b2_fireball_lands",
               !this.hitsOn("n2", 0L).isEmpty() && this.hitsOn("m2", 0L).isEmpty(),
               "Noelle " + this.hitsOn("n2", 0L) + ", Magna " + this.hitsOn("m2", 0L)
            );
         }
      );
      this.server("b3_stage", 0.0F, p -> {
         Vec3 o = this.lane(3);
         this.stand(p, 3);
         this.spawn(p, "b3", "n3", "portal_warden", 11, null, o, o.add(0.0, 0.0, 10.0));
         this.spawn(p, "b3", "m3", "road_mage_fire", 31, null, o.add(0.0, 0.0, 10.0), o);
         long t = this.mark(p, "b3");
         this.cast(t, "n3", "noelle_sea_dragons_waterball", "m3", 1.0);
         this.cast(t, "m3", "magna_exploding_fireball", "n3", 1.0);
      });
      this.shots("b3", 3, 5.0, SpellContactPayload.Kind.TIE);
      this.assertAt(
         "b3_check",
         "b3",
         60,
         p -> {
            List<SpellContactPayload> all = this.contacts(this.sent, "b3");
            SpellContactPayload c = all.size() == 1 && all.getFirst().kind() == SpellContactPayload.Kind.TIE ? all.getFirst() : null;
            this.check("b3_tie", c != null, "contacts " + all);
            this.check("b3_drawn", c != null && this.drawn.contains(c), "client drew the TIE");
            this.check(
               "b3_both_end",
               this.hitsOn("n3", 0L).isEmpty() && this.hitsOn("m3", 0L).isEmpty(),
               "Noelle " + this.hitsOn("n3", 0L) + ", Magna " + this.hitsOn("m3", 0L)
            );
         }
      );
      this.server("b4_stage", 0.0F, p -> {
         Vec3 o = this.lane(4);
         this.stand(p, 4);
         this.spawn(p, "b4", "l4", "portal_warden", 11, null, o, o.add(0.0, 0.0, 10.0));
         this.spawn(p, "b4", "m4", "road_mage_fire", 11, null, o.add(0.0, 0.0, 10.0), o);
         long t = this.mark(p, "b4");
         this.cast(t, "m4", "magna_exploding_fireball", "l4", 0.0);
         this.cast(t + 8L, "l4", "luck_thunderclap_crumbling_orb", "m4", 1.0);
      });
      this.shots("b4", 4, 5.0, null);
      this.assertAt(
         "b4_check",
         "b4",
         70,
         p -> {
            this.check(
               "b4_no_contact",
               this.contacts(this.sent, "b4").isEmpty() && this.contacts(this.drawn, "b4").isEmpty(),
               "contacts " + this.contacts(this.sent, "b4")
            );
            this.check(
               "b4_both_land",
               !this.hitsOn("l4", 0L).isEmpty() && !this.hitsOn("m4", 0L).isEmpty(),
               "Luck " + this.hitsOn("l4", 0L) + ", Magna " + this.hitsOn("m4", 0L)
            );
         }
      );
      this.server("b5_stage", 0.0F, p -> {
         Vec3 o = this.lane(5);
         this.stand(p, 5);
         this.spawn(p, "b5", "n5", "portal_warden", 1, null, o, o.add(0.0, 0.0, 10.0));

         for (int i = 0; i < 3; i++) {
            this.spawn(p, "b5", "s5" + i, "road_mage_fire", 5, null, o.add(1.5 * (i - 1), 0.0, 11.0), o);
         }

         long t = this.mark(p, "b5");
         this.cast(t, "n5", "noelle_sea_dragons_nest", "n5", 0.0);

         for (int i = 0; i < 3; i++) {
            this.cast(t + 26L + 8 * i, "s5" + i, "magna_grand_slam", "n5", 1.0);
         }
      });
      s.action("b5_side_view", GAME, 0.0F, (mc, a) -> this.view(mc, this.lane(5).add(9.0, 3.0, 5.0), this.lane(5).add(0.0, 1.0, 5.0)));
      this.until("b5_nest_up", "b5", 40);
      this.capture("b5_side_nest");
      this.waitContact("b5", SpellContactPayload.Kind.BARRIER_HIT, 6.0F);
      this.capture("b5_contact_hit");
      this.waitContact("b5", SpellContactPayload.Kind.BARRIER_BREAK, 6.0F);
      this.capture("b5_contact_break");
      this.assertAt(
         "b5_check",
         "b5",
         110,
         p -> {
            List<SpellContactPayload> barrier = this.contacts(this.sent, "b5").stream().filter(c -> c.b().move().equals("noelle_sea_dragons_nest")).toList();
            List<SpellContactPayload> hitsOnNest = barrier.stream().filter(c -> c.kind() == SpellContactPayload.Kind.BARRIER_HIT).toList();
            List<SpellContactPayload> breaks = barrier.stream().filter(c -> c.kind() == SpellContactPayload.Kind.BARRIER_BREAK).toList();
            boolean draining = hitsOnNest.size() >= 1;

            for (int i = 1; i < hitsOnNest.size(); i++) {
               draining &= hitsOnNest.get(i).value() < hitsOnNest.get(i - 1).value();
            }

            this.check("b5_pool_drains", draining && hitsOnNest.stream().allMatch(c -> c.a().move().equals("magna_grand_slam")), "barrier contacts " + barrier);
            this.check("b5_one_break", breaks.size() == 1 && barrier.getLast().kind() == SpellContactPayload.Kind.BARRIER_BREAK, "barrier contacts " + barrier);
            this.check(
               "b5_drawn",
               barrier.stream().allMatch(this.drawn::contains),
               "client drew " + barrier.stream().filter(this.drawn::contains).count() + "/" + barrier.size()
            );
            if (breaks.size() == 1) {
               long at = breaks.getFirst().tick();
               double full = CloverMagnaKit.page("magna_grand_slam").hit().damage() * Combat.moveScale(this.entity(p, "s50"));
               List<GrimoireClashScenario.Hit> before = this.hitsOn("n5", 0L).stream().filter(h -> h.tick < at).toList();
               List<GrimoireClashScenario.Hit> after = this.hitsOn("n5", at).stream().filter(h -> h.tick <= at + 3L).toList();
               this.check("b5_stopped_until_break", before.isEmpty(), "Noelle hit before the break " + before);
               this.check(
                  "b5_break_lands_full",
                  !after.isEmpty() && Math.abs(after.getFirst().amount - full) < 0.001,
                  "after the break " + after + ", slam damage " + full
               );
            }
         }
      );
      this.server("b6_stage", 0.0F, p -> {
         Vec3 o = this.lane(6);
         this.stand(p, 6);
         this.spawn(p, "b6", "m6", "asta_ally", 8, p.getUUID(), o, o.add(0.0, 0.0, 6.0));
         this.spawn(p, "b6", "l6", "asta_ally", 8, p.getUUID(), o.add(0.0, 0.0, -2.0), o.add(0.0, 0.0, 6.0));
         this.spawn(p, "b6", "d6", "portal_warden", 11, null, o.add(0.0, 0.0, 6.0), o);
         long t = this.mark(p, "b6");
         this.cast(t, "m6", "magna_exploding_fireball", "d6", 0.0);
         this.cast(t + 11L, "l6", "luck_thunderclap_crumbling_orb", "d6", 1.0);
      });
      this.shots("b6", 6, 3.0, SpellContactPayload.Kind.UNION);
      this.assertAt(
         "b6_check",
         "b6",
         60,
         p -> {
            SpellContactPayload c = this.only("b6", SpellContactPayload.Kind.UNION, "m6", "magna_exploding_fireball", "l6", "luck_thunderclap_crumbling_orb");
            this.check("b6_drawn", c != null && this.drawn.contains(c), "client drew the UNION");
            if (c != null) {
               ClashTraits t = ClashTraits.get();
               double expected = (
                     t.pieces().get("magna_exploding_fireball").damage() * Combat.moveScale(this.entity(p, "m6"))
                        + t.pieces().get("luck_thunderclap_crumbling_orb").damage() * Combat.moveScale(this.entity(p, "l6"))
                  )
                  * t.tuning().unionBonus();
               List<GrimoireClashScenario.Hit> onDummy = this.hitsOn("d6", c.tick());
               long burst = onDummy.isEmpty() ? -1L : onDummy.getFirst().tick;
               double total = onDummy.stream().filter(h -> h.tick == burst).mapToDouble(h -> h.amount).sum();
               this.check("b6_union_value", Math.abs(c.value() - expected) < 0.001, "value " + c.value() + ", expected " + expected);
               this.check(
                  "b6_cannon_hits_dummy",
                  burst >= 0L && Math.abs(total - c.value()) < 0.01,
                  "dummy took " + total + " at " + burst + " of " + onDummy + ", union " + c.value()
               );
            }
         }
      );
      this.server("b7_stage", 0.0F, p -> {
         Vec3 o = this.lane(7);
         this.stand(p, 7);
         this.spawn(p, "b7", "m7", "road_mage_fire", 11, null, o.add(5.0, 0.0, -3.0), o);
         this.spawn(p, "b7", "h7", "portal_warden", 11, null, o.add(0.0, 0.0, -6.0), o);
         long t = this.mark(p, "b7");
         this.castAt(t, "m7", "magna_exploding_fireball", o);
         this.castAt(t + 36L, "h7", "heath_ground_freeze", o.add(0.0, 0.0, 3.0));
      });
      this.patchLit("b7", "m7", 7);
      this.waitContact("b7", null, 6.0F);
      this.patchOut("b7", "m7", 7);
      this.assertAt(
         "b7_check",
         "b7",
         90,
         p -> {
            List<SpellContactPayload> all = this.contacts(this.sent, "b7");
            LivingEntity heath = this.entity(p, "h7");
            LivingEntity magna = this.entity(p, "m7");
            ClashRules.Cast wave = new ClashRules.Cast("heath_ground_freeze", ClashIndex.caster(heath, Combat.moveScale(heath)));
            ClashRules.Cast zone = new ClashRules.Cast(
               "magna_scorch", ClashIndex.caster(magna, Combat.moveScale(magna)), false, ClashRules.weight(ClashTraits.get(), "magna_exploding_fireball")
            );
            ClashRules.WaveMeet meet = ClashRules.waveMeetsZone(ClashTraits.get(), wave, zone);
            SpellContactPayload.Kind expected = !meet.waveStops()
               ? SpellContactPayload.Kind.WAVE_WIN
               : (meet.zoneOut() ? SpellContactPayload.Kind.WAVE_TIE : SpellContactPayload.Kind.ZONE_HOLD);
            SpellContactPayload c = all.size() == 1 ? all.getFirst() : null;
            this.check(
               "b7_area_contact",
               c != null
                  && c.kind() == expected
                  && c.a().entity() == this.ids.get("h7")
                  && c.a().move().equals("heath_ground_freeze")
                  && c.b().entity() == this.ids.get("m7")
                  && c.b().move().equals("magna_scorch"),
               "expected " + expected + ", contacts " + all
            );
            this.check("b7_drawn", c != null && this.drawn.contains(c), "client drew it");
         }
      );
      this.server("b7c_stage", 0.0F, p -> {
         Vec3 o = this.lane(10);
         this.stand(p, 10);
         this.spawn(p, "b7c", "m7c", "road_mage_fire", 11, null, o.add(5.0, 0.0, -3.0), o);
         this.spawn(p, "b7c", "n7c", "portal_warden", 11, null, o.add(0.0, 0.0, -7.0), o);
         long t = this.mark(p, "b7c");
         this.castAt(t, "m7c", "magna_exploding_fireball", o);
         this.castAt(t + 12L, "n7c", "noelle_sea_dragons_waterball", o);
      });
      this.patchLit("b7c", "m7c", 10);
      this.waitContact("b7c", SpellContactPayload.Kind.DOUSE, 6.0F);
      this.patchOut("b7c", "m7c", 10);
      this.assertAt("b7c_check", "b7c", 80, p -> {
         SpellContactPayload c = this.only("b7c", SpellContactPayload.Kind.DOUSE, "n7c", "noelle_sea_dragons_waterball", "m7c", "magna_scorch");
         this.check("b7c_drawn", c != null && this.drawn.contains(c), "client drew the DOUSE");
      });
      this.server("b7b_stage", 0.0F, p -> {
         Vec3 o = this.lane(9);
         this.stand(p, 9);
         this.spawn(p, "b7b", "n7b", "portal_warden", 20, null, o.add(0.0, 0.0, 9.0), o);
         this.spawn(p, "b7b", "h7b", "road_mage_fire", 11, null, o, o.add(0.0, 0.0, 9.0));
         this.spawn(p, "b7b", "m7b", "road_mage_fire", 11, null, o.add(1.0, 0.0, -1.0), o.add(0.0, 0.0, 9.0));
         long t = this.mark(p, "b7b");
         this.cast(t, "n7b", "noelle_sea_dragons_nest", "n7b", 0.0);
         this.castAt(t + 30L, "h7b", "heath_ground_freeze", o.add(0.0, 0.0, 9.0));
         this.cast(t + 40L, "m7b", "magna_exploding_fireball", "n7b", 1.0);
      });
      s.action("b7b_side_view", GAME, 0.0F, (mc, a) -> this.view(mc, this.lane(9).add(10.0, 4.0, 4.0), this.lane(9).add(0.0, 1.0, 4.0)));
      this.waitContact("b7b", SpellContactPayload.Kind.BREACH, 6.0F);
      this.capture("b7b_contact_breach");
      this.until("b7b_fireball", "b7b", 72);
      this.capture("b7b_fireball_in_breach");
      this.until("b7b_after", "b7b", 80);
      this.capture("b7b_side_after");
      this.assertAt(
         "b7b_check",
         "b7b",
         100,
         p -> {
            List<SpellContactPayload> all = this.contacts(this.sent, "b7b");
            List<SpellContactPayload> breach = all.stream()
               .filter(
                  c -> c.kind() == SpellContactPayload.Kind.BREACH
                     && c.a().entity() == this.ids.get("h7b")
                     && c.a().move().equals("heath_ground_freeze")
                     && c.b().move().equals("noelle_sea_dragons_nest")
               )
               .toList();
            List<SpellContactPayload> stopped = all.stream().filter(c -> c.a().entity() == this.ids.get("m7b")).toList();
            long launch = this.marks.get("b7b") + 40L + 30L;
            this.check("b7b_breach", breach.size() == 1, "contacts " + all);
            this.check("b7b_breach_drawn", breach.size() == 1 && this.drawn.contains(breach.getFirst()), "client drew the BREACH");
            this.check(
               "b7b_fireball_passes",
               stopped.isEmpty() && !this.hitsOn("n7b", launch).isEmpty(),
               "Fireball contacts " + stopped + ", Noelle hits " + this.hitsOn("n7b", 0L)
            );
         }
      );
      this.server(
         "b8_stage",
         0.0F,
         p -> {
            Vec3 o = this.lane(8);
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.teleportTo(p.level(), o.x, o.y, o.z, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            CloverGrimoireItem item = CloverItems.GRIMOIRES
               .stream()
               .map(entry -> (CloverGrimoireItem)entry.get())
               .filter(i -> "asta_demon_slayer_sword".equals(i.book().mode()))
               .findFirst()
               .orElseThrow();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            CloverModeService.keyToggle(p);
         }
      );
      s.waitFor("b8_sword_held", GAME, 0.0F, 15.0F, mc -> CloverUnrealSword.held(mc.player));
      this.server("b8_cast", 1.0F, p -> {
         Vec3 o = this.lane(8);
         p.teleportTo(p.level(), o.x, o.y, o.z, Set.of(), 0.0F, 0.0F, true);
         this.spawn(p, "b8", "m8", "road_mage_fire", 11, null, o.add(0.0, 0.0, 8.0), o);
         this.beats.get("b8").add(p.getId());
         long t = this.mark(p, "b8");
         this.castAt(t, "m8", "magna_exploding_fireball", o.add(0.0, 1.0, 0.0));
      });
      s.action("b8_side_view", GAME, 0.0F, (mc, a) -> this.view(mc, this.lane(8).add(6.5, 2.2, 3.0), this.lane(8).add(0.0, 1.2, 3.0)));
      s.waitFor(
         "b8_swing",
         GAME,
         0.0F,
         6.0F,
         mc -> {
            boolean ready = onServer(mc, p -> {
               CloverCastService.Running cast = CloverCastService.casting(this.entity(p, "m8"));
               return cast != null && p.level().getGameTime() >= cast.impactTick() - ComboOneChain.contactFrame(0) / 3 - 2L;
            });
            if (ready) {
               ClientPacketDistributor.sendToServer(
                  new TestSwordSwingPayload(0.0F, mc.player.getInventory().getSelectedSlot(), ClientComboOne.equipmentEpoch(mc.player)),
                  new CustomPacketPayload[0]
               );
            }

            return ready;
         }
      );
      this.waitContact("b8", SpellContactPayload.Kind.CUT, 4.0F);
      this.capture("b8_contact_cut");
      this.until("b8_after", "b8", 44);
      this.capture("b8_side_after");
      this.assertAt(
         "b8_check",
         "b8",
         60,
         p -> {
            List<SpellContactPayload> all = this.contacts(this.sent, "b8");
            SpellContactPayload c = all.size() == 1 ? all.getFirst() : null;
            this.check(
               "b8_cut",
               c != null
                  && c.kind() == SpellContactPayload.Kind.CUT
                  && c.a().entity() == this.ids.get("m8")
                  && c.a().move().equals("magna_exploding_fireball")
                  && c.b().entity() == this.playerId,
               "contacts " + all
            );
            this.check("b8_drawn", c != null && this.drawn.contains(c), "client drew the CUT");
            this.check("b8_player_unhurt", p.getHealth() == p.getMaxHealth(), "HP " + p.getHealth());
            CloverModeService.keyToggle(p);
         }
      );
      s.waitFor("b8_sheathed", GAME, 0.0F, 10.0F, mc -> !CloverUnrealSword.held(mc.player));
      s.action("restore", GAME, 0.0F, (mc, audit) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.oldCamera);
         if (mc.gui.hud.isHidden() != this.oldHideGui) {
            mc.gui.hud.toggle();
         }

         NeoForge.EVENT_BUS.unregister(this.clientTick);
         HageQa.onServer(mc, p -> {
            NeoForge.EVENT_BUS.unregister(this.serverTick);
            NeoForge.EVENT_BUS.unregister(this.damage);
            this.clearArena(p);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.oldHand);
            p.setGameMode(GameType.CREATIVE);
            p.setHealth(p.getMaxHealth());
            if (this.oldDifficulty != null) {
               p.level().getServer().setDifficulty(this.oldDifficulty, true);
            }

            return null;
         });
         audit.log("server contacts " + this.sent.size() + ", drawn " + this.drawn.size());
      });
      s.done(GAME, 0.1F);
   }

   private Vec3 lane(int i) {
      return this.base.add(20 * (i - 1), 0.0, 0.0);
   }

   private void stand(ServerPlayer p, int i) {
      Vec3 at = this.lane(i).add(14.0, 0.0, 4.0);
      p.teleportTo(p.level().getServer().overworld(), at.x, at.y, at.z, Set.of(), 90.0F, 10.0F, true);
      p.setDeltaMovement(Vec3.ZERO);
   }

   private void spawn(ServerPlayer p, String beat, String role, String kit, int level, UUID owner, Vec3 at, Vec3 face) {
      Mob mob = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      mob.setNoAi(true);
      mob.setPersistenceRequired();
      mob.addTag("clover_qa_clash");
      mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0);
      mob.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      mob.setHealth(200.0F);
      Vec3 d = face.subtract(at);
      float yaw = d.horizontalDistanceSqr() < 1.0E-6 ? 0.0F : (float)Math.toDegrees(Math.atan2(-d.x, d.z));
      mob.snapTo(at.x, at.y, at.z, yaw, 0.0F);
      mob.setYHeadRot(yaw);
      mob.setYBodyRot(yaw);
      p.level().addFreshEntity(mob);
      Combat.claim(mob, kit, level, owner);
      this.ids.put(role, mob.getId());
      this.beats.computeIfAbsent(beat, k -> ConcurrentHashMap.newKeySet()).add(mob.getId());
   }

   private long mark(ServerPlayer p, String beat) {
      long t = p.level().getGameTime() + 2L;
      this.marks.put(beat, t);
      return t;
   }

   private void cast(long tick, String role, String move, String target, double up) {
      this.tasks.add(new GrimoireClashScenario.Task(tick, () -> {
         Entity aim = this.serverLevel().getEntity(this.ids.get(target));
         this.castNow(role, move, () -> aim.position().add(0.0, up, 0.0));
      }));
   }

   private void castAt(long tick, String role, String move, Vec3 at) {
      this.tasks.add(new GrimoireClashScenario.Task(tick, () -> this.castNow(role, move, () -> at)));
   }

   private void castNow(String role, String move, Supplier<Vec3> aim) {
      LivingEntity caster = (LivingEntity)this.serverLevel().getEntity(this.ids.get(role));
      boolean ok = caster != null && CloverCastService.tryCastNpc(caster, move, aim);
      this.casts.put(role + " " + move, ok);
      this.check("cast_" + role + "_" + move, ok, "at " + this.serverLevel().getGameTime());
   }

   private ServerLevel serverLevel() {
      return Minecraft.getInstance().getSingleplayerServer().overworld();
   }

   private LivingEntity entity(ServerPlayer p, String role) {
      return (LivingEntity)p.level().getEntity(this.ids.get(role));
   }

   private void clearArena(ServerPlayer p) {
      ServerLevel level = p.level().getServer().overworld();
      List<Entity> old = new ArrayList<>();

      for (Entity e : level.getAllEntities()) {
         if (e.entityTags().contains("clover_qa_clash")) {
            old.add(e);
         }
      }

      old.forEach(Entity::discard);
   }

   private void serverTick(long now) {
      for (GrimoireClashScenario.Task t : this.tasks) {
         if (t.tick <= now) {
            this.tasks.remove(t);

            try {
               t.run.run();
            } catch (RuntimeException var6) {
               this.script.fail("scheduled step threw " + var6);
            }
         }
      }

      try {
         for (Object s : (Iterable)this.recent.get(null)) {
            if (this.recentPacket == null) {
               this.recentPacket = s.getClass().getDeclaredField("packet");
               this.recentPacket.setAccessible(true);
            }

            this.sent.add((SpellContactPayload)this.recentPacket.get(s));
         }
      } catch (ReflectiveOperationException var7) {
         this.script.fail("ClashIndex.RECENT unreadable: " + var7);
      }
   }

   private void clientTick() {
      try {
         this.drawn.addAll(((Map)this.live.get(null)).keySet());
      } catch (ReflectiveOperationException var2) {
         this.script.fail("CloverClashEffects.LIVE unreadable: " + var2);
      }
   }

   private List<SpellContactPayload> contacts(Set<SpellContactPayload> from, String beat) {
      Set<Integer> who = this.beats.getOrDefault(beat, Set.of());
      return from.stream()
         .filter(c -> who.contains(c.a().entity()) || who.contains(c.b().entity()))
         .sorted(Comparator.comparingLong(SpellContactPayload::tick))
         .toList();
   }

   private SpellContactPayload only(String beat, SpellContactPayload.Kind kind, String a, String am, String b, String bm) {
      List<SpellContactPayload> all = this.contacts(this.sent, beat);
      SpellContactPayload c = all.size() == 1 ? all.getFirst() : null;
      boolean ok = c != null
         && c.kind() == kind
         && c.a().entity() == this.ids.get(a)
         && c.a().move().equals(am)
         && c.b().entity() == this.ids.get(b)
         && c.b().move().equals(bm);
      this.check(beat + "_" + kind.name().toLowerCase(), ok, "contacts " + all);
      return ok ? c : null;
   }

   private List<GrimoireClashScenario.Hit> hitsOn(String role, long from) {
      int id = this.ids.getOrDefault(role, -1);
      return this.hits.stream().filter(h -> h.victim == id && h.tick >= from).toList();
   }

   private SpellContactPayload drawnContact(String beat, SpellContactPayload.Kind kind) {
      return this.contacts(this.drawn, beat).stream().filter(c -> kind == null || c.kind() == kind).findFirst().orElse(null);
   }

   private void shots(String beat, int lane, double mid, SpellContactPayload.Kind kind) {
      this.script.action(beat + "_side_view", GAME, 0.0F, (mc, a) -> this.view(mc, this.lane(lane).add(8.0, 2.4, mid), this.lane(lane).add(0.0, 1.0, mid)));
      this.until(beat + "_launch", beat, 31);
      this.capture(beat + "_side_launch");
      if (kind != null) {
         this.waitContact(beat, kind, 4.0F);
      } else {
         this.until(beat + "_crossing", beat, 34);
         this.capture(beat + "_side_crossing");
      }

      this.until(beat + "_after", beat, 46);
      this.script.action(beat + "_side_again", GAME, 0.0F, (mc, a) -> this.view(mc, this.lane(lane).add(8.0, 2.4, mid), this.lane(lane).add(0.0, 1.0, mid)));
      this.capture(beat + "_side_after");
   }

   private void waitContact(String beat, SpellContactPayload.Kind kind, float seconds) {
      String name = beat + "_" + (kind == null ? "contact" : kind.name().toLowerCase());
      this.script.waitFor(name + "_drawn", GAME, 0.0F, seconds, mc -> this.drawnContact(beat, kind) != null);
      this.script.action(name + "_close_view", GAME, 0.0F, (mc, a) -> {
         SpellContactPayload c = this.drawnContact(beat, kind);
         if (c != null) {
            this.view(mc, c.pos().add(3.2, 1.1, -1.8), c.pos());
         }
      });
      this.capture(name + "_close");
   }

   private void top(Minecraft mc, int lane) {
      this.view(mc, this.lane(lane).add(-3.5, 9.0, 3.0), this.lane(lane).add(0.0, 0.0, -0.5));
   }

   private void patchLit(String beat, String magna, int lane) {
      this.script.action(beat + "_top_view", GAME, 0.0F, (mc, a) -> this.top(mc, lane));
      this.until(beat + "_scorch", beat, 44);
      this.capture(beat + "_top_scorch");
      this.script
         .action(
            beat + "_patch_lit",
            GAME,
            0.0F,
            (mc, a) -> this.check(
               beat + "_patch_lit",
               CloverClashEffects.patchLit(this.ids.get(magna), this.lane(lane), mc.level.getGameTime()) > 0,
               "the patch draws before the contact"
            )
         );
   }

   private void patchOut(String beat, String magna, int lane) {
      this.script.waitFor(beat + "_cooled", GAME, 0.0F, 6.0F, mc -> {
         SpellContactPayload c = this.drawnContact(beat, null);
         return c != null && mc.level.getGameTime() >= c.tick() + 13L;
      });
      this.script.action(beat + "_top_again", GAME, 0.0F, (mc, a) -> this.top(mc, lane));
      this.capture(beat + "_top_out");
      this.script
         .action(
            beat + "_patch_out",
            GAME,
            0.0F,
            (mc, a) -> {
               SpellContactPayload c = this.drawnContact(beat, null);
               long now = mc.level.getGameTime();
               int lit = CloverClashEffects.patchLit(this.ids.get(magna), this.lane(lane), now);
               this.check(
                  beat + "_patch_out",
                  c.kind() == SpellContactPayload.Kind.ZONE_HOLD || lit == 0,
                  lit + " patch sprites or models draw at contact+" + (now - c.tick())
               );
            }
         );
   }

   private void until(String name, String beat, int ticks) {
      this.script.waitFor(name, GAME, 0.0F, 12.0F, mc -> this.marks.containsKey(beat) && mc.level.getGameTime() >= this.marks.get(beat) + ticks);
   }

   private void capture(String name) {
      this.script.capture(name, GAME, 0.0F);
   }

   private void assertAt(String name, String beat, int ticks, Consumer<ServerPlayer> checks) {
      this.until(name + "_wait", beat, ticks);
      this.server(name, 0.0F, checks);
      this.script
         .action(
            name + "_vfx_on",
            GAME,
            0.0F,
            (mc, a) -> this.check(
               beat + "_vfx_still_on", !this.vfxOff.getBoolean(this.vfxRenderer), "a contact drawing threw and turned move effects off (see the client log)"
            )
         );
      this.server(name + "_clear", 0.0F, this::clearArena);
   }

   private void view(Minecraft mc, Vec3 eye, Vec3 look) {
      Vec3 to = look.subtract(eye);
      float yaw = (float)Math.toDegrees(Math.atan2(-to.x, to.z));
      float pitch = (float)(-Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
      if (this.camera == null) {
         this.camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      }

      this.camera.snapTo(eye.x, eye.y - this.camera.getEyeHeight(), eye.z, yaw, pitch);
      this.camera.setYHeadRot(yaw);
      this.camera.xRotO = pitch;
      this.camera.yRotO = yaw;
      this.camera.yHeadRotO = yaw;
      mc.setCameraEntity(this.camera);
   }

   private void check(String name, boolean pass, String detail) {
      HageQa.result(this.script, name, pass, detail);
   }

   private void server(String name, float at, Consumer<ServerPlayer> action) {
      this.script.action(name, GAME, at, (mc, audit) -> HageQa.onServer(mc, p -> {
         action.accept(p);
         return true;
      }));
   }

   private static boolean onServer(Minecraft mc, Predicate<ServerPlayer> check) {
      try {
         return HageQa.onServer(mc, check::test);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private record Hit(int victim, float amount, long tick) {
   }

   private record Task(long tick, Runnable run) {
   }
}
