package io.klob.wallpapers.live;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.Layout;
import android.text.TextPaint;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

/** Native controls using the klob Standard Design role tokens. Every shape the app draws is square. */
final class AppStyle {
    /** Paradigm green: the fill of the one primary action. */
    static final int GREEN = 0xff00ff00;
    /** Text on a Paradigm green fill. */
    static final int INK = 0xff171717;
    static final int SYSTEM = 0, LIGHT = 1, DARK = 2, CHEVRON = 3, DROPDOWN = 4;
    final boolean light;
    final int surface, text, muted, line, edge, hover, accent, soft, accentBorder;
    final Typeface regular, semibold;
    private final Context context;

    static boolean light(Context context, int selection) {
        if (selection == LIGHT) return true;
        return selection == SYSTEM && (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_NO;
    }

    AppStyle(Context context, boolean light) {
        this.context = context;
        this.light = light;
        surface = light ? 0xfffafaf8 : INK;
        text = light ? 0xff202020 : 0xffeeeeea;
        muted = light ? 0xff686862 : 0xffa5a5a0;
        line = light ? 0xffdeded7 : 0xff363634;
        edge = light ? 0xff8a8a84 : 0xff6c6c68;
        hover = light ? 0xfff0f0eb : 0xff222220;
        accent = light ? 0xff007500 : GREEN;
        soft = light ? 0xffecf8e8 : 0xff172b15;
        accentBorder = light ? 0xff8bbf82 : 0xff3b6434;
        regular = context.getResources().getFont(R.font.space_grotesk_regular);
        semibold = context.getResources().getFont(R.font.space_grotesk_semibold);
    }

    int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }

    /** A square box with a 1 dp outline. A fill of 0 lets the surface behind it show through. */
    Drawable box(int fill, int border) { return box(fill, border, 1); }

    Drawable box(int fill, int border, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        if (border != 0) shape.setStroke(dp(stroke), border);
        return shape;
    }

    void text(TextView view, float size, int color, boolean strong) {
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(strong ? semibold : regular);
        view.setIncludeFontPadding(false);
    }

