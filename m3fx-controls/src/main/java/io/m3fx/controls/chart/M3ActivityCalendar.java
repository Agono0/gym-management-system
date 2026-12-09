package io.m3fx.controls.chart;

import io.m3fx.controls.internal.ThemeColors;
import io.m3fx.core.theme.ColorRole;
import io.m3fx.core.token.TypeScale;
import io.m3fx.controls.internal.M3Fonts;
import javafx.beans.property.*;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * M3 52-Week Workout Consistency Punch Card Heatmap.
 * Renders a 7 rows (Mon-Sun) × 53 columns (weeks of year) matrix with a
 * 4-level color intensity ramp, month and day labels, streak calculations,
 * and date-precise hover inspection tooltips.
 */
// Suppressed this-escape (false positives javac 27 cannot see across the module boundary):
// (1) the JavaFX property-bean idiom new Simple*Property(this, ...) - the property
// constructor only stores the bean reference, exactly like every built-in control;
// (2) constructor calls to JavaFX final methods (getStyleClass(), setAccessibleRole())
// - final, but javac does not honor ACC_FINAL for symbols from another module. This
// class's own overridable methods are never called during construction.
@SuppressWarnings("this-escape")
public class M3ActivityCalendar extends Region {

    private static final int WEEKS = 53;
    private static final int DAYS_IN_WEEK = 7;

    /** Fixed right-aligned span of the "Less → More" legend block on the footer line. */
    private static final double FOOTER_LEGEND_SPAN = 100.0;
    /** Minimum gap between the stats text and the legend block on a shared footer line. */
    private static final double FOOTER_SEGMENT_GAP = 8.0;
    /** Bottom padding when the footer segments stack (stats line + legend line). */
    private static final double FOOTER_STACKED_BOTTOM = 42.0;
    /** Baseline-to-baseline distance between wrapped footer stat lines. */
    private static final double FOOTER_LINE_HEIGHT = 14.0;
    /** English weekday labels drawn beside the grid (Monday, Wednesday, Friday rows). */
    private static final String FALLBACK_MON = "Mon";
    private static final String FALLBACK_WED = "Wed";
    private static final String FALLBACK_FRI = "Fri";

    private final Map<LocalDate, Integer> activityMap = new HashMap<>();

    private final IntegerProperty year = new SimpleIntegerProperty(this, "year", LocalDate.now().getYear());
    private final ObjectProperty<Color> accentColor = new SimpleObjectProperty<>(this, "accentColor", null);
    private final BooleanProperty showDayLabels = new SimpleBooleanProperty(this, "showDayLabels", true);
    private final BooleanProperty showMonthLabels = new SimpleBooleanProperty(this, "showMonthLabels", true);
    private final BooleanProperty showStatsFooter = new SimpleBooleanProperty(this, "showStatsFooter", true);

    private final Canvas canvas = new Canvas();

    private LocalDate hoveredDate = null;
    private int hoveredWorkoutCount = 0;
    private double hoverMouseX = -1;
    private double hoverMouseY = -1;
    private boolean isHovering = false;

    private static final DateTimeFormatter TOOLTIP_DATE_FMT = DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy");

    /** Creates a calendar for the current year with all labels and the stats footer shown. */
    public M3ActivityCalendar() {
        getStyleClass().add("m3-activity-calendar");
        getChildren().add(canvas);

        canvas.widthProperty().bind(widthProperty());
        canvas.heightProperty().bind(heightProperty());

        widthProperty().addListener((obs, o, n) -> render());
        heightProperty().addListener((obs, o, n) -> render());
        ChartThemeSupport.attach(this, this::render);

        year.addListener((obs, o, n) -> render());
        accentColor.addListener((obs, o, n) -> render());
        showDayLabels.addListener((obs, o, n) -> render());
        showMonthLabels.addListener((obs, o, n) -> render());
        showStatsFooter.addListener((obs, o, n) -> render());

        initInteractivity();

        setPrefSize(680, 190);
        setMinSize(420, 140);
    }

