package cn.crossdesk.mobile;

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
final class RemoteFileBrowserDialog {
    interface Transport {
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
    private final MobileUi ui;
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

    RemoteFileBrowserDialog(Context context, Transport transport) {
        this.context = context;
        this.ui = new MobileUi(context);
        this.transport = transport;
    }

    void show(String remoteId, File existingReceivedFile) {
        this.deviceScope = (remoteId == null || remoteId.isEmpty()) ? "default" : remoteId;
        this.readyToSave = existingReceivedFile;
        this.homePath = "";
        this.currentPath = "";
        this.parentPath = "";
        loadBookmarks();
        dismiss(false);

        LinearLayout root = ui.column();
        root.setBackground(ui.background(MobileUi.SURFACE, 16));
        root.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(14));

        LinearLayout header = ui.row();
        TextView title = ui.text(L10n.tr("浏览电脑文件"), 16, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        bookmarkButton = chipButton("☆", this::toggleBookmark);
        header.addView(bookmarkButton, ui.size(-2, 32));
        header.addView(new View(context), ui.size(6, 1));

        upButton = chipButton(L10n.tr("上一级"), () -> {
            if (!parentPath.isEmpty()) requestList(parentPath, "");
            else if (!"@roots".equals(currentPath)) requestList("@roots", "");
        });
        header.addView(upButton, ui.size(-2, 32));
        header.addView(new View(context), ui.size(6, 1));

        TextView closeBtn = chipButton(L10n.tr("关闭"), () -> dismiss(true));
        header.addView(closeBtn, ui.size(-2, 32));
        root.addView(header, ui.size(-1, -2));

        ui.gap(root, 8);
        HorizontalScrollView quickScroll = new HorizontalScrollView(context);
        quickScroll.setHorizontalScrollBarEnabled(false);
        quickBar = ui.row();
        quickScroll.addView(quickBar, new ViewGroup.LayoutParams(-2, -2));
        root.addView(quickScroll, ui.size(-1, -2));
        renderQuickBar();

        ui.gap(root, 8);
        pathView = ui.text(L10n.tr("正在读取电脑目录…"), 12, false);
        pathView.setTextColor(MobileUi.SECONDARY);
        pathView.setSingleLine(true);
        pathView.setEllipsize(TextUtils.TruncateAt.START);
        root.addView(pathView, ui.size(-1, -2));

        ui.gap(root, 4);
        statusView = ui.text("", 12, false);
        statusView.setTextColor(MobileUi.BLUE);
        statusView.setVisibility(View.GONE);
        root.addView(statusView, ui.size(-1, -2));

        ui.gap(root, 8);
        ui.divider(root);

        ScrollView scroll = new ScrollView(context);
        listContainer = ui.column();
        scroll.addView(listContainer, new ViewGroup.LayoutParams(-1, -2));
        int maxListHeight = Math.min(ui.dp(320), Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.45f));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, Math.max(ui.dp(140), maxListHeight));
        root.addView(scroll, scrollLp);

        saveButton = ui.action(L10n.tr("保存收到的文件"), Color.WHITE, () -> {
            if (readyToSave != null) transport.saveReceivedFile();
        });
        saveButton.setBackground(ui.background(MobileUi.BLUE, 10));
        saveButton.setMinHeight(ui.dp(40));
        saveButton.setTextSize(14);
        ui.gap(root, 8);
        root.addView(saveButton, ui.size(-1, 40));
        renderSaveButton();

        dialog = new AlertDialog.Builder(context).setView(root).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        dialog.setOnDismissListener(d -> {
            cancelTimeout();
            transport.onClosed();
        });
        dialog.show();

