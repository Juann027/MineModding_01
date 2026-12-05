#!/usr/bin/env python3
"""Gera os dados da expansao Anomalous do Time Warp (Etapa 4.15.6).

Fonte de verdade: a tabela ANOMALOUS (aqui), o asset-manifest.json do dono (texturas) e os dados vanilla do proprio
jar de cliente 1.21.1 (blockstates, modelos, loot tables, receitas e tags), lidos do cache do Gradle. Para cada bloco
ou item Anomalous o vanilla equivalente e copiado com os nomes trocados (minecraft:X -> respectcraft:anomalous_X) e
as texturas trocadas pelas do manifesto. Nada de imagem e escrito: so JSON.

Saidas (todas marcadas no manifesto tools/anomalous/generated.json, para --check):
  assets/respectcraft/blockstates/anomalous_*.json, models/block/anomalous/*.json, models/item/anomalous_*.json
  assets/minecraft/atlases/{chests,beds}.json (texturas do bau/cama Anomalous no atlas vanilla)
  data/respectcraft/loot_table/blocks/anomalous_*.json, data/respectcraft/recipe/anomalous/*.json
  data/{minecraft,c,neoforge}/tags/... (so entradas Anomalous, replace=false), data/neoforge/data_maps/item/furnace_fuels.json
  lang: chaves do en_us.fragment.json + extras, mescladas no en_us.json (sem tocar nas outras chaves)

Uso: python3 tools/anomalous/make_content.py [--check] [--client-jar caminho]
"""
import argparse
import glob
import hashlib
import json
import os
import re
import sys
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RES = os.path.join(ROOT, "src", "main", "resources")
HERE = os.path.dirname(os.path.abspath(__file__))
MANIFEST = os.path.join(RES, "assets", "respectcraft", "anomalous", "asset-manifest.json")
FRAGMENT = os.path.join(HERE, "en_us.fragment.json")
GENERATED = os.path.join(HERE, "generated.json")
NS = "respectcraft"

# ---------------------------------------------------------------------------------------------------- conteudo
# nome Anomalous -> bloco vanilla equivalente (blocos registrados em AnomalousBlocks / AnomalousFluids)
BLOCKS = {n: n for n in """
dirt grass_block farmland stone cobblestone mossy_cobblestone sand gravel clay sandstone bedrock obsidian ice
coal_ore iron_ore copper_ore gold_ore redstone_ore lapis_ore diamond_ore emerald_ore coal_block iron_block copper_block
gold_block redstone_block lapis_block diamond_block emerald_block netherite_block oak_log oak_wood oak_planks oak_leaves
oak_sapling oak_stairs oak_slab oak_fence oak_fence_gate oak_door oak_trapdoor oak_button oak_pressure_plate ladder
oak_sign oak_wall_sign stone_bricks bricks cobblestone_stairs cobblestone_slab cobblestone_wall mossy_cobblestone_stairs
mossy_cobblestone_slab mossy_cobblestone_wall stone_stairs stone_slab stone_brick_stairs stone_brick_slab
stone_brick_wall brick_stairs brick_slab brick_wall sandstone_stairs sandstone_slab sandstone_wall glass glass_pane
red_wool iron_door iron_trapdoor crafting_table furnace chest red_bed torch wall_torch short_grass tall_grass dandelion
poppy sugar_cane cactus dead_bush brown_mushroom red_mushroom lily_pad wheat water
""".split()}
BLOCKS["snow"] = "snow_block"

# itens que nao sao itens de bloco (nome Anomalous -> item vanilla)
PLAIN_ITEMS = {n: n for n in """
coal charcoal raw_iron raw_copper raw_gold iron_ingot copper_ingot gold_ingot netherite_ingot redstone lapis_lazuli
diamond emerald stick flint string clay_ball brick sugar paper book bowl wheat_seeds wheat apple bread clock bucket
water_bucket shears flint_and_steel fishing_rod bow arrow oak_boat turtle_helmet
""".split()}
for tier in ("wooden", "stone", "iron", "golden", "diamond", "netherite"):
    for tool in ("sword", "shovel", "pickaxe", "axe", "hoe"):
        PLAIN_ITEMS[f"{tier}_{tool}"] = f"{tier}_{tool}"
for mat in ("leather", "chainmail", "iron", "golden", "diamond", "netherite"):
    for piece in ("helmet", "chestplate", "leggings", "boots"):
        PLAIN_ITEMS[f"{mat}_{piece}"] = f"{mat}_{piece}"

# blocos sem item proprio (o item e outro, como no vanilla)
NO_ITEM = {"oak_wall_sign", "wall_torch", "wheat", "water"}
# itens de bloco: todo bloco com item
BLOCK_ITEMS = {n: v for n, v in BLOCKS.items() if n not in NO_ITEM}
ITEMS = dict(BLOCK_ITEMS)
ITEMS.update(PLAIN_ITEMS)

