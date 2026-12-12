package cn.crossdesk.mobile;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.CancellationSignal;
import android.util.SparseIntArray;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Three-mode remote keyboard: Native IME, Shortcut Grid, and Two-Page PC Keyboard. */
@android.annotation.SuppressLint("ViewConstructor")
final class RemoteKeyboard extends LinearLayout {
    private static final int MODE_IME = 0, MODE_SHORTCUTS = 1, MODE_COMPUTER = 2;

    private final MobileUi ui;
    private final SessionControls.Actions actions;
    final RemoteKeyboardInput editor;
    private final Runnable changed;
    private final LinearLayout toolbar, keys;
    private final TextView[] tabLabels = new TextView[3];
    private final View[] tabIndicators = new View[3];
    private final RemoteShortcutPanel shortcutPanel;
    private final int touchSlop;

    private String hostPlatform = "unknown";
    private int mode = MODE_IME;
    private int targetMode = MODE_IME;
    private boolean functions = false;
    private boolean comboMode = false;
    private final Set<Integer> modifiers = new LinkedHashSet<>();
    private final SparseIntArray heights = new SparseIntArray();
    private LinearLayout grid;
    private float swipeStartX, swipeStartY;
    private boolean trackingSwipe, swipingPage;
    private boolean opened, imeVisible, measuring, switching;
    private int imeHeight, navigationBottom, layoutWidth, layoutHeight, revision, lastInsetsHeight = -1, lastInsetsKey;
    private CancellationSignal transition;
    private final Map<String,TextView> keyViews=new HashMap<>();
    private static final int REPEAT_DELAY_MS=400, REPEAT_INTERVAL_MS=60;
    private TextView repeatView;
    private int repeatPointer;
    private int repeatCode;
    private int[] repeatModifiers=new int[0];
    private final Runnable repeatAction=this::repeatKey;

    RemoteKeyboard(Context context, MobileUi ui, SessionControls.Actions actions, Runnable changed) {
        super(context);
        this.ui = ui;
        this.actions = actions;
        this.changed = changed;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setOrientation(VERTICAL);
        setVisibility(GONE);
        setClickable(true);

        editor = new RemoteKeyboardInput(context, new RemoteKeyboardInput.Sender() {
            public boolean edit(int count, String text) { return actions.textEdit(count, text); }
            public void key(int code) { actions.key(code); }
        });
        shortcutPanel = new RemoteShortcutPanel(context, ui, this::sendShortcut, () -> {
            layoutWidth = layoutHeight = 0;
            render();
            changed.run();
        });

        FrameLayout header = new FrameLayout(context);
        addView(header, new LayoutParams(-1, ui.dp(44)));
        header.addView(editor, new FrameLayout.LayoutParams(1, 1, Gravity.BOTTOM));

        toolbar = ui.row();
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        header.addView(toolbar, new LayoutParams(-1, -1));

        LinearLayout tabGroup = ui.row();
        tabGroup.setGravity(Gravity.CENTER);
        toolbar.addView(tabGroup, new LayoutParams(0, -1, 1));

        String[] titles = {L10n.tr("输入法"), L10n.tr("快捷键"), L10n.tr("电脑键盘")};
        for (int i = 0; i < 3; i++) {
            final int tabMode = i;
            LinearLayout tab = ui.column();
            tab.setGravity(Gravity.CENTER);
            tab.setClickable(true);
            tab.setFocusable(true);
            tab.setOnClickListener(v -> { feedback(v); switchToMode(tabMode); });

            TextView label = ui.text(titles[i], 14, true);
            label.setGravity(Gravity.CENTER);
            tab.addView(label, new LayoutParams(-2, 0, 1));

            View indicator = new View(context);
            indicator.setBackgroundColor(0xFF3A8BFF);
            tab.addView(indicator, new LayoutParams(ui.dp(48), ui.dp(2.5f)));

            tabLabels[i] = label;
            tabIndicators[i] = indicator;
            tabGroup.addView(tab, new LayoutParams(0, -1, 1));
        }

        FrameLayout closeBtn = new FrameLayout(context);
        closeBtn.setContentDescription(L10n.tr("收起键盘"));
        closeBtn.setClickable(true);
        closeBtn.setFocusable(true);
        GradientDrawable closeBg = ui.background(0xFFE5E5EA, 13);
        FrameLayout circle = new FrameLayout(context);
        circle.setBackground(closeBg);
        circle.addView(ui.icon("close", 0xFF1C1C1E), new FrameLayout.LayoutParams(ui.dp(14), ui.dp(14), Gravity.CENTER));
        closeBtn.addView(circle, new FrameLayout.LayoutParams(ui.dp(26), ui.dp(26), Gravity.CENTER));
        closeBtn.setOnClickListener(v -> { feedback(v); close(); });
        toolbar.addView(closeBtn, new LayoutParams(ui.dp(40), ui.dp(40)));

        keys = ui.column();
        keys.setPadding(ui.dp(6), ui.dp(4), ui.dp(6), ui.dp(4));
        addView(keys, new LayoutParams(-1, 0, 1));
        render();
    }

