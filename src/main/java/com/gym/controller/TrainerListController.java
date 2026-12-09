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
import com.gym.ui.Dialogs;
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

public class TrainerListController implements ScreenController {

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
    @FXML private javafx.scene.layout.FlowPane chipFlow;
    private final List<M3Chip> domainChips = new ArrayList<>();
    private final ToggleGroup domainGroup = new ToggleGroup();
    @FXML private M3SplitButton btnSortOptions;
    @FXML private M3Button btnAddTrainer;
    @FXML private M3Button btnWorkingHours;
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

    private M3Overlay feedback;

    @FXML private StackPane contentHost;
    @FXML private Node workspaceView;

    private record TrainerSnapshot(long trainerId, String name, String specialization,
                                   int years, BigDecimal rate, int assignedAthletes,
                                   int weeklySlotCap, int confirmedToday,
                                   int slotsToday, int slotsTodayCap, String email) {
    }

    private record Roster(List<TrainerSnapshot> coaches, int bookedToday, int[][] bookingDensity) {
    }

    private static final int DENSITY_FIRST_HOUR = 6;
    private static final int DENSITY_HOURS = 16;

    private static final String NOT_AVAILABLE = "-";

    private final List<String> rosterRows = new ArrayList<>();

    private final Map<String, Long> rowTrainerIds = new HashMap<>();

    public TrainerListController() {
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

        feedback = UiKit.installFeedback(viewRoot);
        wireRosterColumns();
        keepDomainChipsExclusive();
        wireSearchAndChips();
        wireSortMenu();
        loadTrainers();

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

    private static TableColumn<String, ?> column(String text, double prefWidth, boolean sortable) {
        TableColumn<String, ?> col = new TableColumn<>(text);
        col.setPrefWidth(prefWidth);
        col.setSortable(sortable);
        return col;
    }

    private void wireView() {
        btnCarouselPrev.setOnAction(e -> onCarouselPrev());
        btnCarouselNext.setOnAction(e -> onCarouselNext());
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
        if (carouselEdgeFade != null) {
            carouselEdgeFade.visibleProperty().bind(carouselCoaches.canScrollNextProperty());
        }
        btnCarouselPrev.disableProperty().bind(carouselCoaches.canScrollPrevProperty().not());
        btnCarouselNext.disableProperty().bind(carouselCoaches.canScrollNextProperty().not());
        btnAddTrainer.setOnAction(e -> onAdd());
        btnWorkingHours.setOnAction(e -> onWorkingHours());
        com.gym.ui.PermissionGate.apply(btnAddTrainer, com.gym.model.Permission.TRAINER_CREATE);
    }


    private static Label styledLabel(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().add(styleClass);
        return label;
    }

    @Override
    public Parent getRoot() {
        return viewRoot;
    }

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
        tableTrainers.getChildren().removeIf(n -> n instanceof M3SearchBar);
        tableTrainers.setEmptyText(I18n.tr("table.empty"));
        tableTrainers.setOnRowAction(this::openProfileRow);
    }

    private void keepDomainChipsExclusive() {
        domainGroup.selectedToggleProperty().addListener((obs, wasSelected, selected) -> {
            if (selected == null) {
                chipFilterAll.setSelected(true);
            }
        });
    }

    private void wireSearchAndChips() {
        txtSearch.getInput().textProperty().addListener((obs, o, v) -> applyFilters());
        chipFilterAll.setOnAction(e -> applyFilters());
    }

    private void wireSortMenu() {
        M3Menu sortMenu = new M3Menu()
                .item(I18n.tr("trainers.sort.name"), () -> sortByField(1, true))
                .item(I18n.tr("trainers.sort.experience"), () -> sortByField(3, false))
                .item(I18n.tr("trainers.sort.rate"), () -> sortByField(4, false))
                .item(I18n.tr("trainers.sort.athletes"), () -> sortByField(5, false));
        btnSortOptions.setMenu(sortMenu);
    }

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

    private void applyFilters() {
        applyAgendaFilter(rosterRows);
    }

