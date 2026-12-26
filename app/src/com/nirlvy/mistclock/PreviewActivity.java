package com.nirlvy.mistclock;

import static com.nirlvy.mistclock.Design.clamp;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import com.nirlvy.mistclock.Design.Layer;
import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.*;

/** All mutations go through a checkpoint. Export always reads a detached snapshot. */
public final class PreviewActivity extends Ui {
  Design d;
  String sel = "", filter = "全部", sample = null, query = "";
  final LinkedHashSet<String> multi = new LinkedHashSet<>();
  final ArrayDeque<Scene> past = new ArrayDeque<>(), future = new ArrayDeque<>();
  int grid, gridAlpha, wall, tab, inspector, snapDistance, gridColor;
  boolean snapBuzz, measure;
  boolean snap, guides, clean, started, bright = true;
  long mock;
  private ThemePanel theme;
  SceneView canvas;
  LinearLayout top, tools, tabs, bottom, content, head, main, left, right;
  boolean split;
  TextView title, subtitle;
  View undo, redo;
  ScrollView scroll;
  List<Design> templates;
  final Handler handler = new Handler(Looper.getMainLooper());
  static final ExecutorService IO = Executors.newSingleThreadExecutor();
  static final String[] FILTERS = {"全部", "国内", "海外", "收藏", "我的", "最近"};
  final Runnable saveDraft =
      () -> {
        if (d != null) Store.draft(this, 0, d);
      };
  final Runnable tick =
      new Runnable() {
        public void run() {
          if (!started) return;
          if (mock == 0) canvas.invalidate();
          long step = 60000;
          for (Layer l : d.layers)
            if (ThemeFields.needsSeconds(l)) {
              step = 1000;
              break;
            }
          handler.postDelayed(this, step - System.currentTimeMillis() % step + 50);
        }
      };

