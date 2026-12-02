# Avrundning av försäljningsdokumentens slutsumma

Företagsinställningar → **Övriga uppgifter** har nu kryssrutan
**Avrunda slutsumman till hela kronor**. Den ersätter den negativa etiketten
*Ingen avrundning*. Den slutliga placeringen under fakturering/betalning
hanteras separat i #279.

| Ny kryssruta | Exempel på slutsumma | Avrundningsdifferens |
|---|---:|---:|
| Ikryssad | 125,60 → 126,00 kr | +0,40 kr |
| Ej ikryssad | 125,60 kr | 0,00 kr |

Beteendet för negativa belopp är oförändrat: exempelvis −125,60 → −126,00 kr
med −0,40 kr i differens när helkronorsavrundning är aktiverad. Befintlig
HALF_UP-regel, beräkning av moms/ören och hantering av kreditfakturor ändras inte.

Förklaringen vid fältet och i dess hjälptext anger att det gäller
försäljningsdokument, **inte momsrapportens avrundning**. Inställningen ska inte
uppfattas som en global av/på-knapp för alla avrundningar i Bokfri.

## Befintliga data

Den lagrade flaggan heter fortfarande `roundingOff`: true betyder att
helkronorsavrundning är avstängd. UI:t visar och sparar därför det omvända
värdet. Öppna/spara utan att ändra kryssrutan behåller företagets tidigare
inställning och belopp. Avbryt sparar inte en ändrad kryssruta.

Ingen databasuppgradering eller omskrivning av dokument/verifikationer görs.
Ett avsiktligt byte av inställningen påverkar samma beräkningar som tidigare;
denna ändring inför ingen ny historik- eller låsningspolicy för gamla dokument.

## Skalning och avgränsning

Native GUI-tester kontrollerar texten och faktisk Spara/Avbryt samt återläsning
från databasen. Med 2× teckenstorlek kan den befintliga fasta dialogstorleken
700×550 lägga knappar utanför fönstret även med den gamla layouten. Det är ett
separat layoutfel i #279. Vid behov simulerar testet därför användarens
förstoring av fönstret innan knapparna klickas. Detta är inte ett påstående att
#278 rättar hela inställningsdialogens skalningsproblem.
