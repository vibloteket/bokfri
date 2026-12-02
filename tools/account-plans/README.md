# BAS account-plan generator

`generate_account_plans.py` is a standalone Python script with PEP 723 inline
dependency metadata. It downloads checksum-pinned BAS workbooks and generates six
reviewable Bokfri `.xlsx` drafts plus Markdown/JSON reports.

## Run

```sh
uv run tools/account-plans/generate_account_plans.py
```

Use the local cache without network access:

```sh
uv run tools/account-plans/generate_account_plans.py --offline
```

Generated files are written to `tools/account-plans/generated/2026/`. Neither
the downloaded cache nor generated review drafts are committed.

## Install after review

```sh
uv run tools/account-plans/generate_account_plans.py --offline --install
```

`--install` replaces the packaged `.xlsx` defaults only when no generator errors
remain. Warnings still require human review, especially ambiguous SRU mappings.
The generator splits Aktiebolag and Ekonomisk förening because BAS assigns
account 2087 different official names for those legal forms. After installation, update `SSDB.checkImportDefaultAccountPlans()` and
run the Java import/integration tests before committing.

## Annual update

1. Update `YEAR`, `SOURCES`, checksums, and plan names in the script.
2. Run the generator without `--install`.
3. Review `review.md`, `review.json`, and the generated `.xlsx` files.
4. Resolve mappings that cannot be represented automatically.
5. Install, test in Bokfri, and commit the resulting packaged defaults.

The free BAS account workbook supplies account numbers/names. Separate official
BAS SRU workbooks supply declaration mappings. VAT codes are conservatively
inherited from old Bokfri plans only when all old plans agree for that account;
this is intentionally not treated as authoritative. Reviewed explicit overrides
include the 16 cross-border purchase/sales accounts corrected for #268, in all
five full plans (without extending the reduced K1 chart).

Ambiguous SRU candidates remain blank: one static code cannot represent a
business-dependent choice or a mapping conditional on the balance sign. Do not
fill every blank merely to satisfy a completeness count. See
[the mapping review and existing-data instructions](../../docs/bas-2026-mappings.md).
`--install` changes packaged XLSX resources only, not saved database plans/years.

## Offline regression tests

```sh
uv run --with openpyxl==3.1.5 python -m unittest discover -s tools/account-plans -v
```

These cover explicit VAT mappings, the reduced K1 chart, preservation of SRU
ambiguity, and streamed workbook inheritance/round-trip verification. Java tests
also import the actual packaged defaults and check VAT reports for 4535/4531.
