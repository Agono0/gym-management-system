# `CORE_CHANGES.md`: every core change, the classes each one adds, and how polymorphism and encapsulation are achieved

> **Status: mixed, and the mix is the point.** Three lanes are open pull requests against `main`
> (`a132835`, Dec 6 2026) and none of them is merged. The domain-model rework in §8 is a **proposal**
> that Abdelrhman has not approved and that has no code. Everything below says which of the three it
> is talking about.
>
> **Authority.** `docs/UML.md` still owns every class name, field, signature and the 19 business
> rules; `docs/DECISIONS.md` owns the rationale. This file is a change log plus a teaching note. If it
> and `UML.md` disagree, `UML.md` wins and this file is wrong (`DOCS_STANDARD.md` §1).

---

## 1. The three states a change can be in here

| State | What it means | How it is marked |
|---|---|---|
| **On `main`** | Shipped at `a132835`; the code and the docs agree today | "shipped" |
| **In review** | A ready, unmerged pull request on its own branch. Described from its actual diff, not from the task text | "PR #nnn" |
| **Proposal** | A design document only: rebuilt once, awaiting Abdelrhman's approval. No branch, no code | "proposal" |

Nothing in this document is a promise that a change is on `main`. `COVERAGE.md` remains the honest
built-versus-planned list (`docs/README.md` §4).

---

## 2. The core changes at a glance

