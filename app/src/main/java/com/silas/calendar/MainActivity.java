package com.silas.calendar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    static class Event {
        long id;
        String date; // yyyy-MM-dd
        String title;
        String note;
        Event(long id, String date, String title, String note) {
            this.id = id; this.date = date; this.title = title; this.note = note;
        }
    }

    private final List<Event> events = new ArrayList<>();
    private SharedPreferences prefs;

    private int viewYear, viewMonth;       // month shown (month 0-11)
    private int selYear, selMonth, selDay; // selected day
    private int todayYear, todayMonth, todayDay;

    private TextView monthTitle;
    private GridLayout daysGrid;
    private TextView selectedTitle;
    private LinearLayout eventsBox;
    private LinearLayout searchBox;
    private EditText searchInput;

    private static final String[] MONTHS = {"January","February","March","April","May","June",
            "July","August","September","October","November","December"};
    private static final String[] DAYS = {"Mon","Tue","Wed","Thu","Fri","Sat","Sun"};
    private static final String[] DAY_FULL = {"Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"};

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("calendar", MODE_PRIVATE);
        loadEvents();

        Calendar now = Calendar.getInstance();
        todayYear = now.get(Calendar.YEAR);
        todayMonth = now.get(Calendar.MONTH);
        todayDay = now.get(Calendar.DAY_OF_MONTH);
        viewYear = selYear = todayYear;
        viewMonth = selMonth = todayMonth;
        selDay = todayDay;

        buildUi();
        refreshAll();
    }

    // ---------- storage ----------
    private void loadEvents() {
        events.clear();
        if (!prefs.getBoolean("seeded", false)) {
            events.add(new Event(1, "2026-12-21", "Party food", "Party food day — Mum is getting party food for the party!"));
            events.add(new Event(2, "2026-12-25", "Christmas Day", "Christmas Day!"));
            prefs.edit().putBoolean("seeded", true).apply();
            saveEvents();
            return;
        }
        try {
            JSONArray arr = new JSONArray(prefs.getString("events", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                events.add(new Event(o.optLong("id", i + 1), o.optString("date"),
                        o.optString("title"), o.optString("note")));
            }
        } catch (Exception ignored) { }
    }

    private void saveEvents() {
        try {
            JSONArray arr = new JSONArray();
            for (Event e : events) {
                JSONObject o = new JSONObject();
                o.put("id", e.id); o.put("date", e.date);
                o.put("title", e.title); o.put("note", e.note);
                arr.put(o);
            }
            prefs.edit().putString("events", arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    // ---------- date helpers ----------
    private static String key(int y, int m, int d) {
        return String.format(Locale.UK, "%04d-%02d-%02d", y, m + 1, d);
    }

    // Days since civil epoch (Howard Hinnant's algorithm) — exact calendar-day maths.
    private static long daysFromCivil(int y, int m, int d) { // m 1-12
        int yy = (m <= 2) ? y - 1 : y;
        int era = (yy >= 0 ? yy : yy - 399) / 400;
        int yoe = yy - era * 400;
        int mp = (m + 9) % 12;
        int doy = (153 * mp + 2) / 5 + d - 1;
        int doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097L + doe;
    }

    private long sleepsUntil(int y, int m, int d) { // m 0-11
        return daysFromCivil(y, m + 1, d) - daysFromCivil(todayYear, todayMonth + 1, todayDay);
    }

    private String countdownText(String name, int y, int m, int d) {
        long n = sleepsUntil(y, m, d);
        if (n == 0) return name + "\nToday!";
        if (n == 1) return name + "\nTomorrow!\n1 sleep";
        if (n > 1) return name + "\n" + n + " sleeps";
        if (n == -1) return name + "\nYesterday — done!";
        return name + "\nDone!";
    }

    private List<Event> eventsOn(String dateKey) {
        List<Event> out = new ArrayList<>();
        for (Event e : events) if (e.date.equals(dateKey)) out.add(e);
        return out;
    }

    // ---------- UI ----------
    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private TextView label(String text, int sizeSp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button bigButton(String text, int bg, int fg) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(18);
        b.setTextColor(fg);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(rounded(bg, 16));
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        return b;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#FFF8E1"));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(24));
        scroll.addView(root);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable hg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.parseColor("#7C4DFF"), Color.parseColor("#FF4081")});
        hg.setCornerRadius(dp(20));
        header.setBackground(hg);
        TextView title = label("Calendar", 34, Color.WHITE, true);
        header.addView(title);
        String todayText = "Today is " + DAY_FULL[weekdayIndex(todayYear, todayMonth, todayDay)]
                + " " + todayDay + " " + MONTHS[todayMonth] + " " + todayYear;
        header.addView(label(todayText, 17, Color.WHITE, false));
        root.addView(header);

        // Countdown cards
        LinearLayout cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.HORIZONTAL);
        cards.setPadding(0, dp(12), 0, dp(4));
        cards.addView(countdownCard(countdownText("Party food", 2026, 11, 21), "#FF9100"));
        cards.addView(countdownCard(countdownText("Christmas", 2026, 11, 25), "#00BFA5"));
        root.addView(cards);

        // Search
        searchInput = new EditText(this);
        searchInput.setHint("Search events…");
        searchInput.setTextSize(17);
        searchInput.setSingleLine(true);
        searchInput.setBackground(rounded(Color.WHITE, 14));
        searchInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sp.topMargin = dp(10);
        searchInput.setLayoutParams(sp);
        root.addView(searchInput);
        searchBox = new LinearLayout(this);
        searchBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(searchBox);
        searchInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { refreshSearch(); }
            public void afterTextChanged(Editable s) { }
        });

        // Month navigation
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(0, dp(14), 0, dp(6));
        Button prev = bigButton("◀", Color.parseColor("#7C4DFF"), Color.WHITE);
        prev.setOnClickListener(v -> { shiftMonth(-1); });
        monthTitle = label("", 24, Color.parseColor("#263238"), true);
        monthTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        monthTitle.setLayoutParams(mp);
        Button next = bigButton("▶", Color.parseColor("#7C4DFF"), Color.WHITE);
        next.setOnClickListener(v -> { shiftMonth(1); });
        Button todayBtn = bigButton("Today", Color.parseColor("#FF4081"), Color.WHITE);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = dp(8);
        todayBtn.setLayoutParams(tp);
        todayBtn.setOnClickListener(v -> {
            viewYear = selYear = todayYear;
            viewMonth = selMonth = todayMonth;
            selDay = todayDay;
            refreshAll();
        });
        nav.addView(prev);
        nav.addView(monthTitle);
        nav.addView(next);
        nav.addView(todayBtn);
        root.addView(nav);

        // Weekday headers
        GridLayout head = new GridLayout(this);
        head.setColumnCount(7);
        for (String d : DAYS) {
            TextView t = label(d, 15, Color.parseColor("#607D8B"), true);
            t.setGravity(Gravity.CENTER);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            t.setLayoutParams(lp);
            head.addView(t);
        }
        root.addView(head);

        // Days
        daysGrid = new GridLayout(this);
        daysGrid.setColumnCount(7);
        daysGrid.setPadding(0, dp(4), 0, dp(4));
        root.addView(daysGrid);

        // Selected day + events
        selectedTitle = label("", 21, Color.parseColor("#263238"), true);
        selectedTitle.setPadding(0, dp(12), 0, dp(6));
        root.addView(selectedTitle);
        eventsBox = new LinearLayout(this);
        eventsBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(eventsBox);

        Button add = bigButton("+ Add event", Color.parseColor("#00BFA5"), Color.WHITE);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ap.topMargin = dp(12);
        add.setLayoutParams(ap);
        add.setOnClickListener(v -> showEventDialog(null));
        root.addView(add);

        setContentView(scroll);
    }

    private TextView countdownCard(String text, String color) {
        TextView t = label(text, 19, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(10), dp(14), dp(10), dp(14));
        t.setBackground(rounded(Color.parseColor(color), 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        t.setLayoutParams(lp);
        return t;
    }

    private int weekdayIndex(int y, int m, int d) { // 0=Mon .. 6=Sun
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m, d);
        int dow = c.get(Calendar.DAY_OF_WEEK); // 1=Sun .. 7=Sat
        return (dow + 5) % 7;
    }

    private void shiftMonth(int delta) {
        viewMonth += delta;
        while (viewMonth < 0) { viewMonth += 12; viewYear--; }
        while (viewMonth > 11) { viewMonth -= 12; viewYear++; }
        refreshAll();
    }

    private void refreshAll() {
        monthTitle.setText(MONTHS[viewMonth] + " " + viewYear);
        refreshDays();
        refreshSelected();
        refreshSearch();
    }

    private void refreshDays() {
        daysGrid.removeAllViews();
        Calendar first = Calendar.getInstance();
        first.clear();
        first.set(viewYear, viewMonth, 1);
        int offset = weekdayIndex(viewYear, viewMonth, 1);
        int daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH);

        for (int i = 0; i < offset; i++) daysGrid.addView(emptyCell());
        for (int day = 1; day <= daysInMonth; day++) {
            final int d = day;
            boolean isToday = viewYear == todayYear && viewMonth == todayMonth && day == todayDay;
            boolean isSelected = viewYear == selYear && viewMonth == selMonth && day == selDay;
            boolean hasEvents = !eventsOn(key(viewYear, viewMonth, day)).isEmpty();
            int wd = weekdayIndex(viewYear, viewMonth, day);

            Button b = new Button(this);
            b.setText(day + (hasEvents ? "\n★" : ""));
            b.setTextSize(17);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setPadding(0, dp(6), 0, dp(6));
            if (isToday) {
                b.setBackground(rounded(Color.parseColor("#2962FF"), 14));
                b.setTextColor(Color.WHITE);
            } else if (isSelected) {
                GradientDrawable g = rounded(Color.parseColor("#FFE0B2"), 14);
                g.setStroke(dp(3), Color.parseColor("#FF9100"));
                b.setBackground(g);
                b.setTextColor(Color.parseColor("#263238"));
            } else {
                b.setBackground(rounded(Color.WHITE, 14));
                b.setTextColor(wd >= 5 ? Color.parseColor("#FF4081") : Color.parseColor("#263238"));
            }
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.height = dp(62);
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.setMargins(dp(2), dp(2), dp(2), dp(2));
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                selYear = viewYear; selMonth = viewMonth; selDay = d;
                refreshDays();
                refreshSelected();
            });
            daysGrid.addView(b);
        }
    }

    private View emptyCell() {
        View v = new View(this);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = 0;
        lp.height = dp(62);
        lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        v.setLayoutParams(lp);
        return v;
    }

    private void refreshSelected() {
        String dateKey = key(selYear, selMonth, selDay);
        selectedTitle.setText(DAY_FULL[weekdayIndex(selYear, selMonth, selDay)]
                + " " + selDay + " " + MONTHS[selMonth] + " " + selYear);
        eventsBox.removeAllViews();
        List<Event> dayEvents = eventsOn(dateKey);
        if (dayEvents.isEmpty()) {
            eventsBox.addView(label("No events this day. Tap + Add event!", 16,
                    Color.parseColor("#607D8B"), false));
            return;
        }
        for (Event e : dayEvents) eventsBox.addView(eventCard(e, false));
    }

    private View eventCard(final Event e, boolean showDate) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(10), dp(14), dp(10));
        card.setBackground(rounded(Color.WHITE, 16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        card.setLayoutParams(lp);
        String head = "★ " + e.title + (showDate ? "  (" + prettyDate(e.date) + ")" : "");
        card.addView(label(head, 19, Color.parseColor("#263238"), true));
        if (e.note != null && !e.note.trim().isEmpty())
            card.addView(label(e.note, 15, Color.parseColor("#607D8B"), false));
        card.addView(label("Tap to edit or delete", 13, Color.parseColor("#90A4AE"), false));
        card.setOnClickListener(v -> {
            if (showDate) jumpToDate(e.date);
            showEventDialog(e);
        });
        return card;
    }

    private String prettyDate(String dateKey) {
        try {
            String[] p = dateKey.split("-");
            int y = Integer.parseInt(p[0]), m = Integer.parseInt(p[1]) - 1, d = Integer.parseInt(p[2]);
            return d + " " + MONTHS[m] + " " + y;
        } catch (Exception ex) { return dateKey; }
    }

    private void jumpToDate(String dateKey) {
        try {
            String[] p = dateKey.split("-");
            selYear = viewYear = Integer.parseInt(p[0]);
            selMonth = viewMonth = Integer.parseInt(p[1]) - 1;
            selDay = Integer.parseInt(p[2]);
            refreshAll();
        } catch (Exception ignored) { }
    }

    private void refreshSearch() {
        if (searchBox == null) return;
        searchBox.removeAllViews();
        String q = searchInput.getText().toString().trim().toLowerCase(Locale.UK);
        if (q.isEmpty()) return;
        List<Event> hits = new ArrayList<>();
        for (Event e : events)
            if (e.title.toLowerCase(Locale.UK).contains(q)) hits.add(e);
        Collections.sort(hits, new Comparator<Event>() {
            public int compare(Event a, Event b) { return a.date.compareTo(b.date); }
        });
        if (hits.isEmpty()) {
            TextView t = label("No events found for \"" + q + "\"", 15,
                    Color.parseColor("#607D8B"), false);
            t.setPadding(0, dp(8), 0, 0);
            searchBox.addView(t);
            return;
        }
        int shown = 0;
        for (Event e : hits) {
            if (shown++ >= 10) break;
            searchBox.addView(eventCard(e, true));
        }
    }

    private void showEventDialog(final Event existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));
        final EditText titleIn = new EditText(this);
        titleIn.setHint("Event name");
        titleIn.setTextSize(18);
        final EditText noteIn = new EditText(this);
        noteIn.setHint("Note or time (can be empty)");
        noteIn.setTextSize(16);
        if (existing != null) {
            titleIn.setText(existing.title);
            noteIn.setText(existing.note);
        }
        box.addView(titleIn);
        box.addView(noteIn);

        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle(existing == null
                ? "Add event — " + selDay + " " + MONTHS[selMonth]
                : "Edit event");
        b.setView(box);
        b.setPositiveButton("Save", (dialog, which) -> {
            String t = titleIn.getText().toString().trim();
            if (t.isEmpty()) {
                Toast.makeText(this, "Give the event a name first", Toast.LENGTH_SHORT).show();
                return;
            }
            if (existing == null) {
                events.add(new Event(System.currentTimeMillis(),
                        key(selYear, selMonth, selDay), t, noteIn.getText().toString().trim()));
            } else {
                existing.title = t;
                existing.note = noteIn.getText().toString().trim();
            }
            saveEvents();
            refreshAll();
        });
        b.setNegativeButton("Cancel", null);
        if (existing != null) {
            b.setNeutralButton("Delete", (dialog, which) -> confirmDelete(existing));
        }
        b.show();
    }

    private void confirmDelete(final Event e) {
        new AlertDialog.Builder(this)
                .setTitle("Delete \"" + e.title + "\"?")
                .setMessage("This takes it off the calendar.")
                .setPositiveButton("Delete", (dialog, which) -> {
                    events.remove(e);
                    saveEvents();
                    refreshAll();
                })
                .setNegativeButton("Keep it", null)
                .show();
    }
}
