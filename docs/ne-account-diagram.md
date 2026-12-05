# Räkenskapsschema: granskat NE-underlag

Välj **NE** som deklarationstyp i företagsinställningarna och öppna
**Räkenskapsschema**. Välj sedan det bokslut som faktiskt upprättats för det
valda året. Valet gissas inte från kontoplanen och sparas inte som företagsinställning.

- **Förenklat årsbokslut (K1):** [BAS NE K1](https://www.bas.se/wp-content/uploads/2023/10/NE_K1-201002.xlsx),
  märkt BAS Förenklat årsbokslut 2023. Fält B1–B10, B13–B16 och R1–R11.
- **Vanligt årsbokslut (ej K1):** [BAS NE ej K1](https://www.bas.se/wp-content/uploads/2023/10/NE_EJ_K1-Intervall-231002.xlsx),
  märkt BAS 2023. B14 visas utan belopp: enligt denna tabell redovisas inget där.
  R3 saknar kontointervall i källan; automatisk koppling görs inte.

Överlapp som R1/R2 och R9/R10 kräver granskning. Programmet härleder inte momsplikt
från kontonumret eller en momskod; om ett konto blandar flera fält behöver
bokföringen delas upp innan den kan återges korrekt. I tabellen för vanligt
årsbokslut anger `(+)` och `(–)` om det enskilda kontots saldo är en intäkt eller
kostnad. Programmet nettar inte flera sådana konton före klassificeringen.

R11 stäms av mot resultatkontonas netto och det bokförda årsresultatet innan
underlaget skapas. PDF visar valda kopplingar, källa och räkenskapsår; det är
inte en fullständig NE-bilaga och innehåller inga skattemässiga justeringar.
Sparade förslag är separata för K1 och ej K1; konton, bokföring och SIE ändras inte.
Se även [Skatteverkets vägledning för balans- och resultaträkning i NE](https://www.skatteverket.se/foretag/inkomstdeklaration/deklareraenskildnaringsverksamhet/fyllainebilagan/balansochresultatrakning.4.361dc8c15312eff6fd2c7ac.html).
