package com.gathin.tvhome.mein;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.view.View;
import android.widget.Toast;

import com.gathin.tvhome.MeinBridge;
import com.gathin.tvhome.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Das Eingänge-Dropdown, angepasst übernommen aus MainActivity#showInputs/#openInput des Originals (dort privat).
 * Behalten: HDMI vor AV, CEC-Geräte auf ihrem Port („Apple TV · HDMI 1“), in den TV-Einstellungen ausgeblendete
 * Eingänge weg, unglaubwürdiger HDMI-Status weg, Hardware-Tuner vor Software-Tunern, „Live TV“-Zeile,
 * input_sources / input_action aus config.xml, Öffnen bevorzugt über die Live-TV-App.
 * Weggelassen (betrifft den TCL G08 nicht): Coocaa, Quellen-Panel-Dienst, Einklappen, VPN.
 */
final class InputsMenu {
    private final Activity activity;
    private final String liveTvPkg;
    private final String inputAction;
    private final String inputUriScheme;
    private final List<String> inputSources;

    InputsMenu(Activity activity) {
        this.activity = activity;
        liveTvPkg = activity.getString(R.string.live_tv_package);
        inputAction = activity.getString(R.string.input_action);
        inputUriScheme = activity.getString(R.string.input_uri_scheme);
        inputSources = Arrays.asList(activity.getResources().getStringArray(R.array.input_sources));
    }

    /** Ob es überhaupt etwas umzuschalten gibt (Streaming-Boxen ohne HDMI-Eingang: Pille ausblenden). */
    boolean hasInputs() {
        if (liveTvIntent() != null) return true;
        TvInputManager tim = (TvInputManager) activity.getSystemService(Context.TV_INPUT_SERVICE);
        if (tim == null) return false;
        for (TvInputInfo info : tim.getTvInputList()) {
            if (info.isPassthroughInput() && !info.isHidden(activity)) return true;
        }
        return false;
    }