    /**
     * Creates a calendar for the given year.
     *
     * @param year calendar year to display
     */
    public M3ActivityCalendar(int year) {
        this();
        setYear(year);
    }

    private void initInteractivity() {
        canvas.addEventHandler(MouseEvent.MOUSE_MOVED, e -> {
            hoverMouseX = e.getX();
            hoverMouseY = e.getY();
            isHovering = true;
            render();
        });

        canvas.addEventHandler(MouseEvent.MOUSE_EXITED, e -> {
            isHovering = false;
            hoveredDate = null;
            hoveredWorkoutCount = 0;
            hoverMouseX = -1;
            hoverMouseY = -1;
            render();
        });
    }

    /**
     * Records (or replaces) the workout count for one date.
     *
     * @param date calendar date (ignored when {@code null})
     * @param count workout count (negative values clamped to 0)
     */
    public void setActivity(LocalDate date, int count) {
        if (date != null) {
            activityMap.put(date, Math.max(0, count));
            render();
        }
    }

    /**
     * Reads the recorded workout count for one date.
     *
     * @param date calendar date
     * @return the stored count, or 0 when no activity was recorded
     */
    public int getActivity(LocalDate date) {
        return activityMap.getOrDefault(date, 0);
    }

    /** Alias for {@link #setActivity(LocalDate, int)}. */
    public void setCount(LocalDate date, int count) {
        setActivity(date, count);
    }

    /** Alias for {@link #getActivity(LocalDate)}. */
    public int getCount(LocalDate date) {
        return getActivity(date);
    }

    /** Alias for {@link #getTotalWorkouts()}. */
    public int calculateTotalCount() {
        return getTotalWorkouts();
    }

    /** Alias for {@link #getCurrentStreak()}. */
    public int calculateCurrentStreak() {
        return getCurrentStreak();
    }

    /** Alias for {@link #getLongestStreak()}. */
    public int calculateLongestStreak() {
        return getLongestStreak();
    }

    /**
     * Replaces the whole activity map.
     *
     * @param activities date-to-count map, or {@code null} to clear
     */
    public void setActivities(Map<LocalDate, Integer> activities) {
        activityMap.clear();
        if (activities != null) {
            activityMap.putAll(activities);
        }
        render();
    }

    /** Clears all recorded activity. */
    public void clearActivities() {
        activityMap.clear();
        render();
    }

    /** The calendar year being displayed. */
    public IntegerProperty yearProperty() {
        return year;
    }

    /** Gets the calendar year being displayed. */
    public int getYear() {
        return year.get();
    }

    /** Sets the calendar year to display. */
    public final void setYear(int year) {
        this.year.set(year);
    }

    /** Custom accent color for the intensity ramp, or {@code null} for theme primary. */
    public ObjectProperty<Color> accentColorProperty() {
        return accentColor;
    }

    /** Gets the custom accent color, or {@code null} for theme primary. */
    public Color getAccentColor() {
        return accentColor.get();
    }

    /** Sets the custom accent color; {@code null} restores the theme primary ramp. */
    public void setAccentColor(Color color) {
        this.accentColor.set(color);
    }

    /** Whether the Mon/Wed/Fri day labels are drawn on the left. */
    public BooleanProperty showDayLabelsProperty() {
        return showDayLabels;
    }

    /** Whether the Mon/Wed/Fri day labels are currently drawn on the left. */
    public boolean isShowDayLabels() {
        return showDayLabels.get();
    }

    /** Sets whether the Mon/Wed/Fri day labels are drawn on the left. */
    public void setShowDayLabels(boolean show) {
        this.showDayLabels.set(show);
    }

    /** Whether the month labels are drawn across the top. */
    public BooleanProperty showMonthLabelsProperty() {
        return showMonthLabels;
    }

    /** Whether the month labels are currently drawn across the top. */
    public boolean isShowMonthLabels() {
        return showMonthLabels.get();
    }

    /** Sets whether the month labels are drawn across the top. */
    public void setShowMonthLabels(boolean show) {
        this.showMonthLabels.set(show);
    }

    /** Whether the totals/streaks footer and Less–More legend are drawn. */
    public BooleanProperty showStatsFooterProperty() {
        return showStatsFooter;
    }