    private void feedback(View view) { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); }

    boolean isOpen() { return opened; }
    boolean isComputer() { return mode != MODE_IME; }

    void setPlatform(String value) {
        hostPlatform = RemoteShortcuts.platform(value);
        shortcutPanel.platform(hostPlatform);
        if (opened) render();
    }

    int bottomInset() { return opened && mode == MODE_IME ? imeHeight : 0; }

    private int sizeKey() {
        Configuration c = getResources().getConfiguration();
        return c.screenWidthDp * 10000 + c.screenHeightDp;
    }

    private int keyAreaHeight() {
        int height = heights.get(sizeKey(), 0);
        if (height == 0) {
            Configuration c = getResources().getConfiguration();
            height = ui.dp(c.screenWidthDp > c.screenHeightDp ? 220 : 290);
        }
        int available = getParent() instanceof View ? ((View) getParent()).getMeasuredHeight() - ui.dp(44) : height;
        return available > 0 ? Math.min(height, available) : height;
    }

    int preferredHeight() { return ui.dp(44) + (mode != MODE_IME ? keyAreaHeight() : 0); }

    void toggle() { if (opened) close(); else open(); }

    void open() {
        opened = true;
        mode = targetMode = MODE_IME;
        modifiers.clear();
        setVisibility(VISIBLE);
        render();
        changed.run();
        post(() -> { if (opened && mode == MODE_IME) changeIme(true, false, false); });
    }
