"""
Genera res/drawable/ic_launcher_foreground.xml: il simbolo dell'icona di cale(N)dar.

Disegno ("anello del mese", scelto dall'utente il 2026-12-17):
- 31 puntini in cerchio, uno per giorno del mese; il primo (in alto) è rosso;
- al centro la N di cale(N)dar, a puntini.

Regole Android per le icone adattive (developer.android.com, "Adaptive icons"):
area 108x108, simbolo tra 48 e 66 di lato, tutto dentro il cerchio centrale di raggio 33
(la "zona sicura" che nessuna forma del launcher taglia). Lo script lo verifica.

Uso (solo Python standard):
    python tools/icon/make_launcher_icon.py              # scrive il drawable
    python tools/icon/make_launcher_icon.py prova.svg    # in più, un'anteprima SVG con lo sfondo
"""
import math
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "app" / "src" / "main" / "res" / "drawable" / "ic_launcher_foreground.xml"

SIZE = 108.0                 # area dell'icona adattiva
CENTER = SIZE / 2
SAFE_RADIUS = 33.0           # zona sicura: cerchio da 66
MIN_LOGO = 48.0              # lato minimo del simbolo

DAYS = 31                    # puntini dell'anello
RING_RADIUS = 28.5
RING_DOT = 2.0
FIRST_DAY_DOT = 2.4          # il puntino rosso è appena più grande
N_PITCH = 5.4                # distanza tra i puntini della N (griglia 5x5)
N_DOT = 2.2
# La N su una griglia 5x5 (colonna, riga) con l'origine al centro
N_DOTS = sorted({(-2, j) for j in range(-2, 3)} | {(2, j) for j in range(-2, 3)} | {(-1, -1), (0, 0), (1, 1)})

WHITE = "#FFFFFFFF"
RED = "#FFD71920"            # rosso di Nothing OS (Palette.Red)
BACKGROUND_PREVIEW = "#212031"  # solo per l'anteprima SVG: lo sfondo vero è @color/ic_launcher_background


def num(v: float) -> str:
    return f"{v:.2f}".rstrip("0").rstrip(".")


def circle(cx: float, cy: float, r: float) -> str:
    """Un cerchio come percorso (due archi), nella sintassi di Android/SVG."""
    return f"M{num(cx - r)},{num(cy)}a{num(r)},{num(r)} 0 1,0 {num(2 * r)},0a{num(r)},{num(r)} 0 1,0 {num(-2 * r)},0Z"


def dots():
    """Tutti i puntini: (x, y, raggio, colore)."""
    out = []
    for k in range(DAYS):
        a = math.radians(-90 + k * 360 / DAYS)          # si parte dall'alto, in senso orario
        first = k == 0
        out.append((CENTER + RING_RADIUS * math.cos(a), CENTER + RING_RADIUS * math.sin(a),
                    FIRST_DAY_DOT if first else RING_DOT, RED if first else WHITE))
    for i, j in N_DOTS:
        out.append((CENTER + i * N_PITCH, CENTER + j * N_PITCH, N_DOT, WHITE))
    return out


def check(all_dots):
    far = max(math.hypot(x - CENTER, y - CENTER) + r for x, y, r, _ in all_dots)
    width = max(x + r for x, _, r, _ in all_dots) - min(x - r for x, _, r, _ in all_dots)
    assert far <= SAFE_RADIUS, f"esce dalla zona sicura: {far:.2f} > {SAFE_RADIUS}"
    assert width >= MIN_LOGO, f"simbolo troppo piccolo: {width:.2f} < {MIN_LOGO}"
    return far, width


def vector_xml(all_dots) -> str:
    paths = []
    for color, comment in ((WHITE, "giorni dell'anello e la N"), (RED, "primo giorno, in rosso")):
        data = "".join(circle(x, y, r) for x, y, r, c in all_dots if c == color)
        paths.append(f"    <!-- {comment} -->\n    <path android:fillColor=\"{color}\" android:pathData=\"{data}\" />")
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<!-- Generato da tools/icon/make_launcher_icon.py: modificare lo script, non questo file -->\n"
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:width="{num(SIZE)}dp" android:height="{num(SIZE)}dp"\n'
        f'    android:viewportWidth="{num(SIZE)}" android:viewportHeight="{num(SIZE)}">\n'
        + "\n".join(paths) + "\n</vector>\n"
    )


def svg_preview(all_dots) -> str:
    """Anteprima: stessi percorsi del drawable, con sfondo e ritaglio rotondo da 72 come sul telefono."""
    body = "".join(f'<path fill="#{c[3:]}" d="{circle(x, y, r)}"/>' for x, y, r, c in all_dots)
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" width="432" height="432">'
        f'<defs><clipPath id="m"><circle cx="{num(CENTER)}" cy="{num(CENTER)}" r="36"/></clipPath></defs>'
        f'<g clip-path="url(#m)"><rect width="108" height="108" fill="{BACKGROUND_PREVIEW}"/>{body}</g></svg>'
    )


if __name__ == "__main__":
    d = dots()
    far, width = check(d)
    OUT.write_text(vector_xml(d), encoding="utf-8", newline="\n")
    print(f"Creato {OUT} ({len(d)} puntini, simbolo largo {width:.1f}, punto più lontano {far:.1f} <= {SAFE_RADIUS})")
    if len(sys.argv) > 1:
        Path(sys.argv[1]).write_text(svg_preview(d), encoding="utf-8")
        print("Anteprima", sys.argv[1])