    /** Whether the totals/streaks footer and legend are currently drawn. */
    public boolean isShowStatsFooter() {
        return showStatsFooter.get();
    }

    /** Sets whether the totals/streaks footer and legend are drawn. */
    public void setShowStatsFooter(boolean show) {
        this.showStatsFooter.set(show);
    }

    /** Total workout count recorded for the displayed year. */
    public int getTotalWorkouts() {
        int sum = 0;
        int targetYear = getYear();
        for (Map.Entry<LocalDate, Integer> entry : activityMap.entrySet()) {
            if (entry.getKey().getYear() == targetYear) {
                sum += entry.getValue();
            }
        }
        return sum;
    }

    /**
     * Consecutive active days ending today (or ending December 31 when viewing a past year).
     * The walk never crosses below January 1 of the displayed year.
     *
     * @return current streak length in days
     */
    public int getCurrentStreak() {
        LocalDate current = LocalDate.now();
        if (current.getYear() != getYear()) {
            current = LocalDate.of(getYear(), 12, 31);
        }
        LocalDate earliest = LocalDate.of(getYear(), 1, 1);
        int streak = 0;
        while (!current.isBefore(earliest) && activityMap.getOrDefault(current, 0) > 0) {
            streak++;
            current = current.minusDays(1);
        }
        return streak;
    }

    /**
     * Longest run of consecutive active days anywhere in the displayed year.
     *
     * @return longest streak length in days
     */
    public int getLongestStreak() {
        LocalDate date = LocalDate.of(getYear(), 1, 1);
        LocalDate end = LocalDate.of(getYear(), 12, 31);
        int maxStreak = 0;
        int current = 0;

        while (!date.isAfter(end)) {
            if (activityMap.getOrDefault(date, 0) > 0) {
                current++;
                if (current > maxStreak) maxStreak = current;
            } else {
                current = 0;
            }
            date = date.plusDays(1);
        }
        return maxStreak;
    }

    private Color resolveIntensityColor(int count) {
        Color base = getAccentColor() != null ? getAccentColor() : ThemeColors.resolve(this, ColorRole.PRIMARY);
        Color empty = ThemeColors.resolve(this, ColorRole.SURFACE_CONTAINER_HIGH);

        if (count <= 0) {
            return empty;
        } else if (count == 1) {
            return Color.color(base.getRed(), base.getGreen(), base.getBlue(), 0.32);
        } else if (count == 2) {
            return Color.color(base.getRed(), base.getGreen(), base.getBlue(), 0.65);
        } else {
            return base;
        }
    }

    /** Render invocations, counted by the B6 theme-repaint tests (package-private). */
    int renderCountForTesting;

    /** Whether the last render stacked the stats/legend footer (package-private for tests). */
    boolean footerStacked;

    /**
     * Localized weekday label drawn beside the grid. English keeps the caller's three-letter
     * form; every other locale uses the CLDR short name, because NARROW collapses Arabic
     * weekdays to one ambiguous letter (ن/ث/ر) that a reader cannot tell apart.
     *
     * @param day weekday to name
     * @param fallback English label used when the locale has no display name
     * @return the label to draw
     */
    private static String dayName(java.time.DayOfWeek day, String fallback) {
        java.util.Locale locale = M3ChartText.locale();
        if ("en".equals(locale.getLanguage())) {
            return fallback;
        }
        String shortName = day.getDisplayName(TextStyle.SHORT, locale);
        return shortName.isBlank() ? fallback : shortName;
    }

    /**
     * Gutter reserved for the weekday labels: wide enough for the widest of the three drawn
     * names plus breathing room, so a long localized name never runs into the grid.
     *
     * @param font font the labels are drawn with
     * @return gutter width in pixels
     */
    private static double dayLabelGutter(Font font) {
        double widest = Math.max(
                textWidth(font, dayName(java.time.DayOfWeek.MONDAY, FALLBACK_MON)),
                Math.max(textWidth(font, dayName(java.time.DayOfWeek.WEDNESDAY, FALLBACK_WED)),
                        textWidth(font, dayName(java.time.DayOfWeek.FRIDAY, FALLBACK_FRI))));
        return Math.max(32.0, widest + 12.0);
    }

