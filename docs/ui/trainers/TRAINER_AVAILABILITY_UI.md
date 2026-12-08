# Trainer Availability & Slot Capacity — UI Reference

**Status:** describes the screen as it is built on `main`.
**Controller:** `com.gym.controller.AvailabilityController`
**View:** `src/main/resources/fxml/availability.fxml` (loaded through `FxmlSupport.load(this, "availability")`)
**Copy:** every string below is an `availability.*` key in `com/gym/i18n/messages.properties`, with the Arabic values in `messages_ar.properties`
**Registry entry:** `Screen.AVAILABILITY("availability", AvailabilityController::new)`

> **What changed in this file.** Version 2.4.0 of this document specified a screen that was never
> built: a seven-day matrix of per-slot cards with `M3GaugeChart` speedometers, `M3Stepper` cap
> pickers, `M3GlowShadow` pulses and keyboard shortcuts, in a file named `trainer_availability.fxml`.
> The shipped screen is different in every one of those details. Sections 1–6 below describe what the
> screen actually does; section 7 lists what the old spec asked for and the screen does not have, so
> nobody reads a promise where the code has a gap.

---

## 1. What the screen is

One coach's week of bookable training slots, read from and written to SQLite:

| Fact on screen | Source |
|---|---|
| Coach roster in the split button | `TrainerDao.findAll()` |
| The week's slots for the selected coach | `TrainerAvailabilityDao.findByTrainerId(id)`, filtered to the visible Monday–Sunday week |
| Occupancy per slot | `SessionDao.findAll()`, counting `SessionStatus.CONFIRMED` rows per `availabilityId` (`UML.md` rule 17) |
| Caps, status, inserts and deletes | `TrainerAvailabilityDao.update/insert/delete` (`UML.md` rule 8) |

There is no service tier (`DECISIONS.md` 77/78): the controller talks to the DAOs directly, every
`ValidationException` surfaces in a snackbar, and the rules live in the DAO.

**How a user reaches it:** the command palette (`Ctrl+K` → `09. Availability Matrix`,
`shell.palette.09.*`). The app bar's back arrow returns to the Schedule screen through
`AppShellController.openScreenViaRail("navSchedule", Screen.SCHEDULE, null)`; when the screen is
mounted outside the shell (a preview window), the arrow answers with a snackbar instead.

---

## 2. Layout

`StackPane viewRoot` → `VBox`:

1. **`M3TopAppBar`** — title `availability.title`, back arrow `btnNavBack`.
2. **Control strip** (`flat-bar` + `control-strip` style classes) — a `FlowPane` that wraps at narrow widths:
   - `M3SplitButton btnCoachSelector`: its menu is rebuilt from the roster after every load, one item
     per coach labelled `Full Name (#id)`; selecting one reloads the week.
   - Week navigation: `btnPrevWeek` / `lblDateRange` / `btnNextWeek` / `btnToday`.
   - Daily cap: `M3Slider dailyCapSlider` (1–10, discrete, snapped) + `btnApplyDailyCap`.
   - `btnBatchPublish` opens the batch publisher sheet.
3. **Content host** (`StackPane contentHost`) around `workspaceView`, so a load can swap in
   `UiKit.loadingState()` and a failure can swap in `UiKit.errorState(message, retry)`:
   - `M3Card cardDensityBanner`: `lblDensityStats` (confirmed / capacity / saturation / peak hour) and
     `M3Heatmap heatmapDensity` (7 rows = Mon–Sun, 16 columns = 06:00–21:00, cell = booked ÷ cap).
   - `emptyWeekState`: shown only when the week has no slots; its button opens the batch publisher.
   - Calendar block: `M3ActivityCalendar calendarGrid` (an annual, one-cell-per-day grid) under the
     captions `availability.calendar.title` / `.caption`.
