# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

Bokfri starts its own version history at 1.0.0. The project is a fork of 
[Fribok](https://fribok.org/) and 
[JFS Accounting](https://sourceforge.net/projects/jfsaccounting/),
diverging from upstream Fribok after version 2.2-SNAPSHOT.

## [Unreleased]

### Added
- **Uttrycklig start i format 3**: `--normalized-desktop <datakatalog>` öppnar den skyddade arbetsytan för en befintlig normaliserad databas. Ordinarie start och standardformat är oförändrade (#466).
- **Betalningsrättelse i skyddat format 3-läge**: Granska och återför en hel uttryckligen länkad betalningsjournal inom samma räkenskapsår. Motjournalen återställer fakturornas saldo utan att skriva om ursprungliga betalnings- eller verifikationsrader eller skicka någon banköverföring (#459).
- **Räntefakturautkast i skyddat format 3-läge**: Granska dröjsmålsränta för en entydig, helt slutbetald kundfaktura och skapa ett obokfört utkast utan lagerpåverkan (#458).
- **Granskade utkastreferenser**: Fyra textfält på obokförda, omarkerat utskrivna kundfakturor och krediter kan granskas och ändras i skyddat GUI utan att belopp, lager eller kopplingar skrivs om. Användaren bekräftar att dokumentet inte har utfärdats (#458).
- **Kopiera kundkredit i skyddat format 3-läge**: Granska en lagerneutral obokförd kopia som behåller kopplingen till en entydig bokförd faktura och endast skapas inom återstående fordran (#458).
- **Hypotetisk momshistorik**: Granska valda sparade täckningspåståenden och möjliga överlapp från ett fryst momsunderlag. Inga påståenden godkänns och ingen bokföring eller periodlåsning utförs (#465).
- **Verifikationsrättelse via CLI i format 3**: Förhandsgranska eller bokför en länkad återföring med `voucher correct` utan att skriva om originalraderna (#465, #329).
- **Verifikationsmallar i skyddat format 3-läge**: Granska en mall och lägg till dess konton i ett obokfört utkast utan att skriva över befintliga rader (#462).
- **Automatkontering i skyddat format 3-läge**: Granska en sparad fördelning och lägg till uttryckliga rader i ett obokfört verifikationsutkast. Resultat med delar av ören avvisas utan avrundning (#462).
- **Budget i skyddat format 3-läge**: Granska och redigera månadsbudget för valt företag och räkenskapsår utan att skriva i huvudboken (#462).
- **Fakturatext i migrerade periodiska serier**: Granska och ändra enbart malltexten och matchande, entydigt väntande texter; redan utgivna delar och belopp bevaras (#460).
- **Egna rapportdefinitioner i skyddat format 3-läge**: Skapa, kopiera, redigera och ta bort rapporter med egna rubriker, kontourval, budgetrader och dimensioner (#461).
- **Migrerade periodiska serier i skyddat format 3-läge**: Granska och flytta entydigt väntande delfakturors datum framåt utan att skriva om mallar, utfärdade delar eller skapade fakturor (#460).
- **Periodiska serier i skyddat format 3-läge**: Skapa och redigera manuella fakturamallar, schemalägg framtida delar och avsluta serier utan att ändra redan genererade fakturor (#460).
- **Offerter i skyddat format 3-läge**: Lista, visa, skapa, redigera, kopiera och ta bort offerter utan lager- eller bokföringsändringar (#454).
- **Kundorder i skyddat format 3-läge**: Lista och visa kundorder, skapa order med flera rader och redigera order som inte är fakturakopplade (#453).
- **Konvertering i skyddat format 3-läge**: Granska och konvertera en sparad offert till order och en sparad kundorder till obokfört fakturautkast (#455).
- **Register-Excel i skyddat format 3-läge**: Granska och importera kunder och artiklar från XLSX i en transaktion, eller exportera valt företags register till en ny fil (#452).
- **Artikelregister i skyddat format 3-läge**: Skapa artiklar, redigera priser och lagerinställningar samt ta bort artiklar utan referenser. Sparade dokumentrader ändras inte (#451).
- **Fristående utleverans i skyddat format 3-läge**: Granska lagersaldot och bekräfta en utleverans utan orderkoppling eller bokföring.
- **Inventering i skyddat format 3-läge**: Granska tidigare lagersaldo, räknat antal och differens för en artikel innan inventeringen sparas.
- **Flerradsinventering och lagerrättelser i skyddat format 3-läge**: Granska och spara flera artiklar i en inventering, eller återför ett dokument med separat, spårbar justering som inte skriver över originalet (#457).
- **Lagerhistorik i skyddat format 3-läge**: Granska sparade inventeringar och utleveranser utan att ändra lagret.
- **Leverantörsfakturautkast i skyddat format 3-läge**: Granska fakturauppgifter och skapa ett obokfört utkast från vald inleverans, utan att lagret räknas upp igen. Den kopplade fakturan visas i inleveranshistoriken.
- **Lageröversikt i skyddat format 3-läge**: Se fysiskt, reserverat, disponibelt och beställt antal för valt företag utan att ändra lagret.
- **Annullera restantal i skyddat format 3-läge**: Avsluta återstående antal på en inköpsorder utan att ändra lagersaldo eller tidigare inleveranser.
- **Fakturaunderlag i skyddat format 3-läge**: Granska mottagna antal och belopp till lagrat orderpris för en vald inleverans, utan att skapa en faktura eller beräkna moms.
- **Ändra obokförd betalning i skyddat format 3-läge**: Granska och uppdatera fakturaallokeringar atomärt utan att ändra betalningens nummer eller bokförd historik (#459).
- **Bankavgift i skyddat format 3-läge**: Granska och lägg till, ändra eller ta bort en balanserad bankavgift före betalningsjournal, utan att ändra fakturaallokeringarna (#459).
- **Betalningsjournaler i skyddat format 3-läge**: Nya journaler lagrar uttryckliga länkar mellan betalningar och huvudboksverifikation. Äldre länkar gissas inte; generisk verifikationsrättelse spärras för länkade journaler (#459).
- **Projekt och uppslag i skyddat format 3-läge**: Underhåll företagets projekt och resultatenheter samt de gemensamma katalogerna för enheter och betalnings- och leveransvillkor (#464).
- **Inleveranshistorik i skyddat format 3-läge**: Se sparade inleveranser per inköpsorder, även när ordern är färdig. Äldre inleveranser visas utan gissade orderrader.
- **Kopiera inköpsorder i skyddat format 3-läge**: Kopiera sparade orderrader till ett osparat utkast utan att föra över gamla inleverans- eller fakturakopplingar (#456).
- **Konteringsmallar i skyddat format 3-läge**: Underhåll företagets verifikationsmallar och automatkonteringar utan att ändra huvudboken (#462).
- **Kontoplansmallar i skyddat format 3-läge**: Granska, kopiera, byta namn på och ta bort mallar i den gemensamma katalogen utan att ändra befintliga räkenskapsår (#463).
- **Kontoborttagning i skyddat format 3-läge**: Granska och ta bort ett oanvänt konto endast i senaste obokförda året; bokföring, momsevidens och referenser i hela databasen blockerar borttagning (#463).
- **Räkenskapsår i skyddat format 3-läge**: Granska och utöka datumen för det senaste obokförda året utan budget, ingående balans eller momsevidens; välj året på nytt efter ändringen (#463).
- **Radera oanvänt räkenskapsår i skyddat format 3-läge**: Granska och bekräfta borttagning av senaste obokförda året och dess kontoplan; bokföring, balans, budget, momsevidens eller företagsdokument blockerar (#463).
- **Borttagning av tomt företag i skyddat format 3-läge**: Granska och ta bort ett företag utan räkenskapsår eller andra företagsposter. Befintliga register, inställningsrader och historik blockerar borttagningen (#463).
- **Inköp i skyddat format 3-läge**: Skapa en inköpsorder med flera lagerartiklar, ta emot hela ordern eller delar av den och se kvarstående antal per orderrad. Inleveransen bokför ingen faktura.
- **Leverantörsregister i skyddat format 3-läge**: Skapa en leverantör i valt företag med nummer, namn och frivilliga kontaktuppgifter. Utbetalningsnummer tilldelas automatiskt och leverantörsnummer som redan används i registret eller historiken avvisas (#75).
- **Periodiska fakturor i skyddat format 3-läge**: Granska en väntande delfaktura och skapa den obokförd med ett valt fakturadatum (#75).
- **Återställ format 3 till en ny katalog**: CLI-alternativet `backup restore --normalized-only` ersätter inte befintliga kataloger och läser inte serialiserade metadata (#75).
- **Egna rapporter i CLI för format 3**: `own-report list` listar rapport-ID:n och `own-report show` visar budget, utfall och avvikelse utan att skriva till databasen. Med `--output rapport.pdf` kan rapporten också sparas som PDF utan att skriva över en befintlig fil (#75).
- **Bokfri Portable för Windows**: Kör GUI och CLI från en uppackad ZIP med medföljande Java och en gemensam, flyttbar datamapp (#344).
- **Valbar installationsmapp i Windows**: Välj var programmet installeras i MSI-guiden. Uppgraderingar behåller den valda mappen; bokföringsdata ligger kvar på sin vanliga plats (#343).

### Changed
- **CI**: CLI-testet av den byggda JAR-filen använder en tillfällig Java 25-cache och C1-kompilering (#368).
- **PDF-tester**: Undvik väntan på låsfilen vid upprepade exportförsök i isolerade testdatabaser.
- **Tester**: Tog bort fasta väntetider för synkrona databasutlösare och kontrollerar nekad omladdning direkt i Swing.
- **Tester**: Återställnings- och CLI-tester använder isolerade databaskopior. JaCoCo mäter projektets egna paket.
- **Java**: Bokfri byggs nu med Java 25 LTS och distributionspaketen inkluderar Java 25.
- **Bygge**: Tog bort IntelliJ:s formulärkompilator och dess oanvända beroenden. Swing-layouten är oförändrad.
- **Skrivbordsgränssnittet**: Swing-formulären byggs nu direkt i Java i stället för från IntelliJ GUI Designer-filer (#48).
- **Kundregister i skyddat format 3-läge**: Skapa kunder och redigera identitet, adresser och kundinställningar. Byt kundnummer eller ta bort kunden bara om numret inte används i företagets dokumenthistorik. Sparade dokument ändras inte (#449).
- **Artikelregister i skyddat format 3-läge**: Redigera artikelns grundbeskrivning utan att ändra priser, lager, översättningar eller tidigare dokument (#75).
- **Leverantörsregister i skyddat format 3-läge**: Redigera namn, kontaktperson och postadress utan att ändra leverantörsnummer, betalningsuppgifter eller historiska dokument (#75).
- **Egna rapporter i format 3**: I den skyddade rapportvyn kan rapportens titel ändras utan att ändra innehållet eller budgeten. Om definitionen har ändrats sedan den lästes måste titeln läsas in igen (#75).
- **Leverantörsregister i skyddat format 3-läge**: Granska ändringar i betalningsuppgifter och förval före sparning. Borttagning kräver separat bekräftelse och spärras om leverantören används av fakturor, inköpsorder eller artiklar (#450).

### Fixed
- **Windows-CI**: Format 3-tester stänger HSQLDB även efter återöppning, så att temporära databasfiler inte förblir låsta (#75).
- **Tal i GUI:t**: Skriv komma eller punkt för decimaler och mellanslag för tusental. Tal visas på svenskt sätt oavsett datorns region, och ogiltig inmatning avvisas utan felaktig omtolkning (#237).
- **Datum och belopp i PDF**: Räkenskapsschemat och svenska standardrapporter använder svensk beloppsformatering och tydliga datum i gemensamma rapporthuvuden, oberoende av datorns språk (#304).
- **Paketerad CLI**: Utvecklingsbyggets CLI använder samma separata datamapp som dess grafiska gränssnitt, inte den ordinarie utgåvans datamapp.
- **Säkerhetskopiering i CLI för format 3**: HSQLDB tar en sammanhängande ögonblicksbild medan databasen är låst. Säkerhetskopian får inte skrivas i den aktiva databaskatalogen (#75).
- **Leverantörskredit i format 3**: CLI och GUI använder samma validering. CLI avvisar tvetydiga fakturanummer, kreditdatum utanför valt räkenskapsår och belopp över återstående saldo (#75).
- **CLI och databasformat**: Bokfri vägrar öppna databaser med ett nyare format än programmet stöder (#75).

## [1.3.0] - 2026-12-25

### Added
- **Räkna i verifikatets beloppsfält**: Skriv t.ex. `(100+50)/2` direkt i debet eller kredit, utan inledande `=`. Enter eller Tab använder resultatet; Esc behåller föregående belopp (#174).
- **SRU-mappning under Register**: Granska och spara företagsförslag för det aktiva året utan att skapa ett räkenskapsschema. Samma kopplingar kan sedan användas i rapportens granskningsvy (#268).
- **Granskat NE-underlag i Räkenskapsschema**: Stöd för både förenklat och vanligt årsbokslut med separata BAS-kataloger och granskade B- och R-fält (#268). Se `docs/ne-account-diagram.md`.
- **Granskat INK4-underlag i Räkenskapsschema**: Egen BAS-katalog för handelsbolag och kommanditbolag med gruppnettning, granskade inköpskopplingar och avstämning av delägarnas bokförda resultat (#268). Se `docs/ink4-account-diagram.md`.
- **Granskat INK3-underlag i Räkenskapsschema**: Egen versionsbunden BAS-katalog, granskning av föreningens intäktskopplingar och avstämning av årets resultat för vald deklarationstyp INK3 (#268). SIE-export och kontokoder ändras inte. Se `docs/ink3-account-diagram.md`.
- **Granskat INK2-underlag i Räkenskapsschema**: Fyrställiga BAS-fält med versionsbunden källa, gruppnettning och uttryckliga företagsval. Olösta kopplingar och avvikande årsresultat stoppar utskrift; granskade val kan sparas som förslag utan att kontonas SRU-koder eller bokföringen ändras. PDF visar källa, år, valuta och kopplingsunderlag. INK2 måste vara vald i företagsinställningarna; SIE-exporten hanteras separat i #268. Se `docs/ink2-account-diagram.md`.

### Changed
- **Sammanhängande rapportförhandsvisning**: Rulla mellan rapportsidor utan att klicka på sidpilarna. Pilarna finns kvar som genvägar, och zoom behåller läspositionen (#306).
- **Räkenskapsschema**: Företag, räkenskapsår och valuta visas i rapporthuvudet. BAS-källans länk och kontrollsumma ligger sist (#268).
- **SRU-granskning**: Välj koppling direkt i en synlig rullista. **Skapa underlag** ersätter den extra bekräftelserutan, utan att ta bort valideringen (#268).
- **Byggmärkning**: Statusraden och Om Bokfri visar paketets version och kort commit-hash. Dev-byggen heter `Bokfri-dev`; ordinarie utgåvor behåller namnet `Bokfri` (#300).
- **Deklarationstyp**: Kryssa i rekommenderat läge för att följa bolagsformen, eller välj själv i listan. Befintliga företag behåller manuellt läge.
- **Kontoplaner (mallar)** flyttas från Arkiv till Register, bredvid det aktiva årets kontoplan och SRU-mappningen.
- **Överskådligare företagsinställningar**: Grunduppgifter samlar företagsidentitet och kontaktuppgifter. Villkor, ränta, valuta, leverans, bankuppgifter, e-postserver och avrundning finns under Fakturering och betalning. Bolagsform och deklarationstyp kan anges separat, med uttryckligt accepterade förslag och Ej angiven för befintliga företag. Kontoplan, bokföring, momsberäkningar och SRU-kopplingar ändras inte (#279).
- **Anpassad inställningsdialog**: Navigeringen dimensioneras efter sidnamn och textstorlek; dialogen ryms på skärmen, långa sidor går att rulla och tangentbordsfokus hålls synligt. Spara/Avbryt kräver ingen manuell förstoring (#279).
- **Tydligare fakturaavrundning**: Företagsinställningen heter nu ”Avrunda slutsumman till hela kronor”, där kryss betyder aktiverad avrundning. Befintliga sparade värden behåller samma betydelse och etiketten anger att avrundningen gäller försäljningsdokument. Ingen avrundningsalgoritm ändras (#278). Placering och större layoutförändringar hanteras separat i #279.

### Fixed
- **Kundfaktura**: Konton och moms visar bara relevanta konton. Försäljningskonto väljs per fakturarad under Fakturauppgifter (#299).
- **Ingående balans**: Överföring stoppas om utgående balans inte balanserar före avrundning eller om ett konto med saldo saknas som balanskonto i det nya året. Kontrollera tidigare överföringar genom att jämföra föregående års UB med årets IB.
- **SIE-export**: Varnar för skillnader mellan UB och IB per konto utan att ändra saldon. Verifikationer som inte balanserar före avrundning stoppar exporten även när avrundningsrader tillåts.
- **Omsättningsrapporter**: Månadsrader och summor tar med fakturor och krediter inom hela det valda datumintervallet, även vid delmånader och när slutdatumet är den första i en månad (#158).
- **Återställning av hela databasen**: Bokfri varnar innan nuvarande data ersätts och visar en kvittens först när den återställda databasen har öppnats. Vid fel visas ett felmeddelande i stället (#283).
- **Kundfakturaverifikat**: Nya verifikat får inte momsrader för momssatser med nollbelopp, så datum och beskrivning kan ändras utan att först stryka sådana rader. Redan bokförda verifikat ändras inte (#287).
- **Tydligare momsperiod**: Inställningen finns nu under Moms med valen Månad, Kvartal och År. Rapportdialogen föreslår avslutad kalendermånad/kalenderkvartal eller ett känt avslutat räkenskapsårs faktiska datum, inte ett rullande antal månader. Okända äldre värden eller osäker årshistorik kräver manuell granskning; datum utanför aktivt bokföringsår kan inte godkännas. Befintliga giltiga värden och momsberäkningar ändras inte (#5). Se `docs/vat-periods.md`.
- **BAS 2026 – momskopplingar och SIE-export**: Sexton konton för EU-/utlandsköp, import och försäljning har fått uttryckliga momskoder i de fem fullständiga medföljande kontoplanerna. SIE-exporten skriver inte längre ofullständiga `#SRU`-rader för tomma koder (#268). Befintliga sparade kontoplaner och år ändras inte automatiskt. SRU-kopplingar med flera möjliga BAS-koder lämnas fortsatt tomma; fullständig SRU-mappning är inte löst. Se `docs/bas-2026-mappings.md` för granskning och uppdateringsråd.
- **Momsavräkning vid omvänd skattskyldighet**: Momskoderna U1MI, U2MI och U3MI tas nu med när momsavräkningsverifikationen skapas och momsnettot beräknas. Utgående moms nollas därmed även för dessa konton, utan felaktig momsfordran när ingående och utgående moms tar ut varandra (#269). Befintliga verifikationer och kontoplanernas momskoder ändras inte.
- **Fakturarader**: Den senaste ändringen sparas även utan Enter. Om ändringen inte kan sparas hålls dialogen öppen (#274).
- Kundfakturans dialog anpassas till skärmen så att Spara och Avbryt är åtkomliga även på mindre skärmar.
- Sökbara listor behåller tangentbordsfokus. På macOS försvinner inte längre det första tecknet när du börjar skriva ett konto eller belopp.
- Listorna över verifikationer och kundfakturor uppdateras direkt efter ändringar.
- SIE-importen behåller lediga verifikationsnummer och tilldelar ett nytt nummer när det saknas eller redan används.
- Rättat ett problem som kunde få programmet att låsa sig när ett företag togs bort.

### CLI compatibility

- Remove automatic `@argument-file` expansion. Normal `--file` inputs are unchanged.
- Reject repeated value-bearing options across the entire command invocation, including repetitions with the same value.
  Repeated boolean switches remain allowed.
- Use tabular CLI help and report unknown options or extra arguments even when `--help` is present (exit 2).
  Valid help still works without otherwise-required inputs and exits 0.

## [1.2.1] - 2026-11-30

### Fixed
- New vouchers appear in the open bookkeeping list immediately after saving, without restarting Bokfri (#266).
  Database triggers are installed and removed individually, unexpected registration failures are surfaced, and
  voucher callbacks run synchronously while Swing list updates are dispatched on the event-dispatch thread.
- Full GUI backups now use a consistent HSQLDB snapshot, include only the database files produced by the engine, and publish completed archives only. Backup failures are reported instead of being recorded as successful.

## [1.2.0] - 2026-09-13

### Added
- CI now starts and paints the packaged Swing application on Linux, Windows, and macOS before
  publishing artifacts, catching platform-specific Look & Feel and runtime startup failures.
- The CLI and graphical interface now import and export all six structured `.xlsx` data types—account
  plans, customers, products, suppliers, vouchers, and voucher templates—through shared,
  GUI-independent fastexcel services. JExcelAPI and its Log4j 1.2 dependency have been removed.
- The untested custom XML customer/product exchange and E-butik.se customer import have been
  removed; modern order exchange is tracked separately.

### Fixed
- Linux keeps its traditional Plastic3D appearance on all desktop environments, without requesting
  the Windows-only JGoodies font policy that previously caused a startup failure.
- Windows Look & Feel fonts no longer shrink inversely with Display Scale; tables and compact input
  controls retain readable text and font-derived dimensions at 125%, 150%, and higher scaling.
- Report previews now render at the display's device-pixel scale while retaining their logical zoom,
  keeping text and lines sharp on HiDPI displays and when moving between differently scaled monitors.
- Historical invoice and credit-invoice rows without a stored VAT code are now treated as tax-free
  during balance calculation instead of preventing the application from starting.
- Sales documents with a missing 12% tax-rate value now use the standard default instead of
  failing during invoice printing.
- Unexpected failures from progress operations now use the copyable diagnostic dialog and are
  always written to the GUI log with their full stack trace.

### Changed
- HSQLDB has been upgraded from 1.8.0.10 to the 2.5.0 compatibility bridge. Legacy catalogs are
  upgraded on a staged copy after a verified rollback archive is created, while the original
  catalog is retained. Backup and cleanup flows now include HSQLDB's `.lobs` file.
- Report preview exports now use PDF as the single presentation and archive format. The legacy
  HTML, RTF, and layout-oriented XLS options have been removed; dedicated Excel workflows remain.
- The report engine now uses JasperReports 7.0.8 with reproducibly converted JRXML/JRTX sources;
  the complete PDF gallery remains pixel-identical to the JasperReports 6.21.5 baseline.
- Report rendering and PDF export now have a shared headless service boundary; invoice GUI preview,
  invoice CLI export, and balance-report rendering use the same incremental adapter pattern.
- Reports now use bundled, PDF-embedded DejaVu Sans fonts on every platform;
  OCR invoices use a separately licensed and embedded OCR-B font.
- Report templates now have one canonical source tree under Maven resources; the
  unused duplicate tree and checked-in compiled reports have been removed, and CI
  compiles every reachable JRXML template.
- The CLI can export customer-invoice journals and VAT reports as PDF with the
  same `--output` and `--overwrite` behavior as other report commands.
- Invoice PDF export supports the OCR variant, delivery notes with or without
  prices, and picking lists; the sales report is also available headlessly.
- The deterministic gallery covers English invoices and invoices with an embedded
  company logo; company JSON input accepts the existing optional logotype path.
- Customer inpayment journals and lists, accounts receivable, and customer-claim
  reports can now be exported headlessly and are covered before and after payment.
- Supplier invoice and credit-invoice journals, outpayment journals and lists,
  accounts payable, and supplier-debt reports can now be exported headlessly.
- Customer and supplier invoice registers, credit-invoice registers, and the
  supplier register can now be exported as PDF from their CLI list commands.
- Product lists, selected account plans, customer revenue, and product revenue
  can now be exported headlessly and are included in the deterministic gallery.
- VAT control, monthly sales values, and supplier revenue can now be exported
  headlessly and are covered by the deterministic gallery.
- The deterministic gallery covers empty and negative financial reports, wrapped
  long descriptions in the general ledger, and VAT reports with all domestic rates.
- Outstanding entered invoices can now be exported as deterministic payment
  reminders for an explicit reminder date. Reminder PDFs use maintainable shared
  styles, vertically flowing invoice blocks, and non-overlapping totals.
- Report fragments now preserve external Jasper style templates, and compiled
  report caches are invalidated when either their JRXML source or shared styles change.
- The deterministic PDF gallery now covers the invoice journal, its committed
  voucher, the voucher list, and the VAT report with semantic balance and VAT-box checks.
- BAS 2026 standard sales accounts 3001–3004 now carry the VAT report codes implied
  by their account names, so domestic sales reach the correct taxable-sales box.

## [1.1.1] - 2026-08-20

### Changed
- GUI logs now live below Bokfri's platform data directory, keeping release and development
  logs separate. The About dialog shows the log path and can open its folder or copy the path.
  Unexpected technical errors provide copyable diagnostics, full stack traces, and a direct
  link to the log folder while ordinary validation messages remain concise.
- GUI forms now keep their OK buttons actionable and explain missing or invalid
  input when saving, instead of silently disabling the action. Structured validators
  show all detected problems for customers, products, invoices, payments, and vouchers.
- Replaced the overlapping `paths`, `doctor`, `company current`, and `year current`
  CLI commands with one `bokfri status` overview that validates the selected company
  and accounting year and returns a failing exit code for incomplete or broken state.
- Recreating the currently selected demo company now selects its replacement and
  current accounting year instead of leaving a stale selection.
- Accounting years are sorted newest first in the GUI and CLI, and the selected
  company and year are marked consistently in CLI lists.
- `account list --filter TEXT` now filters the selected year's accounts by number
  or description using case-insensitive substring matching.
- `company list` and `year list` now mark the effective selection consistently with
  a compact `*` column; company JSON rows also expose `selected: true|false`.
- Human-readable CLI lists and financial reports now use shared content-sized columns,
  headings, and right-aligned numbers instead of inconsistent tab stops. JSON output
  remains unchanged for integrations.
- `bokfri status` now reports the effective CLI log path. Unexpected CLI failures write
  full diagnostics to `logs/bokfri-cli.log`, return exit code 70, and can print the same
  details with `--verbose`; expected command errors remain concise and script-friendly.
- Sales, delivery-note, and picking-list reports now accept decimal product quantities
  and preserve exact decimal arithmetic when calculating total weight and volume.
- CLI commands backed by GUI reports can now write the same Jasper reports as PDF:
  balance sheet, income statement, general ledger, voucher lists, individual vouchers,
  and credit invoices. `--format text|json` still controls stdout, while `--output`
  creates the PDF and `--overwrite` protects existing files.
- Installers now bundle a compressed, minimal Java runtime and stage only the production
  fat JAR for `jpackage`. Release artifacts are about 30–35% smaller than in 1.1.0.
- Removed the unused Jackson YAML dependency and its transitive SnakeYAML dependency.

## [1.1.0] - 2026-08-16

### Changed
- SIE import and export now keep decimal amounts out of binary floating-point conversions,
  and CLI monetary output consistently uses two decimals while quantities, rates, and other
  non-monetary decimals retain their actual precision.
- Carry-forward rounds new opening balances to two decimals and explicitly previews any
  largest-remainder öre adjustment needed to preserve balance. SIE export likewise detects
  two-decimal voucher differences and requires approval before adding disclosed, export-only
  rounding rows; stored historical vouchers are never changed.
- Customer invoice, credit-invoice, order, tender, and periodic-invoice rows now support
  decimal quantities such as `0.5` hours; stock-tracked products still require whole units.
- Bokfri data format 2 is now the sole write format. Opening format 1 requires explicit
  approval, creates and verifies a full backup, and then migrates before normal loading;
  CLI users inspect and migrate it explicitly with `database status` and `database migrate`.
- Voucher rows created with an account now retain its account number after persistence;
  demo vouchers therefore appear in balances and CLI output with correct totals and accounts.
- Voucher list/show text now includes both debit and credit totals plus account descriptions.
- Financial report commands now render their rows, totals, periods, and balances
  in text mode instead of only printing a generic “generated” confirmation.
- CLI text and logs now use the active terminal charset, and plain-text date ranges
  use an ASCII hyphen for reliable rendering in Windows consoles.
- Packaged CLI launchers now favor faster startup with `-XX:TieredStopAtLevel=1`;
  the long-running GUI launcher retains the JVM's normal optimization strategy.
- Database migration is now a dedicated `bokfri database migrate` operation instead
  of a global `--migrate` option inherited by every CLI command; `database status`
  reports the detected and supported formats without normal database startup.
- CLI and GUI now share the selected company and accounting year. The public
  context concept has been replaced by `company current|use` and `year current|use`;
  `--company-id`, `--year-id`, and `--data-dir` remain per-command overrides.
- The bundled demo company is now generated through Bokfri's Java services instead
  of serialized SQL, with completed 2025/26 and ongoing 2026/27 accounting years.
- Windows MSI packages now install `bokfri` (`bokfri-dev` for development builds)
  on the system PATH, use stable channel-specific upgrade identities, and verify
  command discovery plus exact PATH cleanup during uninstall in CI.
- Global CLI options now work before or after nested commands. VAT, trial balance,
  income statement, and general-ledger reports default to the full selected
  accounting year; balance sheet and account balance default to its final day.

### Added
- Added code-first JSON Schema Draft 2020-12 output through `schema` under every
  CLI command that accepts Bokfri JSON input. Schemas are generated at runtime
  from the same Jackson input classes and structural validation annotations used
  when reading input, require no database, and have stable versioned `$id` values.
- Added application-level database format metadata and startup compatibility checks;
  databases from newer unsupported Bokfri formats are rejected before normal loading.
- Added versioned JSON manifests to new full backups while retaining verification
  and restore support for legacy v1.0.1 backups without manifests.
- Added checked-in v1.0.1 database and backup fixtures plus integration tests for
  direct opening and backup verification, restoration, and opening.
- Added GUI and `bokfri demo recreate [--commit]` actions for safely replacing
  recognized current or legacy demo companies while preserving all other companies.
- Added privacy-friendly GoatCounter visitor statistics to the website and help pages.
- Added the first headless CLI slice with version, path, diagnostics, shared
  company/year selection, and read-only company and accounting-year commands.
- Added text and JSON output plus explicit per-command data, company, and year
  overrides for scripts, CI, and agent-driven automation.
- Added account and voucher inspection plus JSON-based manual voucher
  validation, dry runs, and creation through a shared UI-independent validation
  and application service.
- Added direct CLI routing: launching Bokfri without arguments opens the GUI,
  while `--help`, `context`, `voucher`, and other arguments invoke the CLI.
- Added packaged CLI launchers, including a Windows console launcher, and CI
  coverage for native launchers plus the finished Linux AppImage.
- Added Windows MSI acceptance coverage that silently installs the package,
  runs the complete CLI black-box scenario against the installed launcher,
  uninstalls it, and verifies that program files are removed without deleting
  Bokfri user data.
- Added opening-balance show/validate/set and balance-only carry-forward between
  accounting years, with preview by default and explicit commit.
- Added company creation, account-plan discovery, and accounting-year creation
  commands so automated scenarios can bootstrap their own bookkeeping context.
- Added headless VAT report calculation and explicit VAT settlement
  preview/commit using Bokfri's existing VAT codes and settlement accounts.
- Added supplier outpayment list/show, JSON validation and creation, and
  period-based outpayment journal preview/commit with balance checks.
- Added supplier-invoice list/show, JSON validation and creation, and
  period-based supplier-invoice journal preview/commit.
- Added supplier list/show and JSON validation, dry runs, and creation with
  company defaults and automatic unique outpayment numbering.
- Added customer inpayment list/show, JSON validation and creation, and
  period-based inpayment journal preview/commit with invoice balance checks.
- Added preview and commit support for period-based customer-invoice journals,
  preserving Bokfris existing model of one compressed voucher per journal.
- Added headless customer-invoice PDF export with language selection, safe
  overwrite handling, and cross-platform black-box verification of the actual
  PDF artifact.
- Added JSON-only product validation, dry runs, and creation with company
  defaults, explicit VAT/account references, and shared service validation for
  Swing and CLI.
- Added JSON-only customer-invoice validation, dry runs, and creation with
  existing customer/product references, inherited defaults, posting previews,
  and shared service validation for Swing and CLI.
- Added JSON-only customer validation, dry runs, and creation with optional
  schema version, company-derived defaults, structured validation errors, and
  text output by default with explicit JSON output for automation.
- Added read-only customer, product, and customer-invoice list/show commands,
  including invoice totals, status, and posting source rows in JSON output.
- Added a cross-platform CI black-box test that launches the assembled fat JAR
  and verifies shared selections, JSON contracts, account/year lookup, voucher
  validation, dry runs, creation, list/show round trips, and stable errors.
- Expanded the black-box scenario into an isolated full accounting year: it now
  creates its own company and 2026 year, runs opening balances, sales,
  purchases, payments, VAT and manual vouchers there, then creates 2027 and
  verifies carry-forward into its opening balance.
- Added CLI full-backup creation, history listing, archive verification, and
  preview-first restore to a selected data directory with protected replacement.
- Added headless SIE export for the selected company and accounting year in SIE
  types 1, 2, 3, and 4E, with IBM-437 encoding and safe output handling.
- Added CLI trial balance, balance sheet, income statement, general ledger, and
  point-in-time account balance reports with JSON rows and financial control totals.
- Added supplier credit-invoice CLI commands for validation, dry-run creation,
  partial or full crediting, inspection, and journal booking.
- Added customer credit-invoice CLI commands for validation, dry-run creation,
  partial or full crediting of booked invoices, inspection, and journal booking.
- Added CLI SIE import with non-mutating preview by default, explicit commit,
  full-year or voucher-only modes, and SHA-256 import history stored separately
  from the immutable source file. GUI imports now use the same immutable-source
  behavior and shared import history.

### Fixed
- `-h` and `--help` now work consistently on every CLI command and nested
  subcommand, without requiring the command's normal positional arguments or options.
- Expanded packaged CLI regression coverage for missing selections, out-of-year
  reports, unbalanced vouchers, invalid credits, and non-mutating previews.
- Prevented customer invoices from being created or edited without a valid sales
  account from the selected accounting year, in both Swing and the CLI.
- Initialized standard accounts for companies created through the CLI, matching
  GUI-created companies so journals, payments and VAT work without demo data.

## [1.0.1] - 2026-08-01

### Added
- Added practical getting-started guides for choosing an account plan, creating
  a company and accounting year, entering opening balances, and recording the
  first voucher.
- Added invoice rendering tests covering long invoices and OCR payment details.
- Added this documented release procedure for future Bokfri releases.

### Changed
- Replaced deprecated `Locale` constructors and string-based process execution
  with their modern Java equivalents.
- Moved the minimum Maven version check to Maven Enforcer and removed an
  unsupported assembly-plugin option, eliminating build-configuration warnings.
- Completed generic typing of the remaining Swing models, renderers, editors,
  selection listeners, and report data sources so the Java build compiles
  without unchecked-operation warnings.
- Marked the few unavoidable type-erasure boundaries explicitly instead of
  hiding unrelated unchecked operations.

- Updated new-company defaults for BAS 2026, including input VAT account 2641,
  VAT settlement accounts 1650 and 2650, and the standard bank account 1930.
- Simplified invoice layouts by removing obsolete QR payment fields and keeping
  totals below all line items, including on multi-page invoices.
- Improved OCR payment details with clearer Swedish wording and placement.

### Fixed
- Restored loading of legacy XML menu definitions.
- Restored loading of voucher templates created before the `java.time`
  migration.
- Replaced an existing voucher template with the same name instead of creating
  duplicates, with a confirmation prompt before replacement.
- Corrected VAT settlement voucher generation so BAS 2026 uses accounts 1650
  and 2650, a missing account selection cannot silently become account 1010,
  and VAT balances are summed before whole-krona rounding.
- Normalized legacy floating-point noise in entered amounts before VAT
  settlement rounding, preventing false one-krona adjustments.
- Removed stale `java.util.Date` expectations from report headers, payment
  journals, reminder rows, and VAT report/dialog flows; report dates are now
  supplied and formatted directly from `java.time` values.
- Changed the fallback account for input VAT on supplier invoices from the
  group account 2640 to the standard posting account 2641. Explicitly selected
  company defaults remain unchanged.

## [1.0.0] - 2026-07-27

### Added
- Bokfri branding, package metadata, application icons, and a portable SVG
  logo across the app and project website.
- A responsive Bokfri website at `https://bokfri.viblo.se/` with product
  information, platform-specific download links, contact information, and
  GitHub Pages deployment.
- Browser-based online help with search, section navigation, breadcrumbs, and
  previous/next links, generated from the application's Swedish help content.
- Six bundled BAS 2026 account plans for Swedish companies, associations, and
  sole traders, including a reduced K1 plan with report codes.
- A checksum-pinned standalone account-plan generator and review reports for
  reproducible annual BAS, VAT, and SRU updates.
- Integration tests that import every bundled BAS 2026 plan, verify repeat
  imports are idempotent, and check selected VAT, SRU, and report mappings.
- Git commit metadata in the displayed application version to identify the
  exact development build in support and bug reports.
- Modernization plan (`MODERNIZATION.md`) documenting a phased approach to
  bring the codebase from Java 5/6-era style to modern Java.
- `AGENTS.md` with build, test, lint commands and code style guidelines for
  AI-assisted development.
- Checkstyle configuration (`checkstyle.xml`) enforcing project code style
  guidelines (Phase 7 Step 34).
- SpotBugs static analysis replacing abandoned FindBugs (Phase 7 Step 35).
- JaCoCo code coverage reporting with 5.3% baseline (Phase 7 Step 36).
- CI quality gates: Checkstyle and coverage report upload on PRs (Phase 7
  Step 37).
- GitHub Actions CI/CD workflow (`ci.yml`):
  - Pull request builds and tests on Ubuntu, Windows, and macOS with JDK 21.
  - Development and tagged builds on `main` for Linux, Windows, and macOS.
  - Native package creation via jpackage (AppImage, MSI, DMG).
  - Upload of platform packages as workflow artifacts.
- AppImage build support for Linux distribution.
- JUnit 5 test foundation with Maven Surefire integration, test infrastructure
  utilities (`TestDBHelper`, `TestLauncher`), and initial core tests for
  `SSNewCompany`, `SSDB`, and `SSVoucher` (PR #3).
- Core business logic tests for `SSAccountPlan`, `SSNewAccountingYear`,
  `SSVoucherMath`, and `SSBudget` (PR #5).
- Database integration tests for SSDB CRUD operations covering invoices,
  suppliers, customers, products, and vouchers (PR #6, #7).
- `SSDateUtil` adapter class bridging `java.util.Date` and `java.time`
  (Phase 3 Step 15) (PR #9).

### Changed
- Started Bokfri's independent version history at 1.0.0, separate from the
  inherited JFS Accounting version sequence.
- Replaced the legacy bundled account-plan selection with six current BAS 2026
  plans while retaining reviewed Bokfri VAT mappings where unambiguous.
- Moved general help from the embedded JavaHelp window to the system browser
  and linked it to the maintained online documentation.
- Updated the Help menu, support, release, and About links to the Bokfri
  website and GitHub project.
- Reworked the published Swedish help for UTF-8, responsive mobile navigation,
  clearer section names, corrected SIE labels, and consistent Bokfri styling.
- Migrated the active CI and Pages deployment from Codeberg/Forgejo to GitHub,
  with `main` as the development branch and `bokfri.viblo.se` as the custom
  website domain.
- Cleaned up Maven dependency analysis by declaring the activation API used by
  mail attachments, splitting JUnit 5 test API/runtime dependencies, and
  documenting runtime-only analyzer ignores for Logback and the JUnit engine.
- Polished Help menu wording: `Rapportera problem...` and
  `Hämta senaste version...` better describe the linked GitHub pages.
- Isolated `Bokfri Dev` packaged builds to a separate `bokfri-dev` user
  data/config directory so dev builds no longer share storage with release builds.
- Package main-branch Linux AppImage and macOS DMG builds as `Bokfri Dev`,
  matching the Windows MSI dev-channel naming for side-by-side tester installs.
- Restored backup create/restore compatibility after the `SSBackup` metadata
  date migration by making serialized `backup.info` and `backup.history`
  files readable across both legacy `Date` and `LocalDateTime` formats.
- Modernized Java syntax (Phase 1): replaced anonymous inner classes with
  lambdas, added diamond operator, converted loops to streams, adopted
  try-with-resources for I/O (PR #4).
- Replaced `System.out`/`System.err`/`printStackTrace` calls with SLF4J
  logging backed by Logback (Phase 2) (PR #8).
- Updated `MODERNIZATION.md` to reflect current progress through Phase 3.5
  (PR #13).
- Migrated domain model date fields from `java.util.Date` to `LocalDate`
  (Phase 3 Step 16) (PR #14).
- Replaced `SimpleDateFormat` usage with `DateTimeFormatter` throughout the
  codebase (Phase 3 Step 17) (PR #15).
- Eliminated all `java.util.Calendar` usage from the codebase, migrating GUI
  date components, print reports, table renderers, calc utilities, and data
  classes to `java.time.LocalDate`/`ChronoUnit` (Phase 3 Step 18).
- Continued the date migration in GUI workflows by replacing more
  `new Date()` defaults with `SSDateUtil.today()` and `LocalDate` setters in
  invoice, order, purchase order, periodic invoice, tender, and credit invoice
  dialogs plus related invoice date chooser/table logic.
- Continued the date migration across calculations, import/export, backup,
  voucher editing, and report cache code so production `new Date()` runtime
  calls are eliminated in favor of `SSDateUtil` and `java.time` comparisons.
- Continued the date API cleanup by switching `SSDateMath`, `SSMonth`,
  `SSVoucher`, `SSInvoice`, and `SSSupplierInvoice` workflows and focused tests
  to prefer `LocalDate` accessors over deprecated `Date` bridges.
- Continued the date migration in payment, credit-note, and periodic-invoice
  calculations by replacing more legacy `Date` comparisons with `LocalDate`
  logic in in/out-payment math and period boundary handling.
- Continued the date migration in revenue, receivable/payable, budget, and
  value report flows by replacing more report-period comparisons and month
  splitting logic with `LocalDate`-based boundaries.
- Continued the date migration in stock-related math by replacing remaining
  purchase order, inventory, and in/out-delivery period checks with
  `LocalDate`-based comparisons.
- Continued the date migration in accounting-year and report setup flows by
  preferring `LocalDate` year boundaries and converting back to `Date` only at
  dialog and Jasper parameter boundaries.
- Continued the date migration in payment, inventory, and periodic-invoice UI
  panels by preferring `LocalDate` chooser accessors and only bridging back to
  `Date` for legacy stock-update and table-rendering APIs.
- Continued the date migration in company, customer, supplier, product,
  project, and result-unit monthly aggregates by switching more month-membership
  checks from deprecated `Date` accessors to `LocalDate` values.
- Continued the date migration in product pricing, inpayment lookup, and main
  book calculations by comparing `LocalDate` values directly and only bridging
  back to `Date` for legacy method contracts.
- Continued the date migration in periodic-invoice generation and pending
  invoice flows by keeping schedule calculations and next-invoice dates as
  `LocalDate` values internally.
- Continued the date migration in invoice due-date table and sales print flows
  by using `LocalDate` accessors directly and only converting to `Date` at
  report and table boundaries.
- Continued the date migration in list, journal, and debt printers by reading
  local date accessors directly and only bridging to `Date` for final display
  formatting.
- Continued the date migration in import flows by storing parsed BGMax,
  supplier-payment, voucher-import, and SIE voucher dates through `LocalDate`
  setters instead of deprecated `Date` setters.
- Continued the date migration in in- and out-delivery domain, table, panel,
  and list-printer flows by adding `LocalDate` accessors and removing immediate
  `Date` bridge round-trips.
- Continued the date migration in order, tender, purchase-order, and inventory
  report/import flows by using `LocalDate` accessors directly and limiting
  `Date` bridges to XML and Jasper boundaries.
- Continued the date migration in payment journal, reminder, main-book, and
  transaction-cleanup flows by reading local dates directly and only bridging
  to `Date` where report rendering still requires it.
- Continued the date migration in supplier-payment export flows by reading
  `LocalDate` values directly from payment models and only bridging back to
  `Date` for persisted config values.
- Continued the date migration in supplier-payment LB export posts by taking
  `LocalDate` values from payment models and only bridging to `Date` at the
  file-format boundary.
- Continued the date migration in Excel voucher export by letting writable row
  helpers accept `LocalDate` values directly instead of formatting through
  deprecated voucher `Date` accessors.
- Continued the date migration in app dialogs by exposing `LocalDate` values
  directly where menu flows immediately convert legacy `Date` selections back
  into local dates for processing.
- Continued the date migration in report dialogs by exposing `LocalDate`
  values directly for single-date reports and reading local date ranges
  directly from chooser widgets in list dialogs.
- Continued the date migration in table and report printer flows by keeping
  voucher, budget, value, sale-report, and starting-amount periods as
  `LocalDate`/`LocalDateTime` values until final dialog or Jasper boundaries.
- Continued the date migration in receivable, payable, debt, claim, and stock
  value printers by keeping report cutoff dates as `LocalDate` internally.
- Continued the date migration in main-book, balance, simple-statement, and VAT
  printers by keeping report periods as `LocalDate` through calculation.
- Continued the date migration in journal printers by passing `LocalDate` period
  values through report construction.
- Continued the date migration in stock account and inventory-basis printers by
  keeping selected report dates as `LocalDate` until stock calculation boundaries.
- Continued the date migration in result printers by storing report periods as
  `LocalDate` through result calculation.
- Continued the date migration in revenue printers by storing report periods as
  `LocalDate` through monthly distribution calculations.
- Continued the date migration in own-report printing by storing selected report
  periods as `LocalDate` through calculation.
- Continued the date migration in the quarter report by storing selected report
  periods as `LocalDate` through calculation and formatting.
- Removed the legacy stock update `Date` adapter after stock reports moved to
  `LocalDate` cutoffs.
- Continued the date migration in accounting-year tables by exposing year
  boundaries as `LocalDate` values instead of SQL `Date` display adapters.
- Removed a leftover voucher-row `Date` renderer registration now that edited
  timestamps use the `LocalDateTime` renderer.
- Removed the unused voucher editor `Date` renderer helper after voucher row
  setup moved to `LocalDateTime` rendering.
- Removed stale supplier and periodic invoice panel `Date` imports after those
  panels moved to local date chooser accessors.
- Removed the global table editor `Date` renderer/editor registration now that
  table date columns use `LocalDate` or `LocalDateTime` column classes.
- Continued the date migration in stock report dialogs by exposing selected
  cutoff dates as `LocalDate` and removing immediate report-caller adapters.
- Removed stale `Date` imports from list report dialogs that already filter on
  chooser `LocalDate` values directly.
- Removed obsolete stock report dialog `Date` accessors after callers moved to
  `LocalDate` accessors.
- Continued the date migration in cutoff report dialogs by returning selected
  dates as `LocalDate` for receivable, payable, claim, and supplier debt reports.
- Continued the date migration in project and result-unit result setup dialogs
  by passing report periods as `LocalDate` values directly.
- Continued the date migration in period-selection dialogs by exposing selected
  periods as `LocalDate` for balance, budget, VAT, statement, and value reports.
- Continued the date migration in the quarter report dialog by returning the
  selected quarter bounds as `LocalDate` values directly.
- Continued the date migration in the sale report dialog by exposing the
  selected report period as `LocalDate` values directly.
- Continued the date migration in the main book dialog by passing the selected
  report period as `LocalDate` values directly.
- Continued the date migration in the result report setup panel by passing the
  selected report period as `LocalDate` values directly.
- Continued the date migration in the legacy VAT report dialog by passing the
  selected report period as `LocalDate` values directly.
- Continued the date migration in the outpayment list dialog by exposing the
  selected report period as `LocalDate` values directly.
- Dropped the legacy pre-HSQL `bookkeeper.db` import path and its archived
  `db/databas_v1.zip` handoff, requiring very old installations to migrate via
  historical Bokfri releases before using this fork.
- Encapsulated 53 public mutable fields across 7 classes with proper
  getters/setters (Phase 4 Step 19).
- Introduced `Optional<T>` for ~100 public API methods across SSDB lookups,
  calc/math search methods, data model getters, and parser/decoder methods;
  reduced `return null` sites from ~419 to ~212 (Phase 4 Step 20).

### Fixed
- Fixed online help encoding, image paths, duplicate search entries, stale
  references, sidebar behavior, breadcrumbs, and previous/next navigation.
- Fixed the website header on small screens and removed platform font
  dependency from the SVG logo.
- Removed the obsolete year 2007 from the VAT report title.
- Improved startup failure feedback and corrected Help/About window icons and
  links.
- Increased the About dialog text area and gave the Help window the normal
  Bokfri application icon set.
- Fixed packaged report previews using unwritable installation/current-working
  directories for generated report caches, QR images, and email PDFs.
- Fixed stale compiled Jasper report caches surviving app upgrades by tying
  cached reports to the exact Bokfri build that produced them.
- Fixed sales and quarter report previews on systems without Arial installed by
  switching report title fonts to the JVM-portable `SansSerif` family.
- Fixed report previews rendering as blank after date modernization by keeping
  the shared Jasper `reportdate` parameter as a `java.util.Date` at the report boundary.
- Fixed combined Jasper report rendering by preserving print metadata when
  joining child reports, preventing blank preview/print/export pages.
- CI: use `target/dist` for AppImage build output.
- CI: use bash shell for Maven build and fix installer test paths.
- CI: install jpackage dependencies on Linux runner.
- CI: upgrade deprecated GitHub Actions from v3 to v4 (PR #2).
- Excluded build artifacts from git tracking.
- CI: fail `build_and_publish` job when tests fail (PR #10).
- Resolved database path issue: use per-user directories on Windows and
  macOS instead of hard-coded paths (PR #11).
- Caught `NullPointerException` in voucher comparator, fixed PR CI coverage
  reporting, and fixed Linux resource loading paths (PR #12).
- Added null guards in `SSTriggerHandler.triggerAction` and improved
  background-thread error detection in tests (PR #16).
- Fixed buggy delayed-days calculation in `SSReminderPrinter.getNumDelayedDays()`
  and `SSInvoiceMath.getNumDelayedDays()`: replaced epoch-based Calendar
  arithmetic with `ChronoUnit.DAYS.between()`.
- Fixed thread-safety issues: removed shared mutable `static Calendar` fields
  in `SSVoucherMath` and `SSBudget`.

### Removed
- The unused contextual-help API and obsolete embedded Help browser code after
  general help moved online.
- Obsolete network/server-mode menu and help entries, legacy menu actions, and
  the unsupported clear-transactions feature.
- Direct Xerces dependency by migrating XML parsing and serialization code to
  standard JDK XML APIs.
- Unused Spring dependencies by converting JasperReports custom OCR font
  registration from Spring bean XML to SimpleFontExtensionsRegistryFactory.
- Unused direct dependencies: legacy iText, JasperReports bundled fonts,
  Mockito, and direct `xml-apis`; PDF export now relies on JasperReports'
  OpenPDF dependency and XML APIs continue through JDK boundaries.
- Dead multi-user/server mode code (Phase 3.5): removed `SSPostLock`,
  `SSCompanyLock`, `SSYearLock`, and all lock acquisition/release calls
  across 54+ GUI files. Simplified `SSTriggerHandler` to a direct
  `Trigger.fire()` call. Reduced `SSDB` by ~1,300 lines (PR #17).
- Duplicate legacy entry point `SSBookkeeping.java` and 5 orphaned test data
  files (Phase 4 Step 21). Resolved all TODOs and converted remaining
  `System.out.printf` calls to SLF4J logging.
