package com.github.smolvivek.uhf;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** The server's catalog, as the TV app sees it: sections, then the items inside one. */
final class Library {

    static final class Tag {
        final String id;
        final String label;

        Tag(JSONObject o) {
            id = o.optString("id");
            label = o.optString("label");
        }
    }

    static final class Section {
        final String id;
        final String label;
        final String group;
        final boolean channelMode;
        final int count;
        final List<Tag> tags = new ArrayList<>();

        Section(JSONObject o) {
            id = o.optString("id");
            label = o.optString("label");
            group = o.isNull("group") ? null : o.optString("group");
            channelMode = o.optBoolean("channelMode");
            count = o.optInt("count");
            JSONArray list = o.optJSONArray("tags");
            if (list != null) {
                for (int i = 0; i < list.length(); i++) tags.add(new Tag(list.optJSONObject(i)));
            }
        }
    }

    static final class Item {
        final String id;
        final String category;
        final String title;
        final String channel;
        final String type;
        final String url;
        final String youtubeId;
        final String logo;
        final boolean isLive;
        final boolean useProxy;
        final String referer;
        final String userAgent;
        final int durationSeconds;
        final String publishedAt;

        Item(JSONObject o) {
            id = o.optString("id");
            category = o.optString("category");
            title = o.optString("title");
            channel = o.optString("channel");
            type = o.optString("type");
            url = o.optString("url");
            youtubeId = o.optString("youtubeId");
            logo = o.optString("logo");
            isLive = o.optBoolean("isLive");
            useProxy = o.optBoolean("useProxy");
            referer = o.isNull("referer") ? null : o.optString("referer");
            userAgent = o.isNull("userAgent") ? null : o.optString("userAgent");
            durationSeconds = o.optInt("durationSeconds");
            publishedAt = o.isNull("publishedAt") ? "" : o.optString("publishedAt");
        }

        boolean isEmbed() {
            return "youtube".equals(type) || "iframe".equals(type);
        }

        /** What the player should load: a YouTube embed, the proxy, or the stream itself. */
        String playableUrl(String server) {
            if ("youtube".equals(type) && !youtubeId.isEmpty()) {
                return "https://www.youtube-nocookie.com/embed/" + youtubeId
                        + "?autoplay=1&rel=0&modestbranding=1&playsinline=1";
            }
            String target = url;
            if (useProxy) {
                try {
                    target = server + "/api/proxy?url=" + URLEncoder.encode(target, "UTF-8");
                } catch (Exception ignored) {
                    // Fall back to the direct URL: the proxy is only a CORS workaround.
                }
            }
            return target;
        }
    }

    static final class Page {
        final List<Item> items = new ArrayList<>();
        int total;
        /** For a search: how many of the answers came from the library, and how many from YouTube. */
        int library;
        int external;
        String query = "";

        Page(JSONObject o) {
            total = o.optInt("total");
            library = o.optInt("library");
            external = o.optInt("external");
            query = o.optString("query");
            JSONArray list = o.optJSONArray("items");
            if (list != null) {
                for (int i = 0; i < list.length(); i++) {
                    JSONObject row = list.optJSONObject(i);
                    if (row != null) items.add(new Item(row));
                }
            }
        }
    }

    /** The reply to a channel-surf request: one item and where it sits in the list. */
    static final class Pick {
        final Item item;
        final int index;
        final int total;

        Pick(JSONObject o) {
            JSONObject row = o.optJSONObject("item");
            item = row == null ? null : new Item(row);
            index = o.optInt("index");
            total = o.optInt("total");
        }
    }

