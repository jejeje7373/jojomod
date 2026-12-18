package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.BanditMagic;
import com.blockclover.combat.BanditRockWalls;
import com.blockclover.combat.BanditSpellMotion;
import com.blockclover.combat.Binds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterWardView;
import com.blockclover.combat.MoveHits;
import com.blockclover.combat.Strike;
import com.blockclover.combat.magic.BanditRoll;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.network.CastStartPayload;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;

public final class BanditMagicScenario implements ClientQaScenario {
   private static final List<String> SPELLS = List.of(
      "bandit_stone_shot",
      "bandit_earth_spikes",
      "bandit_wind_cutter",
      "bandit_water_fist",
      "bandit_flame_rope",
      "bandit_wind_step",
      "bandit_water_bullet",
      "bandit_spark_bolt",
      "bandit_thunder_ball",
      "bandit_static_stomp",
      "bandit_lightning_step",
      "bandit_rock_wall",
      "bandit_ice_shard",
      "bandit_frost_patch",
      "bandit_icicle_rise"
   );
   private static final Map<String, double[]> VIEWS = Map.of(
      "first_person", new double[]{0.0, 0.0, 0.36, 8.0}, "side", new double[]{6.5, 0.6, 3.2, 3.2}, "right_shoulder", new double[]{1.0, 0.4, -2.6, 6.0}
   );
   private Mob bandit;
   private LivingEntity target;
   private Vec3 site;
   private BanditRoll expected;
   private boolean listening;
   private CameraType previousCamera;
   private volatile long start = -1L;
   private volatile long struck = -1L;
   private final Consumer<Post> hurt = e -> {
      if (this.start >= 0L && this.struck < 0L && e.getEntity() == this.target && e.getSource().getEntity() == this.bandit) {
         this.struck = this.target.level().getGameTime() - this.start;
      }
   };
   private Vec3 dodgeOrigin;
   private long dodgeStart;
   private final Consumer<net.neoforged.neoforge.event.tick.PlayerTickEvent.Post> sidestep = event -> {
      if (this.dodgeOrigin != null && event.getEntity() instanceof ServerPlayer player && player == this.target) {
         long elapsed = player.level().getGameTime() - this.dodgeStart;
         if (elapsed > 0L) {
            double distance = Math.min(4.0, elapsed * 0.21);
            player.teleportTo(this.dodgeOrigin.x + distance, this.dodgeOrigin.y, this.dodgeOrigin.z);
            if (distance == 4.0) {
               this.dodgeOrigin = null;
            }
         }
      }
   };

   @Override
   public String description() {
      return "Released bandit spells: hit tick against the move's impact, and four views at gather, flight, hit and aftermath";
   }

