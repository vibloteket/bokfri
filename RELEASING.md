# Skapa och avsluta en Bokfri-release

Bokfri använder semantisk versionering. En publik tagg `vX.Y.Z` startar **Java CI**,
men en tagg eller publicerad GitHub Release betyder inte att hela releasearbetet är klart.

**Klart först när paketen är publicerade och verifierade, webbändringen är mergad,
GitHub Pages har driftsatts och den publika download-sidan visar rätt version med
fungerande länkar. En öppen webb-PR räcker inte.**

Använd checklistan nedan för varje release. Markera kontroller som inte kan göras
som ej utförda och dokumentera det, i stället för att hävda att de passerat.

Releasepaketen byggs med Temurin 25 och innehåller en egen Java 25-runtime.
Använd JDK 25 för lokala releasekontroller; användarna behöver inte installera Java.

## 1. Välj och verifiera releasekällan

- [ ] Välj version och källgren uttryckligen med ansvarig för releasen. En hotfix
  kan släppas från `release/X.Y.Z`; ta inte oavsiktligt med ofärdiga ändringar från `main`.
- [ ] Hämta senaste historiken, kontrollera ren arbetskopia och använd merge, inte rebase:
  ```sh
  git fetch origin
  git switch RELEASEGREN
  git pull --no-rebase origin RELEASEGREN
  git status --short
  ```
- [ ] Kontrollera exakt vilka ändringar som tillkommer sedan föregående release:
  ```sh
  git log --reverse vFÖRRA_VERSION..HEAD
  git diff --stat vFÖRRA_VERSION..HEAD
  ```
- [ ] Kontrollera att avsedda rättningar är mergade i releasegrenen, inklusive
  eventuella rättningar som utvecklats separat från `main`.
- [ ] Dokumentera versionsnummer, källgren, commit och verifieringsresultat,
  exempelvis i `docs/release-X.Y.Z-verification.md`.

## 2. Förbered metadata och verifiera koden

- [ ] Välj patch/minor/major enligt ändringarnas omfattning och kompatibilitet.
- [ ] Kontrollera att `pom.xml` har exakt releaseversionen, utan `-SNAPSHOT`.
- [ ] Uppdatera `CHANGELOG.md` med daterad versionsrubrik och lämna en tom `Unreleased`-sektion.
- [ ] Förbered användarnära release-noter i `RELEASE_NOTES.md` på rätt källgren.
  Beskriv ändringar, uppgraderingsråd och kända begränsningar. Interna testprocedurer,
  provbyggen och våra testmiljöer hör hemma i verifieringsdokumentet, inte i publika release-noter.
- [ ] Kontrollera relevanta fasta versionshänvisningar i `README.md`, dokumentation
  och paketering. Ändra inte avsiktliga historiska versionshänvisningar.
- [ ] Kör relevanta bygg-, kvalitets- och regressionstester. Exempel:
  ```sh
  mvn clean install
  mvn checkstyle:check
  mvn spotbugs:check
  ```
  För Swing-flöden på Linux, kör även med display/Xvfb. Om grenen har den
  konfigurerbara testinställningen används:
  ```sh
  xvfb-run -a mvn test -Dbokfri.tests.headless=false
  ```
  Ett passerat kvalitetsmål med tillåtna äldre varningar är inte detsamma som noll varningar.
- [ ] Testa de faktiska användarflöden som rättats, inte bara läsning av redan sparade data.
  Exempel för 1.2.1: skapa → spara → direkt synlig verifikation utan cacherensning/omstart,
  samt säkerhetskopiering och återställning mot en separat testdatabas.
- [ ] Använd endast kopior av testdata. Uppgraderingstester får inte skriva över originalbokföring.
- [ ] Granska diffen och skapa release-commiten. Annonsera inte den nya versionen
  på den publika webbplatsen innan installationsfilerna finns:
  ```sh
  git diff --check
  git diff
  git add -- CHANGELOG.md RELEASE_NOTES.md pom.xml
  git commit -m "Prepare Bokfri NY_VERSION release"
  ```
  Lägg även till övriga avsiktligt ändrade releasefiler efter granskning.

