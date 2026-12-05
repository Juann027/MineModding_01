#!/usr/bin/env python3
"""Icones neutros de RPG de fantasia (Etapa 4.16.1) que substituem os icones legados do tema politico/marcas.

Gera PNGs 128x128 (pixel art 16x16 ampliada 8x, sem filtro) em
``src/main/resources/assets/respectcraft/textures/item/skilltree/``. Sao placeholders: a arte final pode trocar o
PNG mantendo o nome. Substituicoes (os PNGs antigos ficam recuperaveis no historico do Git):

    carteira_trabalho   -> tome    (secao Overview; origem legada Classe Media)
    identidade_dinheiro -> scroll  (secao Character; botao editar aparencia)
    moeda_real          -> prism   (secao Element; origem legada Berco de Ouro)
    caveira             -> skull / swords / shield (Bounty, Inferno Verdict, padrao / aba Combate / Pele Grossa)
    pix                 -> mask    (aba Malandragem; Jeitinho)
    montanha            -> mountain (Sertanejo; Flame Absorption) — o PNG antigo era um logotipo
    tigrinho            -> dice    (Tigrinho) — o PNG antigo era o mascote de uma marca de apostas

Uso:
    python3 tools/holo/make_icons.py          # grava os PNGs
    python3 tools/holo/make_icons.py --check  # confere se os PNGs do repositorio estao em dia (saida 1 se nao)
"""
import argparse
import io
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "src/main/resources/assets/respectcraft/textures/item/skilltree"
SCALE = 8

PALETTE = {
    ".": None,
    "K": (24, 20, 28),      # contorno
    "k": (58, 50, 64),      # sombra escura
    "P": (112, 82, 168),    # violeta (capa, gema)
    "p": (78, 56, 122),     # violeta escuro
    "A": (178, 150, 236),   # violeta claro
    "G": (201, 164, 94),    # ouro envelhecido
    "Y": (241, 213, 142),   # ouro claro
    "W": (238, 228, 205),   # pergaminho / osso claro
    "w": (196, 182, 152),   # pergaminho sombra
    "B": (225, 216, 196),   # osso
    "b": (170, 158, 136),   # osso sombra
    "R": (110, 72, 44),     # madeira
    "r": (150, 104, 64),    # madeira clara
    "L": (92, 70, 60),      # tinta
    "S": (200, 206, 216),   # aco
    "s": (130, 138, 152),   # aco sombra
    "H": (240, 244, 250),   # brilho
    "M": (164, 52, 74),     # granada (mascara)
    "m": (110, 30, 48),     # granada escura
    "N": (96, 112, 132),    # pedra
    "n": (66, 78, 96),      # pedra sombra
    "V": (92, 140, 84),     # grama
    "D": (40, 34, 44),      # pontos do dado
}