   @Override
   public void build(ClientAudit.Script s) {
      Class<ClientAudit.AnyScreen> any = ClientAudit.AnyScreen.class;
      String selection = System.getProperty("blockclover.qaSpells", "").trim();
      List<String> picked = selection.isEmpty() ? List.of() : List.of(selection.split("\\s*,\\s*", -1));
      if (!SPELLS.containsAll(picked)) {
         throw new IllegalArgumentException("Unknown bandit QA spell in " + selection);
      } else {
         s.waitFor("world", any, 0.0F, 60.0F, mc -> mc.player != null && mc.gui.screen() == null && mc.getSingleplayerServer() != null);
         s.action("field", any, 0.0F, (mc, a) -> {
            this.previousCamera = mc.options.getCameraType();
            CloverTaskCamera.setQaAllowFirstPerson(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            HageQa.onServer(mc, p -> {
               ServerLevel flat = p.level().getServer().overworld();
               int x = 960;
               int z = 960;
               flat.getChunk(x >> 4, z >> 4);
               int y = flat.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
               this.site = new Vec3(x + 0.5, y, z + 0.5);
               p.teleportTo(flat, this.site.x, this.site.y, this.site.z, Set.of(), 0.0F, 0.0F, true);
               return null;
            });
            NeoForge.EVENT_BUS.addListener(Post.class, this.hurt);
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post.class, this.sidestep);
            this.listening = true;
         });
         if (picked.isEmpty()) {
            for (String view : List.of("target", "right_shoulder", "side", "first_person")) {
               this.cast(s, any, "mage_ember_bolt", view);
            }
         }

         for (String spell : SPELLS) {
            if (picked.isEmpty() || picked.contains(spell)) {
               this.cast(s, any, spell, "target");

               for (String view : List.of("first_person", "side", "right_shoulder")) {
                  this.cast(s, any, spell, view);
               }

               if (!spell.endsWith("_step") && !spell.equals("bandit_rock_wall")) {
                  this.cast(s, any, spell, "dodge");
               }
            }
         }

         if (picked.isEmpty()) {
            NpcBookQa.append(s);
         }

         s.action("restore", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            p.teleportTo(this.site.x, this.site.y, this.site.z);
            return null;
         }));
         s.done(any, 0.0F);
      }
   }

   private void cast(ClientAudit.Script s, Class<?> any, String spell, String view) {
      CloverMoveDef def;
      try {
         def = CloverMoveDef.load(spell);
      } catch (IOException var13) {
         throw new UncheckedIOException(var13);
      }

      String name = spell.replaceFirst("^bandit_", "") + "_" + view;
      int travel = (int)def.beat("travel");
      int impact = (int)def.beat("impact");
      double distance = Math.min(def.targetDistance(), 7.0);
      s.action(name + "_set", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         boolean own = view.equals("target") || view.equals("dodge");
         Vec3 at = this.site.add(0.0, 0.0, distance);
         p.setGameMode(own ? GameType.SURVIVAL : GameType.SPECTATOR);
         p.setHealth(p.getMaxHealth());
         p.removeEffect(MobEffects.SLOWNESS);
         p.invulnerableTime = 0;
         Vec3 eye = at;
         float yaw = 180.0F;
         float pitch = 0.0F;
         if (!own) {
            double[] v = VIEWS.get(view);
            eye = this.site.add(-v[0], v[1], v[2]);
            Vec3 look = this.site.add(0.0, 1.1, v[3]).subtract(eye.add(0.0, 1.62, 0.0));
            yaw = (float)Math.toDegrees(Math.atan2(-look.x, look.z));
            pitch = (float)(-Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z))));
         }

         p.teleportTo(p.level(), eye.x, eye.y, eye.z, Set.of(), yaw, pitch, true);

         for (int tries = 0; tries < 256; tries++) {
            this.bandit = FighterKits.spawn(p.level(), "bandit", this.site, 0.0F);
            if (this.bandit == null || !FighterKits.attach(this.bandit, "bandit", 5, p.getUUID(), "", null, false)) {
               throw new IllegalStateException("No bandit");
            }

            if (BanditMagic.roll(this.bandit).spells().contains(spell)) {
               break;
            }

            this.bandit.discard();
         }

         if (this.bandit.isRemoved()) {
            throw new IllegalStateException("No bandit rolled " + spell);
         } else {
            this.expected = BanditMagic.roll(this.bandit);
            if (view.equals("target")) {
               TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, p.registryAccess());
               this.bandit.saveWithoutId(output);
               Entity loaded = this.bandit.getType().create(p.level(), EntitySpawnReason.COMMAND);
               if (loaded == null) {
                  throw new IllegalStateException("Cannot reload " + spell);
               }

               loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, p.registryAccess(), output.buildResult()));
               HageQa.result(a, name + "_saved_roll", this.expected.equals(BanditMagic.roll(loaded)), this.expected.toString());
            }

            this.bandit.setNoAi(true);
            if (own) {
               this.target = p;
            } else {
               Mob dummy = FighterKits.spawn(p.level(), "asta_ally", at, 180.0F);
               if (dummy == null || !FighterKits.attach(dummy, "asta_ally", 5, p.getUUID(), "", null, false)) {
                  throw new IllegalStateException("No opposing fighter");
               }

               dummy.setNoAi(true);
               this.target = dummy;
            }

            this.bandit.setTarget(this.target);
            return null;
         }
      }));
      s.waitFor(
         name + "_seen",
         any,
         0.5F,
         12.0F,
         mc -> this.expected.equals(BanditMagic.roll(mc.level.getEntity(this.bandit.getId()))) && mc.level.getEntity(this.target.getId()) != null
      );
      if (view.equals("first_person")) {
         s.action(name + "_caster_camera", any, 0.0F, (mc, a) -> mc.setCameraEntity(mc.level.getEntity(this.bandit.getId())));
      }

      s.action(name + "_cast", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.struck = -1L;
         this.start = p.level().getGameTime();
         if (view.equals("dodge")) {
            this.dodgeOrigin = p.position();
            this.dodgeStart = this.start + (int)def.beat("release");
         }

         LivingEntity aimed = this.target;
         if (!CloverCastService.tryCastNpc(this.bandit, spell, () -> aimed.position().add(0.0, 0.8, 0.0))) {
            throw new IllegalStateException(spell + " refused");
         } else {
            return null;
         }
      }));
      this.shot(s, any, name + "_1_gather", Math.max(0, travel - 3));
      this.shot(s, any, name + "_2_flight", (travel + impact) / 2);
      this.shot(s, any, name + "_3_hit", impact + 1);
      this.shot(s, any, name + "_4_after", impact + 10);
      if (spell.equals("bandit_rock_wall") && view.equals("target")) {
         this.wallShot(s, any, 3.5, false);
         this.wallShot(s, any, 1.0, true);
         float[] guard = new float[]{1.0F};
         s.action("stone_empty_face_launch", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            guard[0] = FighterWardView.of(this.bandit).share();
            long castStart = p.level().getGameTime() - 15L;
            Vec3 origin = this.site.add(1.0, 0.0, 5.0);
            String move = "bandit_stone_shot";
            CastStartPayload packet = new CastStartPayload(p.getId(), move, castStart, origin, 180.0F, 0.0F, this.site.add(1.0, 1.2, -2.0), this.site.y, 42);
            MoveHits.launch(move, p, packet, castStart);
            return null;
         }));
         s.waitFor(
            "stone_shot_blocks_on_empty_face",
            any,
            0.1F,
            3.0F,
            mc -> FighterWardView.of(this.bandit).share() < guard[0] && FighterWardView.of(this.bandit).share() > 0.0F
         );
         float[] protectedHp = new float[]{0.0F};
         s.action(
            "short_water_shot_long_lane",
            any,
            0.0F,
            (mc, a) -> HageQa.onServer(
               mc,
               p -> {
                  long now = p.level().getGameTime();
                  CastStartPayload wall = new CastStartPayload(
                     this.bandit.getId(), "bandit_rock_wall", this.start, this.site, 0.0F, 0.0F, this.site.add(0.0, 1.2, 6.0), this.site.y, 1
                  );
                  BanditRockWalls.raise(this.bandit, wall);
                  protectedHp[0] = this.bandit.getHealth();
                  Vec3 origin = this.site.add(0.0, 0.0, 7.0);
                  String move = "bandit_water_bullet";
                  CastStartPayload packet = new CastStartPayload(p.getId(), move, now - 13L, origin, 180.0F, 0.0F, this.site.add(0.0, 1.2, 4.0), this.site.y, 2);
                  MoveHits.launch(move, p, packet, now - 13L);
                  return null;
               }
            )
         );
         s.waitFor(
            "short_water_shot_wall_in_remaining_lane",
            any,
            0.1F,
            3.0F,
            mc -> FighterWardView.of(this.bandit).share() < 1.0F && this.bandit.getHealth() == protectedHp[0]
         );
      }

      s.action(
         name + "_result",
         any,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               boolean dodged = view.equals("dodge");
               boolean own = dodged || view.equals("target");
               boolean harms = !spell.endsWith("_step") && !spell.equals("bandit_rock_wall");
               double retreat = this.site.distanceTo(this.bandit.position());
               boolean bound = Binds.isBound(this.target);
               boolean slow = this.target.hasEffect(MobEffects.SLOWNESS);
               boolean ok = !harms || this.struck == impact;
               if (spell.equals("bandit_flame_rope")) {
                  ok &= bound;
               }

               if (spell.equals("bandit_frost_patch") || spell.equals("bandit_ice_shard")) {
                  ok &= slow;
               }

               if (BanditSpellMotion.isStep(spell)) {
                  ok &= Math.abs(retreat - (spell.equals("bandit_wind_step") ? 5 : 6)) < 0.35;
               }

               if (spell.equals("bandit_rock_wall")) {
                  ok &= FighterWardView.of(this.bandit).entityId() == this.bandit.getId();
               }

               if (dodged) {
                  ok = this.struck < 0L && !bound && !slow;
               }

               HageQa.result(a, name, ok, "hit tick " + this.struck + ", impact " + impact + ", bound " + bound + ", slow " + slow + ", travel " + retreat);
               if (spell.equals("bandit_rock_wall") && own) {
                  float hp = this.bandit.getHealth();
                  Strike front = new Strike(1.0F, 0, 0.0, Strike.Kind.MOVE, 0.0, this.site.add(0.0, 0.0, 4.0));
                  Combat.strike(p, this.bandit, front);
                  float afterFront = FighterWardView.of(this.bandit).share();
                  boolean blocked = afterFront > 0.0F && afterFront < 1.0F && this.bandit.getHealth() == hp;
                  Combat.strike(p, this.bandit, new Strike(2.0F, 0, 0.0, Strike.Kind.MOVE, 0.0, this.site.add(0.0, 0.0, -4.0)));
                  boolean flank = this.bandit.getHealth() < hp && FighterWardView.of(this.bandit).share() == afterFront;
                  Combat.strike(p, this.bandit, new Strike(100.0F, 0, 0.0, Strike.Kind.MOVE, 0.0, this.site.add(0.0, 0.0, 4.0)));
                  HageQa.result(
                     a,
                     "wall_contacts",
                     blocked && flank && FighterWardView.of(this.bandit).entityId() < 0,
                     "front blocked " + blocked + ", rear landed " + flank + ", remaining " + FighterWardView.of(this.bandit)
                  );
               }

               if (dodged && spell.equals("bandit_frost_patch")) {
                  p.teleportTo(this.site.x, this.site.y, this.site.z + distance);
               }

               return null;
            }
         )
      );
      if (view.equals("dodge") && spell.equals("bandit_frost_patch")) {
         s.waitFor(name + "_late_entry_slows", any, 0.0F, 4.0F, mc -> mc.player.hasEffect(MobEffects.SLOWNESS));
      }

      if (view.equals("target") && spell.equals("bandit_flame_rope") || view.equals("dodge") && spell.equals("bandit_frost_patch")) {
         BanditCastTailQa.append(s, spell, () -> this.bandit, () -> this.start);
      }

      if (view.equals("first_person")) {
         s.action(name + "_restore_camera", any, 0.0F, (mc, a) -> mc.setCameraEntity(mc.player));
      }

      s.action(name + "_despawn", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         this.dodgeOrigin = null;
         Binds.free(this.target);
         if (this.target != p) {
            this.target.discard();
         }

         this.bandit.discard();
         this.start = -1L;
         return null;
      }));
      s.waitFor(name + "_clear", any, 0.3F, 5.0F, mc -> mc.level.getEntity(this.bandit.getId()) == null);
   }

   private void wallShot(ClientAudit.Script s, Class<?> any, double x, boolean shouldHit) {
      String key = shouldHit ? "empty_wall_face" : "outside_wall_edge";
      long[] fired = new long[]{-1L};
      float[] share = new float[]{1.0F};
      s.action(key + "_launch", any, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         share[0] = FighterWardView.of(this.bandit).share();
         fired[0] = p.level().getGameTime();
         long boltStart = fired[0] - 6L;
         Vec3 feet = this.site.add(x, 0.0, 5.0);
         String id = "hage_three_leaf_mana_bolt";
         CastStartPayload packet = new CastStartPayload(p.getId(), id, boltStart, feet, 180.0F, 0.0F, this.site.add(x, 1.15, -2.0), this.site.y, 42);
         MoveHits.launch(id, p, packet, boltStart);
         return null;
      }));
      s.waitFor(key + "_flight", any, 0.0F, 4.0F, mc -> mc.level.getGameTime() >= fired[0] + 5L);
      s.action(
         key + "_guard",
         any,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               FighterWardView ward = FighterWardView.of(this.bandit);
               HageQa.result(
                  a,
                  key,
                  ward.share() < share[0] == shouldHit && ward.share() > 0.0F,
                  "ward " + share[0] + " -> " + ward.share() + ", local contact " + ward.x() + ", " + ward.y()
               );
               return null;
            }
         )
      );
   }

   @Override
   public long timeoutSeconds() {
      return 650L;
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.listening) {
         NeoForge.EVENT_BUS.unregister(this.hurt);
         NeoForge.EVENT_BUS.unregister(this.sidestep);
      }

      this.dodgeOrigin = null;
      this.listening = false;
      if (mc.player != null) {
         mc.setCameraEntity(mc.player);
      }

      CloverTaskCamera.setQaAllowFirstPerson(false);
      if (this.previousCamera != null) {
         mc.options.setCameraType(this.previousCamera);
      }
   }

   private void shot(ClientAudit.Script s, Class<?> any, String name, int tick) {
      s.waitFor(name + "_tick", any, 0.0F, 12.0F, mc -> mc.level.getGameTime() - this.start >= tick);
      s.capture(name, any, 0.0F);
   }
}
