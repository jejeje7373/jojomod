package com.blockclover.client.npc;

import com.blockclover.client.combat.WitchPresentation;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverEntities;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientNpcs {
   private ClientNpcs() {
   }

   public static void register(IEventBus modBus) {
      WitchPresentation.register(modBus);
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof CloverPerson person && person.level().isClientSide()) {
            PersonMotion.tickFootsteps(person);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof CloverPerson person && event.getLevel().isClientSide()) {
            PersonMotion.forget(person);
         }
      });
      modBus.addListener(
         event -> {
            event.registerEntityRenderer((EntityType)CloverNpcs.PERSON.get(), PersonRenderer::new);
            event.registerEntityRenderer(CloverEntities.MIMOSA_PLANT.get(), NoopRenderer::new);
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.BOAR.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.BOAR.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.BOBCAT.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.BOBCAT.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.WOLF.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.WOLF.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.DEER.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.DEER.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.RIDGE_HOUND.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.RIDGE_HOUND.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.MANA_MOTH.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.MANA_MOTH.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.INKBOUND_SCRIBE.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.INKBOUND_SCRIBE.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.RUNE_HUSK.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.RUNE_HUSK.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.CHAIN_WARDEN.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.CHAIN_WARDEN.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.KILN_GOLEM.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.KILN_GOLEM.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.CINDER_MOTH.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.CINDER_MOTH.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.KILN_MOTHER.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.KILN_MOTHER.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.TOLL_SENTINEL.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.TOLL_SENTINEL.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.ECHO_BAT.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.ECHO_BAT.get())
            );
            event.registerEntityRenderer(
               (EntityType)CloverNpcs.BELL_COLOSSUS.get(), context -> new BeastRenderer(context, (EntityType<CloverBeast>)CloverNpcs.BELL_COLOSSUS.get())
            );
         }
      );
      modBus.addListener(event -> event.registerEntityModifier(PersonRenderer.class, PersonRenderer::modify));
   }
}
