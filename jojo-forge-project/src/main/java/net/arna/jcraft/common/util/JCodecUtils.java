package net.arna.jcraft.common.util;

import com.google.common.base.Suppliers;
import com.google.common.collect.BiMap;
import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonParseException;
import com.mojang.datafixers.Products.P1;
import com.mojang.datafixers.Products.P10;
import com.mojang.datafixers.Products.P11;
import com.mojang.datafixers.Products.P12;
import com.mojang.datafixers.Products.P13;
import com.mojang.datafixers.Products.P14;
import com.mojang.datafixers.Products.P15;
import com.mojang.datafixers.Products.P16;
import com.mojang.datafixers.Products.P2;
import com.mojang.datafixers.Products.P3;
import com.mojang.datafixers.Products.P4;
import com.mojang.datafixers.Products.P5;
import com.mojang.datafixers.Products.P6;
import com.mojang.datafixers.Products.P7;
import com.mojang.datafixers.Products.P8;
import com.mojang.datafixers.Products.P9;
import com.mojang.datafixers.kinds.K1;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.architectury.registry.registries.RegistrySupplier;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.effect.MobEffectInstance;

public class JCodecUtils {
   public static final Codec<MobEffectInstance> MOB_EFFECT_INSTANCE_CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
               BuiltInRegistries.MOB_EFFECT.byNameCodec().fieldOf("effect").forGetter(MobEffectInstance::getEffect),
               Codec.INT.fieldOf("duration").forGetter(MobEffectInstance::getDuration),
               Codec.INT.fieldOf("amplifier").forGetter(MobEffectInstance::getAmplifier),
               Codec.BOOL.optionalFieldOf("ambient", false).forGetter(MobEffectInstance::isAmbient),
               Codec.BOOL.optionalFieldOf("visible", true).forGetter(MobEffectInstance::isVisible),
               Codec.BOOL.optionalFieldOf("show_icon", true).forGetter(MobEffectInstance::showIcon)
            )
            .apply(instance, MobEffectInstance::new)
   );
   public static final Codec<Supplier<SoundEvent>> SOUND_EVENT_SUPPLIER_CODEC = ResourceLocation.CODEC
      .xmap(
         loc -> () -> (SoundEvent)BuiltInRegistries.SOUND_EVENT.get(loc),
         s -> s instanceof RegistrySupplier<SoundEvent> rs ? rs.getId() : BuiltInRegistries.SOUND_EVENT.getKey((SoundEvent)s.get())
      );
   public static final Codec<ItemPredicate> ITEM_PREDICATE_CODEC = ExtraCodecs.JSON.comapFlatMap(input -> {
      try {
         return DataResult.success(ItemPredicate.fromJson(input));
      } catch (JsonParseException var2) {
         return DataResult.error(() -> "Failed to parse item predicate: " + var2.getMessage());
      }
   }, ItemPredicate::serializeToJson);

   public static <E extends Enum<?>> Codec<E> createEnumCodec(Class<E> enumClass) {
      Map<String, E> constants = Stream.of(enumClass.getEnumConstants()).collect(ImmutableMap.toImmutableMap(Enum::name, e -> e));
      return Codec.STRING.comapFlatMap(DataResult.partialGet(constants::get, () -> "Unknown enum constant: "), Enum::name);
   }

   public static <O, T> Function<O, Optional<T>> optional(Function<O, T> f, T defaultValue) {
      return o -> {
         T result = f.apply(o);
         return Objects.equals(result, defaultValue) ? Optional.empty() : Optional.ofNullable(result);
      };
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(
      P1<F, T1> p1, P8<F, T2, T3, T4, T5, T6, T7, T8, T9> p2
   ) {
      return new P9(p1.t1(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7(), p2.t8());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(
      P2<F, T1, T2> p1, P7<F, T3, T4, T5, T6, T7, T8, T9> p2
   ) {
      return new P9(p1.t1(), p1.t2(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(
      P2<F, T1, T2> p1, P8<F, T3, T4, T5, T6, T7, T8, T9, T10> p2
   ) {
      return new P10(p1.t1(), p1.t2(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7(), p2.t8());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(
      P3<F, T1, T2, T3> p1, P6<F, T4, T5, T6, T7, T8, T9> p2
   ) {
      return new P9(p1.t1(), p1.t2(), p1.t3(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(
      P3<F, T1, T2, T3> p1, P7<F, T4, T5, T6, T7, T8, T9, T10> p2
   ) {
      return new P10(p1.t1(), p1.t2(), p1.t3(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(
      P3<F, T1, T2, T3> p1, P8<F, T4, T5, T6, T7, T8, T9, T10, T11> p2
   ) {
      return new P11(p1.t1(), p1.t2(), p1.t3(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7(), p2.t8());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(
      P4<F, T1, T2, T3, T4> p1, P5<F, T5, T6, T7, T8, T9> p2
   ) {
      return new P9(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(
      P4<F, T1, T2, T3, T4> p1, P6<F, T5, T6, T7, T8, T9, T10> p2
   ) {
      return new P10(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(
      P4<F, T1, T2, T3, T4> p1, P7<F, T5, T6, T7, T8, T9, T10, T11> p2
   ) {
      return new P11(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> and(
      P4<F, T1, T2, T3, T4> p1, P8<F, T5, T6, T7, T8, T9, T10, T11, T12> p2
   ) {
      return new P12(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7(), p2.t8());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(
      P5<F, T1, T2, T3, T4, T5> p1, P4<F, T6, T7, T8, T9> p2
   ) {
      return new P9(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p2.t1(), p2.t2(), p2.t3(), p2.t4());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(
      P5<F, T1, T2, T3, T4, T5> p1, P5<F, T6, T7, T8, T9, T10> p2
   ) {
      return new P10(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(
      P5<F, T1, T2, T3, T4, T5> p1, P6<F, T6, T7, T8, T9, T10, T11> p2
   ) {
      return new P11(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> and(
      P5<F, T1, T2, T3, T4, T5> p1, P7<F, T6, T7, T8, T9, T10, T11, T12> p2
   ) {
      return new P12(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> P13<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> and(
      P5<F, T1, T2, T3, T4, T5> p1, P8<F, T6, T7, T8, T9, T10, T11, T12, T13> p2
   ) {
      return new P13(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7(), p2.t8());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(
      P6<F, T1, T2, T3, T4, T5, T6> p1, P3<F, T7, T8, T9> p2
   ) {
      return new P9(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p2.t1(), p2.t2(), p2.t3());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(
      P6<F, T1, T2, T3, T4, T5, T6> p1, P4<F, T7, T8, T9, T10> p2
   ) {
      return new P10(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p2.t1(), p2.t2(), p2.t3(), p2.t4());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(
      P6<F, T1, T2, T3, T4, T5, T6> p1, P5<F, T7, T8, T9, T10, T11> p2
   ) {
      return new P11(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> and(
      P6<F, T1, T2, T3, T4, T5, T6> p1, P6<F, T7, T8, T9, T10, T11, T12> p2
   ) {
      return new P12(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> P13<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> and(
      P6<F, T1, T2, T3, T4, T5, T6> p1, P7<F, T7, T8, T9, T10, T11, T12, T13> p2
   ) {
      return new P13(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> P14<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> and(
      P6<F, T1, T2, T3, T4, T5, T6> p1, P8<F, T7, T8, T9, T10, T11, T12, T13, T14> p2
   ) {
      return new P14(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7(), p2.t8());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(
      P7<F, T1, T2, T3, T4, T5, T6, T7> p1, P2<F, T8, T9> p2
   ) {
      return new P9(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p2.t1(), p2.t2());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(
      P7<F, T1, T2, T3, T4, T5, T6, T7> p1, P3<F, T8, T9, T10> p2
   ) {
      return new P10(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p2.t1(), p2.t2(), p2.t3());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(
      P7<F, T1, T2, T3, T4, T5, T6, T7> p1, P4<F, T8, T9, T10, T11> p2
   ) {
      return new P11(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p2.t1(), p2.t2(), p2.t3(), p2.t4());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> and(
      P7<F, T1, T2, T3, T4, T5, T6, T7> p1, P5<F, T8, T9, T10, T11, T12> p2
   ) {
      return new P12(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> P13<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> and(
      P7<F, T1, T2, T3, T4, T5, T6, T7> p1, P6<F, T8, T9, T10, T11, T12, T13> p2
   ) {
      return new P13(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> P14<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> and(
      P7<F, T1, T2, T3, T4, T5, T6, T7> p1, P7<F, T8, T9, T10, T11, T12, T13, T14> p2
   ) {
      return new P14(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> P15<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> and(
      P7<F, T1, T2, T3, T4, T5, T6, T7> p1, P8<F, T8, T9, T10, T11, T12, T13, T14, T15> p2
   ) {
      return new P15(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7(), p2.t8());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9> P9<F, T1, T2, T3, T4, T5, T6, T7, T8, T9> and(
      P8<F, T1, T2, T3, T4, T5, T6, T7, T8> p1, P1<F, T9> p2
   ) {
      return new P9(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p1.t8(), p2.t1());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> P10<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> and(
      P8<F, T1, T2, T3, T4, T5, T6, T7, T8> p1, P2<F, T9, T10> p2
   ) {
      return new P10(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p1.t8(), p2.t1(), p2.t2());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> P11<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> and(
      P8<F, T1, T2, T3, T4, T5, T6, T7, T8> p1, P3<F, T9, T10, T11> p2
   ) {
      return new P11(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p1.t8(), p2.t1(), p2.t2(), p2.t3());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> P12<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> and(
      P8<F, T1, T2, T3, T4, T5, T6, T7, T8> p1, P4<F, T9, T10, T11, T12> p2
   ) {
      return new P12(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p1.t8(), p2.t1(), p2.t2(), p2.t3(), p2.t4());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> P13<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> and(
      P8<F, T1, T2, T3, T4, T5, T6, T7, T8> p1, P5<F, T9, T10, T11, T12, T13> p2
   ) {
      return new P13(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p1.t8(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> P14<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> and(
      P8<F, T1, T2, T3, T4, T5, T6, T7, T8> p1, P6<F, T9, T10, T11, T12, T13, T14> p2
   ) {
      return new P14(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p1.t8(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> P15<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> and(
      P8<F, T1, T2, T3, T4, T5, T6, T7, T8> p1, P7<F, T9, T10, T11, T12, T13, T14, T15> p2
   ) {
      return new P15(p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p1.t8(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7());
   }

   public static <F extends K1, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> P16<F, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> and(
      P8<F, T1, T2, T3, T4, T5, T6, T7, T8> p1, P8<F, T9, T10, T11, T12, T13, T14, T15, T16> p2
   ) {
      return new P16(
         p1.t1(), p1.t2(), p1.t3(), p1.t4(), p1.t5(), p1.t6(), p1.t7(), p1.t8(), p2.t1(), p2.t2(), p2.t3(), p2.t4(), p2.t5(), p2.t6(), p2.t7(), p2.t8()
      );
   }

   public static <A> Codec<A> recursive(String name, Function<Codec<A>, Codec<A>> function) {
      return new JCodecUtils.RecursiveCodec<>(name, function);
   }

   public static <K, V> Codec<V> codecFromMap(Codec<K> keyCodec, BiMap<K, V> map) {
      return keyCodec.flatXmap(
         key -> map.containsKey(key) ? DataResult.success(map.get(key)) : DataResult.error(() -> "Unknown key: " + key),
         value -> map.inverse().containsKey(value) ? DataResult.success(map.inverse().get(value)) : DataResult.error(() -> "Unknown value: " + value)
      );
   }

   private static class RecursiveCodec<T> implements Codec<T> {
      private final String name;
      private final Supplier<Codec<T>> wrapped;

      private RecursiveCodec(String name, Function<Codec<T>, Codec<T>> wrapped) {
         this.name = name;
         this.wrapped = Suppliers.memoize(() -> wrapped.apply(this));
      }

      public <S> DataResult<Pair<T, S>> decode(DynamicOps<S> ops, S input) {
         return this.wrapped.get().decode(ops, input);
      }

      public <S> DataResult<S> encode(T input, DynamicOps<S> ops, S prefix) {
         return this.wrapped.get().encode(input, ops, prefix);
      }

      @Override
      public String toString() {
         return "RecursiveCodec[" + this.name + "]";
      }
   }
}
