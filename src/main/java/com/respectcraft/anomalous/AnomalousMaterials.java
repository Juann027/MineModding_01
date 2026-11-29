package com.respectcraft.anomalous;

import com.respectcraft.RespectCraft;
import java.util.EnumMap;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Progressao dos equipamentos Anomalous (Etapa 4.15.6). Ferramentas: cada material Anomalous vale um degrau vanilla
 * acima (Madeira = Pedra, Pedra = Ferro, Ferro = Diamante, Diamante = Netherite: durabilidade, velocidade, dano e nivel
 * de extracao pela tag {@code incorrect_for_*_tool} do degrau equivalente). Ouro e Netherite seguem o
 * {@code progression-spec.json} do dono (recomendacoes). Armaduras: Couro = Malha, Malha = Ferro, Ferro = Diamante,
 * Diamante = Netherite; Ouro = defesa/durabilidade do Ferro com o encantamento alto do ouro; Netherite = Netherite com
 * ~20% mais durabilidade, resistencia 4,0 e 0,15 de repulsao; Casco = casco vanilla com mais durabilidade. Nada disto
 * mexe nos enums/itens vanilla. Valores conferidos no {@code SelfTest}.
 */
public final class AnomalousMaterials {
    private AnomalousMaterials() {}

    /** Tier proprio (record simples; reparo por um item Anomalous). */
    public record AnomalousTier(String name, int uses, float speed, float attackDamageBonus, int enchantmentValue,
                                TagKey<Block> incorrectBlocksForDrops, Supplier<? extends ItemLike> repair) implements Tier {
        @Override public int getUses() { return uses; }
        @Override public float getSpeed() { return speed; }
        @Override public float getAttackDamageBonus() { return attackDamageBonus; }
        @Override public TagKey<Block> getIncorrectBlocksForDrops() { return incorrectBlocksForDrops; }
        @Override public int getEnchantmentValue() { return enchantmentValue; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.of(repair.get()); }
    }

    // Degrau vanilla equivalente: STONE (131, 4, 1, 5) / IRON (250, 6, 2, 14) / DIAMOND (1561, 8, 3, 10) / NETHERITE (2031, 9, 4, 15).
    public static final AnomalousTier WOODEN = new AnomalousTier("wooden", 131, 4.0F, 1.0F, 5,
            BlockTags.INCORRECT_FOR_STONE_TOOL, () -> AnomalousBlocks.OAK_PLANKS.get());
    public static final AnomalousTier STONE = new AnomalousTier("stone", 250, 6.0F, 2.0F, 14,
            BlockTags.INCORRECT_FOR_IRON_TOOL, () -> AnomalousBlocks.COBBLESTONE.get());
    public static final AnomalousTier IRON = new AnomalousTier("iron", 1561, 8.0F, 3.0F, 10,
            BlockTags.INCORRECT_FOR_DIAMOND_TOOL, () -> AnomalousItems.IRON_INGOT.get());
    public static final AnomalousTier DIAMOND = new AnomalousTier("diamond", 2031, 9.0F, 4.0F, 15,
            BlockTags.INCORRECT_FOR_NETHERITE_TOOL, () -> AnomalousItems.DIAMOND.get());
    /** progression-spec: ramo rapido e fragil, mais forte que o ouro vanilla. */
    public static final AnomalousTier GOLDEN = new AnomalousTier("golden", 128, 14.0F, 1.0F, 24,
            BlockTags.INCORRECT_FOR_IRON_TOOL, () -> AnomalousItems.GOLD_INGOT.get());
    /** progression-spec: acima do netherite vanilla, resistente a fogo. */
    public static final AnomalousTier NETHERITE = new AnomalousTier("netherite", 2539, 11.0F, 5.0F, 17,
            BlockTags.INCORRECT_FOR_NETHERITE_TOOL, () -> AnomalousItems.NETHERITE_INGOT.get());

    public static final List<AnomalousTier> TIERS = List.of(WOODEN, STONE, IRON, GOLDEN, DIAMOND, NETHERITE);

    /** Base de dano e velocidade de ataque por ferramenta: a do degrau vanilla equivalente (o machado e a enxada variam). */
    public record ToolStats(float damage, float speed) {}

    public static ToolStats sword(AnomalousTier t) { return new ToolStats(3, -2.4F); }
    public static ToolStats shovel(AnomalousTier t) { return new ToolStats(1.5F, -3.0F); }
    public static ToolStats pickaxe(AnomalousTier t) { return new ToolStats(1.0F, -2.8F); }

    public static ToolStats axe(AnomalousTier t) {
        if (t == WOODEN) return new ToolStats(7.0F, -3.2F);   // machado de pedra
        if (t == STONE) return new ToolStats(6.0F, -3.1F);    // de ferro
        if (t == GOLDEN) return new ToolStats(6.0F, -3.0F);   // de ouro
        return new ToolStats(5.0F, -3.0F);                    // de diamante / netherite
    }

