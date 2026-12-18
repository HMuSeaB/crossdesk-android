package cn.crossdesk.mobile.pro;

import cn.crossdesk.mobile.ProBridge;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Remote file browser dialog backed by the upstream CrossDesk file_browser control protocol. */
public final class ProFileBrowserPlugin {
    public interface Transport {
        void send(JSONObject request);
        void saveReceivedFile();
        default void onClosed() { }
    }

    private static final String PREFS_NAME = "crossdesk_file_bookmarks";

    private static final class Entry {
        final String name, path;
        final boolean directory, link;
        final long size;
        Entry(String name, String path, boolean directory, long size, boolean link) {
            this.name = name;
            this.path = path;
            this.directory = directory;
            this.size = size;
            this.link = link;
        }
    }

    private static final class Bookmark {
        final String name, path;
        Bookmark(String name, String path) {
            this.name = name;
            this.path = path;
        }
    }

    private final Context context;
        private final Transport transport;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Entry> entries = new ArrayList<>();
    private final List<Bookmark> bookmarks = new ArrayList<>();

    private AlertDialog dialog;
    private TextView pathView, statusView, upButton, bookmarkButton, saveButton;
    private LinearLayout quickBar, listContainer;
    private String deviceScope = "default";
    private String homePath = "";
    private String currentPath = "";
    private String parentPath = "";
    private int nextRequestId = 1;
    private int activeListRequestId = 0;
    private int activeCopyRequestId = 0;
    private File readyToSave;
    private Runnable timeoutRunnable;

    public ProFileBrowserPlugin(Context context, Transport transport) {
        this.context = context;
        this.transport = transport;
    }

