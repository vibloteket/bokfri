# Bokfri 1.3.0 – verifiering inför release

2026-12-24: provbygge från `origin/main` på `9b2a75105f9f0bf65d5d5694e337cd8c8b42477f` efter #334. `v1.2.1` ingår i historiken. Inga ändringar av programlogiken i releaseförberedelsen.

## Genomfört

- [Dev-bygge av källversionen](https://github.com/vibloteket/bokfri/actions/runs/51387952791): Windows och Linux godkända. macOS fick ingen runner vid första försöket. Omkörning begärd.
- Lokalt på Linux med Java 21 och versionsändringen i arbetskopian: `xvfb-run -a mvn -Dawt.headless=false -Dtest=OpeningBalanceServiceIntegrationTest,VatPeriodGuiTest,VoucherAmountExpressionTest,SSInvoiceDialogGuiTest,SIERoundingTest,SIEEntrySRUTest clean package` (offline med lokal Maven-cache). 26 testfall godkända, inga överhoppade.
- `java -jar target/bokfri-1.3.0-jar-with-dependencies.jar version` med separat appkatalog rapporterade `Bokfri 1.3.0 (9b2a751)`. Detta är ett lokalt provbygge, inte publiceringspaketet.

## Releasebeslut 2026-12-25

Bokfri 1.3.0 från PR #335 godkänd för release av vb. Resultat från manuella tester på egen bokföring har inte rapporterats. CLI-ändringarna beskrivs i releaseanteckningarna. Diffen mot 9b2a751 omfattar versionsnummer och dokumentation, ingen ändrad applikationskod.

- [ ] Kontrollera macOS-omkörning, fullständig PR-CI och kvalitetskontroller enligt RELEASING.md.

Efter beslut: följ [releasechecklistan](../RELEASING.md) för tagg, paket, kontrollsummor, releaseanteckningar, webbplats och publik verifiering. Dokumentera utfallet här.
