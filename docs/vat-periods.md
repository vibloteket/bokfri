# Momsperiod och rapportens datumförslag

Företagsinställningar → **Moms** erbjuder **Månad, Kvartal, År**. Välj den
redovisningsperiod företaget faktiskt är registrerat för hos Skatteverket.
Inställningen ändrar inte registreringen eller momsberäkningen.

## Datumförslag

- **Månad:** föregående avslutade kalendermånad.
- **Kvartal:** föregående avslutade kalenderkvartal, inte tre rullande månader.
  Den 2 december 2026 föreslås 1 juli–30 september 2026.
- **År:** senast avslutade räkenskapsår som är känt i företagets bokföringsdata.
  Dess faktiska från-/tilldatum används, även för brutna, förkortade och förlängda
  år. Inga saknade år eller årsgränser konstrueras genom att räkna tolv månader
  bakåt. Ett år räknas som avslutat först dagen efter dess tilldatum.

Detta är förslag utifrån kända uppgifter, inte en kontroll mot företagets
registrering eller inlämnade deklarationer. Saknas relevant historik kan Bokfri
inte avgöra rätt år. Det går inte heller att fastställa vilket år som redan har
deklarerats. Användaren måste alltid granska datumen.

[Källa: Skatteverket – När ska jag deklarera moms?](https://www.skatteverket.se/foretag/moms/deklareramoms/narskajagdeklareramoms.4.6d02084411db6e252fe80008988.html)
Skatteverkets indelning är beskattningsår, kalenderkvartal och kalendermånad.
Årsförslaget förutsätter att de sparade räkenskapsåren motsvarar företagets
beskattningsår; Bokfri verifierar inte detta mot Skatteverket.

## Osäkra uppgifter och manuella datum

Äldre null/0/andra värden visas uttryckligen som ej angivna/okända i
inställningarna och behålls om användaren sparar utan att välja något annat.
De omtolkas inte tyst som månadsmoms.

Om inget säkert datumförslag finns (t.ex. okänd period, bara ett pågående år,
saknade eller överlappande årsuppgifter) visas det valda räkenskapsårets datum
som **manuell utgångspunkt, inte en fastställd momsperiod**. Rapportdialogen
förklarar detta och kräver en uttrycklig bekräftelse av den manuella perioden.

Datumen kan ändras manuellt. Från måste vara senast till, och hela intervallet
måste ligga inom det aktiva bokföringsåret. Ett förslag utanför det aktiva året
visas med en varning och kan inte godkännas. Avbryt, byt aktivt år och öppna
rapporten igen, eller välj ett granskat intervall inom det aktiva året.
Bokfri byter inte år automatiskt och klipper inte tyst en momsperiod till en
kortare del av ett år.

## Kompatibilitet och avgränsning

Lagringen är fortsatt antal månader (1/3/12). Ingen databasuppgradering eller
ändring av befintliga företagsvärden behövs. Samma datumdialog används av de
befintliga momsrapportflödena. CLI-kommandon med uttryckliga datum ändras inte.

Momssatser, belopps- och avrundningsregler, avräkningsverifikationer, SRU-koder,
bolagsform/deklarationstyp och övrig omorganisation av inställningar ändras inte.