    public void show(String remoteId, File existingReceivedFile) {
        this.deviceScope = (remoteId == null || remoteId.isEmpty()) ? "default" : remoteId;
        this.readyToSave = existingReceivedFile;
        this.homePath = "";
        this.currentPath = "";
        this.parentPath = "";
        loadBookmarks();
        dismiss(false);

        LinearLayout root = ProBridge.card(context, 16);
        root.setPadding(ProBridge.dp(context, 14), ProBridge.dp(context, 14), ProBridge.dp(context, 14), ProBridge.dp(context, 14));

        LinearLayout header = makeRow(context);
        TextView title = ProBridge.text(context, ProBridge.tr("浏览电脑文件"), 16, true);
        title.setTextColor(ProBridge.colorInk(context));
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        bookmarkButton = chipButton("☆", this::toggleBookmark);
        header.addView(bookmarkButton, makeSize(context, -2, 32));
        header.addView(new View(context), makeSize(context, 6, 1));

        upButton = chipButton(ProBridge.tr("上一级"), () -> {
            if (!parentPath.isEmpty()) requestList(parentPath, "");
            else if (!"@roots".equals(currentPath)) requestList("@roots", "");
        });
        header.addView(upButton, makeSize(context, -2, 32));
        header.addView(new View(context), makeSize(context, 6, 1));

        TextView closeBtn = chipButton(ProBridge.tr("关闭"), () -> dismiss(true));
        header.addView(closeBtn, makeSize(context, -2, 32));
        root.addView(header, makeSize(context, -1, -2));

        addGap(context, root, 8);
        HorizontalScrollView quickScroll = new HorizontalScrollView(context);
        quickScroll.setHorizontalScrollBarEnabled(false);
        quickBar = makeRow(context);
        quickScroll.addView(quickBar, new ViewGroup.LayoutParams(-2, -2));
        root.addView(quickScroll, makeSize(context, -1, -2));
        renderQuickBar();

        addGap(context, root, 8);
        pathView = ProBridge.text(context, ProBridge.tr("正在读取电脑目录…"), 12, false);
        pathView.setTextColor(0xFF8E8E93);
        pathView.setSingleLine(true);
        pathView.setEllipsize(TextUtils.TruncateAt.START);
        root.addView(pathView, makeSize(context, -1, -2));

        addGap(context, root, 4);
        statusView = ProBridge.text(context, "", 12, false);
        statusView.setTextColor(0xFF0A84FF);
        statusView.setVisibility(View.GONE);
        root.addView(statusView, makeSize(context, -1, -2));

        addGap(context, root, 8);
        ProBridge.divider(context, root);

        ScrollView scroll = new ScrollView(context);
        listContainer = makeColumn(context);
        scroll.addView(listContainer, new ViewGroup.LayoutParams(-1, -2));
        int maxListHeight = Math.min(ProBridge.dp(context, 320), Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.45f));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, Math.max(ProBridge.dp(context, 140), maxListHeight));
        root.addView(scroll, scrollLp);

        saveButton = ProBridge.actionText(context, ProBridge.tr("保存收到的文件"), Color.WHITE, () -> {
            if (readyToSave != null) transport.saveReceivedFile();
        });
        saveButton.setBackground(ProBridge.background(context, 0xFF0A84FF, 10));
        saveButton.setMinHeight(ProBridge.dp(context, 40));
        saveButton.setTextSize(14);
        addGap(context, root, 8);
        root.addView(saveButton, makeSize(context, -1, 40));
        renderSaveButton();

        dialog = new AlertDialog.Builder(context).setView(root).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        dialog.setOnDismissListener(d -> {
            cancelTimeout();
            try { transport.send(new JSONObject().put("close", true)); } catch (Exception ignored) { }
            transport.onClosed();
        });
        dialog.show();

        requestList("", "");
    }

    public void dismiss() {
        dismiss(false);
    }

    private void dismiss(boolean notify) {
        cancelTimeout();
        AlertDialog current = dialog;
        dialog = null;
        if (current != null) {
            if (!notify) current.setOnDismissListener(null);
            else {
                try { transport.send(new JSONObject().put("close", true)); } catch (Exception ignored) { }
            }
            if (current.isShowing()) current.dismiss();
        }
    }

    public boolean isShowing() {
        return dialog != null && dialog.isShowing();
    }

    public void onFileBrowserMessage(JSONObject msg) {
        if (!isShowing() || msg == null) return;
        String state = msg.optString("state", "");
        switch (state) {
            case "page": {
                cancelTimeout();
                activeListRequestId = 0;
                boolean append = msg.optBoolean("append", false);
                if (!append) {
                    entries.clear();
                    currentPath = msg.optString("path", currentPath);
                    if (homePath.isEmpty() && !currentPath.isEmpty() && !"@roots".equals(currentPath)) {
                        homePath = currentPath;
                        renderQuickBar();
                    }
                    parentPath = msg.optString("parent", "");
                    pathView.setText("@roots".equals(currentPath) ? ProBridge.tr("电脑磁盘根目录") : currentPath);
                    upButton.setEnabled(!"@roots".equals(currentPath));
                    upButton.setAlpha(upButton.isEnabled() ? 1f : 0.45f);
                    renderBookmarkButton();
                }
                JSONArray arr = msg.optJSONArray("entries");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject item = arr.optJSONObject(i);
                        if (item == null) continue;
                        String name = item.optString("name", "");
                        if (name.isEmpty()) continue;
                        String itemPath = item.optString("path", "");
                        if (itemPath.isEmpty()) itemPath = joinPath(currentPath, name);
                        entries.add(new Entry(
                                name,
                                itemPath,
                                item.optBoolean("directory", false),
                                item.optLong("size", 0L),
                                item.optBoolean("link", false)));
                    }
                }
                renderEntries();
                if (msg.optBoolean("more", false)) {
                    showStatus(ProBridge.tr("正在加载目录…"), 0xFF0A84FF);
                } else {
                    hideStatusIfLoading();
                }
                break;
            }
            case "error":
                cancelTimeout();
                activeListRequestId = 0;
                showStatus(ProBridge.tr("无法打开目录，请点击重试"), 0xFFFF3B30);
                break;
            case "unsupported":
                cancelTimeout();
                activeListRequestId = 0;
                activeCopyRequestId = 0;
                showStatus(ProBridge.tr("远端不支持远程文件浏览（请确认桌面端为 v1.7.8 或以上）"), 0xFFFF3B30);
                break;
            case "queued":
                cancelTimeout();
                activeCopyRequestId = 0;
                showStatus(ProBridge.tr("电脑已开始发送文件，请稍候…"), 0xFF0A84FF);
                break;
            case "failed":
                cancelTimeout();
                activeCopyRequestId = 0;
                showStatus(ProBridge.tr("下载请求失败，请重试"), 0xFFFF3B30);
                break;
            default:
                break;
        }
    }

    void onFileTransfer(String statusText, File received) {
        if (received != null) {
            readyToSave = received;
            renderSaveButton();
        }
        if (!isShowing() || statusText == null || statusText.isEmpty()) return;
        int color = received != null ? 0xFF34C759
                : (statusText.contains("失败") ? 0xFFFF3B30 : 0xFF0A84FF);
        showStatus(statusText, color);
    }

    private void renderQuickBar() {
        if (quickBar == null) return;
        quickBar.removeAllViews();
        if (!homePath.isEmpty()) {
            addQuickChip(ProBridge.tr("下载"), joinPath(homePath, "Downloads"), false, null);
            addQuickChip(ProBridge.tr("桌面"), joinPath(homePath, "Desktop"), false, null);
            addQuickChip(ProBridge.tr("文档"), joinPath(homePath, "Documents"), false, null);
            addQuickChip(ProBridge.tr("主目录"), homePath, false, null);
        }
        addQuickChip(ProBridge.tr("盘符"), "@roots", false, null);
        for (Bookmark b : bookmarks) {
            addQuickChip("★ " + b.name, b.path, true, () -> removeBookmarkPrompt(b));
        }
    }

    private void addQuickChip(String label, String path, boolean accent, Runnable onLongPress) {
        int textColor = accent ? Color.WHITE : ProBridge.colorInk(context);
        int bgColor = accent ? 0xFF284D88 : ProBridge.colorControl(context);
        TextView chip = ProBridge.actionText(context, label, textColor, () -> requestList(path, ""));
        chip.setTextSize(12);
        chip.setMinHeight(ProBridge.dp(context, 28));
        chip.setPadding(ProBridge.dp(context, 10), 0, ProBridge.dp(context, 10), 0);
        chip.setBackground(ProBridge.background(context, bgColor, 14));
        if (onLongPress != null) {
            chip.setOnLongClickListener(v -> { onLongPress.run(); return true; });
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, ProBridge.dp(context, 28));
        lp.setMarginEnd(ProBridge.dp(context, 6));
        quickBar.addView(chip, lp);
    }

    private void toggleBookmark() {
        if (currentPath.isEmpty() || "@roots".equals(currentPath)) return;
        int idx = indexOfBookmark(currentPath);
        if (idx >= 0) {
            bookmarks.remove(idx);
            saveBookmarks();
            renderQuickBar();
            renderBookmarkButton();
            return;
        }
        String label = leafName(currentPath);
        bookmarks.add(new Bookmark(label, currentPath));
        saveBookmarks();
        renderQuickBar();
        renderBookmarkButton();
    }

    private void removeBookmarkPrompt(Bookmark b) {
        new AlertDialog.Builder(context)
                .setTitle(ProBridge.tr("删除书签"))
                .setMessage(b.name + "\n" + b.path)
                .setNegativeButton(ProBridge.tr("取消"), null)
                .setPositiveButton(ProBridge.tr("删除"), (d, w) -> {
                    bookmarks.remove(b);
                    saveBookmarks();
                    renderQuickBar();
                    renderBookmarkButton();
                })
                .show();
    }

    private void renderBookmarkButton() {
        if (bookmarkButton == null) return;
        boolean canBookmark = !currentPath.isEmpty() && !"@roots".equals(currentPath);
        boolean marked = canBookmark && indexOfBookmark(currentPath) >= 0;
        bookmarkButton.setEnabled(canBookmark);
        bookmarkButton.setAlpha(canBookmark ? 1f : 0.45f);
        bookmarkButton.setText(marked ? "★" : "☆");
        bookmarkButton.setTextColor(marked ? 0xFFFFD60A : ProBridge.colorInk(context));
    }

    private int indexOfBookmark(String path) {
        for (int i = 0; i < bookmarks.size(); i++) {
            if (bookmarks.get(i).path.equalsIgnoreCase(path)) return i;
        }
        return -1;
    }

    private void loadBookmarks() {
        bookmarks.clear();
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(deviceScope, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String name = o.optString("name", ""), path = o.optString("path", "");
                if (!name.isEmpty() && !path.isEmpty()) bookmarks.add(new Bookmark(name, path));
            }
        } catch (Exception ignored) { }
    }

    private void saveBookmarks() {
        JSONArray arr = new JSONArray();
        for (Bookmark b : bookmarks) {
            try { arr.put(new JSONObject().put("name", b.name).put("path", b.path)); }
            catch (Exception ignored) { }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(deviceScope, arr.toString()).apply();
    }

    private void requestList(String path, String cursor) {
        int id = nextRequestId++;
        activeListRequestId = id;
        if (cursor.isEmpty()) {
            showStatus(ProBridge.tr("正在加载目录…"), 0xFF0A84FF);
        }
        try {
            JSONObject req = new JSONObject().put("path", path == null ? "" : path);
            transport.send(req);
            armTimeout(id, true);
        } catch (Exception ignored) { }
    }

    private void requestDownload(Entry entry) {
        if (currentPath.isEmpty() || "@roots".equals(currentPath)) return;
        int id = nextRequestId++;
        activeCopyRequestId = id;
        showStatus(ProBridge.format("正在向电脑请求：{0}", entry.name), 0xFF0A84FF);
        try {
            JSONObject req = new JSONObject()
                    .put("path", currentPath)
                    .put("names", new JSONArray().put(entry.name));
            transport.send(req);
            armTimeout(id, false);
        } catch (Exception ignored) { }
    }

    private void armTimeout(int requestId, boolean isList) {
        cancelTimeout();
        timeoutRunnable = () -> {
            if (!isShowing()) return;
            if ((isList && activeListRequestId == requestId) || (!isList && activeCopyRequestId == requestId)) {
                showStatus(ProBridge.tr("电脑未响应远程文件浏览（请确认桌面端为 v1.7.8 或以上）"), 0xFFFF3B30);
            }
        };
        handler.postDelayed(timeoutRunnable, 8000);
    }

    private void cancelTimeout() {
        if (timeoutRunnable != null) {
            handler.removeCallbacks(timeoutRunnable);
            timeoutRunnable = null;
        }
    }

    private void renderEntries() {
        listContainer.removeAllViews();
        if (entries.isEmpty()) {
            TextView empty = ProBridge.text(context, ProBridge.tr("当前目录为空"), 13, false);
            empty.setTextColor(0xFF8E8E93);
            empty.setPadding(0, ProBridge.dp(context, 24), 0, ProBridge.dp(context, 24));
            empty.setGravity(Gravity.CENTER);
            listContainer.addView(empty, makeSize(context, -1, -2));
            return;
        }
        for (Entry entry : entries) {
            LinearLayout row = makeRow(context);
            row.setPadding(ProBridge.dp(context, 8), ProBridge.dp(context, 10), ProBridge.dp(context, 8), ProBridge.dp(context, 10));
            row.setBackground(ProBridge.background(context, Color.TRANSPARENT, 8));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                if (entry.directory) {
                    requestList(entry.path, "");
                } else if (!entry.link) {
                    requestDownload(entry);
                }
            });

            TextView nameView = ProBridge.text(context, (entry.directory ? "📁 " : "📄 ") + entry.name, 14, entry.directory);
            nameView.setTextColor(ProBridge.colorInk(context));
            nameView.setSingleLine(true);
            nameView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            row.addView(nameView, new LinearLayout.LayoutParams(0, -2, 1f));

            if (!entry.directory) {
                TextView sizeView = ProBridge.text(context, formatSize(entry.size), 12, false);
                sizeView.setTextColor(0xFF8E8E93);
                sizeView.setPadding(ProBridge.dp(context, 8), 0, 0, 0);
                row.addView(sizeView, makeSize(context, -2, -2));
            }
            listContainer.addView(row, makeSize(context, -1, -2));
            ProBridge.divider(context, listContainer);
        }
    }

    private void renderSaveButton() {
        if (saveButton == null) return;
        if (readyToSave == null) {
            saveButton.setVisibility(View.GONE);
        } else {
            saveButton.setVisibility(View.VISIBLE);
            saveButton.setText(ProBridge.format("保存收到的文件：{0}", readyToSave.getName()));
        }
    }

    private void showStatus(String text, int color) {
        if (statusView == null) return;
        statusView.setText(text);
        statusView.setTextColor(color);
        statusView.setVisibility(View.VISIBLE);
    }

    private void hideStatusIfLoading() {
        if (statusView != null && statusView.getCurrentTextColor() == 0xFF0A84FF) {
            statusView.setVisibility(View.GONE);
        }
    }

    private TextView chipButton(String label, Runnable click) {
        TextView btn = ProBridge.actionText(context, label, ProBridge.colorInk(context), click);
        btn.setTextSize(12);
        btn.setMinHeight(ProBridge.dp(context, 32));
        btn.setPadding(ProBridge.dp(context, 10), 0, ProBridge.dp(context, 10), 0);
        btn.setBackground(ProBridge.background(context, ProBridge.colorControl(context), 8));
        return btn;
    }

    private static String joinPath(String dir, String name) {
        if (dir == null || dir.isEmpty() || "@roots".equals(dir)) return name;
        String sep = dir.contains("\\") ? "\\" : "/";
        if (dir.endsWith("\\") || dir.endsWith("/")) return dir + name;
        return dir + sep + name;
    }

    private static String leafName(String path) {
        String trimmed = path.replaceAll("[\\\\/]+$", "");
        if (trimmed.isEmpty()) return path;
        int sep = Math.max(trimmed.lastIndexOf('\\'), trimmed.lastIndexOf('/'));
        return sep >= 0 ? trimmed.substring(sep + 1) : trimmed;
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb);
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }

    private static LinearLayout makeColumn(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private static LinearLayout makeRow(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.HORIZONTAL); return l; }
    private static void addGap(Context c, LinearLayout p, int dp) { View v = new View(c); p.addView(v, new LinearLayout.LayoutParams(ProBridge.dp(c, dp), ProBridge.dp(c, dp))); }
    private static LinearLayout.LayoutParams makeSize(Context c, int w, int h) { return new LinearLayout.LayoutParams(w < 0 ? w : ProBridge.dp(c, w), h < 0 ? h : ProBridge.dp(c, h)); }
}
