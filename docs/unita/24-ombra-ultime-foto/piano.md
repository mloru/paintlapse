# 24 — Ombra nelle ultime foto: piano

**Problema (visto da Mirko sul Pixel, 27/12/2026).** Le ultime quattro foto di un quadro hanno la stessa ombra. Nessuna foto dopo ne è priva, quindi
`ShadowRemover` non la riconosce, e nel video resta proprio sul finale.

**Idea.** Confrontare con le foto **prima**. Una zona che si è scurita può essere ombra o pittura nuova:
- l'ombra attraversa il disegno e lo lascia leggibile: sotto si vedono gli stessi contorni, tutti più scuri nella stessa proporzione;
- la pittura riempie le zone fino ai contorni, e copre quello che c'era.

**Regola: nel dubbio non si tocca.** Una zona si schiarisce solo se il suo bordo non segue i contorni e il disegno dentro è rimasto lo stesso.

**Passi**
1. Test con le foto vere (12 fotogrammi, ombra negli ultimi 4), rosso.
2. Prototipo sul PC sui fotogrammi allineati; misura di ombre vere e pittura vera su tutti i set, per scegliere le soglie.
3. Kotlin, test di guardia sulla pittura scura nuova, suite completa.
4. Nota sotto l'interruttore, changelog, README. Niente pubblicazione.
