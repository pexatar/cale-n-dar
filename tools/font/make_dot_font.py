"""
Genera res/font/doto_round.ttf: copia FISSA del font variabile Doto (SIL OFL 1.1),
con puntini tondi (ROND=100) e pieni (wght=900).

Perché: su Android 16 le "manopole" di un font variabile venivano azzerate dal motore
grafico dell'app; un font fisso non ha nulla da azzerare.

Uso (serve fontTools:  pip install fonttools):
    python tools/font/make_dot_font.py
"""
from pathlib import Path

from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "tools" / "font" / "Doto[ROND,wght].ttf"
OUT = ROOT / "app" / "src" / "main" / "res" / "font" / "doto_round.ttf"

font = instancer.instantiateVariableFont(TTFont(SRC), {"wght": 900, "ROND": 100})
names = font["name"]
for rec in list(names.names):
    if rec.nameID in (1, 4, 16):
        names.setName("Doto Round Black", rec.nameID, rec.platformID, rec.platEncID, rec.langID)
    elif rec.nameID == 6:
        names.setName("DotoRound-Black", rec.nameID, rec.platformID, rec.platEncID, rec.langID)
    elif rec.nameID in (2, 17):
        names.setName("Regular", rec.nameID, rec.platformID, rec.platEncID, rec.langID)
# Peso "normale": così Android non prova a ingrossarlo o assottigliarlo
font["OS/2"].usWeightClass = 400
OUT.parent.mkdir(parents=True, exist_ok=True)
font.save(OUT)
print("Creato", OUT)