| # | Change | Where | State | Evidence |
|---|---|---|---|---|
| 1 | One application entry point; the console is off the app path | `com.gym.Main`, `build.gradle`, `com.gym.data` | PR [#154](https://github.com/Agono0/gym-management-system/pull/154) | 20 files, +145 / -1311 |
| 2 | The last demo paths write through their DAOs | `com.gym.controller`, i18n bundles | PR [#156](https://github.com/Agono0/gym-management-system/pull/156) | 10 files, +279 / -90 |
| 3 | Five M3 Expressive button sizes in `m3fx` | `m3fx-controls` button and icon-button packages | PR [#155](https://github.com/Agono0/gym-management-system/pull/155) | 15 files, +1521 / -37 |
| 4 | Domain model rework: one abstract class, one interface, validation in setters | `com.gym.model` | **proposal**, awaiting approval | the diagram document under review; §8 summarises what it settles |
| (baseline) | Every screen is already FXML on `main` (22 `.fxml` files, 19 screens) | `src/main/resources/fxml`, `FxmlSupport` | shipped before these lanes | no lane re-converted anything |

The work order asked for five lanes. Lane 3 ("every view becomes FXML") found that the FXML half was
already on `main`, so its pull request closes the demo paths inside screens that were already FXML and
already DAO-wired; the one part of the UI that is still Java-built is the launch gate
(`LaunchGateController`, 875 lines: splash, sign-in, morph), and no `.fxml` file describes it.

---

## 3. Change 1: one application entry point (PR #154)

### What was actually wrong

The task text said "move the CLI into its own package, and main must launch the GUI". The repository
did not match that sentence, and the diff is built on what the code does:

| The task said | What `main` had |
|---|---|
| The CLI is not its own package | It already was: `com.gym.cli` (14 files) with its own `GymCliApp` main, started only by `runCli` and `run-cli.bat` |
| Main must launch the GUI | `application.mainClass` was `com.gym.MainApp`, the **m3fx component gallery**, so `./gradlew run` opened a showcase and the app itself needed `runGym` |
| The CLI is entangled with the app | It was, in one direction: `com.gym.ui.DemoSeeder` imported `com.gym.cli.SampleDataSeeder`, so the app's data layer depended on the terminal package |
| Delete `tools/`, `scratch/`, `pptx_build/`, the submission archives | `tools/` and `scratch/` do not exist at the repo root and never did. `src/main/java/com/gym/tools/` is referenced by six Gradle tasks (`runSamples`, `runGym`, `screenshots`, `seedScreens`, `glassAb`, `motionStrip`), so it stays |

### What the change does

1. **New `com.gym.Main`** (`src/main/java/com/gym/Main.java`, 28 lines): a `final` class with a
   private constructor whose only job is `GymApp.main(args)`. `GymApp` keeps the JavaFX lifecycle,
   the theme, the window and the launch gates.
2. **`application.mainClass` is now `com.gym.Main`**, so `./gradlew run` and a packaged jar start the
   GUI shell. The gallery moved behind `runSamples`, the console stayed behind `runCli`.
3. **`SampleDataSeeder` moved from `com.gym.cli` to a new `com.gym.data` package**, with its own
   README. Both entry points seed from it, and neither one has to import the other. `DemoSeeder`
   (GUI) and the three CLI call sites import the new package.
4. **Deleted** `pptx_build/` (two files, 1289 lines) and `submission.rar` (13.8 MB), both referenced
   nowhere. `submission/` stays: it is the standalone CLI hand-in copy that `AGENTS.md` requires to
   keep compiling on its own.

The application path now has exactly one start: `Main` → `GymApp` → shell. Nothing on that path can
reach the console, which is what "the CLI is separate" has to mean in a running program rather than in
a directory listing.

---

## 4. Change 2: the demo paths write through their DAOs (PR #156)

Four places still announced work they never did. Each now calls the DAO the screen is supposed to own.

| Screen | Before | After |
|---|---|---|
| `LoginController` (the sign-in screen the shell loads on sign-out) | Accepted any non-empty identifier plus a 4-character password. Never touched the database. Its javadoc said "strictly no backend, DAO, or database logic" | Runs the real check, `Data.submit` → `Data.authenticate` → `AdministratorDao` + `Passwords` (rule 16), off the FX thread, with a busy state and one copy per failure: wrong credentials, inactive account, database unavailable. On success it publishes the name and role to the shell chip |
| `AppShellController.onLogout` | Left the previous operator's name and role in the chrome | Calls the new `clearSignedInUser()` before navigating |
| `TrainerProfileController.saveProfile` | Validated the hourly rate, then showed "Profile changes saved (demo)" and wrote nothing | Reads the row with `TrainerDao.findById`, sets the rate as `BigDecimal` scale 2, writes with `TrainerDao.update`, re-reads the stored value, and surfaces a DAO refusal verbatim |
| `AvailabilityController` | The open/closed switch already wrote through `TrainerAvailabilityDao`, but a second listener announced the flip as "(demo)" with a hardcoded `#SLOT-882` label | Second listener and the fake label gone; the switch answers from the saved row (rule 8) |
| `ScheduleController` | Three snackbar-only subscription stubs (`onSubscribe`, `onRenewSubscription`, `onCancelSubscription`) with no entry point and no DAO | Removed; engagements live on the coach dossier and the payment console through `TrainerSubscriptionDao` |

Two supporting pieces: the i18n bundles lost their "(demo)" strings and gained `login.error.invalid`,
`login.error.inactive`, `login.error.unavailable`, `login.error.passwordRequired`,
`login.action.verifying`, `coach.snackbar.saveFailed` (both `messages.properties` and
`messages_ar.properties`), and a new `LoginControllerAuthTest` runs the screen against a temporary
SQLite file and asserts that a four-character password and a wrong password are both refused.

---

## 5. Change 3: five M3 Expressive button sizes (PR #155)

`m3fx` could render one button: 40dp, round, label-large. M3 Expressive defines five size steps, and
this adds them to `M3Button` and `M3IconButton` as a property per axis that swaps a style class. The
numbers come from the androidx material3 1.5.0 token sets and are transcribed once, in enums.

| Step | Height | Icon | Sides | Icon gap | Label role | Outline |
|---|---|---|---|---|---|---|
| `EXTRA_SMALL` (`xs`) | 32dp | 20dp | 12dp | 4dp | label-large | 1dp |
| `SMALL` (default, `s`) | 40dp | 20dp | 16dp | 8dp | label-large | 1dp |
| `MEDIUM` (`m`) | 56dp | 24dp | 24dp | 8dp | title-medium | 1dp |
| `LARGE` (`l`) | 96dp | 32dp | 48dp | 12dp | headline-small | 2dp |
| `EXTRA_LARGE` (`xl`) | 136dp | 40dp | 64dp | 16dp | headline-large | 3dp |

- `M3Button` gains `size` (`ButtonSize`) and `buttonShape` (`ButtonShape`: round or square), plus the
  pressed corner that each step carries and a clip that follows the container.
- `M3IconButton` gains the same five heights, `buttonShape`, and a `width` (`IconButtonWidth`:
  narrow, default, wide) that sets the side space around the icon. The 48dp touch target becomes a
  floor, so a 32dp container still sits inside 48 and a 96dp one grows it.
- `m3fx.css` carries the radii, padding, label faces (including the RTL Arabic faces) and pressed
  corner rules; `ButtonSizeCssTest` parses the sheet and fails if it disagrees with the enums, and
  `ButtonSizeTest` pins the enums to the token table.

One visible change: `SMALL` uses the token's 16dp side space, not the library's previous 24dp, so a
default button is 16px narrower than before. The token value wins; there is no switch back to 24dp.

---

## 6. The new classes

### Added or moved by the three lanes

| Class | Package | Kind | From | What it is for |
|---|---|---|---|---|
| `Main` | `com.gym` | final class | #154 | The single application entry point; forwards to `GymApp` |
| `SampleDataSeeder` | `com.gym.data` | moved class + new package README | #154 | The seed dataset both entry points use, now owned by neither |
| `ButtonSize` | `io.m3fx.controls.button` | enum | #155 | The five button steps with every metric each one carries |
| `ButtonShape` | `io.m3fx.controls.button` | enum | #155 | Round or square, as a style class |
| `IconButtonSize` | `io.m3fx.controls.iconbutton` | enum | #155 | The five icon-button steps, including the container width formula |
| `IconButtonShape` | `io.m3fx.controls.iconbutton` | enum | #155 | Round or square for icon buttons |
| `IconButtonWidth` | `io.m3fx.controls.iconbutton` | enum | #155 | Narrow, default, wide |
| `LoginControllerAuthTest` | `com.gym.controller` (test) | test class | #156 | Proves the sign-in screen refuses a short password and a wrong one |

No new entity, DAO, controller or service class appears in any lane. The 13 entities and 11 enums of
`UML.md` §1 are untouched by everything that has a branch.

### Proposed, with no code yet

`Person` (abstract, over `Customer`, `Trainer`, `Administrator`) and `Billable` (interface, over
`Membership`, `TrainerSubscription`, `Session`), plus setter checks inside the existing entities. No
entity is added, renamed or merged. The diagram document under review is the live version; §8 says what
it settles without restating its diagrams.

---

## 7. Polymorphism: how it is achieved in the code that exists

Polymorphism here is not decoration. Each of these is a place where a call site stops asking what type
it is holding.

**7.1 An interface as the contract, and a registry instead of `instanceof`.** Every screen implements
`ScreenController`, whose whole contract is `Parent getRoot()`. `Screen` is an enum holding one
`Supplier<? extends ScreenController>` per screen (19 entries), so the shell resolves a screen key to a
controller, mounts the `Parent` it returns, and never knows the class. Adding a screen is one enum
constant; no dispatcher changes.

**7.2 An abstract base class plus a JavaFX skin.** `PressableControl` is abstract: it extends `Control`,
implements `Toggle`, owns press intent, selection and `ActionEvent` firing, and leaves the visuals to
its subclasses. `M3Button` and `M3IconButton` both extend it, and each holds its own
`static final class ... extends SkinBase<T>`; JavaFX instantiates the right skin at runtime. That is
inheritance doing one job (shared input behaviour) and one job only.

**7.3 Subclassing was deliberately not used for the new button sizes.** The five steps are an enum plus
a style class, not five subclasses. A `M3ButtonLarge` and a `M3ButtonXSmall` would multiply the class
count, break `FXML` bean properties and make a size change a type change. The enum carries the numbers,
CSS carries the visuals, and one control serves every step: polymorphism where the variation is
behaviour, parameterisation where it is data.

**7.4 A checked exception hierarchy.** `GymException extends Exception`, with `ValidationException`
(a value the app refuses) and `DatabaseException` (storage I/O) as its two subclasses. Callers catch
what they can answer for; `Data.submit`'s error path in the controllers is one such catch.

**7.5 Enums as types, not as constants.** The 11 enums of `UML.md` §1 type their fields
(`CustomerStatus`, `PaymentMethod`, `SessionStatus`, ...). What they do **not** do today is carry
behaviour: the legal transitions of rules 7, 13 and 18 are caller-side `switch` statements in the DAOs
and the CLI, so the same rule is written in more than one place. §8 is where that changes.

**7.6 What stays flat on purpose.** The 13 DAOs have no base class and the controllers have no
superclass beyond `ScreenController`. `DECISIONS.md` 36 examined those candidates and rejected them;
`DECISIONS.md` 77 retired the service layer for the same reason. Flatness here is a recorded decision,
not an oversight, and §9 is the only place this document argues with it.

---

## 8. The proposed model rework: one abstract class, one interface, setters that check

**Status: proposal, awaiting Abdelrhman's approval.** No code, nothing compiled, nothing run. The live
version is the diagram document under review, which is not in this repository yet; this section states
what it settles and points there for the diagrams, the rule-by-rule table and the call-site audit
rather than copying them.

### 8.1 What the rework changes

Two things, and the document is explicit that nothing else moves:

| Change | What it is | Why it earns its place |
|---|---|---|
| Polymorphism, abstract class | `Person` becomes the head of `Customer`, `Trainer` and `Administrator`, holding the four fields those three already declare identically (`id`, `fullName`, `phone`, `email`); each subtype answers `getDisplayName()` | one call site instead of three `instanceof` branches, and four declarations become one |
| Polymorphism, interface | `Billable` groups the three things a payment can settle (`Membership`, `TrainerSubscription`, `Session`) behind `customerId()`, `amountDue()` and `billingLabel()`; `Payment.forBillable(...)` is one dispatch | replaces three parallel factories called at ten sites, and lets a charge answer for its own amount instead of the caller branching on which of the three it holds |
| Encapsulation | the setters gain their own checks | see 8.3 |

No entity is added, renamed, split or merged; no field moves; no foreign key, enum literal or business
rule changes meaning. The 13 entities and 11 enums of `UML.md` §1 stay as they are.

### 8.2 What was dropped, and why this file does not carry a shape

The first draft had three abstract classes and five interfaces. The rebuilt version keeps one of each,
after an audit that checked every abstraction against real call sites instead of against taste:
`GymEntity` (an id-only base that generalises nothing the DAO layer needs), `PeriodAgreement` (it would
move four existing fields into a new class), and the interfaces `Validatable`, `Stateful<S>`,
`TimeSlotted` and `Confidential` (no caller in the tree holds one; every site already has the concrete
type, and the enum methods do the work without an interface). That is why this file names two
abstractions and no more: a shape that survived an audit is worth writing down, a shape that did not is
not.

### 8.3 Setter validation is an additional layer, not a replacement

This is the point that decides how the rework is written:

- **Nothing comes out of the DAO.** Every check a DAO makes today it keeps making. The DAO is the only
  place that can see the rest of the database, so it stays the authority for uniqueness, foreign keys,
  cross-entity matching and every rule that needs other rows.
- **The setter adds a check on top** for what the object can know about itself: a format, a range, or a
  value that contradicts another field of the same object.
- **Where a rule ends up in both places, both stay.** The setter refuses a bad value early, at
  assignment; the DAO refuses it again on the way to the database. That is deliberate duplication at a
  boundary, not a relocation: the two answer different questions ("is this value acceptable at all"
  versus "is this row acceptable in this database"), and neither can answer the other's. The diagram
  document states this rule by rule, in a table whose DAO column is untouched code.
- **What the rework does not do** is delete a DAO check, weaken one, or move one out.

### 8.4 What the proposal found wrong in the core today

Its own audit of `com.gym.model`, the DAOs, `com.gym.util`, `Data`, `GymRulesHelper` and the entry
points lists eight encapsulation problems that exist now, each with its file and line: a `status` the
DAO silently defaults to `ACTIVE`, an `id` that stays writable for the life of the object,
`equals`/`hashCode` that make two unsaved entities equal, `GymBackupSnapshot` handing out its live
internal lists, `double` money in the payment screen where the CLI uses `BigDecimal`, a process-wide
`DatabaseConnection` target that any menu can repoint, a `public static` non-final launch flag, and raw
date and phone strings that every DAO re-parses.

Seven are scoped to a model class, a controller or one CLI menu. The eighth is deliberately deferred,
because it ripples into all 13 DAOs and every screen; the document says so instead of proposing it.
This is the part of the proposal closest to the instructor's encapsulation requirement, and it is the
part this file cannot summarise without losing the line numbers, which is why it points at the source.

---

## 9. What has to happen before any of the rework is written

1. **`UML.md` first.** It owns the model, so the `Person` hierarchy, `Billable` and the setter checks
   reach `UML.md` §1, §1b and §7 before they reach code (`DOCS_STANDARD.md` §1).
2. **If the rework is approved, `DECISIONS.md` 36 has to be superseded, not ignored.** That entry
   examined the inheritance candidates and chose flat entities. Adding `Person` above three entities
   reverses part of it, and the honest record is a new numbered entry that says which part of 36 it
   replaces and why the instructor's requirement changed the trade-off. The rest of 36 still holds: the
   DAOs stay flat, and no other hierarchy is proposed. Until Abdelrhman approves, the flat model is the
   design and the rework is a proposal.
3. **Two lanes both append a `DECISIONS.md` entry numbered 100** (#154 for the entry point, #155 for the
   button sizes). Entries are append-only and never renumbered, so whichever merges second takes 101.
   That is a merge-time edit, not a code change.
4. **Shared files.** #154 edits `AGENTS.md` and the root `build.gradle`; `AGENTS.md` Step 6 (read every
   removed line before merging) applies to both.

---

## 10. How polymorphism and encapsulation are achieved, in one paragraph

A screen is an interface (`ScreenController`) reached through a registry, so the shell never asks what
it is holding; a pressable control is an abstract class (`PressableControl`) whose subclasses supply
their own skin, so input behaviour is written once; the button sizes are an enum and a stylesheet rather
than five subclasses, because the variation is data; errors are a two-level checked hierarchy so a
caller can answer for a refused value without swallowing a storage failure. Encapsulation today is
private fields behind accessors, with the rules enforced one layer up in the DAOs and `GymRulesHelper`;
the rework under review adds a second layer inside the setters for what an object can check about
itself, and leaves every DAO check exactly where it is.

---

## 11. What is proven, and what is not

| Claim | Evidence |
|---|---|
| The three lanes compile and their tests pass | CI on each pull request (`.github/workflows/ci.yml` runs `./gradlew build` under Xvfb on every `pull_request`) |
| The sign-in screen no longer accepts a 4-character password | `LoginControllerAuthTest` (PR #156) |
| The five size steps match the androidx tokens | `ButtonSizeTest`, `ButtonSizeCssTest`, `M3ButtonSizeTest`, `M3IconButtonSizeTest` (PR #155) |
| The app opens at `com.gym.Main` and the console is unreachable from it | `build.gradle` and the single import direction into `com.gym.data` (PR #154); no test asserts it |
| Each button size looks right on a real screen | **not proven.** #155 has no screenshots; the sizes are pinned numerically, not visually |
| The reworked model works | **not proven, and not claimed.** It has no code, no compile and no tests |

Nothing in these lanes ran on a developer machine, per the work order: the pull requests are the
artifact and CI is the proof.

---

## 12. Where the live proposal is

The diagram document under review is the live version: the rebuilt hierarchy, the audit that cut four
interfaces, the rule-by-rule table, the eight encapsulation problems and the four questions it puts to
Abdelrhman all live there, and it is not in this repository yet. This file states only what it settles
and does not restate it.

When the rework is approved, the order is `docs/UML.md` first, then a numbered `DECISIONS.md` entry,
then code.
