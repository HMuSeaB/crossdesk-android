package cn.crossdesk.mobile;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
    }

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

    private final Context context;
    private final MobileUi ui;
    private final Transport transport;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Entry> entries = new ArrayList<>();

    private AlertDialog dialog;
    private TextView pathView, statusView, upButton, saveButton;
    private LinearLayout listContainer;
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

    void show(File existingReceivedFile) {
        this.readyToSave = existingReceivedFile;
        dismiss();

        LinearLayout root = ui.column();
        root.setBackground(ui.background(MobileUi.SURFACE, 16));
        root.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(14));

        LinearLayout header = ui.row();
        TextView title = ui.text(L10n.tr("浏览电脑文件"), 16, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView rootsBtn = chipButton(L10n.tr("盘符"), () -> requestList("@roots", ""));
        header.addView(rootsBtn, ui.size(-2, 32));
        View spacer = new View(context);
        header.addView(spacer, ui.size(6, 1));

        upButton = chipButton(L10n.tr("上一级"), () -> {
            if (!parentPath.isEmpty()) requestList(parentPath, "");
            else if (!"@roots".equals(currentPath)) requestList("@roots", "");
        });
        header.addView(upButton, ui.size(-2, 32));
        View spacer2 = new View(context);
        header.addView(spacer2, ui.size(6, 1));

        TextView closeBtn = chipButton(L10n.tr("关闭"), this::dismiss);
        header.addView(closeBtn, ui.size(-2, 32));
        root.addView(header, ui.size(-1, -2));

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
        dialog.setOnDismissListener(d -> cancelTimeout());
        dialog.show();

        requestList(currentPath, "");
    }

    void dismiss() {
        cancelTimeout();
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        dialog = null;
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
        parentPath = msg.optString("parent", "");
        pathView.setText("@roots".equals(currentPath) ? L10n.tr("电脑磁盘根目录") : currentPath);
        upButton.setEnabled(!"@roots".equals(currentPath));
        upButton.setAlpha(upButton.isEnabled() ? 1f : 0.45f);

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

    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb);
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }
}
