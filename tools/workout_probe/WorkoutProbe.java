package io.github.thiagojosetj.flowgymtestprobe;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.Xml;
import android.view.accessibility.AccessibilityNodeInfo;

import org.xmlpull.v1.XmlSerializer;

import java.io.IOException;
import java.io.StringWriter;

/** Read one frame on the disposable AOSP runner. The workout clock never stops for a dump. */
public final class WorkoutProbe extends Instrumentation {
    private static final String APP = "io.github.thiagojosetj.flowgym";
    private static final String FIRST = "Série 1: marcar como feita";

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override
    public void onStart() {
        UiAutomation ui = getUiAutomation();
        AccessibilityServiceInfo info = ui.getServiceInfo();
        info.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                | AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS;
        ui.setServiceInfo(info);
        Bundle result = new Bundle();
        try {
            result.putString("workout", snapshot(ui.getRootInActiveWindow()));
            finish(Activity.RESULT_OK, result);
        } catch (IOException | RuntimeException unavailable) {
            finish(Activity.RESULT_CANCELED, new Bundle());
        }
    }

    static String snapshot(AccessibilityNodeInfo root) throws IOException {
        StringWriter out = new StringWriter();
        XmlSerializer xml = Xml.newSerializer();
        xml.setOutput(out);
        xml.startTag(null, "hierarchy");
        append(root, xml);
        xml.endTag(null, "hierarchy");
        xml.flush();
        return out.toString();
    }

    private static void append(AccessibilityNodeInfo node, XmlSerializer xml) throws IOException {
        if (node == null || !APP.equals(String.valueOf(node.getPackageName()))) {
            return;
        }
        String id = node.getViewIdResourceName();
        xml.startTag(null, "node");
        // Retain the row structure for the first-set check, never arbitrary labels or notes.
        if (node.isVisibleToUser() && id != null
                && (id.startsWith(APP + ":id/") || id.equals("android:id/button1"))) {
            String key = id.substring(id.indexOf('/') + 1);
            switch (key) {
                case "progress":
                case "weight_input":
                case "reps_input":
                case "button_done":
                case "rest_skip":
                case "button_finish":
                case "alertTitle":
                case "button1":
                    Rect bounds = new Rect();
                    node.getBoundsInScreen(bounds);
                    xml.attribute(null, "resource-id", id);
                    xml.attribute(null, "package", APP);
                    xml.attribute(null, "bounds", bounds.toShortString());
                    xml.attribute(null, "enabled", Boolean.toString(node.isEnabled()));
                    xml.attribute(null, "clickable", Boolean.toString(node.isClickable()));
                    if ("android.widget.EditText".equals(String.valueOf(node.getClassName()))) {
                        xml.attribute(null, "class", "android.widget.EditText");
                    }
                    if ("button_done".equals(key) && FIRST.equals(String.valueOf(node.getContentDescription()))) {
                        xml.attribute(null, "content-desc", FIRST);
                    }
                    xml.attribute(null, "text", expectedText(key, node.getText()));
                    break;
                default:
                    break;
            }
        }
        for (int i = 0; i < node.getChildCount(); ++i) {
            append(node.getChild(i), xml);
        }
        xml.endTag(null, "node");
    }

    private static String expectedText(String key, CharSequence actual) {
        if (actual == null) {
            return "";
        }
        switch (key) {
            case "progress":
                return match(actual, "0 de 3 séries", "1 de 3 séries");
            case "weight_input":
                return match(actual, "40");
            case "reps_input":
                return match(actual, "10");
            case "alertTitle":
                return match(actual, "Finalizar treino?", "Treino concluído");
            case "button1":
                return match(actual, "Finalizar", "Fechar");
            default:
                return "";
        }
    }

    private static String match(CharSequence actual, String... expected) {
        for (String value : expected) {
            if (value.equalsIgnoreCase(actual.toString())) {
                return value;
            }
        }
        return "";
    }
}