    static List<Section> sections(String body) throws Exception {
        JSONArray list = new JSONObject(body).getJSONArray("sections");
        List<Section> sections = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) sections.add(new Section(list.getJSONObject(i)));
        return sections;
    }

    static Page page(String body) throws Exception {
        return new Page(new JSONObject(body));
    }

    static Pick pick(String body) throws Exception {
        return new Pick(new JSONObject(body));
    }

    static String itemsUrl(String server, String category, String tag, boolean quick, int offset, int limit) {
        // Newest upload first: the TV is for watching what just came out.
        String url = server + "/api/items?category=" + category + "&limit=" + limit + "&offset=" + offset + "&order=newest";
        if (tag != null && !tag.isEmpty()) url += "&tag=" + tag;
        if (quick) url += "&quick=1";
        return url;
    }

    /** The section being watched and the items loaded for it, shared by the browser and the player. */
    static final class Session {

        static final int PAGE = 150;

        private static final Session INSTANCE = new Session();

        static Session get() {
            return INSTANCE;
        }

        String server;
        List<Section> sections = new ArrayList<>();
        int sectionIndex;
        /** A tag inside the section, or null for all of it. */
        String tag;
        /** The header's Under 20 min toggle. */
        boolean quick;
        /** What the on-screen display calls the list: a section label or Search. */
        String origin = "";
        /** Set by Tune In: where in a video to start, 0..1, or -1 for the beginning. */
        float startFraction = -1f;
        /** True when the list holds a single Tune In pick rather than a section page. */
        boolean pick;
        final List<Item> items = new ArrayList<>();
        int total;
        int index;
        boolean loading;
        /** Bumped whenever the section changes, so a slow response for the old one is dropped. */
        private int epoch;
        private int wanted = -1;

        Section section() {
            if (sections.isEmpty()) return null;
            return sections.get(Math.max(0, Math.min(sectionIndex, sections.size() - 1)));
        }

        Item current() {
            return index >= 0 && index < items.size() ? items.get(index) : null;
        }

        void clear() {
            sections = new ArrayList<>();
            sectionIndex = 0;
            tag = null;
            origin = "";
            startFraction = -1f;
            pick = false;
            items.clear();
            total = 0;
            index = 0;
            loading = false;
            epoch++;
            wanted = -1;
        }

        /** Selects a section and clears its tag; true when the list has to be loaded again. */
        boolean setSection(int at) {
            int target = Math.max(0, Math.min(at, Math.max(0, sections.size() - 1)));
            boolean same = target == sectionIndex;
            boolean narrowed = tag != null;
            if (same && !narrowed && (loading || !items.isEmpty())) return false;
            sectionIndex = target;
            tag = null;
            items.clear();
            total = 0;
            index = 0;
            loading = false;
            pick = false;
            Section chosen = section();
            origin = chosen == null ? "" : chosen.label;
            epoch++;
            wanted = -1;
            return true;
        }

        /** Narrows the section to one of its tags; null shows all of it. */
        void setTag(String at) {
            String next = at == null || at.isEmpty() ? null : at;
            if (next == null ? tag == null : next.equals(tag)) return;
            tag = next;
            dropItems();
        }

        void setQuick(boolean on) {
            if (quick == on) return;
            quick = on;
            dropItems();
        }

        /** Forgets the loaded rows without touching the section, tag or quick filter. */
        void dropItems() {
            items.clear();
            total = 0;
            index = 0;
            loading = false;
            epoch++;
            wanted = -1;
        }

        /** A search replaces the list outright: its results are complete, so nothing is paged in. */
        void loadResults(Page page) {
            items.clear();
            items.addAll(page.items);
            total = items.size();
            index = 0;
            loading = false;
            tag = null;
            pick = false;
            origin = "Search";
            epoch++;
            wanted = -1;
        }

        /** Tune In plays one item on its own, joined part-way through. */
        void loadPick(Pick chosen, String label) {
            items.clear();
            if (chosen.item != null) items.add(chosen.item);
            total = items.size();
            index = 0;
            loading = false;
            tag = null;
            pick = true;
            origin = label;
            epoch++;
            wanted = -1;
        }

        /**
         * Takes over a section list fetched by the player's channel sidebar: playback continues in
         * place, and channel up/down keeps walking the same section and tag.
         */
        void adoptSection(int at, String atTag, List<Item> rows, int count, String label, int atIndex) {
            sectionIndex = Math.max(0, Math.min(at, Math.max(0, sections.size() - 1)));
            tag = atTag == null || atTag.isEmpty() ? null : atTag;
            items.clear();
            items.addAll(rows);
            total = count > 0 ? count : items.size();
            index = Math.max(0, Math.min(atIndex, Math.max(0, items.size() - 1)));
            loading = false;
            pick = false;
            origin = label == null ? "" : label;
            epoch++;
            wanted = -1;
        }

        /** Grows the list one page at a time; the app only ever walks forward. */
        void ensure(int at, final Api.Callback<Void> done) {
            wanted = at;
            if (section() == null || server == null) {
                done.onResult(null, "No section selected.");
                return;
            }
            if (at < items.size() || (total > 0 && items.size() >= total)) {
                done.onResult(null, null);
                return;
            }
            if (loading) {
                done.onResult(null, null);
                return;
            }
            load(done);
        }

        private void load(final Api.Callback<Void> done) {
            final int startedAt = epoch;
            final int offset = items.size();
            loading = true;
            Api.get(itemsUrl(server, section().id, tag, quick, offset, PAGE), Library::page, (result, error) -> {
                if (startedAt != epoch) {
                    // The section changed while this was in flight: a newer load owns the list now.
                    return;
                }
                loading = false;
                if (error != null) {
                    done.onResult(null, error);
                    return;
                }
                total = result.total;
                items.addAll(result.items);
                done.onResult(null, null);
                if (wanted > items.size() && items.size() < total) ensure(wanted, (a, b) -> { });
            });
        }
    }

    private Library() {}
}
