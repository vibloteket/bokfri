# Company settings reorganization (#279)

## Scope and refinement

The user approved this scope in #279, after #5 (VAT period) and #278 (rounding),
and authorized implementation on 2026-12-02. Base: main e27591e1, including merged
PR #281. No release, automatic merge, SRU mapping, accounting reclassification,
or resumption of the paused normalized-database project is included.

The outcome is a navigable company dialog with explicit company identity choices,
preserved existing settings, reliable Save/Cancel and usable layouts on Windows,
Linux and macOS, including enlarged fonts. No further generic refinement
questionnaire is needed: the existing issue and discussion define the behavior.

## Field inventory and destination

| Current page / fields | Destination |
| --- | --- |
| Grunduppgifter: name, residence, corporate ID, VAT registration number, F-tax registration, logo | Grunduppgifter |
| Grunduppgifter: late-payment interest, reminder fee, payment terms | Fakturering och betalning |
| Grunduppgifter: currency, delivery terms/method, estimated delivery time, volume/weight/standard units | Fakturering och betalning |
| Övriga uppgifter: contact person, phones, fax, email, web address | Grunduppgifter |
| Övriga uppgifter: bank, bankgiro, plusgiro, BIC, IBAN | Fakturering och betalning |
| Övriga uppgifter: outgoing email server | Fakturering och betalning (sending invoices/documents) |
| Övriga uppgifter: positive whole-krona rounding checkbox and help text | Fakturering och betalning; preserve #278 inversion |
| Address page: existing invoice/delivery/visit addresses | Adresser, unchanged |
| Standard texts | Standardtexter, unchanged |
| Default accounts | Standardkonton, unchanged |
| VAT period and three VAT rates | Moms, unchanged from #5 |
| Nine sequence counters | Löpnummer, unchanged |
| New company form and declaration type | Grunduppgifter |

Final navigation: Grunduppgifter, Adresser, Fakturering och betalning,
Standardtexter, Standardkonton, Moms, Löpnummer. There is no residual miscellaneous
page. General/contact and invoice/payment content may scroll vertically; the
navigation must not require horizontal scrolling. All moved fields retain their
current values, units, combo-box editors, mail-server behavior and save semantics.
Label associations and Tab/Enter navigation must follow the new visual grouping.

## Identity choices, not a tax engine

Store two independent, nullable string identifiers in the current serialized
company model; absent legacy data means **Ej angiven**. Do not infer identity
from a chart of accounts or organization number. Do not change chart, bookings,
VAT settings, SRU codes or output when these fields change.

Supported company forms: sole trader, limited company, economic association,
trading partnership, limited partnership, nonprofit association, foundation,
other, unspecified. Declaration choices: NE appendix, INK2, INK3, INK4,
other, unspecified. NE must be described as an appendix to the individual income
return, not a separate company income return. Partners' N3A and shareholders'
K10 are not company declaration types here.

Skatteverket's general mapping supplies a visible suggestion only:

- Sole trader: NE appendix.
- Limited company / economic association: INK2.
- Nonprofit association / foundation: INK3.
- Trading / limited partnership: INK4.
- Other / unspecified: no suggestion.

Changing form must not silently overwrite the declaration. Applying a suggestion
requires an explicit user action; manually selected declarations remain possible
because these are identity metadata, not certification or a tax filing engine.
Unknown persisted identifiers must remain visible and survive Save unchanged,
rather than being discarded or coerced to unspecified. Cancel must persist
neither a form change nor acceptance of a suggestion.

References, checked 2026-12-02:

- https://www.skatteverket.se/foretag/inkomstdeklaration.4.133ff59513d6f9ee2ebe38.html
- https://www.skatteverket.se/foretag/inkomstdeklaration/deklareraatetthandelsbolag.4.309a41aa1672ad0c837988b.html

The normalized database upgrade remains paused. Do not add a schema migration or
switch the active persistence format. Inspect existing staging/export paths for
silent-loss risk before adding metadata; any unsupported conversion must fail
explicitly rather than drop the new values. The compatibility decision and its
tests must be recorded before this issue can be called complete.

## Implementation sequence

1. Inventory and record grouping (this document).
2. Add backward-compatible identity metadata and focused persistence/legacy/unknown
   value tests; inspect backup/export and paused converter behavior.
