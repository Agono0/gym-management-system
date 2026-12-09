package com.gym.controller;

import com.gym.dao.CustomerDao;
import com.gym.model.Customer;
import com.gym.dao.SessionDao;
import com.gym.dao.TrainerAvailabilityDao;
import com.gym.dao.TrainerDao;
import com.gym.model.Session;
import com.gym.model.SessionStatus;
import com.gym.model.StaffRole;
import com.gym.model.Trainer;
import com.gym.model.TrainerAvailability;
import com.gym.ui.Data;
import com.gym.ui.I18n;
import com.gym.ui.Money;
import com.gym.ui.SessionContext;
import com.gym.ui.UiKit;
import io.m3fx.controls.appbar.M3TopAppBar;
import io.m3fx.controls.button.M3Button;
import io.m3fx.controls.button.M3SplitButton;
import io.m3fx.controls.card.M3Card;
import io.m3fx.controls.carousel.M3Carousel;
import io.m3fx.controls.chart.M3DataPoint;
import io.m3fx.controls.chart.M3DataSeries;
import io.m3fx.controls.chart.M3Heatmap;
import io.m3fx.controls.chart.M3RadarChart;
import io.m3fx.controls.chip.ChipVariant;
import io.m3fx.controls.chip.M3Chip;
import io.m3fx.controls.data.M3DataTable;
import io.m3fx.controls.data.M3StatCard;
import io.m3fx.controls.dialog.M3Dialog;
import io.m3fx.controls.iconbutton.M3IconButton;
import io.m3fx.controls.menu.M3Menu;
import io.m3fx.controls.overlay.M3Overlay;
import io.m3fx.controls.search.M3SearchBar;
import io.m3fx.controls.textfield.M3TextField;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.layout.Region;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Controller for the Trainer List screen.
 *
 * <p>Data contract (DECISIONS.md 77/78, task C8): the roster, carousel, stat cards and the
 * sports-science footer run on real {@code TrainerDao} rows through one {@link Data#loadAsync}
 * snapshot, with the derived figures computed from the rule-15 assignments (CustomerDao
 * trainerId), the rule-8 slot caps (TrainerAvailabilityDao) and rule-17 CONFIRMED sessions
 * (SessionDao). Live search and the domain chips filter the visible rows without re-querying;
 * the sort menu reorders a display copy, never the source list. Onboarding inserts a real
 * coach through {@code TrainerDao.insert} (the DAO owns the phone/email/rate validation) and
 * removal confirms first, then calls {@code TrainerDao.delete}, surfacing any
 * {@code ValidationException} (e.g. references still exist) verbatim.
 *
 * <p>The node tree is declared in {@code trainer-list.fxml} and loaded by {@link FxmlSupport}: large app bar, stat bento, on-duty carousel, glass filter strip,
 * master roster table, sports-science radar + heatmap footer.
 */
public class TrainerListController implements ScreenController {

    // ---- View fields (injected from trainer-list.fxml) ----
    @FXML private VBox viewRoot;
    @FXML private M3TopAppBar topAppBar;
    @FXML private M3StatCard statTotalCoaches;
    @FXML private M3StatCard statCapacitySaturation;
    @FXML private M3StatCard statTodaySlots;
    @FXML private M3StatCard statAverageRate;
    @FXML private M3IconButton btnCarouselPrev;
    @FXML private M3IconButton btnCarouselNext;
    @FXML private M3Carousel carouselCoaches;
    @FXML private Region carouselEdgeFade;
    @FXML private javafx.scene.layout.StackPane filterCard;
    @FXML private M3TextField txtSearch;
    @FXML private M3Chip chipFilterAll;
    /** The row the domain chips are built into: one chip per domain the roster actually holds. */
    @FXML private javafx.scene.layout.FlowPane chipFlow;
    /** Domain chips, rebuilt on every roster load from the specializations the roster holds. */
    private final List<M3Chip> domainChips = new ArrayList<>();
    private final ToggleGroup domainGroup = new ToggleGroup();
    @FXML private M3SplitButton btnSortOptions;
    @FXML private M3Button btnAddTrainer;
    @FXML private M3DataTable<String> tableTrainers;
    private TableColumn<String, ?> colId;
    private TableColumn<String, ?> colName;
    private TableColumn<String, ?> colSpecialization;
    private TableColumn<String, ?> colExperience;
    private TableColumn<String, ?> colRate;
    private TableColumn<String, ?> colAssignedAthletes;
    private TableColumn<String, ?> colCapacityGauge;
    private TableColumn<String, ?> colActions;
    @FXML private M3Card cardSpecializationRadar;
    @FXML private M3RadarChart chartSpecialization;
    @FXML private M3Card cardFacilityDensity;
    @FXML private M3Heatmap heatmapBookingDensity;

    /** Hosts M3 status messages and dialogs for this screen (attached to the scene root at runtime). */
    private final M3Overlay feedback = new M3Overlay();

    /**
     * Content host around the workspace: {@link Data#loadAsync} swaps it for loading/error
     * states while the coach snapshot builds.
     */
    @FXML private StackPane contentHost;
    /** The workspace node, restored after loading/error states. */
    @FXML private Node workspaceView;

    /** Immutable result of one background coach snapshot. */
    private record TrainerSnapshot(long trainerId, String name, String specialization,
                                   int years, BigDecimal rate, int assignedAthletes,
                                   int weeklySlotCap, int confirmedToday,
                                   int slotsToday, int slotsTodayCap, String email) {
    }

    /**
     * One finished roster read: the coaches plus the figures derived from the same queries, so
     * every number on the screen comes from a single database snapshot and is computed off the
     * FX thread. {@code bookingDensity} holds the week's CONFIRMED sessions per
     * {@code [day][hour]} cell, days from Monday and hours from {@link #DENSITY_FIRST_HOUR}.
     */
    private record Roster(List<TrainerSnapshot> coaches, int bookedToday, int[][] bookingDensity) {
    }

    /** Heatmap window: the first hour it covers and how many hourly cells it has. */
    private static final int DENSITY_FIRST_HOUR = 6;
    private static final int DENSITY_HOURS = 16;

    /** Shown where the data cannot support a figure (matches the markup's initial "-"). */
    private static final String NOT_AVAILABLE = "-";

    /** Rows of the current snapshot in table order (id|name|spec|exp|rate|athletes|sat|email). */
    private final List<String> rosterRows = new ArrayList<>();

    /** Trainer id of the currently rendered snapshot (used by the domain chips' copy). */
    private final Map<String, Long> rowTrainerIds = new HashMap<>();

    /**
     * Builds the complete Coaching &amp; Athletic Staff Management view and initializes all
     * behavior. Same ordering semantics the FXMLLoader used to provide: the node tree exists
     * and every field is assigned before the former {@code initialize()} work runs.
     */
    public TrainerListController() {
        // Column declarations wired onto tableTrainers in wireRosterColumns()
        // (M3DataTable.Column is not declarable in markup).
        colId = column(I18n.tr("trainers.col.id"), 70, true);
        colName = column(I18n.tr("trainers.col.name"), 180, true);
        colSpecialization = column(I18n.tr("trainers.col.specialization"), 160, true);
        colExperience = column(I18n.tr("trainers.col.experience"), 90, true);
        colRate = column(I18n.tr("trainers.col.rate"), 110, true);
        colAssignedAthletes = column(I18n.tr("trainers.col.athletes"), 120, true);
        colCapacityGauge = column(I18n.tr("trainers.col.capacity"), 180, true);
        colActions = column(I18n.tr("trainers.col.actions"), 160, false);

        viewRoot = FxmlSupport.load(this, "trainer-list");
        wireView();

        installFeedbackLayer(viewRoot);
        wireRosterColumns();
        keepDomainChipsExclusive();
        wireSearchAndChips();
        wireSortMenu();
        loadTrainers();

        // Table columns are code-only (M3DataTable.Column is not declarable in markup), so
        // they carry their ids from here.
        colId.setId("colId");
        colName.setId("colName");
        colSpecialization.setId("colSpecialization");
        colExperience.setId("colExperience");
        colRate.setId("colRate");
        colAssignedAthletes.setId("colAssignedAthletes");
        colCapacityGauge.setId("colCapacityGauge");
        colActions.setId("colActions");
        applyFilters();
    }

    /** One roster table column definition (header text + preferred width). */
    private static TableColumn<String, ?> column(String text, double prefWidth, boolean sortable) {
        TableColumn<String, ?> col = new TableColumn<>(text);
        col.setPrefWidth(prefWidth);
        col.setSortable(sortable);
        return col;
    }

    /**
     * Wires behavior onto the nodes loaded from {@code trainer-list.fxml}: the carousel and
     * onboarding handlers and the top bar's eyebrow title.
     */
    private void wireView() {
        btnCarouselPrev.setOnAction(e -> onCarouselPrev());
        btnCarouselNext.setOnAction(e -> onCarouselNext());
        // The carousel's own floating arrows are drawn over the strip: the left one on top of the
        // first coach card and the right one on top of the fifth, which also hid the peek that
        // says the strip continues. This page drives the carousel from the arrows in the section
        // header, so the library's overlay pair is hidden here instead of doubling up. The
        // carousel shows its arrows again every time it lays out, so hiding them once is not
        // enough: each one is pinned hidden for as long as it is on screen.
        for (String navSelector : new String[] {".m3-carousel-nav-prev", ".m3-carousel-nav-next"}) {
            for (Node navArrow : carouselCoaches.lookupAll(navSelector)) {
                final Node arrow = navArrow;
                arrow.setManaged(false);
                arrow.visibleProperty().addListener((obs, wasShown, shown) -> {
                    if (shown) {
                        arrow.setVisible(false);
                    }
                });
                arrow.setVisible(false);
            }
        }
        // The strip's right edge fades out while there is more to scroll, so the card the edge
        // cuts through reads as a continuation instead of a clipped name. The carousel's own
        // can-scroll state is that condition, and the two arrows in the section header follow it:
        // with nothing to scroll (one card, or every card fitting at this width) they are disabled
        // and dimmed instead of looking live while a click moves nothing.
        if (carouselEdgeFade != null) {
            carouselEdgeFade.visibleProperty().bind(carouselCoaches.canScrollNextProperty());
        }
        btnCarouselPrev.disableProperty().bind(carouselCoaches.canScrollPrevProperty().not());
        btnCarouselNext.disableProperty().bind(carouselCoaches.canScrollNextProperty().not());
        btnAddTrainer.setOnAction(e -> onAdd());
        // Adding a coach is an admin's call (see Permission.TRAINER_CREATE).
        com.gym.ui.PermissionGate.apply(btnAddTrainer, com.gym.model.Permission.TRAINER_CREATE);
    }


    /** Small label with one style class. */
    private static Label styledLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

    /**
     * Maps the column definitions (header text + preferred width) onto the M3DataTable:
     * its own {@code Column} model is code-only, so without this wiring the roster renders
     * with no header row. Extractors are pipe-index based so each column shows its own field
     * and header sorting works; the Actions column carries a blank extractor (the table
     * requires one once rows exist) and renders an Open button per row via its cell factory
     * instead.
     */
    private void wireRosterColumns() {
        javafx.collections.ObservableList<M3DataTable.Column<String>> columns = tableTrainers.getColumns();
        columns.add(new M3DataTable.Column<>(I18n.tr("trainers.col.id"), r -> field(r, 0), colId.getPrefWidth()));
        columns.add(new M3DataTable.Column<>(colName.getText(), r -> field(r, 1), colName.getPrefWidth()));
        columns.add(new M3DataTable.Column<>(colSpecialization.getText(), r -> field(r, 2), colSpecialization.getPrefWidth()));
        columns.add(new M3DataTable.Column<>(colExperience.getText(), r -> field(r, 3), colExperience.getPrefWidth()));
        columns.add(new M3DataTable.Column<>(colRate.getText(), r -> Money.currency() + " " + field(r, 4), colRate.getPrefWidth()));
        columns.add(new M3DataTable.Column<>(colAssignedAthletes.getText(), r -> field(r, 5), colAssignedAthletes.getPrefWidth()));
        columns.add(new M3DataTable.Column<>(colCapacityGauge.getText(), r -> field(r, 6), colCapacityGauge.getPrefWidth()));
        columns.add(new M3DataTable.Column<String>(colActions.getText(), r -> "", colActions.getPrefWidth())
                .withCellFactory((row, s) -> {
                    M3Button open = M3Button.text(I18n.tr("trainers.action.open"));
                    open.setOnAction(e -> onOpenProfile(rowTrainerIds.get(row) == null ? -1 : rowTrainerIds.get(row)));
                    return open;
                }));
        // The labeled txtSearch field above the table is this screen's search affordance; the
        // table's built-in unlabeled search bar would duplicate it, so it is not shown here.
        tableTrainers.getChildren().removeIf(n -> n instanceof M3SearchBar);
        // m3fx's own placeholder is English-only ("No items"); the bundle key keeps an empty
        // roster localized in the Arabic UI without adding a new key.
        tableTrainers.setEmptyText(I18n.tr("table.empty"));
        tableTrainers.setOnRowAction(this::openProfileRow);
    }

    /**
     * Puts the five domain chips in one ToggleGroup so exactly one filter is active at a time, and
     * falls back to All when a click leaves the group with nothing selected: clicking the chip that
     * is already on deselects it, and a strip showing no chip while the roster lists every coach
     * would claim a filter that is not applied.
     */
    private void keepDomainChipsExclusive() {
        // The chips are rebuilt per load, so the group is filled in rebuildDomainChips; this only
        // installs the fallback, once, so a click that leaves the group empty goes back to All.
        domainGroup.selectedToggleProperty().addListener((obs, wasSelected, selected) -> {
            if (selected == null) {
                chipFilterAll.setSelected(true);
            }
        });
    }

    /** Wires the search field and the domain chips to the visible roster (live filtering). */
    private void wireSearchAndChips() {
        txtSearch.getInput().textProperty().addListener((obs, o, v) -> applyFilters());
        chipFilterAll.setOnAction(e -> applyFilters());
        // Each domain chip is wired where it is built, in rebuildDomainChips. There is one chip
        // per domain the roster holds, so the set is only known once the roster has loaded.
    }

    /** Attaches the sort menu to the split button: choosing an entry reorders the visible roster. */
    private void wireSortMenu() {
        M3Menu sortMenu = new M3Menu()
                .item(I18n.tr("trainers.sort.name"), () -> sortByField(1, true))
                .item(I18n.tr("trainers.sort.experience"), () -> sortByField(3, false))
                .item(I18n.tr("trainers.sort.rate"), () -> sortByField(4, false))
                .item(I18n.tr("trainers.sort.athletes"), () -> sortByField(5, false));
        btnSortOptions.setMenu(sortMenu);
    }

    /**
     * Sorts a display COPY of the roster by the chosen pipe field and refreshes the visible
     * rows — the source list order (the database's) is never permanently mutated.
     */
    private void sortByField(int fieldIndex, boolean ascending) {
        Comparator<String> byField = Comparator.comparing(
                r -> field(r, fieldIndex).toLowerCase(Locale.ROOT));
        if (fieldIndex == 3 || fieldIndex == 4 || fieldIndex == 5) {
            byField = Comparator.comparingDouble(r -> parseNumber(field(r, fieldIndex)));
        }
        List<String> ordered = new ArrayList<>(rosterRows);
        ordered.sort(ascending ? byField : byField.reversed());
        tableTrainers.getItems().setAll(ordered);
        applyAgendaFilter(ordered);
    }

    /** Applies the active domain chip plus the search query to the visible roster. */
    private void applyFilters() {
        applyAgendaFilter(rosterRows);
    }

    /** Filters the given source rows by the domain chip and the search query. */
    private void applyAgendaFilter(List<String> sourceRows) {
        String query = txtSearch.getText() != null
                ? txtSearch.getText().trim().toLowerCase(Locale.ROOT)
                : "";
        // Filter on the canonical domain stored on the chip, never on its displayed text: the
        // label is localized, and the roster holds the stored (English) specialization.
        String domain = null;
        for (M3Chip chip : domainChips()) {
            if (chip.isSelected() && chip.getUserData() instanceof String canonical) {
                domain = canonical;
                break;
            }
        }
        List<String> visible = new ArrayList<>();
        for (String row : sourceRows) {
            boolean matchesDomain = domain == null
                    || field(row, 2).toLowerCase(Locale.ROOT).contains(domain);
            boolean matchesQuery = query.isEmpty() || row.toLowerCase(Locale.ROOT).contains(query);
            if (matchesDomain && matchesQuery) {
                visible.add(row);
            }
        }
        tableTrainers.getItems().setAll(visible);
        chipFilterAll.setText(I18n.tr("trainers.chip.allCount", sourceRows.size()));
    }

    /**
     * Loads the real coach roster on a background task: the bootstrap and the Trainer/Customer/
     * Slot/Session queries plus the derived per-coach figures run off the FX thread; the stat
     * cards, carousel, roster and charts land on the FX thread. Shows
     * {@link UiKit#loadingState()} while running and {@link UiKit#errorState()} with retry on
     * failure.
     */
    private void loadTrainers() {
        Data.loadAsync(contentHost,
            () -> {
                Data.ensureReady();
                return buildSnapshot();
            },
            roster -> {
                contentHost.getChildren().set(0, workspaceView);
                applySnapshot(roster);
            },
            error -> contentHost.getChildren().setAll(UiKit.errorState(
                    com.gym.ui.PermissionGate.message(error) == null ? error.toString() : com.gym.ui.PermissionGate.message(error),
                    this::loadTrainers)));
    }

    /**
     * Queries the coaches and computes the derived figures off the FX thread: rule-15 assigned
     * athletes per coach, rule-8 weekly slot caps, rule-17 CONFIRMED sessions this week and
     * today, and today's slot fill.
     */
    private Roster buildSnapshot() throws Exception {
        Data.ensureReady();
        LocalDate today = LocalDate.now();
        LocalDate weekEnd = today.with(java.time.DayOfWeek.MONDAY).plusDays(6);

        List<Trainer> trainers = new TrainerDao().findAll();
        List<Customer> customers = new CustomerDao().findAll();
        List<TrainerAvailability> slots = new TrainerAvailabilityDao().findAll();
        List<Session> sessions = new SessionDao().findAll();

        // Rule 15: assigned athletes per coach via the authoritative trainerId.
        Map<Long, Integer> athletesByCoach = new HashMap<>();
        for (Customer customer : customers) {
            if (customer.getTrainerId() != null) {
                athletesByCoach.merge((long) customer.getTrainerId(), 1, Integer::sum);
            }
        }
        // Rule 8: weekly slot capacity per coach (sum of maxCustomers of this week's slots).
        Map<Long, Integer> weeklyCapByCoach = new HashMap<>();
        Map<Long, Integer> todayCapByCoach = new HashMap<>();
        Map<Long, Integer> todaySlotsByCoach = new HashMap<>();
        for (TrainerAvailability slot : slots) {
            LocalDate date = slot.getDate() == null || slot.getDate().isBlank()
                    ? null : LocalDate.parse(slot.getDate());
            if (date == null || date.isBefore(today) || date.isAfter(weekEnd)
                    || slot.getStatus() == com.gym.model.AvailabilityStatus.CLOSED) {
                continue;
            }
            weeklyCapByCoach.merge((long) slot.getTrainerId(), slot.getMaxCustomers(), Integer::sum);
            if (date.equals(today)) {
                todayCapByCoach.merge((long) slot.getTrainerId(), slot.getMaxCustomers(), Integer::sum);
            }
        }
        // Rule 17: CONFIRMED sessions per slot this week / today.
        Map<Integer, Integer> confirmedBySlot = new HashMap<>();
        for (Session session : sessions) {
            if (session.getStatus() == SessionStatus.CONFIRMED
                    && session.getAvailabilityId() != null) {
                confirmedBySlot.merge(session.getAvailabilityId(), 1, Integer::sum);
            }
        }
        // "Booked today" is a different question from rule 17's "confirmed in this slot": the card
        // sits beside an agenda that lists every session of the day, and it said 1 booked over 8
        // sessions. A session that is confirmed or completed held its place; a cancelled one freed
        // it and a no-show never used it, so neither counts. Rule 17's capacity check still uses
        // CONFIRMED only, below.
        Map<Long, Integer> bookedTodayByCoach = new HashMap<>();
        for (Session session : sessions) {
            if (session.getDate() == null
                    || !session.getDate().equals(today.toString())) {
                continue;
            }
            if (session.getStatus() == SessionStatus.CONFIRMED
                    || session.getStatus() == SessionStatus.COMPLETED) {
                bookedTodayByCoach.merge((long) session.getTrainerId(), 1, Integer::sum);
            }
        }
        Map<Long, Integer> confirmedTodayByCoach = new HashMap<>();
        for (TrainerAvailability slot : slots) {
            LocalDate date = slot.getDate() == null || slot.getDate().isBlank()
                    ? null : LocalDate.parse(slot.getDate());
            if (date == null || !date.equals(today)) {
                continue;
            }
            int booked = confirmedBySlot.getOrDefault(slot.getId(), 0);
            confirmedTodayByCoach.merge((long) slot.getTrainerId(), booked, Integer::sum);
            todaySlotsByCoach.merge((long) slot.getTrainerId(), booked, Integer::sum);
        }

        List<TrainerSnapshot> snapshot = new ArrayList<>();
        for (Trainer trainer : trainers) {
            long id = trainer.getId();
            int athletes = athletesByCoach.getOrDefault(id, 0);
            int weeklyCap = weeklyCapByCoach.getOrDefault(id, 0);
            int saturation = weeklyCap == 0 ? 0 : Math.min(100, athletes * 100 / weeklyCap);
            snapshot.add(new TrainerSnapshot(id, trainer.getFullName(),
                    displayValue(trainer.getSpecialization()), trainer.getExperienceYears(),
                    trainer.getHourlyRate() == null ? BigDecimal.ZERO : trainer.getHourlyRate(),
                    athletes, weeklyCap, confirmedTodayByCoach.getOrDefault(id, 0),
                    todaySlotsByCoach.getOrDefault(id, 0),
                    todayCapByCoach.getOrDefault(id, 0),
                    trainer.getEmail() == null ? "" : trainer.getEmail()));
        }
        // Booking density for the heatmap, from the same session rows as the stat cards: the
        // chart used to re-read the sessions table on the FX thread after the snapshot landed.
        int[][] density = new int[7][DENSITY_HOURS];
        LocalDate monday = today.with(java.time.DayOfWeek.MONDAY);
        for (Session session : sessions) {
            if (session.getStatus() != SessionStatus.CONFIRMED
                    || session.getDate() == null || session.getStartTime() == null) {
                continue;
            }
            LocalDate date;
            try {
                date = LocalDate.parse(session.getDate().trim());
            } catch (java.time.format.DateTimeParseException malformedDate) {
                // One unreadable row is skipped instead of blanking the whole week.
                continue;
            }
            long offset = java.time.temporal.ChronoUnit.DAYS.between(monday, date);
            if (offset < 0 || offset > 6) {
                continue;
            }
            int hour;
            try {
                hour = Integer.parseInt(session.getStartTime().trim().substring(0, 2));
            } catch (NumberFormatException | IndexOutOfBoundsException malformedTime) {
                continue;
            }
            int cell = hour - DENSITY_FIRST_HOUR;
            if (cell >= 0 && cell < DENSITY_HOURS) {
                density[(int) offset][cell]++;
            }
        }
        int bookedToday = bookedTodayByCoach.values().stream().mapToInt(Integer::intValue).sum();
        return new Roster(snapshot, bookedToday, density);
    }

    private static String displayValue(String value) {
        return value == null || value.isBlank() ? I18n.tr("trainers.spec.general") : value;
    }

    /**
     * Caps a wrapping label at the usable width of its container.
     *
     * <p>A wrapped label reports its full single-line width as its preferred width, so without a
     * cap it runs past the card edge. The cap has to be the container's width minus its own
     * padding, measured after layout: a fixed pixel value overflowed in Arabic, where the wider
     * glyphs pushed the first word past the rounded corner and clipped it.
     */
    private static void bindWrapWidth(Label label, Region container) {
        label.setMinWidth(0);
        label.maxWidthProperty().bind(Bindings.createDoubleBinding(
                () -> {
                    Insets in = container.getInsets();
                    // The card skin pads its content too, so stay one gutter inside the body.
                    double usable = container.getWidth() - in.getLeft() - in.getRight() - 16;
                    return usable > 0 ? usable : Region.USE_PREF_SIZE;
                },
                container.widthProperty()));
    }

    /** Applies a finished roster: stats, carousel, roster rows, chips, radar and heatmap. */
    private void applySnapshot(Roster roster) {
        List<TrainerSnapshot> coaches = roster.coaches();
        // Stat cards (all real).
        // Rates are money: averaged in BigDecimal and formatted once by Money, so the card and
        // the roster rows cannot show two different averages of the same coaches.
        BigDecimal avgRate = Money.average(coaches.stream().map(TrainerSnapshot::rate).toList());
        int totalAthletes = coaches.stream().mapToInt(TrainerSnapshot::assignedAthletes).sum();
        int totalWeeklyCap = coaches.stream().mapToInt(TrainerSnapshot::weeklySlotCap).sum();
        int confirmedToday = roster.bookedToday();
        int todayCap = coaches.stream().mapToInt(TrainerSnapshot::slotsTodayCap).sum();
        double utilization = totalWeeklyCap == 0 ? 0
                : Math.min(100.0, totalAthletes * 100.0 / totalWeeklyCap);
        statTotalCoaches.setValue(String.valueOf(coaches.size()));
        statTotalCoaches.setDeltaText(I18n.tr("trainers.stat.coachesHint"));
        // No published slot this week leaves the ratio without a denominator, and 0.0% would
        // read as an idle staff: the card shows the placeholder instead.
        statCapacitySaturation.setValue(totalWeeklyCap == 0 ? NOT_AVAILABLE
                : String.format(Locale.ROOT, "%.1f%%", utilization));
        statCapacitySaturation.setDeltaText(I18n.tr("trainers.stat.utilizationDetail",
                totalAthletes, totalWeeklyCap));
        statTodaySlots.setValue(I18n.tr("trainers.stat.slotsValue", confirmedToday, todayCap));
        statTodaySlots.setDeltaText(todayCap == 0 ? I18n.tr("trainers.stat.noSlots")
                : I18n.tr("trainers.stat.fillRate",
                        String.format(Locale.ROOT, "%.1f", confirmedToday * 100.0 / todayCap)));
        // An empty roster has no rate to average: the placeholder, not a $0.00 nobody earns.
        statAverageRate.setValue(coaches.isEmpty() ? NOT_AVAILABLE
                : Money.format(avgRate));
        if (coaches.isEmpty()) {
            statAverageRate.setDeltaText(I18n.tr("trainers.stat.rateHint"));
        } else {
            BigDecimal minRate = coaches.stream().map(TrainerSnapshot::rate)
                    .min(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);
            BigDecimal maxRate = coaches.stream().map(TrainerSnapshot::rate)
                    .max(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);
            statAverageRate.setDeltaText(I18n.tr("trainers.stat.rateRange",
                    Money.format(minRate),
                    Money.format(maxRate)));
        }

        // Carousel: one real card per coach with slots today (the on-duty coaches).
        carouselCoaches.getItems().clear();
        int featured = 0;
        for (TrainerSnapshot coach : coaches) {
            if (coach.slotsTodayCap() == 0) {
                continue;
            }
            String initials = initials(coach.name());
            String detail = I18n.tr("trainers.carousel.detail", displayValue(coach.specialization()),
                    coach.slotsTodayCap(), coach.confirmedToday());
            VBox body = new VBox(6);
            body.setAlignment(Pos.CENTER_LEFT);
            body.setPadding(new Insets(16));
            Label initialsLabel = new Label(initials);
            initialsLabel.getStyleClass().add("m3-stat-value");
            Label nameLabel = new Label(coach.name());
            nameLabel.getStyleClass().add("m3-section-title");
            Label detailLabel = new Label(detail);
            detailLabel.setWrapText(true);
            bindWrapWidth(detailLabel, body);
            body.getChildren().addAll(initialsLabel, nameLabel, detailLabel);
            M3Card card = new M3Card();
            card.setContent(body);
            card.setPrefSize(260, 188);
            carouselCoaches.getItems().add(card);
            featured++;
        }
        if (featured == 0) {
            VBox body = new VBox(6);
            body.setAlignment(Pos.CENTER_LEFT);
            body.setPadding(new Insets(16));
            // The empty state used to clip to "No coach has slots publishe...": the label had no
            // wrap and the card is only 260 wide.
            Label emptyLabel = styledLabel(I18n.tr("trainers.carousel.empty"), "body-medium");
            // Kept short enough for one line: a wrapped label inside a 260-wide card pushed its
            // first Arabic word past the card edge, so the copy carries the whole message instead.
            bindWrapWidth(emptyLabel, body);
            body.getChildren().add(emptyLabel);
            M3Card card = new M3Card();
            card.setContent(body);
            card.setPrefSize(260, 188);
            carouselCoaches.getItems().add(card);
        }

        // Roster rows (id|name|spec|exp|rate|athletes|saturation|email).
        rosterRows.clear();
        rowTrainerIds.clear();
        for (TrainerSnapshot coach : coaches) {
            double saturation = coach.weeklySlotCap() == 0 ? 0
                    : Math.min(100.0, coach.assignedAthletes() * 100.0 / coach.weeklySlotCap());
            String row = coach.trainerId() + "|" + coach.name() + "|" + coach.specialization()
                    + "|" + coach.years() + "|"
                    + String.format(Locale.ROOT, "%.2f", coach.rate()) + "|"
                    + coach.assignedAthletes() + "|"
                    + String.format(Locale.ROOT, "%.0f%%", saturation) + "|"
                    + coach.email();
            rosterRows.add(row);
            rowTrainerIds.put(row, coach.trainerId());
        }

        // The profile handoff reads the last successful roster; without this assignment the
        // Open button and the row click answered "Coach #N is not on the roster" for every
        // coach that was in fact on it.
        lastCoaches = List.copyOf(coaches);
        rebuildDomainChips(coaches);
        populateCharts(coaches, roster.bookingDensity());
        applyFilters();
    }

    /** The domain filter chips currently on the row, in rail order. */
    private M3Chip[] domainChips() {
        return domainChips.toArray(new M3Chip[0]);
    }

    /**
     * One filter chip per domain the roster actually holds, rebuilt on every load.
     *
     * <p>This used to be four fixed chips relabelled with the four most common domains, which left
     * a coach unfilterable whenever the roster held more than four domains: the still of the roster
     * showed Boxing, CrossFit, HIIT and Rehab chips while Rami Nassar (Strength and Conditioning)
     * and Dina Moustafa (Yoga and Pilates) matched none of them. Building the chips from the roster
     * means the chips can only ever describe domains that exist.
     */
    private void rebuildDomainChips(List<TrainerSnapshot> coaches) {
        chipFlow.getChildren().removeAll(domainChips);
        domainChips.clear();
        domainGroup.getToggles().clear();
        domainGroup.getToggles().add(chipFilterAll);
        Map<String, Integer> counts = new TreeMap<>();
        for (TrainerSnapshot coach : coaches) {
            if (coach.specialization() == null) {
                continue;
            }
            // Same split as the radar: spaces and ampersands only, so a slash pair stays whole.
            String firstWord = coach.specialization().split("[ &]+")[0].toLowerCase(Locale.ROOT);
            if (firstWord.length() > 2) {
                counts.merge(firstWord, 1, Integer::sum);
            }
        }
        // A reload rebuilds the row, so nothing is selected on the fresh chips; All has to be
        // selected explicitly or the strip shows no filter while the table lists every coach, which
        // is the state keepDomainChipsExclusive's own comment forbids.
        chipFilterAll.setSelected(true);
        for (String canonical : counts.keySet()) {
            // The label is the domain's own name, localized where the bundle has it; the filter key
            // stays lower case because the roster match lowercases the stored row.
            String label = domainLabel(domainName(canonical));
            M3Chip chip = new M3Chip(label, ChipVariant.FILTER);
            chip.setId("chipFilter" + capitalize(canonical));
            chip.setAccessibleText(label);
            chip.getStyleClass().add("m3-chip-filter");
            chip.setUserData(canonical);
            chip.setOnAction(e -> applyFilters());
            domainChips.add(chip);
            domainGroup.getToggles().add(chip);
            chipFlow.getChildren().add(chip);
        }
    }

    private static String capitalize(String word) {
        return word == null || word.isEmpty() ? word
                : word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
    }

    private static String initials(String name) {
        if (name == null || name.isBlank()) {
            return "--";
        }
        String[] parts = name.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(2, parts.length); i++) {
            sb.append(parts[i].charAt(0));
        }
        return sb.toString().toUpperCase(Locale.ROOT);
    }

    /** Gym-domain vocabulary used by the radar, so axis names follow the UI language. */
    private static final Map<String, String> DOMAIN_KEYS = Map.ofEntries(
            Map.entry("strength", "trainers.domain.strength"),
            Map.entry("conditioning", "trainers.domain.conditioning"),
            Map.entry("hiit", "trainers.domain.hiit"),
            Map.entry("mobility", "trainers.domain.mobility"),
            Map.entry("olympic", "trainers.domain.olympic"),
            Map.entry("lifting", "trainers.domain.lifting"),
            Map.entry("yoga", "trainers.domain.yoga"),
            Map.entry("crossfit", "trainers.domain.crossfit"),
            Map.entry("endurance", "trainers.domain.endurance"),
            Map.entry("rehab", "trainers.domain.rehab"),
            Map.entry("pre/postnatal", "trainers.domain.prenatal"));

    /**
     * Translates a specialization word for display, falling back to the stored value for
     * domains outside the known vocabulary (specializations are free text).
     *
     * @param word canonical specialization word
     * @return the display label
     */
    private static String domainLabel(String word) {
        String key = DOMAIN_KEYS.get(word.toLowerCase(Locale.ROOT));
        if (key == null) {
            return word;
        }
        String translated = I18n.tr(key);
        return translated.equals(key) ? word : translated;
    }

    /**
     * The stored English spelling of each domain in the gym vocabulary, derived from the two sources
     * the rest of the app already uses: the vocabulary itself ({@link #DOMAIN_KEYS}) and that key's
     * own English label in the bundle. These are the names the roster, the chips and the radar all
     * key on; the localized label comes from {@link #DOMAIN_KEYS} on top of them. Listing the words
     * a third time would drift the day a domain is added to the bundle and not to the list, and the
     * axis would quietly go back to a spelling nothing else uses.
     *
     * <p>Read in English on purpose: an Arabic session must still key on "Strength", never on
     * "القوة", because the roster stores the English word. A word whose bundle entry is missing is
     * left out of the map, and {@link #domainName} then falls back to the word's own spelling, so a
     * gap can never put a null or an empty axis name on the chart.
     */
    private static final Map<String, String> DOMAIN_NAMES = englishDomainNames();

    /** Builds {@link #DOMAIN_NAMES} from the vocabulary and the English bundle. */
    private static Map<String, String> englishDomainNames() {
        Map<String, String> names = new HashMap<>();
        for (Map.Entry<String, String> entry : DOMAIN_KEYS.entrySet()) {
            String label = I18n.trEnglish(entry.getValue());
            if (label != null && !label.isBlank() && !label.equals(entry.getValue())) {
                names.put(entry.getKey(), label);
            }
        }
        return Map.copyOf(names);
    }

    /**
     * The name the rest of the app uses for one specialization word. A word in the gym vocabulary
     * takes the vocabulary's own spelling, so "HIIT" and "Pre/Postnatal" keep their capitals. Any
     * other word is free text and keeps the capitals its author typed: only a missing leading
     * capital is added. Lowercasing the word and re-capitalizing it used to flatten
     * "Pre/Postnatal" into "Pre/postnatal" and put that mangled name on a radar axis.
     *
     * @param word one word of a specialization string
     * @return the domain name, or null when the word is blank
     */
    static String domainName(String word) {
        if (word == null || word.isBlank()) {
            return null;
        }
        String trimmed = word.trim();
        String known = DOMAIN_NAMES.get(trimmed.toLowerCase(Locale.ROOT));
        return known != null ? known : capitalize(trimmed);
    }

    /**
     * Fills the radar (real domain coverage counts) and the heatmap from the CONFIRMED sessions
     * already counted in the snapshot.
     *
     * @param coaches  the roster rows of the snapshot
     * @param density  the week's CONFIRMED sessions per {@code [day][hour]} cell
     */
    private void populateCharts(List<TrainerSnapshot> coaches, int[][] density) {
        // Domain coverage: coaches counted per real specialization keyword, plotted as counts.
        List<String> specializations = new ArrayList<>();
        for (TrainerSnapshot coach : coaches) {
            specializations.add(coach.specialization());
        }
        Map<String, Integer> domainCounts = domainCounts(specializations);
        List<String> axes = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        int busiestDomain = 0;
        for (Map.Entry<String, Integer> entry : domainCounts.entrySet()) {
            axes.add(domainLabel(entry.getKey()));
            counts.add(entry.getValue());
            busiestDomain = Math.max(busiestDomain, entry.getValue());
        }
        // The radar's tooltip prints the point value ("Coaches per domain / Strength: 4.0"), so
        // the series carries the real coach counts and the web is scaled to the biggest domain.
        chartSpecialization.setMaxValue(Math.max(1, busiestDomain));
        chartSpecialization.getAxes().setAll(axes);
        chartSpecialization.getSeriesList().clear();
        M3DataSeries coverage = new M3DataSeries(I18n.tr("trainers.radar.series"));
        for (int i = 0; i < axes.size(); i++) {
            coverage.getData().add(new M3DataPoint(axes.get(i), counts.get(i)));
        }
        chartSpecialization.getSeriesList().addAll(coverage);

        // Weekly booking density: the snapshot's CONFIRMED sessions (rule 17) per day and hour,
        // scaled to the busiest cell. Reading the sessions table again here ran a database query
        // on the UI thread for rows the snapshot had already loaded.
        heatmapBookingDensity.setDimensions(7, DENSITY_HOURS);
        heatmapBookingDensity.setRowLabels(List.of(I18n.tr("trainers.day.mon"),
                I18n.tr("trainers.day.tue"), I18n.tr("trainers.day.wed"),
                I18n.tr("trainers.day.thu"), I18n.tr("trainers.day.fri"),
                I18n.tr("trainers.day.sat"), I18n.tr("trainers.day.sun")));
        // Busiest single weekday-hour cell of the week, in sessions. It is a different quantity
        // from the radar's busiest domain above (coaches per specialization), which is why the two
        // are named apart.
        int busiestCell = 1;
        for (int day = 0; day < 7; day++) {
            for (int slot = 0; slot < DENSITY_HOURS; slot++) {
                busiestCell = Math.max(busiestCell, density[day][slot]);
            }
        }
        for (int day = 0; day < 7; day++) {
            for (int slot = 0; slot < DENSITY_HOURS; slot++) {
                heatmapBookingDensity.setValue(day, slot, density[day][slot] * 1.0 / busiestCell);
            }
        }
    }

    /**
     * Coaches per specialization domain, sorted by domain name. The radar plots these counts
     * directly: it used to receive every count scaled to the biggest one, so a roster with four
     * coaches in its most common domain read "Coaches per domain / Strength: 100.0".
     *
     * @param specializations the roster's free-text specialization strings
     * @return domain name to coach count
     */
    static Map<String, Integer> domainCounts(List<String> specializations) {
        Map<String, Integer> counts = new TreeMap<>();
        if (specializations == null) {
            return counts;
        }
        for (String specialization : specializations) {
            if (specialization == null) {
                continue;
            }
            // Split on spaces and ampersands only: "Rehab & Pre/Postnatal" is two domains,
            // not four, and a slash pair is one domain.
            for (String word : specialization.split("[ &]+")) {
                String name = domainName(word);
                if (name != null && name.length() > 2) {
                    counts.merge(name, 1, Integer::sum);
                }
            }
        }
        return counts;
    }

    /** Returns the requested pipe field of a roster row, or an empty string when missing. */
    private static String field(String row, int index) {
        String[] parts = row.split("\\|", -1);
        return index < parts.length ? parts[index] : "";
    }

    /** Parses a numeric roster field (rate, years, percent) tolerantly for sorting. */
    private static double parseNumber(String raw) {
        try {
            return Double.parseDouble(raw.replace("%", "").replace(Money.currency(), ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Row/activation entry point shared by the row click and the per-row Open button. */
    private void openProfileRow(String row) {
        onOpenProfile(rowTrainerIds.get(row) == null ? -1 : rowTrainerIds.get(row));
    }

    /**
     * Opens the chosen coach's dossier: navigates the shell to trainer-profile (firing the
     * pinned {@code navTrainers} rail destination on the way, exactly like a rail click) and
     * hands the coach's real identity over to {@link TrainerProfileController#showTrainer}.
     * Standalone previews and tests without the owning shell answer with a status message.
     */
    public void onOpenProfile(long trainerId) {
        TrainerSnapshot coach = null;
        for (TrainerSnapshot snapshot : lastCoaches) {
            if (snapshot.trainerId() == trainerId) {
                coach = snapshot;
            }
        }
        if (coach == null) {
            feedback.showStatus(I18n.tr("trainers.status.notFound", trainerId));
            return;
        }
        TrainerProfileController.TrainerSnapshot payload =
                new TrainerProfileController.TrainerSnapshot(
                        (int) coach.trainerId(), coach.name(), coach.specialization(),
                        coach.years(), coach.rate().doubleValue(), coach.assignedAthletes(),
                        coach.weeklySlotCap() == 0 ? 0
                                : Math.min(100, coach.assignedAthletes() * 100 / coach.weeklySlotCap()),
                        coach.email());
        AppShellController shell = shellFromScene();
        if (shell != null) {
            shell.openScreenViaRail("navTrainers", Screen.TRAINER_PROFILE, controller -> {
                if (controller instanceof TrainerProfileController profile) {
                    profile.showTrainer(payload);
                }
            });
            return;
        }
        feedback.showStatus(I18n.tr("trainers.status.openStandalone", coach.name()));
    }

    /** The coach rows of the last successful snapshot (used by the profile handoff). */
    private List<TrainerSnapshot> lastCoaches = new ArrayList<>();

    /**
     * The owning shell controller, published in the scene-root properties by
     * {@link AppShellController} ({@code AppShellController.SHELL_CONTROLLER_KEY}); null in
     * standalone previews and tests.
     */
    private AppShellController shellFromScene() {
        if (topAppBar.getScene() == null
                || !(topAppBar.getScene().getRoot() instanceof javafx.scene.Parent sceneRoot)) {
            return null;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        return shell instanceof AppShellController controller ? controller : null;
    }

    /**
     * Hosts the shared feedback overlay on the scene root while this screen is visible. Attach
     * and detach are deferred with {@link Platform#runLater(Runnable) Platform.runLater} so the
     * children list of the scene root (or of the pane hosting this screen) is never mutated
     * re-entrantly while the shell swaps screen content.
     */
    /**
     * Puts the screen's feedback layer in the screen's own root, the way the pages that declare it
     * in their FXML carry it: it fills the page, it takes clicks only where it draws, and it leaves
     * the scene with the page, so a dialog opened here cannot outlive the screen it belongs to.
     *
     * @param root the screen root
     */
    private void installFeedbackLayer(javafx.scene.layout.Pane root) {
        if (!root.getChildren().contains(feedback)) {
            root.getChildren().add(feedback);
        }
    }

    public void onCarouselPrev() {
        carouselCoaches.scrollPrev();
    }

    public void onCarouselNext() {
        carouselCoaches.scrollNext();
    }

    /**
     * Onboards a real coach through {@code TrainerDao.insert}: the dialog collects the name, a
     * rule-valid Egyptian phone, the primary specialization and the hourly rate the gym actually
     * charges for that coach.
     *
     * <p>The rate is typed by the user rather than defaulted: it is NOT NULL in the schema, the
     * Schedule dialog pre-fills a booking's price from it, and so a constant here would end up on
     * receipts. Email and certifications stay unrecorded (the dossier shows "not on file") and
     * the experience count starts at zero, because the onboarding form has no answer for them and
     * a value invented from the name would be a claim about the coach. The DAO owns the
     * phone/email/rate validation and any {@code ValidationException} surfaces verbatim.
     */
    public void onAdd() {
        M3TextField nameField = new M3TextField();
        nameField.setLabelText(I18n.tr("trainers.dialog.nameLabel"));
        M3TextField phoneField = new M3TextField();
        phoneField.setLabelText(I18n.tr("trainers.dialog.phoneLabel"));
        phoneField.setSupportingText(I18n.tr("trainers.dialog.phoneHelper"));
        M3TextField specializationField = new M3TextField();
        specializationField.setLabelText(I18n.tr("trainers.col.specialization"));
        M3TextField rateField = new M3TextField();
        rateField.setLabelText(I18n.tr("trainers.col.rate"));
        M3Button cancel = M3Button.text(I18n.tr("trainers.action.cancel"));
        M3Button confirm = M3Button.filled(I18n.tr("trainers.action.confirm"));
        M3Dialog dialog = M3Dialog.basic(
                I18n.tr("trainers.dialog.onboardTitle"),
                new VBox(10, nameField, phoneField, specializationField, rateField,
                        new Label(I18n.tr("trainers.dialog.onboardBody"))),
                cancel, confirm);
        dialog.setDefaultAction(confirm::activate);
        cancel.setOnAction(e -> dialog.hide());
        confirm.setOnAction(e -> {
            String name = nameField.getText() == null ? "" : nameField.getText().trim();
            String phone = phoneField.getText() == null ? "" : phoneField.getText().trim();
            String specialization = specializationField.getText() == null
                    ? "" : specializationField.getText().trim();
            BigDecimal rate = parseRate(rateField.getText());
            boolean nameOk = !name.isEmpty();
            boolean phoneOk = com.gym.util.PhoneUtil.isValid(phone);
            boolean rateOk = rate != null;
            nameField.setError(!nameOk);
            phoneField.setError(!phoneOk);
            rateField.setError(!rateOk);
            if (!nameOk || !phoneOk || !rateOk) {
                return;
            }
            dialog.hide();
            Trainer trainer = new Trainer(0, name, phone, null,
                    specialization.isEmpty() ? null : specialization, 0, null,
                    LocalDate.now().toString(), rate);
            Data.submit(
                    () -> new TrainerDao().insert(trainer),
                    inserted -> {
                        feedback.showStatus(I18n.tr("trainers.status.onboarded",
                                inserted.getFullName(), inserted.getId()));
                        loadTrainers();
                    },
                    error -> feedback.showStatus(I18n.tr("trainers.status.onboardError",
                            com.gym.ui.PermissionGate.message(error))));
        });
        feedback.showDialog(dialog);
        nameField.getInput().requestFocus();
    }

    /**
     * Parses the rate field the way {@code TrainerDao} will judge it: a non-negative amount with
     * at most two decimals, so money keeps the places a receipt needs. Null when the text is
     * neither, which keeps the dialog open instead of writing a rate nobody typed.
     *
     * @param text the field's text
     * @return the rate, or null when it is not a valid one
     */
    private static BigDecimal parseRate(String text) {
        try {
            BigDecimal rate = new BigDecimal(text == null ? "" : text.trim());
            return rate.compareTo(BigDecimal.ZERO) < 0 || rate.stripTrailingZeros().scale() > 2
                    ? null : rate;
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    /**
     * Rule 4 removal: confirms first, then calls {@code TrainerDao.delete} — the DAO refuses
     * the hard delete while references exist (assigned customers, sessions, slots) and the
     * {@code ValidationException} surfaces verbatim.
     */
    public void onDelete(int trainerId) {
        // Rules 4 and 16: a hard delete of a coach is an ADMIN action. The DAO refuses the delete
        // while references exist, but the role gate is the rule's own condition, and the CLI's
        // hardDeleteTrainer enforces it, so the screen must not be the weaker entry point. The
        // answer comes from the matrix rather than a second copy of the rule, so the screen and
        // the DAO cannot drift apart.
        if (!com.gym.security.Permissions.allows(com.gym.model.Permission.TRAINER_DELETE)) {
            feedback.showStatus(I18n.tr("rule16.status.adminOnly"));
            return;
        }
        String row = null;
        String name = "";
        for (String candidate : rosterRows) {
            if (field(candidate, 0).equals(String.valueOf(trainerId))) {
                row = candidate;
                name = field(candidate, 1);
            }
        }
        if (row == null) {
            return;
        }
        M3Button cancel = M3Button.text(I18n.tr("trainers.action.cancel"));
        M3Button confirm = M3Button.text(I18n.tr("trainers.action.delete"));
        M3Dialog dialog = M3Dialog.basic(I18n.tr("trainers.dialog.removeTitle", name),
                new Label(I18n.tr("trainers.dialog.removeBody")),
                cancel, confirm);
        dialog.setDefaultAction(confirm::activate);
        cancel.setOnAction(e -> dialog.hide());
        confirm.setOnAction(e -> {
            dialog.hide();
            Data.submit(
                    () -> {
                        new TrainerDao().delete(trainerId);
                        return trainerId;
                    },
                    removed -> {
                        feedback.showStatus(I18n.tr("trainers.status.removed", removed));
                        loadTrainers();
                    },
                    error -> feedback.showStatus(I18n.tr("trainers.status.removeError",
                            com.gym.ui.PermissionGate.message(error))));
        });
        feedback.showDialog(dialog);
    }
}
