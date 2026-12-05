package com.respectcraft.registry;

import com.respectcraft.RespectCraft;
import com.respectcraft.consumable.ConsumableEffect;
import com.respectcraft.consumable.ConsumableEffects;
import com.respectcraft.consumable.ConsumableItem;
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

    /**
     * Etapa 4.16.2: os seis consumiveis da Etapa 3 (so mexiam na Emocao, inertes desde a 4.16.1) sairam do registro.
     * Pilhas salvas em mundos antigos (inventarios, baus, entidades) sao lidas como o item vanilla equivalente pelo
     * alias do registro, em vez de sumir: comidas viram comida vanilla e bebidas viram garrafa de vidro. Nao reutilize
     * os ids.
     */
    public static final java.util.Map<String, String> RETIRED_ITEM_ALIASES = java.util.Map.of(
            "agua_de_coco", "glass_bottle",
            "cafezinho", "glass_bottle",
            "guarana", "glass_bottle",
            "pao_de_queijo", "bread",
            "coxinha", "baked_potato",
            "brigadeiro", "cookie");

    static {
        RETIRED_ITEM_ALIASES.forEach((from, to) -> ITEMS.addAlias(RespectCraft.id(from), net.minecraft.resources.ResourceLocation.withDefaultNamespace(to)));
    }

    // Etapa 3.1: consumiveis ficticios com buffs/debuffs vanilla.
    public static final DeferredItem<ConsumableItem> CAFE_EXTRAFORTE = drink("cafe_extraforte", ConsumableEffects.CAFE_EXTRAFORTE);
    public static final DeferredItem<ConsumableItem> CHA_CALMANTE = drink("cha_calmante", ConsumableEffects.CHA_CALMANTE);
    public static final DeferredItem<ConsumableItem> ENERGETICO_DO_TIGRINHO = drink("energetico_do_tigrinho", ConsumableEffects.ENERGETICO_DO_TIGRINHO);

    public static List<DeferredItem<? extends Item>> consumables() {
        return List.of(CAFE_EXTRAFORTE, CHA_CALMANTE, ENERGETICO_DO_TIGRINHO);
    }

    private static DeferredItem<ConsumableItem> drink(String name, ConsumableEffect effect) {
        return ITEMS.register(name, () -> new ConsumableItem(new Item.Properties().stacksTo(16), effect, ConsumableItem.Kind.DRINK));
    }

    private static DeferredItem<ConsumableItem> food(String name, ConsumableEffect effect, FoodProperties food) {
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
