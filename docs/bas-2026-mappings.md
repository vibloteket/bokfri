# BAS 2026: momskopplingar och begränsningar för SRU (#268)

## Rättade momskoder

De fem fullständiga medföljande BAS 2026-kontoplanerna har följande uttryckliga
kopplingar. Den reducerade K1-planen utökas inte med konton som saknas där.

| Konton | Momskod | Momsdeklarationens ruta |
|---|---|---|
| 4535–4537 | TFEU | 21 |
| 4531–4533 | TFFU | 22 |
| 4515–4517 | VFEU | 20 |
| 4545 / 4546 / 4547 | IBU1 / IBU2 / IBU3 | 50 |
| 3108 | VTEU | 35 |
| 3105 | E | 36 |
| 3308 | FTEU | 39 |
| 3305 | OTTU | 40 |

Kontonamnen kommer från BAS kontoplan 2026 v2. Kopplingarna använder Bokfris
befintliga momskoder och rapportdefinitioner; BAS-arbetsboken tillhandahåller
inte Bokfris egna momskoder. Generatorn använder därför granskade uttryckliga
kopplingar i stället för enbart ärvda värden från gamla kontoplaner.

Detta ändrar kontodata, inte rapporternas befintliga fältutbud eller
beräknings-/avrundningsregler. CLI:s äldre `vat report` visar exempelvis inte
alla deklarationsrutor som skrivbordets momsrapport visar.

Regressionstester importerar de riktiga paketerade XLSX-filerna för samtliga
planer. För köp på 4535 respektive 4531 kontrolleras ruta 21/22 = 100,
ruta 30 = 25 och ruta 48 = 25. Momsavräkningen använder också rättningen av #269.

## Befintliga företag och kontoplaner

**En uppdatering skriver inte automatiskt över sparade kontoplaner eller år.**
Bokfri lägger bara till en medföljande standardplan om ingen plan med samma namn
redan finns i databasen. Ett nytt år som skapas från en äldre sparad mall kan
därför fortfarande sakna dessa kopplingar.

För befintliga data:

1. Ta en säkerhetskopia.
2. Öppna **Register → Ändra kontoplan för aktivt år** och granska berörda konton.
3. Ange momskoderna i tabellen där kontona används med motsvarande betydelse.
   Kontrollera egna anpassningar innan du ändrar ett värde.
4. Rätta även den sparade kontoplan som ska användas som mall för nya år.
   Kontrollera koderna i det nya året efter att det skapats.
5. Kör rapporten igen och kontrollera beloppen. Redan skapade momsverifikationer
   räknas inte om eller ändras av denna rättning.

Import av koder från en annan kontoplan kan ersätta egna kopplingar. Gör inte en
sådan massuppdatering utan att först granska vilka värden som ersätts.

## SRU: tomt fält är inte alltid ett saknat entydigt värde

Bokfri lagrar en SRU-kod per konto. BAS officiella SRU-underlag kan ange flera
alternativ för samma kontointervall:

- INK2 och INK4 anger både **7511** och **7512** för `40xx–47xx`.
  Valet mellan råvaror/förnödenheter och handelsvaror kan inte avgöras enbart
  från kontonumret.
- Flera finansiella konton i 8xxx har olika koder för positivt och negativt
  netto, exempelvis INK2 **7414/7519** för berörda 80xx-konton.
- Även bokslutsdispositioner kan vara teckenberoende, exempelvis
  **7420/7525** för INK2-konto 8810.

Generatorn lämnar sådana konflikter tomma och redovisar dem som
`ambiguous-sru` i granskningsrapporten. Rättningen fyller inte dessa fält med
ett godtyckligt alternativ. Den ändrar inte några befintliga SRU-koder.

SIE-exporten utelämnar däremot nu `#SRU` för null, tomma eller enbart blanka
koder, i stället för att skriva ofullständiga rader som `#SRU 4531`.
Kända koder exporteras som tidigare. **En SIE-fil utan tomma SRU-rader är inte
ett intyg om fullständig INK2-/deklarationsmappning.**

Den del av #268 som kräver en fullständig SRU-koppling för samtliga 3xxx–8xxx
konton är alltså inte löst genom att fylla i mallarna. Den kräver ett separat
beslut om verksamhetsberoende respektive teckenberoende mappning och hur detta
ska representeras, granskas och exporteras.

## Källor och reproduktion

Officiella BAS-källor, kontrollerade mot generatorns låsta SHA-256-värden:

- [BAS kontoplan 2026 v2](https://www.bas.se/wp-content/uploads/2026/04/BAS_kontoplan_2026_v2.xlsx)
- [BAS SRU-kopplingar](https://www.bas.se/kontoplaner/sru/)
- [INK2, 2024-11-19](https://www.bas.se/wp-content/uploads/2024/11/INK2_P1_intervall-241119.xlsx)
- [INK4, 2024-11-19](https://www.bas.se/wp-content/uploads/2024/11/INK4_P1_Intervall-241119.xlsx)

Manifest med övriga bolagsformers källor och kontrollsummor samt instruktioner:
[`tools/account-plans/README.md`](../tools/account-plans/README.md).
De äldre publiceringsåren för vissa SRU-filer får inte beskrivas som nya
BAS 2026-SRU-regler. Ingen fullständig deklarationscertifiering påstås.
