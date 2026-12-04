package com.respectcraft.registry;

import com.respectcraft.RespectCraft;
import com.respectcraft.needs.ChamberPotItem;
import com.respectcraft.needs.ConsumableItem;
import com.respectcraft.needs.NeedEffectDef;
import com.respectcraft.needs.NeedEffects;
import java.util.List;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RespectCraft.MOD_ID);
    // Etapa 4.9: agua-vivas do Inverted Realm.
    public static final DeferredItem<DeferredSpawnEggItem> AGUA_VIVA_SPAWN_EGG = ITEMS.register("agua_viva_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.AGUA_VIVA, 0x5B2A9E, 0xFF5FA2, new Item.Properties()));
    public static final DeferredItem<DeferredSpawnEggItem> AGUA_VIVA_FILHOTE_SPAWN_EGG = ITEMS.register(
            "agua_viva_filhote_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.AGUA_VIVA_FILHOTE, 0xB38CFF, 0xFF8AB8, new Item.Properties()));
    // Etapa 4.13.1: morango (sem spawn natural; ovo e /summon).
    public static final DeferredItem<DeferredSpawnEggItem> STRAWBERRY_SPAWN_EGG = ITEMS.register("strawberry_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.STRAWBERRY, 0xD8232F, 0x3F9A2E, new Item.Properties()));

    // Etapa 4.14: item unico de todas as reliquias (a copia vive no Data Component respectcraft:relic).
    public static final DeferredItem<com.respectcraft.relic.RelicItem> RELIC = ITEMS.register("relic",
            () -> new com.respectcraft.relic.RelicItem(new Item.Properties().stacksTo(1).fireResistant()
                    .rarity(net.minecraft.world.item.Rarity.UNCOMMON)));

    // Consumiveis das necessidades (efeitos em NeedEffects; unidades: 100 = 1%).
    public static final DeferredItem<ConsumableItem> AGUA_DE_COCO = drink("agua_de_coco", NeedEffects.AGUA_DE_COCO);
    public static final DeferredItem<ConsumableItem> CAFEZINHO = drink("cafezinho", NeedEffects.CAFEZINHO);
    public static final DeferredItem<ConsumableItem> GUARANA = drink("guarana", NeedEffects.GUARANA);
    public static final DeferredItem<ConsumableItem> PAO_DE_QUEIJO = food("pao_de_queijo", NeedEffects.PAO_DE_QUEIJO,
            new FoodProperties.Builder().nutrition(4).saturationModifier(0.5F).build());
    public static final DeferredItem<ConsumableItem> COXINHA = food("coxinha", NeedEffects.COXINHA,
            new FoodProperties.Builder().nutrition(6).saturationModifier(0.6F).build());
    public static final DeferredItem<ConsumableItem> BRIGADEIRO = food("brigadeiro", NeedEffects.BRIGADEIRO,
            new FoodProperties.Builder().nutrition(2).saturationModifier(0.2F).alwaysEdible().fast().build());
    public static final DeferredItem<ChamberPotItem> PENICO = ITEMS.register("penico",
            () -> new ChamberPotItem(new Item.Properties().durability(64)));

    // Etapa 3.1: consumiveis ficticios das necessidades.
    public static final DeferredItem<ConsumableItem> LAXANTE_INDUSTRIAL = pill("laxante_industrial", NeedEffects.LAXANTE_INDUSTRIAL);
    public static final DeferredItem<ConsumableItem> ANTIDIARREICO = pill("antidiarreico", NeedEffects.ANTIDIARREICO);
    public static final DeferredItem<ConsumableItem> CAFE_EXTRAFORTE = drink("cafe_extraforte", NeedEffects.CAFE_EXTRAFORTE);
    public static final DeferredItem<ConsumableItem> CHA_DIURETICO = drink("cha_diuretico", NeedEffects.CHA_DIURETICO);
    public static final DeferredItem<ConsumableItem> CHA_CALMANTE = drink("cha_calmante", NeedEffects.CHA_CALMANTE);
    public static final DeferredItem<ConsumableItem> AFRODISIACO_MISTERIOSO = drink("afrodisiaco_misterioso", NeedEffects.AFRODISIACO_MISTERIOSO);
    public static final DeferredItem<ConsumableItem> PILULA_AZUL = pill("pilula_azul", NeedEffects.PILULA_AZUL);
    public static final DeferredItem<ConsumableItem> ENERGETICO_DO_TIGRINHO = drink("energetico_do_tigrinho", NeedEffects.ENERGETICO_DO_TIGRINHO);

    public static List<DeferredItem<? extends Item>> consumables() {
        return List.of(AGUA_DE_COCO, CAFEZINHO, GUARANA, PAO_DE_QUEIJO, COXINHA, BRIGADEIRO, PENICO,
                LAXANTE_INDUSTRIAL, ANTIDIARREICO, CAFE_EXTRAFORTE, CHA_DIURETICO, CHA_CALMANTE,
                AFRODISIACO_MISTERIOSO, PILULA_AZUL, ENERGETICO_DO_TIGRINHO);
    }

    private static DeferredItem<ConsumableItem> drink(String name, NeedEffectDef effect) {
        return ITEMS.register(name, () -> new ConsumableItem(new Item.Properties().stacksTo(16), effect, ConsumableItem.Kind.DRINK));
    }

    private static DeferredItem<ConsumableItem> pill(String name, NeedEffectDef effect) {
        return ITEMS.register(name, () -> new ConsumableItem(new Item.Properties().stacksTo(16), effect, ConsumableItem.Kind.PILL));
    }

    private static DeferredItem<ConsumableItem> food(String name, NeedEffectDef effect, FoodProperties food) {
        return ITEMS.register(name, () -> new ConsumableItem(new Item.Properties().food(food), effect, ConsumableItem.Kind.FOOD));
    }

    private ModItems() {}

    public static void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(AGUA_VIVA_SPAWN_EGG);
            event.accept(AGUA_VIVA_FILHOTE_SPAWN_EGG);
            event.accept(STRAWBERRY_SPAWN_EGG);
        }
        if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) {
            for (DeferredItem<? extends Item> item : consumables()) event.accept(item);
        }
    }
}
