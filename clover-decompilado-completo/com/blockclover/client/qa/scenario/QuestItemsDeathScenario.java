package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestItems;
import com.blockclover.quest.site.Errands;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class QuestItemsDeathScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final List<ItemStack> originalInventory = new ArrayList<>();
   private GameType originalMode;
   private boolean originalKeep;
   private boolean originalImmediate;
   private Vec3 deathAt;
   private int[] atDeath;

   @Override
   public String description() {
      return "Quest items survive death with keepInventory off; keepInventory on keeps all once; new-world default";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action("prepare", GAME, 0.5F, (mc, log) -> HageQa.onServer(mc, p -> {
         for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            this.originalInventory.add(p.getInventory().getItem(i).copy());
         }

         this.originalMode = p.gameMode.getGameModeForPlayer();
         this.originalKeep = (Boolean)p.level().getGameRules().get(GameRules.KEEP_INVENTORY);
         this.originalImmediate = (Boolean)p.level().getGameRules().get(GameRules.IMMEDIATE_RESPAWN);
         p.level().getGameRules().set(GameRules.IMMEDIATE_RESPAWN, false, p.level().getServer());
         p.setGameMode(GameType.SURVIVAL);
         return null;
      }));
      this.round(script, false);
      this.round(script, true);
      script.action("restore", GAME, 0.3F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.clearGround(p);
         p.level().getGameRules().set(GameRules.KEEP_INVENTORY, this.originalKeep, p.level().getServer());
         p.level().getGameRules().set(GameRules.IMMEDIATE_RESPAWN, this.originalImmediate, p.level().getServer());
         p.getInventory().clearContent();

         for (int i = 0; i < this.originalInventory.size(); i++) {
            p.getInventory().setItem(i, this.originalInventory.get(i));
         }

         p.setGameMode(this.originalMode);
         log.log("restored keepInventory=" + this.originalKeep + " mode=" + this.originalMode);
         return null;
      }));
      script.action("leave_world", GAME, 0.3F, (mc, log) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action("open_create_world", ANY, 1.0F, (mc, log) -> CreateWorldScreen.openFresh(mc, () -> mc.gui.setScreen(new TitleScreen())));
      script.waitFor("create_world_open", ANY, 0.0F, 60.0F, mc -> mc.gui.screen() instanceof CreateWorldScreen);
      script.action("editor_default", CreateWorldScreen.class, 0.5F, (mc, log) -> {
         boolean keep = (Boolean)((CreateWorldScreen)mc.gui.screen()).getUiState().getGameRules().get(GameRules.KEEP_INVENTORY);
         HageQa.result(log, "create_world_keep_inventory_default_on", keep, "keepInventory=" + keep);
         mc.gui.setScreen(new TitleScreen());
      });
      script.done(ANY, 0.5F);
   }

   private void round(ClientAudit.Script script, boolean keep) {
      String tag = keep ? "keep_on" : "keep_off";
      script.action("stage_" + tag, GAME, 0.5F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.clearGround(p);
         p.level().getGameRules().set(GameRules.KEEP_INVENTORY, keep, p.level().getServer());
         p.getInventory().clearContent();
         p.getInventory().add(new ItemStack(pelt(), 2));
         p.getInventory().add(new ItemStack(Items.BREAD, 3));
         this.deathAt = p.position();
         return null;
      }));
      script.waitFor(
         "die_" + tag,
         ANY,
         0.0F,
         20.0F,
         mc -> {
            try {
               return HageQa.onServer(
                  mc,
                  p -> {
                     if (p.isAlive()) {
                        p.kill(p.level());
                        this.atDeath = new int[]{
                           this.ground(p, pelt()),
                           this.ground(p, Items.BREAD),
                           p.level().getEntitiesOfClass(ItemEntity.class, this.around(), e -> e.getItem().is(QuestItems.TAG)).size()
                        };
                        this.clearGround(p);
                     }

                     return !p.isAlive();
                  }
               );
            } catch (Exception var3x) {
               throw new IllegalStateException(var3x);
            }
         }
      );
      script.action("respawn_" + tag, DeathScreen.class, 1.2F, (mc, log) -> {
         log.log(tag + " on the ground at death: pelts=" + this.atDeath[0] + " bread=" + this.atDeath[1] + " questStacks=" + this.atDeath[2]);
         mc.player.respawn();
      });
      script.waitFor("back_" + tag, GAME, 0.5F, 30.0F, mc -> mc.player != null && mc.player.isAlive() && !(mc.gui.screen() instanceof DeathScreen));
      script.action(
         "check_" + tag,
         GAME,
         1.0F,
         (mc, log) -> {
            int[] counts = HageQa.onServer(
               mc,
               p -> new int[]{
                  p.getInventory().countItem(pelt()),
                  p.getInventory().countItem(Items.BREAD),
                  this.atDeath[0] + this.atDeath[2],
                  this.atDeath[1],
                  ((List)p.getData(CloverQuests.DEATH_KEPT)).size()
               }
            );
            String detail = "pelts held="
               + counts[0]
               + " bread held="
               + counts[1]
               + " pelts on ground at death="
               + counts[2]
               + " bread on ground at death="
               + counts[3]
               + " stash="
               + counts[4];
            HageQa.result(log, tag + "_quest_item_back_once", counts[0] == 2 && counts[2] == 0 && counts[4] == 0, detail);
            HageQa.result(log, tag + "_ordinary_item", keep ? counts[1] == 3 && counts[3] == 0 : counts[1] == 0 && counts[3] == 3, detail);
         }
      );
   }

   private static Item pelt() {
      return Errands.item("wolf_pelt");
   }

   private AABB around() {
      return new AABB(this.deathAt, this.deathAt).inflate(16.0);
   }

   private int ground(ServerPlayer p, Item item) {
      return p.level().getEntitiesOfClass(ItemEntity.class, this.around(), e -> e.getItem().is(item)).stream().mapToInt(e -> e.getItem().getCount()).sum();
   }

   private void clearGround(ServerPlayer p) {
      if (this.deathAt != null) {
         p.level().getEntitiesOfClass(ItemEntity.class, this.around(), e -> true).forEach(Entity::discard);
      }
   }
}
