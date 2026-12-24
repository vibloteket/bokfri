# Bokfri 1.3.0

Bokfri kontrollerar nu saldon vid årsskiftet och hjälper dig att ta fram underlag för deklarationen. Du kan också räkna direkt i beloppsfälten och rulla mellan sidorna i en rapport.

## Innan du uppgraderar

Ta en fullständig säkerhetskopia och stäng Bokfri. Vid uppgradering från 1.2.1 behöver du inte konvertera databasen. Skrivbordsprogrammet använder fortfarande dataformat 2.

**Har du redan fört över balanser?** Jämför föregående års utgående balans (UB) med det nya årets ingående balans (IB) konto för konto. Bokfri ändrar inte tidigare överföringar eller bokförda verifikationer automatiskt.

## Årsskifte och SIE

- Bokfri stoppar balansöverföringen om UB inte balanserar före avrundning eller om ett konto med saldo saknas som balanskonto i det nya året.
- SIE-exporten varnar om UB och IB skiljer sig per konto. Den stoppar exporten om en verifikation inte balanserar före avrundning, även om avrundningsrader tillåts.

## Deklaration och moms

- Välj deklarationstyp i företagsinställningarna eller följ förslaget utifrån bolagsformen. Befintliga företag behåller manuellt val.
- Granska kontokopplingar under **Register → SRU-mappning** och spara förslag för räkenskapsåret. **Räkenskapsschema** ger underlag för NE, INK2, INK3 och INK4. Granska underlaget innan du använder det i deklarationen. De nya kopplingarna förs inte automatiskt över till SIE-exporten.
- Momsrapporten föreslår en avslutad momsperiod. Momsavräkningen tar nu med U1MI, U2MI och U3MI vid omvänd skattskyldighet.
- De medföljande fullständiga BAS 2026-kontoplanerna har rättade momskoder för 16 konton. Befintliga kontoplaner ändras inte. Kontrollera berörda konton om du handlar med utlandet eller redovisar importmoms.

## I det dagliga arbetet

- Skriv till exempel `(100+50)/2` i debet eller kredit. Enter eller Tab ger 75. Esc återställer föregående belopp.
- Rulla mellan rapportsidor och behåll läspositionen när du zoomar. Omsättningsrapporter räknar nu med hela det valda datumintervallet, även vid delmånader.
- På kundfakturor väljer du försäljningskonto per rad i **Fakturauppgifter → Konto**. **Konton och moms** visar bara relevanta konton. Ändringar på en fakturarad sparas även om du inte först trycker Enter.
- Du får en varning innan en fullständig återställning ersätter databasen och en bekräftelse när den återställda databasen har öppnats.

## För dig som använder kommandoraden

Kontrollera befintliga skript. `@argumentfil` läses inte längre in automatiskt. Alternativ som tar ett värde får bara anges en gång per anrop. Vanliga `--file`-argument fungerar som tidigare. Okända alternativ eller extra argument ger felkod 2 även med `--help`.
