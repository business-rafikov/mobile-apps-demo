# Calculations

Calculations are **branch-specific**: each domain module implements its own calculations, including its rounding
and money helpers. There is no common calculation module. The rules below are common and apply to every domain.
The only common part is the small `Calculation` / `CalcResult` contract in `:core:model`, which lets the common UI
and exporters show results.

- **NEVER** use `Float` or `Double` for money or quantities that need exact results. Use `BigDecimal` with an
  explicit `MathContext` and scale, or integer minor units.
- **Exact decimals (MUST):** every money value and exact quantity is a `BigDecimal` from end to end:
  - **Creating:** from a `String` (`BigDecimal("0.1")`), a `Long` or `Int` (`BigDecimal.valueOf(100L)`) or a parser,
    never from a `Double` or `Float` (`BigDecimal(0.1)` is `0.1000000000000000055…`).
  - **Parsing input:** locale-aware parsing uses `DecimalFormat` with `setParseBigDecimal(true)`
    (`main/localization.md` §6); the default `parse()` returns a `Double`.
  - **Comparing:** with `compareTo` (Kotlin `<`, `>`, `compareTo(…) == 0`), never with `equals` / `==`, which also
    compares the scale (`1.5 != 1.50`). Data classes holding a `BigDecimal` compare the same way, so "changed?" checks
    on form values compare each amount with `compareTo`.
  - **Dividing:** always with an explicit scale or `MathContext` and `RoundingMode`; a plain `divide()` throws for
    `1 / 3`.
  - **Storing:** `TEXT` in plain notation (`toPlainString()`), never `REAL` (`data/common-db.md`, *Money*).
  - **Summing in the database (NEVER):** SQLite converts `TEXT` numbers to floating point in `SUM()`, `AVG()`,
    arithmetic and numeric `ORDER BY`. Totals, averages and summaries are computed in Kotlin with `BigDecimal` over the
    loaded values; sorting by an amount compares `BigDecimal`s in Kotlin.
  - **Writing exports:** numeric cells get `toPlainString()`, never a `Double`; percent fractions use
    `movePointLeft(2)` (`features/export.md`).
  - **Enforced** by `./gradlew checkDecimalSafety` (part of the quick check): no `Double`, `Float`, `toDouble()` /
    `toFloat()` or floating-point literals in `:core:model`, `:core:data`, `:core:export` and every domain module
    (`build-logic/settings-plugin/.../decimals/DecimalSafety.kt`). Comments and strings are ignored. A justified
    exception (a value that is neither money nor an exact quantity) carries `// decimal-safe: <reason>` on its line.
- **Rounding:** configurable `RoundingMode` (default `HALF_UP`) and scale per field or currency (currency fraction digits
  come from `Currency.defaultFractionDigits`, `main/localization.md`). Whether rounding happens per line or on the total is a
  `DomainConfig` choice, and must be documented in `domain/` [*Domain lookup*, CLAUDE.md §1].
- **Currency:** the app currency (`features/settings.md`, `data/common-db.md`) unless the domain explicitly defines
  multi-currency. A money calculation uses the currency of its inputs, which is the app currency by default. **No exchange-rate
  fetching** (the app has no network). A multi-currency domain uses user-entered rates.
- Calculations are **pure functions** `(inputs, config) -> CalcResult`, with no I/O and no Android dependencies.
  They never receive or return formatted strings (`main/localization.md`).
- Declare calculations as named `Calculation` objects in the domain's `DomainConfig` (`domain/`), so the UI and
  export profiles can reference them by ID. Keep the domain's calculation code in its own package
  (`domain/<id>/…/calc/`), with no Android dependencies, so it stays unit-testable on the JVM.
- Division by zero, overflow, missing or invalid inputs MUST produce an explicit `CalcResult.Error` / `Empty`, never
  a crash or a silent zero.
- **Tests:** ≥ 95% line coverage on each domain's calculations. Include edge cases:
  - rounding boundaries (x.xx5)
  - negative values, zero
  - very large numbers, many-line totals
  - currencies with 0 and 3 fraction digits
  Domain calculations need worked examples supplied by the user (`domain/`).
- Show a subtle localized hint "Verify results before official use" wherever calculated totals are displayed, and
  as a footer in exports (`features/export.md`).
