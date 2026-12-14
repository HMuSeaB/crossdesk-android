package cn.crossdesk.mobile;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Touch ownership continues outside the original key bounds. */
@SuppressLint("ViewConstructor")
final class VirtualMouseBar extends LinearLayout {
<<<<<<< local-pro
    static final int MODE_EXPANDED = 0, MODE_THUMB_SPLIT = 1, MODE_MINI = 2;
    static final int WIDTH_DP = 138, HEIGHT_DP = 136, MINI_DP = 40;
    final FrameLayout dragHandle;
    final View miniOrb;
    private final LinearLayout expandedPanel;
    private final RemoteMouseInput input;
    private final MobileUi ui;
    private final TextView[] keys = new TextView[3];
    private final ScrollInertiaHelper wheelInertia;
=======
    static final int WIDTH_DP = 140, HEIGHT_DP = 68, PINNED_HEIGHT_DP = 48;
    static final int PINNED_CURSOR_EXTENT_DP = 16;
    private static final int FILL_ALPHA = Math.round(255 * .55f);
    private static final int ACTIVE_ALPHA = Math.round(255 * .85f);
    final FrameLayout dragHandle;
    final int pointerLift;
    private final RemoteMouseInput input;
    private final MobileUi ui;
    private final TextView[] keys = new TextView[3];
    private final int ink;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path[] faces = {new Path(), new Path(), new Path()};
    private int gripPointer = MotionEvent.INVALID_POINTER_ID;
>>>>>>> upstream-new (v1.7.11-20261214)
    private int generation;
    private int mode = MODE_EXPANDED;
    Runnable onLayoutModeChanged;