CUTOUT = {"glass", "glass_pane", "oak_door", "iron_door", "oak_trapdoor", "iron_trapdoor", "ladder", "torch", "wall_torch",
          "oak_sapling", "short_grass", "tall_grass", "dandelion", "poppy", "sugar_cane", "dead_bush", "brown_mushroom",
          "red_mushroom", "wheat", "lily_pad", "cactus"}
CUTOUT_MIPPED = {"oak_leaves"}
TRANSLUCENT = {"ice"}

# tags de ingrediente vanilla -> itens Anomalous (receitas)
TAG_INGREDIENTS = {
    "minecraft:planks": ["oak_planks"],
    "minecraft:logs": ["oak_log", "oak_wood"],
    "minecraft:logs_that_burn": ["oak_log", "oak_wood"],
    "minecraft:oak_logs": ["oak_log", "oak_wood"],
    "minecraft:wooden_slabs": ["oak_slab"],
    "minecraft:coals": ["coal", "charcoal"],
    "minecraft:stone_tool_materials": ["cobblestone"],
    "minecraft:stone_crafting_materials": ["cobblestone"],
    "minecraft:smelts_to_glass": ["sand"],
    "minecraft:sand": ["sand"],
    "minecraft:wool": ["red_wool"],
}
# itens vanilla sem par Anomalous que podem ficar nas receitas (nao existem no Time Warp)
VANILLA_OK = {"minecraft:leather", "minecraft:feather", "minecraft:turtle_scute"}

# loot: so o proprio bloco (o vanilla daria itens sem par Anomalous)
LOOT_SELF = {"snow"}
# lang extra (o fragmento do dono nao tem)
EXTRA_LANG = {
    "block.respectcraft.anomalous_wall_torch": "Anomalous Wall Torch",
    "item.respectcraft.anomalous_pocket_watch": "Anomalous Pocket Watch",
    "item.respectcraft.anomalous_pocket_watch.tooltip": "Hold use to slip between times.",
    "pack.respectcraft.anomalous_textures": "RespectCraft Anomalous Textures",
    "pack.respectcraft.anomalous_textures.description": "Built locally from your installed Programmer Art",
    "message.respectcraft.time_warp.charge_cancelled": "The watch snaps shut.",
}


def die(msg):
    print("ERROR:", msg)
    sys.exit(1)


def find_client_jar(arg):
    if arg:
        return arg
    cands = glob.glob(os.path.expanduser("~/.gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"))
    cands += glob.glob(os.path.join(ROOT, "build", "moddev", "artifacts", "neoforge-*-client-extra*.jar"))
    if not cands:
        die("client jar 1.21.1 not found (run ./gradlew compileJava once or pass --client-jar)")
    return cands[0]


class Vanilla:
    def __init__(self, path):
        self.z = zipfile.ZipFile(path)
        self.names = set(self.z.namelist())

    def json(self, path):
        if path not in self.names:
            return None
        return json.loads(self.z.read(path))

    def ls(self, prefix):
        return [n for n in self.names if n.startswith(prefix) and n.endswith(".json")]


def strip(ref):
    return ref.split(":", 1)[1] if ":" in ref else ref


