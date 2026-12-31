package local.foldnav;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.OverScroller;
import android.widget.SeekBar;

/**
 * Lightweight zero-dependency HorizontalPager with real-time 120Hz scroll offset callbacks.
 * Respects vertical ScrollViews and inner horizontal SeekBars / HorizontalScrollViews.
 */
final class SwipePager extends ViewGroup {
    interface Listener {
        void onPageScrolled(float pageOffset);
        void onPageSelected(int page);
    }

    private final OverScroller scroller;
    private final int touchSlop;
    private final int minFlingVel;
    private VelocityTracker velocity;
    private Listener listener;

    private int currentPage;
    private float downX, downY, lastX;
    private boolean dragging;
    private boolean ignoreDrag;

    SwipePager(Context context) {
        super(context);
        scroller = new OverScroller(context, new DecelerateInterpolator(1.6f));
        ViewConfiguration vc = ViewConfiguration.get(context);
        touchSlop = vc.getScaledTouchSlop();
        minFlingVel = vc.getScaledMinimumFlingVelocity() * 2;
        setWillNotDraw(true);
    }

    void setListener(Listener l) {
        this.listener = l;
    }

    int getCurrentPage() {
        return currentPage;
    }

    void setCurrentPage(int index, boolean smooth) {
        int count = getChildCount();
        if (count == 0) return;
        int target = Math.max(0, Math.min(count - 1, index));
        boolean changed = target != currentPage;
        currentPage = target;
        int w = getWidth();
        if (w <= 0) return;
        int targetX = target * w;
        if (!scroller.isFinished()) scroller.abortAnimation();
        if (smooth && Math.abs(targetX - getScrollX()) > 2) {
            scroller.startScroll(getScrollX(), 0, targetX - getScrollX(), 0, 260);
            postInvalidateOnAnimation();
        } else {
            scrollTo(targetX, 0);
            notifyScroll();
        }
        if (changed && listener != null) listener.onPageSelected(currentPage);
    }

    private boolean isTouchInsideHorizControl(View view, float x, float y) {
        if (view.getVisibility() != VISIBLE) return false;
        if (view instanceof SeekBar) return true;
        if (view instanceof HorizontalScrollView) {
            if (view.canScrollHorizontally(-1) || view.canScrollHorizontally(1)) return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            float sx = x + vg.getScrollX();
            float sy = y + vg.getScrollY();
            for (int i = vg.getChildCount() - 1; i >= 0; i--) {
                View child = vg.getChildAt(i);
                if (sx >= child.getLeft() && sx < child.getRight()
                        && sy >= child.getTop() && sy < child.getBottom()) {
                    if (isTouchInsideHorizControl(child, sx - child.getLeft(), sy - child.getTop())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = lastX = ev.getX();
            downY = ev.getY();
            dragging = false;
            ignoreDrag = isTouchInsideHorizControl(this, downX, downY);
            if (!scroller.isFinished()) {
                scroller.abortAnimation();
            }
            return false;
        }
        if (ignoreDrag) return false;
        if (action == MotionEvent.ACTION_MOVE) {
            float dx = Math.abs(ev.getX() - downX);
            float dy = Math.abs(ev.getY() - downY);
            if (dx > touchSlop && dx > dy * 1.2f) {
                dragging = true;
                lastX = ev.getX();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
        }
        return dragging;
    }

    @Override public boolean onTouchEvent(MotionEvent ev) {
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(ev);
        int w = getWidth();
        int maxScroll = Math.max(0, (getChildCount() - 1) * w);

        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = ev.getX();
                if (!scroller.isFinished()) scroller.abortAnimation();
                return true;
            case MotionEvent.ACTION_MOVE: {
                float x = ev.getX();
                float dx = lastX - x;
                lastX = x;
                int next = Math.max(0, Math.min(maxScroll, Math.round(getScrollX() + dx)));
                scrollTo(next, 0);
                notifyScroll();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                velocity.computeCurrentVelocity(1000);
                float vx = velocity.getXVelocity();
                velocity.recycle();
                velocity = null;
                dragging = false;
                if (w > 0) {
                    int target;
                    if (Math.abs(vx) >= minFlingVel) {
                        target = vx < 0 ? currentPage + 1 : currentPage - 1;
                    } else {
                        target = Math.round((float) getScrollX() / w);
                    }
                    setCurrentPage(target, true);
                }
                return true;
            }
        }
        return super.onTouchEvent(ev);
    }

    @Override public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), 0);
            notifyScroll();
            postInvalidateOnAnimation();
        }
    }

    private void notifyScroll() {
        int w = getWidth();
        if (w > 0 && listener != null) {
            listener.onPageScrolled((float) getScrollX() / w);
        }
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(w, h);
        int cw = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY);
        int ch = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(cw, ch);
        }
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        int h = b - t;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).layout(i * w, 0, (i + 1) * w, h);
        }
        int targetX = currentPage * w;
        if (scroller.isFinished() && getScrollX() != targetX) {
            scrollTo(targetX, 0);
            notifyScroll();
        }
    }
}
