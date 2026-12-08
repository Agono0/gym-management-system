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

**Was:** `$67,700.00`. **Now:** `$71,450.00` on the old fixture, `$30,600.00` on the fixture that
obeys rules 11 and 12 (see item 9: a covered session no longer carries a price, and a payment
links to one target instead of to a membership and a session at once). The arithmetic did not
change; what the fixture says members owe did. `renders/number-audit/payment-after.png` is the
current capture, so it shows both changes at once: the app reading `0` as "no subscription", and
the fixture no longer pricing sessions a subscription covers.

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

## 7. Trainer list "SLOTS BOOKED TODAY"

**Was:** `1 / 42` against 8 sessions on the agenda. **Now:** `6 / 42`.

**Cause:** app. The card counted only `CONFIRMED` sessions, so today's three completed sessions did
not exist as far as it was concerned. The agenda lists all eight, which is what a reader compares
against.

**Fix:** booked today = confirmed + completed (a cancelled session freed its slot, a no-show never
used it), against the same capacity denominator. Rule 17's capacity check still counts `CONFIRMED`
only, because that is the rule's own definition.

The `11.4 %` on the neighbouring card is a different metric: 24 assigned athletes against the
week's published slot capacity, not slot fill. It is right for what it measures and its tooltip
says so, but the card is titled `STAFF CAPACITY UTILIZATION` and sits beside a slots card, so it
reads as slot fill. Renaming it is one bundle key and belongs with the copy batch.

## 8. Floor Density Radar

**Was:** Cardio 90 %, Free Weights 75 %, Studio 40 %, subtitled "Live zone utilisation right now".
**Now:** the card is gone.

**Cause:** app. The three percentages were hardcoded in `dashboard.fxml`, no query fed them,
`DashboardController.densityBar` was dead code from a wiring that never happened, and "Studio" is
not a category that exists in the equipment table. A live claim about the present with nothing
behind it, on the first screen anyone opens.

**Fix:** removed rather than relabelled. Real zone utilisation needs a per-zone capacity that the
schema does not have; equipment readiness per category does exist and would make an honest card,
but that is a new card with new copy, not tonight's work.

## 9. The seeder writes through the DAOs

`SeedGymDb` used 13 raw `INSERT INTO` statements and called no DAO, so the fixture could hold states
the application forbids. It now builds model objects and calls `Dao.insert` for every row, and the
first run through the layer was refused **44 times**:

- **31 sessions, Rule 11** ("session customer/trainer must match the linked subscription"). The old
  fixture attached a subscription to every completed session regardless of whose it was, and priced
  it as well. A covered session now carries no price, and only a subscription belonging to that
  member with that coach covers it.
- **9 payments**, three ways: "nothing to pay for session #N (price EGP 0)", "cannot take a payment
  for CANCELLED session", "subscription #N is already fully paid". The old fixture gave every
  payment a membership *and* sometimes a session (rule 12 forbids both), priced sessions a
  subscription covered, and paid some subscriptions twice.
- **4 medical profiles**, "Doctor phone is required". The rule itself was wrong rather than the
  fixture: a member with a condition and no doctor could not have a profile. The phone is optional
  now (item 11) and those four members are back in the fixture without one.

Two more fixture states were caught before the DAO layer got that far, both from the phone rule:
every seeded phone was written with spaces (`0100 555 1001`), which `PhoneUtil` refuses, so no
seeded member, coach or staff row could have been saved through the app's own forms. Phones are now
stored as the 11 digits the validator accepts.

What the fixture still holds after the rewrite, verified against the database: 24 customers, 24
memberships (10 monthly / 9 quarterly / 5 yearly), 26 payments each linked to exactly one target,
56 sessions with 0 over-capacity slots and 0 sessions in another day's or another coach's slot, 47
attendance rows for members whose membership was active that day, 64 progress records, 10 medical
profiles, 14 equipment rows, 168 slots.

## 10. Live workout HUD

**Was:** mean velocity `0.68 m/s`, peak velocity `0.92 m/s`, velocity loss `-14.2 %`, heart rate
`184` with a `184 BPM · 97 % MAX HR · ZONE 5` strip above the screen, `Estimated 1RM: 168.5 kg`,
`Accumulated Tonnage: 11,200 kg`, a `3.2s / 2.1s / 0.9s` tempo, a target load of `0 kg`, a set
tracker reading `Set 1`, and an RPE row with `8.5` pre-selected as if a rating had been logged.

**Now:** every one of those values is a dash in the FXML and in both bundles, the heart-rate strip
and the RPE row are not on the screen, the set tracker shows the dash and the target load the
app's empty-weight copy, and the elapsed clock and rest countdown run only while a CONFIRMED
session is loaded.

**Cause:** app. `LiveWorkoutController` never wrote any of those labels; they were FXML attributes
and bundle values, so the screen stated measurements nobody took beside a coach mid-set, and the
runtime dash state was English literals written by the controller. The app already knew there was
no source: the member profile dashes its VBT tile for the same reason.

**Fix:** the dashes live in the markup and the bundle, so Scene Builder and a screenshot show the
same honest state the app shows, in both languages. The heart-rate strip is gone rather than dashed
because the widget draws its own zones and defaults to 142 bpm with no data; a dash inside a zone
bar would still claim a zone. The RPE row is gone because nothing stores an RPE: the buttons had no
handler and the session model has no field for it.

## 11. A medical profile without a doctor

**Was:** `MedicalProfileDao.validate` called `PhoneUtil.requireValid(mp.getDoctorPhone(), ...)` on
every profile, so a member with no doctor could not have one saved. **Now:** the number is checked
when it is present and left alone when it is not.

**Cause:** app, a rule rather than a number. Four of the ten seeded members have a condition, an
allergy or an injury and no doctor, and all four were refused, which would have left them with no
medical record at all.

## Still open
- The medical console empty state contradicting the dossier beside it (unreproduced so far).
- Decided: the doctor phone is optional. `MedicalProfileDao` required one on every profile, so a
  member with a condition and no doctor could not have a medical profile at all, which is the wrong
  trade for a gym. The number is validated when it is there and left alone when it is not; the
  fixture carries four members with no doctor again.
- The floor traffic chart's x-axis is a bucket index (1-15 for the hours 07:00-21:00), not an hour,
  so a reader takes check-ins at 07:00 for check-ins at 01:00. Labelling, not data.