<<<<<<< local-pro

    boolean close() {
        shortcutPanel.close();
        if (!opened) return false;
        opened = false;
        measuring = switching = false;
        cancelTransition();
        modifiers.clear();
        editor.stop();
        getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(), 0);
        setVisibility(GONE);
        changed.run();
        return true;
    }

    void resetContext() { editor.finishInputContext(); }

    private void switchToMode(int nextMode) {
        if (!opened || switching || mode == nextMode) return;
        boolean wasIme = (mode == MODE_IME);
        boolean nextIme = (nextMode == MODE_IME);
        if (wasIme && !prepareShortcut()) return;

        targetMode = nextMode;
        if (!wasIme && !nextIme) {
            mode = nextMode;
            modifiers.clear();
            layoutWidth = layoutHeight = 0;
            render();
            changed.run();
            return;
        }

        switching = true;
        modifiers.clear();
        if (!nextIme) {
            editor.pause();
            mode = nextMode;
            layoutWidth = layoutHeight = 0;
            render();
            changed.run();
        } else {
            editor.start();
        }

        if (!nextIme && Build.VERSION.SDK_INT >= 30 && isHardwareAccelerated()) {
            int token = revision;
            getViewTreeObserver().registerFrameCommitCallback(() -> post(() -> {
                if (opened && switching && targetMode != MODE_IME && token == revision) {
                    changeIme(false, true, false);
                }
=======
    private boolean dark(){return (getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;}
    private int foreground(){return dark()?Color.WHITE:0xFF202124;}
    private TextView button(String label,Runnable action){
        TextView view=ui.action(label,foreground(),action);view.setTypeface(android.graphics.Typeface.DEFAULT);
        view.setTextSize(13);view.setMinHeight(0);view.setPadding(ui.dp(8),0,ui.dp(8),0);
        view.setOnClickListener(v->{feedback(v);action.run();});return view;
    }
    private void feedback(View view){view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);}
    boolean isOpen(){return opened;}
    boolean isComputer(){return computer;}
    void setPlatform(String value) {
        String platform = RemoteShortcuts.platform(value);
        if (hostPlatform.equals(platform)) return;
        hostPlatform = platform;
        shortcutPanel.platform(platform);
        if (opened) render();
    }
    int bottomInset(){return opened&&!computer?imeHeight:0;}
    private int sizeKey(){Configuration c=getResources().getConfiguration();return c.screenWidthDp*10000+c.screenHeightDp;}
    private int keyAreaHeight(){
        int height=heights.get(sizeKey(),0);
        if(height==0){Configuration c=getResources().getConfiguration();height=ui.dp(c.screenWidthDp>c.screenHeightDp?200:280);}
        int available=getParent() instanceof View?((View)getParent()).getMeasuredHeight()-ui.dp(44):height;
        return available>0?Math.min(height,available):height;
    }
    int preferredHeight(){return ui.dp(44)+(computer?keyAreaHeight():0);}
    void toggle(){if(opened)close();else open();}
    void open(){
        opened=true;computer=shortcuts=false;modifiers.clear();setVisibility(VISIBLE);render();changed.run();
        post(()->{if(opened&&!computer)changeIme(true,false,false);});
    }
    boolean close(){
        stopRepeat();shortcutPanel.close();if(!opened)return false;opened=false;measuring=switching=false;cancelTransition();modifiers.clear();editor.stop();
        getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(),0);
        setVisibility(GONE);changed.run();return true;
    }
    void resetContext(){editor.finishInputContext();}
    private void page(boolean next){functions=next;render();}
    private void switchKeyboard(){
        if(!opened||switching)return;
        if(!computer&&!prepareShortcut())return;
        stopRepeat();targetComputer=!computer;switching=true;modifiers.clear();
        if(targetComputer){
            editor.pause();computer=true;render();changed.run();
        }else editor.start();
        // Lay out computer keys behind the still-visible IME before onReady,
        // which runs after layout. Keep them until the native IME is ready too.
        if(targetComputer&&Build.VERSION.SDK_INT>=30&&isHardwareAccelerated()){
            int token=revision;
            // Insets surfaces can update ahead of the app's render thread.
            // Submit the replacement frame before releasing the IME surface.
            getViewTreeObserver().registerFrameCommitCallback(()->post(()->{
                if(opened&&switching&&targetComputer&&token==revision)changeIme(false,true,false);
>>>>>>> upstream-new (v1.7.10-20261211)
            }));
            invalidate();
        } else {
            changeIme(nextIme, true, false);
        }
    }

    private boolean prepareShortcut() {
        if (mode != MODE_IME) return true;
        if (editor.hasPendingComposition()) {
            Toast.makeText(getContext(), L10n.tr("请先选词或取消组词"), Toast.LENGTH_SHORT).show();
            return false;
        }
        return editor.prepareShortcut();
    }

    private void sendShortcut(RemoteShortcuts.Item item) {
        if (!opened || switching || !item.platform.equals(hostPlatform) || !prepareShortcut()) return;
        modifiers.clear();
        if (item.service) actions.secureAttention();
        else actions.chord(item.key, item.modifiers);
    }

    private void finishSwitch() {
        if (!switching) return;
        switching = false;
        if (mode != targetMode) {
            mode = targetMode;
            layoutWidth = layoutHeight = 0;
            render();
        }
        changed.run();
    }

    void updateInsets(int height, boolean visible, int navigation) {
        int key = sizeKey();
        if (lastInsetsHeight == height && lastInsetsKey == key && imeVisible == visible && navigationBottom == navigation) return;
        lastInsetsHeight = height;
        lastInsetsKey = key;
        navigationBottom = navigation;
        imeHeight = Build.VERSION.SDK_INT >= 30 ? Math.max(0, height) : 0;
        boolean wasVisible = imeVisible;
        imeVisible = visible;
        if (visible && height > ui.dp(80)) {
            heights.put(sizeKey(), height);
            if (measuring) {
                measuring = false;
                post(() -> { if (opened && mode != MODE_IME) changeIme(false, true, false); });
            }
        }
        if (switching && visible != (targetMode != MODE_IME) && (!visible || height > ui.dp(80))) finishSwitch();
        if (opened && mode == MODE_IME && !switching && wasVisible && !visible && transition == null) { close(); return; }
        if (opened) {
            renderKeysIfNeeded(getMeasuredWidth());
            changed.run();
        }
    }

    private void cancelTransition() {
        revision++;
        if (transition != null) {
            CancellationSignal old = transition;
            transition = null;
            old.cancel();
        }
    }

    private void changeIme(boolean show, boolean immediate, boolean measureOnly) {
        cancelTransition();
        if (!opened) return;
        measuring = measureOnly;
        if (Build.VERSION.SDK_INT >= 30 && immediate && getWindowInsetsController() != null) {
            if (show) editor.start();
            else if (measureOnly) editor.requestFocus();
            int token = revision;
            transition = new CancellationSignal();
            getWindowInsetsController().controlWindowInsetsAnimation(WindowInsets.Type.ime(), 0, null, transition, new WindowInsetsAnimationControlListener() {
                public void onReady(WindowInsetsAnimationController controller, int types) {
                    if (token != revision || !opened) { controller.finish(false); return; }
                    int height = controller.getShownStateInsets().bottom - navigationBottom;
                    if (height > ui.dp(80)) {
                        heights.put(sizeKey(), height);
                        measuring = false;
                        if (!measureOnly) { imeHeight = show ? height : 0; finishSwitch(); }
                        controller.finish(show && !measureOnly);
                    } else if (measureOnly) {
                        controller.finish(true);
                    } else controller.finish(show);
                    renderKeysIfNeeded(getMeasuredWidth());
                    changed.run();
                }
                public void onFinished(WindowInsetsAnimationController controller) { if (token == revision) transition = null; }
                public void onCancelled(WindowInsetsAnimationController controller) {
                    if (token != revision) return;
                    transition = null;
                    if (opened) normalIme(show || measureOnly);
                }
            });
<<<<<<< local-pro
        } else normalIme(show || measureOnly);
    }

    private void normalIme(boolean show) {
        InputMethodManager manager = getContext().getSystemService(InputMethodManager.class);
        if (show) {
            if (mode != MODE_IME) editor.requestFocus();
            else editor.start();
            manager.showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT);
        } else {
            manager.hideSoftInputFromWindow(editor.getWindowToken(), 0);
        }
    }

    private void render() {
        setBackgroundColor(0xFF141519);
        toolbar.setBackgroundColor(0xFF1E1F24);
        for (int i = 0; i < 3; i++) {
            boolean selected = (mode == i);
            tabLabels[i].setTextColor(selected ? 0xFF3A8BFF : 0xFFE5E5EA);
            tabIndicators[i].setVisibility(selected ? VISIBLE : INVISIBLE);
        }
        keys.setVisibility(mode != MODE_IME ? VISIBLE : GONE);
        layoutWidth = layoutHeight = 0;
        renderKeysIfNeeded(getMeasuredWidth());
    }

    private void renderKeysIfNeeded(int width) {
        if (mode == MODE_IME) return;
        int height = keyAreaHeight();
        if (layoutWidth == width && layoutHeight == height) return;
        layoutWidth = width;
        layoutHeight = height;
        grid = null;
        keys.removeAllViews();

        if (mode == MODE_SHORTCUTS) {
            keys.addView(shortcutPanel.create(), new LayoutParams(-1, -1));
            return;
        }

        // Top modifier bar: [ ] 组合键模式 + Ctrl + Shift + Alt + Win
        LinearLayout modBar = ui.row();
        modBar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout comboWrap = ui.row();
        comboWrap.setGravity(Gravity.CENTER_VERTICAL);
        comboWrap.setPadding(ui.dp(6), 0, ui.dp(8), 0);
        CheckBox comboBox = new CheckBox(getContext());
        comboBox.setChecked(comboMode);
        comboBox.setButtonTintList(android.content.res.ColorStateList.valueOf(comboMode ? 0xFF3A8BFF : 0xFFD1D1D6));
        comboBox.setOnCheckedChangeListener((btn, checked) -> {
            comboMode = checked;
            if (!checked) { modifiers.clear(); layoutWidth = layoutHeight = 0; render(); }
        });
        comboWrap.addView(comboBox, ui.size(28, 28));
        TextView comboText = ui.text(L10n.tr("组合键模式"), 12, false);
        comboText.setTextColor(0xFFE5E5EA);
        comboWrap.addView(comboText);
        comboWrap.setOnClickListener(v -> comboBox.toggle());
        modBar.addView(comboWrap, new LayoutParams(-2, -1));

        String[] mods = {"Ctrl", "Shift", "Alt", "Win"};
        for (String m : mods) {
            int code = modifier(m);
            boolean active = modifiers.contains(code);
            TextView modBtn = ui.action(m.equals("Win") ? RemoteShortcuts.modifierName(91, hostPlatform) : m,
                    active ? Color.WHITE : 0xFFE5E5EA, () -> toggleModifier(code));
            modBtn.setTextSize(13);
            modBtn.setMinHeight(0);
            modBtn.setTypeface(android.graphics.Typeface.DEFAULT);
            GradientDrawable bg = ui.background(active ? 0xFF3A8BFF : 0xFF282A30, 6);
            if (active) bg.setStroke(ui.dp(1), 0xFF60A5FA);
            modBtn.setBackground(bg);
            LayoutParams lp = new LayoutParams(0, -1, 1);
            lp.setMargins(ui.dp(3), ui.dp(2), ui.dp(3), ui.dp(2));
            modBar.addView(modBtn, lp);
        }
        keys.addView(modBar, new LayoutParams(-1, ui.dp(38)));

        // Keyboard rows (4 rows, 10 columns each)
        grid = ui.column();
        keys.addView(grid, new LayoutParams(-1, 0, 1));

        String[][] rows;
        if (!functions) {
            rows = new String[][]{
                {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
                {"Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"},
                {"A", "S", "D", "F", "G", "H", "J", "K", "L", "⌫"},
                {"Z", "X", "C", "V", "B", "N", "M", "Space", "Enter"}
            };
        } else {
            rows = new String[][]{
                {"_", "+", "{", "}", "|", ":", "\"", "<", ">", "?"},
                {"F1", "F2", "F3", "F4", "PrtScr", "ScrLK", "Pause", "Esc", "Tab", "~"},
                {"F5", "F6", "F7", "F8", "Ins", "Home", "PgUp", "Caps", "▲", ""},
                {"F9", "F10", "F11", "F12", "Del", "End", "PgDn", "◄", "▼", "►"}
            };
        }
        for (String[] row : rows) {
            grid.addView(buildKeyRow(row), new LayoutParams(-1, 0, 1));
        }

        // Bottom page dots indicator (clickable to flip between page 1 & page 2)
        LinearLayout dots = ui.row();
        dots.setGravity(Gravity.CENTER);
        dots.setClickable(true);
        dots.setOnClickListener(v -> { feedback(v); functions = !functions; layoutWidth = layoutHeight = 0; render(); });
        for (int i = 0; i < 2; i++) {
            final boolean targetFn = (i == 1);
            View dot = new View(getContext());
            boolean active = (functions == targetFn);
            dot.setBackground(ui.background(active ? Color.WHITE : 0xFF555761, 2));
            dot.setOnClickListener(v -> {
                if (functions != targetFn) { feedback(v); functions = targetFn; layoutWidth = layoutHeight = 0; render(); }
            });
            LayoutParams dp = new LayoutParams(ui.dp(active ? 24 : 14), ui.dp(4));
            dp.setMargins(ui.dp(4), ui.dp(6), ui.dp(4), ui.dp(4));
            dots.addView(dot, dp);
        }
        keys.addView(dots, new LayoutParams(-1, ui.dp(24)));
    }

    private LinearLayout buildKeyRow(String[] values) {
        LinearLayout line = ui.row();
        line.setGravity(Gravity.CENTER);
        for (String value : values) {
            LayoutParams p;
            if (value.isEmpty()) {
                p = new LayoutParams(0, -1, 1);
                p.setMargins(ui.dp(2.5f), ui.dp(2.5f), ui.dp(2.5f), ui.dp(2.5f));
                line.addView(new View(getContext()), p);
                continue;
            }
            float weight = value.equals("Space") ? 1.5f : value.equals("Enter") ? 1.5f : 1f;
            String displayLabel = formatKeyLabel(value);
            TextView key = ui.action(displayLabel, Color.WHITE, () -> { feedback(this); pressKey(value); });
            key.setPadding(0, 0, 0, 0);
            key.setTypeface(android.graphics.Typeface.DEFAULT);
            key.setTextSize(displayLabel.length() > 3 ? 11 : displayLabel.contains("\n") ? 11 : 14);
            key.setLineSpacing(0, 0.85f);
            key.setMinHeight(0);
            key.setMaxLines(2);

            StateListDrawable bg = new StateListDrawable();
            bg.addState(new int[]{android.R.attr.state_pressed}, ui.background(0xFF4A4D57, 6));
            bg.addState(new int[]{}, ui.background(0xFF282A30, 6));
            key.setBackground(bg);

            p = new LayoutParams(0, -1, weight);
            p.setMargins(ui.dp(2.5f), ui.dp(2.5f), ui.dp(2.5f), ui.dp(2.5f));
            line.addView(key, p);
        }
        return line;
    }

    private String formatKeyLabel(String v) {
        return switch (v) {
            case "_" -> "_\n-";
            case "+" -> "+\n=";
            case "{" -> "{\n[";
            case "}" -> "}\n]";
            case "|" -> "|\n\\";
            case ":" -> ":\n;";
            case "\"" -> "\"\n'";
            case "<" -> "<\n,";
            case ">" -> ">\n.";
            case "?" -> "?\n/";
            case "~" -> "~\n`";
            default -> v;
        };
    }

    private void toggleModifier(int code) {
        if (!modifiers.add(code)) modifiers.remove(code);
        layoutWidth = layoutHeight = 0;
        render();
=======
        }else normalIme(show||measureOnly);
    }
    private void normalIme(boolean show){
        InputMethodManager manager=getContext().getSystemService(InputMethodManager.class);
        if(show){if(computer)editor.requestFocus();else editor.start();manager.showSoftInput(editor,InputMethodManager.SHOW_IMPLICIT);}
        else manager.hideSoftInputFromWindow(editor.getWindowToken(),0);
    }
    private void render(){
        setBackgroundColor(dark()?0xFF202124:0xFFE8EAED);
        switchButton.setText(computer?L10n.tr("系统键盘"):L10n.tr("电脑键盘"));switchButton.setTextColor(foreground());
        lettersButton.setVisibility(computer&&!shortcuts?VISIBLE:GONE);functionsButton.setVisibility(computer&&!shortcuts?VISIBLE:GONE);
        quickScroll.setVisibility(computer?GONE:VISIBLE);panelTitle.setVisibility(computer&&shortcuts?VISIBLE:GONE);panelTitle.setTextColor(foreground());
        quickKeys.removeAllViews();for(RemoteShortcuts.Item item:shortcutPanel.store.pinned(hostPlatform)){TextView key=button(item.title(),()->sendShortcut(item));key.setContentDescription(item.title()+", "+item.chord());quickKeys.addView(key,new LayoutParams(-2,ui.dp(44)));}
        for(TextView view:new TextView[]{lettersButton,functionsButton}){
            boolean selected=(view==functionsButton)==functions;view.setSelected(selected);
            view.setTextColor(selected?(dark()?0xFFA8C7FA:0xFF185ABC):foreground());
            view.setBackground(ui.background(selected?(dark()?0xFF394457:0xFFD2E3FC):Color.TRANSPARENT,6));
        }
        keys.setVisibility(computer?VISIBLE:GONE);layoutWidth=layoutHeight=0;renderKeysIfNeeded(getMeasuredWidth());
    }
    private void renderKeysIfNeeded(int width){
        if(!computer)return;int height=keyAreaHeight();
        if(layoutWidth==width&&layoutHeight==height)return;layoutWidth=width;layoutHeight=height;
        stopRepeat();keyViews.clear();keys.removeAllViews();
        if(shortcuts){keys.addView(shortcutPanel.create(),new LayoutParams(-1,-1));return;}
        boolean landscape=getResources().getConfiguration().screenWidthDp>getResources().getConfiguration().screenHeightDp;
        String[][] upper;
        if(!functions)upper=new String[][]{{"1","2","3","4","5","6","7","8","9","0"},{"q","w","e","r","t","y","u","i","o","p"},{"a","s","d","f","g","h","j","k","l"}};
        else if(landscape)upper=new String[][]{{"`","-","=","[","]","\\",";","'",",",".","/"},{"F1","F2","F3","F4","F5","F6","F7","F8","F9","F10","F11","F12"},{"Esc","Tab","Caps","Ins","Del","Home","End"}};
        else upper=new String[][]{{"`","-","=","[","]","\\",";","'",",",".","/"},{"F1","F2","F3","F4","F5","F6"},{"F7","F8","F9","F10","F11","F12"},{"Esc","Tab","Caps","Ins","Del","Home","End"}};
        LinearLayout upperKeys=ui.column();keys.addView(upperKeys,new LayoutParams(-1,0,1));
        for(String[] row:upper)upperKeys.addView(keyRow(row),new LayoutParams(-1,0,1));
        // The same bottom two rows keep their geometry on both pages.
        int rowHeight=Math.max(1,(height-ui.dp(8))/5);
        keys.addView(keyRow(functions?new String[]{"⇧","←","↓","↑","→","PgUp","PgDn","⌫"}:new String[]{"⇧","z","x","c","v","b","n","m","⌫"}),new LayoutParams(-1,rowHeight));
        keys.addView(keyRow(hostPlatform.equals("windows")
                ? new String[]{"Ctrl","Start","Win","Alt","空格","Enter"}
                : new String[]{"Ctrl","Win","Alt","空格","Enter"}),new LayoutParams(-1,rowHeight));
    }
    private LinearLayout keyRow(String[] values){
        LinearLayout line=ui.row();line.setGravity(Gravity.CENTER);
        for(String value:values){
            TextView key=button("",()->key(value));key.setPadding(0,0,0,0);
            keyViews.put(value,key);updateKeyFace(value,key);
            key.setTextSize(value.length()>1?12:18);key.setSingleLine(true);
            boolean special=value.length()>1||value.equals("⇧")||value.equals("⌫");
            int color=special?(dark()?0xFF30343B:0xFFD0D5DC):(dark()?0xFF3C4043:Color.WHITE);
            StateListDrawable background=new StateListDrawable();
            background.addState(new int[]{android.R.attr.state_pressed},ui.background(dark()?0xFF68717D:0xFFBDC9D8,7));
            if(modifier(value)!=0)background.addState(new int[]{android.R.attr.state_selected},ui.background(dark()?0xFF596D8C:0xFFA8C7FA,7));
            background.addState(new int[]{},ui.background(color,7));
            key.setBackground(background);
            if(value.equals("⇧"))key.setContentDescription("Shift");else if(value.equals("⌫"))key.setContentDescription(L10n.tr("退格"));
            if(value.equals("⌫")||value.equals("Del"))repeatable(key,keyCode(value));
            // Both penultimate rows allocate exactly 1/8 to Shift and Backspace.
            boolean penultimate=values[0].equals("⇧");float weight=value.equals("空格")?4:1;
            if(penultimate)weight=value.equals("⇧")||value.equals("⌫")?1:(6f/(values.length-2));
            boolean edge=penultimate&&(value.equals("⇧")||value.equals("⌫"));
            int edgeWidth=Math.max(1,(layoutWidth-ui.dp(6))/8-ui.dp(5));
            LayoutParams p=new LayoutParams(edge?edgeWidth:0,-1,edge?0:weight);p.setMargins(ui.dp(2.5f),ui.dp(3),ui.dp(2.5f),ui.dp(3));line.addView(key,p);
        }
        return line;
    }
    private void updateKeyFace(String value,TextView key){
        String shown=modifiers.contains(16)&&value.length()==1?shifted(value):value;
        if(value.equals("Start"))shown="Win";
        else if(value.equals("Win"))shown=hostPlatform.equals("windows")?"Win+":RemoteShortcuts.modifierName(91,hostPlatform);
        else if(value.equals("Alt"))shown=RemoteShortcuts.modifierName(18,hostPlatform);
        key.setText(L10n.tr(shown));
        key.setSelected(modifiers.contains(modifier(value)));
    }
    private void clearKeyModifiers(){
        if(modifiers.isEmpty())return;
        modifiers.clear();keyViews.forEach(this::updateKeyFace);
    }
    private static int modifier(String value){return switch(value){case "⇧"->16;case "Ctrl"->17;case "Alt"->18;case "Win"->91;default->0;};}
    private static String shifted(String value){
        String plain="1234567890`-=[]\\;',./",shifted="!@#$%^&*()~_+{}|:\"<>?";int index=plain.indexOf(value);
        return index>=0?shifted.substring(index,index+1):value.toUpperCase(java.util.Locale.ROOT);
    }
    private void key(String value){
        if(value.equals("Start")){clearKeyModifiers();actions.key(91);return;}
        int modifier=modifier(value);if(modifier!=0){if(!modifiers.add(modifier))modifiers.remove(modifier);keyViews.forEach(this::updateKeyFace);return;}
        int code=keyCode(value);
        boolean shift = modifiers.contains(16);
        // Let Windows feed the PC keyboard's strokes to its active input method.
        if (!hostPlatform.equals("windows") && value.length() == 1 && KeyMap.ascii(value.charAt(0)) != 0
                && (modifiers.isEmpty() || shift && modifiers.size() == 1)
                && actions.layoutTextEnabled()) {
            actions.text(shift ? shifted(value) : value);
        } else {
            actions.chord(code,modifiers.stream().mapToInt(Integer::intValue).toArray());
        }
        clearKeyModifiers();
    }
    private static int keyCode(String value){
        return switch(value){case "空格"->32;case "Enter"->13;case "⌫"->8;case "Esc"->27;case "Tab"->9;case "Caps"->20;case "Ins"->45;case "Del"->46;case "Home"->36;case "End"->35;case "PgUp"->33;case "PgDn"->34;case "←"->37;case "↑"->38;case "→"->39;case "↓"->40;default->value.startsWith("F")?111+Integer.parseInt(value.substring(1)):KeyMap.ascii(value.charAt(0))&255;};
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility") // The click listener handles accessibility and keyboard activation.
    private void repeatable(TextView key,int code){
        int slop = ViewConfiguration.get(key.getContext()).getScaledTouchSlop();
        key.setOnTouchListener((v,event)->{
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    stopRepeat();
                    repeatView=key;
                    repeatPointer=event.getPointerId(0);
                    repeatCode=code;
                    repeatModifiers=modifiers.stream().mapToInt(Integer::intValue).toArray();
                    // Update one-shot modifiers in place so the pressed key keeps this touch stream.
                    clearKeyModifiers();
                    key.setPressed(true);
                    feedback(key);
                    actions.chord(code,repeatModifiers);
                    key.postDelayed(repeatAction,REPEAT_DELAY_MS);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if(repeatView!=key)break;
                    int index=event.findPointerIndex(repeatPointer);
                    if (index < 0 || event.getX(index) < -slop || event.getX(index) >= key.getWidth() + slop
                            || event.getY(index) < -slop || event.getY(index) >= key.getHeight() + slop) stopRepeat();
                    break;
                case MotionEvent.ACTION_POINTER_UP:
                    if(event.getPointerId(event.getActionIndex())!=repeatPointer)break;
                    // Fall through when the finger that started the repeat lifts.
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if(repeatView==key)stopRepeat();
                    break;
            }
            return true;
        });
    }
    private void repeatKey(){
        if(repeatView==null)return;
        actions.chord(repeatCode,repeatModifiers);
        repeatView.postDelayed(repeatAction,REPEAT_INTERVAL_MS);
    }
    private void stopRepeat(){
        if(repeatView==null)return;
        repeatView.removeCallbacks(repeatAction);
        repeatView.setPressed(false);
        repeatView=null;
>>>>>>> upstream-new (v1.7.10-20261211)
    }

    private static int modifier(String value) {
        return switch (value) {
            case "Shift" -> 16;
            case "Ctrl" -> 17;
            case "Alt" -> 18;
            case "Win" -> 91;
            default -> 0;
        };
    }

    private void pressKey(String value) {
        int code = switch (value) {
            case "Space" -> 32;
            case "Enter" -> 13;
            case "⌫" -> 8;
            case "Esc" -> 27;
            case "Tab" -> 9;
            case "Caps" -> 20;
            case "Ins" -> 45;
            case "Del" -> 46;
            case "Home" -> 36;
            case "End" -> 35;
            case "PgUp" -> 33;
            case "PgDn" -> 34;
            case "PrtScr" -> 44;
            case "ScrLK" -> 145;
            case "Pause" -> 19;
            case "▲" -> 38;
            case "▼" -> 40;
            case "◄" -> 37;
            case "►" -> 39;
            case "_" -> 189;
            case "+" -> 187;
            case "{" -> 219;
            case "}" -> 221;
            case "|" -> 220;
            case ":" -> 186;
            case "\"" -> 222;
            case "<" -> 188;
            case ">" -> 190;
            case "?" -> 191;
            case "~" -> 192;
            default -> value.startsWith("F") && value.length() <= 3
                    ? 111 + Integer.parseInt(value.substring(1))
                    : KeyMap.ascii(value.toLowerCase(java.util.Locale.ROOT).charAt(0)) & 255;
        };
        actions.chord(code, modifiers.stream().mapToInt(Integer::intValue).toArray());
        if (!comboMode && !modifiers.isEmpty()) {
            modifiers.clear();
            layoutWidth = layoutHeight = 0;
            render();
        }
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (!opened || mode != MODE_COMPUTER || grid == null) {
            trackingSwipe = swipingPage = false;
            return false;
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                trackingSwipe = ev.getY() > toolbar.getBottom();
                swipingPage = false;
                swipeStartX = ev.getX();
                swipeStartY = ev.getY();
                return false;
            case MotionEvent.ACTION_MOVE:
                if (!trackingSwipe) return false;
                float dx = ev.getX() - swipeStartX;
                float dy = ev.getY() - swipeStartY;
                if (!swipingPage && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                    swipingPage = true;
                    return true;
                }
                return false;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                trackingSwipe = swipingPage = false;
                return false;
            default:
                return false;
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent ev) {
        if (!opened || mode != MODE_COMPUTER || grid == null) return super.onTouchEvent(ev);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                trackingSwipe = ev.getY() > toolbar.getBottom();
                swipingPage = false;
                swipeStartX = ev.getX();
                swipeStartY = ev.getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!trackingSwipe) return true;
                float dx = ev.getX() - swipeStartX;
                float dy = ev.getY() - swipeStartY;
                if (!swipingPage && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                    swipingPage = true;
                }
                if (swipingPage) {
                    boolean validDirection = (!functions && dx < 0) || (functions && dx > 0);
                    grid.setTranslationX(dx * (validDirection ? 0.45f : 0.15f));
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (swipingPage) {
                    float totalDx = ev.getX() - swipeStartX;
                    float threshold = Math.max(ui.dp(42), getWidth() * 0.12f);
                    swipingPage = false;
                    trackingSwipe = false;
                    if (ev.getActionMasked() == MotionEvent.ACTION_UP
                            && ((!functions && totalDx < -threshold) || (functions && totalDx > threshold))) {
                        functions = !functions;
                        feedback(this);
                        layoutWidth = layoutHeight = 0;
                        render();
                    } else {
                        grid.animate().translationX(0f).setDuration(140).start();
                    }
                    return true;
                }
                trackingSwipe = false;
                return true;
            default:
                return super.onTouchEvent(ev);
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        renderKeysIfNeeded(MeasureSpec.getSize(widthSpec));
        super.onMeasure(widthSpec, heightSpec);
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (opened && mode != MODE_IME && (width != oldWidth || height != oldHeight) && heights.get(sizeKey(), 0) == 0) {
            post(() -> {
                if (opened && mode != MODE_IME && !switching && !measuring && transition == null && heights.get(sizeKey(), 0) == 0) {
                    changeIme(false, true, true);
                }
            });
        }
    }

    @Override protected void onDetachedFromWindow() {
        close();
        super.onDetachedFromWindow();
    }
<<<<<<< local-pro
=======
    @Override public void onWindowFocusChanged(boolean hasWindowFocus){
        super.onWindowFocusChanged(hasWindowFocus);if(!hasWindowFocus)stopRepeat();
    }
    @Override protected void onDetachedFromWindow(){close();super.onDetachedFromWindow();}
>>>>>>> upstream-new (v1.7.10-20261211)
}
