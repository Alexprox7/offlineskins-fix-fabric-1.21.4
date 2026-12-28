# OfflineSkins Fix (Fabric 1.21.4)

📖 **[Guida rapida](GUIDA.md)** · [Jar](../../releases)

Ogni giocatore appare con la skin in `cachedImages/skins/<nome>.png`, anche quando nel modpack c'è una mod per i mantelli.

**Il problema.** Capes e CICADA rispondono prima di OfflineSkins quando chiedono al gioco la skin di un giocatore. Se l'account Mojang
con quel nome ha un mantello, restituiscono la skin di base e OfflineSkins non viene mai interpellata: alcuni giocatori si vedono
giusti, altri no.

**La soluzione.** Questa mod parla per ultima: se c'è il file del giocatore usa quello, e lascia il mantello scelto dalle altre mod.

## Uso

1. Metti il jar in `mods/`, **su ogni PC**: ognuno decide che cosa vede sul proprio schermo.
2. In `cachedImages/skins/` (cartella del gioco) metti un file PNG 64x64 per giocatore, con il suo nome: `Nome.png`.
   I file di tutti i giocatori devono esserci su ogni PC.
3. Riavvia il gioco se cambi un file.

## Limiti

- Solo skin 64x64; quelle vecchie 64x32 o in alta definizione restano a OfflineSkins.
- Le teste piazzate come blocco non sono toccate.
- OfflineSkins non è obbligatoria: serve ancora per scaricare le skin di chi non ha un file.

## Compilare

Java 21, e `offlineskins-1.21.4-v1-fabric.jar` in `lib/` (solo per i test): `./gradlew build`, `./gradlew runClientGameTest`.

Licenza MIT. Mod indipendente, non affiliata a OfflineSkins.
