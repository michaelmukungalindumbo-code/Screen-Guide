package zm.screenguide;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// v0.166: a stand-in for a chat app, only in GitHub's phone test (WhatsApp cannot be installed there). Plain pages with the button names
// of the owner's recording and of WhatsApp's help pages, so a robot can follow ScreenGuide's ring through a whole task. In Java: this
// runs by itself, without the app's own libraries.
// A row is "kind|name|page it opens|page it opens when held". Kinds: t words, r a row to tap, i an icon (its name only for blind
// users), s chosen now, e a box, m the microphone.
public class PretendChat extends Activity {
    private static final Map<String, String[][]> PAGES = new HashMap<>();
    private static void page(String name, String[] top, String[] body, String[] low) { PAGES.put(name, new String[][] {top, body, low}); }
    private static final String[] TABS = {"s|Chats", "r|Updates", "r|Communities", "r|Calls"};
    private static final String[] CHAT_TOP = {"i|Navigate up|chats", "r|Mum", "i|Voice call|calling", "i|Video call|calling", "i|More options"};
    private static final String[] CHAT_LOW = {"i|Emoji", "e|Message", "i|Attach|panel", "i|Camera", "m|Voice message"};
    private static String[] many(String[] first, int n, String[] last) {
        List<String> l = new ArrayList<>(java.util.Arrays.asList(first));
        for (int i = 1; i <= n; i++) l.add("r|Friend " + i + "|chat");
        l.addAll(java.util.Arrays.asList(last)); return l.toArray(new String[0]);
    }
    // Older messages first; the newest are at the bottom, as in a chat app
    private static String[] talk(String... last) {
        List<String> l = new ArrayList<>(); for (int i = 1; i <= 12; i++) l.add("r|Older message " + i);
        l.addAll(java.util.Arrays.asList(last)); return l.toArray(new String[0]);
    }
    static {
        page("chats", new String[] {"t|Chats app", "i|Camera", "i|More options"}, many(new String[] {"r|Ask or Search", "s|All", "r|Mum|chat", "r|School parents|group"}, 25, new String[] {}), new String[] {"i|New chat|select"});
        page("chat", CHAT_TOP, talk("r|Good morning|chat|held", "t|10:24", "r|See you at church|chat|held", "t|10:31"), CHAT_LOW);
        page("panel", CHAT_TOP, new String[] {"r|Good morning", "r|Document", "r|Camera", "r|Gallery|picker", "r|Audio", "r|Location", "r|Contact", "r|Poll"}, CHAT_LOW);
        page("picker", new String[] {"i|Back|chat", "r|Recents"}, new String[] {"i|Photo taken on 24 Dec 2026 08:10|preview", "i|Photo taken on 23 Dec 2026 17:02|preview"}, new String[] {});
        page("preview", new String[] {"i|Close|picker", "i|Crop and rotate", "i|Add text", "i|Draw"}, new String[] {"t|Today"}, new String[] {"e|Add a caption\u2026", "i|Send|chat"});
        page("held", new String[] {"i|Navigate up|chat", "t|1", "i|Reply", "i|Star", "i|Delete|ask", "i|Forward", "i|More options"}, talk("r|Good morning", "t|10:24"), CHAT_LOW);
        page("ask", new String[] {}, new String[] {"t|Delete message?", "r|Delete for everyone|chat", "r|Delete for me|chat", "r|Cancel|chat"}, new String[] {});
        page("calling", new String[] {}, new String[] {"t|Mum", "t|Ringing\u2026"}, new String[] {"i|Speaker", "i|Mute", "i|End call|chat"});
        page("group", new String[] {"i|Navigate up|chats", "t|School parents", "r|tap here for group info|info", "i|Video call", "i|More options"}, new String[] {"t|You created this group"}, CHAT_LOW);
        page("info", new String[] {"i|Back|group", "i|QR code", "i|More options"}, new String[] {"t|School parents", "t|Group \u00b7 24 members", "r|Add group description", "s|Members", "r|Settings|sets", "t|24 members", "r|Add members",
            "r|View member changes", "r|Group permissions"}, new String[] {});
        page("sets", new String[] {"i|Back|info"}, many(new String[] {"r|Members|info", "s|Settings", "r|Group permissions", "r|Notifications", "r|Media visibility", "r|Encryption", "r|Disappearing messages", "r|Chat lock"}, 0,
            new String[] {"r|Restricted chat", "r|Create a similar group", "r|Add to Favorites", "r|Add to list", "r|Export chat|wrong", "r|Clear chat|wrong", "r|Leave group|sure", "r|Report group|wrong"}), new String[] {});
        page("sure", new String[] {}, new String[] {"t|Leave group: \"School parents\"?", "t|Only admins are notified when you leave a group.", "r|Leave group|wrong", "r|Cancel|sets", "r|Leave and delete for me|busy"}, new String[] {});
        page("busy", new String[] {}, new String[] {"t|Removing\u2026", "t|Please wait a moment"}, new String[] {});
        page("delete", new String[] {}, new String[] {"t|Delete this group?", "r|Cancel|wrong", "r|Delete group|chats"}, new String[] {});
        page("wrong", new String[] {}, new String[] {"t|The wrong button"}, new String[] {});
        // v0.169, for Teach a task: a page that opens 2.3 seconds after its button is tapped, and a button whose tap the phone never reports
        page("studio", new String[] {"i|Close", "t|New video"}, new String[] {"r|Add sound", "r|Choose a picture|slow:Pictures:Picture one", "r|Visibility", "q|Upload Short|quick:Uploading:Hide"}, new String[] {});
        // v0.171: the helper's page, opened on the phone that asked for help
        page("helper", new String[] {}, new String[] {"t|Help on their phone (ScreenGuide)", "t|This is their screen, drawn as boxes with words.", "r|New tab"}, new String[] {});
        // TapThere 0.2: a chat right after the link was sent: it shows the page's name. And a box whose tap the phone never reports.
        page("linked", new String[] {"i|Navigate up|chats", "r|A friend"}, new String[] {"r|Help on their phone (ScreenGuide)", "t|example.org", "t|Just now"}, CHAT_LOW);
        page("finder", new String[] {"x|Find an app"}, new String[] {"r|Calculator", "r|Camera", "r|Clock"}, new String[] {});
        // v0.173: a map, its way to a place, and the phone's question when Location is off (Google's own words)
        page("map", new String[] {"r|Search here|mapbox", "i|Voice search"}, new String[] {"r|Restaurants", "r|Shops"}, new String[] {"s|Explore", "r|You", "r|Contribute"});
        page("mapbox", new String[] {"i|Back|map", "e|Search here"}, new String[] {"r|Urban Clinic|mapplace", "r|North Clinic|wrong"}, new String[] {});
        page("mapplace", new String[] {"i|Back|map"}, new String[] {"t|Urban Clinic", "r|Directions|mapask", "r|Start|wrong", "r|Call|wrong", "r|Save|wrong"}, new String[] {});
        page("mapask", new String[] {}, new String[] {"t|For a better experience, turn on device location, which uses Google\u2019s location service.", "r|NO THANKS|mapnone", "r|OK|mapway"}, new String[] {});
        page("mapnone", new String[] {"i|Back|mapplace"}, new String[] {"r|Choose start location|mapfrom", "r|Urban Clinic|wrong", "r|Drive", "r|Walk"}, new String[] {});
        page("mapfrom", new String[] {"i|Back|mapnone", "e|Choose start location"}, new String[] {"r|Your location|mapask", "r|Choose on map|wrong"}, new String[] {});
        page("mapway", new String[] {"i|Back|mapplace"}, new String[] {"r|Your location", "r|Urban Clinic", "r|Drive", "r|Walk", "t|12 min", "r|Start"}, new String[] {});
        page("mapdark", new String[] {"i|Back|mapplace"}, new String[] {"r|Your location", "r|Urban Clinic", "r|Drive", "r|Walk"}, new String[] {});
        // v0.176: a contact as Samsung names its buttons, the number spelled out for screen readers (an invented number)
        page("contact", new String[] {"i|Back|chats"}, new String[] {"t|A friend", "i|Voice call, + 1 2 3 4 5 6 7 8 9 0 1 2|calling", "r|Phone + 1 2 3 4 5 6 7 8 9 0 1 2, Double tap to call.|calling", "t|+123 45 6789012", "r|History", "t|Dec 2026", "q|Choose|quick:Choose one:Rename"}, new String[] {});
        // Ngeya 0.6: files, a "+" that opens a menu on the same page and never reports its tap, a button made of a picture and words, and a page with its buttons low on the screen
        page("files", new String[] {"e|Search in files"}, new String[] {"r|Report one.pdf", "r|Report two.pdf", "r|Old list.xls", "r|Minutes.doc", "r|Photo of the class.jpg", "r|Exam papers.pdf", "r|Notes.txt"}, new String[] {"r|Home", "r|Starred", "r|Shared"});
        page("filesmany", new String[] {"e|Search in files"}, new String[] {"r|Report one.pdf", "d|Recording 20261208 114352 part.mp4", "r|Old list.xls", "r|Minutes.doc", "r|Photo of the class.jpg", "r|Exam papers.pdf", "r|Notes.txt", "r|Plan.doc",
            "d|Recording 20261209 093015 part.mp4", "r|Letters.doc"}, new String[] {"r|Home", "r|Starred", "r|Shared"});
        // Ngeya 0.13 (the owner's picture, 1 Jan): a button at the bottom made of a picture and a small word, with a badge that only its name for screen readers tells
        page("badge", new String[] {"t|Chats app", "i|Camera"}, many(new String[] {"s|All", "r|Mum|chat"}, 12, new String[] {}), new String[] {"b|Chats|", "b|Updates|, New notification", "b|Communities|", "b|Calls|"});
        // 0.14: files with three dots at the end of each, some of them under the "+"; and a page that says next to nothing to screen readers
        page("filesdots", new String[] {"e|Search in files"}, new String[] {"o|Report one.pdf", "o|Report two.pdf", "o|Old list.xls", "o|Minutes.doc", "o|Class.jpg", "o|Exam papers.pdf", "o|Notes.txt", "o|Plan.doc", "o|Letters.doc", "o|Songs.doc"}, new String[] {"r|Home", "r|Starred", "r|Shared"});
        page("poor", new String[] {"i|Flash"}, new String[] {}, new String[] {});
        page("scanner", new String[] {"i|Close"}, new String[] {"t|Put the page in the frame", "t|\u2013", "t|\u2013", "t|\u2013", "t|\u2013", "t|\u2013", "t|\u2013", "r|Take a picture", "r|Auto capture"}, new String[] {"r|Manual"});
        // v0.177: pages that a helper must never see
        page("password", new String[] {"i|Back|chats"}, new String[] {"t|Sign in", "r|Forgot it?", "q|Choose|quick:Choose one:Rename"}, new String[] {"w|Secret word"});
        page("pin", new String[] {"i|Back|chats"}, new String[] {"t|Enter your PIN to go on", "r|OK"}, new String[] {});
        page("strange", new String[] {}, new String[] {"t|Something else", "r|OK"}, new String[] {});
    }