  SharedPreferences prefs() {
    return Store.prefs(this);
  }

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    getWindow().setDecorFitsSystemWindows(false);
    theme = new ThemePanel(this);
    templates = Styles.all();
    grid = prefs().getInt("grid", 20);
    gridAlpha = prefs().getInt("gridAlpha", 34);
    gridColor = prefs().getInt("gridColor", 0);
    snapDistance = prefs().getInt("snapDistance", 5);
    snapBuzz = prefs().getBoolean("snapBuzz", false);
    measure = prefs().getBoolean("measure", true);
    wall = prefs().getInt("wall", 0);
    snap = prefs().getBoolean("snap", true);
    guides = prefs().getBoolean("guides", true);
    if (state != null) {
      tab = state.getInt("tab");
      sel = state.getString("selected", "");
      filter = state.getString("filter", "全部");
      query = state.getString("query", "");
      mock = state.getLong("mock");
      sample = state.getString("sample");
      inspector = state.getInt("inspector");
      clean = state.getBoolean("preview");
      bright = state.getBoolean("bright", true);
      ArrayList<String> picks = state.getStringArrayList("picks");
      if (picks != null) multi.addAll(picks);
      Object retained = getLastNonConfigurationInstance();
      if (retained instanceof History) {
        History history = (History) retained;
        past.addAll(history.past);
        future.addAll(history.future);
      }
      if(!Arrays.asList(FILTERS).contains(filter))filter="全部";
      restoreFiles(state);
    }
    if (d == null) d = Store.draft(this, 0);
    if (d == null) d = templates.get(0).copy();
    // An empty saved selection is the result of “取消全选”, not a missing layer.
    if (state == null || !state.containsKey("selected") || (!sel.isEmpty() && d.find(sel) == null))
      first();
    buildUi();
    rebuild(false);
    if (Build.VERSION.SDK_INT >= 33)
      getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::navigateBack);
  }

  @Override
  public Object onRetainNonConfigurationInstance() {
    return new History(past, future);
  }

  @Override
  protected void onSaveInstanceState(Bundle b) {
    saveDraft.run();
    b.putString("selected", sel);
    b.putInt("tab", tab);
    b.putString("filter", filter);
    b.putString("query", query);
    b.putStringArrayList("picks", new ArrayList<>(multi));
    b.putLong("mock", mock);
    b.putString("sample", sample);
    b.putInt("inspector", inspector);
    b.putBoolean("preview", clean);
    b.putBoolean("bright", bright);
    storeFiles(b);
    super.onSaveInstanceState(b);
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (d == null) return;
    started = true;
    handler.removeCallbacks(tick);
    tick.run();
    canvas.invalidate();
  }

  @Override
  protected void onPause() {
    started = false;
    handler.removeCallbacks(tick);
    handler.removeCallbacks(saveDraft);
    saveDraft.run();
    super.onPause();
  }

  @Override
  protected void onDestroy() {
    if (importSheet != null) importSheet.dismiss();
    handler.removeCallbacksAndMessages(null);
    super.onDestroy();
  }

  @Override
  public void onBackPressed() {
    navigateBack();
  }

  void navigateBack() {
    if (clean) {
      preview();
      return;
    }
    if (tab != 0) {
      go(0);
      return;
    }
    finish();
  }

  void buildUi() {
    FrameLayout frame = new FrameLayout(this);
    frame.setBackgroundColor(BASE);
    setInsets(frame);
    int sw = getResources().getConfiguration().screenWidthDp;
    split =
        sw >= 620
            && (getResources().getConfiguration().orientation
                    == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                || sw >= 840);
    main = box(split ? H : V);
    frame.addView(
        main,
        new FrameLayout.LayoutParams(
            Math.min(px(split ? 1120 : 650), getResources().getDisplayMetrics().widthPixels),
            F,
            Gravity.CENTER_HORIZONTAL));
    int margin = sw < 360 || split ? 12 : 16;
    main.setPadding(px(margin), 0, px(margin), px(6));
    if (split) {
      left = flex(main, box(V), F);
      right = add(main, box(V), 0, F, 1, 0, 14);
      left.setGravity(Gravity.CENTER_VERTICAL);
      right.setPadding(0, px(8), 0, 0);
    } else left = right = main;
    top = add(left, box(H), F, 62);
    LinearLayout names = flex(top, box(V), W);
    title = block(names, text("雾时", 23, TEXT, true), 0);
    title.setSingleLine();
    subtitle = block(names, text("", 11, SUB, false), 2);
    subtitle.setSingleLine();
    subtitle.setEllipsize(TextUtils.TruncateAt.END);
    click(names, this::designMenu);
    undo = add(top, iconButton(R.drawable.i_undo, "撤销", () -> restore(past, future)), 40, 40);
    redo = add(top, iconButton(R.drawable.i_redo, "重做", () -> restore(future, past)), 40, 40);
    add(top, pill(R.drawable.i_save, "保存", BLUE, SOFT, this::saveMenu), 78, 38, 0, 0, 5);
    canvas = add(left, new SceneView(this), F, 192);
    tools = add(left, box(H), F, 53);
    tabs = add(right, box(H), F, 43);
    shape(tabs, 0xffe7ebf4, 22);
    pad(tabs, 4, 4);
    scroll = add(right, new ScrollView(this), F, 0, 1, 0, 0);
    scroll.setVerticalScrollBarEnabled(false);
    content = box(V);
    scroll.addView(content, new ScrollView.LayoutParams(F, W));
    content.setPadding(0, px(7), 0, px(13));
    bottom = add(right, box(H), F, 61);
    bottom.setBackgroundColor(BASE);
    setContentView(frame);
    main.addOnLayoutChangeListener(
        (v, a, b, c, e, f, g, h, i) -> {
          if (c - a != h - f || e - b != i - g) canvasSize();
        });
  }

  void canvasSize() {
    int width = left.getWidth() - left.getPaddingLeft() - left.getPaddingRight(),
        height = main.getHeight();
    if (width < 1 || height < 1) return;
    boolean tiny = height < px(split ? 232 : 465);
    int hh =
        clean
            ? Math.max(px(120), height - px(185))
            : Math.max(px(82), Math.min((int) (height * .38), height - px(385)));
    if (split) hh = Math.max(px(70), height - px(tiny ? 65 : 125));
    int target = Math.min(hh, Math.round(width * d.height / d.width));
    ViewGroup.LayoutParams lp = canvas.getLayoutParams();
    if (lp.height != target) {
      lp.height = target;
      canvas.setLayoutParams(lp);
    }
    top.setVisibility(tiny ? GONE : VISIBLE);
  }

  static final int GONE = View.GONE, VISIBLE = View.VISIBLE;

  void header() {
    title.setText("雾时");
    subtitle.setText(d.name + "   /   小米主题 4×2");
    for (View b : new View[] {undo, redo}) {
      b.setEnabled(b == undo ? !past.isEmpty() : !future.isEmpty());
      b.setAlpha(b.isEnabled() ? 1 : .28f);
    }
    canvasSize();
  }

  void bar() {
    tools.removeAllViews();
    tabs.removeAllViews();
    bottom.removeAllViews();
    if (clean) {
      add(tools, pill(R.drawable.i_back, "编辑", BLUE, SOFT, this::preview), 78, 36);
      flex(tools, pill(R.drawable.i_clock, "预览数据", TEXT, 0, this::samples), 38);
      add(tools, pill(R.drawable.i_photo, "导出图片", TEXT, WHITE, this::exportImage), 96, 36);
    } else {
      toolbar(R.drawable.i_photo, "壁纸", false, this::paper);
      toolbar(R.drawable.i_grid, "网格", grid > 0, this::gridMenu);
      toolbar(R.drawable.i_size, "尺寸", false, this::sizeMenu);
      toolbar(R.drawable.i_eye, "预览", false, this::preview);
    }
    String[] labels = {"模板", "图层", "字效", "设置"};
    int[] icons = {
      R.drawable.i_dots, R.drawable.i_layers, R.drawable.i_swatch, R.drawable.i_slider
    };
    for (int i = 0; i < 4; i++) {
      final int t = i;
      flex(
          tabs,
          pill(icons[i], labels[i], tab == i ? BLUE : SUB, tab == i ? WHITE : 0, () -> go(t)),
          F);
    }
    tabs.setVisibility(clean ? GONE : VISIBLE);
    add(
        bottom,
        pill(R.drawable.i_folder, "作品", TEXT, WHITE, this::designMenu),
        split ? 71 : 82,
        46);
    add(
        bottom,
        pill(R.drawable.i_plus, "元素", BLUE, SOFT, this::addMenu),
        split ? 67 : 73,
        46,
        0,
        0,
        7);
    add(
        bottom,
        pill(
            R.drawable.i_home,
            "导出主题",
            WHITE,
            BLUE,
            this::install),
        0,
        46,
        1,
        0,
        7);
  }

  void toolbar(int ico, String title, boolean active, Runnable f) {
    add(
        tools,
        pill(ico, title, active ? BLUE : SUB, active ? SOFT : WHITE, f),
        0,
        36,
        1,
        0,
        tools.getChildCount() > 0 ? 6 : 0);
  }

  void go(int t) {
    clean = false;
    tab = t;
    rebuild(false);
    if (started) {
      handler.removeCallbacks(tick);
      tick.run();
    }
  }

  void preview() {
    clean = !clean;
    rebuild(false);
  }

  void rebuild(boolean keep) {
    content.removeAllViews();
    header();
    bar();
    canvas.invalidate();
    if (clean) previewPanel();
    else if (tab == 0) gallery();
    else if (tab == 1) layers();
    else if (tab == 2) properties();
    else settings();
    // Leave a retained scroll position in place through the next layout pass.
    if (!keep) scroll.scrollTo(0, 0);
  }

  Data data(Design a) {
    Data data = new Data(this, a, mock > 0 ? mock : System.currentTimeMillis());
    data.sampleWeather = sample == null ? SampleWeather.DEFAULT : sample;
    return data;
  }

  boolean lightPaper() {
    return d.wallpaper.isEmpty() ? wall == 5 : bright;
  }

  Art art(Design a) {
    return new Art(this, a, data(a), lightPaper());
  }

  // Never retain an Activity or place a large edit history in a saved-state transaction.
  static final class History {
    final ArrayDeque<Scene> past, future;
    History(ArrayDeque<Scene> past, ArrayDeque<Scene> future) {
      this.past = past;
      this.future = future;
    }
  }

  static final class Scene {
    final Design choice;
    final String chosen;
    final LinkedHashSet<String> picks;
    Scene(PreviewActivity editor) {
      choice = editor.d.copy();
      chosen = editor.sel;
      picks = new LinkedHashSet<>(editor.multi);
    }
  }

  void before() {
    past.addLast(new Scene(this));
    while (past.size() > 65) past.removeFirst();
    future.clear();
    header();
  }

  void restore(ArrayDeque<Scene> a, ArrayDeque<Scene> b) {
    if (a.isEmpty()) return;
    b.addLast(new Scene(this));
    Scene q = a.removeLast();
    d = q.choice;
    sel = q.chosen;
    multi.clear();
    multi.addAll(q.picks);
    persist();
    rebuild(true);
  }

  void change(Runnable r) {
    before();
    r.run();
    persist();
    rebuild(true);
  }

  void persist() {
    handler.removeCallbacks(saveDraft);
    handler.postDelayed(saveDraft, 450);
    header();
    canvas.invalidate();
    if (started) {
      handler.removeCallbacks(tick);
      tick.run();
    }
  }

  Layer selected() {
    return d.find(sel);
  }

  void first() {
    sel = d.layers.isEmpty() ? "" : d.layers.get(0).uid;
    multi.clear();
    inspector = 0;
  }

  void select(Layer l, boolean group) {
    if (!multi.contains(l.uid) || !group) multi.clear();
    sel = l.uid;
    if (group && !l.group.isEmpty())
      for (Layer a : d.layers) if (a.group.equals(l.group)) multi.add(a.uid);
    canvas.invalidate();
  }

  List<Layer> marked() {
    ArrayList<Layer> r = new ArrayList<>();
    for (Layer l : d.layers) if (l.uid.equals(sel) || multi.contains(l.uid)) r.add(l);
    return r;
  }

  void openLayer() {
    inspector = 0;
    go(2);
  }

  void finishGesture() {
    persist();
    rebuild(true);
  }

  String tag(Design a) {
    return a.id.isEmpty() ? a.family + "/" + a.name : a.id;
  }

  boolean star(Design a) {
    return prefs().getBoolean("fav/" + tag(a), false);
  }

  void favourite(Design a) {
    prefs().edit().putBoolean("fav/" + tag(a), !star(a)).apply();
    rebuild(true);
  }

  void load(Design a) {
    loadDesign(a);
    rebuild(true);
  }

  private void loadDesign(Design a) {
    before();
    Design prev = d;
    d = a.copy();
    if (a.id.isEmpty()) {
      d.city = prev.city;
      d.backupCity = prev.backupCity;
      d.zone = prev.zone;
      d.fahrenheit = prev.fahrenheit;
      d.wallpaper = prev.wallpaper;
      d.photoX = prev.photoX;
      d.photoY = prev.photoY;
      d.photoZoom = prev.photoZoom;
      if (a.ink.equals("auto")) d.ink = prev.ink;
    }
    first();
    prefs().edit().putLong("recent/" + tag(a), System.currentTimeMillis()).apply();
    persist();
  }

  void gallery() {
    chips(
        content,
        String.join("|", FILTERS),
        String.join("|", FILTERS),
        filter,
        v -> {
          filter = v;
          query = "";
          rebuild(false);
        });
    List<Design> list = new ArrayList<>();
    if (!filter.equals("我的")) list.addAll(templates);
    if ((!query.isEmpty() && filter.equals("全部"))
        || Arrays.asList("我的", "收藏", "最近").contains(filter)) list.addAll(Store.all(this));
    list.removeIf(
        a -> {
          boolean foreign = a.family.matches("^(苹果|三星|谷歌) .*");
          return filter.equals("国内") && foreign
              || filter.equals("海外") && !foreign
              || filter.equals("收藏") && !star(a)
              || filter.equals("最近") && !prefs().contains("recent/" + tag(a))
              || !(a.family + a.name)
                  .toLowerCase(Locale.ROOT)
                  .contains(query.toLowerCase(Locale.ROOT));
        });
    if (filter.equals("最近"))
      list.sort(
          (a, b) ->
              Long.compare(
                  prefs().getLong("recent/" + tag(b), 0), prefs().getLong("recent/" + tag(a), 0)));
    if (!query.isEmpty())
      line(
          content,
          "清除筛选",
          query,
          () -> {
            query = "";
            rebuild(false);
          });
    if (list.isEmpty()) {
      note(content, "这里还没有样式。点爱心收藏模板，或点右上角保存自己的排版。");
      block(content, button("从空白画布开始", false, this::blank), 10);
      return;
    }
    LinearLayout row = null;
    for (int i = 0; i < list.size(); i++) {
      if (i % 2 == 0) row = block(content, box(H), 9);
      final Design a = list.get(i);
      boolean yes = tag(d).equals(tag(a));
      int preset=templates.indexOf(a);
      final int palette=preset<0?0:new int[]{0,5,4,3,2,4,0,5,1}[preset];
      LinearLayout tile = add(row, box(V), 0, W, 1, 0, (i % 2) * 10);
      GradientDrawable bg = bg(WHITE, 18);
      if (yes) bg.setStroke(px(2), BLUE);
      tile.setBackground(bg);
      tile.setPadding(px(5), px(5), px(5), px(1));
      View pic =
          add(
              tile,
              new View(this) {
                Art painter;

                @Override
                protected void onDraw(Canvas c) {
                  int hold = c.save();
                  int w = getWidth(), h = getHeight();
                  Path path = new Path();
                  path.addRoundRect(new RectF(0, 0, w, h), px(13), px(13), Path.Direction.CW);
                  c.clipPath(path);
                  SceneView.wall(c, w, h, palette);
                  float z = Math.min(w / a.width, h / a.height);
                  c.translate((w - z * a.width) / 2, (h - z * a.height) / 2);
                  c.scale(z, z);
                  if (painter == null) {
                    Data t =
                        new Data(
                            PreviewActivity.this,
                            a,
                            LocalDate.now()
                                .atTime(2, 8)
                                .atZone(ZoneId.systemDefault())
                                .toInstant()
                                .toEpochMilli());
                    t.sampleWeather = "晴 23°";
                    Design miniature = a.copy();
                    miniature.wallpaper = "";
                    painter =
                        new Art(PreviewActivity.this, miniature, t, palette == 5);
                  }
                  painter.paint(c, false);
                  c.restoreToCount(hold);
                }
              },
              F,
              Math.min(
                  123,
                  Math.round(
                      getResources().getConfiguration().screenWidthDp * (split ? .105f : .215f))));
      LinearLayout info = add(tile, box(H), F, 36);
      info.setPadding(px(7), 0, 0, 0);
      TextView label =
          flex(info, text(a.id.isEmpty() ? a.family : a.name, 12, yes ? BLUE : TEXT, true), F);
      label.setSingleLine();
      label.setEllipsize(TextUtils.TruncateAt.END);
      add(
              info,
              icon(
                  star(a) ? R.drawable.i_check : R.drawable.i_heart,
                  star(a) ? BLUE : 0xff9ca5b8,
                  "收藏" + a.name,
                  9),
              36,
              36)
          .setOnClickListener(v -> favourite(a));
      tile.setContentDescription("模板 " + a.family + " " + a.name);
      click(tile, () -> load(a));
      tile.setOnLongClickListener(
          v -> {
            templateMenu(a);
            return true;
          });
    }
    if (list.size() % 2 != 0) add(row, new View(this), 0, 1, 1, 0, 10);
    note(content, "长按模板可混搭字体、配色和图层。缩略图使用示例时间和天气。");
  }

  void templateMenu(Design a) {
    Sheet s = new Sheet(a.name + "  /  " + a.family);
    s.option("套用全部", "可撤销", () -> load(a));
    s.option(star(a) ? "取消收藏" : "加入收藏", "", () -> favourite(a));
    s.option("插入整组", "作为片段插入画布", () -> insertGroup(a));
    s.option("只取字体", "保留位置", () -> borrow(a, true));
    s.option("只取颜色和材质", "保留位置", () -> borrow(a, false));
    s.option(
        "插入一层",
        "混搭排版",
        () -> {
          Sheet pick = new Sheet("从" + a.name + "添加");
          for (Layer q : a.layers)
            pick.option(
                q.description(),
                data(a).text(q),
                () -> {
                  Layer item = q.copy();
                  item.x = item.x * d.width / a.width;
                  item.y = item.y * d.height / a.height;
                  insert(item);
                });
          pick.show();
        });
    if (!a.id.isEmpty()) {
      s.option(
          "重命名",
          "",
          () ->
              input(
                  "样式名称",
                  a.name,
                  "名称",
                  n -> {
                    if (!n.isEmpty()) {
                      a.name = cut(n, 32);
                      Store.save(this, a);
                      if (a.id.equals(d.id)) {
                        d.name = a.name;
                        persist();
                      }
                      rebuild(true);
                    }
                  }));
      s.option("历史版本", "最近 10 次", () -> versions(a));
      s.option(
          "移到回收站",
          "桌面副本不受影响",
          () -> {
            Store.trash(this, a);
            if (d.id.equals(a.id)) d.id = "";
            rebuild(true);
          });
    }
    s.option("导出分享文件", "自动去除个人数据", () -> exportZip(Collections.singletonList(a), false));
    s.show();
  }

  String cut(String s, int len) {
    return s.length() > len ? s.substring(0, len) : s;
  }

  void borrow(Design a, boolean fonts) {
    change(() -> borrowInto(d, a, fonts));
    toast("已混搭，可撤销");
  }

  void borrowInto(Design dest, Design a, boolean fonts) {
    for (Layer l : dest.layers) {
      Layer src = null;
      for (Layer q : a.layers) {
        if (q.type.equals(l.type)) {
          src = q;
          break;
        }
        if (src == null && Design.clock(q.type) == Design.clock(l.type)) src = q;
      }
      if (src == null) continue;
      if (fonts) {
        l.font = src.font;
        l.fontFile = src.fontFile;
        l.weight = src.weight;
        l.italic = src.italic;
      } else copyMaterial(src, l);
    }
    if (!fonts) {
      dest.dark = a.dark;
      dest.light = a.light;
    }
  }

  void saveFragment(List<Layer> pick) {
    if (pick.isEmpty()) return;
    Design clip = new Design();
    clip.width = d.width;
    clip.height = d.height;
    for (Layer l : pick) clip.layers.add(l.copy());
    input(
        "把所选图层存为作品",
        "片段 · " + pick.get(0).description(),
        "片段名称",
        n -> {
          if (n.isEmpty()) {
            toast("名称不能为空");
            return;
          }
          clip.name = cut(n, 32);
          clip.family = "我的";
          Store.save(this, clip);
          toast("已保存。在「我的」里长按作品可插入整组");
        });
  }

  void insertGroup(Design a) {
    if (a.layers.isEmpty() || a.layers.size() + d.layers.size() > Design.LIMIT) {
      toast("没有可插入的内容或超出图层上限");
      return;
    }
    before();
    multi.clear();
    String group = a.layers.size() > 1 ? Design.uuid() : "";
    float k = Math.min(d.width / a.width, d.height / a.height);
    for (Layer l : a.layers) {
      Layer newLayer = l.copy();
      newLayer.uid = Design.uuid();
      newLayer.group = group;
      newLayer.locked = false;
      newLayer.x = d.width / 2 + k * (l.x - a.width / 2);
      newLayer.y = d.height / 2 + k * (l.y - a.height / 2);
      newLayer.maxWidth *= k;
      newLayer.size = clamp(l.size * k, 5, 300);
      newLayer.spacing *= k;
      d.layers.add(newLayer);
      multi.add(newLayer.uid);
    }
    sel = multi.iterator().next();
    persist();
    go(1);
  }

  void copyMaterial(Layer s, Layer l) {
    l.material = s.material;
    l.color = s.color;
    l.color2 = s.color2;
    l.alpha = s.alpha;
    l.gradient = s.gradient;
    l.shadow = s.shadow;
    l.stroke = s.stroke;
    l.shine = s.shine;
    l.blur = s.blur;
  }

  Layer styleBrush;

  void saveMenu() {
    if (d.layers.isEmpty()) {
      toast("先添加一个元素");
      return;
    }
    if (d.id.isEmpty()) {
      saveAs();
      return;
    }
    Sheet s = new Sheet("保存样式");
    s.option(
        "更新当前样式",
        d.name,
        () -> {
          Store.save(this, d);
          persist();
          toast("已更新，请重新导出并导入主题");
        });
    s.option("另存为", "保留原版", this::saveAs);
    s.show();
  }

  void saveAs() {
    input(
        "保存到我的样式",
        cut(d.name, 26) + (d.id.isEmpty() ? "" : " 副本"),
        "样式名称",
        n -> {
          if (n.isEmpty()) {
            toast("名称不能为空");
            return;
          }
          before();
          d.id = "";
          d.name = cut(n, 32);
          Store.save(this, d);
          filter = "我的";
          query = "";
          persist();
          go(0);
          toast("已保存到我的样式");
        });
  }

  void versions(Design a) {
    Sheet s = new Sheet("历史版本");
    int i = 0;
    for (Design q : Store.history(this, a.id))
      s.option("之前第 " + (++i) + " 版", q.name + "   " + q.layers.size() + " 层", () -> load(q));
    if (i == 0) note(s.body, "更新同名样式后，旧版本会出现在这里。");
    s.show();
  }

  void designMenu() {
    Sheet m = new Sheet("我的作品");
    m.option(
        "我的样式",
        Store.all(this).size() + " 个，长按可管理",
        () -> {
          filter = "我的";
          query = "";
          go(0);
        });
    m.option("新建空白画布", "", this::blank);
    m.option(
        "搜索模板",
        "品牌、系统或名称",
        () ->
            input(
                "搜索模板",
                query,
                "如 小米、华为、Pixel",
                q -> {
                  query = q;
                  filter = "全部";
                  go(0);
                }));
    m.option("导出小米主题", "桌面时钟 · MTZ", this::install);
    m.option("从文件导入", "兼容旧版作品和备份", () -> chooseFile(LOAD));
    m.option("导出当前作品", "不含城市、壁纸和个人素材", () -> exportZip(Collections.singletonList(d), false));
    m.option(
        "备份样式库",
        "含字体、城市和参考壁纸",
        () -> {
          List<Design> a = Store.all(this);
          if (a.isEmpty()) {
            toast("请先保存样式");
            return;
          }
          backupMenu(a);
        });
    m.option("回收站", Store.list(this, "trash/").size() + " 个", this::trash);
    m.show();
  }

  void backupMenu(List<Design> all) {
    Sheet sheet = new Sheet("备份 " + all.size() + " 个样式");
    note(sheet.body, "备份包含城市、动作和个人素材，请妥善保管。草稿、桌面位置、历史和回收站不在备份内。");
    if (all.size() > 128)
      note(sheet.body, "超过 128 件的备份请用 1.0.7 或更高版本导入。旧版请选分批备份。");
    if (all.size() > 1) {
      note(sheet.body, "分批按「我的」中最近保存的顺序选择。自动换版关联仅在两个作品都选中时保留。");
      sheet.option("分批备份", "自选起止序号", () -> input(
          "备份范围 · 共 " + all.size() + " 件", "1-" + Math.min(128, all.size()),
          "例如 1-100 或 101", range -> {
            try {
              String[] pair = range.trim().split("[-至]", -1);
              int first = Integer.parseInt(pair[0].trim());
              int last = pair.length == 1 ? first : Integer.parseInt(pair[1].trim());
              if (pair.length > 2 || first < 1 || last < first || last > all.size()
                  || last - first >= Archive.MAX_BACKUP_STYLES) throw new NumberFormatException();
              List<Design> part = all.subList(first - 1, last);
              confirm("备份第 " + first + " 至 " + last + " 件",
                  "从「" + part.get(0).name + "」到「" + part.get(part.size() - 1).name
                      + "」，共 " + part.size() + " 件。", "保存备份",
                  () -> exportZip(part, true, "雾时备份-" + first + "-" + last + ".zip"));
            } catch (NumberFormatException invalid) {
              toast("请填写有效序号，每批最多 " + Archive.MAX_BACKUP_STYLES + " 件");
              backupMenu(all);
            }
          }));
    }
    if (all.size() <= Archive.MAX_BACKUP_STYLES)
      sheet.action("保存备份", () -> exportZip(all, true));
    else note(sheet.body, "每批最多 " + Archive.MAX_BACKUP_STYLES + " 件，请分批备份。");
    sheet.show();
  }

  void trash() {
    Sheet s = new Sheet("回收站");
    List<Design> a = Store.list(this, "trash/");
    if (a.isEmpty()) note(s.body, "还没有移除的样式。");
    else note(s.body, "点名称恢复到「我的」。");
    for (Design q : a)
      s.option(
          q.name,
          android.text.format.DateFormat.format(
                      "MM-dd HH:mm", Store.lib(this).getLong("at/" + q.id, 0))
                  .toString()
              + "  恢复",
          () -> {
            Store.save(this, q);
            toast("已恢复");
            filter = "我的";
            go(0);
          });
    if (!a.isEmpty())
      s.action(
          "清空回收站", () -> confirm("永久删除", "这会移除回收站里的样式与历史版本。", "删除", () -> Store.clearTrash(this)));
    s.show();
  }

  void blank() {
    before();
    Design b = new Design();
    b.name = "新排版";
    b.city = d.city;
    b.backupCity = d.backupCity;
    b.wallpaper = d.wallpaper;
    b.ink = d.ink;
    b.photoX = d.photoX;
    b.photoY = d.photoY;
    b.photoZoom = d.photoZoom;
    b.zone = d.zone;
    b.fahrenheit = d.fahrenheit;
    d = b;
    first();
    persist();
    go(1);
  }

  void insert(Layer l) {
    if (d.layers.size() >= Design.LIMIT) {
      toast("单个画布最多 " + Design.LIMIT + " 个元素");
      return;
    }
    before();
    l.uid = Design.uuid();
    l.group = "";
    l.locked = false;
    l.hidden = false;
    d.layers.add(l);
    select(l, false);
    persist();
    openLayer();
  }

  void addMenu() {
    Sheet m = new Sheet("添加元素");
    LinearLayout row = null;
    int k = 0;
    for (int i = 0; i < Design.TYPES.length; i++) {
      if (i == 0 || i == 10 || i == 18 || i == 33) {
        cap(m.body, i == 0 ? "时间" : i == 10 ? "日期与时区" : i == 18 ? "天气与城市" : "自定义");
        k = 0;
      }
      if (k % 3 == 0) row = block(m.body, box(H), 6);
      String t = Design.TYPES[i];
      if (t.equals("alarm")) continue;
      TextView b =
          button(
              Design.NAMES[i],
              false,
              () -> {
                m.dismiss();
                chooseAdd(t);
              });
      b.setTextSize(13);
      pad(b, 1, 0);
      add(row, b, 0, 43, 1, 0, k % 3 == 0 ? 0 : 6);
      k++;
      if ((i == 9 || i == 17 || i == 32 || i == 33) && k % 3 != 0) {
        int gaps = 3 - k % 3;
        while (gaps-- > 0) add(row, new View(this), 0, 1, 1, 0, 6);
      }
    }
    note(m.body, "同一类元素可以添加多次，分别指定字体、颜色或时区。");
    m.show();
  }

  void chooseAdd(String type) {
    if (Design.weather(type)) {
      ArrayList<Layer> existing = new ArrayList<>();
      for (Layer l : d.layers) if (type.equals(l.type) && !l.hidden) existing.add(l);
      if (!existing.isEmpty()) {
        Sheet s = new Sheet("已有" + Design.title(type) + "图层");
        note(s.body, "修改已有图层可以保留位置和字效。桌面天气跟随小米天气。");
        for (Layer l : existing) {
          s.option(
              "编辑第 " + (d.layers.indexOf(l)+1) + " 层 " + Design.title(type),
              "小米天气",
              () -> {
                select(l, false);
                openLayer();
              });
        }
        s.action("再添加一层", () -> addLayer(type));
        s.show();
        return;
      }
    }
    addLayer(type);
  }

  // Reserve room for the icon even before a weather reading becomes available.
  void placeWeather(Layer l, Art art) {
    if (d.layers.isEmpty()) return;
    RectF bounds = art.bounds(l);
    float hw = Math.min(d.width * .46f, Math.max(bounds.width() / 2, l.size * 1.9f) + 3);
    float hh = Math.min(d.height * .46f, Math.max(bounds.height() / 2, l.size * .53f) + 3);
    float step = Math.max(3, d.height / 60);
    for (float y = d.height - hh - 1; y >= hh; y -= step) {
      for (float x :
          new float[] {d.width / 2, d.width - hw - 1, hw + 1, d.width * .7f, d.width * .3f}) {
        if (x < hw || x > d.width - hw) continue;
        RectF slot = new RectF(x - hw, y - hh, x + hw, y + hh);
        boolean clear = true;
        for (Layer other : d.layers)
          if (!other.hidden && RectF.intersects(slot, art.bounds(other))) {
            clear = false;
            break;
          }
        if (clear) {
          l.x = x;
          l.y = y;
          return;
        }
      }
    }
  }

  void addLayer(String t) {
    Layer l = new Layer();
    l.type = t;
    l.size = Design.clock(t) ? Math.min(62, d.height * .36f) : Math.min(19, d.height * .16f);
    if (t.equals("custom")) {
      l.size = 22;
      l.format = "MMM d  HH:mm";
    }
    l.maxWidth = d.width * .82f;
    l.x = d.width / 2;
    l.y = d.height / 2;
    l.weight = 580;
    Art art = art(d);
    if (!d.layers.isEmpty())
      for (float pos : new float[] {.85f, .17f, .5f, .3f, .7f}) {
        boolean ok = true;
        float y = d.height * pos;
        for (Layer a : d.layers) {
          RectF r = art.bounds(a);
          if (y > r.top - l.size * .5f && y < r.bottom + l.size * .5f) ok = false;
        }
        if (ok) {
          l.y = y;
          break;
        }
      }
    if (Design.weather(t)) placeWeather(l, art);
    l.action =
        Design.weather(t) ? "weather" : Design.clock(t) || t.equals("alarm") ? "clock" : "calendar";
    insert(l);
    if (t.equals("custom")) customFormat(l);
  }

  void layers() {
    LinearLayout h = block(content, box(H), 0);
    flex(h, text("图层  " + d.layers.size(), 16, TEXT, true), 44);
    if (!d.layers.isEmpty()) add(h, button("批量操作", false, this::batch), 93, 38);
    if (d.layers.isEmpty()) {
      note(content, "点击底部「元素」，开始自由排版。");
      return;
    }
    Data values = data(d);
    for (int i = d.layers.size() - 1; i >= 0; i--) {
      Layer l = d.layers.get(i);
      boolean sel1 = sel.equals(l.uid) || multi.contains(l.uid);
      LinearLayout row = add(content, box(H), F, 57, 0, 6, 0);
      shape(row, sel1 ? SOFT : WHITE, 17);
      pad(row, 5, 0);
      ImageView check =
          add(
              row,
              icon(
                  sel1 ? R.drawable.i_check : R.drawable.i_layers,
                  sel1 ? BLUE : SUB,
                  "选择" + l.description(),
                  10),
              39,
              39);
      click(
          check,
          () -> {
            multi.add(sel);
            if (!multi.remove(l.uid)) {
              multi.add(l.uid);
              sel = l.uid;
            } else if (sel.equals(l.uid)) sel = multi.isEmpty() ? "" : multi.iterator().next();
            multi.remove("");
            rebuild(true);
          });
      LinearLayout info = flex(row, box(V), W);
      String value = values.text(l);
      TextView label =
          block(
              info,
              label(
                  l.description()
                      + (l.group.isEmpty() ? "" : "  ·  组合")
                      + (l.locked ? "  ·  锁定" : "")),
              0);
      TextView desc =
          block(
              info,
              text(
                  l.hidden
                      ? "已隐藏"
                      : !values.visible(l) ? "显示条件未满足" : value.isEmpty() ? "暂无数据" : value,
                  12,
                  SUB,
                  false),
              2);
      desc.setSingleLine();
      desc.setEllipsize(TextUtils.TruncateAt.END);
      Runnable select =
          () -> {
            select(l, false);
            openLayer();
          };
      click(row, select);
      ImageView eye =
          add(
              row,
              iconButton(R.drawable.i_eye, "切换可见性", () -> change(() -> l.hidden = !l.hidden)),
              40,
              40);
      eye.setAlpha(l.hidden ? .3f : 1);
      add(row, iconButton(R.drawable.i_more, l.description() + "更多", () -> layerMenu(l)), 41, 41);
    }
    note(content, "点左侧勾选多个图层，点名称编辑。组合后可在画布上一起移动。");
  }

  void batch() {
    List<Layer> set = marked();
    Sheet s = new Sheet("已选 " + set.size() + " 层");
    if (!d.layers.isEmpty())
      s.option(
          "全选",
          "",
          () -> {
            for (Layer a : d.layers) multi.add(a.uid);
            sel = d.layers.get(0).uid;
            rebuild(true);
          });
    s.option(
        "取消全选",
        "",
        () -> {
          multi.clear();
          sel = "";
          rebuild(true);
        });
    if (!set.isEmpty()) {
      if (set.size() > 1)
        s.option(
            "编组",
            "一起拖动和缩放",
            () ->
                change(
                    () -> {
                      String id = Design.uuid();
                      for (Layer a : set) a.group = id;
                    }));
      s.option("保存为片段", "加入我的样式", () -> saveFragment(set));
      s.option(
          "解散组合",
          "",
          () ->
              change(
                  () -> {
                    for (Layer a : set) a.group = "";
                  }));
      s.option(
          "锁定位置",
          "",
          () ->
              change(
                  () -> {
                    for (Layer a : set) a.locked = true;
                  }));
      s.option(
          "解除锁定",
          "",
          () ->
              change(
                  () -> {
                    for (Layer a : set) a.locked = false;
                  }));
      if (set.size() > 1) {
        s.option("水平居中", "", () -> align(set, true, false));
        s.option("垂直居中", "", () -> align(set, false, false));
        if (set.size() > 2) {
          s.option("横向等间距", "", () -> align(set, true, true));
          s.option("纵向等间距", "", () -> align(set, false, true));
        }
        s.option(
            "同步选中层字效",
            "使用当前层样式",
            () ->
                change(
                    () -> {
                      Layer l = selected();
                      for (Layer a : set)
                        if (l != null) {
                          copyMaterial(l, a);
                          a.font = l.font;
                          a.fontFile = l.fontFile;
                          a.weight = l.weight;
                        }
                    }));
      }
      s.option(
          "删除所选",
          "可撤销",
          () ->
              change(
                  () -> {
                    d.layers.removeAll(set);
                    first();
                  }));
    }
    s.show();
  }

  void align(List<Layer> set, boolean x, boolean distribute) {
    set.removeIf(l -> l.locked);
    if (set.isEmpty()) return;
    before();
    art(d).fixPositions();
    Art a = art(d);
    set.sort(Comparator.comparingDouble(l -> x ? l.x : l.y));
    float start = Float.MAX_VALUE, end = -Float.MAX_VALUE, space = 0;
    for (Layer l : set) {
      RectF b = a.bounds(l);
      start = Math.min(start, x ? b.left : b.top);
      end = Math.max(end, x ? b.right : b.bottom);
      space += x ? b.width() : b.height();
    }
    float gap = (end - start - space) / Math.max(1, set.size() - 1), next = start;
    for (Layer l : set) {
      RectF r = a.bounds(l);
      float extent = x ? r.width() : r.height();
      float p = distribute ? next + extent / 2 : (start + end) / 2;
      if (x) l.x = clamp(p, 0, d.width);
      else l.y = clamp(p, 0, d.height);
      next += extent + gap;
    }
    persist();
    rebuild(true);
  }

  void layerMenu(Layer l) {
    Sheet s = new Sheet(l.description());
    s.option(
        "重命名",
        "",
        () ->
            input("图层名称", l.label, Design.title(l.type), q -> change(() -> l.label = cut(q, 32))));
    s.option(l.locked ? "解除锁定" : "锁定位置", "", () -> change(() -> l.locked = !l.locked));
    s.option(
        "复制图层",
        "",
        () -> {
          Layer n = l.copy();
          n.y = Math.min(n.y + 22, d.height - 8);
          insert(n);
        });
    s.option("保存为片段", "加入我的样式", () -> saveFragment(Collections.singletonList(l)));
    s.option(
        "吸取样式",
        "颜色、材质、字体",
        () -> {
          styleBrush = l.copy();
          toast("已复制样式");
        });
    if (styleBrush != null)
      s.option(
          "粘贴样式",
          styleBrush.description(),
          () ->
              change(
                  () -> {
                    copyMaterial(styleBrush, l);
                    l.font = styleBrush.font;
                    l.fontFile = styleBrush.fontFile;
                    l.weight = styleBrush.weight;
                    l.italic = styleBrush.italic;
                  }));
    s.option(
        "移到最前",
        "",
        () ->
            change(
                () -> {
                  d.layers.remove(l);
                  d.layers.add(l);
                }));
    s.option(
        "移到最后",
        "",
        () ->
            change(
                () -> {
                  d.layers.remove(l);
                  d.layers.add(0, l);
                }));
    s.option(
        "移动到指定层级",
        "由底到顶",
        () ->
            input(
                "层级 1 到 " + d.layers.size(),
                "" + (d.layers.indexOf(l) + 1),
                "1",
                v -> {
                  try {
                    int i = Integer.parseInt(v);
                    change(
                        () -> {
                          d.layers.remove(l);
                          d.layers.add(Math.max(0, Math.min(i - 1, d.layers.size())), l);
                        });
                  } catch (NumberFormatException e) {
                    toast("请填写层级数字");
                  }
                }));
    if (!l.group.isEmpty())
      s.option(
          "移出组合",
          "",
          () ->
              change(
                  () -> {
                    l.group = "";
                    select(l, false);
                  }));
    s.option(
        "删除图层",
        "可撤销",
        () -> {
          change(
              () -> {
                d.layers.remove(l);
                first();
              });
          go(1);
        });
    s.show();
  }

  private final EnumMap<Finish,Bitmap> finishSwatches=new EnumMap<>(Finish.class);

  void resizeWidth(Layer l,float width) {
    // Keep the same fit factor as the drag handle, even for a capped label.
    if(l.maxWidth>0){
      Art preview=art(d);
      float base=preview.scale(l)<1?l.maxWidth:preview.bounds(l).width();
      float desired=base*width/l.wide;
      l.maxWidth=Math.min(d.width,preview.scale(l)<1?desired:Math.max(l.maxWidth,desired));
    }
    l.wide=width;
  }

  private void sizeControls(LinearLayout p,Layer l) {
    RectF b=art(d).bounds(l);
    float roomX=2*Math.min(l.x,d.width-l.x)-10,roomY=2*Math.min(l.y,d.height-l.y)-10;
    float maxX=l.wide*Math.max(1,roomX/b.width());
    float maxY=l.stretch*Math.max(1,roomY/b.height());
    adjust(p,"数字宽度",l.wide*100,20,Math.min(400,Math.round(maxX*100)),"%",q->resizeWidth(l,q/100f));
    adjust(p,"数字高度",l.stretch*100,20,Math.min(400,Math.round(maxY*100)),"%",q->l.stretch=q/100f);
  }

  private void appearanceTiles(LinearLayout box, Layer layer) {
    Finish[] choices=Finish.values();
    for(int i=0;i<choices.length;i+=4) {
      LinearLayout row=block(box,box(H),6);
      for(int col=0;col<4;col++) {
        Finish finish=choices[i+col];
        boolean active=finish.selected(layer);
        LinearLayout tile=add(row,box(V),0,W,1,0,col==0?0:5);
        tile.setContentDescription("外观 "+finish.label);
        tile.setSelected(active);
        ImageView image=add(tile,new ImageView(this),F,51);
        pad(image,3,3);
        GradientDrawable edge=bg(WHITE,13);
        if(active)edge.setStroke(px(2),BLUE);
        image.setBackground(edge);
        image.setScaleType(ImageView.ScaleType.FIT_XY);
        image.setImageBitmap(finishSwatches.computeIfAbsent(finish,k->k.swatch(this)));
        TextView label=add(tile,text(finish.label,12,active?BLUE:SUB,active),F,22);
        label.setGravity(Gravity.CENTER);
        click(tile, () -> chooseFinish(finish));
      }
    }
  }

  void chooseFinish(Finish finish) {
    List<Layer> targets = marked();
    targets.removeIf(l -> !Design.clock(l.type) || finish.selected(l));
    if (targets.isEmpty()) return;
    change(() -> {
      for (Layer item : targets) {
        finish.apply(item);
        if (finish == Finish.GLASS && d.family.startsWith("苹果")) Finish.glassVariant(item,true);
      }
      if (finish == Finish.GLASS) ClockLayout.fitGlass(d, art(d), targets);
    });
  }

  private void glassOptions(LinearLayout parent,Layer layer) {
    LinearLayout row=block(parent,box(H),6);
    shape(row,GRAY,14);
    pad(row,3,3);
    for(int i=0;i<2;i++){
      boolean ios=i==1;
      TextView option=text(ios?"iOS · 液态":"HyperOS · 柔光",13,SUB,false);
      option.setGravity(Gravity.CENTER);
      option.setSingleLine();
      add(row,option,0,36,1,0,0);
      click(option,()->{
        String material=ios?"liquid":"glass";
        List<Layer> targets=marked();
        targets.removeIf(item->!Design.clock(item.type) ||
            (material.equals(item.material) && "tall".equals(item.font)));
        if(targets.isEmpty())return;
        boolean fontChanged=!"tall".equals(layer.font);
        before();
        for(Layer item:targets)Finish.glassVariant(item,ios);
        refreshGlassOptions(row,ios);
        persist();
        if(fontChanged)rebuild(true);
      });
    }
    refreshGlassOptions(row,"liquid".equals(layer.material));
  }

  private void refreshGlassOptions(LinearLayout row,boolean ios) {
    for(int i=0;i<row.getChildCount();i++){
      TextView option=(TextView)row.getChildAt(i);
      boolean active=i==(ios?1:0);
      option.setSelected(active);
      option.setTextColor(active?BLUE:SUB);
      option.setTypeface(Typeface.create(Typeface.SANS_SERIF,active?620:410,false));
      shape(option,active?WHITE:GRAY,11);
    }
  }

  static final String FONTS = "system|round|tall|matrix|thin|black|mono|serif|condensed|import",
      FONT = "系统默认|柔圆数字|长圆数字|点阵数字|纤细|特粗|等宽|衬线|窄体|导入字体";
  static final String ACTIONS = "edit|clock|calendar|weather|none|app",
      ACT = "打开雾时|闹钟|日历|小米天气|不操作|指定应用";
  static final String WHEN = "always|day|night|weekday|weekend|rain|dry",
      WHEN_NAMES = "始终显示|白天|夜间|周一至周五|周末|下雨时|无雨时";
  static final String INKS = "auto|light|dark|photo|perchar",
      INK_NAMES = "跟随系统壁纸|固定浅色字|固定深色字|按参考图分区|按参考图逐字";

  void properties() {
    Layer l = selected();
    if (l == null) {
      note(content, "在画布上点选元素，或从图层列表中选择。");
      block(content, button("查看图层", false, () -> go(1)), 10);
      return;
    }
    LinearLayout head = block(content, box(H), 0);
    TextView h = flex(head, text(l.description(), 17, TEXT, true), 43);
    h.setSingleLine();
    h.setEllipsize(TextUtils.TruncateAt.END);
    add(
        head,
        iconButton(
            R.drawable.i_copy,
            "复制",
            () -> {
              Layer n = l.copy();
              n.x = Math.min(n.x + 13, d.width);
              n.y = Math.min(n.y + 14, d.height);
              insert(n);
            }),
        40,
        40);
    add(head, iconButton(R.drawable.i_more, "图层选项", () -> layerMenu(l)), 40, 40);
    chips(
        content,
        "0|1|2|3",
        "外观|字体|排版|内容与点击",
        "" + inspector,
        k -> {
          inspector = Integer.parseInt(k);
          rebuild(false);
        });
    LinearLayout p = card(content);
    if (inspector == 0) {
      if(Design.clock(l.type)){
        appearanceTiles(p,l);
        if(Finish.GLASS.selected(l))glassOptions(p,l);
        if(!l.locked)sizeControls(p,l);
      }
      adjust(p,"不透明度",l.alpha*100,0,100,"%",q->l.alpha=q/100f);
      if(ThemeText.system(d,l)) note(p,ThemeText.LIMITS+(Design.clock(l.type)
          ? "本地 HH:mm 可完整导出数字外观。" : ""));
      colorLine(p,"文字颜色",l.color,true,v->l.color=v);
      if(Arrays.asList("flow","duo","gradient","metal","neon").contains(l.material))
        colorLine(p,"第二色",l.color2,false,v->l.color2=v);
      if("auto".equals(l.color))line(p,"自动配色",named(d.ink,INKS,INK_NAMES),this::inkMenu);
      adjust(p,"字号",l.size,5,220,"",q->l.size=q);
      adjust(p,"字重",l.weight/10,10,100,"0",q->l.weight=q*10);
      if(Finish.GLASS.selected(l)||Arrays.asList("relief","flow","gradient","metal","frost").contains(l.material))
        adjust(p,"光线角度",l.gradient,0,360,"°",q->l.gradient=q);
      if(Finish.GLASS.selected(l)||"relief".equals(l.material))
        adjust(p,"高光",l.shine*100,0,100,"%",q->l.shine=q/100f);
      adjust(p,"描边",l.stroke,0,10,"",q->l.stroke=q);
      adjust(p,"阴影",l.shadow,0,18,"",q->l.shadow=q);
      line(p,"字体",named(l.font,FONTS,FONT),()->fonts(l));
    } else if (inspector == 1) {
      line(p, "字体", named(l.font, FONTS, FONT), () -> fonts(l));
      line(p, "导入本地字体", "TTF / OTF", () -> chooseFile(FONT_PICK));
      adjust(p, "字号", l.size, 5, 220, "", q -> l.size = q);
      adjust(p, "字重", l.weight / 10, 10, 100, "0", q -> l.weight = q * 10);
      toggle(p, "斜体", l.italic, x -> change(() -> l.italic = x));
      adjust(p, "字间距", l.spacing, -12, 25, "", q -> l.spacing = q);
      adjust(p, "行间距", l.lineSpacing * 100, 50, 210, "%", q -> l.lineSpacing = q / 100f);
      adjust(p, "倾斜量", l.skew * 100, -60, 60, "%", q -> l.skew = q / 100f);
      note(p,ThemeText.system(d,l) ? ThemeText.LIMITS : "这个格式会把数字字效导出为动态字形。");
    } else if (inspector == 2) {
      note(p, "拖右边蓝条拉宽，拖底边蓝条拉高，拖右下圆点等比缩放。双指可旋转。");
      toggle(p, "锁定位置", l.locked, x -> change(() -> l.locked = x));
      if (!l.locked) {
        adjust(p, "旋转", l.angle, -180, 180, "°", q -> l.angle = q);
        adjust(p, "横向拉伸", l.wide * 100, 20, 400, "%", q -> l.wide = q / 100f);
        adjust(p, "纵向拉伸", l.stretch * 100, 20, 400, "%", q -> l.stretch = q / 100f);
        adjust(p, "宽度上限", l.maxWidth, 0, (int) d.width, "", q -> l.maxWidth = q);
        note(p, "宽度设为 0 时不限制字宽。内容过长时，可以设置上限让文字自动缩小。");
        line(
            p,
            "居中到画布",
            "",
            () ->
                change(
                    () -> {
                      l.x = d.width / 2;
                      l.y = d.height / 2;
                    }));
        line(
            p,
            "恢复形变",
            "",
            () ->
                change(
                    () -> {
                      l.wide = l.stretch = 1;
                      l.angle = l.skew = 0;
                    }));
      }
      String anchors = "center|left|right|top|bottom", an = "中心|左侧|右侧|顶部|底部";
      line(
          p,
          "桌面锚点",
          named(l.anchor, anchors, an),
          () -> choice("调整尺寸时相对哪一侧", anchors, an, l.anchor, v -> change(() -> l.anchor = v)));
      line(p, "网格与吸附", grid == 0 ? "已隐藏" : grid + " 间距", this::gridMenu);
    } else {
      Data values = data(d);
      String value = values.text(l);
      note(p, value.isEmpty() ? "当前暂无内容。没有数据时，桌面会隐藏这一项。" : value);
      String[] choices = formats(l.type);
      if (choices != null)
        line(p, "显示格式", named(l.format, choices[0], choices[1]), () -> format(l, choices));
      if (!l.locked && Arrays.asList("month","sunday","week","three").contains(l.format))
        line(p, "长内容排版", "居中并缩小字号", () -> change(() -> {
          l.x = d.width / 2;
          l.y = d.height / 2;
          l.size = Math.min(17, d.height / 10);
          l.font = "mono";
          l.maxWidth = d.width * .88f;
        }));
      if (Arrays.asList("time", "hour", "minute", "second", "date", "week", "custom", "ampm")
          .contains(l.type))
        line(p, "自定义格式", l.format.isEmpty() ? "默认" : l.format, () -> customFormat(l));
      if (Design.weather(l.type)) note(p, "画布展示示例。添加到小米桌面后读取小米天气，城市和单位跟随系统天气。");
      else {
        line(
            p,
            "时区",
            l.zone.isEmpty() ? "跟随组件" : l.zone,
            () -> zones(l.zone, v -> change(() -> l.zone = v)));
        line(
            p,
            "语言",
            l.locale.isEmpty() ? "默认" : l.locale,
            () ->
                choice(
                    "显示语言",
                    "|zh-CN|zh-TW|en-US|ja-JP|ko-KR|de-DE|fr-FR",
                    "默认|简体中文|繁體中文|English|日本語|한국어|Deutsch|Français",
                    l.locale,
                    x -> change(() -> l.locale = x)));
      }
      line(
          p,
          "何时显示",
          named(l.when, WHEN, WHEN_NAMES),
          () -> choice("显示条件", WHEN, WHEN_NAMES, l.when, k -> change(() -> l.when = k)));
      line(p, "点击动作", named(l.action, ACTIONS, ACT), () -> actions(l));
      if (!l.target.isEmpty()) note(p, l.target);
      toggle(p, "隐藏图层", l.hidden, x -> change(() -> l.hidden = x));
      if (l.type.equals("time")) line(p, "拆分时间", "独立位置和字效", () -> splitTime(l));
      if (l.type.equals("hour") || l.type.equals("minute"))
        line(p, "拆分到每一位", "", () -> splitTime(l));
    }
  }

  void adjust(LinearLayout p, String n, float now, int min, int max, String u, IntConsumer f) {
    slide(
        p,
        n,
        now,
        min,
        max,
        u,
        v -> {
          f.accept(v);
          canvas.invalidate();
        },
        this::before,
        this::persist);
  }

  void fonts(Layer l) {
    Sheet s = new Sheet("选择字体");
    String[] keys = FONTS.split("\\|"), names = FONT.split("\\|");
    for (int i = 0; i < keys.length - 1; i++) {
      String key = keys[i];
      if(("matrix".equals(key)||"tall".equals(key))&&!Design.clock(l.type))continue;
      Layer q = l.copy();
      q.font = key;
      q.weight = key.equals("thin") ? 250 : key.equals("black") ? 900 : 500;
      LinearLayout r = add(s.body, box(H), F, 54);
      pad(r, 6, 0);
      TextView ex = add(r, text("02:11", 26, TEXT, false), 112, F);
      ex.setTypeface(art(d).face(q));
      flex(r, text(names[i], 14, TEXT, false), F);
      if (l.font.equals(key)) add(r, icon(R.drawable.i_check, BLUE, null, 0), 20, 20);
      click(
          r,
          () -> {
            s.dismiss();
            change(
                () -> {
                  l.font = key;
                  l.fontFile = "";
                  l.weight = q.weight;
                });
          });
    }
    String[] list =
        getFilesDir()
            .list((dir, n) -> Design.asset(n) && (n.endsWith(".ttf") || n.endsWith(".otf")));
    if (list != null)
      for (String f : list)
        s.option(
            "本地字体",
            prefs().getString("font/" + f, f.substring(0, Math.min(8, f.length()))),
            () ->
                change(
                    () -> {
                      l.font = "import";
                      l.fontFile = f;
                    }));
    s.action("导入字体", () -> chooseFile(FONT_PICK));
    s.show();
  }

  void colorLine(LinearLayout p, String title, String value, boolean auto, Consumer<String> f) {
    LinearLayout row = block(p, box(H), 9);
    TextView name = flex(row, text(title, 13, SUB, false), 39);
    TextView hex = add(row, text("auto".equals(value) ? "自动反色" : value, 13, BLUE, true), W, 39);
    pad(hex, 5, 0);
    click(row, () -> pickColor(title, value, f));
    LinearLayout dots = box(H);
    add(p, rail(dots), F, 42);
    for (String k :
        new String[] {
          "auto", "#FFFFFF", "#252335", "#8270B4", "#466BBC", "#C94352", "#AC7042", "#307761",
          "#90DEDC", "#EAB6C5", "#FFD673"
        }) {
      if (!auto && k.equals("auto")) continue;
      FrameLayout v = add(dots, new FrameLayout(this), 36, 39);
      View dot = new View(this);
      GradientDrawable g =
          k.equals("auto")
              ? new GradientDrawable(
                  GradientDrawable.Orientation.TL_BR, new int[] {TEXT, TEXT, WHITE, WHITE})
              : bg(Color.parseColor(k), 99);
      g.setShape(GradientDrawable.OVAL);
      g.setStroke(px(1), 0x16000000);
      dot.setBackground(g);
      v.addView(dot, new FrameLayout.LayoutParams(px(24), px(24), Gravity.CENTER));
      if (k.equalsIgnoreCase(value)) {
        GradientDrawable focus = bg(0, 80);
        focus.setStroke(px(2), BLUE);
        View border = new View(this);
        border.setBackground(focus);
        v.addView(border, new FrameLayout.LayoutParams(px(32), px(32), Gravity.CENTER));
      }
      v.setContentDescription(k);
      click(v, () -> change(() -> f.accept(k)));
    }
  }

  void pickColor(String title, String value, Consumer<String> set) {
    Sheet s = new Sheet(title);
    int seed = Color.parseColor(value.equals("auto") ? d.dark : value);
    float[] hsv = new float[3];
    Color.colorToHSV(seed, hsv);
    View sample = add(s.body, new View(this), F, 60, 0, 6, 0);
    shape(sample, seed, 16);
    TextView code =
        block(
            s.body,
            button(
                String.format("#%06X", seed & 0xffffff),
                false,
                () -> {
                  s.dismiss();
                  input(
                      "输入颜色",
                      String.format("#%06X", Color.HSVToColor(hsv) & 0xffffff),
                      "#RRGGBB",
                      n -> {
                        String c = Design.color(n.startsWith("#") ? n : "#" + n, "");
                        if (c.isEmpty()) {
                          toast("请填写六位颜色值");
                          return;
                        }
                        change(() -> set.accept(c));
                      });
                }),
            6);
    for (int i = 0; i < 3; i++) {
      int index = i;
      slide(
          s.body,
          new String[] {"色相", "饱和度", "亮度"}[i],
          i == 0 ? hsv[i] : hsv[i] * 100,
          0,
          i == 0 ? 360 : 100,
          i == 0 ? "°" : "%",
          n -> {
            hsv[index] = index == 0 ? n : n / 100f;
            int c = Color.HSVToColor(hsv);
            shape(sample, c, 16);
            code.setText(String.format("#%06X", c & 0xffffff));
          },
          () -> {},
          () -> {});
    }
    s.action("使用这个颜色", () -> change(() -> set.accept(code.getText().toString())));
    s.show();
  }

  void splitTime(Layer l) {
    if (l.locked) {
      toast("请先解除位置锁定");
      return;
    }
    List<Layer> parts = ClockLayout.split(d, l, art(d), data(d));
    if (parts.isEmpty()) {
      toast("当前格式无法无损拆分，已保留原图层");
      return;
    }
    if (d.layers.size() - 1 + parts.size() > Design.LIMIT) {
      toast("图层已满");
      return;
    }
    before();
    art(d).fixPositions();
    int index = d.layers.indexOf(l);
    d.layers.remove(index);
    d.layers.addAll(index, parts);
    select(parts.get(0), false);
    persist();
    go(1);
  }

  String[] formats(String type) {
    switch (type) {
      case "time":
        return new String[] {
          "|H:mm|hh:mm|h:mm a|HH mm|HH:mm:ss|HH\nmm|HH.mm", "24 小时|不补零|12 小时|带上下午|留空|带秒钟|上下排列|圆点"
        };
      case "hour":
        return new String[] {"|H|h|hh", "24 小时|24 小时不补零|12 小时不补零|12 小时"};
      case "minute":
        return new String[] {"|m|:mm", "两位|不补零|带冒号"};
      case "colon":
        return new String[] {"|·|丨|/| |.", "冒号|中点|竖线|斜线|空白|圆点"};
      case "date":
        return new String[] {
          "|M月d日|yyyy年M月d日|yyyy.MM.dd|MM/dd|dd MMM|MMM d|month|sunday|weekNo|dayNo|holiday",
          "默认|月日|年月日|年.月.日|月/日|日 月|月 日|月历（周一开始）|月历（周日开始）|年内周数|年内天数|放假补班"
        };
      case "week":
        return new String[] {"|EEEE|upper", "简写|完整|英文大写"};
      case "lunar":
        return new String[] {"|day|year|first|festival|auto", "农历月日|只显示日|带年份|初一显示月份|节日优先|节日和节气优先"};
      case "year":
        return new String[] {"|ganzhi|zodiac|day", "干支生肖|干支年|生肖|干支日"};
      case "term":
        return new String[] {"|today", "下一节气|仅当天"};
      case "zone":
        return new String[] {"|offset|diff|cross", "时区名|UTC 偏移|本地时差|跨日提醒"};
      case "alarm":
        return new String[] {"|left", "下次响铃|距离响铃"};
      case "weather":
        return new String[] {"|text|full", "图标和气温|天气和气温|城市、天气和气温"};
      case "temp":
        return new String[] {"|unit|number", "温度符号|带单位|只显示数字"};
      case "forecast":
        return new String[] {"|three", "明天|三天"};
      case "sun":
        return new String[] {"|rise|set", "日出日落|日出|日落"};
      case "rain":
        return null;
      case "aqi":
        return null;
      default:
        return null;
    }
  }

  void format(Layer l, String[] opts) {
    choice(
        l.description() + "格式",
        opts[0],
        opts[1],
        l.format,
        v -> {
          if (!l.format.equals(v)) change(() -> l.format = v);
        });
  }

  void customFormat(Layer l) {
    input(
        "日期时间格式",
        l.format,
        "如 HH:mm 或 M月d日 EEEE",
        s -> {
          try {
            if (s.length() > 80) throw new IllegalArgumentException();
            DateTimeFormatter.ofPattern(s).format(ZonedDateTime.now());
            change(() -> l.format = s);
          } catch (RuntimeException ex) {
            toast("格式无效，可用 HH:mm 或 yyyy.MM.dd");
          }
        });
  }

  void actions(Layer l) {
    choice(
        "点击后",
        ACTIONS,
        ACT,
        l.action,
        k -> {
          if (k.equals("app")) {
            apps(l);
            return;
          }
          change(
              () -> {
                l.action = k;
                l.target = "";
              });
        });
  }

  void apps(Layer l) {
    Sheet wait = new Sheet("选择应用");
    note(wait.body, "正在读取有桌面入口的应用…");
    wait.show();
    IO.execute(
        () -> {
          PackageManager pm = getPackageManager();
          TreeMap<String, String> apps = new TreeMap<>();
          for (ResolveInfo q :
              pm.queryIntentActivities(
                  new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0))
            if (q.activityInfo != null && q.activityInfo.exported)
              apps.put(
                  q.loadLabel(pm).toString() + "\n" + q.activityInfo.packageName,
                  q.activityInfo.packageName);
          runOnUiThread(
              () -> {
                if (isDestroyed() || !wait.dialog.isShowing()) return;
                wait.body.removeAllViews();
                if (apps.isEmpty()) note(wait.body, "没有可选择的应用");
                for (Map.Entry<String, String> q : apps.entrySet()) {
                  final String pkg = q.getValue();
                  TextView t = add(wait.body, label(q.getKey().split("\n")[0]), F, 46);
                  click(
                      t,
                      () -> {
                        wait.dismiss();
                        change(
                            () -> {
                              l.action = "app";
                              l.target = pkg;
                            });
                      });
                }
              });
        });
  }

  void zones(String current, Consumer<String> pick) {
    String vals =
        "|Asia/Shanghai|Asia/Hong_Kong|Asia/Tokyo|Asia/Seoul|Asia/Singapore|Asia/Kolkata|Asia/Dubai|Asia/Bangkok|Europe/London|Europe/Paris|Europe/Moscow|America/New_York|America/Los_Angeles|Australia/Sydney|UTC|other";
    String names = "跟随默认|北京 / 上海|香港|东京|首尔|新加坡|新德里|迪拜|曼谷|伦敦|巴黎|莫斯科|纽约|洛杉矶|悉尼|UTC|搜索其他时区";
    choice(
        "选择时区",
        vals,
        names,
        current,
        k -> {
          if (!k.equals("other")) {
            pick.accept(k);
            return;
          }
          input(
              "搜索时区",
              "",
              "如 Berlin、Chicago",
              q -> {
                List<String> list = new ArrayList<>();
                for (String z : ZoneId.getAvailableZoneIds())
                  if (z.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT))) list.add(z);
                if (list.isEmpty()) {
                  toast("没有匹配的时区");
                  return;
                }
                Collections.sort(list);
                String[] a = list.toArray(new String[0]);
                choice("时区", a, a, current, pick);
              });
        });
  }

  void gridMenu() {
    Sheet s = new Sheet("网格定位");
    note(s.body, "网格只在编辑时显示。关闭两种吸附就能自由摆放。");
    LinearLayout buttons = block(s.body, box(H), 10);
    for (int n : new int[] {0, 5, 10, 20, 40}) {
      TextView b =
          button(
              n == 0 ? "隐藏" : "" + n,
              grid == n,
              () -> {
                s.dismiss();
                grid = n;
                prefs().edit().putInt("grid", n).apply();
                canvas.invalidate();
                bar();
              });
      pad(b, 2, 0);
      add(buttons, b, 0, 40, 1, 0, n == 0 ? 0 : 5);
    }
    s.option(
        "自定格距",
        grid == 0 ? "已隐藏" : grid + " 单位",
        () ->
            input(
                "方格边长",
                "" + (grid == 0 ? 20 : grid),
                "2 至 120",
                q -> {
                  try {
                    int size = Integer.parseInt(q);
                    if (size < 2 || size > 120) throw new NumberFormatException();
                    grid = size;
                    prefs().edit().putInt("grid", size).apply();
                    canvas.invalidate();
                    bar();
                  } catch (Exception e) {
                    toast("请输入 2 至 120 之间的整数");
                  }
                }));
    s.option(
        "网格颜色",
        new String[] {"自动", "深灰蓝", "白色", "深橙", "浅青"}[gridColor],
        () ->
            choice(
                "网格颜色",
                "0|1|2|3|4",
                "自动|深灰蓝|白色|深橙|浅青",
                "" + gridColor,
                q -> {
                  gridColor = Integer.parseInt(q);
                  prefs().edit().putInt("gridColor", gridColor).apply();
                  canvas.invalidate();
                }));
    toggle(
        s.body,
        "吸附到方格交点",
        snap,
        x -> {
          snap = x;
          prefs().edit().putBoolean("snap", x).apply();
        });
    toggle(
        s.body,
        "对齐画布和其他元素",
        guides,
        x -> {
          guides = x;
          prefs().edit().putBoolean("guides", x).apply();
        });
    toggle(
        s.body,
        "吸附时轻振",
        snapBuzz,
        x -> {
          snapBuzz = x;
          prefs().edit().putBoolean("snapBuzz", x).apply();
        });
    toggle(
        s.body,
        "拖动时显示位置",
        measure,
        x -> {
          measure = x;
          prefs().edit().putBoolean("measure", x).apply();
        });
    slide(
        s.body,
        "对齐距离",
        snapDistance,
        1,
        14,
        " dp",
        n -> snapDistance = n,
        () -> {},
        () -> prefs().edit().putInt("snapDistance", snapDistance).apply());
    slide(
        s.body,
        "线条浓度",
        gridAlpha,
        8,
        96,
        "",
        n -> {
          gridAlpha = n;
          canvas.invalidate();
        },
        () -> {},
        () -> prefs().edit().putInt("gridAlpha", gridAlpha).apply());
    s.show();
  }

  void sizeMenu() {
    Sheet s = new Sheet("画布尺寸");
    note(s.body, "设置排版画布的比例。输出时统一放进小米桌面 4×2 区域。");
    for (int[] spec :
        new int[][] {
          {4, 2, 400, 212},
          {4, 1, 400, 100},
          {2, 1, 220, 112},
          {2, 2, 240, 240},
          {4, 4, 400, 400},
          {5, 2, 500, 202},
          {5, 1, 500, 100}
        }) {
      int w = spec[2], h = spec[3];
      s.option(spec[0] + " × " + spec[1], w + " × " + h, () -> resizeTo(w, h));
    }
    s.option(
        "自定宽高",
        "",
        () ->
            input(
                "输入画布尺寸",
                (int) d.width + "x" + (int) d.height,
                "例如 400x180",
                v -> {
                  try {
                    String[] nums = v.toLowerCase().split("[x×,， ]+");
                    int w = Integer.parseInt(nums[0]), h = Integer.parseInt(nums[1]);
                    if (w < 100 || w > 800 || h < 60 || h > 800 || w > h * 6 || h > w * 2)
                      throw new IllegalArgumentException();
                    resizeTo(w, h);
                  } catch (Exception e) {
                    toast("宽 100 至 800，高 60 至 800，比例在 1:2 至 6:1 之间");
                  }
                }));
    s.show();
  }

  void resizeTo(int w, int h) {
    if (w != d.width || h != d.height) change(() -> ClockLayout.resize(d,w,h));
  }

  void paper() {
    Sheet s = new Sheet("参考壁纸");
    LinearLayout h = block(s.body, box(H), 5);
    for (int i = 0; i < 6; i++) {
      int j = i;
      View a =
          new View(this) {
            @Override
            protected void onDraw(Canvas c) {
              SceneView.wall(c, getWidth(), getHeight(), j);
            }
          };
      shape(a, WHITE, 13);
      a.setClipToOutline(true);
      add(h, a, 0, 58, 1, 0, i == 0 ? 0 : 5);
      a.setContentDescription("底色 " + (i + 1));
      click(
          a,
          () -> {
            s.dismiss();
            wall = j;
            prefs().edit().putInt("wall", j).apply();
            change(
                () -> {
                  d.wallpaper = "";
                  if (d.ink.equals("photo") || d.ink.equals("perchar")) d.ink = "auto";
                });
          });
    }
    note(s.body, "上方为预览底色。选择手机壁纸原图后，可按文字下方的局部明暗反色。图片只保留在本机。");
    s.option("从相册选图", "", () -> chooseFile(PHOTO));
    if (!d.wallpaper.isEmpty()) {
      s.option("校准取景", "与桌面位置对齐", this::photoAdjust);
      s.option("提取配色", "从图片取主色", this::palette);
    }
    s.option("默认文字颜色", named(d.ink, INKS, INK_NAMES), this::inkMenu);
    s.show();
  }

  void photoAdjust() {
    Sheet s = new Sheet("校准取景");
    before();
    View crop =
        new View(this) {
          @Override
          protected void onDraw(Canvas c) {
            float k = Math.min(getWidth() / d.width, getHeight() / d.height);
            c.save();
            c.translate((getWidth() - k * d.width) / 2, (getHeight() - k * d.height) / 2);
            c.scale(k, k);
            art(d).paint(c, true);
            c.restore();
          }
        };
    crop.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    add(s.body, crop, F, 140);
    Runnable update =
        () -> {
          crop.invalidate();
          canvas.invalidate();
        };
    slide(
        s.body,
        "水平位置",
        d.photoX * 100,
        0,
        100,
        "%",
        k -> {
          d.photoX = k / 100f;
          update.run();
        },
        () -> {},
        this::persist);
    slide(
        s.body,
        "垂直位置",
        d.photoY * 100,
        0,
        100,
        "%",
        k -> {
          d.photoY = k / 100f;
          update.run();
        },
        () -> {},
        this::persist);
    slide(
        s.body,
        "放大",
        d.photoZoom * 100,
        100,
        500,
        "%",
        k -> {
          d.photoZoom = k / 100f;
          update.run();
        },
        () -> {},
        this::persist);
    note(s.body, "把预览调到小组件所在区域。移动桌面组件或更换壁纸后，请重新校准。");
    s.action(
        "完成",
        () -> {
          persist();
          rebuild(true);
        });
    s.show();
  }

  void palette() {
    Bitmap b = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    c.scale(64 / d.width, 36 / d.height);
    art(d).background(c);
    int[] hist = new int[512];
    int[][] sums = new int[512][3];
    for (int x = 0; x < 64; x++)
      for (int y = 0; y < 36; y++) {
        int color = b.getPixel(x, y),
            r = Color.red(color),
            g = Color.green(color),
            v = Color.blue(color);
        int i = ((r >> 5) << 6) | ((g >> 5) << 3) | (v >> 5);
        hist[i]++;
        sums[i][0] += r;
        sums[i][1] += g;
        sums[i][2] += v;
      }
    Sheet s = new Sheet("为当前图层取色");
    Layer l = selected();
    if (l == null) {
      toast("先选择一个图层");
      return;
    }
    for (int n = 0; n < 8; n++) {
      int i = 0;
      for (int j = 1; j < 512; j++) if (hist[j] > hist[i]) i = j;
      if (hist[i] == 0) break;
      int rgb = Color.rgb(sums[i][0] / hist[i], sums[i][1] / hist[i], sums[i][2] / hist[i]);
      hist[i] = 0;
      String hex = String.format("#%06X", rgb & 0xffffff);
      TextView v =
          block(
              s.body,
              button(
                  hex,
                  false,
                  () -> {
                    s.dismiss();
                    change(() -> l.color = hex);
                  }),
              6);
      shape(v, rgb, 12);
      v.setTextColor(Color.luminance(rgb) > .26f ? TEXT : WHITE);
    }
    s.show();
  }

  void inkMenu() {
    choice(
        "自动配色",
        INKS,
        INK_NAMES,
        d.ink,
        k -> {
          if ((k.equals("photo") || k.equals("perchar")) && !Design.exists(this, d.wallpaper)) {
            toast("先导入参考壁纸");
            chooseFile(PHOTO);
            return;
          }
          change(() -> d.ink = k);
        });
  }

  void samples() {
    Sheet s = new Sheet("测试显示内容");
    s.option(
        "恢复当前时间与示例天气",
        "",
        () -> {
          mock = 0;
          sample = null;
          rebuild(false);
        });
    for (String time : new String[] {"00:00", "09:59", "10:00", "11:11", "20:08", "23:59"})
      s.option(
          time,
          "今天",
          () -> {
            mock =
                LocalDate.now()
                    .atTime(LocalTime.parse(time))
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli();
            rebuild(false);
          });
    s.option(
        "指定日期和时间",
        "",
        () ->
            input(
                "测试日期时间",
                "2026-12-20 02:11",
                "yyyy-MM-dd HH:mm",
                q -> {
                  try {
                    mock =
                        LocalDateTime.parse(
                                q,
                                DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
                                    .withResolverStyle(java.time.format.ResolverStyle.STRICT))
                            .atZone(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli();
                    rebuild(false);
                  } catch (Exception e) {
                    toast("请输入有效日期和时间");
                  }
                }));
    for (String q : SampleWeather.EXAMPLES)
      s.option(
          q.isEmpty() ? "无天气" : q,
          "示例",
          () -> {
            sample = q;
            rebuild(false);
          });
    s.show();
  }

  void previewPanel() {
    LinearLayout b = card(content);
    line(b, "导出小米主题", "4×2 · MTZ", this::install);
    line(b, "明暗壁纸对照", "检查反色", this::comparePapers);
    if (!past.isEmpty()) line(b, "修改前后对照", "拖动分界线", this::compareEdit);
    line(b, "显示桌面规则结果", d.name, this::rulePreview);
    line(b, "检测文字与边界", "", this::checkBounds);
    note(
        b,
        (mock > 0 || sample != null ? "正在使用示例数据，导出后由桌面读取时间和天气。" : "") + "点画布返回编辑。桌面只显示字形，预览底色不会一起添加。");
  }

  void comparePapers() {
    Sheet s = new Sheet("明暗壁纸对照");
    note(s.body, "用浅色、深色两张参考底图模拟系统的明暗判断。固定字色会保留。");
    Design a = d.copy();
    a.wallpaper = "";
    for (int index : new int[] {5, 4}) {
      View splitView =
          new View(this) {
            final Art draw = new Art(PreviewActivity.this, a, data(a), index == 5);

            @Override
            protected void onDraw(Canvas c) {
              int saved = c.save();
              SceneView.wall(c, getWidth(), getHeight(), index);
              float k = Math.min(getWidth() / a.width, getHeight() / a.height);
              c.translate((getWidth() - k * a.width) / 2, (getHeight() - k * a.height) / 2);
              c.scale(k, k);
              draw.paint(c, false);
              c.restoreToCount(saved);
            }
          };
      splitView.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
      shape(splitView, WHITE, 15);
      splitView.setClipToOutline(true);
      add(s.body, splitView, F, 148, 0, 9, 0);
    }
    s.option("调整自动反色", named(d.ink, INKS, INK_NAMES), this::inkMenu);
    s.show();
  }

  void compareEdit() {
    if (past.isEmpty()) return;
    Sheet s = new Sheet("修改前后对照");
    Design prior = past.peekLast().choice;
    note(s.body, "左侧为上一步，右侧为当前样式。滑动下方滑块查看差异。");
    int[] at = {50};
    View panel =
        new View(this) {
          final Art old = art(prior), current = art(d);

          void drawPart(Canvas c, Design a, Art r) {
            int hold = c.save();
            float k = Math.min(getWidth() / a.width, getHeight() / a.height);
            c.translate((getWidth() - k * a.width) / 2, (getHeight() - k * a.height) / 2);
            c.scale(k, k);
            r.paint(c, true);
            c.restoreToCount(hold);
          }

          @Override
          protected void onDraw(Canvas c) {
            float x = getWidth() * at[0] / 100f;
            SceneView.wall(c, getWidth(), getHeight(), wall);
            int saved = c.save();
            c.clipRect(0, 0, x, getHeight());
            drawPart(c, prior, old);
            c.restoreToCount(saved);
            saved = c.save();
            c.clipRect(x, 0, getWidth(), getHeight());
            drawPart(c, d, current);
            c.restoreToCount(saved);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(WHITE);
            p.setStrokeWidth(px(2));
            c.drawLine(x, 0, x, getHeight(), p);
          }
        };
    panel.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    shape(panel, WHITE, 15);
    panel.setClipToOutline(true);
    add(s.body, panel, F, 181, 0, 10, 0);
    slide(
        s.body,
        "分界线",
        50,
        0,
        100,
        "%",
        x -> {
          at[0] = x;
          panel.invalidate();
        },
        () -> {},
        () -> {});
    s.option("退回上一步", "可重做", () -> restore(past, future));
    s.action("保留当前", () -> {});
    s.show();
  }

  RectF rotatedBounds(Art r, Layer l) {
    RectF b = r.bounds(l);
    Matrix m = new Matrix();
    m.setRotate(l.angle, b.centerX(), b.centerY());
    m.mapRect(b);
    return b;
  }

  void checkBounds() {
    Art r = art(d);
    Set<String> errors = new LinkedHashSet<>();
    Design desktop=ThemeWriter.portable(this,d,lightPaper());
    for(String name:new ThemeWriter.Frame(desktop).clipped(desktop,art(desktop)))
      errors.add(name+" 可能超出 4×2 桌面范围（"+d.desktopZoom+"%）");
    List<Layer> seen = new ArrayList<>();
    for (Layer l : d.layers) {
      if (!r.visible(l)||l.alpha<.01f) continue;
      RectF b = rotatedBounds(r, l);
      if (b.left < 0 || b.top < 0 || b.right > d.width || b.bottom > d.height)
        errors.add(l.description() + " 超出画布");
      if (l.size * r.scale(l) < 10) errors.add(l.description() + " 字号较小");
      for (Layer q : seen)
        if (RectF.intersects(b, rotatedBounds(r, q)))
          errors.add(l.description() + " 与 " + q.description() + " 的边界相交");
      seen.add(l);
    }
    Sheet sheet = new Sheet("排版检查");
    note(
        sheet.body,
        seen.isEmpty() && errors.isEmpty()
            ? "没有当前可见的文字。"
            : errors.isEmpty() ? "当前内容没有明显越界或重叠。" : String.join("\n", errors));
    note(sheet.body, "根据文字外框估算，刻意重叠的字形可以忽略。");
    sheet.show();
  }

  void rulePreview() {
    Sheet s = new Sheet("规则预览");
    for (int w : new int[] {400}) {
      Design result = Store.effective(this, d, w, data(d));
      note(s.body, w + " dp   " + result.name);
      ImageView v = add(s.body, new ImageView(this), F, 117);
      v.setImageBitmap(
          Art.image(
              this,
              result,
              data(result),
              lightPaper(),
              600,
              Math.max(1, Math.round(600 * result.height / result.width)),
              false));
      shape(v, lightPaper() ? GRAY : 0xff353447, 15);
    }
    s.show();
  }

  void settings() {
    LinearLayout q = card(content);
    line(q, "导出小米主题", "桌面时钟 · 4×2", this::install);
    line(q, "导入和添加方法", "最近导出", theme::guide);
    line(q, "管理已导入时钟", "小米主题", theme::manageClocks);
    note(q, "轻点时钟样式，点右上角「⋮ → 删除」。请先核对名称，避免删除桌面正在用的样式。");
    line(q, "预览数据", "示例天气", this::samples);
    LinearLayout b = card(content);
    note(b, "画布使用示例天气。导入后由小米桌面读取小米天气的当前城市和温度单位。");
    line(
        b,
        "组件时区",
        d.zone.isEmpty() ? "跟随手机" : d.zone,
        () -> zones(d.zone, v -> change(() -> d.zone = v)));
    LinearLayout p = card(content);
    line(p, "自动反色", named(d.ink, INKS, INK_NAMES), this::inkMenu);
    line(p, "深色字", d.dark, () -> pickColor("亮壁纸上的字色", d.dark, k -> d.dark = k));
    line(p, "浅色字", d.light, () -> pickColor("暗壁纸上的字色", d.light, k -> d.light = k));
    toggle(p, "增强小字对比度", d.contrast, k -> change(() -> d.contrast = k));
    note(p, "系统壁纸模式取整体颜色，编辑区用当前预览底色演示。局部反色需要选入同一张图并校准。单独指定的字色会保留。");
    LinearLayout g = card(content);
    String f = "contain|stretch|width", t = "等比适应|铺满空间|按宽度缩放";
    line(
        g,
        "桌面缩放",
        named(d.fit, f, t),
        () -> choice("桌面缩放", f, t, d.fit, k -> change(() -> d.fit = k)));
    line(
        g, "自动换版", d.rule.equals("none") ? "关闭" : named(d.rule, WHEN, WHEN_NAMES), this::ruleSheet);
    line(g, "夜间时段", d.nightStart + " 时至 " + d.nightEnd + " 时", this::nightSheet);
    line(g, "规则预览", "", this::rulePreview);
    LinearLayout w = card(content);
    line(w, "导入与备份", "我的作品", this::designMenu);
    line(w, "使用说明", versionLabel(), this::help);
    theme.debugControls(w);
    line(w, "数据和开源许可", "", this::licenses);
  }

  void web(String url) {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    } catch (Exception ex) {
      toast("未找到浏览器");
    }
  }

  void licenses() {
    Sheet s = new Sheet("数据和开源许可");
    s.option("日历数据", "6tail / lunar-java", () -> web("https://github.com/6tail/lunar-java"));
    try (InputStream ins = getResources().openRawResource(R.raw.lunar_license)) {
      note(s.body, new String(bytes(ins, 40000), "UTF-8"));
    } catch (IOException ignored) {
    }
    s.show();
  }

  String versionLabel() {
    try {
      return "雾时 " + getPackageManager().getPackageInfo(getPackageName(),0).versionName;
    } catch (android.content.pm.PackageManager.NameNotFoundException missing) {
      return "雾时";
    }
  }

  void help() {
    Sheet s = new Sheet("雾时 · 小米主题");
    note(s.body, "选择模板，点画布中的文字编辑。保存会保留可编辑作品，导出主题会生成独立的 MTZ 文件。");
    note(s.body, "选中时间后，拖右侧蓝条调宽，拖底部蓝条调高，右下圆点等比缩放。也可以在「字效 → 排版」精调。导出页的「桌面大小」会一起缩放所有图层。");
    note(s.body, "月历、三天预报需要更多空间。在「内容与点击」里点「长内容排版」可居中缩小。锁定位置后，切换格式仍保留原来的排版。");
    note(s.body, "导出页会标出可能超出桌面范围的图层。日期和天气使用系统文字。自定义格式、时区规则与天气字段的实际显示取决于系统版本。");
    note(s.body, "迁移旧版作品时，先在旧版保存，再从「作品」备份样式库。回到新版，在「作品 → 从文件导入」选择该 ZIP。私有素材随备份恢复，城市随小米天气，需重新选择指定应用。");
    note(s.body, "已添加的主题时钟独立运行。修改布局后请重新导出、导入并添加新时钟。");
    s.option("查看导入方法", "4×2", theme::guide);
    s.show();
  }

  String savedLabel(String id) {
    Design z = Store.get(this, id);
    return z == null ? (id.isEmpty() ? "关闭" : "作品已移除") : z.name;
  }

  void chooseSaved(String title, Consumer<String> set) {
    Sheet s = new Sheet(title);
    s.option("关闭", "", () -> set.accept(""));
    int i = 0;
    for (Design a : Store.all(this))
      if (!a.id.equals(d.id)) {
        s.option(a.name, a.layers.size() + " 层", () -> set.accept(a.id));
        i++;
      }
    if (i == 0) note(s.body, "请先在右上角保存另一套样式，作为切换目标。");
    s.show();
  }

  void ruleSheet() {
    Sheet s = new Sheet("自动换版");
    note(s.body, "满足条件时显示另一套已保存的样式。系统可能延后刷新。");
    s.option(
        "触发条件",
        d.rule.equals("none") ? "关闭" : named(d.rule, WHEN, WHEN_NAMES),
        () ->
            choice(
                "触发条件",
                "none|" + WHEN,
                "关闭|" + WHEN_NAMES,
                d.rule,
                k -> {
                  if (!k.equals("none") && Store.get(this, d.alt) == null)
                    chooseSaved("选择要显示的样式", v -> setRule(k, v));
                  else setRule(k, d.alt);
                }));
    s.option(
        "切换到",
        savedLabel(d.alt),
        () -> chooseSaved("选择样式", v -> setRule(d.rule, v)));
    s.show();
  }

  // Picking a condition and its first target is one edit. Dismissing the picker changes neither.
  private void setRule(String condition, String target) {
    String rule = target.isEmpty() ? "none" : condition;
    if (rule.equals(d.rule) && target.equals(d.alt)) return;
    change(() -> {
      d.rule = rule;
      d.alt = target;
    });
  }

  void nightSheet() {
    Sheet s = new Sheet("夜间时段");
    int[] hour = {d.nightStart, d.nightEnd};
    slide(s.body, "开始", hour[0], 0, 23, " 时", v -> hour[0] = v, () -> {}, () -> {});
    slide(s.body, "结束", hour[1], 0, 23, " 时", v -> hour[1] = v, () -> {}, () -> {});
    s.action(
        "完成",
        () -> {
          if (hour[0] == hour[1]) toast("开始和结束时间不能相同");
          else
            change(
                () -> {
                  d.nightStart = hour[0];
                  d.nightEnd = hour[1];
                });
        });
    s.show();
  }

  void install() {
    theme.options();
  }

  static final int PHOTO = 701, FONT_PICK = 702, LOAD = 703, ZIP = 704, PNG = 705;
  boolean preparingZip, includePaper;
  String fontTarget = "";
  PendingZip pendingZip;
  private Sheet importSheet;

  void storeFiles(Bundle b) {
    if (pendingZip != null) pendingZip.save(b);
    b.putBoolean("paper", includePaper);
    b.putString("fontTarget", fontTarget);
  }

  void restoreFiles(Bundle b) {
    pendingZip = PendingZip.restore(this, b);
    includePaper = b.getBoolean("paper");
    fontTarget = b.getString("fontTarget", "");
  }

  void chooseFile(int kind) {
    fontTarget = sel;
    Intent i =
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(kind == PHOTO ? "image/*" : "*/*");
    launchFile(i, kind);
  }

  void launchFile(Intent i, int kind) {
    try {
      startActivityForResult(i, kind);
    } catch (Exception ex) {
      if (kind == ZIP && pendingZip != null) {
        pendingZip.discard();
        pendingZip = null;
      }
      toast("系统文件选择器不可用");
    }
  }

  void output(int code, String type, String name) {
    launchFile(
        new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(type)
            .putExtra(Intent.EXTRA_TITLE, name),
        code);
  }

  void exportZip(List<Design> styles, boolean backup) {
    exportZip(styles, backup, backup ? "雾时备份.zip" : "雾时样式.zip");
  }

  private void exportZip(List<Design> styles, boolean backup, String name) {
    if (preparingZip || pendingZip != null) {
      toast("正在准备导出，请稍候");
      return;
    }
    // Library backups use detached Store.all() entries. The editor can change during a share.
    List<Design> snapshot = new ArrayList<>();
    for (Design style : styles) snapshot.add(backup ? style : style.copy());
    preparingZip = true;
    IO.execute(() -> {
      try {
        PendingZip ready = PendingZip.prepare(this, snapshot, backup);
        runOnUiThread(() -> {
          preparingZip = false;
          if (isDestroyed() || isFinishing() || !started) {
            ready.discard();
            toast("页面已切换，请重新导出");
            return;
          }
          pendingZip = ready;
          output(ZIP, "application/zip", name);
        });
      } catch (Exception | OutOfMemoryError ex) {
        runOnUiThread(() -> {
          preparingZip = false;
          String detail = ex.getMessage();
          toast(detail == null ? "无法准备导出，请尝试分批备份" : "未导出  " + cut(detail, 64));
        });
      }
    });
  }

  void exportImage() {
    Sheet s = new Sheet("导出 PNG 图片");
    s.option(
        "透明背景",
        "仅字形",
        () -> {
          includePaper = false;
          output(PNG, "image/png", "雾时透明.png");
        });
    s.option(
        "带预览背景",
        "含当前参考图",
        () -> {
          includePaper = true;
          output(PNG, "image/png", "雾时预览.png");
        });
    s.show();
  }

  static byte[] bytes(InputStream in, int max) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] temp = new byte[16384];
    int n;
    while ((n = in.read(temp)) != -1) {
      if (n + out.size() > max) throw new IOException("文件过大");
      out.write(temp, 0, n);
    }
    return out.toByteArray();
  }

  interface Task {
    Runnable work() throws Exception;
  }

  void task(Task task) {
    IO.execute(
        () -> {
          try {
            Runnable r = task.work();
            runOnUiThread(
                () -> {
                  if (!isDestroyed() && !isFinishing()) r.run();
                });
          } catch (Exception | OutOfMemoryError ex) {
            fileError(ex);
          }
        });
  }

  private void fileError(Throwable ex) {
    String m = ex.getMessage();
    runOnUiThread(() -> toast("未完成，请检查文件" + (m != null ? "  " + cut(m, 64) : "")));
  }

  InputStream open(Uri u) throws IOException {
    InputStream in = getContentResolver().openInputStream(u);
    if (in == null) throw new IOException("无法打开");
    return in;
  }

  @Override
  protected void onActivityResult(int req, int code, Intent intent) {
    super.onActivityResult(req, code, intent);
    PendingZip zip = req == ZIP ? pendingZip : null;
    if (req == ZIP) pendingZip = null;
    if (code != RESULT_OK || intent == null || intent.getData() == null) {
      if (zip != null) zip.discard();
      return;
    }
    final Uri uri = intent.getData();
    if (!"content".equals(uri.getScheme())) {
      if (zip != null) zip.discard();
      toast("请选择系统文件");
      return;
    }
    if (req == ThemePanel.LOG) { theme.saveLog(uri); return; }
    if (req == PHOTO)
      task(
          () -> {
            ImageDecoder.Source src = ImageDecoder.createSource(getContentResolver(), uri);
            Bitmap b =
                ImageDecoder.decodeBitmap(
                    src,
                    (decoder, info, source) -> {
                      int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                      double k = Math.min(1, 1800d / Math.max(w, h));
                      decoder.setTargetSize(Math.max(1, (int) (w * k)), Math.max(1, (int) (h * k)));
                      decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
            String file = Design.uuid() + ".jpg";
            try (OutputStream out = openFileOutput(file, MODE_PRIVATE)) {
              if (!b.compress(Bitmap.CompressFormat.JPEG, 94, out)) throw new IOException("图片无法导入");
            }
            return () -> {
              change(
                  () -> {
                    d.wallpaper = file;
                    d.photoZoom = 1;
                    d.photoX = d.photoY = .5f;
                    d.ink = "photo";
                  });
              photoAdjust();
            };
          });
    if (req == FONT_PICK) {
      String key = fontTarget;
      task(
          () -> {
            File file = new File(getFilesDir(), Design.uuid() + ".ttf");
            try (InputStream in = open(uri);
                OutputStream out = new FileOutputStream(file)) {
              int count = 0, n;
              byte[] buf = new byte[16384];
              while ((n = in.read(buf)) != -1) {
                count += n;
                if (count > 24 * 1024 * 1024) throw new IOException("字体不能超过 24 MB");
                out.write(buf, 0, n);
              }
            } catch (Exception ex) {
              file.delete();
              throw ex;
            }
            try {
              if (new Typeface.Builder(file).build() == null) throw new IOException("不支持的字体");
            } catch (Exception ex) {
              file.delete();
              throw ex;
            }
            String name = uri.getLastPathSegment();
            String label =
                name == null ? "导入字体" : name.substring(Math.max(0, name.lastIndexOf('/') + 1));
            prefs().edit().putString("font/" + file.getName(), cut(label, 48)).apply();
            return () -> {
              Layer l = d.find(key);
              if (l != null)
                change(
                    () -> {
                      l.fontFile = file.getName();
                      l.font = "import";
                    });
            };
          });
    }
    if (req == ZIP) {
      if (zip == null) {
        toast("没有找到待导出的文件，请重新选择作品");
        return;
      }
      task(
          () -> {
            zip.write(this, uri);
            return () -> toast("已导出 " + zip.count + " 套样式");
          });
    }
    if (req == PNG) {
      Design a = d.copy();
      Data values = data(a);
      boolean light = lightPaper(), paper = includePaper;
      int palette = wall;
      task(
          () -> {
            float k = 1680f / Math.max(a.width, a.height);
            Bitmap b =
                Bitmap.createBitmap(
                    Math.round(a.width * k), Math.round(a.height * k), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(k, k);
            if (paper) SceneView.wall(c, a.width, a.height, palette);
            new Art(this, a, values, light).paint(c, paper);
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
              if (out == null || !b.compress(Bitmap.CompressFormat.PNG, 100, out))
                throw new IOException("图片导出失败");
            }
            return () -> toast("已导出 PNG 图片");
          });
    }
    if (req == LOAD) importZip(uri);
  }

  private void importZip(Uri uri) {
    // A document provider can change the file or only grant a single read.
    IO.execute(() -> {
      File snapshot = null;
      try {
        snapshot = PendingZip.temporaryFile(this, "imports");
        try (InputStream in = open(uri)) {
          Archive.snapshot(in, snapshot);
        }
        List<Design> list;
        try (InputStream in = new FileInputStream(snapshot)) {
          list = Archive.read(this, in, false);
        }
        File ready = snapshot;
        runOnUiThread(() -> confirmImport(ready, list));
      } catch (Exception | OutOfMemoryError ex) {
        if (snapshot != null) snapshot.delete();
        fileError(ex);
      }
    });
  }

  private void confirmImport(File snapshot, List<Design> list) {
    if (isDestroyed() || isFinishing()) {
      snapshot.delete();
      return;
    }
    if (importSheet != null) importSheet.dismiss();
    Sheet s = new Sheet("导入 " + list.size() + " 套样式");
    importSheet = s;
    s.dialog.setOnDismissListener(ignored -> {
      if (importSheet == s) importSheet = null;
      snapshot.delete();
    });
    note(s.body, "会保留同名作品，并移除原来的网址和应用绑定。私人备份中的素材也会导入。桌面天气跟随小米天气。");
    for (int i = 0; i < Math.min(5, list.size()); i++) {
      Design q = list.get(i);
      note(s.body, q.name + "   " + q.layers.size() + " 层");
      Data v = new Data(this, q, System.currentTimeMillis());
      v.sampleWeather = SampleWeather.DEFAULT;
      ImageView iv = add(s.body, new ImageView(this), F, 98);
      shape(iv, GRAY, 14);
      iv.setImageBitmap(Art.image(this, q, v, true, 440, Math.round(440 * q.height / q.width), false));
    }
    add(s.wrapper, button("导入到我的样式", true, () -> {
      if (importSheet != s || !s.dialog.isShowing()) return;
      importSheet = null;
      s.dialog.setOnDismissListener(null);
      s.dismiss();
      task(() -> {
        List<Design> saved;
        try {
          saved = Archive.importStyles(this, snapshot);
        } finally {
          snapshot.delete();
        }
        return () -> {
          filter = "我的";
          query = "";
          loadDesign(saved.get(0));
          go(0);
          toast("已导入 " + saved.size() + " 套样式");
        };
      });
    }), F, 46, 0, 10, 0);
    s.show();
  }

}
