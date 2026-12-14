package ru.labhistory.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import ru.labhistory.app.R;
import ru.labhistory.app.data.IndicatorMeasurement;
import ru.labhistory.app.parser.ReferenceRangeEvaluator;

public class HistoryChartView extends View {
    interface OnPointSelectedListener {
        void onPointsSelected(List<IndicatorMeasurement> measurements);
    }

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outOfRangePointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<PointValue> points = new ArrayList<>();
    private final GestureDetector gestures;
    private OnPointSelectedListener pointListener;
    private PointValue tappedPoint;
    private boolean pointsLaidOut;
    private final DecimalFormat valueFormat = new DecimalFormat("0.###");
    private final SimpleDateFormat dateFormat = new SimpleDateFormat(
            "dd.MM.yy",
            Locale.forLanguageTag("ru-RU")
    );

    public HistoryChartView(Context context) {
        this(context, null);
    }

    public HistoryChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent event) {
                tappedPoint = findNearestPoint(event.getX(), event.getY());
                return tappedPoint != null && performClick();
            }
        });
        gridPaint.setColor(ContextCompat.getColor(context, R.color.chart_grid));
        gridPaint.setStrokeWidth(dp(1));
        linePaint.setColor(ContextCompat.getColor(context, R.color.primary));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(dp(3));
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        pointPaint.setColor(ContextCompat.getColor(context, R.color.accent));
        pointPaint.setStyle(Paint.Style.FILL);
        outOfRangePointPaint.setColor(ContextCompat.getColor(context, R.color.danger));
        outOfRangePointPaint.setStyle(Paint.Style.FILL);
        textPaint.setColor(ContextCompat.getColor(context, R.color.text_secondary));
        textPaint.setTextSize(sp(11));
    }

    public void setMeasurements(List<IndicatorMeasurement> measurements) {
        pointsLaidOut = false;
        points.clear();
        int outOfRangeCount = 0;
        if (measurements != null) {
            for (IndicatorMeasurement measurement : measurements) {
                try {
                    ReferenceRangeEvaluator.Status status = ReferenceRangeEvaluator.evaluate(
                            measurement.numericValue,
                            measurement.referenceLow,
                            measurement.referenceHigh
                    );
                    boolean outOfRange = status == ReferenceRangeEvaluator.Status.BELOW
                            || status == ReferenceRangeEvaluator.Status.ABOVE;
                    double value = Double.parseDouble(measurement.numericValue);
                    if (!Double.isFinite(value)) {
                        continue;
                    }
                    points.add(new PointValue(measurement, value, outOfRange));
                    if (outOfRange) {
                        outOfRangeCount++;
                    }
                } catch (Exception ignored) {
                    // Non-numeric rows are intentionally omitted from the chart.
                }
            }
        }
        setContentDescription(getContext().getString(
                R.string.chart_accessibility_summary, points.size(), outOfRangeCount));
        updateInteractivity();
        invalidate();
    }

    void setOnPointSelectedListener(OnPointSelectedListener listener) {
        pointListener = listener;
        updateInteractivity();
    }

    private void updateInteractivity() {
        boolean interactive = pointListener != null && !points.isEmpty();
        setClickable(interactive);
        setFocusable(interactive);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isClickable()) {
            return super.onTouchEvent(event);
        }
        gestures.onTouchEvent(event);
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        PointValue selected = tappedPoint;
        tappedPoint = null;
        if (pointListener == null || points.isEmpty()) {
            return false;
        }
        List<IndicatorMeasurement> matches = new ArrayList<>();
        for (PointValue point : points) {
            // Accessibility and keyboard clicks have no touch coordinate.
            if (selected == null || (point.x == selected.x && point.y == selected.y)) {
                matches.add(point.measurement);
            }
        }
        pointListener.onPointsSelected(matches);
        return true;
    }

    private PointValue findNearestPoint(float x, float y) {
        if (!pointsLaidOut) {
            return null;
        }
        float radius = dp(24);
        float closestDistance = radius * radius;
        PointValue closest = null;
        for (PointValue point : points) {
            float dx = x - point.x;
            float dy = y - point.y;
            float distance = dx * dx + dy * dy;
            if (distance <= closestDistance) {
                closest = point;
                closestDistance = distance;
            }
        }
        return closest;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        pointsLaidOut = false;
        if (points.isEmpty()) {
            return;
        }

        float left = dp(58);
        float right = getWidth() - dp(16);
        float top = dp(22);
        float bottom = getHeight() - dp(42);
        if (right <= left || bottom <= top) {
            return;
        }

        double minValue = points.get(0).value;
        double maxValue = points.get(0).value;
        long minDate = points.get(0).date;
        long maxDate = points.get(points.size() - 1).date;
        for (PointValue point : points) {
            minValue = Math.min(minValue, point.value);
            maxValue = Math.max(maxValue, point.value);
            minDate = Math.min(minDate, point.date);
            maxDate = Math.max(maxDate, point.date);
        }

        double valuePadding = maxValue == minValue
                ? Math.max(Math.abs(maxValue) * 0.1, 1.0)
                : (maxValue - minValue) * 0.12;
        double graphMin = minValue - valuePadding;
        double graphMax = maxValue + valuePadding;

        for (int step = 0; step <= 4; step++) {
            float y = top + (bottom - top) * step / 4f;
            canvas.drawLine(left, y, right, y, gridPaint);
            double labelValue = graphMax - (graphMax - graphMin) * step / 4d;
            canvas.drawText(valueFormat.format(labelValue), dp(4), y + sp(4), textPaint);
        }

        Path path = new Path();
        for (int index = 0; index < points.size(); index++) {
            PointValue point = points.get(index);
            float x;
            if (maxDate == minDate) {
                x = points.size() == 1
                        ? (left + right) / 2f
                        : left + (right - left) * index / (points.size() - 1f);
            } else {
                x = left + (right - left) * (point.date - minDate) / (float) (maxDate - minDate);
            }
            float y = (float) (bottom - (bottom - top)
                    * (point.value - graphMin) / (graphMax - graphMin));
            point.x = x;
            point.y = y;
            if (index == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        canvas.drawPath(path, linePaint);

        for (PointValue point : points) {
            canvas.drawCircle(
                    point.x,
                    point.y,
                    dp(5),
                    point.outOfRange ? outOfRangePointPaint : pointPaint
            );
        }
        pointsLaidOut = true;

        String firstDate = dateFormat.format(new Date(minDate));
        String lastDate = dateFormat.format(new Date(maxDate));
        canvas.drawText(firstDate, left, getHeight() - dp(14), textPaint);
        if (maxDate != minDate) {
            float width = textPaint.measureText(lastDate);
            canvas.drawText(lastDate, right - width, getHeight() - dp(14), textPaint);
        }
    }

    private float dp(int value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private float sp(int value) {
        return value * getResources().getDisplayMetrics().scaledDensity;
    }

    private static final class PointValue {
        final IndicatorMeasurement measurement;
        final long date;
        final double value;
        final boolean outOfRange;
        float x;
        float y;

        PointValue(IndicatorMeasurement measurement, double value, boolean outOfRange) {
            this.measurement = measurement;
            this.date = measurement.analysisDate;
            this.value = value;
            this.outOfRange = outOfRange;
        }
    }
}
