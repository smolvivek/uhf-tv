package com.github.smolvivek.uhf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The web library, made for a remote: the same sidebar (sections with their tags beneath the
 * active one, active row in white), the same header (search, Under 20 min, Tune In) and the same
 * hairline channel list. The D-pad is the cursor; OK plays full screen, and the TV behaviour stays
 * where it was: sections on CH+/PAGE+, search on the remote's SEARCH key, MENU for the server.
 */
public class MainActivity extends Activity {

    private static final int SIDEBAR_DP = 240;

    private Library.Session session;

    private LinearLayout navList;
    private final List<NavRow> navRows = new ArrayList<>();
    private LinearLayout tagBox;
    private final List<TagRow> tagRows = new ArrayList<>();

    private ListView list;
    private Adapter adapter;
    private TextView countLabel;
    private TextView underTwenty;
    private TextView tuneButton;
    private TextView status;
    private EditText searchField;

    private boolean showingResults;
    private boolean requestListFocus;
    private int searchSeq;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable showKeyboard = () -> {
        InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null && searchField != null) keyboard.showSoftInput(searchField, InputMethodManager.SHOW_IMPLICIT);
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        session = Library.Session.get();

        String server = ServerStore.get(this);
        if (server == null) {
            startActivity(new Intent(this, SetupActivity.class));
            finish();
            return;
        }
        session.server = server;

