#!/usr/bin/env bash
# Uso: scripts/confronta-screenshot.sh A.png B.png [x0 y0 x1 y1]
# Stima lo spostamento (dx, dy in pixel) tra due screenshot nel rettangolo dato (default: tutta l'immagine)
# con la correlazione di fase (python3 -I + numpy + Pillow). Stampa anche la differenza media assoluta (0-255).
# Solo lettura: non tocca il dispositivo.
set -euo pipefail
[ $# -eq 2 ] || [ $# -eq 6 ] || { echo "uso: confronta-screenshot.sh A.png B.png [x0 y0 x1 y1]"; exit 2; }
python3 -I - "$@" <<'PY'
import sys
try:
    import numpy as np
    from PIL import Image
except ImportError as e:
    print(f"errore: manca {e.name} (servono numpy e Pillow)"); sys.exit(1)
a, b = sys.argv[1], sys.argv[2]
def carica(p):
    return np.asarray(Image.open(p).convert("L"), dtype=np.float64)
A, B = carica(a), carica(b)
if A.shape != B.shape:
    print(f"errore: dimensioni diverse {A.shape} vs {B.shape}"); sys.exit(1)
if len(sys.argv) == 7:
    x0, y0, x1, y1 = map(int, sys.argv[3:7])
    A, B = A[y0:y1, x0:x1], B[y0:y1, x0:x1]
if A.size == 0:
    print("errore: rettangolo vuoto"); sys.exit(1)
diff = float(np.mean(np.abs(A - B)))
w = np.outer(np.hanning(A.shape[0]), np.hanning(A.shape[1]))
fa, fb = np.fft.fft2((A - A.mean()) * w), np.fft.fft2((B - B.mean()) * w)
r = fa * np.conj(fb)
r /= np.maximum(np.abs(r), 1e-9)
c = np.fft.ifft2(r).real
dy, dx = np.unravel_index(np.argmax(c), c.shape)
if dy > A.shape[0] // 2: dy -= A.shape[0]
if dx > A.shape[1] // 2: dx -= A.shape[1]
print(f"spostamento A rispetto a B: dx={dx} dy={dy} px; picco={c.max():.2f}; differenza media={diff:.2f}")
PY