3. Refactor page Java and IntelliJ `.form` sources together; do not duplicate
   components, use brittle runtime reparenting, or retain empty invisible rows.
4. Add explicit suggestion UI and localized labels/help.
5. Replace the three hard-coded 700x550 company-dialog sizes with content-aware,
   screen-bounded sizing; use content scrolling where the screen is too small.
   Compute navigation width from actual font metrics/list preferred width.
6. Update existing GUI tests to select the intended page and verify the actual
   production layout without the old test-only resize workaround masking #279.
7. Complete full build, style and CLI/fat-JAR smoke tests, then native settings CI
   on Windows/Linux/macOS at font scales 1 / 1.5 / 2. Open a PR; do not merge.

## Acceptance and evidence

- Moved field values survive Save and do not change on Cancel or unrelated edits.
- New fields survive serialized DB reload and backup/restore; legacy data needs
  no guess or mandatory migration, and unknown values are preserved.
- Suggestions are explicit and existing/custom declaration choices are not reset.
- Rounding retains its stored inverse flag and existing positive/negative invoice
  behavior; VAT-period values/selection retain #5 behavior.
- Every page and Save/Cancel remain reachable at enlarged fonts on bounded screens;
  navigation has no horizontal scrollbar and buttons are not clipped.
- Native GUI tests use actual single mouse clicks and persisted-value assertions;
  no repeated clicks, injected application actions, skipped failures or relaxed
  functional assertions. Reuse PR #281's native foreground/motion handshakes.
- Regression tests should fail against the previous field grouping/identity/layout
  where deterministic; disclose any non-deterministic or unavailable verification.
- Full local build and package verification pass; native results are checked, not
  assumed from a dispatched workflow. No release or merge without authorization.

## Implementation and compatibility notes

The active serialized company format keeps `serialVersionUID = 1`; two nullable
string fields preserve both absent legacy metadata and unknown future identifiers.
The frozen pre-change stream in `src/test/resources/compat/company` was generated
with the unmodified base class, not the modified class. Tests also use real HSQLDB
`OTHER` storage and the live-database backup/restore service.

Normalized schema V33 stores the legal form, manual declaration choice, the
recommendation flag, and reusable SRU report choices. Staging verifies these
preferences separately from accounting data. Older schemas still refuse to
write non-empty declaration metadata rather than discarding it. This does not
change default startup or enable normalized SRU filing.

The miscellaneous page is replaced by the invoice/payment page; Java and form
sources are changed together. Contact editors move into General. Empty legacy
text values stay null when untouched. Navigation uses renderer/font metrics,
pages live in a scroll pane, screen sizing is bounded, and keyboard focus scrolls
the enclosing viewport instead of only a JTextField's text. Existing modal edit,
current-company edit and new-company entry points no longer override this with
700x550 dimensions. Existing GUI tests no longer enlarge the dialog to conceal
clipped controls.

The standalone modal layout regression fails on base e27591e1 with doubled fonts
and passes on this implementation. The focused set (35 tests) passes at font
scales 1 / 1.5 / 2, including native Save/Cancel and keyboard navigation. Full
build/package and native multi-platform CI results must still be checked before
calling the issue complete; Linux Xvfb does not prove native Windows DPI behavior.

### Final verification (2026-12-02)

- Full clean Linux Xvfb Java 21 build: 1,958 tests (1,545 unit + 413 integration),
  no failures, errors or skips; fat JAR assembled and installed.
- Fat-JAR CLI black-box test and packaged GUI smoke test passed.
- Checkstyle target passed with 9,721 existing non-failing violations; not lint-clean.
- Native settings run 46981469828 passed Windows, Linux and macOS at scales
  1 / 1.5 / 2, with 18 GUI tests per scale and unchanged single-click/SQL assertions.
  The initial macOS attempt acquired no runner (reported hosted-runner capacity);
  the failed-job rerun passed. No source changes were made to bypass this.
- Earlier full-build failure exposed an oversized intermediate pack; Windows also
  exposed centering below its work area. The final code bounds the viewport before
  packing and clamps owner-relative positioning. The final full build and native
  results above include both fixes; prior failed runs are not counted as passes.
- Final production code: 3d0b50e045994f0e5e8cb6b739b52fab7560de04. Subsequent
  verification-documentation changes do not modify application code or tests.