## 3. Testa på tre plattformar, tagga och publicera GitHub-releasen

Vanliga PR-tester körs på Linux. Den manuella releasekontrollen kör samma Java CI-
svit och de separata GUI-regressionerna för fakturadialog, popupfokus samt
företagsinställningar/SRU på Linux, Windows och macOS. På macOS körs alla fyra
sviter som namngivna steg i `build_and_test (macos-latest)` på en enda
GitHub-hostad runner. Paketering är fortfarande en separat kontroll. Linux-jobbet sparar
PDF-galleriet som Actions-artefakten `pdf-gallery`. När samtliga testjobb är gröna
skickas ett gallerimejl med sidbilder, commit-SHA och länk till artefakterna (om
SMTP är konfigurerat). Om en annan plattform fallerar kan Linux-artefakten ändå
finnas, men inget mejl skickas.

- [ ] **Före taggning:** Pusha den färdiga release-commiten utan publik tagg. Starta
  **Actions → Java CI → Run workflow** på den pushade releasegrenen och välj
  **`tests`**, inte `packages`. Via CLI:
  ```sh
  gh workflow run ci.yml --repo vibloteket/bokfri --ref RELEASEGREN -f mode=tests
  gh run list --repo vibloteket/bokfri --workflow ci.yml --event workflow_dispatch \
    --commit "$(git rev-parse HEAD)"
  ```
- [ ] Öppna testkörningen, verifiera att dess commit-SHA är exakt den som ska
  taggas och att Java CI och alla tre GUI-sviter är gröna på alla tre plattformar.
  Paketeringsjobben ska vara överhoppade i `tests`-läget. Spara SHA och körnings-URL
  i verifieringsanteckningen. Vid fel eller avbrott: tagga inte. Om GitHub avbryter
  ett jobb innan det får en runner, kör om det berörda jobbet på samma commit.
  Om committen ändras, kör hela kontrollen igen på den nya committen.
- [ ] Verifiera att releaseversionen och taggen matchar, och att taggen inte redan finns.
- [ ] Skapa en signerad eller annoterad tagg på den granskade release-commiten:
  ```sh
  git tag -a vNY_VERSION -m "Bokfri NY_VERSION"
  git push --atomic origin HEAD:refs/heads/RELEASEGREN refs/tags/vNY_VERSION
  ```
- [ ] Följ **Java CI** för just taggen och kontrollera dess commit-SHA.
- [ ] Kräv godkända Windows-, macOS- och Linux-byggen samt paketerings-, launcher-
  och installationskontroller. En lyckad plattform ersätter inte en misslyckad eller
  avbruten annan plattform. Återanvänd inte Preview-installationsfiler som officiella paket.
- [ ] Kräv att `publish_release` är godkänd. Kontrollera därefter att GitHub-releasen
  faktiskt är publicerad, inte draft/prerelease, och är avsedd senaste stabila version.
- [ ] Kontrollera att samtliga filer finns:
  - `Bokfri-x86_64.AppImage`
  - `Bokfri.msi`
  - `Bokfri-Portable.zip` (se [instruktioner och USB-begränsningar](docs/windows-portable.md))
  - `Bokfri.dmg`
  - `SHA256SUMS`
- [ ] Ladda ned och verifiera kontrollsummorna för de paket som ska användas/distribueras.
  Skilj på kontrollsumman för ett CI-artifact-arkiv och för själva installationsfilen.
- [ ] Läs de **faktiskt publicerade** release-noterna. Workflowet kan använda
  `--generate-notes` och läser då inte automatiskt `RELEASE_NOTES.md`.
  Publicera vid behov den granskade användartexten explicit:
  ```sh
  gh release edit vNY_VERSION --repo vibloteket/bokfri --notes-file RELEASE_NOTES.md
  ```
- [ ] Installera/starta där testmiljö finns och kontrollera versionsvisning,
  rättade flöden och uppgradering utan oavsiktligt byte av datamapp. Anteckna vilka
  manuella plattformstester som faktiskt utförts. Preview kan ha annan datamapp än officiell version.