    /** The primary action is the green one with an uppercase label. Every other button is an outline. */
    Button button(boolean primary) {
        Button button = new Button(context);
        outline(button);
        if (!primary) return button;
        text(button, 13, INK, true);
        button.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{muted, INK}));
        button.setAllCaps(true);
        button.setLetterSpacing(.04f);
        button.setBackground(control(true, false));
        return button;
    }

    /** Gives any button the secondary look: sentence case, text color, outline in the edge color. */
    void outline(Button button) {
        text(button, 14, text, true);
        button.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{muted, text}));
        button.setAllCaps(false);
        button.setLetterSpacing(0);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(12), dp(9), dp(12), dp(9));
        button.setStateListAnimator(null);
        button.setBackground(control(false, false));
    }

    /** One choice in a joined row. Mark the current one with {@link #select}. */
    Button segmentButton(String label) {
        Button button = button(false);
        button.setText(label);
        button.setPadding(dp(6), dp(8), dp(6), dp(8));
        button.setBackground(control(false, true));
        button.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_selected}, {}},
                new int[]{accent, text}));
        button.setOutlineProvider(null);
        return button;
    }

    Button iconButton(int icon, String label) {
        Button button = segmentButton("");
        button.setPadding(0, 0, 0, 0);
        button.setContentDescription(label);
        button.setTooltipText(label);
        button.setGravity(Gravity.CENTER);
        button.setForeground(icon(icon, muted));
        button.setForegroundGravity(Gravity.CENTER);
        return button;
    }

    /** Joined choices share their inner outline, so the selected one is drawn above its neighbors. */
    static void select(View control, boolean selected) {
        control.setSelected(selected);
        control.setZ(selected ? 1 : 0);
    }

    Drawable icon(int variant, int color) {
        return new Icon(variant, color, dp(20));
    }

    /** A clickable tile or field: outline in the edge color, accent ring while focused. */
    Drawable control() {
        return control(false, false);
    }

    private Drawable control(boolean primary, boolean selectable) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled}, box(hover, line));
        if (selectable) states.addState(new int[]{android.R.attr.state_selected, android.R.attr.state_focused},
                box(soft, accent, 2));
        states.addState(new int[]{android.R.attr.state_focused}, primary ? primaryFocus() : box(hover, accent, 2));
        if (selectable) states.addState(new int[]{android.R.attr.state_selected}, box(soft, accentBorder));
        states.addState(new int[]{}, box(primary ? GREEN : 0, primary ? accent : edge));
        int ripple = primary ? 0x28171717 : (text & 0x00ffffff) | 0x1f000000;
        return new RippleDrawable(ColorStateList.valueOf(ripple), states, new ColorDrawable(0xffffffff));
    }

    /** A focus ring in the accent color would vanish against the green fill, so it sits outside a gap. */
    private Drawable primaryFocus() {
        return new LayerDrawable(new Drawable[]{box(0, accent, 2), new InsetDrawable(box(GREEN, 0), dp(4))});
    }

    void setupSwitch(Switch toggle) {
        text(toggle, 15, text, false);
        toggle.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{muted, text}));
        toggle.setMinHeight(dp(48));
        toggle.setPadding(0, dp(7), 0, dp(7));
        toggle.setSwitchPadding(dp(16));
        toggle.setThumbTintList(new ColorStateList(
                new int[][]{{-android.R.attr.state_enabled}, {android.R.attr.state_checked}, {}},
                new int[]{line, accent, muted}));
        toggle.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{accentBorder, muted}));
    }

    void slider(SeekBar slider) {
        ColorStateList active = new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{muted, accent});
        slider.setThumbTintList(active);
        slider.setProgressTintList(active);
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(edge));
    }

    /** A drop-down field: outlined box with a chevron, and a flat outlined list. */
    void spinner(Spinner spinner) {
        LayerDrawable field = new LayerDrawable(new Drawable[]{control(), icon(DROPDOWN, muted)});
        field.setLayerGravity(1, Gravity.END | Gravity.CENTER_VERTICAL);
        field.setLayerSize(1, dp(20), dp(20));
        field.setLayerInsetEnd(1, dp(12));
        spinner.setBackground(field);
        spinner.setMinimumHeight(dp(48));
        // The platform starts the list at the field's start padding and ignores an offset, so the
        // field has none: the rows carry the 12 dp inset. With an explicit width the list then
        // attaches edge to edge at the width of the field.
        spinner.setPaddingRelative(0, 0, dp(40), 0);
        spinner.setPopupBackgroundDrawable(box(surface, edge));
        spinner.addOnLayoutChangeListener((view, left, top, right, bottom, l, t, r, b) -> {
            if (right - left > 0) spinner.setDropDownWidth(right - left);
        });
    }

    /** Rows for a drop-down in the app font. The open list marks the current choice. */
    <T> ArrayAdapter<T> choices(Spinner spinner, T[] items) {
        ArrayAdapter<T> adapter = new ArrayAdapter<T>(context, android.R.layout.simple_spinner_item, items) {
            private View row(View view, boolean inList, boolean current) {
                TextView row = (TextView) view;
                row.setSingleLine(false);
                row.setMaxLines(Integer.MAX_VALUE);
                row.setEllipsize(null);
                row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                AppStyle.this.text(row, 15, current ? accent : text, false);
                row.setMinimumHeight(dp(inList ? 48 : 46));
                row.setPaddingRelative(dp(12), dp(6), inList ? dp(12) : 0, dp(6));
                row.setBackgroundColor(current ? soft : 0);
                return row;
            }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                return row(super.getView(position, convertView, parent), false, false);
            }
            @Override public View getDropDownView(int position, View convertView, ViewGroup parent) {
                return row(super.getDropDownView(position, convertView, parent), true,
                        position == spinner.getSelectedItemPosition());
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    /** A text field: outline in the edge color, accent ring while focused. */
    void input(EditText field) {
        text(field, 15, text, false);
        field.setHintTextColor(muted);
        field.setMinHeight(dp(48));
        field.setPadding(dp(12), dp(8), dp(12), dp(8));
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, box(0, accent, 2));
        states.addState(new int[]{}, box(0, edge));
        field.setBackground(states);
    }

    /** A dialog title in the app font. Write the title in Heading Case. */
    TextView dialogTitle(String title) {
        TextView view = new TextView(context);
        view.setText(title);
        text(view, 18, text, true);
        view.setPadding(dp(20), dp(18), dp(20), dp(10));
        view.setAccessibilityHeading(true);
        return view;
    }

    /** Gives a shown dialog the standard look: a flat square panel and outlined buttons. */
    void dialog(AlertDialog dialog) {
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new InsetDrawable(box(surface, edge), dp(16)));
            window.setElevation(0);
        }
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE,
                AlertDialog.BUTTON_NEUTRAL}) {
            Button button = dialog.getButton(which);
            if (button == null) continue;
            outline(button);
            button.setPadding(dp(16), dp(9), dp(16), dp(9));
        }
    }

    /** Shrinks a one-line title to fit its width, down to a floor, so it is never cut off. */
    void fit(TextView title, float largest, float smallest) {
        title.setSingleLine();
        title.addOnLayoutChangeListener((view, left, top, right, bottom, l, t, r, b) -> {
            int room = right - left - title.getPaddingLeft() - title.getPaddingRight();
            if (room <= 0) return;
            TextPaint paint = new TextPaint(title.getPaint());
            paint.setTextSize(px(largest));
            float wanted = Layout.getDesiredWidth(title.getText(), paint);
            float size = wanted <= room ? largest : Math.max(smallest, largest * room / wanted * .98f);
            if (Math.abs(title.getTextSize() - px(size)) > .5f) {
                title.post(() -> title.setTextSize(TypedValue.COMPLEX_UNIT_SP, size));
            }
        });
    }

    private float px(float sp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, context.getResources().getDisplayMetrics());
    }

    /** The double slash in a title: accent color, and a horizontal stretch the rainbow effect animates. */
    static final class Mark extends ReplacementSpan {
        private final int color;
        float stretch = 1;

        Mark(int color) { this.color = color; }

        @Override public int getSize(Paint paint, CharSequence text, int start, int end,
                Paint.FontMetricsInt metrics) {
            return Math.round(paint.measureText(text, start, end));
        }

        @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top,
                int y, int bottom, Paint paint) {
            int restore = paint.getColor();
            paint.setColor(color);
            canvas.save();
            canvas.scale(stretch, 1, x + paint.measureText(text, start, end) / 2, y);
            canvas.drawText(text, start, end, x, y, paint);
            canvas.restore();
            paint.setColor(restore);
        }
    }

    private static final class Icon extends Drawable {
        private final int variant, size;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path moon = new Path();

        Icon(int variant, int color, int size) {
            this.variant = variant;
            this.size = size;
            paint.setColor(color);
            paint.setStrokeWidth(1.7f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            moon.moveTo(15.9f, 2.5f);
            moon.cubicTo(11.0f, 10.8f, 15.1f, 16.8f, 22f, 16.6f);
            moon.cubicTo(17.6f, 24.5f, 6.6f, 24.1f, 3.4f, 16.0f);
            moon.cubicTo(.7f, 9.0f, 7.6f, .8f, 15.9f, 2.5f);
            moon.close();
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            canvas.save();
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(bounds.width() / 24f, bounds.height() / 24f);
            if (variant == SYSTEM) {
                canvas.drawRect(2, 4, 22, 17, paint);
                canvas.drawLine(12, 17, 12, 21, paint);
                canvas.drawLine(8, 21, 16, 21, paint);
            } else if (variant == LIGHT) {
                canvas.drawCircle(12, 12, 4.2f, paint);
                for (int i = 0; i < 8; ++i) {
                    canvas.drawLine(12, 2, 12, 4.8f, paint);
                    canvas.rotate(45, 12, 12);
                }
            } else if (variant == DARK) {
                canvas.drawPath(moon, paint);
            } else if (variant == CHEVRON) {
                canvas.drawLine(8, 6, 14, 12, paint);
                canvas.drawLine(14, 12, 8, 18, paint);
            } else if (variant == DROPDOWN) {
                canvas.drawLine(6, 9, 12, 15, paint);
                canvas.drawLine(12, 15, 18, 9, paint);
            }
            canvas.restore();
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