    public static ToolStats hoe(AnomalousTier t) {
        if (t == WOODEN) return new ToolStats(-1.0F, -2.0F);  // enxada de pedra
        if (t == STONE) return new ToolStats(-2.0F, -1.0F);   // de ferro
        if (t == IRON) return new ToolStats(-3.0F, 0.0F);     // de diamante
        if (t == GOLDEN) return new ToolStats(0.0F, -3.0F);   // de ouro
        return new ToolStats(-4.0F, 0.0F);                    // de netherite
    }

    // ================================================================================================ armaduras

    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, RespectCraft.MOD_ID);

    /** Parametros de um material (para o registro e para o SelfTest). */
    public record ArmorSpec(String name, int boots, int legs, int chest, int helmet, int body, int durabilityFactor,
                            int enchantment, Holder<SoundEvent> sound, float toughness, float knockback, boolean dyeable) {}

    public static final ArmorSpec LEATHER_SPEC = new ArmorSpec("anomalous_leather", 1, 4, 5, 2, 4, 15, 12,
            SoundEvents.ARMOR_EQUIP_LEATHER, 0, 0, true);                                   // = malha
    public static final ArmorSpec CHAINMAIL_SPEC = new ArmorSpec("anomalous_chainmail", 2, 5, 6, 2, 5, 15, 9,
            SoundEvents.ARMOR_EQUIP_CHAIN, 0, 0, false);                                    // = ferro
    public static final ArmorSpec IRON_SPEC = new ArmorSpec("anomalous_iron", 3, 6, 8, 3, 11, 33, 10,
            SoundEvents.ARMOR_EQUIP_IRON, 2.0F, 0, false);                                  // = diamante
    public static final ArmorSpec GOLD_SPEC = new ArmorSpec("anomalous_gold", 2, 5, 6, 2, 5, 15, 25,
            SoundEvents.ARMOR_EQUIP_GOLD, 0, 0, false);                                     // defesa do ferro, encanto do ouro
    public static final ArmorSpec DIAMOND_SPEC = new ArmorSpec("anomalous_diamond", 3, 6, 8, 3, 11, 37, 15,
            SoundEvents.ARMOR_EQUIP_DIAMOND, 3.0F, 0.1F, false);                            // = netherite
    public static final ArmorSpec NETHERITE_SPEC = new ArmorSpec("anomalous_netherite", 3, 6, 8, 3, 11, 44, 15,
            SoundEvents.ARMOR_EQUIP_NETHERITE, 4.0F, 0.15F, false);                         // netherite +20%
    public static final ArmorSpec TURTLE_SPEC = new ArmorSpec("anomalous_turtle", 2, 5, 6, 2, 5, 33, 9,
            SoundEvents.ARMOR_EQUIP_TURTLE, 0, 0, false);                                   // casco vanilla com mais durabilidade

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> LEATHER_ARMOR = armor(LEATHER_SPEC, () -> Items.LEATHER);
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> CHAINMAIL_ARMOR = armor(CHAINMAIL_SPEC, () -> AnomalousItems.IRON_INGOT.get());
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> IRON_ARMOR = armor(IRON_SPEC, () -> AnomalousItems.IRON_INGOT.get());
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> GOLD_ARMOR = armor(GOLD_SPEC, () -> AnomalousItems.GOLD_INGOT.get());
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> DIAMOND_ARMOR = armor(DIAMOND_SPEC, () -> AnomalousItems.DIAMOND.get());
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> NETHERITE_ARMOR = armor(NETHERITE_SPEC, () -> AnomalousItems.NETHERITE_INGOT.get());
    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> TURTLE_ARMOR = armor(TURTLE_SPEC, () -> Items.TURTLE_SCUTE);

    private static DeferredHolder<ArmorMaterial, ArmorMaterial> armor(ArmorSpec s, Supplier<? extends ItemLike> repair) {
        return ARMOR_MATERIALS.register(s.name(), () -> {
            EnumMap<ArmorItem.Type, Integer> defense = new EnumMap<>(ArmorItem.Type.class);
            defense.put(ArmorItem.Type.BOOTS, s.boots());
            defense.put(ArmorItem.Type.LEGGINGS, s.legs());
            defense.put(ArmorItem.Type.CHESTPLATE, s.chest());
            defense.put(ArmorItem.Type.HELMET, s.helmet());
            defense.put(ArmorItem.Type.BODY, s.body());
            // Camadas: respectcraft:textures/models/armor/<nome>_layer_1|2.png (+ _overlay no couro tingivel).
            List<ArmorMaterial.Layer> layers = s.dyeable()
                    ? List.of(new ArmorMaterial.Layer(RespectCraft.id(s.name()), "", true),
                            new ArmorMaterial.Layer(RespectCraft.id(s.name()), "_overlay", false))
                    : List.of(new ArmorMaterial.Layer(RespectCraft.id(s.name())));
            return new ArmorMaterial(defense, s.enchantment(), s.sound(), () -> Ingredient.of(repair.get()), layers,
                    s.toughness(), s.knockback());
        });
    }
}