        requestList("", "");
    }

    void dismiss() {
        dismiss(false);
    }

    private void dismiss(boolean notify) {
        cancelTimeout();
        AlertDialog current = dialog;
        dialog = null;
        if (current != null) {
            if (!notify) current.setOnDismissListener(null);
            if (current.isShowing()) current.dismiss();
        }
    }

    boolean isShowing() {
        return dialog != null && dialog.isShowing();
    }

    void onFileBrowserMessage(JSONObject msg) {
        if (!isShowing()) return;
        String op = msg.optString("op", "");
        if ("notice".equals(op)) {
            boolean ok = msg.optBoolean("ok", false);
            String err = msg.optString("error", "");
            if (!ok && !err.isEmpty()) showStatus(L10n.format("传输失败：{0}", err), MobileUi.RED);
            return;
        }
        if (!"reply".equals(op)) return;
        int id = msg.optInt("id", 0);
        if (id == activeCopyRequestId) {
            cancelTimeout();
            if (!msg.optBoolean("ok", false)) {
                showStatus(L10n.format("下载请求失败：{0}", msg.optString("error", "unknown")), MobileUi.RED);
            } else {
                showStatus(L10n.tr("电脑已开始发送文件，请稍候…"), MobileUi.BLUE);
            }
            return;
        }
        if (id != activeListRequestId) return;
        cancelTimeout();
        if (!msg.optBoolean("ok", false)) {
            String err = msg.optString("error", "unavailable");
            showStatus(L10n.format("无法打开目录：{0}", err), MobileUi.RED);
            return;
        }
        int offset = msg.optInt("offset", 0);
        if (offset == 0) entries.clear();
        currentPath = msg.optString("path", currentPath);
        if (homePath.isEmpty() && !currentPath.isEmpty() && !"@roots".equals(currentPath)) {
            homePath = currentPath;
            renderQuickBar();
        }
        parentPath = msg.optString("parent", "");
        pathView.setText("@roots".equals(currentPath) ? L10n.tr("电脑磁盘根目录") : currentPath);
        upButton.setEnabled(!"@roots".equals(currentPath));
        upButton.setAlpha(upButton.isEnabled() ? 1f : 0.45f);
        renderBookmarkButton();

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
        String next = msg.optString("next", "");
        if (msg.optBoolean("truncated", false) && !next.isEmpty()) {
            requestList(currentPath, next);
        } else {
            hideStatusIfLoading();
        }
    }

    void onFileTransfer(String statusText, File received) {
        if (received != null) {
            readyToSave = received;
            renderSaveButton();
        }
        if (!isShowing() || statusText == null || statusText.isEmpty()) return;
        int color = received != null ? MobileUi.GREEN
                : (statusText.contains("失败") ? MobileUi.RED : MobileUi.BLUE);
        showStatus(statusText, color);
    }

    private void renderQuickBar() {
        if (quickBar == null) return;
        quickBar.removeAllViews();
        if (!homePath.isEmpty()) {
            addQuickChip(L10n.tr("下载"), joinPath(homePath, "Downloads"), false, null);
            addQuickChip(L10n.tr("桌面"), joinPath(homePath, "Desktop"), false, null);
            addQuickChip(L10n.tr("文档"), joinPath(homePath, "Documents"), false, null);
            addQuickChip(L10n.tr("主目录"), homePath, false, null);
        }
        addQuickChip(L10n.tr("盘符"), "@roots", false, null);
        for (Bookmark b : bookmarks) {
            addQuickChip("★ " + b.name, b.path, true, () -> removeBookmarkPrompt(b));
        }
    }

    private void addQuickChip(String label, String path, boolean accent, Runnable onLongPress) {
        TextView chip = ui.action(label, accent ? Color.WHITE : MobileUi.INK, () -> requestList(path, ""));
        chip.setTextSize(12);
        chip.setMinHeight(ui.dp(28));
        chip.setPadding(ui.dp(10), 0, ui.dp(10), 0);
        chip.setBackground(ui.background(accent ? 0xFF284D88 : MobileUi.SURFACE_ELEVATED, 14));
        if (onLongPress != null) {
            chip.setOnLongClickListener(v -> { onLongPress.run(); return true; });
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, ui.dp(28));
        lp.setMarginEnd(ui.dp(6));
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
                .setTitle(L10n.tr("删除书签"))
                .setMessage(b.name + "\n" + b.path)
                .setNegativeButton(L10n.tr("取消"), null)
                .setPositiveButton(L10n.tr("删除"), (d, w) -> {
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
        bookmarkButton.setTextColor(marked ? 0xFFFFD60A : MobileUi.INK);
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
            showStatus(L10n.tr("正在加载目录…"), MobileUi.BLUE);
        }
        try {
            JSONObject req = new JSONObject()
                    .put("type", "file_browser")
                    .put("version", 1)
                    .put("id", id)
                    .put("op", "list")
                    .put("path", path)
                    .put("pagination", 1);
            if (!cursor.isEmpty()) req.put("cursor", cursor);
            transport.send(req);
            armTimeout(id, true);
        } catch (Exception ignored) { }
    }

    private void requestDownload(Entry entry) {
        int id = nextRequestId++;
        activeCopyRequestId = id;
        showStatus(L10n.format("正在向电脑请求：{0}", entry.name), MobileUi.BLUE);
        try {
            JSONObject req = new JSONObject()
                    .put("type", "file_browser")
                    .put("version", 1)
                    .put("id", id)
                    .put("op", "copy")
                    .put("paths", new JSONArray().put(entry.path))
                    .put("destination", "mobile");
            transport.send(req);
            armTimeout(id, false);
        } catch (Exception ignored) { }
    }

    private void armTimeout(int requestId, boolean isList) {
        cancelTimeout();
        timeoutRunnable = () -> {
            if (!isShowing()) return;
            if ((isList && activeListRequestId == requestId) || (!isList && activeCopyRequestId == requestId)) {
                showStatus(L10n.tr("电脑未响应远程文件浏览（请确认桌面端为 v1.7.8 或以上）"), MobileUi.RED);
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
            TextView empty = ui.text(L10n.tr("当前目录为空"), 13, false);
            empty.setTextColor(MobileUi.SECONDARY);
            empty.setPadding(0, ui.dp(24), 0, ui.dp(24));
            empty.setGravity(Gravity.CENTER);
            listContainer.addView(empty, ui.size(-1, -2));
            return;
        }
        for (Entry entry : entries) {
            LinearLayout row = ui.row();
            row.setPadding(ui.dp(8), ui.dp(10), ui.dp(8), ui.dp(10));
            row.setBackground(ui.background(Color.TRANSPARENT, 8));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                if (entry.directory) {
                    requestList(entry.path, "");
                } else if (!entry.link) {
                    requestDownload(entry);
                }
            });

            TextView nameView = ui.text((entry.directory ? "📁 " : "📄 ") + entry.name, 14, entry.directory);
            nameView.setSingleLine(true);
            nameView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            row.addView(nameView, new LinearLayout.LayoutParams(0, -2, 1f));

            if (!entry.directory) {
                TextView sizeView = ui.text(formatSize(entry.size), 12, false);
                sizeView.setTextColor(MobileUi.SECONDARY);
                sizeView.setPadding(ui.dp(8), 0, 0, 0);
                row.addView(sizeView, ui.size(-2, -2));
            }
            listContainer.addView(row, ui.size(-1, -2));
            ui.divider(listContainer);
        }
    }

    private void renderSaveButton() {
        if (saveButton == null) return;
        if (readyToSave == null) {
            saveButton.setVisibility(View.GONE);
        } else {
            saveButton.setVisibility(View.VISIBLE);
            saveButton.setText(L10n.format("保存收到的文件：{0}", readyToSave.getName()));
        }
    }

    private void showStatus(String text, int color) {
        if (statusView == null) return;
        statusView.setText(text);
        statusView.setTextColor(color);
        statusView.setVisibility(View.VISIBLE);
    }

    private void hideStatusIfLoading() {
        if (statusView != null && statusView.getCurrentTextColor() == MobileUi.BLUE) {
            statusView.setVisibility(View.GONE);
        }
    }

    private TextView chipButton(String label, Runnable click) {
        TextView btn = ui.action(label, MobileUi.INK, click);
        btn.setTextSize(12);
        btn.setMinHeight(ui.dp(32));
        btn.setPadding(ui.dp(10), 0, ui.dp(10), 0);
        btn.setBackground(ui.background(MobileUi.SURFACE_ELEVATED, 8));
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
}
