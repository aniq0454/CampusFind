package my.edu.uitm.campusfind;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int BG = 0xfff7f5fb, WHITE = Color.WHITE, INK = 0xff231936, MUTED = 0xff655b74, DARK = 0xff30205f,
            PURPLE = 0xff5d3bc4, LILAC = 0xffede6fb, LIME = 0xffcefaAE, EDGE = 0xffe4deee, ERROR = 0xff9c2849;
    private final Context context;
    Ui(Context context) { this.context = context; }
    int dp(float value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (stroke != 0) drawable.setStroke(dp(1), stroke);
        return drawable;
    }
    RippleDrawable ripple(int color, int radius, int stroke) {
        return new RippleDrawable(ColorStateList.valueOf(0x185d3bc4), shape(color, radius, stroke), null);
    }
    LinearLayout column() { LinearLayout v = new LinearLayout(context); v.setOrientation(LinearLayout.VERTICAL); return v; }
    LinearLayout row() { LinearLayout v = new LinearLayout(context); v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL); return v; }
    void pad(View v, int l, int t, int r, int b) { v.setPadding(dp(l), dp(t), dp(r), dp(b)); }
    TextView text(String label, int size, int color, boolean bold) {
        TextView v = new TextView(context);
        v.setText(label); v.setTextSize(size); v.setTextColor(color); v.setIncludeFontPadding(false);
        if (bold) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.setLineSpacing(dp(2), 1f);
        return v;
    }
    TextView button(String label, int fg, int bg, View.OnClickListener action) {
        TextView v = new android.widget.Button(context, null, android.R.attr.borderlessButtonStyle);
        v.setText(label); v.setTextSize(14); v.setTextColor(fg); v.setIncludeFontPadding(false);
        v.setAllCaps(false); v.setLetterSpacing(0); v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.setGravity(Gravity.CENTER); v.setMinHeight(dp(48)); v.setMinimumWidth(0); v.setMinWidth(0);
        pad(v, 10, 8, 10, 8); v.setBackground(ripple(bg, 14, 0)); v.setOnClickListener(action);
        return v;
    }
    EditText input(String hint, int type, int limit, boolean multiline) {
        EditText v = new EditText(context);
        v.setHint(hint); v.setHintTextColor(MUTED); v.setTextColor(INK); v.setTextSize(15);
        v.setInputType(type); v.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        v.setBackground(shape(WHITE, 13, EDGE)); pad(v, 13, 11, 13, 11);
        v.setMinHeight(dp(multiline ? 84 : 50)); v.setSingleLine(!multiline);
        if (multiline) { v.setMinLines(3); v.setGravity(Gravity.TOP | Gravity.START); }
        return v;
    }
    LinearLayout card() {
        LinearLayout v = column(); v.setBackground(shape(WHITE, 19, EDGE)); pad(v, 16, 15, 16, 15); return v;
    }
    void add(LinearLayout into, View v, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(top); into.addView(v, p);
    }
    void weight(LinearLayout into, View v, int left) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.leftMargin = dp(left); into.addView(v, p);
    }
    void snug(LinearLayout into, View v, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(top); into.addView(v, p);
    }
}
