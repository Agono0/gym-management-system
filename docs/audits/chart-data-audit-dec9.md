# Chart and timeline data audit — 9 Dec 2026

Scope: every chart, timeline, sparkline, donut, gauge and heatmap instance in the running app
(`src/main/java/com/gym/controller`, `src/main/resources/fxml`). The m3fx component gallery
(`com.gym.MainApp`, `./gradlew runSamples`) is a development showcase that draws sample numbers on
purpose and is not part of the app, so it is out of scope.

Method for each one: read the control, the series it is handed, and the DAO query or list behind
that series; state what the chart actually shows (axis, unit, what one point is); compare that with
the card title, badge and surrounding copy; fix the ones that disagree with their own label.

Base: `main` @ `935e967`. Branch: `fix/chart-data-truth-dec9`.

## Summary

25 chart instances on 10 screens. **8 were wrong** and are fixed here; the other 17 plot what
their labels claim. One control-level fix came with them (`M3SplineChart` used to drop a
single-sample series, so a member with one reading saw an empty trajectory). Three items are
reported but not changed: two label-only mismatches that need a new key in the shared i18n bundles,
and one axis limitation (see "Reported, not changed").

## Dashboard (`dashboard.fxml`, `DashboardController`)

| # | Control | Series and source | What it shows | Verdict |
|---|---|---|---|---|
| 1 | `trafficSplineChart` (M3SplineChart) | `todayHourlyLoad` / `baselineHourlyLoad` from `AttendanceDao.findAll()`, check-ins bucketed by hour | X axis was the point index ("1"…"15") under an "Hourly Attendance & Floor Traffic" title; the buckets started at 07:00 and a 06:00 check-in was clamped into the 07:00 bucket | **Defect, fixed** |
| 2 | `memberSparkline` (M3Sparkline in `statActiveMembers`) | was `attendanceTrend`: daily check-in counts | Check-in counts plotted inside the ACTIVE MEMBERS card, i.e. a different metric under the card's label | **Defect, fixed** |
| 3 | `revenueSparkline` (M3Sparkline in `statDailyRevenue`) | 14-day sum of non-voided payments (`PaymentDao.findAll()`, rules 6/19), last point = today | Money per day, one point per day | Correct |
| 4 | `equipmentDonutChart` (M3DonutChart) | `EquipmentDao.findAll()` split available / in maintenance / retired | Unit counts per state; rings sum to the unit total; centre = available ÷ total, subtitle "Operational" | Correct |
| 5 | `planBarChart` (M3BarChart) | active agreements per `PlanType` (`MembershipDao.findAll()`, ACTIVE and unexpired) | Three labelled bars: monthly / quarterly / annual agreements | Correct |

Fix 1: the chart now plots 16 buckets, 06:00–21:00 (the opening window the availability slots and
both density heatmaps already use), and each point carries its hour as the X label. The LIVE
VELOCITY chip reads the same bucket, so the chip and the curve cannot disagree about "this hour".

Fix 2: the sparkline is now `activeMembersTrend` — per day, the number of distinct ACTIVE customers
whose recorded membership period covers that day (cancelled plans excluded), oldest point first.
The last point is today. A member with no membership row is counted by the KPI but not by the
trend; the trend is "members on a live plan", which is the closest honest reconstruction from the
rows that exist.

## Attendance (`attendance.fxml`, `AttendanceController`)

