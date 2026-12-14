package com.github.smolvivek.uhf;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/**
 * The same tokens as app/globals.css: black field, hairline rules, square corners, one signal red,
 * grotesk for language and mono capitals for every label. The TV adds a solid white focus fill so
 * the remote's cursor is never in doubt.
 */
final class Ui {

    static final int BLACK = 0xFF0A0A09;
    static final int PANEL = 0xFF161614;
    static final int LINE = 0xFF2A2A27;
    static final int ZINC_100 = 0xFFECECE8;
    static final int ZINC_300 = 0xFFBDBDB8;
    static final int WHITE = 0xFFF4F4F0;
    static final int DIM = 0xFFBDBDB8;
    static final int MUTED = 0xFF84847F;
    static final int FAINT = 0xFF6E6E69;
    static final int ZINC_700 = 0xFF46463F;
    static final int SIGNAL = 0xFFFF3B1F;
    static final int CAUTION = 0xFFFFC400;

    private Ui() {}

    static int dp(Context c, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                c.getResources().getDisplayMetrics()));
    }

    static TextView text(Context c, String value, float sp, int color, boolean mono) {
        TextView view = new TextView(c);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setTypeface(mono
                ? Typeface.MONOSPACE
                : Typeface.create("sans-serif", Typeface.NORMAL));
        if (mono) {
            view.setLetterSpacing(0.08f);
            view.setAllCaps(true);
        }
        return view;
    }

    /** The logo from components/Mark.tsx: a tuning scale with the needle on a station. */
    static View mark(Context c) {
        return new View(c) {
            private final Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint red = new Paint(Paint.ANTI_ALIAS_FLAG);

            {
                white.setColor(WHITE);
                red.setColor(SIGNAL);
            }

            @Override
            protected void onDraw(Canvas canvas) {
                float sx = getWidth() / 60f;
                float sy = getHeight() / 48f;
                for (int x : new int[]{0, 12, 24, 48}) {
                    canvas.drawRect((x + 3) * sx, 14 * sy, (x + 7) * sx, 34 * sy, white);
                }
                canvas.drawRect(38 * sx, 0, 44 * sx, 48 * sy, red);
            }
        };
    }

    /** A filled shape with square or rounded corners. */
    static GradientDrawable rounded(Context c, int color, float radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(c, radiusDp));
        return shape;
    }

    /** A filled shape with a hairline border. */
    static GradientDrawable box(Context c, int fill, int stroke, float radiusDp, float strokeDp) {
        GradientDrawable shape = rounded(c, fill, radiusDp);
        if (strokeDp > 0) shape.setStroke(dp(c, strokeDp), stroke);
        return shape;
    }

    /** Faint rule under the header, as in the web layout. */
    static GradientDrawable hairline(Context c, int color) {
        GradientDrawable line = new GradientDrawable();
        line.setColor(color);
        line.setSize(1, 1);
        return line;
    }

    /** Sidebar section rows: white fill when focused, and when it is the active section. */
    static StateListDrawable navRowBackground(Context c) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, rounded(c, WHITE, 0));
        states.addState(new int[]{android.R.attr.state_selected}, rounded(c, WHITE, 0));
        states.addState(new int[]{}, new GradientDrawable());
        return states;
    }

    /** Section row labels: black on the white active/focused row, zinc-300 otherwise. */
    static ColorStateList navTextColors() {
        return new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_focused},
                        new int[]{android.R.attr.state_selected},
                        new int[]{},
                },
                new int[]{BLACK, BLACK, DIM});
    }

    /** Tag rows under the active section: white fill when focused, transparent otherwise. */
    static StateListDrawable tagRowBackground(Context c) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, rounded(c, WHITE, 0));
        states.addState(new int[]{}, new GradientDrawable());
        return states;
    }

    /** Tag labels: black when focused, white when active, muted otherwise. */
    static ColorStateList tagTextColors() {
        return new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_focused},
                        new int[]{android.R.attr.state_selected},
                        new int[]{},
                },
                new int[]{BLACK, WHITE, MUTED});
    }

    /** Channel rows: panel fill with a signal keyline when focused or selected, like the web list. */
    static StateListDrawable listRowBackground(Context c) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, rounded(c, PANEL, 0));
        states.addState(new int[]{android.R.attr.state_selected}, rounded(c, PANEL, 0));
        states.addState(new int[]{}, new GradientDrawable());
        return states;
    }

    /** The header search box: hairline border, white when focused. */
    static StateListDrawable searchBackground(Context c) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, box(c, BLACK, WHITE, 0, 1));
        states.addState(new int[]{}, box(c, BLACK, LINE, 0, 1));
        return states;
    }

    /** Tune In: signal red, turning white when focused (the web's hover state). */
    static StateListDrawable primaryBackground(Context c) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, box(c, WHITE, WHITE, 0, 1));
        states.addState(new int[]{}, box(c, SIGNAL, SIGNAL, 0, 1));
        return states;
    }

    /** Ghost buttons (sidebar settings): hairline border, white when focused. */
    static StateListDrawable ghostBackground(Context c) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, box(c, WHITE, WHITE, 0, 1));
        states.addState(new int[]{}, box(c, 0x00000000, ZINC_700, 0, 1));
        return states;
    }

    static ColorStateList ghostTextColors() {
        return new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_focused}, new int[]{}},
                new int[]{BLACK, DIM});
    }

    /** The web's Under 20 min toggle, with the focus state added for the remote. */
    static GradientDrawable toggleBackground(Context c, boolean on, boolean focused) {
        if (on) return box(c, WHITE, WHITE, 0, 1);
        return box(c, BLACK, focused ? WHITE : LINE, 0, 1);
    }
}
