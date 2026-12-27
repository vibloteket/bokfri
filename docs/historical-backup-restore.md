# Återställ en äldre Bokfri-backup till en separat katalog

Detta är ett sätt att kontrollera en äldre **fullständig Bokfri-backup** med CLI:t och vid behov prova en uttrycklig normalisering. Det ersätter inte din aktiva databas. Använd bara säkerhetskopior från en betrodd källa: verifiering och återställning av äldre arkiv kan läsa Java-serialiserade objekt. En lyckad `backup verify` visar inte att arkivets ursprung är betrott.

1. Stäng Bokfri. Behåll originalarkivet och den aktiva datakatalogen orörda. Välj en **ny** målkatalog, exempelvis `/sökväg/bokfri-återställd`. Ange den uttryckligen i varje kommando; använd inte `--overwrite`.
2. Verifiera arkivet och förhandsgranska återställningen. Kontrollera att rätt arkiv och mål visas och att ingen befintlig databas kommer att ersättas.

   ```sh
   bokfri --data-dir '/sökväg/bokfri-återställd' --format json backup verify --file '/sökväg/kopia.zip'
   bokfri --data-dir '/sökväg/bokfri-återställd' --format json backup restore --file '/sökväg/kopia.zip' --target-data-dir '/sökväg/bokfri-återställd'
   ```

3. Kör återställningen med `--commit` och kontrollera att databasen finns. Formatet kan vara 1 eller 2 beroende på källan. `database status` kan uppgradera HSQLDB-motorns filformat; kör den bara på kopian om originalet ska bevaras oförändrat.

   ```sh
   bokfri --data-dir '/sökväg/bokfri-återställd' backup restore --file '/sökväg/kopia.zip' --target-data-dir '/sökväg/bokfri-återställd' --commit
   bokfri --data-dir '/sökväg/bokfri-återställd' database status
   ```

4. Om målet är att **prova format 3**, kör `database normalize` på kopian. Det bygger en separat databas, jämför innehållet och behåller den föregående databasen och ett återställningsarkiv under kopians `backups/`. Kontrollera att `database status` visar format 3 och verifiera företag, räkenskapsår, huvudbok, balans- och resultatrapport mot den äldre installationen. Så länge det vanliga GUI:t avvisar format 3, använd CLI:t för denna kontroll och behåll en separat kopia i äldre format för GUI:t.

   ```sh
   bokfri --data-dir '/sökväg/bokfri-återställd' database normalize
   bokfri --data-dir '/sökväg/bokfri-återställd' database status
   bokfri --data-dir '/sökväg/bokfri-återställd' company list
   ```

Vid fel eller avbrott: byt inte ut den aktiva datakatalogen, ta inte bort kvarlämnade arbetskataloger och kör inte om normaliseringen över en oavslutad katalogväxling. Spara katalogerna och felmeddelandet; börja vid behov från originalarkivet i en **annan** ny katalog. `bokfri-before-normalized-*.zip` är en fysisk återställningskopia från före katalogbytet, inte en fullständig Bokfri-backup för `backup restore`. Den innehåller inte bokföring som tillkommit efter katalogbytet.

### Om periodiska fakturor stoppar normaliseringen

- `PERIODIC_SNAPSHOT_UNSUPPORTED`: den aktuella konverteraren stöder inte fakturaundertyper eller rättelselänkade verifikationer inuti periodiska fakturor. Katalogbytet till format 3 genomförs inte. Behåll källan och säkerhetskopiorna för bedömning; ta inte bort de berörda posterna för att tvinga igenom migreringen.
- `PERIODIC_SNAPSHOT_RECOVERY_REQUIRED`: periodiska ögonblicksbilder saknas eller är inkonsekventa. [Den uttryckliga återställningen](normalized-persistence.md#explicit-recovery-for-existing-v19-periodic-projections) gäller bara exakt schema V19 utan delvis installerade V20-tabeller. För V20 eller senare: behåll den nuvarande katalogen, betrodda äldre kopior och felmeddelandet för manuell bedömning. Återskapa inte historiska uppgifter från dagens register och ersätt inte nyare bokföring med en äldre backup.

Flödet har verifierats med fullständiga arkiv från Bokfri v1.0.1 och v1.3.0. Det är inte ett generellt stöd för alla JFS/Fribok-versioner eller äldre `bookkeeper.db`-filer. Se [migreringsmatrisen](normalized-cutover-checklist.md#verified-historical-sources-not-a-general-support-claim) för verifierade källor och begränsningar.
