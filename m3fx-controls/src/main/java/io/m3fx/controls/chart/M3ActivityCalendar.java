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

@SuppressWarnings("this-escape")
public class M3ActivityCalendar extends Region {

    private static final int WEEKS = 53;
    private static final int DAYS_IN_WEEK = 7;

    private static final double FOOTER_LEGEND_SPAN = 100.0;
    private static final double FOOTER_SEGMENT_GAP = 8.0;
    private static final double FOOTER_STACKED_BOTTOM = 42.0;
    private static final double FOOTER_LINE_HEIGHT = 14.0;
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

    public void setActivity(LocalDate date, int count) {
        if (date != null) {
            activityMap.put(date, Math.max(0, count));
            render();
        }
    }

    public int getActivity(LocalDate date) {
        return activityMap.getOrDefault(date, 0);
    }

    public void setCount(LocalDate date, int count) {
        setActivity(date, count);
    }

    public int getCount(LocalDate date) {
        return getActivity(date);
    }

    public int calculateTotalCount() {
        return getTotalWorkouts();
    }

    public int calculateCurrentStreak() {
        return getCurrentStreak();
    }

    public int calculateLongestStreak() {
        return getLongestStreak();
    }

    public void setActivities(Map<LocalDate, Integer> activities) {
        activityMap.clear();
        if (activities != null) {
            activityMap.putAll(activities);
        }
        render();
    }

    public void clearActivities() {
        activityMap.clear();
        render();
    }

    public IntegerProperty yearProperty() {
        return year;
    }

    public int getYear() {
        return year.get();
    }

    public final void setYear(int year) {
        this.year.set(year);
    }

    public ObjectProperty<Color> accentColorProperty() {
        return accentColor;
    }

    public Color getAccentColor() {
        return accentColor.get();
    }

    public void setAccentColor(Color color) {
        this.accentColor.set(color);
    }

    public BooleanProperty showDayLabelsProperty() {
        return showDayLabels;
    }

    public boolean isShowDayLabels() {
        return showDayLabels.get();
    }

    public void setShowDayLabels(boolean show) {
        this.showDayLabels.set(show);
    }

    public BooleanProperty showMonthLabelsProperty() {
        return showMonthLabels;
    }

    public boolean isShowMonthLabels() {
        return showMonthLabels.get();
    }

    public void setShowMonthLabels(boolean show) {
        this.showMonthLabels.set(show);
    }

    public BooleanProperty showStatsFooterProperty() {
        return showStatsFooter;
    }

    public boolean isShowStatsFooter() {
        return showStatsFooter.get();
    }

    public void setShowStatsFooter(boolean show) {
        this.showStatsFooter.set(show);
    }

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

    int renderCountForTesting;

    boolean footerStacked;

    private static String dayName(java.time.DayOfWeek day, String fallback) {
        java.util.Locale locale = M3ChartText.locale();
        if ("en".equals(locale.getLanguage())) {
            return fallback;
        }
        String shortName = day.getDisplayName(TextStyle.SHORT, locale);
        return shortName.isBlank() ? fallback : shortName;
    }

    private static double dayLabelGutter(Font font) {
        double widest = Math.max(
                textWidth(font, dayName(java.time.DayOfWeek.MONDAY, FALLBACK_MON)),
                Math.max(textWidth(font, dayName(java.time.DayOfWeek.WEDNESDAY, FALLBACK_WED)),
                        textWidth(font, dayName(java.time.DayOfWeek.FRIDAY, FALLBACK_FRI))));
        return Math.max(32.0, widest + 12.0);
    }


    static double textWidth(Font font, String text) {
        try {
            javafx.scene.text.Text t = new javafx.scene.text.Text(text);
            t.setFont(font);
            return t.getLayoutBounds().getWidth();
        } catch (RuntimeException toolkitDown) {
            return text.length() * font.getSize() * 0.6;
        }
    }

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

        Font dayLabelFont = M3Fonts.face(this, FontWeight.NORMAL,
                TypeScale.LABEL_SMALL.size());
        double padLeft = isShowDayLabels() ? dayLabelGutter(dayLabelFont) : 12.0;
        double padTop = isShowMonthLabels() ? 22.0 : 10.0;
        double padRight = 12.0;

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

        double gap = 2.5;
        double cellSize = Math.min(
                (gridW - (WEEKS - 1) * gap) / WEEKS,
                (gridH - (DAYS_IN_WEEK - 1) * gap) / DAYS_IN_WEEK);
        if (cellSize < 2.0) cellSize = 2.0;

        Color textColor = ThemeColors.resolve(this, ColorRole.ON_SURFACE_VARIANT);
        boolean rtl = M3ChartText.locale().getLanguage().equals("ar");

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

        LocalDate jan1 = LocalDate.of(getYear(), 1, 1);
        int jan1Dow = jan1.getDayOfWeek().getValue();
        LocalDate startDate = jan1.minusDays(jan1Dow - 1);

        hoveredDate = null;
        hoveredWorkoutCount = 0;
        double hoveredCellX = 0, hoveredCellY = 0;

        int prevMonth = -1;
        double lastMonthLabelEnd = 0.0;
        double lastMonthLabelLeft = Double.MAX_VALUE;

        for (int col = 0; col < WEEKS; col++) {
            double cellX = rtl
                    ? w - padLeft - cellSize - col * (cellSize + gap)
                    : padLeft + col * (cellSize + gap);

            for (int row = 0; row < DAYS_IN_WEEK; row++) {
                LocalDate date = startDate.plusDays((long) col * DAYS_IN_WEEK + row);
                double cellY = padTop + row * (cellSize + gap);

                if (isShowMonthLabels() && row == 0 && date.getYear() == getYear()) {
                    int m = date.getMonthValue();
                    if (m != prevMonth && col < WEEKS - 2) {
                        prevMonth = m;
                        String monthName = date.getMonth().getDisplayName(TextStyle.SHORT, M3ChartText.locale());
                        gc.setFill(textColor);
                        Font monthFont = M3Fonts.face(this, FontWeight.BOLD, TypeScale.LABEL_SMALL.size());
                        gc.setFont(monthFont);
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

                if (date.getYear() != getYear()) {
                    gc.setFill(Color.color(
                            textColor.getRed(), textColor.getGreen(), textColor.getBlue(), 0.08));
                    gc.fillRoundRect(cellX, cellY, cellSize, cellSize, 3, 3);
                    continue;
                }

                int count = activityMap.getOrDefault(date, 0);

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

        if (hoveredDate != null) {
            drawTooltip(gc, hoveredCellX, hoveredCellY, hoveredDate, hoveredWorkoutCount);
        }
    }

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