ICONS = {
    "tome": [
        "................",
        "..KKKKKKKKKKK...",
        "..KpPPPPPPPPPK..",
        "..KpPPPPPPPPPKw.",
        "..KpPPPGGGPPPKW.",
        "..KpPPGPPPGPPKW.",
        "..KpPGPPYPPGPKW.",
        "..KpPGPYYYPGPKW.",
        "..KpPGPPYPPGPKW.",
        "..KpPPGPPPGPPKW.",
        "..KpPPPGGGPPPKW.",
        "..KpPPPPPPPPPKW.",
        "..KpPPPPPPPPPKW.",
        "..KKKKKKKKKKKKW.",
        "...wWWWWWWWWWWw.",
        "................",
    ],
    "scroll": [
        "................",
        "...KKKKKKKKKK...",
        "..KrRRRRRRRRrK..",
        "...KKKKKKKKKK...",
        "...KwWWWWWWwK...",
        "...KwLLLLLLwK...",
        "...KwWWWWWWwK...",
        "...KwLLLLLWwK...",
        "...KwWWWWWWwK...",
        "...KwLLLLLLwK...",
        "...KwWWWWWWwK...",
        "...KwLLLWWWwK...",
        "...KKKKKKKKKK...",
        "..KrRRRRRRRRrK..",
        "...KKKKKKKKKK...",
        "................",
    ],
    "prism": [
        "................",
        "................",
        "......KKKK......",
        ".....KAHAAK.....",
        "....KAHAAAAK....",
        "...KAAAPAAPAK...",
        "..KKKKKKKKKKKK..",
        "..KPAPPPPPPApK..",
        "...KPAPPPPApK...",
        "....KPAPPApK....",
        ".....KPAApK.....",
        "......KPpK......",
        ".......KK.......",
        "................",
        "................",
        "................",
    ],
    "skull": [
        "................",
        "................",
        ".....KKKKKK.....",
        "....KBBBBBBK....",
        "...KBBHBBBBbK...",
        "..KBBBBBBBBBbK..",
        "..KBBBBBBBBBbK..",
        "..KBKKKBBKKKbK..",
        "..KBKKKBBKKKbK..",
        "..KBBBBKKBBBbK..",
        "...KBBBBBBBbK...",
        "....KBKBKBKK....",
        "....KBBBBBbK....",
        ".....KKKKKK.....",
        "................",
        "................",
    ],
    "swords": [
        "................",
        ".KK..........KK.",
        ".KHK........KHK.",
        "..KSK......KSK..",
        "...KSK....KSK...",
        "....KSK..KSK....",
        ".....KSKKSK.....",
        "......KSSK......",
        "......KSSK......",
        ".....KSKKSK.....",
        "...GKSK..KSKG...",
        "...KGK....KGK...",
        "..KRK......KRK..",
        ".KRK........KRK.",
        ".KK..........KK.",
        "................",
    ],
    "shield": [
        "................",
        "..KKKKKKKKKKKK..",
        "..KSSSSSSSSSSK..",
        "..KSPPPPPPPPsK..",
        "..KSPPPGGPPPsK..",
        "..KSPPPGGPPPsK..",
        "..KSPGGGGGGPsK..",
        "..KSPGGGGGGPsK..",
        "...KSPPGGPPsK...",
        "...KSPPGGPPsK...",
        "....KSPPPPsK....",
        ".....KSPPsK.....",
        "......KSsK......",
        ".......KK.......",
        "................",
        "................",
    ],
    "mask": [
        "................",
        "................",
        "................",
        "..KK........KK..",
        ".KMMKKK..KKKMMK.",
        ".KMMMMMKKMMMMMK.",
        ".KMKKKMMMMKKKMK.",
        ".KMKKKMGGMKKKMK.",
        ".KMMMMMKKMMMMMK.",
        "..KmMMK..KMMmK..",
        "...KKK....KKK...",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
    "mountain": [
        "................",
        "................",
        "................",
        "......KK........",
        ".....KWWK.......",
        "....KWWNNK..KK..",
        "...KWNNNNNKKWWK.",
        "...KNNNNnNKNNWK.",
        "..KNNNNNnNNNNNNK",
        "..KNNnNNNnNNnNNK",
        ".KNNnNNNNNnNNnNK",
        ".KVVVVVVVVVVVVVK",
        ".KKKKKKKKKKKKKKK",
        "................",
        "................",
        "................",
    ],
    "dice": [
        "................",
        "................",
        "...KKKKKKKKKK...",
        "..KWWWWWWWWWwK..",
        "..KWDWWWWWWDwK..",
        "..KWWWWWWWWWwK..",
        "..KWWWWWWWWWwK..",
        "..KWWWWDDWWWwK..",
        "..KWWWWDDWWWwK..",
        "..KWWWWWWWWWwK..",
        "..KWDWWWWWWDwK..",
        "..KwwwwwwwwwwK..",
        "...KKKKKKKKKK...",
        "................",
        "................",
        "................",
    ],
}


def render(rows):
    if len(rows) != 16 or any(len(r) != 16 for r in rows):
        raise ValueError("cada icone precisa de 16 linhas de 16 caracteres")
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            color = PALETTE[ch]
            if color is not None:
                img.putpixel((x, y), color + (255,))
    big = img.resize((16 * SCALE, 16 * SCALE), Image.NEAREST)
    buf = io.BytesIO()
    big.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()
    stale = []
    for name, rows in ICONS.items():
        data = render(rows)
        path = OUT / f"{name}.png"
        if args.check:
            if not path.exists() or path.read_bytes() != data:
                stale.append(path.name)
        else:
            path.write_bytes(data)
    if args.check:
        if stale:
            print("icones desatualizados:", ", ".join(stale))
            return 1
        print(f"{len(ICONS)} icones em dia")
        return 0
    print(f"{len(ICONS)} icones gravados em {OUT.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