class Gen:
    def __init__(self, vanilla):
        self.v = vanilla
        self.out = {}          # caminho relativo a src/main/resources -> objeto json
        self.problems = []
        man = json.load(open(MANIFEST, encoding="utf-8-sig"))
        self.textures = set()
        for e in man:
            t = e["texture"].replace("assets/respectcraft/textures/", "").replace(".png", "")
            self.textures.add(t)
        self.block_models = {}  # nome vanilla do modelo -> nosso id

    # -------------------------------------------------------------------------------------------- texturas
    def tex(self, ref, ctx):
        if ref.startswith("#"):
            return ref
        path = strip(ref)
        kind, _, name = path.partition("/")
        if kind == "block":
            cand = f"block/time_warp/anomalous_{name}"
        elif kind == "item":
            cand = f"item/time_warp/anomalous_{name}"
        else:
            cand = None
        if cand in self.textures:
            return f"{NS}:{cand}"
        if kind == "item" and f"block/time_warp/anomalous_{name}" in self.textures:
            return f"{NS}:block/time_warp/anomalous_{name}"  # ex.: cana (o pacote so tem a do bloco)
        self.problems.append(f"{ctx}: no Anomalous texture for {ref}")
        return ref

    # -------------------------------------------------------------------------------------------- modelos
    def model_chain_textures(self, ref):
        """Texturas efetivas (filho sobrescreve pai) e o pai direto."""
        path = "assets/minecraft/models/" + strip(ref) + ".json"
        m = self.v.json(path)
        if m is None:
            return None, None, None
        textures = {}
        chain = []
        cur = m
        while cur is not None:
            chain.append(cur)
            p = cur.get("parent")
            if not p or p.startswith("builtin/"):
                break
            cur = self.v.json("assets/minecraft/models/" + strip(p) + ".json")
        for c in reversed(chain):
            textures.update(c.get("textures", {}))
        return m, textures, m.get("parent")

    def block_model(self, ref, block):
        """Copia um modelo de bloco vanilla com as texturas Anomalous; devolve o id do nosso."""
        name = strip(ref).split("/", 1)[1]
        if name in self.block_models:
            return self.block_models[name]
        m, textures, parent = self.model_chain_textures(ref)
        if m is None:
            self.problems.append(f"{block}: vanilla model {ref} missing")
            return ref
        ours = {}
        if parent:
            ours["parent"] = parent if ":" in parent else "minecraft:" + parent
        concrete = {k: v for k, v in textures.items() if not v.startswith("#")}
        if concrete:
            ours["textures"] = {k: self.tex(v, f"model {name}") for k, v in sorted(textures.items())}
        for k in ("elements", "display", "ambientocclusion", "gui_light"):
            if k in m:
                ours[k] = m[k]
        if block in CUTOUT:
            ours["render_type"] = "minecraft:cutout"
        elif block in CUTOUT_MIPPED:
            ours["render_type"] = "minecraft:cutout_mipped"
        elif block in TRANSLUCENT:
            ours["render_type"] = "minecraft:translucent"
        rid = f"{NS}:block/anomalous/{name}"
        self.block_models[name] = rid
        self.out[f"assets/{NS}/models/block/anomalous/{name}.json"] = ours
        return rid

    def remap_models(self, node, block):
        if isinstance(node, dict):
            return {k: (self.block_model(v, block) if k == "model" else self.remap_models(v, block)) for k, v in node.items()}
        if isinstance(node, list):
            return [self.remap_models(x, block) for x in node]
        return node

    def blockstates(self):
        for name, van in BLOCKS.items():
            if name == "grass_block":
                self.grass_block()
                continue
            bs = self.v.json(f"assets/minecraft/blockstates/{van}.json")
            if bs is None:
                self.problems.append(f"{name}: vanilla blockstate {van} missing")
                continue
            self.out[f"assets/{NS}/blockstates/anomalous_{name}.json"] = self.remap_models(bs, name)

    def grass_block(self):
        # Texturas ja coloridas e com a sobreposicao fundida (manifesto): cubo simples, sem tint e sem overlay.
        model = {"parent": "minecraft:block/cube_bottom_top", "textures": {
            "top": f"{NS}:block/time_warp/anomalous_grass_block_top",
            "side": f"{NS}:block/time_warp/anomalous_grass_block_side",
            "bottom": f"{NS}:block/time_warp/anomalous_dirt",
            "particle": f"{NS}:block/time_warp/anomalous_dirt"}}
        self.out[f"assets/{NS}/models/block/anomalous/grass_block.json"] = model
        self.block_models["grass_block"] = f"{NS}:block/anomalous/grass_block"
        m = f"{NS}:block/anomalous/grass_block"
        self.out[f"assets/{NS}/blockstates/anomalous_grass_block.json"] = {"variants": {
            "snowy=false": [{"model": m}, {"model": m, "y": 90}, {"model": m, "y": 180}, {"model": m, "y": 270}],
            "snowy=true": {"model": m}}}

    def item_models(self):
        for name, van in ITEMS.items():
            path = f"assets/{NS}/models/item/anomalous_{name}.json"
            if name == "bow":
                self.bow()
                continue
            if name == "fishing_rod":
                self.rod()
                continue
            if name == "clock":
                self.clock()
                continue
            m = self.v.json(f"assets/minecraft/models/item/{van}.json")
            if m is None:
                self.problems.append(f"item {name}: vanilla item model missing")
                continue
            self.out[path] = self.item_model(m, name)

    def item_model(self, m, name):
        ours = {}
        parent = m.get("parent")
        if parent:
            p = strip(parent)
            if p.startswith("block/"):
                block = name
                ours["parent"] = self.block_model(parent, block)
            else:
                ours["parent"] = parent if ":" in parent else "minecraft:" + parent
        if "textures" in m:
            ours["textures"] = {k: self.tex(v, f"item {name}") for k, v in m["textures"].items()}
        for k in ("display", "gui_light", "elements"):
            if k in m:
                ours[k] = m[k]
        return ours

    def gen_item(self, name, layer0, parent="minecraft:item/generated", extra=None):
        d = {"parent": parent, "textures": {"layer0": f"{NS}:item/time_warp/anomalous_{layer0}"}}
        if extra:
            d.update(extra)
        self.out[f"assets/{NS}/models/item/anomalous_{name}.json"] = d

    def bow(self):
        self.gen_item("bow", "bow", "minecraft:item/bow", {"overrides": [
            {"predicate": {"pulling": 1}, "model": f"{NS}:item/anomalous_bow_pulling_0"},
            {"predicate": {"pulling": 1, "pull": 0.65}, "model": f"{NS}:item/anomalous_bow_pulling_1"},
            {"predicate": {"pulling": 1, "pull": 0.9}, "model": f"{NS}:item/anomalous_bow_pulling_2"}]})
        for i in range(3):
            self.gen_item(f"bow_pulling_{i}", f"bow_pulling_{i}", f"minecraft:item/bow_pulling_{i}")

    def rod(self):
        self.gen_item("fishing_rod", "fishing_rod", "minecraft:item/handheld_rod", {"overrides": [
            {"predicate": {"cast": 1}, "model": f"{NS}:item/anomalous_fishing_rod_cast"}]})
        self.gen_item("fishing_rod_cast", "fishing_rod_cast", "minecraft:item/fishing_rod")

    def clock(self):
        # Os 64 quadros do relogio pelo predicado vanilla "time" (mesmos limites do clock.json vanilla).
        vm = self.v.json("assets/minecraft/models/item/clock.json")
        overrides = []
        for o in vm["overrides"]:
            frame = strip(o["model"]).split("/")[-1]
            target = "anomalous_clock" if frame == "clock" else "anomalous_" + frame
            overrides.append({"predicate": o["predicate"], "model": f"{NS}:item/{target}"})
        self.gen_item("clock", "clock_00", extra={"overrides": overrides})
        for i in range(1, 64):
            self.gen_item(f"clock_{i:02d}", f"clock_{i:02d}")

    def atlases(self):
        self.out["assets/minecraft/atlases/chests.json"] = {"sources": [
            {"type": "minecraft:single", "resource": f"{NS}:entity/time_warp/chest/anomalous_chest_{s}"}
            for s in ("normal", "normal_left", "normal_right")]}
        self.out["assets/minecraft/atlases/beds.json"] = {"sources": [
            {"type": "minecraft:single", "resource": f"{NS}:entity/time_warp/bed/anomalous_red_bed"}]}

    # -------------------------------------------------------------------------------------------- dados
    def item_id(self, ref):
        """minecraft:X -> respectcraft:anomalous_Y (ou None)."""
        if not ref.startswith("minecraft:"):
            return None
        v = ref[len("minecraft:"):]
        for name, van in ITEMS.items():
            if van == v:
                return f"{NS}:anomalous_{name}"
        return None

    def block_id(self, ref):
        if not ref.startswith("minecraft:"):
            return None
        v = ref[len("minecraft:"):]
        for name, van in BLOCKS.items():
            if van == v:
                return f"{NS}:anomalous_{name}"
        return None

    def remap_loot(self, node, ctx):
        if isinstance(node, dict):
            out = {}
            for k, val in node.items():
                if k == "name" and isinstance(val, str) and node.get("type") == "minecraft:item":
                    m = self.item_id(val)
                    if m is None and val not in VANILLA_OK:
                        self.problems.append(f"loot {ctx}: item {val} without Anomalous pair")
                    out[k] = m or val
                elif k == "block" and isinstance(val, str):
                    out[k] = self.block_id(val) or val
                elif k == "items" and val == "minecraft:shears":
                    out[k] = ["minecraft:shears", f"{NS}:anomalous_shears"]
                elif k == "random_sequence":
                    out[k] = f"{NS}:blocks/anomalous_{ctx}"
                else:
                    out[k] = self.remap_loot(val, ctx)
            return out
        if isinstance(node, list):
            return [self.remap_loot(x, ctx) for x in node]
        return node

    def loot(self):
        for name, van in BLOCKS.items():
            if name in ("water", "oak_wall_sign", "wall_torch"):
                continue
            if name in LOOT_SELF:
                self.out[f"data/{NS}/loot_table/blocks/anomalous_{name}.json"] = {"type": "minecraft:block", "pools": [{
                    "rolls": 1.0, "bonus_rolls": 0.0, "conditions": [{"condition": "minecraft:survives_explosion"}],
                    "entries": [{"type": "minecraft:item", "name": f"{NS}:anomalous_{name}"}]}],
                    "random_sequence": f"{NS}:blocks/anomalous_{name}"}
                continue
            lt = self.v.json(f"data/minecraft/loot_table/blocks/{van}.json")
            if lt is None:
                continue  # bedrock: sem drop, como no vanilla
            self.out[f"data/{NS}/loot_table/blocks/anomalous_{name}.json"] = self.remap_loot(lt, name)

    def ingredient(self, ing, ctx):
        if isinstance(ing, list):
            # Alternativas: fica o que tem par Anomalous (ex.: arenito/arenito talhado -> so o arenito).
            res = []
            for x in ing:
                r = self.ingredient(x, ctx)
                if r is not None:
                    res.extend(r if isinstance(r, list) else [r])
            uniq = [dict(t) for t in {json.dumps(x, sort_keys=True): x for x in res}.values()]
            if not uniq:
                return None
            return uniq[0] if len(uniq) == 1 else uniq
        if "item" in ing:
            m = self.item_id(ing["item"])
            if m:
                return {"item": m}
            if ing["item"] in VANILLA_OK:
                return dict(ing)
            return None
        if "tag" in ing:
            items = TAG_INGREDIENTS.get(ing["tag"])
            if not items:
                return None
            if len(items) == 1:
                return {"item": f"{NS}:anomalous_{items[0]}"}
            return [{"item": f"{NS}:anomalous_{i}"} for i in items]
        return None

    def recipes(self):
        used_tags = set()
        made = {}
        for path in sorted(self.v.ls("data/minecraft/recipe/")):
            r = self.v.json(path)
            fname = os.path.basename(path)[:-5]

            def walk(n):
                if isinstance(n, dict):
                    if "tag" in n:
                        used_tags.add(n["tag"])
                    for x in n.values():
                        walk(x)
                elif isinstance(n, list):
                    for x in n:
                        walk(x)
            walk({k: v for k, v in r.items() if k != "result"})
            res = r.get("result")
            if not isinstance(res, dict) or "id" not in res:
                continue
            out_id = self.item_id(res["id"])
            if out_id is None:
                continue
            t = r["type"]
            if t not in ("minecraft:crafting_shaped", "minecraft:crafting_shapeless", "minecraft:smelting",
                         "minecraft:blasting", "minecraft:smoking", "minecraft:campfire_cooking", "minecraft:stonecutting"):
                continue
            ours = json.loads(json.dumps(r))
            ok = True
            if "key" in ours:
                for k, ing in ours["key"].items():
                    m = self.ingredient(ing, fname)
                    if m is None:
                        ok = False
                    ours["key"][k] = m
            if "ingredients" in ours:
                new = []
                for ing in ours["ingredients"]:
                    m = self.ingredient(ing, fname)
                    if m is None:
                        ok = False
                    new.append(m)
                ours["ingredients"] = new
            if "ingredient" in ours:
                m = self.ingredient(ours["ingredient"], fname)
                if m is None:
                    ok = False
                ours["ingredient"] = m
            if not ok:
                continue
            ours["result"]["id"] = out_id
            if "group" in ours:
                ours["group"] = f"{NS}_anomalous_{ours['group']}"
            made[fname] = ours
        # Receitas sem par vanilla direto (decisoes da etapa, ver handoff).
        A = lambda n: {"item": f"{NS}:anomalous_{n}"}
        armor = {"helmet": ["XXX", "X X"], "chestplate": ["X X", "XXX", "XXX"], "leggings": ["XXX", "X X", "X X"], "boots": ["X X", "X X"]}
        for piece, pat in armor.items():
            # Malha: anel de ferro e linha alternados no desenho da peca (nao ha cota de malha craftavel no vanilla).
            mixed = [row.replace("X", "C") for row in pat]
            made[f"chainmail_{piece}"] = {"type": "minecraft:crafting_shaped", "category": "equipment",
                                          "key": {"C": [A("iron_ingot"), A("string")]}, "pattern": mixed,
                                          "result": {"count": 1, "id": f"{NS}:anomalous_chainmail_{piece}"}}
            made[f"netherite_{piece}"] = {"type": "minecraft:crafting_shaped", "category": "equipment",
                                          "key": {"X": A("netherite_ingot")}, "pattern": pat,
                                          "result": {"count": 1, "id": f"{NS}:anomalous_netherite_{piece}"}}
        tools = {"sword": [" X ", " X ", " # "], "shovel": [" X ", " # ", " # "], "pickaxe": ["XXX", " # ", " # "],
                 "axe": ["XX ", "X# ", " # "], "hoe": ["XX ", " # ", " # "]}
        for tool, pat in tools.items():
            made[f"netherite_{tool}"] = {"type": "minecraft:crafting_shaped", "category": "equipment",
                                         "key": {"X": A("netherite_ingot"), "#": A("stick")}, "pattern": pat,
                                         "result": {"count": 1, "id": f"{NS}:anomalous_netherite_{tool}"}}
        made["netherite_ingot"] = {"type": "minecraft:crafting_shapeless", "category": "misc",
                                   "ingredients": [A("diamond")] * 4 + [A("gold_ingot")] * 4,
                                   "result": {"count": 1, "id": f"{NS}:anomalous_netherite_ingot"}}
        made["netherite_ingot_from_netherite_block"] = {"type": "minecraft:crafting_shapeless", "category": "misc",
                                                         "ingredients": [A("netherite_block")],
                                                         "result": {"count": 9, "id": f"{NS}:anomalous_netherite_ingot"}}
        made["netherite_block"] = {"type": "minecraft:crafting_shaped", "category": "building", "key": {"#": A("netherite_ingot")},
                                   "pattern": ["###", "###", "###"], "result": {"count": 1, "id": f"{NS}:anomalous_netherite_block"}}
        # La: o Time Warp nao tem la branca nem corante; quatro linhas fazem a la vermelha classica.
        made["red_wool"] = {"type": "minecraft:crafting_shaped", "category": "building", "key": {"#": A("string")},
                            "pattern": ["##", "##"], "result": {"count": 1, "id": f"{NS}:anomalous_red_wool"}}
        made["snow"] = {"type": "minecraft:crafting_shaped", "category": "building", "key": {"#": A("ice")},
                        "pattern": ["##", "##"], "result": {"count": 4, "id": f"{NS}:anomalous_snow"}}
        # Relogio de bolso: no Overworld, antes da primeira viagem (relogio vanilla + 4 cacos de ametista).
        made["pocket_watch"] = {"type": "minecraft:crafting_shaped", "category": "equipment",
                                "key": {"A": {"item": "minecraft:amethyst_shard"}, "C": {"item": "minecraft:clock"}},
                                "pattern": [" A ", "ACA", " A "], "result": {"count": 1, "id": f"{NS}:anomalous_pocket_watch"}}
        for fname, r in made.items():
            self.out[f"data/{NS}/recipe/anomalous/{fname}.json"] = r
        self.recipe_tags = used_tags
        produced = {r["result"]["id"] for r in made.values()}
        for name in ITEMS:
            if f"{NS}:anomalous_{name}" not in produced and name not in ("bedrock", "farmland", "grass_block", "dirt", "sand",
                    "gravel", "clay", "obsidian", "ice", "short_grass", "tall_grass", "dandelion", "poppy", "sugar_cane",
                    "cactus", "dead_bush", "brown_mushroom", "red_mushroom", "lily_pad", "oak_sapling", "oak_log", "oak_leaves",
                    "apple", "wheat_seeds", "flint", "raw_iron", "raw_copper", "raw_gold", "coal", "redstone", "lapis_lazuli",
                    "diamond", "emerald", "string", "water_bucket", "turtle_helmet", "mossy_cobblestone", "cobblestone",
                    "clay_ball", "wheat") and not name.endswith("_ore"):
                self.problems.append(f"recipe: nothing makes anomalous_{name}")

    def tags(self):
        excluded_item = set(getattr(self, "recipe_tags", set())) | {"minecraft:trim_materials", "minecraft:beacon_payment_items"}
        for kind, table, ider in (("block", BLOCKS, self.block_id), ("item", ITEMS, self.item_id)):
            for path in sorted(self.v.ls(f"data/minecraft/tags/{kind}/")):
                tag = "minecraft:" + path[len(f"data/minecraft/tags/{kind}/"):-5]
                if kind == "item" and tag in excluded_item:
                    continue
                d = self.v.json(path)
                add = []
                for val in d.get("values", []):
                    if isinstance(val, dict):
                        val = val.get("id", "")
                    if val.startswith("#"):
                        continue
                    m = ider(val)
                    if m and m not in add:
                        add.append(m)
                if add:
                    self.out[path.replace("data/minecraft/", "data/minecraft/", 1)] = {"replace": False, "values": add}
        # Tags NeoForge/comuns que o vanilla nao tem.
        self.out["data/c/tags/item/tools/shear.json"] = {"replace": False, "values": [f"{NS}:anomalous_shears"]}
        self.out["data/c/tags/item/tools/fishing_rod.json"] = {"replace": False, "values": [f"{NS}:anomalous_fishing_rod"]}
        self.out["data/c/tags/item/tools/bow.json"] = {"replace": False, "values": [f"{NS}:anomalous_bow"]}
        self.out["data/neoforge/tags/item/enchanting_fuels.json"] = {"replace": False, "values": [f"{NS}:anomalous_lapis_lazuli"]}
        self.out["data/minecraft/tags/fluid/water.json"] = {"replace": False, "values": [
            f"{NS}:anomalous_water", f"{NS}:flowing_anomalous_water"]}
        # Blocos proprios do Time Warp (verificacao do /respectcraft warp check e da geracao).
        self.out[f"data/{NS}/tags/block/time_warp_native.json"] = {"replace": False, "values": sorted(
            f"{NS}:anomalous_{n}" for n in BLOCKS)}

    def fuels(self):
        burn = {"coal": 1600, "charcoal": 1600, "coal_block": 16000, "oak_planks": 300, "oak_log": 300, "oak_wood": 300,
                "oak_slab": 150, "stick": 100, "red_wool": 100, "oak_sapling": 100, "bowl": 100, "dead_bush": 100,
                "crafting_table": 300, "chest": 300, "ladder": 300, "bow": 300, "fishing_rod": 300, "oak_sign": 200,
                "oak_boat": 1200, "oak_stairs": 300, "oak_fence": 300, "oak_fence_gate": 300, "oak_door": 200,
                "oak_trapdoor": 300, "oak_button": 100, "oak_pressure_plate": 300}
        for t in ("sword", "shovel", "pickaxe", "axe", "hoe"):
            burn[f"wooden_{t}"] = 200
        self.out["data/neoforge/data_maps/item/furnace_fuels.json"] = {"replace": False, "values": {
            f"{NS}:anomalous_{k}": {"burn_time": v} for k, v in burn.items()}}

    # -------------------------------------------------------------------------------------------- worldgen
    def remap_world(self, node):
        """Estados/blocos/fluidos vanilla -> Anomalous (o que nao tem par fica; alvo sem par sai das listas de minerio)."""
        if isinstance(node, dict):
            out = {}
            for k, v in node.items():
                if k == "Name" and isinstance(v, str):
                    out[k] = self.block_id(v) or v
                elif k in ("blocks", "block") and isinstance(v, (str, list)):
                    vals = v if isinstance(v, list) else [v]
                    mapped = [self.block_id(x) or x for x in vals]
                    out[k] = mapped if isinstance(v, list) else mapped[0]
                elif k == "fluids" and isinstance(v, (str, list)):
                    fm = {"minecraft:water": f"{NS}:anomalous_water", "minecraft:flowing_water": f"{NS}:flowing_anomalous_water"}
                    vals = v if isinstance(v, list) else [v]
                    mapped = [fm.get(x, x) for x in vals]
                    out[k] = mapped if isinstance(v, list) else mapped[0]
                elif k == "targets" and isinstance(v, list):
                    # So na pedra Anomalous (nunca na pedra vanilla que alguem trouxer).
                    out[k] = [{"state": self.remap_world(t["state"]), "target": {"predicate_type": "minecraft:block_match",
                               "block": f"{NS}:anomalous_stone"}} for t in v if self.block_id(t["state"]["Name"])]
                else:
                    out[k] = self.remap_world(v)
            return out
        if isinstance(node, list):
            return [self.remap_world(x) for x in node]
        return node

    def configured(self, vanilla, ours=None):
        ours = ours or vanilla
        cf = self.v.json(f"data/minecraft/worldgen/configured_feature/{vanilla}.json")
        if cf is None:
            self.problems.append(f"worldgen: configured feature {vanilla} missing")
            return
        self.out[f"data/{NS}/worldgen/configured_feature/time_warp/{ours}.json"] = self.remap_world(cf)

    def placed(self, name, feature, placement):
        self.out[f"data/{NS}/worldgen/placed_feature/time_warp/{name}.json"] = {"feature": f"{NS}:time_warp/{feature}", "placement": placement}

    def worldgen(self):
        # Arvore classica (carvalho Anomalous: tronco, folhas e a terra sob o tronco).
        self.configured("oak", "anomalous_oak")
        for c in ("ore_coal", "ore_iron", "ore_copper_small", "ore_gold", "ore_redstone", "ore_lapis", "ore_diamond_buried",
                  "ore_emerald", "disk_sand", "disk_clay", "disk_gravel", "flower_default", "patch_grass", "patch_sugar_cane",
                  "patch_brown_mushroom", "patch_red_mushroom"):
            self.configured(c)
        uni = lambda lo, hi: {"type": "minecraft:height_range", "height": {"type": "minecraft:uniform",
                              "min_inclusive": {"absolute": lo}, "max_inclusive": {"absolute": hi}}}
        tri = lambda lo, hi: {"type": "minecraft:height_range", "height": {"type": "minecraft:trapezoid",
                              "min_inclusive": {"absolute": lo}, "max_inclusive": {"absolute": hi}}}
        sq, bio = {"type": "minecraft:in_square"}, {"type": "minecraft:biome"}
        # Minerios com a distribuicao das versoes antigas (mundo de 0 a 128), so no pedregulho/pedra Anomalous.
        for name, feat, count, h in (("ore_coal", "ore_coal", 20, uni(0, 127)), ("ore_iron", "ore_iron", 20, uni(0, 63)),
                                    ("ore_copper", "ore_copper_small", 8, uni(0, 95)), ("ore_gold", "ore_gold", 2, uni(0, 31)),
                                    ("ore_redstone", "ore_redstone", 8, uni(0, 15)), ("ore_diamond", "ore_diamond_buried", 1, uni(0, 15)),
                                    ("ore_lapis", "ore_lapis", 1, tri(0, 32)), ("ore_emerald", "ore_emerald", 3, uni(4, 31))):
            self.placed(name, feat, [{"type": "minecraft:count", "count": count}, sq, h, bio])
        water = {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:matching_fluids",
                 "fluids": f"{NS}:anomalous_water"}}
        for name, count in (("disk_sand", 3), ("disk_clay", 1), ("disk_gravel", 1)):
            self.placed(name, name, [{"type": "minecraft:count", "count": count}, sq,
                                     {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR_WG"}, water, bio])
        surf = {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"}
        self.placed("flower_default", "flower_default", [{"type": "minecraft:rarity_filter", "chance": 24}, sq, surf, bio])
        self.placed("patch_grass", "patch_grass", [{"type": "minecraft:noise_threshold_count", "above_noise": 10, "below_noise": 5,
                    "noise_level": -0.8}, sq, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, bio])
        self.placed("patch_sugar_cane", "patch_sugar_cane", [{"type": "minecraft:rarity_filter", "chance": 6}, sq, surf, bio])
        self.placed("patch_brown_mushroom", "patch_brown_mushroom", [{"type": "minecraft:rarity_filter", "chance": 256}, sq, surf, bio])
        self.placed("patch_red_mushroom", "patch_red_mushroom", [{"type": "minecraft:rarity_filter", "chance": 512}, sq, surf, bio])
        self.placed("trees", "anomalous_oak", [
            {"type": "minecraft:count", "count": {"type": "minecraft:weighted_list", "distribution": [
                {"weight": 7, "data": 0}, {"weight": 3, "data": 1}, {"weight": 1, "data": 2}]}},
            sq, {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
            {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, bio,
            {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:would_survive",
             "state": {"Name": f"{NS}:anomalous_oak_sapling", "Properties": {"stage": "0"}}}}])

    # -------------------------------------------------------------------------------------------- lang
    def lang(self):
        frag = json.load(open(FRAGMENT, encoding="utf-8-sig"))
        frag.update(EXTRA_LANG)
        self.lang_entries = frag
        for name in BLOCKS:
            if f"block.{NS}.anomalous_{name}" not in frag:
                self.problems.append(f"lang: block.{NS}.anomalous_{name} missing")
        for name in PLAIN_ITEMS:
            if f"item.{NS}.anomalous_{name}" not in frag:
                self.problems.append(f"lang: item.{NS}.anomalous_{name} missing")

    def check_java(self):
        """Os ids registrados em Java batem com a tabela daqui."""
        src = ""
        for f in ("AnomalousBlocks.java", "AnomalousItems.java", "AnomalousFluids.java"):
            src += open(os.path.join(ROOT, "src/main/java/com/respectcraft/anomalous", f), encoding="utf-8").read()
        java_blocks = set(re.findall(r'(?:reg|simple|ore|stairs|slab|wall)\("([a-z_]+)"', src.split("class AnomalousItems")[0]))
        java_blocks.add("water")
        for n in set(BLOCKS) ^ java_blocks:
            self.problems.append(f"java/blocks mismatch: {n}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true", help="only compare with the files on disk")
    ap.add_argument("--client-jar")
    a = ap.parse_args()
    g = Gen(Vanilla(find_client_jar(a.client_jar)))
    g.blockstates()
    g.item_models()
    g.atlases()
    g.loot()
    g.recipes()
    g.tags()
    g.fuels()
    g.worldgen()
    g.lang()
    g.check_java()
    if g.problems:
        for p in g.problems:
            print("PROBLEM:", p)
        die(f"{len(g.problems)} problem(s)")
    # Tags que ja existem no repositorio (de outros sistemas): mescla, tirando so as entradas Anomalous antigas.
    for p, o in g.out.items():
        fp = os.path.join(RES, p)
        if "/tags/" in p and os.path.exists(fp):
            cur = json.load(open(fp, encoding="utf-8"))
            keep = [v for v in cur.get("values", []) if not (isinstance(v, str) and (v.startswith(f"{NS}:anomalous_")
                    or v.startswith(f"{NS}:flowing_anomalous_")))]
            o["values"] = keep + [v for v in o["values"] if v not in keep]
            if "replace" in cur:
                o["replace"] = cur["replace"]
    files = {p: json.dumps(o, indent=2, ensure_ascii=False) + "\n" for p, o in sorted(g.out.items())}
    lang_path = os.path.join(RES, "assets", NS, "lang", "en_us.json")
    lang = json.load(open(lang_path, encoding="utf-8"))
    old_gen = json.load(open(GENERATED)) if os.path.exists(GENERATED) else {"files": [], "lang": []}
    for k in old_gen.get("lang", []):
        lang.pop(k, None)
    lang.update(g.lang_entries)
    files[os.path.relpath(lang_path, RES)] = json.dumps(lang, indent=2, ensure_ascii=False) + "\n"
    stale = [p for p in old_gen.get("files", []) if p not in files]
    if a.check:
        bad = [p for p, c in files.items() if not os.path.exists(os.path.join(RES, p)) or open(os.path.join(RES, p), encoding="utf-8").read() != c]
        bad += stale
        if bad:
            for p in bad[:30]:
                print("OUTDATED:", p)
            die(f"{len(bad)} generated file(s) out of date: run python3 tools/anomalous/make_content.py")
        print(f"anomalous content OK: {len(files)} files")
        return
    for p in stale:
        fp = os.path.join(RES, p)
        if os.path.exists(fp):
            os.remove(fp)
    for p, c in files.items():
        fp = os.path.join(RES, p)
        os.makedirs(os.path.dirname(fp), exist_ok=True)
        with open(fp, "w", encoding="utf-8") as f:
            f.write(c)
    gen_files = sorted(p for p in files if not p.endswith("lang/en_us.json"))
    json.dump({"files": gen_files, "lang": sorted(g.lang_entries)}, open(GENERATED, "w"), indent=1)
    print(f"wrote {len(files)} files ({len([p for p in files if 'recipe' in p])} recipes, "
          f"{len([p for p in files if 'loot_table' in p])} loot tables, {len([p for p in files if '/tags/' in p])} tag files)")


if __name__ == "__main__":
    main()
