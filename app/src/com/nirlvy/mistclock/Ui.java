package com.nirlvy.mistclock;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.*;

/** Native widgets shared by the editor and its focused tools. */
abstract class Ui extends Activity {
  static final int BLUE = 0xff365ee9,
      SOFT = 0xffe7edff,
      TEXT = 0xff1d2437,
      SUB = 0xff5e6981,
      GRAY = 0xffeff2f8,
      BASE = 0xfff4f6fb,
      WHITE = Color.WHITE,
      RED = 0xffc34550;
  static final int F = -1, W = -2, V = LinearLayout.VERTICAL, H = LinearLayout.HORIZONTAL;

  int px(float d) {
    return Math.round(d * getResources().getDisplayMetrics().density);
  }

  int dim(int d) {
    return d < 0 ? d : px(d);
  }

  GradientDrawable bg(int color, int r) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(px(r));
    return g;
  }

  void shape(View v, int fill, int r) {
    v.setBackground(bg(fill, r));
  }

  void pad(View v, int x, int y) {
    v.setPadding(px(x), px(y), px(x), px(y));
  }

  void click(View v, Runnable fn) {
    v.setOnClickListener(q -> fn.run());
    v.setClickable(true);
    v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x22274cb0), null, bg(WHITE, 16)));
  }

  <T extends View> T add(LinearLayout p, T v, int w, int h, float grow, int top, int left) {
    LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(dim(w), dim(h), grow);
    a.topMargin = px(top);
    a.leftMargin = px(left);
    p.addView(v, a);
    return v;
  }

  <T extends View> T add(LinearLayout p, T v, int w, int h) {
    return add(p, v, w, h, 0, 0, 0);
  }

  <T extends View> T flex(LinearLayout p, T v, int h) {
    return add(p, v, 0, h, 1, 0, 0);
  }

  <T extends View> T block(LinearLayout p, T v, int top) {
    return add(p, v, F, W, 0, top, 0);
  }

  LinearLayout box(int orient) {
    LinearLayout p = new LinearLayout(this);
    p.setOrientation(orient);
    if (orient == H) p.setGravity(Gravity.CENTER_VERTICAL);
    return p;
  }

  LinearLayout card(LinearLayout p) {
    LinearLayout v = block(p, box(V), 10);
    shape(v, WHITE, 21);
    pad(v, 14, 10);
    return v;
  }

  TextView text(String s, float size, int color, boolean bold) {
    TextView v = new TextView(this);
    v.setText(s);
    v.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
    v.setTextColor(color);
    v.setIncludeFontPadding(false);
    v.setTypeface(Typeface.create(Typeface.SANS_SERIF, bold ? 620 : 410, false));
    v.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    return v;
  }

  TextView label(String s) {
    TextView v = text(s, 14, TEXT, false);
    v.setSingleLine();
    v.setEllipsize(TextUtils.TruncateAt.END);
    return v;
  }

  TextView note(LinearLayout p, String s) {
    TextView v = block(p, text(s, 12, SUB, false), 5);
    v.setLineSpacing(px(2), 1);
    pad(v, 4, 4);
    return v;
  }

  TextView cap(LinearLayout p, String s) {
    TextView v = block(p, text(s, 13, SUB, true), 9);
    pad(v, 4, 3);
    return v;
  }

  TextView button(String s, boolean primary, Runnable fn) {
    TextView v = text(s, 14, primary ? WHITE : BLUE, true);
    v.setGravity(Gravity.CENTER);
    shape(v, primary ? BLUE : SOFT, 24);
    pad(v, 9, 0);
    v.setMaxLines(1);
    v.setEllipsize(TextUtils.TruncateAt.END);
    v.setMinHeight(px(41));
    click(v, fn);
    return v;
  }

  ImageView icon(int id, int color, String desc, int inset) {
    ImageView i = new ImageView(this);
    i.setImageResource(id);
    i.setColorFilter(color);
    i.setContentDescription(desc);
    pad(i, inset, inset);
    return i;
  }

  ImageView iconButton(int id, String name, Runnable f) {
    ImageView v = icon(id, TEXT, name, 9);
    click(v, f);
    return v;
  }

  LinearLayout pill(int id, String name, int color, int fill, Runnable fn) {
    LinearLayout h = box(H);
    h.setGravity(Gravity.CENTER);
    shape(h, fill, 23);
    pad(h, 3, 0);
    if (id != 0) add(h, icon(id, color, null, 1), 20, 20);
    TextView v = text(name, 13, color, true);
    v.setSingleLine();
    add(h, v, W, W, 0, 0, id == 0 ? 0 : 4);
    click(h, fn);
    h.setContentDescription(name);
    return h;
  }

  LinearLayout line(LinearLayout p, String name, String value, Runnable fn) {
    LinearLayout h = block(p, box(H), 0);
    h.setMinimumHeight(px(46));
    pad(h, 3, 6);
    TextView a = text(name, 14, TEXT, false);
    a.setMaxLines(2);
    a.setMaxWidth(px(222));
    a.setEllipsize(TextUtils.TruncateAt.END);
    add(h, a, W, W);
    TextView b = flex(h, text(value, 13, SUB, false), W);
    b.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    b.setMaxLines(2);
    b.setEllipsize(TextUtils.TruncateAt.END);
    pad(b, 6, 1);
    if (fn != null) {
      add(h, icon(R.drawable.i_next, 0xff9ca5b9, null, 1), 18, 18);
      click(h, fn);
    }
    return h;
  }

  void toggle(LinearLayout p, String name, boolean on, Consumer<Boolean> f) {
    LinearLayout h = block(p, box(H), 0);
    pad(h, 3, 3);
    h.setMinimumHeight(px(44));
    flex(h, text(name, 14, TEXT, false), W);
    Switch sw = add(h, new Switch(this), W, W);
    sw.setChecked(on);
    sw.setOnCheckedChangeListener((btn, x) -> f.accept(x));
    click(h, () -> sw.toggle());
  }

  void slide(
      LinearLayout p,
      String name,
      float val,
      int lo,
      int hi,
      String unit,
      IntConsumer f,
      Runnable start,
      Runnable end) {
    LinearLayout h = add(p, box(H), F, 43);
    add(h, text(name, 13, SUB, false), 62, W);
    SeekBar s = flex(h, new SeekBar(this), F);
    s.setContentDescription(name);
    s.setMax(hi - lo);
    s.setProgress(Math.round(val) - lo);
    TextView n = add(h, text((s.getProgress() + lo) + unit, 12, SUB, true), 48, W);
    n.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    s.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          boolean touch;

          public void onProgressChanged(SeekBar b, int v, boolean user) {
            if (user) {
              if (!touch) start.run();
              n.setText((v + lo) + unit);
              f.accept(v + lo);
              if (!touch) end.run();
            }
          }

          public void onStartTrackingTouch(SeekBar b) {
            touch = true;
            start.run();
          }

          public void onStopTrackingTouch(SeekBar b) {
            touch = false;
            end.run();
          }
        });
  }

  void setInsets(View v) {
    v.setOnApplyWindowInsetsListener(
        (q, w) -> {
          Insets i =
              w.getInsets(
                  WindowInsets.Type.systemBars()
                      | WindowInsets.Type.displayCutout()
                      | WindowInsets.Type.ime());
          q.setPadding(i.left, i.top, i.right, i.bottom);
          return w;
        });
  }

  final class Sheet {
    final LinearLayout body = box(V);
    final Dialog dialog = new Dialog(Ui.this, android.R.style.Theme_Material_Light_NoActionBar);
    final LinearLayout wrapper = box(V);

    Sheet(String title) {
      dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
      Window win = dialog.getWindow();
      win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
      win.setGravity(Gravity.BOTTOM);
      win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
      win.setDimAmount(.28f);
      win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
      win.setNavigationBarColor(WHITE);
      win.setStatusBarColor(Color.TRANSPARENT);
      win.setDecorFitsSystemWindows(false);
      FrameLayout shade = new FrameLayout(Ui.this);
      shade.setOnClickListener(v -> dismiss());
      shade.setBackgroundColor(0x40223250);
      FrameLayout bottom = new FrameLayout(Ui.this);
      setInsets(bottom);
      shade.addView(bottom, new FrameLayout.LayoutParams(F, F));
      int limit = Math.round(getResources().getDisplayMetrics().heightPixels * .81f);
      LinearLayout master =
          new LinearLayout(Ui.this) {
            @Override
            protected void onMeasure(int w, int h) {
              super.onMeasure(
                  MeasureSpec.makeMeasureSpec(
                      Math.min(MeasureSpec.getSize(w), px(600)), MeasureSpec.EXACTLY),
                  MeasureSpec.makeMeasureSpec(
                      Math.min(MeasureSpec.getSize(h), limit), MeasureSpec.AT_MOST));
            }
          };
      master.setOrientation(V);
      master.setClickable(true);
      shape(master, WHITE, 26);
      master.setPadding(px(16), px(10), px(16), px(12));
      FrameLayout.LayoutParams lp =
          new FrameLayout.LayoutParams(F, W, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
      lp.setMargins(px(7), 0, px(7), px(7));
      bottom.addView(master, lp);
      LinearLayout header = add(master, box(H), F, 42);
      TextView titleV = flex(header, text(title, 18, TEXT, true), W);
      titleV.setMaxLines(1);
      titleV.setEllipsize(TextUtils.TruncateAt.END);
      add(header, iconButton(R.drawable.i_close, "关闭", this::dismiss), 39, 39);
      ScrollView sc = add(master, new ScrollView(Ui.this), F, W, 1, 0, 0);
      sc.setVerticalScrollBarEnabled(false);
      sc.addView(body, new ScrollView.LayoutParams(F, W));
      add(master, wrapper, F, W);
      dialog.setContentView(shade);
      dialog.setCanceledOnTouchOutside(true);
    }

    void option(String name, String desc, Runnable fn) {
      line(
          body,
          name,
          desc,
          () -> {
            dismiss();
            fn.run();
          });
    }

    void action(String name, Runnable fn) {
      add(
          wrapper,
          button(
              name,
              true,
              () -> {
                dismiss();
                fn.run();
              }),
          F,
          46,
          0,
          10,
          0);
    }

    void show() {
      if (isFinishing() || isDestroyed()) return;
      dialog.show();
      Window win = dialog.getWindow();
      win.setLayout(F, F);
      WindowInsetsController ic = win.getInsetsController();
      if (ic != null)
        ic.setSystemBarsAppearance(
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
            24);
    }

    void dismiss() {
      dialog.dismiss();
    }
  }

  void choice(
      String title, String[] values, String[] labels, String current, Consumer<String> pick) {
    Sheet sheet = new Sheet(title);
    for (int i = 0; i < values.length; i++) {
      final String v = values[i];
      boolean sel = v.equals(current);
      LinearLayout row = add(sheet.body, box(H), F, 46);
      pad(row, 10, 0);
      if (sel) shape(row, SOFT, 15);
      TextView tv = flex(row, text(labels[i], 14, sel ? BLUE : TEXT, sel), F);
      tv.setMaxLines(2);
      tv.setEllipsize(TextUtils.TruncateAt.END);
      if (sel) add(row, icon(R.drawable.i_check, BLUE, "已选择", 2), 24, 24);
      click(
          row,
          () -> {
            sheet.dismiss();
            pick.accept(v);
          });
    }
    sheet.show();
  }

  void choice(String title, String values, String labels, String current, Consumer<String> pick) {
    choice(title, values.split("\\|", -1), labels.split("\\|", -1), current, pick);
  }

  String named(String v, String vals, String labels) {
    int i = Arrays.asList(vals.split("\\|", -1)).indexOf(v);
    return i < 0 ? v : labels.split("\\|", -1)[i];
  }

  void input(String title, String current, String hint, Consumer<String> fn) {
    Sheet s = new Sheet(title);
    EditText field = block(s.body, new EditText(this), 8);
    shape(field, GRAY, 15);
    pad(field, 13, 14);
    field.setTextSize(15);
    field.setTextColor(TEXT);
    field.setText(current);
    field.setHint(hint);
    field.setSingleLine();
    field.selectAll();
    field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
    Runnable send =
        () -> {
          s.dismiss();
          fn.accept(field.getText().toString().trim());
        };
    s.action("确定", () -> fn.accept(field.getText().toString().trim()));
    field.setOnEditorActionListener(
        (t, id, e) -> {
          if (id == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
            send.run();
            return true;
          }
          return false;
        });
    s.show();
    field.requestFocus();
    field.post(
        () ->
            getSystemService(android.view.inputmethod.InputMethodManager.class)
                .showSoftInput(field, 0));
  }

  void confirm(String title, String info, String yes, Runnable f) {
    Sheet s = new Sheet(title);
    note(s.body, info);
    s.action(yes, f);
    s.show();
  }

  void toast(String s) {
    if (s != null && !s.isEmpty() && !isFinishing())
      Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
  }

  HorizontalScrollView rail(LinearLayout row) {
    HorizontalScrollView hs = new HorizontalScrollView(this);
    hs.setHorizontalScrollBarEnabled(false);
    hs.addView(row, new HorizontalScrollView.LayoutParams(W, F));
    return hs;
  }

  void chips(LinearLayout p, String values, String labels, String current, Consumer<String> pick) {
    String[] ids = values.split("\\|", -1), names = labels.split("\\|", -1);
    LinearLayout h = box(H);
    HorizontalScrollView hs = add(p, rail(h), F, 43);
    hs.setClipToPadding(false);
    for (int i = 0; i < names.length; i++) {
      String id = ids[i];
      boolean yes = id.equals(current);
      TextView t = text(names[i], 13, yes ? WHITE : SUB, yes);
      t.setMaxLines(1);
      t.setGravity(Gravity.CENTER);
      pad(t, 14, 0);
      shape(t, yes ? BLUE : WHITE, 20);
      add(h, t, W, 35, 0, 0, i == 0 ? 0 : 7);
      click(t, () -> pick.accept(id));
      if (yes)
        hs.post(
            () -> {
              if (t.getRight() > hs.getWidth()) hs.scrollTo(t.getLeft() - px(20), 0);
            });
    }
  }
}
