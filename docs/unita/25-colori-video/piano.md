# 25 — Colori simili nel video: piano

**Problema (visto da Mirko sul Pixel, 27/12/2026).** In stop-motion la luce sembra cambiare molto da una foto all'altra. Misurato: tre foto fatte di mattina hanno il
rosa e l'azzurro molto più accesi. C'era già nella 1.6.0; in dissolvenza si nota meno.

**Causa.** L'allineamento pareggia rosso, verde e blu separatamente. Sotto un'altra luce, però, ogni pittura cambia a modo suo.

**Idea.** Misurare lo spostamento colore per colore, usando solo i punti uguali prima e dopo: la luce va e torna, la pittura resta.

**Passi:** prototipo in Python sui fotogrammi veri e su quadri simulati; Kotlin; test; suite completa. Solo nel video e solo con «Uniforma la luce». Niente pubblicazione.
