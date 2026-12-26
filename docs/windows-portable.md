# Bokfri Portable för Windows

**Packa upp hela `Bokfri-Portable.zip`** i en skrivbar mapp, på lokal disk
eller på ett skrivbart USB-minne. Starta `Bokfri.exe` i den uppackade mappen.
Java medföljer; ingen installation krävs. Kör inte programmet inifrån ZIP-filen.
I utvecklarutgåvan heter startprogrammet `Bokfri Dev.exe`.

## Första start och flytt

- För befintlig bokföring: skapa en **fullständig säkerhetskopia** i din tidigare
  Bokfri-installation. Välj **Återställ säkerhetskopia** vid första portabla start
  och öppna kopian. Kontrollera företag, räkenskapsår och rapporter. Originalet
  ligger kvar och hålls separat. Fortsätt inte att bokföra i båda kopiorna.
- För en ny bokföring: välj **Börja från början**. **Avbryt** skapar ingen databas.
- Databas och programinställningar finns i `data` i den uppackade mappen.
  CLI (`Bokfri-cli.exe`, eller `Bokfri-cli-dev.exe` för utvecklarutgåvan) använder
  samma datamapp som standard. Kör `Bokfri-cli.exe status` för att se sökvägen.
  För återställning med CLI: `Bokfri-cli.exe backup restore --file kopia.zip --target-data-dir "C:\sökväg\Bokfri Portable\data" --commit`.
  Stäng GUI:t först och använd inte `--overwrite` vid flytt till en ny portabel mapp.
- Stäng GUI och CLI innan du flyttar hela mappen eller matar ut USB-minnet.
  Kör inte två instanser mot samma data och undvik synkade molnmappar. Särskild
  återställning om USB-minnet dras ur under skrivning ingår inte. Förvara
  säkerhetskopior också på en annan enhet än den du bokför på.

## Uppdatering

1. Ta en fullständig säkerhetskopia och stäng Bokfri.
2. Packa upp den nya ZIP-filen i **en ny mapp** och starta den inte ännu.
3. Kopiera hela `data`-mappen från den gamla portabla mappen till den nya.
   Om det redan finns en `data`-mapp i målet, slå inte ihop mapparna och
   skriv inte över något; välj en ny tom plats i stället.
4. Öppna den nya versionen och kontrollera bokföringen innan du tar bort den
   gamla kopian. Starta inte den gamla kopian för fortsatt bokföring.
