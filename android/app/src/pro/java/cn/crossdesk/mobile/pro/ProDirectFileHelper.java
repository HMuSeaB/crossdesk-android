package cn.crossdesk.mobile.pro;

import android.content.Context;
import cn.crossdesk.mobile.ProBridge;
import java.io.File;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Manages direct desktop-free file browser session inside MainActivity. */
public final class ProDirectFileHelper {
    public interface Host {
        void sendBrowse(JSONObject request);
        void saveCurrentFile();
        void closeSession();
    }

    private final Context context;
    private final Host host;
    private ProFileBrowserPlugin browser;

    public ProDirectFileHelper(Context context, Host host) {
        this.context = context;
        this.host = host;
    }

    public void show(String remoteId, File existingReceivedFile) {
        if (browser == null) {
            browser = new ProFileBrowserPlugin(context, new ProFileBrowserPlugin.Transport() {
                @Override public void send(JSONObject request) { host.sendBrowse(request); }
                @Override public void saveReceivedFile() { host.saveCurrentFile(); }
                @Override public void onClosed() { host.closeSession(); }
            });
        }
        browser.show(remoteId, existingReceivedFile);
    }

    public void onEvent(JSONObject event) {
        if (browser != null && browser.isShowing()) {
            browser.onFileBrowserMessage(event);
        }
    }

    public void onFilesChanged(String remoteId, File existingReceivedFile) {
        if (browser != null && browser.isShowing()) {
            browser.show(remoteId, existingReceivedFile);
        }
    }

    public void dismiss() {
        if (browser != null) {
            browser.dismiss();
            browser = null;
        }
    }
}
