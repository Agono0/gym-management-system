# Number audit — what each screen claimed, what it says now, and why

Every item here was a number on screen that disagreed with the database it was reading. Each entry
names the cause before the fix, because the cause decides whether the app or the fixture is wrong.

Truth values come from the populated fixture (`./gradlew seedScreens`, 24 customers, 24
memberships, 26 payments, 14 equipment rows, 56 sessions).

## 1. Membership tier prices and the yearly card

**Was:** Monthly `$3,166.67`, Yearly `No agreements sold yet`. **Now:** Monthly `$850.00`, Yearly
`$7,800.00` with `4 active now · 5 sold in total`. Quarterly was never wrong (`$2,300.00`).

**Cause:** app, and the worst one in the list. `MembershipDao.mapRow` parsed the plan column with
`PlanType.valueOf(...)` and caught the failure by substituting `MONTHLY`. The enum is
`MONTHLY/QUARTERLY/YEARLY`; the fixture wrote `ANNUAL`. So all five annual agreements were read as
monthly: the monthly average became (850×10 + 7800×5)/15 = 3,166.67, and the yearly bucket was
empty, which is what made the card claim no annual agreement had ever been sold.

**Fix:** an unrecognised value is no longer guessed. `EnumColumn.require` throws naming the table,
the column, the row id and the accepted values, and the message reaches the screen through the
existing load-error state. The fixture writes `YEARLY`, the value the app actually stores.

## 2. Plan distribution chart

**Was:** Monthly 6, Quarterly 6, Yearly 0 (the yearly bar simply absent). **Now:** Monthly 2,
Quarterly 6, Yearly 4, matching the active, unexpired agreements in the database.

Same cause and same fix as item 1. This was the same defect seen on a second screen.

## 3. Accounts Receivable

**Was:** `$67,700.00`. **Now:** `$71,450.00`.

**Cause:** app and fixture. `PaymentController.computeOutstandingBalance` skips a session that is
covered by a subscription, and it tested `getSubscriptionId() != null`. The fixture wrote `0` for
"no subscription", which is not null, so every priced session was treated as covered and dropped
out of the receivable: memberships 54,200 + subscriptions 13,500 + sessions 3,750 = 71,450, and the
screen showed the first two parts only.

**Fix:** the app treats `0` as "none" as well as null, in both the controller and the CLI rule
helper. The fixture writes `NULL`.

## 4. Dashboard delta badges

**Was:** `of 0 total`, `from 0 payments` beside a headline of 21 and `$200.00`, and the values
changed between captures of the same screen. **Now:** `of 24 total`, `from 1 payments`.

**Cause:** app. `applyKpiCopy` ran before the three fields it reads were assigned, so the badges
rendered the previous pass's values.

## 5. Member profile weight

**Was:** `71.5 kg / 25.4 %` on the profile while the progress screen for the same member showed
`67.3 kg / 23.0 %`. **Now:** both read `67.3 kg / 23.0 %`.

**Cause:** app. The profile took `progress.get(size - 1)` from a query ordered `record_date DESC`,
so the last element was the oldest reading.

## 6. Session at capacity 2 of 1

**Cause:** fixture. `SessionDao.requireSlotHasRoom` enforces rule 17 on every write; the seeder
inserted sessions with raw JDBC and could put more confirmed sessions in a slot than it holds.

**Fix:** the fixture tracks the room left per slot and leaves a session unattached rather than
overfilling one. No app change: the app was already right.

## Still open

- The Floor Density Radar card is hardcoded (Cardio 90%, Free Weights 75%, Studio 40%) and says
  "Live zone utilisation right now". Nothing feeds it.
- Trainer list `SLOTS BOOKED TODAY 1 / 42` and `11.4 %` against 8 sessions and 42 capacity.
- The medical console empty state contradicting the dossier beside it (unreproduced so far).
- The seeder still writes with raw JDBC. Every fixture defect above came from that: it can produce
  states the DAOs forbid. Rewriting it through the DAOs removes the whole class.
