# Testa kontolistor och fokus i Bokfri Dev

Denna testversion ändrar den gemensamma sökbara listan som används för bland annat konton. Förslagen ska inte ta tangentbordsfokus från inmatningsfältet. Musval, scrollning och knappar ska fortfarande fungera. Konton väljs med Enter eller dubbelklick, som tidigare.

## Ny testomgång efter återkopplingen 19 oktober

- Markera en tom kontocell med **ett klick**, skriv hela kontonumret (t.ex. 1930) utan fler klick. Gör samma sak med en cell som har ett värde och med en cell vald via tangentbordet. Första siffran får inte markeras eller försvinna.
- Prova även Debet/Kredit och ett heltalsfält: första siffran ska finnas kvar. Debet/Kredit är numeriska celler, inte fristående förslagslistor.
- Med kontoförslagen öppna: första Escape ska bara stänga listan och lämna verifikationsdialogen öppen. Escape igen, utan lista, får använda dialogens vanliga stäng-/sparfråga.
- På testdata: spara en verifikation och kontrollera direkt i listan och en nygenererad verifikationsrapport, **utan årbyte eller omstart**. Skapa också en kundfaktura och kontrollera listan direkt. Kontrollera att inget visas dubbelt.
- Detta paket innehåller en ändring som uppdaterar dessa cachelistor efter lyckad lagring, utan att vänta på SQL-triggertråden. Det ändrar inte konteringsregler eller betalningsflöden. Sambandet med den exakta orsaken på användarens Mac behöver fortfarande bekräftas manuellt.
- Fakturafönstrets storlek (#152), kontantmetoden (#153) och det äldre triggerundantaget (#151) är separata ärenden, inte lösta av denna testomgång.

## Säker testning

- Använd Bokfri Dev, inte ersättning av den vanliga Bokfri-installationen.
- Ta säkerhetskopia innan testet. Använd helst ett testföretag eller en separat kopia av bokföringen; du behöver inte spara någon verifikation för att testa fokus.
- Stäng alla Bokfri Dev-fönster innan varje jämförelse. Kör inte två instanser mot samma bokföring.
- Dev-programmet har eget appnamn och egen programinställningskatalog, men detta är inte en garanti för att vald bokföringsdata är en separat kopia.

## Mac: starta med diagnostik

Installera `Bokfri Dev.app` från test-DMG:n i `/Applications`. Öppna Terminal och kör:

```sh
open -n "/Applications/Bokfri Dev.app" --args --popup-focus-diagnostics
```

1. Öppna **Ny verifikation** och klicka i **Konto**, precis som när problemet uppstår.
2. Skriv ett helt kontonummer utan att klicka igen efter första siffran.
3. Kontrollera att listan filtreras och att alla siffror hamnar i fältet.
4. Testa pil upp/ned och Enter för att välja konto.
5. Testa att markera en rad med musen och välja med dubbelklick.
6. Testa att scrolla i listan och sedan fortsätta skriva.
7. Testa Escape, Tab och att klicka utanför listan.
8. Prova ett fristående listfält med nedåtpil: öppna med knappen och välj med mus respektive tangentbord.
9. Prova även varianten med extra redigeringsknapp: öppna menyn för Lägg till/Ändra/Ta bort. Testa ändringar enbart på testdata.

Notera exakt vilket fält som krånglar och vid vilket steg det händer. Spara ingen riktig verifikation bara för testets skull.

## Jämför med gamla beteendet

Avsluta Bokfri Dev helt och kör sedan:

```sh
open -n "/Applications/Bokfri Dev.app" --args --popup-focus-diagnostics --legacy-popup-focus
```

Upprepa samma inmatning. Det här läget använder den tidigare popuphanteringen. Båda lägena finns i samma testversion, så Java-version och övrig kod hålls lika. Flaggorna gäller endast den startade processen.

## Skicka tillbaka resultat

Loggarna ligger här (Finder → Gå → Gå till mapp):

```text
~/.bokfri/diagnostics/
```

Skicka `popup-focus-*.log` från båda körningarna och ange:

- vilken Bokfri Dev-byggnad som användes,
- om gammalt läge återskapade problemet,
- om nya läget löste det,
- eventuella problem med musval, scrollning eller tangenter,
- gärna en kort skärminspelning med bara testdata.

Loggarna innehåller även markör-/markeringspositioner (inte texten), macOS-/Java-version, Look & Feel samt komponenttyper och tidpunkter för fokusbyten, popupöppning och avslutad cellredigering. De loggar inte tangentvärden, fältinnehåll, kontonummer, företagsnamn eller bokföringstext. Loggning är avstängd vid vanlig start.

## Linux och Windows

Samma manuella testlista gäller. Starta GUI-programmet med `--popup-focus-diagnostics`, och lägg till `--legacy-popup-focus` för jämförelsen. Alternativt kan miljövariablerna `BOKFRI_POPUP_DIAGNOSTICS=1` och `BOKFRI_POPUP_LEGACY=1` användas. JVM-egenskaperna `bokfri.popup.diagnostics=true` och `bokfri.popup.legacy=true` är också tillgängliga.

## Automatiserade tester

Vanliga Maven-tester körs headless; Robot-testerna hoppas då över. Kör GUI-tester på ett riktigt skrivbord med:

```sh
mvn test -Dtest=SSTableComboBoxGuiTest -Dawt.headless=false
```

På Linux utan skärm:

```sh
xvfb-run -a mvn test -Dtest=SSTableComboBoxGuiTest -Dawt.headless=false
```

Workflow **Popup focus GUI regression** kör testerna på Linux för PR:ar som rör dialogen och på Linux, Windows och macOS vid manuell körning, inklusive **Java CI** i läget `tests`. Testerna använder programmets vanliga plattforms-Look & Feel. Den kör också ett separat diagnostiskt skrivtest med gammalt beteende; det testets fel blockerar inte fixens tester. Artefakterna innehåller fokusloggar, testresultat och skärmbilder med enbart syntetiska testdata.

Ett grönt CI-test utesluter inte problemet på användarens dator. Om Robot saknar rättighet eller skrivbordssession på en runner ska det behandlas som ett testmiljöproblem, inte som bevis för eller emot fixen.

Workflow **Java CI** kan startas manuellt på testgrenen i läget `packages` för att skapa installerbara paket. Alla icke-releasebyggen använder Dev-identitet; endast `v*`-taggar använder releaseidentiteten.
