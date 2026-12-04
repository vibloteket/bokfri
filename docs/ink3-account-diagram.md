# Räkenskapsschema: granskat INK3-underlag

Välj **INK3** som deklarationstyp i företagsinställningarna och öppna
**Räkenskapsschema** för det år som ska granskas. Rapporten använder BAS
[INK3-intervalltabell](https://www.bas.se/wp-content/uploads/2024/11/INK3_P1_Intervall-241119.xlsx),
utgåva 2024-11-19, märkt **BAS 2024**. Underlaget omfattar tabellens 44 SRU-fält
för balans- och resultaträkningen. Det är inte en deklaration, skatteberäkning
eller ett intyg om tillämplighet för ett visst deklarationsår.

- BAS anger inga standardkonton för **6.1–6.3** (medlemsavgifter, serviceavgifter,
  gåvor och bidrag). Granska organisationens kopplingar till 8650–8652.
  För intäktskonton i 30xx–39xx utan sparad matchande kod ska användaren välja
  mellan föreningsintäktsfälten och den tillämpliga BAS-raden 6.4 eller 6.5.
  Ett uttryckligt val av BAS-regeln använder 6.4 eller 6.5 i stället.
- Källans finansiella grupper för **6.11–6.12** nettas var för sig (kredit minus debet).
  Nettots tecken väljer fält; netto noll väljer inget. Överlapp som 8810, 885x
  och 889x saknar sådana teckenvillkor i tabellen och avgörs inte automatiskt:
  en matchande befintlig kod eller ett uttryckligt fältval krävs.
- **6.20 (8665)** är ett fält för bokfört årsresultat, med vinst positiv och
  förlust negativ (netto debet minus kredit på 899x). Rapporten spärras om
  resultatet från bokföringen, de fördelade resultatraderna och 8665 inte stämmer.
  Funktionen bokför inget årsresultat.

Olösta kopplingar måste hanteras före utskrift. Bekräfta granskningen varje
gång, även om val återanvänds. Sparade förslag hör till företaget,
deklarationstypen och regelversionen; INK2-förslag blandas inte in.
PDF:en bygger på samma ögonblicksbild som granskades och visar år, valuta,
regelkälla och kopplingsspår. Kontonas SRU-koder, verifikationer och
SIE-exporten ändras inte. INK4 och NE ingår inte i denna ändring (#268).