    VirtualMouseBar(MobileUi ui, RemoteMouseInput input) {
        super(ui.context); this.ui = ui; this.input = input;
        wheelInertia = new ScrollInertiaHelper(getResources().getDisplayMetrics().density, 10f,
                input::scroll, delta -> {
                    if (keys[1] instanceof WheelKey) ((WheelKey) keys[1]).advance(delta);
                });
        setOrientation(VERTICAL);
<<<<<<< local-pro
        setClipChildren(false);
        setClipToPadding(false);
        setMotionEventSplittingEnabled(true);

        expandedPanel = ui.row();
        expandedPanel.setGravity(Gravity.TOP);
        expandedPanel.setClipChildren(false);
        expandedPanel.setClipToPadding(false);
        expandedPanel.setMotionEventSplittingEnabled(true);

        FrameLayout mouseBody = new FrameLayout(ui.context);
        GradientDrawable bodyBg = ui.background(0xE8E4ECFA, 34);
        bodyBg.setStroke(ui.dp(1.5f), 0xCC5A6578);
        mouseBody.setBackground(bodyBg);
        mouseBody.setClipToOutline(true);
        mouseBody.setElevation(ui.dp(6));

        LinearLayout topKeys = ui.row();
        topKeys.setMotionEventSplittingEnabled(true);
=======
        ink = ui.dark ? Color.WHITE : 0xFF303640;
        setWillNotDraw(false);
        setMotionEventSplittingEnabled(true);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC));
        dragHandle = new FrameLayout(ui.context) {
            @Override public boolean dispatchTouchEvent(MotionEvent event) {
                boolean handled = super.dispatchTouchEvent(event);
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN && handled) {
                    gripPointer = event.getPointerId(0);
                    VirtualMouseBar.this.invalidate();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL ||
                        (action == MotionEvent.ACTION_POINTER_UP && event.getPointerId(event.getActionIndex()) == gripPointer)) {
                    gripPointer = MotionEvent.INVALID_POINTER_ID;
                    VirtualMouseBar.this.invalidate();
                }
                return handled;
            }
        };
        dragHandle.setContentDescription(L10n.tr("拖动虚拟鼠标"));
        View grip = new View(ui.context);
        grip.setBackground(ui.background(ink, 2));
        dragHandle.addView(grip, new FrameLayout.LayoutParams(ui.dp(28), ui.dp(3), Gravity.CENTER));
        addView(dragHandle, new LayoutParams(LayoutParams.MATCH_PARENT, ui.dp(20)));
        LinearLayout row = ui.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        row.setMotionEventSplittingEnabled(true);
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, ui.dp(PINNED_HEIGHT_DP)));
>>>>>>> upstream-new (v1.7.11-20261214)
        keys[0] = key(L10n.tr("鼠标左键，按住并拖动，松开结束拖拽"), 0);
        keys[2] = key(L10n.tr("鼠标右键，按住并拖动，松开结束拖拽"), 2);
        topKeys.addView(keys[0], new LayoutParams(0, ui.dp(68), 1));
        topKeys.addView(keys[2], new LayoutParams(0, ui.dp(68), 1));
        mouseBody.addView(topKeys, new FrameLayout.LayoutParams(ui.dp(104), ui.dp(68), Gravity.TOP));

        dragHandle = new FrameLayout(ui.context);
        dragHandle.setContentDescription(L10n.tr("拖动虚拟鼠标并移动指针"));
        mouseBody.addView(dragHandle, new FrameLayout.LayoutParams(ui.dp(104), ui.dp(68), Gravity.BOTTOM));

        View hLine = new View(ui.context);
        hLine.setBackgroundColor(0xCC5A6578);
        FrameLayout.LayoutParams hLp = new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, Math.max(2, ui.dp(1.2f)), Gravity.TOP);
        hLp.topMargin = ui.dp(68);
        mouseBody.addView(hLine, hLp);

        View vLine = new View(ui.context);
        vLine.setBackgroundColor(0xCC5A6578);
        mouseBody.addView(vLine, new FrameLayout.LayoutParams(Math.max(2, ui.dp(1.2f)), ui.dp(68), Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        LinearLayout wheelBox = new LinearLayout(ui.context);
        wheelBox.setOrientation(VERTICAL);
        wheelBox.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable wheelBg = ui.background(0xF5F4F7FC, 12);
        wheelBg.setStroke(ui.dp(1.2f), 0xCC5A6578);
        wheelBox.setBackground(wheelBg);
        wheelBox.setClipToOutline(true);

        TextView upArrow = ui.text("▲", 8, true);
        upArrow.setTextColor(0xCC4A5568);
        upArrow.setGravity(Gravity.CENTER);
        upArrow.setClickable(true);
        upArrow.setOnClickListener(v -> {
            if (keys[1] instanceof WheelKey) ((WheelKey) keys[1]).advance(-ui.dp(10));
            input.scroll(1);
        });
        wheelBox.addView(upArrow, new LayoutParams(LayoutParams.MATCH_PARENT, ui.dp(14)));

        keys[1] = key(L10n.tr("鼠标滚轮，上下滑动，可滑出按键范围"), 1);
        wheelBox.addView(keys[1], new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));

        TextView downArrow = ui.text("▼", 8, true);
        downArrow.setTextColor(0xCC4A5568);
        downArrow.setGravity(Gravity.CENTER);
        downArrow.setClickable(true);
        downArrow.setOnClickListener(v -> {
            if (keys[1] instanceof WheelKey) ((WheelKey) keys[1]).advance(ui.dp(10));
            input.scroll(-1);
        });
        wheelBox.addView(downArrow, new LayoutParams(LayoutParams.MATCH_PARENT, ui.dp(14)));

        FrameLayout.LayoutParams wheelLp = new FrameLayout.LayoutParams(ui.dp(24), ui.dp(54), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        wheelLp.topMargin = ui.dp(8);
        mouseBody.addView(wheelBox, wheelLp);

        TextView dragBadge = ui.text("=", 13, true);
        dragBadge.setTextColor(0xCC4A5568);
        dragBadge.setGravity(Gravity.CENTER);
        GradientDrawable badgeBg = ui.background(0xF5F4F7FC, 7);
        badgeBg.setStroke(ui.dp(1.2f), 0xCC5A6578);
        dragBadge.setBackground(badgeBg);
        dragBadge.setClickable(false);
        dragBadge.setFocusable(false);
        FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        badgeLp.topMargin = ui.dp(64);
        mouseBody.addView(dragBadge, badgeLp);

        expandedPanel.addView(mouseBody, new LayoutParams(ui.dp(104), ui.dp(136)));

        LinearLayout sideActions = ui.column();
        sideActions.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView collapseBtn = ui.text("×", 14, true);
        collapseBtn.setTextColor(Color.WHITE);
        collapseBtn.setGravity(Gravity.CENTER);
        collapseBtn.setContentDescription(L10n.tr("收起为迷你鼠标"));
        GradientDrawable closeBg = ui.background(0xCC2C2C32, 14);
        closeBg.setStroke(ui.dp(1f), 0x80FFFFFF);
        collapseBtn.setBackground(closeBg);
        collapseBtn.setElevation(ui.dp(4));
        collapseBtn.setOnClickListener(v -> setMode(MODE_MINI));
        sideActions.addView(collapseBtn, new LayoutParams(ui.dp(28), ui.dp(28)));

        LayoutParams sideLp = new LayoutParams(ui.dp(28), LayoutParams.WRAP_CONTENT);
        sideLp.leftMargin = ui.dp(6);
        sideLp.topMargin = ui.dp(14);
        expandedPanel.addView(sideActions, sideLp);

        addView(expandedPanel, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        miniOrb = new MiniMouseOrb(ui);
        miniOrb.setVisibility(GONE);
        miniOrb.setContentDescription(L10n.tr("展开虚拟鼠标"));
        addView(miniOrb, new LayoutParams(ui.dp(MINI_DP), ui.dp(MINI_DP)));

        input.didCancel = this::resetTouches;
        setContentDescription(L10n.tr("虚拟鼠标"));
    }

<<<<<<< local-pro
    void setDragActive(boolean active) {
        dragHandle.setBackgroundColor(active ? 0xE685B8FF : Color.TRANSPARENT);
    }

    int mode() { return mode; }
    boolean isCollapsed() { return mode == MODE_MINI; }
    boolean isThumbSplit() { return mode == MODE_THUMB_SPLIT; }
    int currentWidthDp() { return mode == MODE_EXPANDED ? WIDTH_DP : MINI_DP; }
    int currentHeightDp() { return mode == MODE_EXPANDED ? HEIGHT_DP : MINI_DP; }
    RemoteMouseInput mouseInput() { return input; }

    void setMode(int value) {
        setMode(value, true);
    }

    void setMode(int value, boolean notify) {
        int normalized = Math.max(MODE_EXPANDED, Math.min(MODE_MINI, value));
        if (mode == normalized) return;
        cancelInput();
        mode = normalized;
        expandedPanel.setVisibility(normalized == MODE_EXPANDED ? VISIBLE : GONE);
        miniOrb.setVisibility(normalized == MODE_EXPANDED ? GONE : VISIBLE);
        if (notify && onLayoutModeChanged != null) onLayoutModeChanged.run();
    }

    void setCollapsed(boolean value) {
        setMode(value ? MODE_MINI : MODE_EXPANDED);
=======
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        Rect bounds = new Rect();
        RectF face = new RectF();
        for (int i = 0; i < keys.length; i++) {
            keys[i].getDrawingRect(bounds);
            offsetDescendantRectToMyCoords(keys[i], bounds);
            // Only the visible face narrows. All three targets stay 44 × 44 dp.
            face.set(bounds);
            face.inset(ui.dp(i == 1 ? 13 : 1), ui.dp(i == 1 ? 7 : 2));
            float left = ui.dp(i == 0 ? 14 : 6), right = ui.dp(i == 2 ? 14 : 6);
            faces[i].rewind();
            faces[i].addRoundRect(face, new float[]{left, left, right, right, right, right, left, left}, Path.Direction.CW);
        }
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int panelAlpha = gripPointer == MotionEvent.INVALID_POINTER_ID ? FILL_ALPHA : ACTIVE_ALPHA;
        // Isolate SRC so each face replaces the panel fill without erasing the video.
        int layer = canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(ui.surface);
        paint.setAlpha(panelAlpha);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), ui.dp(18), ui.dp(18), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ui.dp(.5f));
        paint.setColor(ui.dark ? ui.line : 0xFFD4DAE2);
        paint.setAlpha(panelAlpha);
        float inset = paint.getStrokeWidth() / 2f, radius = ui.dp(18) - inset;
        canvas.drawRoundRect(inset, inset, getWidth() - inset, getHeight() - inset, radius, radius, paint);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < keys.length; i++) {
            boolean pressed = keys[i].isPressed();
            if (i == 1 && !pressed) continue;
            paint.setColor(pressed ? ui.primaryFill : ui.dark ? 0xFF727272 : 0xFFC2C2C2);
            paint.setAlpha(pressed ? ACTIVE_ALPHA : panelAlpha);
            canvas.drawPath(faces[i], paint);
        }
        canvas.restoreToCount(layer);
    }

    void setPinned(boolean pinned) {
        if (pinned) gripPointer = MotionEvent.INVALID_POINTER_ID;
        dragHandle.setVisibility(pinned ? GONE : VISIBLE);
        android.view.ViewGroup.LayoutParams params = getLayoutParams();
        int height = ui.dp(pinned ? PINNED_HEIGHT_DP : HEIGHT_DP);
        if (params != null && params.height != height) {
            params.height = height;
            setLayoutParams(params);
        }
>>>>>>> upstream-new (v1.7.11-20261214)
    }

    @SuppressLint("ClickableViewAccessibility") // Touch sends real down/up; performClick serves accessibility only.
    private TextView key(String description, int index) {
        TextView key = index == 1 ? new WheelKey(ui) : new TextView(ui.context);
        key.setGravity(android.view.Gravity.CENTER);
        key.setContentDescription(description);
        key.setClickable(true); key.setFocusable(true);
        key.setTextColor(ink);
        key.setOnClickListener(v -> {
            if (index == 1) { ((WheelKey)key).advance(ui.dp(10)); input.scroll(-1); }
            else { input.virtualButton(index == 0, true); input.virtualButton(index == 0, false); }
        });
        if (index == 1) {
            key.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setScrollable(true);
                    info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
                    info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
                }
                @Override public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
                    if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
                        int direction = action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? -1 : 1;
                        ((WheelKey)key).advance(-direction * ui.dp(10));
                        input.scroll(direction); return true;
                    }
                    return super.performAccessibilityAction(host, action, args);
                }
            });
        }
        key.setOnTouchListener(new View.OnTouchListener() {
            int pointer = -1, startedGeneration;
            float lastX, lastY, remainder;
            @Override public boolean onTouch(View v, MotionEvent event) {
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    pointer = event.getPointerId(0); startedGeneration = generation;
                    lastX = event.getRawX(); lastY = event.getRawY(); remainder = 0;
                    highlight(key, true);
                    if (index != 1) input.virtualButton(index == 0, true);
                    else wheelInertia.begin(event.getRawY(), event.getEventTime());
                    return true;
                }
                if (startedGeneration != generation || pointer == -1) return true;
                if (action == MotionEvent.ACTION_MOVE) {
                    int p = event.findPointerIndex(pointer);
                    if (p < 0) return true;
                    // Use screen coordinates even if another finger moves the bar.
                    float x = event.getRawX() + (event.getX(p) - event.getX());
                    float y = event.getRawY() + (event.getY(p) - event.getY());
                    float dx = x - lastX, dy = y - lastY;
                    lastX = x; lastY = y;
                    if (index != 1) { input.drag(dx, dy); return true; }
                    wheelInertia.track(y, event.getEventTime());
                    ((WheelKey)key).advance(dy);
                    remainder += dy;
                    float step = ui.dp(10);
                    int ticks = (int)(remainder / step);
                    // Positive protocol wheel values scroll up; finger-down scrolls down.
                    for (int i = 0; i < Math.min(Math.abs(ticks), 32); i++) input.scroll(ticks > 0 ? -1 : 1);
                    remainder -= ticks * step;
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL ||
                    (action == MotionEvent.ACTION_POINTER_UP && event.getPointerId(event.getActionIndex()) == pointer)) {
                    if (index != 1) input.virtualButton(index == 0, false);
<<<<<<< local-pro
                    else if (action == MotionEvent.ACTION_CANCEL) wheelInertia.stop();
                    else wheelInertia.fling(-1);
                    pointer = -1; remainder = 0; highlight(key, index, false);
=======
                    pointer = -1; remainder = 0; highlight(key, false);
>>>>>>> upstream-new (v1.7.11-20261214)
                }
                return true;
            }
        });
        return key;
    }
    private void highlight(TextView key, boolean pressed) {
        key.setPressed(pressed);
<<<<<<< local-pro
        if (index == 1) {
            key.setTextColor(pressed ? MobileUi.BLUE : 0xCC4A5568);
            key.setBackgroundColor(pressed ? 0x263A8BFF : Color.TRANSPARENT);
            return;
        }
        key.setBackgroundColor(pressed ? 0xE67EB0FF : Color.TRANSPARENT);
=======
        key.setTextColor(pressed ? Color.WHITE : ink);
        invalidate();
>>>>>>> upstream-new (v1.7.11-20261214)
    }
    void cancelInput() {
        wheelInertia.stop();
        setDragActive(false);
        input.releaseAll();
    }
    void resetTouches() {
        generation++;
<<<<<<< local-pro
        wheelInertia.stop();
        setDragActive(false);
        for (int i=0;i<keys.length;i++) if (keys[i] != null) highlight(keys[i], i, false);
=======
        gripPointer = MotionEvent.INVALID_POINTER_ID;
        for (TextView key : keys) if (key != null) highlight(key, false);
>>>>>>> upstream-new (v1.7.11-20261214)
    }
    /** Compact floating mouse icon shown when collapsed. */
    private static final class MiniMouseOrb extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        MiniMouseOrb(MobileUi ui) {
            super(ui.context);
            density = getResources().getDisplayMetrics().density;
            GradientDrawable bg = ui.background(0xE61A1A1E, 20);
            bg.setStroke(ui.dp(1f), 0x80FFFFFF);
            setBackground(bg);
            setElevation(ui.dp(6));
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float w = 13 * density, h = 19 * density;
            RectF body = new RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.6f * density);
            paint.setColor(Color.WHITE);
            canvas.drawRoundRect(body, w / 2f, w / 2f, paint);
            canvas.drawLine(cx, body.top + 3.2f * density, cx, body.top + 7.5f * density, paint);
        }
    }
    /** Flat, uniformly colored treads follow the finger, wrapping every 5 dp. */
    static final class WheelKey extends TextView {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final float density;
        private float phase = 2;
        WheelKey(MobileUi ui) {
            super(ui.context); density = getResources().getDisplayMetrics().density;
            clip.addRoundRect(new RectF(0,0,12,24),2,2,Path.Direction.CW);
        }
        void advance(float distance) {
            phase = (phase + distance / density * .65f) % 5;
            invalidate();
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.translate((getWidth()-12*density)/2f, (getHeight()-24*density)/2f);
            canvas.scale(density,density);
            canvas.clipPath(clip);
            paint.setColor(getCurrentTextColor());
            for (int i=-1;i<=6;i++) {
                float y=i*5+phase;
                canvas.drawRect(0,y,12,y+1.5f,paint);
            }
            canvas.restore();
        }
    }
    @Override protected void onDetachedFromWindow() { cancelInput(); super.onDetachedFromWindow(); }
    @Override public void onWindowFocusChanged(boolean focused) { super.onWindowFocusChanged(focused); if (!focused) cancelInput(); }
}