        setContentView(buildUi());
        loadSections();
    }

    // ------------------------------------------------------------------- shell

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(Ui.BLACK);

        root.addView(buildSidebar(), new LinearLayout.LayoutParams(
                Ui.dp(this, SIDEBAR_DP), ViewGroup.LayoutParams.MATCH_PARENT));
        View rule = new View(this);
        rule.setBackgroundColor(Ui.LINE);
        root.addView(rule, new LinearLayout.LayoutParams(Ui.dp(this, 1), ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(buildContent(), new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return root;
    }

    private View buildSidebar() {
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setBackgroundColor(Ui.BLACK);

        // Brand: the tuning-scale mark and UHF TV, as in components/Sidebar.tsx.
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 12));
        View mark = Ui.mark(this);
        brand.addView(mark, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 32)));
        TextView uhf = Ui.text(this, "UHF", 30f, Ui.WHITE, false);
        uhf.setTypeface(Typeface.DEFAULT_BOLD);
        uhf.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams uhfParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uhfParams.leftMargin = Ui.dp(this, 10);
        brand.addView(uhf, uhfParams);
        TextView tv = Ui.text(this, "TV", 18f, Ui.MUTED, false);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams tvParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tvParams.leftMargin = Ui.dp(this, 6);
        brand.addView(tv, tvParams);
        side.addView(brand, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        side.addView(rule(Ui.LINE));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.setFocusable(false);
        scroll.setFocusableInTouchMode(false);
        navList = new LinearLayout(this);
        navList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(navList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        side.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        side.addView(rule(Ui.LINE));
        LinearLayout footer = new LinearLayout(this);
        footer.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        TextView settings = Ui.text(this, "SETTINGS  ·  MENU", 11f, Ui.DIM, true);
        settings.setGravity(Gravity.CENTER);
        settings.setFocusable(true);
        settings.setFocusableInTouchMode(true);
        settings.setClickable(true);
        settings.setPadding(Ui.dp(this, 10), Ui.dp(this, 9), Ui.dp(this, 10), Ui.dp(this, 9));
        settings.setBackground(Ui.ghostBackground(this));
        settings.setTextColor(Ui.ghostTextColors());
        settings.setOnClickListener(v -> startActivity(new Intent(this, SetupActivity.class)));
        footer.addView(settings, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        side.addView(footer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return side;
    }

    private View rule(int color) {
        View line = new View(this);
        line.setBackgroundColor(color);
        line.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));
        return line;
    }

    private View buildContent() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundColor(Ui.BLACK);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));

        searchField = new EditText(this);
        searchField.setId(View.generateViewId());
        searchField.setSingleLine(true);
        searchField.setHint("SEARCH LIBRARY  [/]");
        searchField.setHintTextColor(Ui.FAINT);
        searchField.setTextColor(Ui.WHITE);
        searchField.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f);
        searchField.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        searchField.setBackground(Ui.searchBackground(this));
        searchField.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        searchField.setInputType(InputType.TYPE_CLASS_TEXT);
        searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchField.setSelectAllOnFocus(false);
        searchField.setOnClickListener(v -> {
            searchField.requestFocus();
            handler.postDelayed(showKeyboard, 120);
        });
        searchField.setOnEditorActionListener((v, actionId, event) -> {
            submitSearch();
            return true;
        });
        searchField.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN
                    && (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_DPAD_CENTER)) {
                submitSearch();
                return true;
            }
            return false;
        });
        header.addView(searchField, new LinearLayout.LayoutParams(
                Ui.dp(this, 300), ViewGroup.LayoutParams.WRAP_CONTENT));

        View spacer = new View(this);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        underTwenty = Ui.text(this, "UNDER 20 MIN", 11f, Ui.MUTED, true);
        underTwenty.setId(View.generateViewId());
        underTwenty.setGravity(Gravity.CENTER);
        underTwenty.setFocusable(true);
        underTwenty.setFocusableInTouchMode(true);
        underTwenty.setClickable(true);
        underTwenty.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        underTwenty.setOnFocusChangeListener((v, hasFocus) -> paintToggle());
        underTwenty.setOnClickListener(v -> {
            session.setQuick(!session.quick);
            paintToggle();
            reloadList();
            requestListFocus = true;
        });
        LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        toggleParams.rightMargin = Ui.dp(this, 8);
        header.addView(underTwenty, toggleParams);

        tuneButton = Ui.text(this, "TUNE IN", 11f, Ui.BLACK, true);
        tuneButton.setId(View.generateViewId());
        tuneButton.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        tuneButton.setGravity(Gravity.CENTER);
        tuneButton.setFocusable(true);
        tuneButton.setFocusableInTouchMode(true);
        tuneButton.setClickable(true);
        tuneButton.setPadding(Ui.dp(this, 14), Ui.dp(this, 9), Ui.dp(this, 14), Ui.dp(this, 9));
        tuneButton.setBackground(Ui.primaryBackground(this));
        tuneButton.setTextColor(Ui.BLACK);
        tuneButton.setOnClickListener(v -> tuneIn());
        header.addView(tuneButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(rule(Ui.LINE));

        countLabel = Ui.text(this, "", 10f, Ui.MUTED, true);
        countLabel.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        countLabel.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        content.addView(countLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(rule(Ui.ZINC_100));

        FrameLayout body = new FrameLayout(this);
        list = new ListView(this);
        list.setId(View.generateViewId());
        list.setBackgroundColor(Ui.BLACK);
        list.setDivider(new ColorDrawable(Ui.LINE));
        list.setDividerHeight(Ui.dp(this, 1));
        list.setSelector(new ColorDrawable(0));
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setItemsCanFocus(false);
        list.setPadding(0, 0, 0, Ui.dp(this, 24));
        list.setClipToPadding(false);
        list.setVerticalScrollBarEnabled(false);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> play(position));
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int state) {}

            @Override
            public void onScroll(AbsListView view, int first, int visible, int total) {
                if (total > 0 && first + visible >= total - 8 && !showingResults) loadMore();
            }
        });
        body.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        status = Ui.text(this, "", 12f, Ui.MUTED, true);
        status.setGravity(Gravity.CENTER);
        status.setSingleLine(false);
        status.setPadding(Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24));
        status.setVisibility(View.GONE);
        body.addView(status, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        content.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return content;
    }

    private void paintToggle() {
        boolean on = session.quick;
        boolean focused = underTwenty.hasFocus();
        underTwenty.setBackground(Ui.toggleBackground(this, on, focused));
        underTwenty.setTextColor(on ? Ui.BLACK : (focused ? Ui.WHITE : Ui.MUTED));
    }

    // ---------------------------------------------------------------- sections

    private void loadSections() {
        Api.get(session.server + "/api/library", Library::sections, (sections, error) -> {
            if (error != null) {
                countLabel.setText("NO SIGNAL");
                showStatus("NO SIGNAL · " + error.toUpperCase(), Ui.SIGNAL);
                return;
            }
            session.sections = sections;
            if (sections.isEmpty()) {
                showStatus("THE SERVER HAS NO SECTIONS YET", Ui.MUTED);
                return;
            }
            session.setSection(0);
            buildNav();
            select(0, true);
        });
    }

    private void buildNav() {
        navList.removeAllViews();
        navRows.clear();
        tagRows.clear();
        tagBox = null;

        String lastGroup = null;
        for (int i = 0; i < session.sections.size(); i++) {
            Library.Section section = session.sections.get(i);
            if (section.group != null && !section.group.equals(lastGroup)) {
                TextView heading = Ui.text(this, section.group, 10f, Ui.SIGNAL, true);
                heading.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 6));
                navList.addView(heading, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                navList.addView(rule(Ui.LINE));
            }
            lastGroup = section.group;

            final int index = i;
            NavRow row = new NavRow(this, section, index);
            row.setOnFocusChangeListener((v, hasFocus) -> {
                row.paintFocus(hasFocus);
                if (hasFocus) select(index, false);
            });
            row.setOnClickListener(v -> {
                select(index, false);
                requestListFocus = true;
                if (!session.items.isEmpty()) focusList();
            });
            navList.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setNextFocusRightId(list.getId());
            navRows.add(row);
            navList.addView(rule(Ui.LINE));
        }
    }

    private void select(int index, boolean takeListFocus) {
        if (index < 0 || index >= session.sections.size()) return;
        if (showingResults) {
            showingResults = false;
            searchSeq++;
            searchField.setText("");
            session.dropItems();
        }
        boolean changed = session.setSection(index);
        for (int i = 0; i < navRows.size(); i++) navRows.get(i).setSelected(i == index);
        rebuildTags(session.sections.get(index));
        list.setNextFocusLeftId(activeNavRowId());
        if (changed) {
            adapter.notifyDataSetChanged();
            list.setSelection(0);
            if (takeListFocus) requestListFocus = true;
            status.setVisibility(View.GONE);
            countLabel.setText("LOADING…");
            loadMore();
        } else {
            updateCount();
            if (takeListFocus) focusList();
        }
    }

    /** The tags of the active section, inserted right under its row as on the web. */
    private void rebuildTags(Library.Section section) {
        if (tagBox != null) {
            navList.removeView(tagBox);
            tagBox = null;
        }
        tagRows.clear();
        if (section == null || section.tags.isEmpty() || navRows.isEmpty()) return;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        box.setBackgroundColor(Ui.BLACK);

        for (int i = -1; i < section.tags.size(); i++) {
            String id = i < 0 ? null : section.tags.get(i).id;
            String label = i < 0 ? "All" : section.tags.get(i).label;
            TagRow row = new TagRow(this, id, label);
            box.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            tagRows.add(row);
        }
        int active = Math.max(0, Math.min(session.sectionIndex, navRows.size() - 1));
        int at = navList.indexOfChild(navRows.get(active)) + 1;
        navList.addView(box, at);
        tagBox = box;

        for (TagRow row : tagRows) row.setNextFocusRightId(list.getId());
        for (NavRow row : navRows) row.setNextFocusRightId(list.getId());
    }

    private void chooseTag(String id) {
        session.setTag(id);
        for (TagRow row : tagRows) {
            boolean selected = row.tagId == null ? session.tag == null : row.tagId.equals(session.tag);
            row.setSelected(selected);
            row.paintBar(selected);
        }
        adapter.notifyDataSetChanged();
        list.setSelection(0);
        status.setVisibility(View.GONE);
        countLabel.setText("LOADING…");
        requestListFocus = true;
        loadMore();
    }

    private void reloadList() {
        adapter.notifyDataSetChanged();
        list.setSelection(0);
        status.setVisibility(View.GONE);
        if (session.items.isEmpty()) countLabel.setText("LOADING…");
        loadMore();
    }

    private void stepSection(int delta) {
        if (session.sections.isEmpty()) return;
        int next = Math.max(0, Math.min(session.sectionIndex + delta, session.sections.size() - 1));
        if (next == session.sectionIndex) return;
        // Focusing the row selects the section through its focus listener.
        if (next < navRows.size()) navRows.get(next).requestFocus();
        else select(next, false);
    }

    // ------------------------------------------------------------------- list

    private void loadMore() {
        if (session.loading) return;
        if (session.items.isEmpty()) {
            countLabel.setText("LOADING…");
            showStatus("LOADING…", Ui.MUTED);
        }
        session.ensure(session.items.size(), (ignored, error) -> {
            if (error != null) {
                countLabel.setText("NO SIGNAL");
                showStatus("NO SIGNAL · " + error.toUpperCase(), Ui.SIGNAL);
                return;
            }
            adapter.notifyDataSetChanged();
            if (session.items.isEmpty()) {
                countLabel.setText("0 ITEMS");
                showStatus("NOTHING HERE YET", Ui.MUTED);
                return;
            }
            hideStatus();
            updateCount();
            if (requestListFocus) {
                requestListFocus = false;
                focusList();
            }
        });
    }

    private void updateCount() {
        if (showingResults) return;
        if (session.loading && session.items.isEmpty()) {
            countLabel.setText("LOADING…");
            return;
        }
        int total = session.total > 0 ? session.total : session.items.size();
        countLabel.setText(String.format(Locale.US, "%,d", total) + (total == 1 ? " ITEM" : " ITEMS"));
    }

    private void focusList() {
        if (adapter.getCount() == 0) return;
        list.post(() -> {
            list.requestFocus();
            if (list.getSelectedItemPosition() < 0) list.setSelection(0);
        });
    }

    private void showStatus(String text, int color) {
        status.setVisibility(View.VISIBLE);
        status.setTextColor(color);
        status.setText(text);
    }

    private void hideStatus() {
        status.setVisibility(View.GONE);
    }

    private void play(int position) {
        if (position < 0 || position >= session.items.size()) return;
        session.index = position;
        session.startFraction = -1f;
        startActivity(new Intent(this, PlayerActivity.class));
    }

    // ----------------------------------------------------------------- search

    private void openSearch() {
        searchField.requestFocus();
        handler.removeCallbacks(showKeyboard);
        handler.postDelayed(showKeyboard, 120);
    }

    private void submitSearch() {
        String query = searchField.getText().toString().trim();
        hideKeyboard();
        if (query.isEmpty()) {
            exitSearch();
            return;
        }
        final int seq = ++searchSeq;
        showingResults = true;
        session.dropItems();
        adapter.notifyDataSetChanged();
        countLabel.setText("SEARCHING…");
        showStatus("SEARCHING…", Ui.MUTED);
        String url;
        try {
            url = session.server + "/api/search?q=" + URLEncoder.encode(query, "UTF-8");
        } catch (Exception e) {
            showStatus("COULD NOT BUILD THAT QUERY", Ui.SIGNAL);
            return;
        }
        Api.get(url, Library::page, (page, error) -> {
            if (seq != searchSeq) return;
            if (error != null) {
                countLabel.setText("NO SIGNAL");
                showStatus("NO SIGNAL · " + error.toUpperCase(), Ui.SIGNAL);
                return;
            }
            session.loadResults(page);
            adapter.notifyDataSetChanged();
            list.setSelection(0);
            if (page.items.isEmpty()) {
                countLabel.setText("0 RESULTS");
                showStatus("NOTHING FOUND FOR \"" + page.query.toUpperCase() + "\"", Ui.MUTED);
                return;
            }
            hideStatus();
            String count = String.format(Locale.US, "%,d", page.total) + (page.total == 1 ? " RESULT" : " RESULTS");
            if (page.external > 0) {
                count += "  ·  " + String.format(Locale.US, "%,d", page.library) + " IN LIBRARY  ·  "
                        + String.format(Locale.US, "%,d", page.external) + " ON YOUTUBE";
            }
            countLabel.setText(count);
            focusList();
        });
    }

    private void exitSearch() {
        searchSeq++;
        boolean hadResults = showingResults;
        showingResults = false;
        searchField.setText("");
        hideKeyboard();
        if (hadResults) {
            session.dropItems();
            adapter.notifyDataSetChanged();
            select(session.sectionIndex, false);
        }
        if (!navRows.isEmpty()) navRows.get(Math.max(0, Math.min(session.sectionIndex, navRows.size() - 1))).requestFocus();
    }

    private void hideKeyboard() {
        InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null && searchField != null) keyboard.hideSoftInputFromWindow(searchField.getWindowToken(), 0);
        searchField.clearFocus();
    }

    // ---------------------------------------------------------------- tune in

    private void tuneIn() {
        final Library.Section section = session.section();
        if (section == null || session.server == null) return;
        StringBuilder url = new StringBuilder(session.server)
                .append("/api/items?category=").append(enc(section.id))
                .append("&random=1&order=newest");
        if (session.tag != null) url.append("&tag=").append(enc(session.tag));
        if (session.quick) url.append("&quick=1");
        Library.Item current = session.current();
        if (current != null) url.append("&exclude=").append(enc(current.id));
        final String label = section.label;
        Api.get(url.toString(), Library::pick, (pick, error) -> {
            if (error != null || pick == null || pick.item == null) {
                showStatus("NOTHING TO TUNE INTO", Ui.MUTED);
                return;
            }
            session.loadPick(pick, label);
            session.startFraction = 0.05f + (float) (Math.random() * 0.6);
            startActivity(new Intent(MainActivity.this, PlayerActivity.class));
        });
    }

    private static String enc(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }

    // ------------------------------------------------------------------ keys

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_CHANNEL_UP:
                case KeyEvent.KEYCODE_PAGE_UP:
                    stepSection(-1);
                    return true;
                case KeyEvent.KEYCODE_CHANNEL_DOWN:
                case KeyEvent.KEYCODE_PAGE_DOWN:
                    stepSection(1);
                    return true;
                case KeyEvent.KEYCODE_SEARCH:
                    openSearch();
                    return true;
                case KeyEvent.KEYCODE_MENU:
                case KeyEvent.KEYCODE_SETTINGS:
                    startActivity(new Intent(this, SetupActivity.class));
                    return true;
                case KeyEvent.KEYCODE_BACK:
                    if (searchField.hasFocus() || showingResults || searchField.getText().length() > 0) {
                        exitSearch();
                        return true;
                    }
                    break;
                default:
                    break;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        String saved = ServerStore.get(this);
        if (saved == null) return;
        if (session.server != null && !saved.equals(session.server)) {
            session.clear();
            session.server = saved;
            showingResults = false;
            searchField.setText("");
            loadSections();
            return;
        }
        if (session.sections.isEmpty()) {
            loadSections();
            return;
        }
        if (session.pick) {
            // Back from a Tune In: return to the section the pick came from.
            session.pick = false;
            session.dropItems();
            adapter.notifyDataSetChanged();
            select(session.sectionIndex, false);
            if (!navRows.isEmpty()) {
                navRows.get(Math.max(0, Math.min(session.sectionIndex, navRows.size() - 1))).requestFocus();
            }
        }
        paintToggle();
    }

    // ------------------------------------------------------------------ rows

    /** A section in the sidebar: mono capitals, count at the right, white when active. */
    private class NavRow extends LinearLayout {
        TextView label;
        TextView count;
        View focusBar;

        NavRow(Context context, Library.Section section, int index) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setClickable(true);
            setId(View.generateViewId());
            setBackground(Ui.navRowBackground(context));

            focusBar = new View(context);
            addView(focusBar, new LinearLayout.LayoutParams(
                    Ui.dp(context, 4), ViewGroup.LayoutParams.MATCH_PARENT));

            label = Ui.text(context, section.label, 12f, Ui.DIM, true);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setTextColor(Ui.navTextColors());
            label.setIncludeFontPadding(false);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            labelParams.leftMargin = Ui.dp(context, 12);
            labelParams.rightMargin = Ui.dp(context, 8);
            addView(label, labelParams);

            count = Ui.text(context, String.valueOf(section.count), 9f, Ui.DIM, true);
            count.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            count.setTextColor(Ui.navTextColors());
            count.setIncludeFontPadding(false);
            count.setAlpha(0.72f);
            LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            countParams.rightMargin = Ui.dp(context, 14);
            addView(count, countParams);

            setPadding(0, Ui.dp(context, 11), 0, Ui.dp(context, 11));
        }

        void paintFocus(boolean focused) {
            focusBar.setBackgroundColor(focused ? Ui.SIGNAL : 0x00000000);
        }
    }

    /** A tag under the active section: red 4dp keyline when active, white when focused. */
    private class TagRow extends LinearLayout {
        final String tagId;
        final View bar;
        final TextView label;

        TagRow(Context context, String id, String text) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setClickable(true);
            setId(View.generateViewId());
            setBackground(Ui.tagRowBackground(context));
            tagId = id;

            bar = new View(context);
            addView(bar, new LinearLayout.LayoutParams(Ui.dp(context, 4), ViewGroup.LayoutParams.MATCH_PARENT));

            label = Ui.text(context, text, 13f, Ui.MUTED, false);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setTextColor(Ui.tagTextColors());
            label.setIncludeFontPadding(false);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            labelParams.leftMargin = Ui.dp(context, 20);
            labelParams.rightMargin = Ui.dp(context, 12);
            addView(label, labelParams);

            setPadding(0, Ui.dp(context, 8), 0, Ui.dp(context, 8));

            boolean selected = id == null ? session.tag == null : id.equals(session.tag);
            setSelected(selected);
            paintBar(selected);
            setOnClickListener(v -> {
                chooseTag(tagId);
                requestListFocus = true;
                if (!session.items.isEmpty()) focusList();
            });
        }

        void paintBar(boolean selected) {
            bar.setBackgroundColor(selected ? Ui.SIGNAL : 0x00000000);
        }
    }

    private class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return session.items.size();
        }

        @Override
        public Object getItem(int position) {
            return session.items.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Row row = convertView instanceof Row ? (Row) convertView : new Row(MainActivity.this);
            row.bind(session.items.get(position), position);
            return row;
        }
    }

    /** A channel row, from components/ItemList.tsx: keyline, 16:9 thumb, title, mono meta. */
    private class Row extends LinearLayout {
        private final View bar;
        private final ImageView thumb;
        private final TextView title;
        private final TextView liveBadge;
        private final TextView duration;
        private final TextView channel;
        private final TextView age;

        Row(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            setBackground(Ui.listRowBackground(context));

            bar = new View(context);
            addView(bar, new LinearLayout.LayoutParams(Ui.dp(context, 4), ViewGroup.LayoutParams.MATCH_PARENT));

            LinearLayout inner = new LinearLayout(context);
            inner.setOrientation(HORIZONTAL);
            inner.setGravity(Gravity.CENTER_VERTICAL);
            inner.setPadding(Ui.dp(context, 8), Ui.dp(context, 10), Ui.dp(context, 14), Ui.dp(context, 10));

            FrameLayout thumbFrame = new FrameLayout(context);
            thumbFrame.setBackground(Ui.box(context, Ui.PANEL, Ui.LINE, 0, 1));
            thumbFrame.setPadding(Ui.dp(context, 1), Ui.dp(context, 1), Ui.dp(context, 1), Ui.dp(context, 1));
            thumb = new ImageView(context);
            thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
            thumb.setBackgroundColor(Ui.PANEL);
            thumbFrame.addView(thumb, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            inner.addView(thumbFrame, new LinearLayout.LayoutParams(Ui.dp(context, 112), Ui.dp(context, 63)));

            LinearLayout words = new LinearLayout(context);
            words.setOrientation(VERTICAL);
            title = Ui.text(context, "", 16f, Ui.DIM, false);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setIncludeFontPadding(false);
            title.setLineSpacing(0, 0.96f);
            words.addView(title, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout metaRow = new LinearLayout(context);
            metaRow.setOrientation(HORIZONTAL);
            metaRow.setGravity(Gravity.CENTER_VERTICAL);
            liveBadge = Ui.text(context, "LIVE", 9f, Ui.BLACK, true);
            liveBadge.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            liveBadge.setGravity(Gravity.CENTER);
            liveBadge.setPadding(Ui.dp(context, 4), Ui.dp(context, 1), Ui.dp(context, 4), Ui.dp(context, 1));
            liveBadge.setBackground(Ui.rounded(context, Ui.SIGNAL, 0));
            liveBadge.setIncludeFontPadding(false);
            LinearLayout.LayoutParams liveParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            liveParams.rightMargin = Ui.dp(context, 8);
            metaRow.addView(liveBadge, liveParams);

            duration = meta(context);
            channel = meta(context);
            channel.setEllipsize(TextUtils.TruncateAt.END);
            channel.setMaxWidth(Ui.dp(context, 300));
            age = meta(context);
            metaRow.addView(duration);
            metaRow.addView(channel);
            metaRow.addView(age);

            LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            metaParams.topMargin = Ui.dp(context, 5);
            words.addView(metaRow, metaParams);

            LinearLayout.LayoutParams wordsParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            wordsParams.leftMargin = Ui.dp(context, 14);
            inner.addView(words, wordsParams);

            addView(inner, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            boolean active = isSelected() || isFocused();
            if (bar != null) bar.setBackgroundColor(active ? Ui.SIGNAL : 0x00000000);
            if (title != null) title.setTextColor(active ? Ui.WHITE : Ui.DIM);
        }

        private TextView meta(Context context) {
            TextView view = Ui.text(context, "", 10f, Ui.MUTED, true);
            view.setSingleLine(true);
            view.setIncludeFontPadding(false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.rightMargin = Ui.dp(context, 8);
            view.setLayoutParams(params);
            return view;
        }

        void bind(Library.Item item, int position) {
            title.setText(item.title);

            liveBadge.setVisibility(item.isLive ? View.VISIBLE : View.GONE);
            if (item.durationSeconds > 0) {
                duration.setText(clock(item.durationSeconds));
                duration.setVisibility(View.VISIBLE);
            } else {
                duration.setVisibility(View.GONE);
            }
            String name = item.channel == null || item.channel.isEmpty() ? "" : item.channel;
            channel.setText(name);
            channel.setVisibility(name.isEmpty() ? View.GONE : View.VISIBLE);
            String when = ago(item.publishedAt);
            age.setText(when);
            age.setVisibility(when.isEmpty() ? View.GONE : View.VISIBLE);

            String url = !item.youtubeId.isEmpty()
                    ? "https://i.ytimg.com/vi/" + item.youtubeId + "/mqdefault.jpg"
                    : item.logo;
            thumb.setScaleType(item.youtubeId.isEmpty()
                    ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
            if (url == null || url.isEmpty()) thumb.setImageDrawable(null);
            else ImageLoader.into(thumb, url);

            refreshDrawableState();
        }
    }

    private int activeNavRowId() {
        if (navRows.isEmpty()) return View.NO_ID;
        int at = Math.max(0, Math.min(session.sectionIndex, navRows.size() - 1));
        return navRows.get(at).getId();
    }

    /** "12:34" or "1:02:03", the same format as the web list. */
    private static String clock(int seconds) {
        int hours = seconds / 3600;
        int minutes = (seconds % 3600) / 60;
        int rest = seconds % 60;
        if (hours > 0) return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rest);
        return String.format(Locale.US, "%d:%02d", minutes, rest);
    }

    /** "3D AGO", from the release date the server sends. */
    private static String ago(String iso) {
        if (iso == null || iso.length() < 10) return "";
        try {
            long then = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
                    .parse(iso.substring(0, 10)).getTime();
            long minutes = Math.max(0, (System.currentTimeMillis() - then) / 60_000);
            if (minutes < 60) return minutes + "M AGO";
            long hours = minutes / 60;
            if (hours < 24) return hours + "H AGO";
            long days = hours / 24;
            if (days < 7) return days + "D AGO";
            if (days < 30) return (days / 7) + "W AGO";
            if (days < 365) return (days / 30) + "MO AGO";
            return (days / 365) + "Y AGO";
        } catch (Exception e) {
            return "";
        }
    }
}
