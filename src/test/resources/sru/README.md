# BAS INK2 interval source fixture

Unmodified source from BAS AB:

- https://www.bas.se/wp-content/uploads/2024/11/INK2_P1_intervall-241119.xlsx
- SHA256: `59bc463c3e5f75457cd16917c9e9b3fcc25418ea232d9c0c5955d0a72a8638ee`
- Retrieved and checksum-verified 2026-12-03.
- Still linked from https://www.bas.se/kontoplaner/sru/ on that date.
- Workbook heading: **Konton i BAS 2023**. File edition: 2024-11-19.
  Neither the retrieval date nor the account-plan year certifies a declaration year.

The runtime TSV is a factual transcription of all 84 numeric field-code rows in
sheet 1. Columns are source row, field code (A), declaration row (B), description
(C), original account expression (D). Empty B/C cells inherit their preceding
field's context, as with negative members of paired fields. Leading/trailing
whitespace is stripped; expressions, exclusions and conditions are not rewritten.

`Ink2RuleCatalogueTest` checks the workbook's immutable hash and independently
reads its ZIP/XML cells to compare every TSV row. Do not regenerate the fixture
from runtime data. An intentional BAS source update requires a new edition,
reviewed transcription, fixtures, hashes and rule tests.

BAS's other representation was also inspected:
https://www.bas.se/wp-content/uploads/2024/11/INK2_P1-231002_241119.xlsx
(SHA256 `87f6be573b2e3709c659e3b63c68497a289f6189f26b0ec46460f0aebb28c79b`).
The positive `886x–889x` versus negative `886x–889x, 884x` expression is not
silently made symmetric: automatic allocation of those accounts requires review.

## INK3 interval source fixture

- Unmodified workbook: https://www.bas.se/wp-content/uploads/2024/11/INK3_P1_Intervall-241119.xlsx
- SHA256: `414d153dd0f5812cfd6864462e3e2223f6bbaba12b648a023183f79a9b6711c5`
- Workbook heading: **Konton i BAS 2024**; file edition: 2024-11-19.
- `Ink3MappingReviewTest` checks all 44 numeric field rows from sheet 1 using the same
  workbook comparison as INK2. The source note in row 66 leaves the accounts for
  8650–8652 to the organization; the `(1)` expressions are not account intervals.

## INK4 interval source fixture

- Unmodified workbook: https://www.bas.se/wp-content/uploads/2024/11/INK4_P1_Intervall-241119.xlsx
- SHA256: `5130ddaf7751be690236498a1119242bb1942fc105c19bf0cac650bb184a13aa`
- Workbook heading: **Konton i BAS 2024**; file edition: 2024-11-19.
- `Ink4MappingReviewTest` checks all 60 field rows. Embedded cell line breaks are
  flattened to spaces; numeric intervals, source notes and signs are preserved.

## NE source fixtures

- K1: https://www.bas.se/wp-content/uploads/2023/10/NE_K1-201002.xlsx
- Ordinary annual accounts: https://www.bas.se/wp-content/uploads/2023/10/NE_EJ_K1-Intervall-231002.xlsx
- `NeMappingReviewTest` verifies both workbook hashes and all rows against the pinned TSVs.
  The K1 transcription also includes the account entries on continuation rows.
