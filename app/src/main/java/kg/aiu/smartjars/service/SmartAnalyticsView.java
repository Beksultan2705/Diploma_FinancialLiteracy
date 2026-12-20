package kg.aiu.smartjars.service;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class SmartAnalyticsView extends View {

    public static class SliceData {
        public final String id;
        public final String emoji;
        public final String name;
        public final double spent;
        public final double limit;
        public final int color;

        public SliceData(String id, String emoji, String name, double spent, double limit, int color) {
            this.id = id;
            this.emoji = emoji;
            this.name = name;
            this.spent = spent;
            this.limit = limit;
            this.color = color;
        }
    }

    // Контрастная тёмная палитра для графиков (не зависит от названий полей цветов в JarCategory)
    public static final int[] CHART_COLORS = {
            0xFF38BDF8, // Sky
            0xFF4ADE80, // Emerald
            0xFFFBBF24, // Amber
            0xFFA78BFA, // Violet
            0xFFFB7185, // Rose
            0xFF22D3EE, // Cyan
            0xFFFB923C, // Orange
            0xFFA3E635  // Lime
    };

    // Цвета темы
    private static final int COLOR_BG = 0xFF0F172A;
    private static final int COLOR_CARD = 0xFF1E293B;
    private static final int COLOR_CARD_BORDER = 0xFF334155;
    private static final int COLOR_KPI_BG = 0xFF0F172A;
    private static final int COLOR_TEXT_PRIMARY = 0xFFF8FAFC;
    private static final int COLOR_TEXT_SECONDARY = 0xFF94A3B8;
    private static final int COLOR_TEXT_MUTED = 0xFF64748B;
    private static final int COLOR_GRID = 0xFF334155;
    private static final int COLOR_TRACK = 0xFF0F172A;
    private static final int COLOR_GREEN = 0xFF4ADE80;
    private static final int COLOR_AMBER = 0xFFFBBF24;
    private static final int COLOR_RED = 0xFFF87171;
    private static final int COLOR_SKY = 0xFF38BDF8;

    // Данные
    private final List<SliceData> slices = new ArrayList<>();
    private final List<RectF> legendHitRects = new ArrayList<>();
    private double totalBudget = 1.0;
    private double totalSpent = 0.0;
    private double safeDailyBudget = 0.0;
    private int currentDay = 1;
    private int daysInMonth = 30;
    private double[] cumulativeDailySpent = new double[0];
    private boolean hasExactDailyData = false;
    private int rulesCount = 0;

    private String goalName = "Digital Piano";
    private double goalSaved = 0.0;
    private double goalBaseTarget = 15000.0;
    private double goalEffectiveMonthly = 4000.0;
    private double annualCpiRate = 0.065;

    // Состояние анимации и выбора
    private ValueAnimator animator;
    private float animProgress = 1f;
    private boolean hasAnimatedOnce = false;
    private int selectedSliceIndex = -1;
    private String lastDataSignature = "";

    // Геометрия бублика для обработки касаний
    private float donutCx = 0f;
    private float donutCy = 0f;
    private float donutOuterR = 0f;
    private float donutInnerR = 0f;
    private float touchDownX = 0f;
    private float touchDownY = 0f;
    private int touchSlop;
    private boolean possibleTap = false;

    // Переиспользуемые графические объекты (без аллокаций в onDraw)
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dashedLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tempRect = new RectF();
    private final Path tempPath = new Path();
    private float density;

    public SmartAnalyticsView(Context context) {
        super(context);
        init(context);
    }

    public SmartAnalyticsView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public SmartAnalyticsView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        cardPaint.setStyle(Paint.Style.FILL);
        cardPaint.setColor(COLOR_CARD);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1f));
        borderPaint.setColor(COLOR_CARD_BORDER);

        textPaint.setColor(COLOR_TEXT_PRIMARY);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        subTextPaint.setColor(COLOR_TEXT_SECONDARY);
        subTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.BUTT);

        barPaint.setStyle(Paint.Style.FILL);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(dp(2.5f));
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        dashedLinePaint.setStyle(Paint.Style.STROKE);
        dashedLinePaint.setStrokeWidth(dp(1.8f));
        dashedLinePaint.setPathEffect(new DashPathEffect(new float[]{dp(6f), dp(5f)}, 0f));

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(dp(1f));
        gridPaint.setColor(COLOR_GRID);

        dotPaint.setStyle(Paint.Style.FILL);
    }

    public void updateData(
            List<SliceData> newSlices,
            double totalBudget,
            double totalSpent,
            double safeDailyBudget,
            int currentDay,
            int daysInMonth,
            double[] cumulativeDailySpent,
            boolean hasExactDailyData,
            int rulesCount,
            String goalName,
            double goalSaved,
            double goalBaseTarget,
            double goalEffectiveMonthly,
            double annualCpiRate
    ) {
        int prevCount = this.slices.size();
        this.slices.clear();
        if (newSlices != null) {
            this.slices.addAll(newSlices);
        }

        this.totalBudget = Math.max(1.0, totalBudget);
        this.totalSpent = Math.max(0.0, totalSpent);
        this.safeDailyBudget = Math.max(0.0, safeDailyBudget);
        this.daysInMonth = Math.max(1, daysInMonth);
        this.currentDay = Math.max(1, Math.min(currentDay, this.daysInMonth));
        this.cumulativeDailySpent = cumulativeDailySpent != null ? cumulativeDailySpent.clone() : new double[0];
        this.hasExactDailyData = hasExactDailyData;
        this.rulesCount = rulesCount;

        this.goalName = (goalName != null && !goalName.trim().isEmpty()) ? goalName : "Goal";
        this.goalSaved = Math.max(0.0, goalSaved);
        this.goalBaseTarget = Math.max(100.0, goalBaseTarget);
        this.goalEffectiveMonthly = Math.max(1.0, goalEffectiveMonthly);
        this.annualCpiRate = Math.max(0.0, annualCpiRate);

        if (selectedSliceIndex >= this.slices.size()) {
            selectedSliceIndex = -1;
        }

        String newSig = String.format(Locale.US, "%d_%.0f_%.0f_%.0f_%.0f_%d_%b",
                this.slices.size(), this.totalBudget, this.totalSpent, this.goalSaved,
                this.goalBaseTarget, this.rulesCount, this.hasExactDailyData);

        if (prevCount != this.slices.size()) {
            requestLayout();
        }

        if (!newSig.equals(lastDataSignature)) {
            lastDataSignature = newSig;
            if (isAttachedToWindow()) {
                startEntranceAnimation();
            } else {
                animProgress = 1f;
                hasAnimatedOnce = false;
            }
        }
        invalidate();
    }

    public void animateEntranceIfNeeded() {
        if (!hasAnimatedOnce && isAttachedToWindow()) {
            startEntranceAnimation();
        }
    }

    private void startEntranceAnimation() {
        cancelAnimator();
        hasAnimatedOnce = true;
        animProgress = 0f;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(650L);
        animator.setInterpolator(new DecelerateInterpolator(1.6f));
        animator.addUpdateListener(animation -> {
            animProgress = (Float) animation.getAnimatedValue();
            postInvalidateOnAnimation();
        });
        animator.start();
    }

    private void cancelAnimator() {
        if (animator != null) {
            animator.removeAllUpdateListeners();
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animProgress < 1f) {
            animProgress = 1f;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnimator();
        // Сброс в 1f гарантирует, что при повторном открытии вкладки графики не останутся пустыми
        animProgress = 1f;
        super.onDetachedFromWindow();
    }

    private int getLegendRows() {
        if (slices.isEmpty()) return 1;
        return (slices.size() + 1) / 2;
    }

    private float computeContentHeightPx() {
        float pad = dp(14f);
        float gap = dp(14f);

        float kpiCardH = dp(122f);
        float donutCardH = dp(52f) + dp(196f) + getLegendRows() * dp(26f) + dp(28f);
        float barsCardH = dp(48f) + Math.max(1, slices.size()) * dp(44f) + dp(12f);
        float burnCardH = dp(248f);
        float goalCardH = dp(246f);

        return pad + kpiCardH + gap + donutCardH + gap + barsCardH + gap + burnCardH + gap + goalCardH + dp(28f);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int desiredH = (int) Math.ceil(computeContentHeightPx());
        setMeasuredDimension(resolveSize(width, widthMeasureSpec), resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(COLOR_BG);

        float w = getWidth();
        if (w <= 0) return;

        float pad = dp(14f);
        float gap = dp(14f);
        float cardLeft = pad;
        float cardRight = w - pad;
        float y = pad;

        y = drawKpiCard(canvas, cardLeft, y, cardRight);
        y += gap;

        y = drawDonutCard(canvas, cardLeft, y, cardRight);
        y += gap;

        y = drawUtilizationCard(canvas, cardLeft, y, cardRight);
        y += gap;

        y = drawBurnRateCard(canvas, cardLeft, y, cardRight);
        y += gap;

        drawGoalTrajectoryCard(canvas, cardLeft, y, cardRight);
    }

    private float drawKpiCard(Canvas canvas, float left, float top, float right) {
        float height = dp(122f);
        drawCardBackground(canvas, left, top, right, top + height);

        float innerL = left + dp(14f);
        float innerR = right - dp(14f);
        float halfGap = dp(8f);
        float cellW = (innerR - innerL - halfGap) / 2f;
        float cellH = dp(42f);

        double remaining = Math.max(0.0, totalBudget - totalSpent);
        double usedPct = (totalSpent / totalBudget) * 100.0;
        int daysLeft = Math.max(1, daysInMonth - currentDay + 1);

        // Заголовок
        textPaint.setTextSize(sp(13f));
        textPaint.setColor(COLOR_TEXT_PRIMARY);
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("Monthly Snapshot", innerL, top + dp(20f), textPaint);

        subTextPaint.setTextSize(sp(10.5f));
        subTextPaint.setColor(COLOR_TEXT_MUTED);
        subTextPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(String.format(Locale.US, "%d jars • %d AI rules", slices.size(), rulesCount),
                innerR, top + dp(20f), subTextPaint);

        float row1Y = top + dp(30f);
        float row2Y = row1Y + cellH + dp(6f);

        drawMiniKpi(canvas, innerL, row1Y, cellW, cellH,
                "SPENT", String.format(Locale.US, "%.0f KGS", totalSpent), COLOR_TEXT_PRIMARY);
        drawMiniKpi(canvas, innerL + cellW + halfGap, row1Y, cellW, cellH,
                "REMAINING", String.format(Locale.US, "%.0f KGS", remaining),
                remaining > 0 ? COLOR_GREEN : COLOR_RED);

        int utilColor = usedPct >= 100 ? COLOR_RED : (usedPct >= 75 ? COLOR_AMBER : COLOR_GREEN);
        drawMiniKpi(canvas, innerL, row2Y, cellW, cellH,
                "UTILIZATION", String.format(Locale.US, "%.0f%% of %.0f", usedPct, totalBudget), utilColor);
        drawMiniKpi(canvas, innerL + cellW + halfGap, row2Y, cellW, cellH,
                "SAFE DAILY (" + daysLeft + "d)", String.format(Locale.US, "%.0f KGS/d", safeDailyBudget), COLOR_SKY);

        return top + height;
    }

    private void drawMiniKpi(Canvas canvas, float x, float y, float w, float h,
                             String label, String value, int valueColor) {
        tempRect.set(x, y, x + w, y + h);
        barPaint.setColor(COLOR_KPI_BG);
        canvas.drawRoundRect(tempRect, dp(10f), dp(10f), barPaint);

        subTextPaint.setTextAlign(Paint.Align.LEFT);
        subTextPaint.setColor(COLOR_TEXT_MUTED);
        subTextPaint.setTextSize(sp(9.5f));
        canvas.drawText(label, x + dp(10f), y + dp(15f), subTextPaint);

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(valueColor);
        textPaint.setTextSize(sp(12.5f));
        canvas.drawText(trimText(value, w - dp(18f), textPaint), x + dp(10f), y + dp(33f), textPaint);
    }

    private float drawDonutCard(Canvas canvas, float left, float top, float right) {
        int rows = getLegendRows();
        float height = dp(52f) + dp(196f) + rows * dp(26f) + dp(28f);
        drawCardBackground(canvas, left, top, right, top + height);

        float innerL = left + dp(14f);
        float innerR = right - dp(14f);

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(COLOR_TEXT_PRIMARY);
        textPaint.setTextSize(sp(14f));
        canvas.drawText("Spending Distribution", innerL, top + dp(26f), textPaint);

        subTextPaint.setTextAlign(Paint.Align.RIGHT);
        subTextPaint.setColor(COLOR_TEXT_MUTED);
        subTextPaint.setTextSize(sp(10.5f));
        canvas.drawText("Tap slice to inspect", innerR, top + dp(26f), subTextPaint);

        // Бублик
        float cx = (left + right) / 2f;
        float cy = top + dp(44f) + dp(96f);
        float strokeW = dp(24f);
        float outerR = Math.min((right - left) * 0.30f, dp(84f));
        float holeR = outerR - strokeW;
        float drawR = (outerR + holeR) / 2f;

        donutCx = cx;
        donutCy = cy;
        donutOuterR = outerR;
        donutInnerR = holeR;

        tempRect.set(cx - drawR, cy - drawR, cx + drawR, cy + drawR);
        arcPaint.setStrokeWidth(strokeW);

        if (totalSpent <= 0.01 || slices.isEmpty()) {
            arcPaint.setColor(COLOR_TRACK);
            canvas.drawCircle(cx, cy, drawR, arcPaint);

            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setColor(COLOR_TEXT_PRIMARY);
            textPaint.setTextSize(sp(15f));
            canvas.drawText("0 KGS", cx, cy - dp(2f), textPaint);

            subTextPaint.setTextAlign(Paint.Align.CENTER);
            subTextPaint.setColor(COLOR_TEXT_MUTED);
            subTextPaint.setTextSize(sp(11f));
            canvas.drawText("No expenses yet", cx, cy + dp(15f), subTextPaint);
        } else {
            float startAngle = -90f;
            float maxSweep = 360f * animProgress;
            float sweptSoFar = 0f;

            for (int i = 0; i < slices.size(); i++) {
                SliceData s = slices.get(i);
                if (s.spent <= 0) continue;

                float fullSweep = (float) ((s.spent / totalSpent) * 360.0);
                float visibleSweep = Math.max(0f, Math.min(fullSweep, maxSweep - sweptSoFar));
                sweptSoFar += fullSweep;

                if (visibleSweep <= 0.1f) continue;

                boolean isSelected = (i == selectedSliceIndex);
                arcPaint.setColor(s.color);
                arcPaint.setAlpha(selectedSliceIndex == -1 || isSelected ? 255 : 85);
                arcPaint.setStrokeWidth(isSelected ? strokeW + dp(6f) : strokeW);

                float gapDeg = slices.size() > 1 && fullSweep > 4f ? 1.6f : 0f;
                canvas.drawArc(tempRect, startAngle + gapDeg / 2f,
                        Math.max(0.5f, visibleSweep - gapDeg), false, arcPaint);

                startAngle += fullSweep;
            }
            arcPaint.setAlpha(255);

            // Центральная подпись
            textPaint.setTextAlign(Paint.Align.CENTER);
            subTextPaint.setTextAlign(Paint.Align.CENTER);

            if (selectedSliceIndex >= 0 && selectedSliceIndex < slices.size()) {
                SliceData sel = slices.get(selectedSliceIndex);
                double share = (sel.spent / totalSpent) * 100.0;
                subTextPaint.setColor(sel.color);
                subTextPaint.setTextSize(sp(11f));
                canvas.drawText(trimText(sel.emoji + " " + sel.name, holeR * 1.65f, subTextPaint),
                        cx, cy - dp(12f), subTextPaint);

                textPaint.setColor(COLOR_TEXT_PRIMARY);
                textPaint.setTextSize(sp(14.5f));
                canvas.drawText(String.format(Locale.US, "%.0f KGS", sel.spent), cx, cy + dp(6f), textPaint);

                subTextPaint.setColor(COLOR_TEXT_MUTED);
                subTextPaint.setTextSize(sp(10.5f));
                canvas.drawText(String.format(Locale.US, "%.1f%% of spend", share), cx, cy + dp(22f), subTextPaint);
            } else {
                subTextPaint.setColor(COLOR_TEXT_MUTED);
                subTextPaint.setTextSize(sp(10.5f));
                canvas.drawText("TOTAL SPENT", cx, cy - dp(10f), subTextPaint);

                textPaint.setColor(COLOR_TEXT_PRIMARY);
                textPaint.setTextSize(sp(15.5f));
                canvas.drawText(String.format(Locale.US, "%.0f KGS", totalSpent), cx, cy + dp(9f), textPaint);

                subTextPaint.setColor(COLOR_TEXT_SECONDARY);
                subTextPaint.setTextSize(sp(10f));
                canvas.drawText(slices.size() + " categories", cx, cy + dp(24f), subTextPaint);
            }
        }

        // Интерактивная легенда в 2 колонки
        legendHitRects.clear();
        float legendStartY = top + dp(52f) + dp(196f);
        float colW = (innerR - innerL - dp(8f)) / 2f;

        for (int i = 0; i < slices.size(); i++) {
            SliceData s = slices.get(i);
            int col = i % 2;
            int row = i / 2;
            float lx = innerL + col * (colW + dp(8f));
            float ly = legendStartY + row * dp(26f);

            RectF hit = new RectF(lx, ly - dp(2f), lx + colW, ly + dp(22f));
            legendHitRects.add(hit);

            boolean isSelected = (i == selectedSliceIndex);
            if (isSelected) {
                barPaint.setColor(0xFF334155);
                canvas.drawRoundRect(hit, dp(6f), dp(6f), barPaint);
            }

            dotPaint.setColor(s.color);
            dotPaint.setAlpha(selectedSliceIndex == -1 || isSelected ? 255 : 100);
            canvas.drawCircle(lx + dp(8f), ly + dp(10f), dp(4.5f), dotPaint);
            dotPaint.setAlpha(255);

            double pct = totalSpent > 0 ? (s.spent / totalSpent) * 100.0 : 0.0;
            String label = String.format(Locale.US, "%s %s", s.emoji, s.name);
            String pctStr = String.format(Locale.US, "%.0f%%", pct);

            subTextPaint.setTextAlign(Paint.Align.RIGHT);
            subTextPaint.setColor(isSelected ? COLOR_TEXT_PRIMARY : COLOR_TEXT_MUTED);
            subTextPaint.setTextSize(sp(10.5f));
            float pctW = subTextPaint.measureText(pctStr);
            canvas.drawText(pctStr, lx + colW - dp(6f), ly + dp(14f), subTextPaint);

            subTextPaint.setTextAlign(Paint.Align.LEFT);
            subTextPaint.setColor(isSelected ? COLOR_TEXT_PRIMARY : COLOR_TEXT_SECONDARY);
            subTextPaint.setTextSize(sp(10.5f));
            canvas.drawText(trimText(label, colW - dp(24f) - pctW, subTextPaint),
                    lx + dp(17f), ly + dp(14f), subTextPaint);
        }

        return top + height;
    }

    private float drawUtilizationCard(Canvas canvas, float left, float top, float right) {
        float height = dp(48f) + Math.max(1, slices.size()) * dp(44f) + dp(12f);
        drawCardBackground(canvas, left, top, right, top + height);

        float innerL = left + dp(14f);
        float innerR = right - dp(14f);
        float barW = innerR - innerL;

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(COLOR_TEXT_PRIMARY);
        textPaint.setTextSize(sp(14f));
        canvas.drawText("Jar Limit Utilization", innerL, top + dp(26f), textPaint);

        float y = top + dp(46f);
        if (slices.isEmpty()) {
            subTextPaint.setTextAlign(Paint.Align.LEFT);
            subTextPaint.setColor(COLOR_TEXT_MUTED);
            subTextPaint.setTextSize(sp(12f));
            canvas.drawText("Add jars on Dashboard to track limits.", innerL, y + dp(18f), subTextPaint);
            return top + height;
        }

        for (SliceData s : slices) {
            double safeLimit = Math.max(1.0, s.limit);
            double ratio = s.spent / safeLimit;
            int pct = (int) Math.round(ratio * 100.0);

            int fillColor = ratio >= 1.0 ? COLOR_RED : (ratio >= 0.75 ? COLOR_AMBER : COLOR_GREEN);

            // Название и сумма
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setColor(COLOR_TEXT_PRIMARY);
            textPaint.setTextSize(sp(11.5f));
            canvas.drawText(trimText(s.emoji + " " + s.name, barW * 0.48f, textPaint),
                    innerL, y + dp(13f), textPaint);

            String rightLabel = String.format(Locale.US, "%.0f / %.0f KGS (%d%%)",
                    s.spent, safeLimit, pct);
            subTextPaint.setTextAlign(Paint.Align.RIGHT);
            subTextPaint.setColor(ratio >= 1.0 ? COLOR_RED : COLOR_TEXT_SECONDARY);
            subTextPaint.setTextSize(sp(10.5f));
            canvas.drawText(rightLabel, innerR, y + dp(13f), subTextPaint);

            // Дорожка
            float trackTop = y + dp(20f);
            float trackBottom = trackTop + dp(9f);
            tempRect.set(innerL, trackTop, innerR, trackBottom);
            barPaint.setColor(COLOR_TRACK);
            canvas.drawRoundRect(tempRect, dp(4.5f), dp(4.5f), barPaint);

            // Заполнение
            float clamped = (float) Math.min(1.0, ratio) * animProgress;
            if (clamped > 0.005f) {
                float fillRight = innerL + Math.max(dp(6f), barW * clamped);
                tempRect.set(innerL, trackTop, Math.min(innerR, fillRight), trackBottom);
                barPaint.setColor(fillColor);
                canvas.drawRoundRect(tempRect, dp(4.5f), dp(4.5f), barPaint);
            }

            y += dp(44f);
        }

        return top + height;
    }

    private float drawBurnRateCard(Canvas canvas, float left, float top, float right) {
        float height = dp(248f);
        drawCardBackground(canvas, left, top, right, top + height);

        float innerL = left + dp(14f);
        float innerR = right - dp(14f);

        double idealToday = totalBudget * (currentDay / (double) daysInMonth);
        double projectedEnd = (totalSpent / currentDay) * daysInMonth;
        boolean onTrack = projectedEnd <= totalBudget * 1.02;

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(COLOR_TEXT_PRIMARY);
        textPaint.setTextSize(sp(14f));
        canvas.drawText("Monthly Burn Rate", innerL, top + dp(26f), textPaint);

        subTextPaint.setTextAlign(Paint.Align.RIGHT);
        subTextPaint.setColor(onTrack ? COLOR_GREEN : COLOR_RED);
        subTextPaint.setTextSize(sp(10.5f));
        String statusText = String.format(Locale.US, "Proj: %.0f KGS %s",
                projectedEnd, onTrack ? "✓" : "⚠");
        canvas.drawText(statusText, innerR, top + dp(26f), subTextPaint);

        subTextPaint.setTextAlign(Paint.Align.LEFT);
        subTextPaint.setColor(COLOR_TEXT_MUTED);
        subTextPaint.setTextSize(sp(10f));
        String note = hasExactDailyData
                ? String.format(Locale.US, "Day %d of %d • Exact daily curve", currentDay, daysInMonth)
                : String.format(Locale.US, "Day %d of %d • Linear avg pace (no dates)", currentDay, daysInMonth);
        canvas.drawText(note, innerL, top + dp(43f), subTextPaint);

        float chartL = innerL + dp(40f);
        float chartR = innerR - dp(6f);
        float chartT = top + dp(56f);
        float chartB = top + dp(196f);
        float chartW = chartR - chartL;
        float chartH = chartB - chartT;

        double maxY = Math.max(totalBudget, Math.max(totalSpent, projectedEnd)) * 1.12;
        maxY = Math.max(100.0, maxY);

        // Горизонтальная сетка и подписи оси Y
        subTextPaint.setTextAlign(Paint.Align.RIGHT);
        subTextPaint.setColor(COLOR_TEXT_MUTED);
        subTextPaint.setTextSize(sp(9.5f));
        for (int i = 0; i <= 3; i++) {
            float frac = i / 3f;
            float gy = chartB - frac * chartH;
            canvas.drawLine(chartL, gy, chartR, gy, gridPaint);
            canvas.drawText(formatCompact(maxY * frac), chartL - dp(6f), gy + dp(3f), subTextPaint);
        }

        // Подписи оси X
        subTextPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("1", chartL, chartB + dp(14f), subTextPaint);
        subTextPaint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("D" + currentDay, chartL + chartW * ((currentDay - 1f) / Math.max(1, daysInMonth - 1)),
                chartB + dp(14f), subTextPaint);
        subTextPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(String.valueOf(daysInMonth), chartR, chartB + dp(14f), subTextPaint);

        // 1) Идеальная линейная траектория бюджета (пунктир)
        float idealEndY = (float) (chartB - (totalBudget / maxY) * chartH);
        dashedLinePaint.setColor(COLOR_TEXT_MUTED);
        canvas.drawLine(chartL, chartB, chartR, idealEndY, dashedLinePaint);

        // 2) Фактические накопленные траты до currentDay
        tempPath.reset();
        int pointsToDraw = Math.max(1, (int) Math.ceil(currentDay * animProgress));
        float lastX = chartL;
        float lastY = chartB;

        for (int d = 1; d <= currentDay; d++) {
            double cumVal;
            if (hasExactDailyData && d < cumulativeDailySpent.length) {
                cumVal = cumulativeDailySpent[d];
            } else {
                cumVal = totalSpent * (d / (double) currentDay);
            }
            float px = chartL + chartW * ((d - 1f) / Math.max(1, daysInMonth - 1));
            float py = (float) (chartB - (Math.min(maxY, cumVal) / maxY) * chartH);

            if (d == 1) {
                tempPath.moveTo(px, py);
            } else if (d <= pointsToDraw) {
                tempPath.lineTo(px, py);
            }
            if (d <= pointsToDraw) {
                lastX = px;
                lastY = py;
            }
        }

        int curveColor = totalSpent > idealToday * 1.05 ? COLOR_RED : COLOR_SKY;
        linePaint.setColor(curveColor);
        canvas.drawPath(tempPath, linePaint);

        // 3) Прогноз до конца месяца (пунктир от текущей точки)
        if (animProgress > 0.8f && currentDay < daysInMonth && totalSpent > 0) {
            float projY = (float) (chartB - (Math.min(maxY, projectedEnd) / maxY) * chartH);
            dashedLinePaint.setColor(onTrack ? COLOR_GREEN : COLOR_RED);
            canvas.drawLine(lastX, lastY, chartR, projY, dashedLinePaint);
        }

        // Маркер текущего дня
        dotPaint.setColor(curveColor);
        canvas.drawCircle(lastX, lastY, dp(4.5f), dotPaint);
        dotPaint.setColor(COLOR_BG);
        canvas.drawCircle(lastX, lastY, dp(2f), dotPaint);

        // Легенда
        drawLegendItem(canvas, innerL, top + dp(230f), curveColor, "Actual");
        drawLegendItem(canvas, innerL + dp(68f), top + dp(230f), COLOR_TEXT_MUTED, "Ideal pace");
        drawLegendItem(canvas, innerL + dp(156f), top + dp(230f), onTrack ? COLOR_GREEN : COLOR_RED, "Forecast");

        return top + height;
    }

    private float drawGoalTrajectoryCard(Canvas canvas, float left, float top, float right) {
        float height = dp(246f);
        drawCardBackground(canvas, left, top, right, top + height);

        float innerL = left + dp(14f);
        float innerR = right - dp(14f);

        // Симуляция накоплений и инфляции (те же формулы, что и в MainActivity)
        double monthlyCpi = annualCpiRate / 12.0;
        double simSaved = goalSaved;
        double simTarget = goalBaseTarget;
        int months = 0;

        List<Double> savedSeries = new ArrayList<>();
        List<Double> targetSeries = new ArrayList<>();
        savedSeries.add(simSaved);
        targetSeries.add(simTarget);

        while (simSaved < simTarget && months < 60) {
            months++;
            simTarget *= (1.0 + monthlyCpi);
            simSaved += goalEffectiveMonthly;
            savedSeries.add(simSaved);
            targetSeries.add(simTarget);
        }

        boolean reached = goalSaved >= goalBaseTarget;

        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setColor(COLOR_TEXT_PRIMARY);
        textPaint.setTextSize(sp(14f));
        canvas.drawText(trimText("🎯 " + goalName + " (CPI)", (innerR - innerL) * 0.65f, textPaint),
                innerL, top + dp(26f), textPaint);

        String etaLabel;
        if (reached) {
            etaLabel = "Reached 🎉";
        } else {
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.MONTH, months);
            etaLabel = new SimpleDateFormat("MMM yyyy", Locale.US).format(cal.getTime())
                    + " (~" + months + "m)";
        }
        subTextPaint.setTextAlign(Paint.Align.RIGHT);
        subTextPaint.setColor(COLOR_GREEN);
        subTextPaint.setTextSize(sp(10.5f));
        canvas.drawText(etaLabel, innerR, top + dp(26f), subTextPaint);

        subTextPaint.setTextAlign(Paint.Align.LEFT);
        subTextPaint.setColor(COLOR_TEXT_MUTED);
        subTextPaint.setTextSize(sp(10f));
        canvas.drawText(String.format(Locale.US, "Pace: %.0f KGS/mo • CPI: %.1f%%/yr • Adj. target: %.0f KGS",
                        goalEffectiveMonthly, annualCpiRate * 100.0, simTarget),
                innerL, top + dp(43f), subTextPaint);

        float chartL = innerL + dp(40f);
        float chartR = innerR - dp(6f);
        float chartT = top + dp(56f);
        float chartB = top + dp(194f);
        float chartW = chartR - chartL;
        float chartH = chartB - chartT;

        double maxY = Math.max(simSaved, simTarget) * 1.15;
        maxY = Math.max(100.0, maxY);

        subTextPaint.setTextAlign(Paint.Align.RIGHT);
        subTextPaint.setColor(COLOR_TEXT_MUTED);
        subTextPaint.setTextSize(sp(9.5f));
        for (int i = 0; i <= 3; i++) {
            float frac = i / 3f;
            float gy = chartB - frac * chartH;
            canvas.drawLine(chartL, gy, chartR, gy, gridPaint);
            canvas.drawText(formatCompact(maxY * frac), chartL - dp(6f), gy + dp(3f), subTextPaint);
        }

        int totalSteps = Math.max(1, savedSeries.size() - 1);
        subTextPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("Now", chartL, chartB + dp(14f), subTextPaint);
        subTextPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(reached ? "Done" : ("+" + months + " mo"), chartR, chartB + dp(14f), subTextPaint);

        if (savedSeries.size() == 1) {
            // Цель уже достигнута
            float targetY = (float) (chartB - (goalSaved / maxY) * chartH);
            linePaint.setColor(COLOR_GREEN);
            canvas.drawLine(chartL, targetY, chartR, targetY, linePaint);
            dotPaint.setColor(COLOR_GREEN);
            canvas.drawCircle(chartR, targetY, dp(5.5f), dotPaint);
        } else {
            int maxIdx = Math.max(1, (int) Math.ceil(totalSteps * animProgress));

            // 1) Целевая цена с учётом CPI (пунктир)
            tempPath.reset();
            for (int i = 0; i <= Math.min(maxIdx, totalSteps); i++) {
                float px = chartL + chartW * (i / (float) totalSteps);
                float py = (float) (chartB - (targetSeries.get(i) / maxY) * chartH);
                if (i == 0) tempPath.moveTo(px, py);
                else tempPath.lineTo(px, py);
            }
            dashedLinePaint.setColor(COLOR_AMBER);
            canvas.drawPath(tempPath, dashedLinePaint);

            // 2) Рост накоплений
            tempPath.reset();
            float endX = chartL;
            float endY = chartB;
            for (int i = 0; i <= Math.min(maxIdx, totalSteps); i++) {
                float px = chartL + chartW * (i / (float) totalSteps);
                float py = (float) (chartB - (savedSeries.get(i) / maxY) * chartH);
                if (i == 0) tempPath.moveTo(px, py);
                else tempPath.lineTo(px, py);
                endX = px;
                endY = py;
            }
            linePaint.setColor(COLOR_GREEN);
            canvas.drawPath(tempPath, linePaint);

            // Точка достижения цели
            dotPaint.setColor(COLOR_GREEN);
            canvas.drawCircle(endX, endY, dp(4.8f), dotPaint);
            dotPaint.setColor(COLOR_BG);
            canvas.drawCircle(endX, endY, dp(2f), dotPaint);
        }

        drawLegendItem(canvas, innerL, top + dp(228f), COLOR_GREEN, "Savings path");
        drawLegendItem(canvas, innerL + dp(104f), top + dp(228f), COLOR_AMBER, "Price + CPI");

        return top + height;
    }

    private void drawLegendItem(Canvas canvas, float x, float baselineY, int color, String label) {
        dotPaint.setColor(color);
        canvas.drawCircle(x + dp(4f), baselineY - dp(3.5f), dp(3.5f), dotPaint);

        subTextPaint.setTextAlign(Paint.Align.LEFT);
        subTextPaint.setColor(COLOR_TEXT_SECONDARY);
        subTextPaint.setTextSize(sp(10.5f));
        canvas.drawText(label, x + dp(12f), baselineY, subTextPaint);
    }

    private void drawCardBackground(Canvas canvas, float left, float top, float right, float bottom) {
        tempRect.set(left, top, right, bottom);
        canvas.drawRoundRect(tempRect, dp(16f), dp(16f), cardPaint);
        canvas.drawRoundRect(tempRect, dp(16f), dp(16f), borderPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (slices.isEmpty()) return super.onTouchEvent(event);

        float x = event.getX();
        float y = event.getY();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchDownX = x;
                touchDownY = y;
                possibleTap = isInsideDonutArea(x, y) || findLegendIndex(x, y) >= 0;
                return possibleTap || super.onTouchEvent(event);

            case MotionEvent.ACTION_MOVE:
                if (possibleTap && Math.hypot(x - touchDownX, y - touchDownY) > touchSlop) {
                    possibleTap = false;
                }
                return possibleTap;

            case MotionEvent.ACTION_UP:
                if (possibleTap) {
                    possibleTap = false;
                    int hitLegend = findLegendIndex(x, y);
                    int hitSlice = hitLegend >= 0 ? hitLegend : findDonutSliceIndex(x, y);
                    if (hitSlice >= 0) {
                        selectedSliceIndex = (selectedSliceIndex == hitSlice) ? -1 : hitSlice;
                        invalidate();
                        performClick();
                        return true;
                    } else if (selectedSliceIndex != -1) {
                        selectedSliceIndex = -1;
                        invalidate();
                        performClick();
                        return true;
                    }
                }
                return super.onTouchEvent(event);

            case MotionEvent.ACTION_CANCEL:
                possibleTap = false;
                return super.onTouchEvent(event);

            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private boolean isInsideDonutArea(float x, float y) {
        float dist = (float) Math.hypot(x - donutCx, y - donutCy);
        return dist <= donutOuterR + dp(14f);
    }

    private int findLegendIndex(float x, float y) {
        for (int i = 0; i < legendHitRects.size(); i++) {
            if (legendHitRects.get(i).contains(x, y)) return i;
        }
        return -1;
    }

    private int findDonutSliceIndex(float x, float y) {
        if (totalSpent <= 0.01) return -1;
        float dist = (float) Math.hypot(x - donutCx, y - donutCy);
        if (dist < donutInnerR - dp(12f) || dist > donutOuterR + dp(14f)) return -1;

        double angleDeg = Math.toDegrees(Math.atan2(y - donutCy, x - donutCx));
        angleDeg = (angleDeg + 90.0 + 360.0) % 360.0;

        double cumulative = 0.0;
        for (int i = 0; i < slices.size(); i++) {
            SliceData s = slices.get(i);
            if (s.spent <= 0) continue;
            double sweep = (s.spent / totalSpent) * 360.0;
            if (angleDeg >= cumulative && angleDeg <= cumulative + sweep) {
                return i;
            }
            cumulative += sweep;
        }
        return -1;
    }

    private String formatCompact(double value) {
        if (value >= 1000.0) {
            return String.format(Locale.US, "%.0fk", value / 1000.0);
        }
        return String.format(Locale.US, "%.0f", value);
    }

    private String trimText(String text, float maxWidth, Paint paint) {
        if (text == null) return "";
        if (paint.measureText(text) <= maxWidth) return text;
        String ellipsis = "…";
        int len = text.length();
        while (len > 1 && paint.measureText(text.substring(0, len) + ellipsis) > maxWidth) {
            len--;
        }
        return text.substring(0, len) + ellipsis;
    }

    private float dp(float v) {
        return v * density;
    }

    private float sp(float v) {
        return v * getResources().getDisplayMetrics().scaledDensity;
    }
}