| # | Control | Series and source | What it shows | Verdict |
|---|---|---|---|---|
| 6 | `occupancyGauge` (M3GaugeChart, max 200) | people currently inside (today's open check-outs, `AttendanceDao.findAll()`) | Headcount against the 200 safety cap, but the unit was the control default `%`: the gauge printed "42%" while the needle sat at 42/200 | **Defect, fixed** |
| 7 | `peakHoursHeatmap` (M3Heatmap, "HOURLY ATTENDANCE DENSITY (PEAK HOURS)") | **nothing** — the snapshot built an `int[24] hourLoad` and threw it away | An empty grid under a title that promises peak hours | **Defect, fixed** |

Fix 6: the unit is now the cap itself (`/200`), so the number and the needle mean the same thing.

Fix 7: the snapshot now builds a 7×16 matrix (Mon–Sun × 06:00–21:00) of this week's check-ins,
normalized to the busiest cell, and the heatmap is filled from it. Check-ins outside the opening
window, or outside the current week, have no cell in this grid and are not plotted.

## Availability (`availability.fxml`, `AvailabilityController`)

| # | Control | Series and source | What it shows | Verdict |
|---|---|---|---|---|
| 8 | `heatmapDensity` (M3Heatmap 7×16) | this week's slots of the selected coach (`TrainerAvailabilityDao.findByTrainerId`) + rule-17 CONFIRMED sessions per slot | Booked ÷ capacity per weekday-hour — but written cell by cell, so when two slots shared an hour the last one overwrote the first, and the banner's "Peak" named whichever slot came last | **Defect, fixed** |
| 9 | `calendarGrid` (M3ActivityCalendar) | CONFIRMED sessions per date for the calendar year | One cell per day, darker = more booked slots; matches the card's "One cell per day; darker cells mean more booked slots" | Correct plot; footer wording reported (below) |

Fix 8: slots are aggregated per cell first (sum booked, sum capacity), the intensity is the
aggregate ratio, and the peak cell is read from the aggregate. When nothing in the week is booked
the banner says "Peak: none" instead of naming a 0% hour.

## Customer profile (`customer-profile.fxml`, `CustomerProfileController`)

| # | Control | Series and source | What it shows | Verdict |
|---|---|---|---|---|
| 10 | `radarAthleteCapacity` (M3RadarChart) | six axes, **no series** — nothing in the app measures member capacity | The instrument and its axes, with the card's own "No capacity data yet…" line | Correct (deliberate honest empty) |

## Membership (`membership.fxml`, `MembershipController`)

| # | Control | Series and source | What it shows | Verdict |
|---|---|---|---|---|
| 11 | `conversionFunnelChart` (M3BarChart — the field name is a leftover from the invented funnel it replaced) | active agreements per `PlanType` (`MembershipDao` rows) | Three labelled bars; card reads "PLAN DISTRIBUTION" / "ACTIVE BY PLAN", series "Active agreements" | Correct |

## Progress (`progress.fxml`, `ProgressController`)

| # | Control | Series and source | What it shows | Verdict |
|---|---|---|---|---|
| 12 | `splineBiometrics` (M3SplineChart) | `ProgressRecordDao` readings for the selected member, filtered to the horizon window | One point per reading: weight (kg) and body fat (%) on a shared index axis, dated "MM-DD" | Correct data; see caveat 1 |
| 13 | `activityHeatmap` (M3ActivityCalendar) | the member's check-ins per date (`AttendanceDao.findByCustomerId`) | One cell per day of the current year, darker = more visits | Correct |
| 14 | `donutComposition` (M3DonutChart) | lean mass and fat mass derived from the latest reading | Two rings that sum to the body weight in the centre ("Total mass") | Correct |
| 15 | `scatterVbt` (M3ScatterPlot) | **no series** — no velocity data is recorded | Empty plot beside "No VBT data recorded yet" | Correct (deliberate honest empty) |
| 16 | `timelineAnthropometrics` (M3Timeline) | one entry per reading, newest first | Date + weight, body fat and the recorded tape measurements | Correct |

Caveat 1: the trajectory chart puts kilograms and percent on one shared Y axis. The units are in the
series names (legend and tooltip), but the axis itself carries no unit and the body-fat curve is
flattened by the weight scale. Fixing that properly needs a second axis in `M3SplineChart`, which is
a control change beyond this pass; the labels are at least unambiguous today.

## Schedule (`schedule.fxml`, `ScheduleController`)

| # | Control | Series and source | What it shows | Verdict |
|---|---|---|---|---|
| 17 | `slotDonutChart` (M3DonutChart) | the selected session's slot: CONFIRMED occupancy and `cap − booked` | Booked vs free places, centre "booked/cap" — the rings sum to the centre's denominator | Correct |
| 18 | `sessionTimeline` (M3Timeline) | the selected session | Two nodes: the booking (with the session date) and the current status | Correct; wording nit in "Reported, not changed" |

## Staff (`staff.fxml`, `StaffController`)

| # | Control | Series and source | What it shows | Verdict |
|---|---|---|---|---|
| 19 | `auditTimeline` (M3Timeline) | nothing — the data model records no administrator actions | One honest placeholder: "No audit trail recorded yet" | Correct |

## Trainer list (`trainer-list.fxml`, `TrainerListController`)

| # | Control | Series and source | What it shows | Verdict |
|---|---|---|---|---|
| 20 | `chartSpecialization` (M3RadarChart, "Coaching Domain Coverage") | coaches counted per specialization keyword (`TrainerDao`) | A domain polygon whose values were each count scaled to the biggest domain, so the tooltip read "Coaches per domain / Strength: 100.0" for a roster of four | **Defect, fixed** |
| 21 | `heatmapBookingDensity` (M3Heatmap 7×16) | this week's CONFIRMED sessions per weekday/hour (`SessionDao`), normalized to the busiest cell | Booking density, 06:00–21:00 | Correct |

Fix 20: the radar is handed the raw coach counts and its web is scaled to the busiest domain, so a
point reads "Strength: 4.0" — four coaches.
The domain names on the axes are the names the rest of the app uses: a word in the gym vocabulary
takes the vocabulary's spelling ("HIIT", "CrossFit", "Pre/Postnatal") and any other specialization
is free text and keeps the capitals its author typed. Lowercasing each word and re-capitalizing it,
which is what the old code did, put "Pre/postnatal" and "Hiit" on the axes.

## Trainer profile (`trainer-profile.fxml`, `TrainerProfileController`)

| # | Control | Series and source | What it shows | Verdict |
|---|---|---|---|---|
| 22 | `gaugeCapacity` (M3GaugeChart) | assigned athletes (`CustomerDao`) ÷ capacity | Saturation percent, copy "3 athletes · 3/40 capacity (7%)" — but the denominator summed **every slot the coach had ever published**, so it grew with each published week and a full book drifted towards 0% | **Defect (wrong query), fixed** |
| 23 | `chartCompetency` (M3RadarChart, "Coaching Competency Radar") | **invented**: 82/70/78/66/80/74, identical for every coach, series named after the coach | Six competency scores that nothing in the app measures | **Defect, fixed** |
| 24 | `heatmapWeeklySchedule` (M3Heatmap 7×16) | this week's CONFIRMED sessions per weekday/hour (`SessionDao.findByTrainerId`) | The coach's booking density, 06:00–21:00 | Correct |
| 25 | `timelineCertifications` (M3Timeline) | the coach's certification column, split on commas | One node per certification on file, with an honest placeholder when the list is empty | Correct |

Fix 22: the denominator is now the places still published from today to the end of this week
(CLOSED slots excluded) — the same window the roster screen's own saturation uses, so the two
screens agree about one coach. When nothing is left published the gauge has no denominator at all,
so it shows its empty state (dash plus "No data", percentage line hidden) instead of claiming 0%
saturation against a zero.

Fix 23: the radar keeps its six axes and carries no series, the same treatment as the athlete
capacity polygon: the instrument is drawn, the reading is absent. A visible "no data" line inside
the card would need a new label in the card's FXML, which the page-layout lane owns; the chart's
accessible text already reports "no data".

## Reported, not changed

1. **Availability booking calendar footer.** `M3ActivityCalendar` draws "Year {0}: {1} total
   workouts • Current streak … • Longest streak …" from the shared `activity.stats` key. On the
   availability screen the values are booked sessions, not workouts. The fix is a per-instance
   footer pattern on the control plus a new i18n key; the bundles are serial and the parallel
   layout lane is editing them, so this waits rather than colliding.
2. **Schedule session timeline.** The first node is titled "Booked" and marked COMPLETED even for a
   session that is only REQUESTED, which reads as "already booked". Fixing it needs a "Requested"
   node label (new key) — same bundle constraint.
3. **Progress trajectory units.** See caveat 1 above (needs a second axis in the control).

## Tests

Each fix that can be tested asserts the series the chart is handed, never pixels:

- `src/test/java/com/gym/controller/DashboardChartDataTest.java` — hour buckets, hour labels, the
  hourly series labels, and the member trend (distinct members, cancelled plans, inactive roster
  rows).
- `src/test/java/com/gym/controller/AttendanceChartDataTest.java` — the week density matrix
  (weekday/hour cells, normalization, out-of-week and out-of-window rows) and the gauge unit.
- `src/test/java/com/gym/controller/AvailabilityDensityTest.java` — per-cell aggregation, closed
  slots, the peak cell, an empty week.
- `src/test/java/com/gym/controller/TrainerCoverageRadarTest.java` — raw coach counts per domain,
  the domain splitting rules.
- `src/test/java/com/gym/controller/CoachCapacityGaugeTest.java` — the capacity denominator's week.
- `m3fx-controls/src/test/java/io/m3fx/controls/chart/M3SplineSinglePointTest.java` — a one-sample
  series is drawn instead of dropped.