    void show(View anchor, MenuPopup menu) {
        TvInputManager tim = (TvInputManager) activity.getSystemService(Context.TV_INPUT_SERVICE);
        String tunerId = null;
        boolean tunerIsHw = false, tunerIsAnalog = false, sawNonHdmi = false;
        if (tim != null) {
            List<TvInputInfo> inputs = new ArrayList<>(tim.getTvInputList());
            Collections.sort(inputs, (a, b) -> {
                boolean ha = a.getType() == TvInputInfo.TYPE_HDMI, hb = b.getType() == TvInputInfo.TYPE_HDMI;
                if (ha != hb) return ha ? -1 : 1;
                return String.valueOf(a.loadLabel(activity)).compareToIgnoreCase(String.valueOf(b.loadLabel(activity)));
            });
            Set<String> ids = new HashSet<>();
            for (TvInputInfo info : inputs) ids.add(info.getId());
            Map<String, List<TvInputInfo>> cec = new HashMap<>();
            for (TvInputInfo info : inputs) {
                String parent = info.getParentId();
                if (parent == null || !ids.contains(parent) || !info.isPassthroughInput() || info.isHidden(activity)) continue;
                List<TvInputInfo> onPort = cec.get(parent);
                if (onPort == null) cec.put(parent, onPort = new ArrayList<>());
                onPort.add(info);
            }
            // Manche TVs melden jeden HDMI-Port als verbunden: dann keinen Status zeigen.
            int ports = 0, connected = 0;
            for (TvInputInfo info : inputs) {
                if (!info.isPassthroughInput() || info.getType() != TvInputInfo.TYPE_HDMI) continue;
                if (info.getParentId() != null && ids.contains(info.getParentId())) continue;
                ports++;
                if (tim.getInputState(info.getId()) == TvInputManager.INPUT_STATE_CONNECTED) connected++;
            }
            boolean stateBogus = ports > 1 && connected == ports;
            for (TvInputInfo info : inputs) {
                if (info.getType() == TvInputInfo.TYPE_TUNER
                        && (info.getServiceInfo().applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) {
                    boolean hw = info.getId().matches(".*/HW\\d+$");
                    boolean analog = info.getId().toLowerCase(Locale.ROOT).contains("analog");
                    if (tunerId == null || (hw && !tunerIsHw) || (hw == tunerIsHw && tunerIsAnalog && !analog)
                            || (hw == tunerIsHw && analog == tunerIsAnalog && info.getId().compareTo(tunerId) < 0)) {
                        tunerId = info.getId();
                        tunerIsHw = hw;
                        tunerIsAnalog = analog;
                    }
                }
                if (!info.isPassthroughInput() || info.isHidden(activity)) continue;
                if (Integer.valueOf(-1).equals(MeinBridge.mappedSource(inputSources, info.getId()))) continue;
                if (info.getParentId() != null && ids.contains(info.getParentId())) continue;
                CharSequence l = info.loadLabel(activity);
                String label = l == null ? info.getId() : l.toString();
                boolean hdmi = info.getType() == TvInputInfo.TYPE_HDMI;
                if (hdmi && !label.toUpperCase(Locale.ROOT).contains("HDMI")) label = "HDMI " + label;
                String custom = MeinBridge.tidyInputName(info.loadCustomLabel(activity));
                boolean named = custom != null && !custom.isEmpty() && !custom.equals(label);
                if (!hdmi && !menu.isEmpty() && !sawNonHdmi) menu.separator();
                if (!hdmi) sawNonHdmi = true;
                List<TvInputInfo> devices = cec.get(info.getId());
                if (devices != null) {
                    for (TvInputInfo device : devices) {
                        CharSequence name = MeinBridge.tidyInputName(device.loadCustomLabel(activity));
                        if (name == null || name.length() == 0) name = named ? custom : device.loadLabel(activity);
                        String text = name == null || name.length() == 0 ? label : name + " · " + label;
                        String id = device.getId();
                        menu.add(activity.getDrawable(R.drawable.ic_input), text,
                                status(stateBogus ? -1 : tim.getInputState(id)), () -> openInput(id));
                    }
                    continue;
                }
                if (named) label = custom + " · " + label;
                String id = info.getId();
                // AV-Buchsen haben keine Steckererkennung: kein Status.
                int state = !hdmi || stateBogus ? -1 : tim.getInputState(id);
                menu.add(activity.getDrawable(hdmi ? R.drawable.ic_input : R.drawable.ic_av), label, status(state),
                        () -> openInput(id));
            }
        }
        Intent liveTv = liveTvIntent();
        if (liveTv != null && tunerId != null) {
            Intent tuned = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(TvContract.buildChannelUriForPassthroughInput(tunerId),
                            TvContract.Channels.CONTENT_ITEM_TYPE)
                    .setPackage(liveTvPkg);
            if (tuned.resolveActivity(activity.getPackageManager()) != null) liveTv = tuned;
        }
        if (liveTv != null) {
            if (!menu.isEmpty()) menu.separator();
            Intent open = liveTv;
            menu.add(activity.getDrawable(R.drawable.ic_livetv), activity.getString(R.string.mein_live_tv), null,
                    () -> start(open));
        }
        if (menu.isEmpty()) {
            Toast.makeText(activity, R.string.mein_no_inputs, Toast.LENGTH_SHORT).show();
            return;
        }
        menu.show(anchor, 200);
    }

    private String status(int state) {
        if (state == TvInputManager.INPUT_STATE_CONNECTED) return activity.getString(R.string.mein_connected);
        if (state == TvInputManager.INPUT_STATE_DISCONNECTED) return activity.getString(R.string.mein_not_connected);
        return null;
    }

    private Intent liveTvIntent() {
        if (liveTvPkg.isEmpty()) return null;
        return activity.getPackageManager().getLeanbackLaunchIntentForPackage(liveTvPkg);
    }

    /** Schaltet auf einen Durchleit-Eingang (HDMI, AV), wie MainActivity#openInput. */
    void openInput(String inputId) {
        String sourceId = inputId;
        TvInputManager tim = (TvInputManager) activity.getSystemService(Context.TV_INPUT_SERVICE);
        if (tim != null) {
            try {
                TvInputInfo info = tim.getTvInputInfo(inputId);
                if (info != null && info.getParentId() != null) sourceId = info.getParentId();
            } catch (RuntimeException ignored) {
            }
        }
        Integer source = MeinBridge.mappedSource(inputSources, sourceId);
        if (source != null && source >= 0 && !inputAction.isEmpty()) {
            if (tryStart(inputActionIntent().putExtra("input", source.intValue()))) return;
        } else if (source == null && MeinBridge.inputActionIsComponent(inputAction)) {
            if (tryStart(inputActionIntent())) return;
        }
        Uri uri = TvContract.buildChannelUriForPassthroughInput(inputId);
        Intent view = inputUriScheme.isEmpty()
                ? new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "vnd.android.cursor.item/channel")
                : new Intent(Intent.ACTION_VIEW, uri.buildUpon().scheme(inputUriScheme).build());
        // Erst die TV-App: später installierte Apps können dieselbe URI beanspruchen (sonst Auswahldialog).
        if (!liveTvPkg.isEmpty() && tryStart(new Intent(view).setPackage(liveTvPkg))) return;
        if (tryStart(view)) return;
        if (inputAction.isEmpty() || !tryStart(inputActionIntent().setDataAndType(uri, "vnd.android.cursor.item/channel"))) {
            Toast.makeText(activity, R.string.mein_not_available, Toast.LENGTH_SHORT).show();
        }
    }

    private Intent inputActionIntent() {
        ComponentName c = MeinBridge.inputActionIsComponent(inputAction)
                ? ComponentName.unflattenFromString(inputAction) : null;
        return c != null ? new Intent().setComponent(c) : new Intent(inputAction);
    }

    private boolean tryStart(Intent i) {
        try {
            activity.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private void start(Intent i) {
        if (!tryStart(i)) Toast.makeText(activity, R.string.mein_not_available, Toast.LENGTH_SHORT).show();
    }
}
