# Bokfri 1.3.0 – verifiering inför release

2026-12-24: provbygge från `origin/main` på `9b2a75105f9f0bf65d5d5694e337cd8c8b42477f` efter #334. `v1.2.1` ingår i historiken. Inga ändringar av programlogiken i releaseförberedelsen.

## Genomfört

- [Dev-bygge av källversionen](https://github.com/vibloteket/bokfri/actions/runs/51387952791): Windows och Linux godkända. macOS fick ingen runner vid första försöket. Omkörning begärd.
- Lokalt på Linux med Java 21 och versionsändringen i arbetskopian: `xvfb-run -a mvn -Dawt.headless=false -Dtest=OpeningBalanceServiceIntegrationTest,VatPeriodGuiTest,VoucherAmountExpressionTest,SSInvoiceDialogGuiTest,SIERoundingTest,SIEEntrySRUTest clean package` (offline med lokal Maven-cache). 26 testfall godkända, inga överhoppade.
- `java -jar target/bokfri-1.3.0-jar-with-dependencies.jar version` med separat appkatalog rapporterade `Bokfri 1.3.0 (9b2a751)`. Detta är ett lokalt provbygge, inte publiceringspaketet.

## Releasebeslut 2026-12-25

Bokfri 1.3.0 från PR #335 godkänd för release av vb. Resultat från manuella tester på egen bokföring har inte rapporterats. CLI-ändringarna beskrivs i releaseanteckningarna. Diffen mot 9b2a751 omfattar versionsnummer och dokumentation, ingen ändrad applikationskod.


Efter beslut: följ [releasechecklistan](../RELEASING.md) för tagg, paket, kontrollsummor, releaseanteckningar, webbplats och publik verifiering. Dokumentera utfallet här.

## Stopp före taggning 2026-12-25 11:32 UTC

- [Java CI #335](https://github.com/vibloteket/bokfri/actions/runs/51769366641) på `cc9db304` och [Java CI main](https://github.com/vibloteket/bokfri/actions/runs/51769540429) på `3b209fb70d421449270e20f80bbaed061862332a` godkända på alla tre plattformar. Main lyckades på försök 2.
- [Native GUI Ubuntu](https://github.com/vibloteket/bokfri/actions/runs/51769366584/job/160042892846) misslyckades: `Ink2ReviewGuiTest.actualFactoryReviewsAndPrintsBothNeVariants:192 → actualFactory:352`. Testet fick inte väntad mushändelse på Förenklat årsbokslut (K1) i tid. Orsak inte fastställd. Ingen omkörning av detta jobb.
- Ingen taggning, publicering eller webbändring. Utred GUI-felet före nytt releaseförsök.

## Publicering slutförd 2026-12-25

- Ubuntu-jobbet för [native GUI](https://github.com/vibloteket/bokfri/actions/runs/51769366584) passerade vid omkörning utan kodändring. NE/K1-testfixen ingår inte i releasen.
- `v1.3.0` pekar på `3b209fb70d421449270e20f80bbaed061862332a`. [Tagg-CI](https://github.com/vibloteket/bokfri/actions/runs/51822988882) passerade för Windows, macOS och Linux samt publiceringsjobbet.
- [GitHub Release](https://github.com/vibloteket/bokfri/releases/tag/v1.3.0) är senaste stabila version. Alla tre installationspaket laddades ned och matchade `SHA256SUMS`. Publicerade anteckningar matchar taggens `RELEASE_NOTES.md` bortsett från avslutande radbrytning.
- [Webb-PR #336](https://github.com/vibloteket/bokfri/pull/336) mergad som `e47361bfe484803e8eb7f0469662a0287438d9e1`. [Pages-deploy](https://github.com/vibloteket/bokfri/actions/runs/51827872106) godkänd på samma commit. [Publika nedladdningssidan](https://bokfri.viblo.se/download/) visar 1.3.0; alla tre paketlänkar och release-länken gav HTTP 200.
- Ingen separat manuell installation av slutpaketen utfördes i denna verifiering. Resultat från användarens manuella test är inte dokumenterade här.
