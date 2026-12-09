# `com.gym.data` — datasets both entry points seed from

> **Status note.** One class today: `SampleDataSeeder`, the repeatable fixture that fills an empty
> SQLite database (4 administrators, 3 trainers, 5 customers, and one row set per remaining table).
> It moved here from `com.gym.cli` per `docs/DECISIONS.md` 100, because the GUI's `DemoSeeder`
> seeded through it and that made the app's data layer import the terminal console package.

## 1. Purpose — the problem this package solves

Two entry points need the same starting rows: the GUI (`com.gym.ui.DemoSeeder` extends this dataset
to the ~20 customers the screens need) and the terminal console (`GymCliApp`, and `[T]` in
`TaShowcaseRunner`). Keeping the base dataset in one package that neither entry point owns means
neither one has to import the other, and a rule change breaks the seeder in one place.

## 2. Rules you must follow (and the bug each rule prevents)

1. **Every insert goes through a DAO.** No raw SQL except the `DELETE` sweep in `resetAndSeed`. A
   fixture written around the DAOs ships rows the app itself would reject (`DECISIONS.md` 78).
2. **Seeding is idempotent.** `seedIfEmpty()` guards on the administrators table, so a second call
   is a no-op instead of a duplicate dataset.
3. **Never run it on the FX thread.** It blocks on JDBC; screens reach it through `Data.ensureReady()`
   (`DECISIONS.md` 81).
4. **This package must not import `com.gym.cli` or `com.gym.ui`.** It is the shared floor under both;
   a dependency in either direction puts the console back on the application path.

## 3. How this package connects to the others

| Class | Calls | Called by |
|---|---|---|
| `SampleDataSeeder` | all 13 `com.gym.dao.*` classes, `DatabaseConnection`, the model classes | `com.gym.ui.DemoSeeder.seedIfEmpty`, `com.gym.cli.GymCliApp`, `com.gym.cli.FacilityAdminCliMenu`, `com.gym.cli.TaShowcaseRunner` |
| `AttendanceLedger` | `com.gym.model.Attendance` | `AttendanceController` (occupancy card, daily report), `DashboardController` (inside-now KPI) |

## 4. Checklist for a change here

- [ ] `./gradlew build` passes; the dataset still inserts through the DAOs.
- [ ] `./gradlew runCli` still seeds an empty database, and `./gradlew run` still shows the demo
      screens with data.
- [ ] No import of `com.gym.cli` or `com.gym.ui` appears in this package.
