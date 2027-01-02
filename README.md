<p align="center">
  <a href="https://bokfri.viblo.se/">
    <img src="website/assets/logo.svg" alt="Bokfri" width="320">
  </a>
</p>

# Bokfri

Bokfri är ett fritt och kostnadsfritt bokföringsprogram för svenska föreningar
och småföretag, med både grafiskt desktopgränssnitt och kommandorad för
automatisering. Programmet installeras på din egen dator: det kräver inget
abonnemang eller konto och bokföringsdata lagras inte i någon molntjänst.

**[Webbplats](https://bokfri.viblo.se/) ·
[Ladda ner](https://bokfri.viblo.se/download/) ·
[Användarhjälp](https://bokfri.viblo.se/help/) ·
[Forum](https://forum.bokfri.viblo.se/) ·
[Rapportera problem](https://github.com/vibloteket/bokfri/issues)**

Bokfri bygger vidare på Fribok och JFS Accounting, som har använts i över 20 år, 
men har en egen identitet och versionshistorik med start vid Bokfri 1.0.

> [!NOTE]
> Summary in English in the end of the README.

![Bokfri – skapa en verifikation](website/assets/screenshot.png)

## Funktioner

- grafiskt desktopgränssnitt och CLI för manuellt arbete, rapporter och automatisering
- verifikationer, bokföringsår och automatkonteringar
- sex medföljande BAS 2026-kontoplaner för olika företags- och föreningsformer
- import och export av SIE-filer samt import av BGMax
- fakturor, kreditfakturor, offerter och order
- kund-, leverantörs- och artikelregister
- resultat- och balansrapporter, huvudbok och momsredovisning
- import och export av bland annat kontoplaner, kunder och artiklar
- lokal säkerhetskopiering och återställning

Bokfri är anpassat för svenska förhållanden. Andra språk i gränssnittet innebär
inte att programmet är anpassat till andra länders bokförings- eller
skatteregler.

## Ladda ner

Färdiga paket byggs för:

- **Windows** – MSI
- **macOS** – DMG
- **Linux** – AppImage

Den senaste publicerade versionen finns på
[bokfri.viblo.se/download](https://bokfri.viblo.se/download/) och under
[GitHub Releases](https://github.com/vibloteket/bokfri/releases).

För underhållare: följ [releasechecklistan](RELEASING.md) för hela flödet,
inklusive webbpublicering och kontroll av den publika download-sidan.

## Kommandoradsgränssnitt

Bokfri innehåller ett engelskspråkigt, headless kommandoradsgränssnitt för
rapporter, automatisering, datautbyte och reproducerbara bokföringsflöden.
Kommandon, hjälptexter och standardutdata är på engelska; bokföringsdata och
svenska begrepp i registren behåller naturligtvis sitt innehåll. Windows-
installationen gör kommandot `bokfri` tillgängligt i nya terminalfönster;
utvecklingspaketet använder `bokfri-dev`. På macOS finns launchern i
app-paketet och på Linux kan AppImage-filen ta emot CLI-argument direkt.

`--format json` ger maskinläsbar utdata. CLI:t delar aktuellt företag och
bokföringsår med det grafiska gränssnittet. Valen kan därför göras i valfritt
gränssnitt:

```sh
bokfri company list
bokfri company use 37
bokfri year list
bokfri year use 12
bokfri trial-balance --format json
```

För skript kan `--company-id`, `--year-id` och `--data-dir` användas som
tillfälliga alternativ utan att ändra de sparade valen. Alla kommandon som tar
Bokfri-JSON kan skriva sitt code-first JSON Schema, exempelvis med
`bokfri voucher schema`. Databasformatet kan
kontrolleras med `bokfri database status`; en äldre databas migreras separat
med `bokfri database migrate`, som först skapar och verifierar en full backup.
För explicit normalisering och återställning av kontoplanskatalogen i äldre
normaliserade databaser, se [dokumentationen för normaliserad lagring](docs/normalized-persistence.md).
I en befintlig format 3-databas med aktuellt schema visar `bokfri company registration`
valt företags säte och F-skatt. `--residence Malmö` och `--f-tax true` förhandsgranskar
ändringar; lägg till `--commit` för att spara. Utelämnade fält ändras inte.

`bokfri company identity` visar namn, organisationsnummer och momsregistreringsnummer
för valt företag och år. Förhandsgranska med `--name`, `--corporate-id` eller
`--vat-number` och spara med `--commit`. Utelämnade fält ändras inte; tomma värden
rensar organisations- eller momsregistreringsnumret. Befintlig bokföring eller
historiska dokument spärrar ändringar.

`bokfri company measurement-units` visar viktenhet, volymenhet och vilka fält
som kan ändras. Förhandsgranska med `--weight kg` eller `--volume L`, och spara
med `--commit`. Tomma värden rensar redigerbara fält; utelämnade fält ändras inte.

`bokfri company payment-defaults` visar dröjsmålsränta och påminnelseavgift.
Förhandsgranska med `--interest 8.5` eller `--reminder-fee 60` och spara med
`--commit`. Ett tomt argument rensar standardvärdet; utelämnade fält ändras inte.

`bokfri company document-defaults` visar dokumentstandarderna för valt företag och år.
Exempel: `bokfri company document-defaults --payment-term 'Net 30' --standard-unit st`
förhandsgranskar registrerade värden. Lägg till `--commit` för att spara. Ett tomt
argument rensar motsvarande standardvärde; utelämnade fält och befintliga dokument ändras inte.

`bokfri company vat-rates` visar lagrade momssatser. Förhandsgranska en ändring
med exempelvis `--first 25` och lägg till `--commit` för att spara. Utelämnade
satser och befintliga fakturors lagrade momssatser ändras inte.

`bokfri company payment-details` visar betalningsuppgifter för valt företag.
`--bank`, `--bankgiro`, `--plusgiro`, `--iban` och `--bic` förhandsgranskar
ändringar. Lägg till `--commit` för att spara; ett tomt värde rensar fältet.
Utelämnade fält och befintliga dokument ändras inte.

`bokfri company default-account --role Tax1` visar standardkontot och valbara
konton för valt företag och räkenskapsår i format 3. Lägg till `--account 2612`
för att förhandsgranska och `--commit` för att spara. Samma kontoregler som i
desktop gäller; tidigare verifikationer skrivs inte om.

`bokfri company rounding` visar om försäljningsbelopp avrundas till hela kronor.
Förhandsgranska med `--whole-kronor true` eller `--whole-kronor false` och lägg till
`--commit` för att spara. Ändringar spärras när företaget har försäljningsdokument
eller inbetalningar, så att historiska belopp inte räknas om.

I en befintlig format 3-databas (schema V18 eller senare) listas egna rapporter med
`bokfri own-report list`. Använd rapportens ID, inte rapportnumret, för att visa
budget, utfall och avvikelse för valt företag och räkenskapsår:

```sh
bokfri own-report show --id 1 --from 2026-01-01 --to 2026-12-31 --format json
```

Kommandona läser databasen utan att uppgradera den eller ändra det sparade valet.
Lägg till `--output rapport.pdf` för att även spara rapporten som PDF. Exporten
skriver inte över befintliga filer och kräver en målmapp på ett filsystem med
stöd för hårda länkar.

Skrivande arbetsflöden kan normalt valideras eller förhandsgranskas med
`validate`, `--dry-run` eller genom att utelämna `--commit`. Läs den
[fullständiga CLI-guiden](https://bokfri.viblo.se/help/cli/) för installation,
företags- och årsval, rapporter, JSON-format, fakturor, betalningar, backup, SIE och
felsökning. Den exakta syntaxen för den installerade versionen visas med
`bokfri --help` och `bokfri KOMMANDO --help`.

## Hjälp, support och kontakt

- [Användarhjälp](https://bokfri.viblo.se/help/)
- [Bokfris forum](https://forum.bokfri.viblo.se/) – frågor, erfarenheter och förslag
- [Rapportera ett problem eller föreslå en förbättring](https://github.com/vibloteket/bokfri/issues)
- Kontakt: [vb@viblo.se](mailto:vb@viblo.se)

Forumet kan läsas utan konto; för att skriva behövs ett forumkonto. Det är separat
från Bokfri-programmet, som inte kräver något konto eller någon produktregistrering.

Beskriv operativsystem, Bokfri-version och stegen för att återskapa problemet i
en felrapport. Utvecklingsbyggen visar även Git-commit i versionsinformationen.
Publicera aldrig bokföringsdata, personuppgifter eller andra känsliga uppgifter i
forumet eller i en öppen felrapport.

## Bygga från källkod

### Krav

- JDK 25 eller senare
- Apache Maven 3.6.3 eller senare
- Git på sökvägen (`PATH`) och en Git-utcheckning, så att bygget kan märkas med rätt commit

### Bygg och testa

```sh
mvn clean install
```

Det skapar bland annat den körbara allt-i-ett-JAR-filen i `target/`.
JAR-filens exakta namn följer versionen i `pom.xml`. Ett deterministiskt
PDF-galleri för rapportregressioner kan genereras och jämföras med:

```sh
./scripts/pdf-gallery generate
./scripts/pdf-gallery compare
```

Galleriet hamnar i `target/pdf-gallery/`; `index.html` visar de renderade
sidorna. En avsiktlig visuell förändring kan godkännas med
`./scripts/pdf-gallery approve`, men det kommandot körs aldrig av CI.

Rapportmallarnas enda källträd är `src/main/resources/reports/report/`.
Se [rapportmallarnas beroendekarta](docs/report-templates.md) för hur Java-printers
kopplas till JRXML-filer och hur kartan uppdateras. Fontkällor, licenser och inbäddning dokumenteras i
[rapportfonter](docs/report-fonts.md).

Den aktuella versionen kan köras från projektroten med:

```sh
java -jar target/bokfri-1.3.0-jar-with-dependencies.jar
```

Samma JAR kan starta kommandoradsgränssnittet genom att ett CLI-argument anges:

```sh
java -jar target/bokfri-1.3.0-jar-with-dependencies.jar version
```

Skrivbordsgränssnittet använder Swing. Bygg nya dialoger och paneler i Java,
inte i IntelliJ GUI Designer (`.form`). Befintliga dialoger behåller sina
layoutregler med rutnätsklasserna i `forms_rt`. Bygget behöver inte längre
IntelliJ:s formulärkompilator eller JetBrains Maven-lager.

Några andra användbara kommandon:

```sh
mvn test                 # kör enhets- och integrationstester
mvn checkstyle:check     # kontrollerar kodstil
mvn spotbugs:check       # kör statisk analys
```

Plattformspaketen skapas med `jpackage` via Maven-profilerna och byggs normalt av
GitHub Actions på respektive operativsystem. Se
[`.github/workflows/ci.yml`](.github/workflows/ci.yml) för den aktuella
byggprocessen.

## Flytta data från JFS Accounting, Fribok eller äldre Bokfri

1. Skapa en fullständig säkerhetskopia i den gamla installationen.
2. Behåll originalinstallationen och säkerhetskopian tills innehållet har
   kontrollerats i Bokfri.
3. Installera och starta Bokfri.
4. Återställ säkerhetskopian och kontrollera företag, bokföringsår,
   verifikationer och rapporter.

För att kontrollera en äldre Bokfri-backup utan att ersätta din aktiva databas,
se [återställning till en separat katalog](docs/historical-backup-restore.md).
För en backup i format 3, kontrollera arkivet med `bokfri backup verify --normalized-only --file kopia.zip`.
Det läser inte Java-serialiserade metadata och öppnar ingen databas. Återställ till en ny katalog med
`bokfri backup restore --normalized-only --file kopia.zip --target-data-dir ny-katalog`. Målkatalogen får inte finnas, men dess överordnade katalog
måste finnas. Utan `--commit` förhandsgranskas arkivet och målet. Med `--commit` valideras
schemat i en tillfällig katalog innan kopian installeras. Äldre arkiv avvisas utan
att Java-serialiserade metadata läses; `--overwrite` kan inte användas med detta alternativ.

Direkt migrering från det mycket gamla databasformatet `bookkeeper.db` från
tiden före HSQLDB stöds inte. Sådana data måste först flyttas med en historisk
JFS/Fribok-version som kan läsa formatet och därefter överföras med vanlig
säkerhetskopiering och återställning.

## Projektets bakgrund

Bokfri är en vidareutveckling av [Fribok](https://fribok.org/) och
[JFS Accounting](https://sourceforge.net/projects/jfsaccounting/). Projektet
moderniserar den befintliga Java-kodbasen. Bokfri börjar sin egen publika
versionsserie vid 1.0.0.

Planerat tekniskt arbete hanteras som
[GitHub-issues](https://github.com/vibloteket/bokfri/issues), och användarnära
förändringar dokumenteras i [`CHANGELOG.md`](CHANGELOG.md).

Fler tankar bakom Bokfri finns i Victor ”viblo” Blomqvists inlägg i
SourceForge-tråden
[Moving to GitHub](https://sourceforge.net/p/jfsaccounting/discussion/874230/thread/8f5a9aa8/).

## Licens och erkännanden

Bokfri är fri programvara under GNU General Public License version 3. Se
[`COPYING`](COPYING) för fullständiga licensvillkor och [`CREDITS.md`](CREDITS.md)
för externa resurser och underlag.

## English Summary
Bokfri is a free, open-source accounting application for Swedish associations
and small businesses, with both a graphical desktop interface and a command-line
interface for automation. It runs locally on Windows, macOS, and Linux and
supports vouchers, invoices, Swedish BAS account plans, reports, and SIE/BGMax
import and export. The user interface may be translated, but the accounting
functionality is intended for Sweden.
