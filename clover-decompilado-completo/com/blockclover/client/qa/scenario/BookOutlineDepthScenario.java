package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.book.NpcBooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterStance;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class BookOutlineDepthScenario implements ClientQaScenario {
   private static final Class<?> WORLD = ClientAudit.AnyScreen.class;
   private final boolean playerOnly;
   private final List<CloverPerson> actors = new ArrayList<>();
   private final List<Long> frames = new ArrayList<>();
   private final List<Long> times = new ArrayList<>();
   private CameraType camera;
   private CharacterRenderMode mode;
   private Vec3 site;
   private Vec3 origin;
   private Vec3 eye;
   private GameType gameMode;
   private CloverPlayerGrimoire savedBooks;
   private ItemStack savedHand;
   private boolean battle;
   private int fov;
   private float yaw;
   private float pitch;
   private boolean hidden;
   private boolean active;
   private boolean sampling;
   private long previous;
   private long draws;
   private long indices;
   private long passes;
   private final Consumer<Post> timer = e -> {
      if (this.sampling) {
         long now = System.nanoTime();
         if (this.previous != 0L) {
            this.frames.add(now - this.previous);
            this.times.add(NpcBooks.counts().encodeNanos());
         }

         this.previous = now;
      }
   };

   public BookOutlineDepthScenario() {
      this(false);
   }

   public BookOutlineDepthScenario(boolean playerOnly) {
      this.playerOnly = playerOnly;
   }

   @Override
   public String description() {
      return this.playerOnly
         ? "Player's closed Yuno edition with both arms raised in the native crossbow hold"
         : "Closed NPC and player belt geometry in the isolated outline, with paired reference frames and 100-book batch cost";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("ready", WORLD, 0.0F, 60.0F, mc -> mc.player != null && mc.level != null && mc.gui.screen() == null && mc.getSingleplayerServer() != null);
      s.action("setup", WORLD, 0.0F, (mc, a) -> {
         this.camera = mc.options.getCameraType();
         this.mode = CharacterRenderMode.get();
         this.fov = (Integer)mc.options.fov().get();
         this.hidden = mc.gui.hud.isHidden();
         this.battle = BattleMode.on();
         if (this.battle) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            this.origin = p.position();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.gameMode = p.gameMode.getGameModeForPlayer();
            this.savedBooks = (CloverPlayerGrimoire)p.getData(CloverAttachments.BOUND_GRIMOIRES);
            this.savedHand = p.getMainHandItem().copy();
            p.level().getChunk(61, 61);
            this.site = new Vec3(980.5, p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 980, 980), 980.5);
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(p.level(), this.site.x, this.site.y, this.site.z, Set.of(), 0.0F, 0.0F, true);
            ItemStack hand = ItemStack.EMPTY;
            if (this.playerOnly) {
               hand = new ItemStack(Items.CROSSBOW);
               hand.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.ARROW))));
            }

            p.setItemInHand(InteractionHand.MAIN_HAND, hand);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("yuno"));
            return null;
         });
         this.active = true;
         CloverTaskCamera.setQaAllowFirstPerson(true);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.fov().set(35);
         if (!this.hidden) {
            mc.gui.hud.toggle();
         }

         NeoForge.EVENT_BUS.addListener(Post.class, this.timer);
      });
      s.waitFor(
         "received_wearer",
         WORLD,
         0.0F,
         20.0F,
         mc -> mc.player.position().distanceTo(this.site) < 1.0
            && !mc.player.isSpectator()
            && CloverPlayerGrimoire.is(mc.player, "yuno")
            && !BattleMode.on()
            && (
               !this.playerOnly
                  || mc.player.getMainHandItem().is(Items.CROSSBOW)
                     && !((ChargedProjectiles)mc.player.getMainHandItem().getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY)).isEmpty()
            )
      );
      s.action("wearer_camera", WORLD, 0.0F, (mc, a) -> {
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      });
      this.close(s, true);
      if (this.playerOnly) {
         s.action("restore_player", WORLD, 0.0F, (mc, a) -> this.restore(mc));
         s.done(WORLD, 0.0F);
      } else {
         s.action("native_bandit", WORLD, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
            p.level().getServer().tickRateManager().setFrozen(false);
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(p.level(), this.site.x - 3.0, this.site.y, this.site.z + 3.0, Set.of(), 0.0F, 0.0F, true);
            this.spawn(p, this.site);
            return null;
         }));
         s.waitFor("observer_tracked", WORLD, 0.0F, 15.0F, mc -> mc.player.isSpectator() && mc.level.getEntity(this.actors.getFirst().getId()) != null);
         s.action("native_bandit_context", WORLD, 0.0F, (mc, a) -> this.lens(mc, this.site.add(-1.8, 1.6, 2.0), this.site.add(0.0, 1.0, 0.0)));
         this.close(s, false);
         s.action("crowd", WORLD, 0.0F, (mc, a) -> {
            mc.options.fov().set(75);
            this.lens(mc, this.site.add(0.0, 4.0, -2.0), this.site.add(0.0, 1.0, 22.0));
            HageQa.onServer(mc, p -> {
               p.level().getServer().tickRateManager().setFrozen(false);
               this.actors.forEach(Entity::discard);
               this.actors.clear();

               for (int i = 0; i < 100; i++) {
                  this.spawn(p, this.site.add((i % 10 - 4.5) * 1.45, i / 10 * 0.2, 13.0 + i / 10 * 1.45));
               }

               return null;
            });
         });
         s.waitFor("all_calm_books", WORLD, 0.3F, 30.0F, mc -> NpcBooks.counts().closed() == 100 && NpcBooks.counts().animated() == 0);

         for (boolean old : List.of(true, false)) {
            String name = "book_outline_crowd_" + (old ? "before" : "after");
            s.action(name + "_set", WORLD, 0.0F, (mc, a) -> CharacterOutline.auditBookBaseline(old));
            s.action(name + "_start", WORLD, 0.4F, (mc, a) -> {
               this.draws = CharacterOutline.bookDepthDraws();
               this.indices = CharacterOutline.bookDepthIndices();
               this.passes = CharacterRenderer.stats().outlinePasses();
               this.previous = 0L;
               this.frames.clear();
               this.times.clear();
               this.sampling = true;
            });
            s.waitFor(name + "_sample", WORLD, 0.0F, 30.0F, mc -> this.frames.size() >= 40);
            s.action(
               name + "_measure",
               WORLD,
               0.0F,
               (mc, a) -> {
                  this.sampling = false;
                  NpcBooks.Counts c = NpcBooks.counts();
                  long count = CharacterOutline.bookDepthDraws() - this.draws;
                  long vertices = CharacterOutline.bookDepthIndices() - this.indices;
                  long outlines = CharacterRenderer.stats().outlinePasses() - this.passes;
                  boolean replay = old ? count == 0L : count == outlines && vertices == count * c.vertices() * 6L / 4L;
                  HageQa.result(
                     a,
                     name,
                     c.closed() == 100 && c.animated() == 0 && c.batches() == 1 && outlines >= 30L && replay,
                     String.format(
                        Locale.ROOT,
                        "closed=%d colourBatches=%d vertices=%d isolatedDraws=%d replayedIndices=%d outlineFrames=%d frameMedianMs=%.3f frameP95Ms=%.3f encodeMedianMs=%.3f",
                        c.closed(),
                        c.batches(),
                        c.vertices(),
                        count,
                        vertices,
                        outlines,
                        ms(this.frames, 0.5),
                        ms(this.frames, 0.95),
                        ms(this.times, 0.5)
                     )
                  );
               }
            );
            s.capture(name, WORLD, 0.0F);
         }

         s.action("restore", WORLD, 0.0F, (mc, a) -> this.restore(mc));
         s.done(WORLD, 0.0F);
      }
   }

   private void close(ClientAudit.Script s, boolean player) {
      String name = "book_outline_" + (this.playerOnly ? "player_raised" : (player ? "player" : "bandit"));
      s.waitFor(name + "_equipped", WORLD, 0.7F, 20.0F, mc -> this.cover(mc, player) != null);
      s.action(
         name + "_freeze",
         WORLD,
         0.0F,
         (mc, a) -> {
            NpcBooks.CoverFrame board = this.cover(mc, player);
            if (board == null) {
               throw new IllegalStateException(
                  "No rendered closed cover. Bound="
                     + CloverPlayerGrimoire.equipped(mc.player)
                     + " camera="
                     + mc.options.getCameraType()
                     + " subject="
                     + mc.getCameraEntity()
                     + " at="
                     + mc.player.position()
                     + " site="
                     + this.site
                     + " battle="
                     + BattleMode.on()
                     + " closedDraw="
                     + CloverBookFloatRenderer.auditHipStatus(mc.player.getId())
               );
            } else {
               HageQa.onServer(mc, p -> {
                  p.level().getServer().tickRateManager().setFrozen(true);
                  return null;
               });
               this.lens(mc, board.center().add(board.normal().scale(1.13)).add(0.0, 0.16, 0.0), board.center());
            }
         }
      );

      for (String filter : List.of("reference", "before", "after")) {
         String frame = name + "_" + filter;
         boolean line = !filter.equals("reference");
         boolean fixed = filter.equals("after");
         s.action(frame + "_set", WORLD, 0.0F, (mc, a) -> {
            CharacterRenderMode.set(line ? CharacterRenderMode.FULL_OUTLINE : CharacterRenderMode.FULL);
            CharacterOutline.auditBookBaseline(!fixed);
            this.draws = CharacterOutline.bookDepthDraws();
            this.passes = CharacterRenderer.stats().outlinePasses();
         });
         s.waitFor(
            frame + "_draw",
            WORLD,
            0.25F,
            12.0F,
            mc -> this.cover(mc, player) != null
               && mc.gameRenderer.mainCamera().position().distanceTo(this.eye) < 0.08
               && (!line || CharacterRenderer.stats().outlinePasses() - this.passes >= 2L)
               && (!fixed || CharacterOutline.bookDepthDraws() - this.draws >= 2L)
         );
         s.action(
            frame + "_check",
            WORLD,
            0.0F,
            (mc, a) -> {
               NpcBooks.CoverFrame cover = this.cover(mc, player);
               HageQa.result(
                  a,
                  frame + "_depth",
                  CharacterOutline.bookDepthDraws() > this.draws == fixed && CharacterRenderer.stats().outlinePasses() > this.passes == line,
                  "eye="
                     + this.eye
                     + " cover="
                     + cover.center()
                     + " normal="
                     + cover.normal()
                     + " bookDraws="
                     + (CharacterOutline.bookDepthDraws() - this.draws)
                     + " outlinePasses="
                     + (CharacterRenderer.stats().outlinePasses() - this.passes)
               );
            }
         );
         s.capture(frame, WORLD, 0.0F);
      }
   }

   private NpcBooks.CoverFrame cover(Minecraft mc, boolean player) {
      return player ? CloverBookFloatRenderer.auditHipFrame(mc.player.getId()) : NpcBooks.coverFrame(this.actors.getFirst().getId());
   }

   private void spawn(ServerPlayer p, Vec3 at) {
      CloverPerson mage = (CloverPerson)FighterKits.spawn(p.level(), "bandit", at, 0.0F);
      if (mage != null && FighterKits.attach(mage, "bandit", 5, null, "", null, false)) {
         mage.setBrain(null);
         mage.setNoAi(true);
         mage.setNoGravity(true);
         mage.setData(CloverAttachments.FIGHTER_STANCE, FighterStance.IDLE);
         this.actors.add(mage);
      } else {
         throw new IllegalStateException("Missing bandit kit");
      }
   }

   private void lens(Minecraft mc, Vec3 pos, Vec3 focus) {
      this.eye = pos;
      ArmorStand stand = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      float[] aim = CloverAimMath.rotation(focus.subtract(this.eye));
      stand.snapTo(this.eye.x, this.eye.y - stand.getEyeHeight(), this.eye.z, aim[0], aim[1]);
      stand.setYHeadRot(aim[0]);
      mc.options.setCameraType(CameraType.FIRST_PERSON);
      mc.setCameraEntity(stand);
   }

   private static double ms(List<Long> samples, double q) {
      List<Long> sorted = samples.stream().sorted().toList();
      return sorted.get((int)((sorted.size() - 1) * q)).longValue() * 1.0E-6;
   }

   private void restore(Minecraft mc) throws Exception {
      if (this.active) {
         CharacterOutline.auditBookBaseline(false);
         CharacterRenderMode.set(this.mode);
         NeoForge.EVENT_BUS.unregister(this.timer);
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(this.camera);
         mc.options.fov().set(this.fov);
         CloverTaskCamera.setQaAllowFirstPerson(false);
         if (mc.gui.hud.isHidden() != this.hidden) {
            mc.gui.hud.toggle();
         }

         if (BattleMode.on() != this.battle) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            p.level().getServer().tickRateManager().setFrozen(false);
            this.actors.forEach(Entity::discard);
            this.actors.clear();
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.savedHand);
            p.setGameMode(this.gameMode);
            p.teleportTo(p.level(), this.origin.x, this.origin.y, this.origin.z, Set.of(), this.yaw, this.pitch, true);
            return null;
         });
         this.active = false;
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.active) {
         try {
            this.restore(mc);
         } catch (Exception var3) {
            throw new IllegalStateException("Book outline cleanup", var3);
         }
      }
   }
}
