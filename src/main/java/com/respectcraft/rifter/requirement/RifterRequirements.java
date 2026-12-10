package com.respectcraft.rifter.requirement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.respectcraft.registry.ModAttachments;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Built-in requirement types of the Dimension Rifter (registered once by {@link #bootstrap()}). */
public final class RifterRequirements {
    private RifterRequirements() {}

    private static boolean booted;

    public static synchronized void bootstrap() {
        if (booted) return;
        booted = true;
        RifterRequirement.register("item", ItemReq.CODEC);
        RifterRequirement.register("item_tag", TagReq.CODEC);
        RifterRequirement.register("advancement", AdvancementReq.CODEC);
        RifterRequirement.register("quest", QuestReq.CODEC);
        RifterRequirement.register("relic", RelicReq.CODEC);
        RifterRequirement.register("boss_defeat", BossDefeatReq.CODEC);
        RifterRequirement.register("all", AllReq.CODEC);
        RifterRequirement.register("any", AnyReq.CODEC);
        RifterRequirement.register("code", CodeReq.CODEC);
    }

    static int countMatching(Inventory inventory, Predicate<ItemStack> matcher) {
        int n = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack s = inventory.getItem(i);
            if (!s.isEmpty() && matcher.test(s)) n += s.getCount();
        }
        return n;
    }

    static Component consumeSuffix(RifterRequirement.Consume consume) {
        return Component.translatable("rifter.requirement.consume." + consume.name().toLowerCase(java.util.Locale.ROOT));
    }

    static RifterRequirement.Check itemCheck(RifterRequirement.Context ctx, Predicate<ItemStack> matcher, int count,
                                              RifterRequirement.Consume consume, Component label) {
        boolean paid = consume == RifterRequirement.Consume.ON_UNLOCK && ctx.unlocked();
        if (paid) {
            return RifterRequirement.Check.of(true, Component.translatable("rifter.requirement.paid", count, label));
        }
        int have = countMatching(ctx.player().getInventory(), matcher);
        boolean met = have >= count;
        Component text = Component.translatable("rifter.requirement.item", count, label, consumeSuffix(consume));
        List<RifterRequirement.Cost> costs = consume == RifterRequirement.Consume.NEVER ? List.of()
                : List.of(new RifterRequirement.Cost(matcher, count, consume, label));
        return new RifterRequirement.Check(met, true, List.of(new RifterRequirement.Line(text, met, true)), costs);
    }

    /** {@code {"type":"item","item":"respectcraft:dimensional_key","count":1,"consume":"never"}} */
    public record ItemReq(Item item, int count, RifterRequirement.Consume consume) implements RifterRequirement {
        public static final MapCodec<ItemReq> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(ItemReq::item),
                Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(ItemReq::count),
                Consume.CODEC.optionalFieldOf("consume", Consume.NEVER).forGetter(ItemReq::consume)
        ).apply(i, ItemReq::new));

        @Override public String type() { return "item"; }
        @Override public MapCodec<? extends RifterRequirement> codec() { return CODEC; }

        @Override
        public Check check(Context ctx) {
            return itemCheck(ctx, s -> s.is(item), count, consume, item.getDescription());
        }
    }

    /** {@code {"type":"item_tag","tag":"c:gems/amethyst","count":2,"consume":"on_travel"}} */
    public record TagReq(TagKey<Item> tag, int count, RifterRequirement.Consume consume) implements RifterRequirement {
        public static final MapCodec<TagReq> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                TagKey.codec(Registries.ITEM).fieldOf("tag").forGetter(TagReq::tag),
                Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(TagReq::count),
                Consume.CODEC.optionalFieldOf("consume", Consume.NEVER).forGetter(TagReq::consume)
        ).apply(i, TagReq::new));

        @Override public String type() { return "item_tag"; }
        @Override public MapCodec<? extends RifterRequirement> codec() { return CODEC; }

        @Override
        public Check check(Context ctx) {
            return itemCheck(ctx, s -> s.is(tag), count, consume, Component.literal("#" + tag.location()));
        }
    }

    /** {@code {"type":"advancement","id":"minecraft:story/enter_the_nether"}} */
    public record AdvancementReq(ResourceLocation id) implements RifterRequirement {
        public static final MapCodec<AdvancementReq> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(AdvancementReq::id)).apply(i, AdvancementReq::new));

        @Override public String type() { return "advancement"; }
        @Override public MapCodec<? extends RifterRequirement> codec() { return CODEC; }

        @Override
        public Check check(Context ctx) {
            var server = ctx.player().getServer();
            AdvancementHolder holder = server == null ? null : server.getAdvancements().get(id);
            if (holder == null) return Check.unavailable(Component.translatable("rifter.requirement.advancement.missing", id.toString()));
            boolean done = ctx.player().getAdvancements().getOrStartProgress(holder).isDone();
            Component name = holder.value().display().map(d -> d.getTitle()).orElse(Component.literal(id.toString()));
            return Check.of(done, Component.translatable("rifter.requirement.advancement", name));
        }
    }

    /** {@code {"type":"quest","id":"respectcraft:journey/beyond_the_unknown"}}: completed or claimed. */
    public record QuestReq(ResourceLocation id) implements RifterRequirement {
        public static final MapCodec<QuestReq> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(QuestReq::id)).apply(i, QuestReq::new));

        @Override public String type() { return "quest"; }
        @Override public MapCodec<? extends RifterRequirement> codec() { return CODEC; }

        @Override
        public Check check(Context ctx) {
            var state = ctx.player().getData(ModAttachments.QUESTS).state(id);
            boolean done = state == com.respectcraft.quest.QuestState.COMPLETED || state == com.respectcraft.quest.QuestState.CLAIMED;
            return Check.of(done, Component.translatable("rifter.requirement.quest", id.toString()));
        }
    }

    /** {@code {"type":"relic","id":"respectcraft:dev/stride_band","equipped":false}}: owns (or has equipped) a relic. */
    public record RelicReq(ResourceLocation id, boolean equipped) implements RifterRequirement {
        public static final MapCodec<RelicReq> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(RelicReq::id),
                Codec.BOOL.optionalFieldOf("equipped", false).forGetter(RelicReq::equipped)
        ).apply(i, RelicReq::new));

        @Override public String type() { return "relic"; }
        @Override public MapCodec<? extends RifterRequirement> codec() { return CODEC; }

        @Override
        public Check check(Context ctx) {
            boolean has = false;
            for (var e : com.respectcraft.relic.RelicService.equipped(ctx.player())) {
                if (e.def() != null && id.equals(e.def().id())) { has = true; break; }
            }
            if (!has && !equipped) {
                for (ItemStack s : com.respectcraft.relic.RelicService.get(ctx.player()).storage()) {
                    var def = com.respectcraft.relic.RelicItems.definition(s);
                    if (def != null && id.equals(def.id())) { has = true; break; }
                }
            }
            return Check.of(has, Component.translatable(equipped ? "rifter.requirement.relic.equipped" : "rifter.requirement.relic",
                    id.toString()));
        }
    }

    /**
     * {@code {"type":"boss_defeat","entity":"minecraft:wither"}}: reserved. The Core keeps no per-player boss defeat
     * record yet (Stage 4.18.0 removed the counter; bosses are a future system), so this always reports unavailable
     * instead of guessing.
     */
    public record BossDefeatReq(ResourceLocation entity) implements RifterRequirement {
        public static final MapCodec<BossDefeatReq> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.fieldOf("entity").forGetter(BossDefeatReq::entity)).apply(i, BossDefeatReq::new));

        @Override public String type() { return "boss_defeat"; }
        @Override public MapCodec<? extends RifterRequirement> codec() { return CODEC; }

        @Override
        public Check check(Context ctx) {
            return Check.unavailable(Component.translatable("rifter.requirement.boss_defeat", entity.toString()));
        }
    }

    /**
     * {@code {"type":"code"}} (Phase 2): met once the player has entered this destination's code at a Rifter. Lets data
     * express "code only", "code AND item" ({@code [code, item]}) and "code OR item" ({@code any[code, item]}) with the same
     * rules as every other requirement. Discovery stays separate: a destination may be public and still need its code.
     */
    public record CodeReq() implements RifterRequirement {
        public static final MapCodec<CodeReq> CODEC = MapCodec.unit(CodeReq::new);

        @Override public String type() { return "code"; }
        @Override public MapCodec<? extends RifterRequirement> codec() { return CODEC; }

        @Override
        public Check check(Context ctx) {
            return Check.of(ctx.coded(), Component.translatable("rifter.requirement.code"));
        }
    }

    /** {@code {"type":"all","requirements":[...]}} */
    public record AllReq(List<RifterRequirement> requirements) implements RifterRequirement {
        public static final MapCodec<AllReq> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RifterRequirement.CODEC.listOf().fieldOf("requirements").forGetter(AllReq::requirements)).apply(i, AllReq::new));

        @Override public String type() { return "all"; }
        @Override public MapCodec<? extends RifterRequirement> codec() { return CODEC; }
        @Override public Check check(Context ctx) { return RifterRequirement.all(requirements, ctx); }
    }

    /** {@code {"type":"any","requirements":[...]}}: the first branch that is met supplies the costs. */
    public record AnyReq(List<RifterRequirement> requirements) implements RifterRequirement {
        public static final MapCodec<AnyReq> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RifterRequirement.CODEC.listOf().fieldOf("requirements").forGetter(AnyReq::requirements)).apply(i, AnyReq::new));

        @Override public String type() { return "any"; }
        @Override public MapCodec<? extends RifterRequirement> codec() { return CODEC; }

        @Override
        public Check check(Context ctx) {
            List<Line> lines = new ArrayList<>();
            Check chosen = null;
            boolean anyAvailable = false;
            for (RifterRequirement r : requirements) {
                Check c = r.check(ctx);
                anyAvailable |= c.available();
                if (chosen == null && c.met()) chosen = c;
                lines.addAll(c.lines());
            }
            List<Line> shown = new ArrayList<>();
            shown.add(new Line(Component.translatable("rifter.requirement.any"), chosen != null, anyAvailable));
            shown.addAll(lines);
            return new Check(chosen != null, anyAvailable, shown, chosen == null ? List.of() : chosen.costs());
        }
    }
}