    private boolean note = false;   // a voice note was sent
    private LinearLayout root;
    private float dp;
    @Override public void onCreate(Bundle b) { super.onCreate(b); dp = getResources().getDisplayMetrics().density; open(getIntent()); }
    @Override public void onNewIntent(Intent i) { super.onNewIntent(i); note = false; if (up != null) up.dismiss(); up = null; open(i); }
    private android.app.Dialog up;   // the small window that is open: "Uploading" of one test lay over the page of the next one
    private void open(Intent i) { String p = i.getStringExtra("page"); show(p == null ? "chats" : p); }

    private void show(final String name) {
        String[][] p = PAGES.get(name);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Color.WHITE);
        root.addView(row(p[0]));
        LinearLayout list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        for (String s : p[1]) list.addView(item(s, true));
        if (note && name.equals("chat")) list.addView(item("r|Voice message, 0:03", true));
        final ScrollView sv = new ScrollView(this); sv.addView(list);
        if (name.equals("chat") || name.equals("held")) sv.post(new Runnable() { public void run() { sv.scrollTo(0, 100000); } });
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(row(p[2]));
        if (name.equals("chats")) root.addView(row(TABS));
        setContentView(root);
        if (name.startsWith("files")) plus(root);
        if (name.equals("busy")) root.postDelayed(new Runnable() { public void run() { show("delete"); } }, 2500);
    }
    // "+" at the bottom right. Tapped: it is smaller, and six buttons are above it. Nothing says that it was tapped.
    private void plus(LinearLayout page) {
        // quiet: what moves now is not told to anybody (as in some new apps), so a phone that only listens remembers where it began
        final boolean[] quiet = {false};
        final android.widget.FrameLayout over = new android.widget.FrameLayout(this) { @Override public boolean requestSendAccessibilityEvent(View c, android.view.accessibility.AccessibilityEvent e) { return !quiet[0] && super.requestSendAccessibilityEvent(c, e); } }; setContentView(over); over.addView(page);
        final LinearLayout menu = new LinearLayout(this); menu.setOrientation(LinearLayout.VERTICAL); menu.setGravity(Gravity.END);
        final TextView b = new TextView(this); b.setText(""); b.setContentDescription("Toggle menu"); b.setBackgroundColor(0xFF0B5D2A); b.setClickable(true);
        final android.widget.FrameLayout.LayoutParams at = new android.widget.FrameLayout.LayoutParams((int) (80 * dp), (int) (80 * dp), Gravity.END | Gravity.BOTTOM); at.setMargins(0, 0, (int) (12 * dp), (int) (70 * dp)); over.addView(b, at);
        final android.widget.FrameLayout.LayoutParams up = new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.BOTTOM); up.setMargins(0, 0, (int) (12 * dp), (int) (150 * dp));
        b.setOnTouchListener(new View.OnTouchListener() { public boolean onTouch(View x, MotionEvent e) {
            if (e.getAction() != MotionEvent.ACTION_UP || menu.getParent() != null) return true;
            for (String s : new String[] {"Slides", "Sheets", "Docs", "Scan", "Upload", "Folder"}) menu.addView(pill(s));
            menu.setTranslationX(70 * dp); over.addView(menu, up); at.width = at.height = (int) (52 * dp); b.setLayoutParams(at);
            menu.postDelayed(new Runnable() { public void run() { quiet[0] = true; menu.setTranslationX(0); } }, 900); return true;
        } });
    }
    // A button without a name of its own: a picture (with the name, for screen readers) and the words beside it
    private View pill(final String words) {
        LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); l.setPadding((int) (18 * dp), 0, (int) (18 * dp), 0); l.setBackgroundColor(0xFF8FE3A9); l.setClickable(true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, (int) (44 * dp)); p.setMargins(0, 0, 0, (int) (6 * dp)); l.setLayoutParams(p);
        TextView i = new TextView(this); i.setContentDescription(words); i.setBackgroundColor(0xFF0B5D2A); l.addView(i, new LinearLayout.LayoutParams((int) (22 * dp), (int) (22 * dp)));
        TextView t = new TextView(this); t.setText(words); t.setTextSize(17); t.setTextColor(Color.BLACK); t.setPadding((int) (10 * dp), 0, 0, 0); l.addView(t);
        l.setOnTouchListener(new View.OnTouchListener() { public boolean onTouch(View x, MotionEvent e) { if (e.getAction() == MotionEvent.ACTION_UP) show(words.equals("Scan") ? "scanner" : "wrong"); return true; } });
        return l;
    }
    private LinearLayout row(String[] items) {
        LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); l.setBackgroundColor(0xFFF2F2F2);
        for (String s : items) l.addView(item(s, false), new LinearLayout.LayoutParams(0, (int) (54 * dp), s.startsWith("e") || s.startsWith("t") || s.startsWith("r") || s.startsWith("s") ? 2f : 1f));
        return l;
    }
    private View item(String spec, boolean wide) {
        final String[] f = spec.split("\\|"); final String kind = f[0]; final String words = f[1];
        TextView v = kind.equals("e") || kind.equals("w") || kind.equals("x") ? new EditText(this) : new TextView(this);
        if (kind.equals("x")) { v.setHint(words); v.setAccessibilityDelegate(new View.AccessibilityDelegate() { @Override public void sendAccessibilityEvent(View h, int t) { if (t != android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED) super.sendAccessibilityEvent(h, t); } }); return v; }
        // A row that only has a name for screen readers: its words are drawn, and nobody can say where they are
        if (kind.equals("d")) {
            View d = new View(this) { final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); @Override protected void onDraw(android.graphics.Canvas c) { p.setColor(Color.BLACK); p.setTextSize(15 * dp); c.drawText(words, 6 * dp, 32 * dp, p); } };
            d.setContentDescription(words + ", video"); d.setClickable(true); d.setLayoutParams(new LinearLayout.LayoutParams(-1, (int) (52 * dp))); return d;
        }
        if (kind.equals("o")) {
            LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); l.setClickable(true); l.setLayoutParams(new LinearLayout.LayoutParams(-1, (int) (52 * dp)));
            TextView n = new TextView(this); n.setText(words); n.setTextSize(17); n.setTextColor(Color.BLACK); l.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView o = new TextView(this); o.setText(""); o.setContentDescription("More actions for " + words); o.setBackgroundColor(0xFFDDDDDD); o.setClickable(true); l.addView(o, new LinearLayout.LayoutParams((int) (48 * dp), (int) (48 * dp))); return l;
        }
        if (kind.equals("b")) {
            LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER); l.setClickable(true); l.setContentDescription(words + (f.length > 2 ? f[2] : "")); View pic = new View(this); pic.setBackgroundColor(0xFF0B5D2A); l.addView(pic, new LinearLayout.LayoutParams((int) (22 * dp), (int) (22 * dp)));
            TextView n = new TextView(this); n.setText(words); n.setTextSize(11); n.setTextColor(Color.BLACK); l.addView(n, new LinearLayout.LayoutParams(-2, -2)); return l;
        }
        if (kind.equals("w")) { v.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD); v.setHint(words); return v; }
        v.setTextSize(wide ? 17 : 13); v.setTextColor(Color.BLACK); v.setGravity(wide ? Gravity.CENTER_VERTICAL : Gravity.CENTER); v.setPadding((int) (6 * dp), 0, (int) (6 * dp), 0);
        if (wide) v.setLayoutParams(new LinearLayout.LayoutParams(-1, (int) ((kind.equals("i") ? 110 : 52) * dp)));
        if (kind.equals("e")) { v.setHint(words); return v; }
        if (kind.equals("i") || kind.equals("m")) { v.setContentDescription(words); v.setBackgroundColor(0xFFBFD8CC); } else v.setText(words);
        if (kind.equals("t")) return v;
        v.setClickable(true); if (kind.equals("s")) v.setSelected(true);
        if (kind.equals("m")) { v.setOnTouchListener(mic()); return v; }
        if (kind.equals("q")) { v.setOnTouchListener(new View.OnTouchListener() { public boolean onTouch(View x, MotionEvent e) { if (e.getAction() == MotionEvent.ACTION_UP) window(f[2]); return true; } }); return v; }
        if (f.length > 2 && f[2].startsWith("slow:")) { v.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { x.postDelayed(new Runnable() { public void run() { window(f[2]); } }, 2300); } }); return v; }
        if (f.length > 2) v.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { show(f[2]); } });
        if (f.length > 3) v.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View x) { show(f[3]); return true; } });
        return v;
    }
    // A window of its own: "slow:title:row"
    private void window(String spec) {
        String[] p = spec.split(":"); up = new android.app.AlertDialog.Builder(this).setTitle(p[1]).setItems(new String[] {p[2]}, new android.content.DialogInterface.OnClickListener() { public void onClick(android.content.DialogInterface d, int i) { } }).show();
    }
    // Held: it records. Let go: the note is in the chat.
    private View.OnTouchListener mic() {
        return new View.OnTouchListener() {
            TextView says; long at;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { at = System.currentTimeMillis(); says = new TextView(PretendChat.this); says.setText("Slide to cancel"); says.setTextSize(17); root.addView(says, 0); }
                if (e.getAction() == MotionEvent.ACTION_UP) { note = System.currentTimeMillis() - at > 700; show("chat"); }
                return true;
            }
        };
    }
}