    /**
     * Width of {@code text} under {@code font} via an off-scene {@link javafx.scene.text.Text}.
     * Falls back to a character-count estimate when the FX toolkit is not running (headless
     * unit tests call render through the public setters); the estimate only shifts the
     * ~600px stack crossover, it never widens the drawn line.
     */

    static double textWidth(Font font, String text) {
        try {
            javafx.scene.text.Text t = new javafx.scene.text.Text(text);
            t.setFont(font);
            return t.getLayoutBounds().getWidth();
        } catch (RuntimeException toolkitDown) {
            return text.length() * font.getSize() * 0.6;
        }
    }

    /** Truncates {@code text} with an ellipsis so it fits {@code maxWidth} under {@code font}. */
    static String ellipsize(Font font, String text, double maxWidth) {
        if (textWidth(font, text) <= maxWidth) {
            return text;
        }
        String t = text;
        while (t.length() > 1 && textWidth(font, t + "…") > maxWidth) {
            t = t.substring(0, t.length() - 1);
        }
        return t.stripTrailing() + "…";
    }

    /**
     * Splits the stats sentence at its bullet separators and packs the segments into as many
     * lines as {@code maxWidth} needs, so a narrow card shows every stat instead of cutting the
     * last one off. A single segment wider than {@code maxWidth} is still ellipsized.
     *
     * @param font font the footer is drawn with
     * @param stats the full localized stats sentence
     * @param maxWidth width available to the footer copy
     * @return one or more lines, each fitting {@code maxWidth}
     */
    static java.util.List<String> footerLines(Font font, String stats, double maxWidth) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (maxWidth <= 0) {
            lines.add("");
            return lines;
        }
        if (textWidth(font, stats) <= maxWidth) {
            lines.add(stats);
            return lines;
        }
        StringBuilder line = new StringBuilder();
        for (String segment : stats.split("\\s*•\\s*")) {
            String candidate = line.length() == 0 ? segment : line + "  •  " + segment;
            if (line.length() > 0 && textWidth(font, candidate) > maxWidth) {
                lines.add(line.toString());
                line = new StringBuilder(segment);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        lines.replaceAll(text -> ellipsize(font, text, maxWidth));
        return lines;
    }

    /**
     * Footer stats layout as separately positioned segments: a single mixed-direction fillText
     * lets digit runs hop across the neutral bullet separators in RTL, pairing numbers with the
     * wrong labels. Each segment (and each bullet) is drawn as its own run, anchored left for
     * LTR and from the right edge in logical order for RTL. Returns one {@code [x, width]} per
     * drawn item, segments and separators interleaved, for tests.
     */
    static double[][] statsSegmentLayout(Font font, String line, boolean rtl,
                                         double leftX, double rightX) {
        java.util.List<String> items = new java.util.ArrayList<>();
        for (String s : line.split("\\s*•\\s*")) {
            if (!s.isBlank()) items.add(s.trim());
        }
        String sep = "  •  ";
        double sepW = textWidth(font, sep);
        int itemCount = items.size() + Math.max(0, items.size() - 1);
        double[][] layout = new double[itemCount][2];
        double x = rtl ? rightX : leftX;
        int slot = 0;
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                double sx = rtl ? x - sepW : x;
                layout[slot][0] = sx;
                layout[slot][1] = sepW;
                slot++;
                x = rtl ? x - sepW : x + sepW;
            }
            double sw = textWidth(font, items.get(i));
            double ix = rtl ? x - sw : x;
            layout[slot][0] = ix;
            layout[slot][1] = sw;
            slot++;
            x = rtl ? x - sw : x + sw;
        }
        return layout;
    }

    /** Draws the stats line per {@link #statsSegmentLayout}; each item is one fillText run. */
    static void drawStatsSegments(GraphicsContext gc, Font font, String line, boolean rtl,
                                  double leftX, double rightX, double baselineY) {
        java.util.List<String> items = new java.util.ArrayList<>();
        for (String s : line.split("\\s*•\\s*")) {
            if (!s.isBlank()) items.add(s.trim());
        }
        double[][] layout = statsSegmentLayout(font, line, rtl, leftX, rightX);
        String sep = "  •  ";
        int slot = 0;
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                gc.fillText(sep, layout[slot][0], baselineY);
                slot++;
            }
            gc.fillText(items.get(i), layout[slot][0], baselineY);
            slot++;
        }
    }

    private void render() {
        renderCountForTesting++;
        double w = getWidth() > 0 ? getWidth() : getPrefWidth();
        double h = getHeight() > 0 ? getHeight() : getPrefHeight();
        if (w <= 0 || h <= 0) return;

        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        // Day labels: 9px mapped to M3 label-small (11sp), the nearest type role.
        Font dayLabelFont = M3Fonts.face(this, FontWeight.NORMAL,
                TypeScale.LABEL_SMALL.size());
        double padLeft = isShowDayLabels() ? dayLabelGutter(dayLabelFont) : 12.0;
        double padTop = isShowMonthLabels() ? 22.0 : 10.0;
        double padRight = 12.0;

        // Footer layout is measured, not assumed: below ~600px the stats line and the
        // legend no longer fit side by side (the Q7 overlap), so they stack and the stats
        // copy ellipsizes. The full string stays on accessibleText either way.
        Font footerFont = M3Fonts.face(this, FontWeight.NORMAL,
                TypeScale.LABEL_SMALL.size());
        String statsStr = M3ChartText.text("activity.stats",
                "Year {0}: {1} total workouts  •  Current streak: {2} days  •  Longest streak: {3} days",
                String.valueOf(getYear()), String.valueOf(getTotalWorkouts()),
                String.valueOf(getCurrentStreak()), String.valueOf(getLongestStreak()));
        double statsWidth = textWidth(footerFont, statsStr);
        double gridW = w - padLeft - padRight;
        footerStacked = isShowStatsFooter()
                && statsWidth > gridW - FOOTER_LEGEND_SPAN - FOOTER_SEGMENT_GAP;
        // The stats copy wraps at its bullet separators rather than ellipsizing: a narrow card
        // used to cut "Longest streak: N days" off the end of the single footer line.
        java.util.List<String> statsLines = isShowStatsFooter()
                ? footerLines(footerFont, statsStr, footerStacked
                        ? gridW : gridW - FOOTER_LEGEND_SPAN - FOOTER_SEGMENT_GAP)
                : java.util.List.of();
        double padBottom = !isShowStatsFooter() ? 10.0
                : footerStacked
                        ? FOOTER_STACKED_BOTTOM + FOOTER_LINE_HEIGHT * Math.max(0, statsLines.size() - 1)
                        : 26.0;

        double gridH = h - padTop - padBottom;
        if (gridW <= 0 || gridH <= 0) return;

        // The cell size is solved from the space the grid actually has, gaps included, so the
        // 53-week year always ends inside its card. The old formula floored the cell at 4px,
        // which made the grid 344px wide in a ~350px card: the last columns and the December
        // label were drawn past the card edge and clipped.
        double gap = 2.5;
        double cellSize = Math.min(
                (gridW - (WEEKS - 1) * gap) / WEEKS,
                (gridH - (DAYS_IN_WEEK - 1) * gap) / DAYS_IN_WEEK);
        if (cellSize < 2.0) cellSize = 2.0;

        Color textColor = ThemeColors.resolve(this, ColorRole.ON_SURFACE_VARIANT);
        // Right-to-left locales mirror the grid: the first week sits at the right edge, the day
        // labels on the right, and month labels run right-aligned from their column.
        boolean rtl = M3ChartText.locale().getLanguage().equals("ar");

        // Day Labels (Mon, Wed, Fri)
        if (isShowDayLabels()) {
            gc.setFill(textColor);
            gc.setFont(dayLabelFont);
            String monday = dayName(java.time.DayOfWeek.MONDAY, FALLBACK_MON);
            String wednesday = dayName(java.time.DayOfWeek.WEDNESDAY, FALLBACK_WED);
            String friday = dayName(java.time.DayOfWeek.FRIDAY, FALLBACK_FRI);
            double labelRight = rtl ? w - 6 : padLeft - 6;
            gc.fillText(monday, rtl ? labelRight - textWidth(dayLabelFont, monday) : 6,
                    padTop + 0 * (cellSize + gap) + cellSize * 0.8);
            gc.fillText(wednesday, rtl ? labelRight - textWidth(dayLabelFont, wednesday) : 6,
                    padTop + 2 * (cellSize + gap) + cellSize * 0.8);
            gc.fillText(friday, rtl ? labelRight - textWidth(dayLabelFont, friday) : 6,
                    padTop + 4 * (cellSize + gap) + cellSize * 0.8);
        }

        // Calendar Date Setup
        LocalDate jan1 = LocalDate.of(getYear(), 1, 1);
        int jan1Dow = jan1.getDayOfWeek().getValue(); // 1 = Mon, 7 = Sun
        LocalDate startDate = jan1.minusDays(jan1Dow - 1);

        hoveredDate = null;
        hoveredWorkoutCount = 0;
        double hoveredCellX = 0, hoveredCellY = 0;

        int prevMonth = -1;
        double lastMonthLabelEnd = 0.0;
        double lastMonthLabelLeft = Double.MAX_VALUE;

        // Draw 53 Columns × 7 Rows
        for (int col = 0; col < WEEKS; col++) {
            double cellX = rtl
                    ? w - padLeft - cellSize - col * (cellSize + gap)
                    : padLeft + col * (cellSize + gap);

            for (int row = 0; row < DAYS_IN_WEEK; row++) {
                LocalDate date = startDate.plusDays((long) col * DAYS_IN_WEEK + row);
                double cellY = padTop + row * (cellSize + gap);

                // Month Label across top
                if (isShowMonthLabels() && row == 0 && date.getYear() == getYear()) {
                    int m = date.getMonthValue();
                    if (m != prevMonth && col < WEEKS - 2) {
                        prevMonth = m;
                        String monthName = date.getMonth().getDisplayName(TextStyle.SHORT, M3ChartText.locale());
                        gc.setFill(textColor);
                        // Month labels: 9px mapped to M3 label-small (11sp), the nearest type role.
                        Font monthFont = M3Fonts.face(this, FontWeight.BOLD, TypeScale.LABEL_SMALL.size());
                        gc.setFont(monthFont);
                        // Longer month names (for example Arabic) would run into the next label:
                        // outside English, skip a label that does not fit after the previous one.
                        double labelW = textWidth(monthFont, monthName);
                        if (rtl) {
                            double right = cellX + cellSize;
                            if (right <= lastMonthLabelLeft - 8.0) {
                                gc.fillText(monthName, right - labelW, padTop - 6);
                                lastMonthLabelLeft = right - labelW;
                            }
                        } else if (M3ChartText.locale().getLanguage().equals("en") || cellX >= lastMonthLabelEnd) {
                            gc.fillText(monthName, cellX, padTop - 6);
                            lastMonthLabelEnd = cellX + labelW + 8.0;
                        }
                    }
                }

                // If outside the active year, render dimmed placeholder
                if (date.getYear() != getYear()) {
                    gc.setFill(Color.color(
                            textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 0.08));
                    gc.fillRoundRect(cellX, cellY, cellSize, cellSize, 3, 3);
                    continue;
                }

                int count = activityMap.getOrDefault(date, 0);

                // Check hover
                boolean isCellHovered = isHovering
                        && hoverMouseX >= cellX && hoverMouseX <= cellX + cellSize
                        && hoverMouseY >= cellY && hoverMouseY <= cellY + cellSize;

                if (isCellHovered) {
                    hoveredDate = date;
                    hoveredWorkoutCount = count;
                    hoveredCellX = cellX;
                    hoveredCellY = cellY;
                }

                Color fill = resolveIntensityColor(count);
                if (isCellHovered) fill = fill.brighter();

                gc.setFill(fill);
                gc.fillRoundRect(cellX, cellY, cellSize, cellSize, 3, 3);

                if (isCellHovered) {
                    gc.setStroke(ThemeColors.resolve(this, ColorRole.ON_SURFACE));
                    gc.setLineWidth(1.2);
                    gc.strokeRoundRect(cellX, cellY, cellSize, cellSize, 3, 3);
                }
            }
        }

        // Stats Footer & Legend
        if (isShowStatsFooter()) {
            double footerY = padTop + DAYS_IN_WEEK * (cellSize + gap) + 16.0;

            gc.setFill(textColor);
            gc.setFont(footerFont);
            setAccessibleText(statsStr);
            double statsLineY = footerY;
            for (String statsLine : statsLines) {
                drawStatsSegments(gc, footerFont, statsLine, rtl, padLeft, w - padLeft, statsLineY);
                statsLineY += FOOTER_LINE_HEIGHT;
            }

            // Legend on right (Less -> More); on its own row when stacked
            double legendY = footerY + (footerStacked ? FOOTER_LINE_HEIGHT * statsLines.size() : 0.0);
            double legendX = rtl ? padRight + 28.0 : w - padRight - FOOTER_LEGEND_SPAN;
            gc.fillText(M3ChartText.text("activity.less", "Less"), legendX - 26, legendY);
            for (int lvl = 0; lvl <= 3; lvl++) {
                gc.setFill(resolveIntensityColor(lvl));
                gc.fillRoundRect(legendX + lvl * 12.0, legendY - 8.0, 9.0, 9.0, 2, 2);
            }
            gc.setFill(textColor);
            gc.fillText(M3ChartText.text("activity.more", "More"), legendX + 52.0, legendY);
        }

        // Tooltip
        if (hoveredDate != null) {
            drawTooltip(gc, hoveredCellX, hoveredCellY, hoveredDate, hoveredWorkoutCount);
        }
    }

    /** Tooltip date in the chart locale: the shared pattern carries no locale, so apply it here. */
    static String tooltipDateText(LocalDate date) {
        return date.format(TOOLTIP_DATE_FMT.withLocale(M3ChartText.locale()));
    }

    private void drawTooltip(GraphicsContext gc, double cellX, double cellY, LocalDate date, int count) {
        Font countFont = M3Fonts.face(this, FontWeight.BOLD, TypeScale.LABEL_SMALL.size());
        Font dateFont = M3Fonts.face(this, FontWeight.NORMAL, TypeScale.LABEL_SMALL.size());
        String countText;
        if (count == 0) {
            countText = M3ChartText.text("activity.tooltip.none", "No workouts recorded");
        } else if (count == 1) {
            countText = M3ChartText.text("activity.tooltip.one", "1 workout completed");
        } else {
            countText = M3ChartText.text("activity.tooltip.many", "{0} workouts completed", String.valueOf(count));
        }
        String dateText = tooltipDateText(date);
        double tipW = Math.max(textWidth(countFont, countText), textWidth(dateFont, dateText)) + 16.0;
        double tipH = 46.0;
        double tipX = cellX + 12;
        if (tipX + tipW > getWidth() - 10) tipX = Math.max(10, cellX - tipW - 12);
        double tipY = Math.max(8, Math.min(getHeight() - tipH - 8, cellY - tipH / 2.0));

        // M3 plain tooltip: inverse surface container, inverse on-surface content, 4dp radius
        Color bg = ThemeColors.resolve(this, ColorRole.INVERSE_SURFACE);
        Color text = ThemeColors.resolve(this, ColorRole.INVERSE_ON_SURFACE);
        Color textVariant = ThemeColors.resolve(this, ColorRole.INVERSE_ON_SURFACE);

        gc.setFill(bg);
        gc.fillRoundRect(tipX, tipY, tipW, tipH, 4, 4);

        gc.setFill(text);
        gc.setFont(countFont);
        gc.fillText(countText, tipX + 8, tipY + 16);

        gc.setFont(dateFont);
        gc.setFill(textVariant);
        gc.fillText(dateText, tipX + 8, tipY + 32);
    }
}