4. **Bottom command bar** (`flat-bar` + `bottom-command-bar` style classes) — the selected slot: `lblSelectedSlotTitle`,
   `lblSlotOccupancy`, `M3Switch switchSlotOpen`, `M3Slider sliderSlotCap` (1–10) + `lblSlotCapValue` +
   `btnSaveSlotCap`, `slotPickerBtn` (opens a menu of the week's slots) and `deleteSlotBtn`.
5. **`M3BottomSheet bottomSheetBatchPublish`** — the batch publisher: `txtBatchStartDate`,
   `txtBatchEndDate`, `txtBatchStartTime`, `txtBatchEndTime`, `batchCapSlider` (1–10),
   `lblBatchValidation`, `btnCancelBatch`, `btnConfirmBatchPublish`.

---

## 3. Data flow

```
constructor
  viewRoot = FxmlSupport.load(this, "availability")   // injects every @FXML field
  wireView()                                          // ids, handlers, switch listener
  installFeedbackLayer(topAppBar)                     // M3Overlay on the scene root
  wireCoachSelector()                                 // menu from the roster loaded so far
  wireSlotControls()                                  // cap caption follows the slider
  loadSchedule()

loadSchedule()  -> Data.loadAsync(contentHost, work, onSuccess, onError)
   work      (off the FX thread): Data.ensureReady(); TrainerAvailabilityDao + SessionDao + TrainerDao
   onSuccess (FX thread): restore workspaceView, rebuild the roster menu, refreshWeekView()
   onError   (FX thread): UiKit.errorState(message, this::loadSchedule)

refreshWeekView()   -> week header, heatmap cells, banner stats, empty state, refreshSlotBar()
refreshSlotBar()    -> selected slot title/occupancy/switch/cap
```

Every mutation runs through `Data.submit(...)` and then calls `loadSchedule()` again, so the screen
re-renders from the database instead of patching rows in place. Navigation between weeks
(`onPrevWeek`, `onNextWeek`, `onToday`) only moves `weekStart` and calls `refreshWeekView()`; the
week is re-queried on the next `loadSchedule()`.

---

## 4. Actions

| Control | Method | What it does |
|---|---|---|
| Coach menu item | `selectCoach(id)` | Sets the coach, relabels the split button, reloads |
| `btnPrevWeek` / `btnNextWeek` / `btnToday` | `onPrevWeek` / `onNextWeek` / `onToday` | Moves `weekStart` (Monday-anchored) and re-renders |
| `btnApplyDailyCap` | `onApplyDailyCap()` | Writes the slider cap to **every slot of the selected slot's day** through `TrainerAvailabilityDao.update` (today when no slot is selected) |
| `btnBatchPublish`, `emptyWeekAction` | `onBatchPublish()` | Opens the sheet prefilled with the visible week |
| `btnConfirmBatchPublish` | `onConfirmBatchPublish()` | Validates the form, then inserts one 60-minute `OPEN` slot per hour per day in the range with the chosen cap |
| `slotPickerBtn` | `openSlotPickerMenu()` | Menu of the week's slots: `date time-time · booked/cap · STATUS` |
| `switchSlotOpen` | `onToggleSlotOpen(open)` | Persists `OPEN`/`CLOSED` through the DAO; a failure re-reads the row so the switch cannot lie |
| `btnSaveSlotCap` | `onSaveSlotCap()` | Re-reads the slot, writes the slider cap, reports the saved row |
| `deleteSlotBtn` | `onDeleteSlot()` | Refuses while the slot has CONFIRMED sessions; otherwise confirms in an `M3Dialog` and deletes |
| `btnNavBack` | `onNavigateBack()` | Back to Schedule through the shell, or a snackbar outside it |

Batch-form validation is inline and local (`availability.validation.dateOrder` /
`.timeOrder` / `.format`): ISO dates that parse, and an end strictly after the start. The DAO still
owns `startTime < endTime` and `maxCustomers > 0`, so the controller's check is the friendly message,
not the rule.

---

## 5. Business rules the screen obeys

- **Rule 8 (slots and caps):** the per-slot cap and the daily cap are writes to
  `TrainerAvailability.maxCustomers`; the batch publisher creates real rows. A slot's status is
  only ever `OPEN` or `CLOSED`.
- **Rule 9 (ISO-8601):** the batch fields take `yyyy-MM-dd` and `HH:mm`; slot dates are compared as
  `LocalDate`, never as strings.
- **Rule 13 (`FULL` is derived):** the screen never offers `FULL` as a choice. The occupancy line
  reads `availability.slot.occupancyFull` = "booked / cap CONFIRMED (rule 17)" and the banner
  carries the `availability.banner.derived` note.
- **Rule 17 (`CONFIRMED` only):** occupancy and the delete guard count `SessionStatus.CONFIRMED`.
- **Rule 18:** this screen never writes a session; it only reads them.

---

## 6. Empty, loading and failure states

- **Loading:** `contentHost` holds `UiKit.loadingState()` while the DAOs run.
- **No coaches:** the split-button menu carries `availability.menu.noCoaches`.
- **No slots this week:** `emptyWeekState` appears with `availability.empty.title` and a Batch Publish
  action; the slot picker carries `availability.menu.noSlots`.
- **No slot selected:** the bar reads `availability.slot.noneBelow` / `.noneList`, and each action
  answers with its own "pick a slot first" snackbar.
- **DAO failure:** `UiKit.errorState` with a retry, or the DAO's `ValidationException` message in a
  snackbar.
- **Nothing on this screen is invented:** there is no sample roster, no placeholder occupancy and no
  demo week. An empty database renders the empty state.

---

## 7. Specified in v2.4.0, not implemented

The following came from the old version of this document. None of it is in the code, so it is listed
here rather than described as behaviour. Each line says what the screen does instead.

| v2.4.0 claim | What the screen does |
|---|---|
| Seven-day matrix of per-slot **cards** (`M3Card` per hour) | One `M3ActivityCalendar` annual grid plus a `M3Heatmap` of the week's hours; individual slots are reached through the slot-picker menu and the bottom bar |
| `M3GaugeChart` speedometer inside each slot card | No gauge anywhere on this screen; occupancy is a number in `lblSlotOccupancy` and heatmap intensity |
| `M3GlowShadow` pulse when a slot reaches `FULL` | Not implemented |
| `M3Stepper` for the daily cap and the batch cap | `M3Slider` in both places, 1–10 discrete; the stepper could not express a cap and rendered empty (`id="stepperDailyCap"` / `"stepperBatchCap"` survive only as node ids) |
| Heatmap of 7 days × 8 hours (07:00–20:00) | 7 × 16, 06:00–21:00 |
| Keyboard shortcuts (`Ctrl+P`, `T`, `Space`, `+`/`-`, `Esc`) | Not implemented; navigation is by control |
| Responsive tiers (compact single-day timeline, medium 3-day window) | The control strip wraps (`FlowPane`); the calendar and heatmap do not re-flow by tier |
| Batch publisher reporting "Publish 20 Hourly Slots" | No count preview; the snackbar reports the number actually inserted |
| `M3SplitButton` "Elena Rostova (Olympic Lifting)" as the active coach | The button shows the real coach from the roster, `Full Name (#id)` |
| Controller sample with `TrainerService`, `SchedulingService`, `computeOneHourLater()` mock and `M3ActivityCalendar.populateSlots(...)` | No service tier; the controller calls the DAOs directly and has no `populateSlots` contract |
| `src/main/resources/fxml/trainer_availability.fxml` | `src/main/resources/fxml/availability.fxml` |
| Annual activity calendar described as a booking matrix | The grid is a one-cell-per-day year view of CONFIRMED sessions: `populateActivityCalendar()` fills it from the per-date counts the load task already read, capped at the control's nine-step scale. It is not a booking matrix and shows no slot-level occupancy |

One copy string still carries a demo number from that spec: `availability.banner.placeholder`
(`Confirmed Sessions: 38 / 52 …`). It is replaced by real values on the first render and is recorded
here rather than left to be mistaken for data. `availability.coach.placeholder` used to name a demo
coach (`Elena Rostova (#101)`) and now asks the user to choose one.

---

## 8. Related documents

- `docs/UML.md` §5 — the controller contract and the `TrainerAvailability` entity.
- `docs/DECISIONS.md` 77/78 — no service tier, rules in the DAOs.
- `docs/ui/workouts/SCHEDULE_CALENDAR_UI.md` — the screen this one is reached from and returns to.
