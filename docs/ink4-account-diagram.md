# Räkenskapsschema: granskat INK4-underlag

Välj **INK4** som deklarationstyp för handelsbolag eller kommanditbolag i
företagsinställningarna och öppna **Räkenskapsschema** för det år som ska granskas.
Underlaget visar 60 fält från BAS [INK4-intervalltabell](https://www.bas.se/wp-content/uploads/2024/11/INK4_P1_Intervall-241119.xlsx)
(utgåva 2024-11-19, märkt BAS 2024). Det är ett bokföringsunderlag, inte en
ifylld deklaration eller ett intyg om tillämplighet för ett visst deklarationsår.

- BAS anger både 7511 och 7512 för 40xx–47xx. En matchande befintlig kod eller
  ett granskat fältval krävs. Förslag sparas per företag, deklaration och regelversion.
- Lagerförändring (3.2), finansiella grupper (3.11–3.13) och bokslutsdispositioner
  (3.17) nettas var för sig, kredit minus debet. Vid noll väljs inget plus-/minusfält.
  En befintlig statisk kod stoppar automatisk gruppnettning tills den hanterats i granskningen.
- Ingående kapital (2.19) och delägarnas nettouttag/nettotillskott (2.20)
  visas kredit minus debet. Bokförda resultatandelar på 2019, 2029, 2039 och 2049
  nettas för hela bolaget och visas som vinst i 2.21 eller förlustbelopp i 2.22.
  Rad 2.23 visas utan belopp: enligt BAS summeras utgående kapital på blanketten.
- Resultatet för 3.18/3.19 måste stämma med verksamhetens bokförda resultat,
  bokningen på 899x och det sammanlagda resultatet på delägarkontona. Rapporten
  spärras vid avvikelse och bokför inget åt användaren. Underlaget beräknar inte
  fördelning per delägare och ersätter inte delägarbilagorna.

PDF:en använder samma bokföringsbild som granskades och visar år, valuta, källa
och kopplingsspår. Kontonas SRU-koder, verifikationer och SIE-exporten ändras inte.
NE ingår inte i denna ändring (#268).
