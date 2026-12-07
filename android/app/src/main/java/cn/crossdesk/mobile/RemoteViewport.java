package cn.crossdesk.mobile;

/** Geometry shared by the video Surface, cursor and remote pointer input. */
final class RemoteViewport {
    private static final float MAXIMUM_SCALE = 10;
    private static final float MINIMUM_VISIBLE_HEIGHT_FRACTION = .2f;
    private int baseWidth, baseHeight, baseLeft, baseTop, containerWidth, containerHeight;
    private boolean edgePanned;
    private boolean mouseEdgePanned;
    private int keyboardInset;
    private float pointerInset;
    private boolean fillScreen;
    private float scale = 1, offsetX, offsetY;

    void setFillScreen(boolean value) { fillScreen = value; }
    boolean isFillScreen() { return fillScreen; }

    void fit(int width, int height, int videoWidth, int videoHeight) {
        if (width <= 0 || height <= 0 || videoWidth <= 0 || videoHeight <= 0) return;
        containerWidth = width;
        containerHeight = height;
        double fitScale = fillScreen
                ? Math.max((double) width / videoWidth, (double) height / videoHeight)
                : Math.min((double) width / videoWidth, (double) height / videoHeight);
        baseWidth = Math.max(1, (int) (videoWidth * fitScale));
        baseHeight = Math.max(1, (int) (videoHeight * fitScale));
        // Match the integer positioning of Gravity.CENTER, including odd margins.
        baseLeft = (width - baseWidth) / 2;
        baseTop = (height - baseHeight) / 2;
        constrainOffset();
    }

    int baseWidth() { return baseWidth; }
    int baseHeight() { return baseHeight; }
    int containerWidth() { return containerWidth; }
    int containerHeight() { return containerHeight; }
    float scale() { return scale; }
    float offsetX() { return offsetX; }
    float offsetY() { return offsetY; }
    float width() { return baseWidth * scale; }
    float height() { return baseHeight * scale; }
    float left() { return baseLeft + baseWidth * (1 - scale) / 2 + offsetX; }
    float top() { return baseTop + baseHeight * (1 - scale) / 2 + offsetY; }
    boolean isZoomed() { return scale > 1.001f; }
    boolean canPan() { return isZoomed() || width() > containerWidth + 1 || height() > containerHeight + 1; }

    boolean contains(float x, float y) {
        return baseWidth > 0 && baseHeight > 0 &&
            x >= left() && x < left() + width() && y >= top() && y < top() + height();
    }

    float normalizedX(float x) { return clamp((x - left()) / Math.max(1, width()), 0, 1); }
    float normalizedY(float y) { return clamp((y - top()) / Math.max(1, height()), 0, 1); }

    // Translate the desktop just enough to keep the hot spot and its attached keys reachable.
    void fitMouseBar(float x, float y, float maxX, float maxY) {
        float px = left() + x * width(), py = top() + y * height();
        offsetX += clamp(px, 0, maxX) - px;
        offsetY += clamp(py, 0, maxY) - py;
    }

    void zoomBy(float factor, float focusX, float focusY) {
        if (baseWidth == 0 || baseHeight == 0 || !Float.isFinite(factor) || factor <= 0) return;
        float nextScale = clamp(scale * factor, 1, MAXIMUM_SCALE);
        // Returning to fit must clear cursor-edge panning too, including a
        // pinch that starts at 1x with an already shifted image.
        if (nextScale == 1) { reset(); return; }
        float ratio = nextScale / scale;
        float focusFromCenterX = focusX - (baseLeft + baseWidth / 2f);
        float focusFromCenterY = focusY - (baseTop + baseHeight / 2f);
        offsetX = focusFromCenterX - (focusFromCenterX - offsetX) * ratio;
        offsetY = focusFromCenterY - (focusFromCenterY - offsetY) * ratio;
        scale = nextScale;
        constrainOffset();
    }

    void panBy(float dx, float dy) {
        offsetX += dx;
        offsetY += dy;
        constrainOffset();
    }

    boolean setKeyboardInset(int inset) {
        if (keyboardInset == inset) return false;
        keyboardInset = inset;
        constrainOffset();
        return true;
    }

    void panForPointer(float nextX, float nextY, float previousY, float dy, float inset) {
        if (baseHeight == 0) return;
        float overflowY = pointerOverflow(top() + previousY * height(), dy,
            Math.max(0, top()), Math.min(containerHeight, top() + height()));
        float panX = 0, panY = -overflowY;
        int visibleHeight = Math.max(0, containerHeight - keyboardInset);
        if (visibleHeight == 0) return;
        if (isZoomed()) {
            pointerInset = inset;
            panX = followPointer(left() + nextX * width(), containerWidth, inset);
        }
        if (isZoomed() || keyboardInset > 0)
            panY += followPointer(top() + nextY * height() + panY, visibleHeight, inset);
        if (panX == 0 && panY == 0) return;
        edgePanned = true;
        panBy(panX, panY);
    }