Flytta eller återanvänd inte en publik tagg. Vid verifierat tillfälligt infrastrukturfel
kan samma workflow/berörda jobb köras om på samma commit. Om koden måste ändras
ska releasen hanteras uttryckligen; rätta inte i smyg och flytta den publika taggen.

## 4. Uppdatera och driftsätt webbplatsen — obligatoriskt

Detta är ett separat publiceringssteg, särskilt när releasen kommer från en hotfixgren.
GitHub Release uppdaterar inte automatiskt den statiska webbplatsen.

- [ ] Utgå från **aktuella `origin/main`** för webbändringen så att andra webbändringar
  bevaras. För inte över Java-kod från releasegrenen bara för att ändra webbplatsen.
- [ ] Uppdatera `website/download/index.html`:
  - synlig version i underrubriken,
  - versionsnumret i länktexten till release-noterna,
  - release-noternas URL till den publicerade taggen.
- [ ] Sök efter andra aktuella annonser/versionstexter som behöver ändras. Kontrollera
  att nedladdningslänkarna använder verkliga publicerade assetnamn.
- [ ] Granska och **merga** webb-PR:n. Anteckna PR och merge-commit; lämna inte en öppen
  PR och betrakta webbuppdateringen som utförd.
- [ ] Följ **Deploy website to GitHub Pages** för rätt commit på `main` och kontrollera
  att deploy-jobbet lyckas. Om det inte startar, undersök triggern eller starta
  Pages-workflowet manuellt på `main`; deploya inte en gammal releasegrens webbplats.
- [ ] Öppna den publika sidan `https://bokfri.viblo.se/download/` efter driftsättningen.
  Verifiera både synlig version och release-noternas URL, inte bara filen i Git.
  Exempel (ersätt `NY_VERSION`):
  ```sh
  curl -fsSL https://bokfri.viblo.se/download/ -o /tmp/bokfri-download.html
  grep -F 'Bokfri NY_VERSION' /tmp/bokfri-download.html
  grep -F 'releases/tag/vNY_VERSION' /tmp/bokfri-download.html
  ```
- [ ] Följ samtliga tre publika nedladdningsknappar och release-notes-länken.
  Kontrollera att de når rätt publicerade release/filer utan 404. Exempel för paketen:
  ```sh
  for asset in Bokfri.msi Bokfri.dmg Bokfri-x86_64.AppImage; do
    curl -fIL "https://github.com/vibloteket/bokfri/releases/latest/download/$asset"
  done
  ```

## 5. Avsluta och kommunicera

- [ ] Slutkontroll: rätt tagg/commit, publicerad stabil release, alla paket och
  kontrollsummor samt godkänd Pages-deploy och verifierad publik download-sida.
- [ ] Stäng relevanta åtgärdade issues med hänvisning till den publicerade releasen.
  Stäng inte närliggande problem som inte verifierats åtgärdade.
- [ ] Meddela användarna med release-länk och uppgraderingsråd. Skicka inte om
  samma filer flera gånger och kalla inte en pågående publicering för färdig.
- [ ] Gå igenom Bokfri-forumet och vb:s mejl från Bokfri-användare. Jämför tidigare
  frågor, önskemål och felrapporter med det som faktiskt är nytt eller rättat i
  den publicerade versionen. För varje träff, följ upp personligen i den ursprungliga
  forumtråden eller genom att svara på mejlet. Säg vilken version som innehåller
  ändringen, vad som är nytt eller rättat och länka till nedladdningen. För
  forumsvar kan AI förbereda ett utkast, men vb publicerar det själv.
- [ ] Spara release-/deploy-URL:er, commit-SHA, verifierade versionsnummer och
  eventuella återstående begränsningar i verifieringsanteckningen.
- [ ] Ta ställning till separat forward-port av hotfixar och nästa utvecklingsversion.
  Ändra inte automatiskt en divergerad `main` till hotfixgrenens nästa version.
- [ ] Be vb skriva en post i forumet om den nya releasen, med release-länk och
  relevanta uppgraderingsråd. Det är vb som skriver och publicerar där; varken du
  eller någon annan AI får göra det själva.

**Releasen får markeras som avslutad först när även punkt 4 är klar på den publika sajten.**
