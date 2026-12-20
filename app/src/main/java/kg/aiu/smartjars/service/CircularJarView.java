package kg.aiu.smartjars.service;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.Locale;

public class CircularJarView extends View {

    private Paint bgRingPaint;
    private Paint progressRingPaint;
    private Paint iconPaint;
    private Paint titlePaint;
    private Paint amountPaint;
    private final RectF oval = new RectF();

    private String icon = "🍔";
    private String title = "Food";
    private double allocated = 20000;
    private double remaining = 20000;
    private int startColor = 0xFF4ADE80;
    private int endColor = 0xFF38BDF8;

    public CircularJarView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        bgRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgRingPaint.setStyle(Paint.Style.STROKE);
        bgRingPaint.setStrokeWidth(14f);
        bgRingPaint.setColor(0xFF262A34);

        progressRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        progressRingPaint.setStyle(Paint.Style.STROKE);
        progressRingPaint.setStrokeWidth(14f);
        progressRingPaint.setStrokeCap(Paint.Cap.ROUND);

        iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        iconPaint.setTextAlign(Paint.Align.CENTER);
        iconPaint.setTextSize(54f);
        iconPaint.setColor(Color.WHITE);

        titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setTextAlign(Paint.Align.CENTER);
        titlePaint.setTextSize(30f);
        titlePaint.setColor(0xFFE5E7EB);
        titlePaint.setFakeBoldText(true);

        amountPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        amountPaint.setTextAlign(Paint.Align.CENTER);
        amountPaint.setTextSize(26f);
        amountPaint.setColor(0xFF9CA3AF);
    }

    public void setJarData(String icon, String title, double allocated, double spent, int startColor, int endColor) {
        this.icon = icon;
        this.title = title;
        this.allocated = allocated;
        this.remaining = Math.max(0, allocated - spent);
        this.startColor = startColor;
        this.endColor = endColor;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float width = getWidth();
        float centerX = width / 2f;
        float radius = Math.min(width * 0.34f, 105f);
        float centerY = radius + 24f;

        oval.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius);

        canvas.drawCircle(centerX, centerY, radius, bgRingPaint);

        float ratio = allocated > 0 ? (float) (remaining / allocated) : 0f;
        float sweepAngle = 360f * ratio;

        if (sweepAngle > 0) {
            SweepGradient gradient = new SweepGradient(centerX, centerY,
                    new int[]{startColor, endColor, startColor}, null);
            progressRingPaint.setShader(gradient);
            canvas.drawArc(oval, -90f, sweepAngle, false, progressRingPaint);
        }

        canvas.drawText(icon, centerX, centerY + 18f, iconPaint);

        float textStartY = centerY + radius + 42f;
        canvas.drawText(title, centerX, textStartY, titlePaint);
        String remText = String.format(Locale.US, "%.0f / %.0f", remaining, allocated);
        canvas.drawText(remText, centerX, textStartY + 34f, amountPaint);
    }
}