    boolean panForAbsolutePointer(float x, float y, float inset) {
        int visibleHeight = containerHeight - keyboardInset;
        if (keyboardInset <= 0 || y < 0 || y >= visibleHeight || !contains(x, y)) return false;
        // Reveal hidden content before mapping this surface position to the remote desktop.
        float pan = clamp(followPointer(y, visibleHeight, inset),
            Math.min(0, visibleHeight - top() - height()), Math.max(0, -top()));
        if (pan == 0) return false;
        edgePanned = true;
        panBy(0, pan);
        return true;
    }

    boolean panForVirtualMouse(float tipX, float tipY, float stepDx, float stepDy,
                                 float overflowX, float overflowY, float edgeInset) {
        if (baseWidth == 0 || baseHeight == 0 || containerWidth <= 0 || containerHeight <= 0) return false;
        int visibleHeight = Math.max(0, containerHeight - keyboardInset);
        if (visibleHeight == 0) return false;

        float panX = 0, panY = 0;
        if (overflowX != 0) {
            panX = -overflowX;
        } else if ((isZoomed() || mouseEdgePanned) &&
                ((stepDx > 0 && tipX >= containerWidth - edgeInset) || (stepDx < 0 && tipX <= edgeInset))) {
            panX = -stepDx;
        } else if (!isZoomed() && mouseEdgePanned && offsetX != 0) {
            if ((offsetX < 0 && stepDx < 0 && tipX < containerWidth * 0.4f)
                    || (offsetX > 0 && stepDx > 0 && tipX > containerWidth * 0.6f)) {
                float restore = -stepDx;
                panX = offsetX < 0 ? Math.min(restore, -offsetX) : Math.max(restore, -offsetX);
            }
        }

        if (overflowY != 0) {
            panY = -overflowY;
        } else if ((isZoomed() || keyboardInset > 0 || mouseEdgePanned) &&
                ((stepDy > 0 && tipY >= visibleHeight - edgeInset) || (stepDy < 0 && tipY <= edgeInset))) {
            panY = -stepDy;
        } else if (!isZoomed() && keyboardInset == 0 && mouseEdgePanned && offsetY != 0) {
            if ((offsetY < 0 && stepDy < 0 && tipY < visibleHeight * 0.4f)
                    || (offsetY > 0 && stepDy > 0 && tipY > visibleHeight * 0.6f)) {
                float restore = -stepDy;
                panY = offsetY < 0 ? Math.min(restore, -offsetY) : Math.max(restore, -offsetY);
            }
        }

        if (panX == 0 && panY == 0) return false;
        edgePanned = true;
        mouseEdgePanned = true;
        panBy(panX, panY);
        if (!isZoomed() && keyboardInset == 0 && Math.abs(offsetX) < 0.5f && Math.abs(offsetY) < 0.5f) {
            offsetX = 0;
            offsetY = 0;
            mouseEdgePanned = false;
            edgePanned = false;
        }
        return true;
    }

    // Keep room for the cursor glyph when its hotspot reaches a screen edge.
    private static float followPointer(float position, float length, float inset) {
        float margin = Math.min(inset, length / 2);
        return clamp(position, margin, length - margin) - position;
    }

    // Continuing outward at the vertical image edge can also pan the image at 1x.
    private static float pointerOverflow(float position, float delta, float low, float high) {
        if (delta > 0) return Math.min(delta, Math.max(0, position + delta - high));
        if (delta < 0) return Math.max(delta, Math.min(0, position + delta - low));
        return 0;
    }

    void finishGesture() {
        // Ordinary pointer gestures at 1x retain edge panning. Only a zoom
        // snapping back to its minimum restores the complete centered image.
        if (scale > 1 && !isZoomed()) reset();
    }

    void reset() { scale = 1; offsetX = offsetY = 0; edgePanned = false; mouseEdgePanned = false; }

    void constrainOffset() {
        float maximumX = Math.max(baseWidth * (scale - 1) / 2f, (width() - containerWidth) / 2f);
        float minimumX = -maximumX;
        if (edgePanned && isZoomed()) {
            minimumX -= pointerInset;
            maximumX += pointerInset;
        }
        if (mouseEdgePanned) {
            float visibleWidth = Math.min(width(), containerWidth * MINIMUM_VISIBLE_HEIGHT_FRACTION);
            float centerX = baseLeft + baseWidth / 2f;
            minimumX = Math.min(minimumX, visibleWidth - centerX - width() / 2);
            maximumX = Math.max(maximumX, containerWidth - visibleWidth - centerX + width() / 2);
        }
        float minimumY = -Math.max(baseHeight * (scale - 1) / 2f, (height() - containerHeight) / 2f);
        float maximumY = -minimumY;
        if (edgePanned) {
            // Reserve 20% of the unobscured height regardless of zoom. If the
            // whole image is shorter than that, keep its full height visible.
            int availableHeight = Math.max(0, containerHeight - keyboardInset);
            float visibleHeight = Math.min(height(), availableHeight * MINIMUM_VISIBLE_HEIGHT_FRACTION);
            float centerY = baseTop + baseHeight / 2f;
            minimumY = visibleHeight - centerY - height() / 2;
            maximumY = availableHeight - visibleHeight - centerY + height() / 2;
        }
        offsetX = clamp(offsetX, minimumX, maximumX);
        offsetY = clamp(offsetY, minimumY, maximumY);
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
