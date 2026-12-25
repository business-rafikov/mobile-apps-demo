# SQLite data types (background)

Reference notes on how SQLite stores values, and why the schemas of `common.db` (`data/common-db.md`) and
`domain.db` (`domain/`) use only `TEXT`, `INTEGER`, `REAL` and `BLOB`. Background knowledge, not a rule file; the
rules are in the schema documents.

## Storage classes, not column types
- Every **value** is stored in one of five storage classes: `NULL`, `INTEGER`, `REAL`, `TEXT`, `BLOB`.
- A column's declared type only selects a **type affinity** (the preferred storage class), chosen by substring rules
  on the declared name:
  1. contains `INT` → INTEGER affinity (`INT`, `TINYINT`, `UNSIGNED BIG INT`, `INT2`, …)
  2. contains `CHAR`, `CLOB` or `TEXT` → TEXT affinity (`CHAR(36)`, `VARCHAR(255)`, `NCHAR(55)`, …)
  3. contains `BLOB`, or no type → BLOB affinity
  4. contains `REAL`, `FLOA` or `DOUB` → REAL affinity
  5. otherwise → NUMERIC affinity (`BOOLEAN`, `DECIMAL(10,5)`, `DATE`, …)
- So `CHAR(36)` behaves exactly like `TEXT`: the length is **neither enforced nor padded**. `TINYINT`,
  `UNSIGNED TINYINT` and `BOOLEAN` behave like `INTEGER` (or NUMERIC): there is **no size limit and no unsigned
  check**. SQLite has no fixed-length string, no small-integer and no boolean type.

## How values are actually stored
- **Integers** use a variable length: 0, 1, 2, 3, 4, 6 or 8 bytes depending on the value. The constants **0 and 1
  take no data bytes at all** (only the record header's type code), so a boolean stored as `INTEGER` 0/1 is already
  the smallest possible. A small `position` takes 1 byte.
- **Text** takes exactly its encoded length (UTF-8 in our databases) plus a small header; a 36-character UUID takes
  36 bytes, whatever the declared type.
- A declared `CHAR(N)` or `TINYINT` would therefore save nothing.

## Room
- Room generates the `CREATE TABLE` statements from the entity classes and maps Kotlin types to affinities:
  `String` → `TEXT`, `Int`/`Long`/`Boolean` → `INTEGER` (booleans as 0/1), `Float`/`Double` → `REAL`,
  `ByteArray` → `BLOB`. `@ColumnInfo(typeAffinity = …)` offers only these four (plus "undefined").
- Room validates the opened database against the exported schema. Hand-written tables with other declared types
  would leave Room's schema export and validation, for no gain in size or safety.

## Enforcing limits
- Lengths, formats (UUIDs), value ranges (`position ≥ 0`) and booleans (0/1 only) are checked by the services before
  writing (`data/common-db.md`, *Conventions*). Room entities cannot declare `CHECK` constraints.
- `STRICT` tables (SQLite 3.37+) enforce the storage class per column, but accept only `INT`, `INTEGER`, `REAL`,
  `TEXT`, `BLOB` and `ANY` as declared types (still no `CHAR(N)` or `TINYINT`), and Room does not create them.

Source: SQLite documentation, "Datatypes In SQLite" and "Database File Format" (record format, serial types).