    private void applyAgendaFilter(List<String> sourceRows) {
        String query = txtSearch.getText() != null
                ? txtSearch.getText().trim().toLowerCase(Locale.ROOT)
                : "";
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

    private Roster buildSnapshot() throws Exception {
        Data.ensureReady();
        LocalDate today = LocalDate.now();
        LocalDate weekEnd = today.with(java.time.DayOfWeek.MONDAY).plusDays(6);

        List<Trainer> trainers = new TrainerDao().findAll();
        List<Customer> customers = new CustomerDao().findAll();
        List<TrainerAvailability> slots = new TrainerAvailabilityDao().findAll();
        List<Session> sessions = new SessionDao().findAll();

        Map<Long, Integer> athletesByCoach = new HashMap<>();
        for (Customer customer : customers) {
            if (customer.getTrainerId() != null) {
                athletesByCoach.merge((long) customer.getTrainerId(), 1, Integer::sum);
            }
        }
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
        Map<Integer, Integer> confirmedBySlot = new HashMap<>();
        for (Session session : sessions) {
            if (session.getStatus() == SessionStatus.CONFIRMED
                    && session.getAvailabilityId() != null) {
                confirmedBySlot.merge(session.getAvailabilityId(), 1, Integer::sum);
            }
        }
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

    private static void bindWrapWidth(Label label, Region container) {
        label.setMinWidth(0);
        label.maxWidthProperty().bind(Bindings.createDoubleBinding(
                () -> {
                    Insets in = container.getInsets();
                    double usable = container.getWidth() - in.getLeft() - in.getRight() - 16;
                    return usable > 0 ? usable : Region.USE_PREF_SIZE;
                },
                container.widthProperty()));
    }

    private void applySnapshot(Roster roster) {
        List<TrainerSnapshot> coaches = roster.coaches();
        BigDecimal avgRate = Money.average(coaches.stream().map(TrainerSnapshot::rate).toList());
        int totalAthletes = coaches.stream().mapToInt(TrainerSnapshot::assignedAthletes).sum();
        int totalWeeklyCap = coaches.stream().mapToInt(TrainerSnapshot::weeklySlotCap).sum();
        int confirmedToday = roster.bookedToday();
        int todayCap = coaches.stream().mapToInt(TrainerSnapshot::slotsTodayCap).sum();
        double utilization = totalWeeklyCap == 0 ? 0
                : Math.min(100.0, totalAthletes * 100.0 / totalWeeklyCap);
        statTotalCoaches.setValue(String.valueOf(coaches.size()));
        statTotalCoaches.setDeltaText(I18n.tr("trainers.stat.coachesHint"));
        statCapacitySaturation.setValue(totalWeeklyCap == 0 ? NOT_AVAILABLE
                : String.format(Locale.ROOT, "%.1f%%", utilization));
        statCapacitySaturation.setDeltaText(I18n.countCopy("trainers.stat.utilizationDetail.one",
                "trainers.stat.utilizationDetail.few",
                "trainers.stat.utilizationDetail", totalAthletes,
                totalAthletes, totalWeeklyCap));
        statTodaySlots.setValue(I18n.tr("trainers.stat.slotsValue", confirmedToday, todayCap));
        statTodaySlots.setDeltaText(todayCap == 0 ? I18n.tr("trainers.stat.noSlots")
                : I18n.tr("trainers.stat.fillRate",
                        String.format(Locale.ROOT, "%.1f", confirmedToday * 100.0 / todayCap)));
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
            Label emptyLabel = styledLabel(I18n.tr("trainers.carousel.empty"), "body-medium");
            bindWrapWidth(emptyLabel, body);
            body.getChildren().add(emptyLabel);
            M3Card card = new M3Card();
            card.setContent(body);
            card.setPrefSize(260, 188);
            carouselCoaches.getItems().add(card);
        }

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

        lastCoaches = List.copyOf(coaches);
        rebuildDomainChips(coaches);
        populateCharts(coaches, roster.bookingDensity());
        applyFilters();
    }

    private M3Chip[] domainChips() {
        return domainChips.toArray(new M3Chip[0]);
    }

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
            String firstWord = coach.specialization().split("[ &]+")[0].toLowerCase(Locale.ROOT);
            if (firstWord.length() > 2) {
                counts.merge(firstWord, 1, Integer::sum);
            }
        }
        chipFilterAll.setSelected(true);
        for (String canonical : counts.keySet()) {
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

    private static String domainLabel(String word) {
        String key = DOMAIN_KEYS.get(word.toLowerCase(Locale.ROOT));
        if (key == null) {
            return word;
        }
        String translated = I18n.tr(key);
        return translated.equals(key) ? word : translated;
    }

    private static final Map<String, String> DOMAIN_NAMES = englishDomainNames();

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

    static String domainName(String word) {
        if (word == null || word.isBlank()) {
            return null;
        }
        String trimmed = word.trim();
        String known = DOMAIN_NAMES.get(trimmed.toLowerCase(Locale.ROOT));
        return known != null ? known : capitalize(trimmed);
    }

    private void populateCharts(List<TrainerSnapshot> coaches, int[][] density) {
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
        chartSpecialization.setMaxValue(Math.max(1, busiestDomain));
        chartSpecialization.getAxes().setAll(axes);
        chartSpecialization.getSeriesList().clear();
        M3DataSeries coverage = new M3DataSeries(I18n.tr("trainers.radar.series"));
        for (int i = 0; i < axes.size(); i++) {
            coverage.getData().add(new M3DataPoint(axes.get(i), counts.get(i)));
        }
        chartSpecialization.getSeriesList().addAll(coverage);

        heatmapBookingDensity.setDimensions(7, DENSITY_HOURS);
        heatmapBookingDensity.setRowLabels(List.of(I18n.tr("trainers.day.mon"),
                I18n.tr("trainers.day.tue"), I18n.tr("trainers.day.wed"),
                I18n.tr("trainers.day.thu"), I18n.tr("trainers.day.fri"),
                I18n.tr("trainers.day.sat"), I18n.tr("trainers.day.sun")));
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

    static Map<String, Integer> domainCounts(List<String> specializations) {
        Map<String, Integer> counts = new TreeMap<>();
        if (specializations == null) {
            return counts;
        }
        for (String specialization : specializations) {
            if (specialization == null) {
                continue;
            }
            for (String word : specialization.split("[ &]+")) {
                String name = domainName(word);
                if (name != null && name.length() > 2) {
                    counts.merge(name, 1, Integer::sum);
                }
            }
        }
        return counts;
    }

    private static String field(String row, int index) {
        String[] parts = row.split("\\|", -1);
        return index < parts.length ? parts[index] : "";
    }

    private static double parseNumber(String raw) {
        try {
            return Double.parseDouble(raw.replace("%", "").replace(Money.currency(), ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public void onWorkingHours() {
        int trainerId = lastCoaches.isEmpty() ? -1 : (int) lastCoaches.get(0).trainerId();
        AppShellController shell = shellFromScene();
        if (shell != null) {
            shell.openAvailabilityFor(trainerId);
            return;
        }
        feedback.showStatus(I18n.tr("trainers.status.openStandalone",
                lastCoaches.isEmpty() ? "" : lastCoaches.get(0).name()));
    }

    private void openProfileRow(String row) {
        onOpenProfile(rowTrainerIds.get(row) == null ? -1 : rowTrainerIds.get(row));
    }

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

    private List<TrainerSnapshot> lastCoaches = new ArrayList<>();

    private AppShellController shellFromScene() {
        if (topAppBar.getScene() == null
                || !(topAppBar.getScene().getRoot() instanceof javafx.scene.Parent sceneRoot)) {
            return null;
        }
        Object shell = sceneRoot.getProperties().get(AppShellController.SHELL_CONTROLLER_KEY);
        return shell instanceof AppShellController controller ? controller : null;
    }


    public void onCarouselPrev() {
        carouselCoaches.scrollPrev();
    }

    public void onCarouselNext() {
        carouselCoaches.scrollNext();
    }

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
        Dialogs.show(feedback, dialog);
        nameField.getInput().requestFocus();
    }

    private static BigDecimal parseRate(String text) {
        try {
            BigDecimal rate = new BigDecimal(text == null ? "" : text.trim());
            return rate.compareTo(BigDecimal.ZERO) < 0 || rate.stripTrailingZeros().scale() > 2
                    ? null : rate;
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    public void onDelete(int trainerId) {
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
        Dialogs.show(feedback, dialog, Dialogs.Dismiss.EXPLICIT);
    }
}
