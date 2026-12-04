package br.nickdebug;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.io.File;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * Somente leitura. Enquanto a janela esta aberta, consulta a API do Mush
 * para cada jogador da tab list. 404 = sem perfil = provavel /nick.
 */
public class Checker {

    // ---- ajustes ----
    static final int MAX_ROOM = 24;                // acima disso (sem dummies), assume lobby
    static final int THREADS = 4;
    static final long TTL = 15 * 60 * 1000L;       // validade do cache
    static final long STRONG_LEVEL = 100;          // forte: nivel >= isto
    static final long STRONG_FKDR = 300;           // ... ou FKDR >= 3.00 (com 100+ jogos)
    static final long STRONG_WS = 5;               // ... ou winstreak >= isto
    static final int NICK_SKIP = 1;                // PULAR se /nick >= isto
    static final int STRONG_ATTN = 2;              // ATENCAO se fortes >= isto
    static final String[] HACK_WORDS = { "trapa", "hack", "cheat" };   // palavras do motivo do ban
    static final long BANS_EVERY = 10 * 60 * 1000L;                    // atualiza a lista de bans
    static final int BANS_PAGES = 6;                                   // paginas lidas (50 bans cada, mais recentes primeiro)
    // -----------------

    static final Pattern NAME = Pattern.compile("^[A-Za-z0-9_]{1,16}$");
    static final Pattern HEX8 = Pattern.compile("^[0-9a-f]{8}$");

    static volatile boolean active = false;        // ligado enquanto a janela esta aberta
    static volatile boolean rescan = false;
    static volatile boolean openRequested = false;
    static KeyBinding openKey;                     // atalho de teclado (padrao: [)
    static volatile long lastClose = 0;

    static class Info {
        String status = "ERR";   // OK | NICK | ERR
        boolean cracked;
        long level, fkdr, wins, winstreak, maxWs, games, firstLogin;
        long winsDaily, xpDaily, levelDaily;

        boolean strong() {
            return level >= STRONG_LEVEL || (games >= 100 && fkdr >= STRONG_FKDR) || winstreak >= STRONG_WS;
        }
        boolean fresh() {
            return games == 0 && firstLogin > 0
                    && System.currentTimeMillis() - firstLogin < 2L * 24 * 3600 * 1000;
        }
    }

    static class Ban { String reason; long time; boolean active; }

    static class RowView { String name, state; Info info; Ban ban; }

    static class View {
        final List<RowView> rows = new ArrayList<RowView>();
        int total, nicks, strong, fresh, checking, errors;
        String verdict = "AGUARDANDO";
        int color = 0xAAAAAA;
    }

    private static class Entry {
        final long time = System.currentTimeMillis();
        final Info info;
        Entry(Info i) { info = i; }
    }

    private static final Map<String, Entry> cache = new ConcurrentHashMap<String, Entry>();
    private static final Set<String> inFlight = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final Set<String> failed = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static volatile Set<String> roomNames = new HashSet<String>();

    static volatile Map<String, Ban> bans = new HashMap<String, Ban>();   // nome (minusculo) -> ban por hack
    static volatile long bansTime = 0, bansTry = 0, bansSince = 0;
    static volatile int bansCount = 0;
    static volatile long bansTotal = 0;
    private static final AtomicBoolean bansBusy = new AtomicBoolean();

    static volatile Info selfInfo;
    private static volatile long selfTry = 0;
    private static final AtomicBoolean selfBusy = new AtomicBoolean();

    private final Set<String> present = new HashSet<String>();
    private static final LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<String>();
    private int tickCount;

    public Checker() {
        for (int i = 0; i < THREADS; i++) {
            Thread t = new Thread(new Runnable() { public void run() { work(); } }, "nickdebug-worker-" + i);
            t.setDaemon(true);
            t.start();
        }
    }

    static void clearCache() { cache.clear(); failed.clear(); bansTry = 0; rescan = true; }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();

        // atalho de teclado: abre a janela (descarta apertos feitos com outra tela aberta)
        boolean pressed = false;
        while (openKey != null && openKey.isPressed()) pressed = true;
        if (pressed && mc.thePlayer != null && mc.currentScreen == null
                && System.currentTimeMillis() - lastClose > 300) {
            active = true;
            rescan = true;
            roomNames = new HashSet<String>();
            openRequested = true;
        }

        // abre a janela (tambem usado pelo /nd, que precisa esperar o chat fechar)
        if (openRequested && mc.thePlayer != null && mc.currentScreen == null) {
            openRequested = false;
            roomNames = new HashSet<String>();
            mc.displayGuiScreen(new NickGui());
        }

        if (!active) return;
        if (++tickCount % 5 != 0) return;

        if (mc.thePlayer == null || mc.getNetHandler() == null) {
            present.clear();
            roomNames = new HashSet<String>();
            return;
        }

        long nowMs = System.currentTimeMillis();
        if (nowMs - selfTry > 30000) refreshSelf();
        if (nowMs - bansTry > BANS_EVERY) refreshBans();

        if (rescan) { present.clear(); rescan = false; }

        Collection<NetworkPlayerInfo> infos = mc.getNetHandler().getPlayerInfoMap();
        String self = mc.thePlayer.getName();
        Set<String> now = new HashSet<String>();
        for (NetworkPlayerInfo i : infos) {
            GameProfile p = i.getGameProfile();
            if (p == null || p.getName() == null) continue;
            String n = p.getName();
            if (n.equals(self) || !NAME.matcher(n).matches()) continue;
            IChatComponent dn = i.getDisplayName();
            boolean emptyDisplay = dn != null
                    && EnumChatFormatting.getTextWithoutFormattingCodes(dn.getUnformattedText()).trim().isEmpty();
            if (emptyDisplay || HEX8.matcher(n).matches()) continue;   // entradas falsas da tab
            now.add(n);
        }

        if (now.size() > MAX_ROOM) { present.clear(); roomNames = new HashSet<String>(); return; }
        roomNames = new HashSet<String>(now);

        for (String n : now) {
            if (present.contains(n) && failed.contains(cacheKey(n))) continue;
            requestLookup(n);
        }
        present.clear();
        present.addAll(now);
    }

    private static String cacheKey(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    // A pesquisa manual e a sala compartilham cache e fila.
    static void requestLookup(String name) {
        if (!NAME.matcher(name).matches()) return;
        String k = cacheKey(name);
        Entry c = cache.get(k);
        if (c != null && System.currentTimeMillis() - c.time < TTL) return;
        if (inFlight.add(k)) {
            cache.remove(k);
            failed.remove(k);
            queue.add(name);
        }
    }

    static RowView inspect(String name) {
        RowView r = new RowView();
        r.name = name;
        String k = cacheKey(name);
        r.ban = bans.get(k);
        Entry c = cache.get(k);
        if (c == null) r.state = failed.contains(k) ? "ERRO" : "CHECANDO";
        else {
            r.info = c.info;
            if ("NICK".equals(c.info.status)) r.state = "NICK";
            else if (c.info.strong()) r.state = "FORTE";
            else if (c.info.fresh()) r.state = "NOVA";
            else r.state = "OK";
        }
        return r;
    }

    static List<String> blacklistHits() {
        List<String> hits = new ArrayList<String>();
        for (String name : roomNames) if (Blacklist.contains(name)) hits.add(name);
        Collections.sort(hits, String.CASE_INSENSITIVE_ORDER);
        return hits;
    }

    private void work() {
        while (true) {
            String n;
            try { n = queue.take(); } catch (InterruptedException ie) { return; }
            String k = cacheKey(n);
            long t0 = System.currentTimeMillis();
            Info info;
            try { info = lookup(n); } catch (Throwable t) { info = new Info(); }
            log(n, info.status, System.currentTimeMillis() - t0);
            if (info.status.equals("ERR")) {
                failed.add(k);
            } else {
                failed.remove(k);
                cache.put(k, new Entry(info));
            }
            inFlight.remove(k);
        }
    }

    /** Monta o que a janela mostra. */
    static View view() {
        View v = new View();
        for (String n : roomNames) {
            RowView r = inspect(n);
            if ("CHECANDO".equals(r.state)) v.checking++;
            else if ("NICK".equals(r.state)) v.nicks++;
            else if ("FORTE".equals(r.state)) v.strong++;
            else if ("NOVA".equals(r.state)) v.fresh++;
            else if ("ERRO".equals(r.state)) v.errors++;
            v.rows.add(r);
        }
        v.total = v.rows.size();
        Collections.sort(v.rows, new Comparator<RowView>() {
            public int compare(RowView a, RowView b) {
                int oa = order(a.state), ob = order(b.state);
                if (oa != ob) return oa < ob ? -1 : 1;
                long la = a.info == null ? 0 : a.info.level, lb = b.info == null ? 0 : b.info.level;
                if (la != lb) return la > lb ? -1 : 1;
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        if (v.total == 0) { v.verdict = "AGUARDANDO"; v.color = 0xAAAAAA; }
        else if (v.nicks >= NICK_SKIP) { v.verdict = "PULAR"; v.color = 0xFF5555; }
        else if (v.checking > 0) { v.verdict = "CHECANDO"; v.color = 0xAAAAAA; }
        else if (v.errors > 0) { v.verdict = "INCOMPLETO"; v.color = 0xFFAA00; }
        else if (v.strong >= STRONG_ATTN) { v.verdict = "ATENCAO"; v.color = 0xFFFF55; }
        else { v.verdict = "JOGAR"; v.color = 0x55FF55; }
        return v;
    }

    private static int order(String s) {
        if (s.equals("NICK")) return 0;
        if (s.equals("FORTE")) return 1;
        if (s.equals("NOVA")) return 2;
        if (s.equals("OK")) return 3;
        if (s.equals("ERRO")) return 4;
        return 5;
    }

    static String fkdr(long v) { return String.format(Locale.US, "%.2f", v / 100.0); }

    /** Atualiza o painel pessoal em segundo plano. */
    static void refreshSelf() {
        selfTry = System.currentTimeMillis();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        if (!selfBusy.compareAndSet(false, true)) return;
        final String me = mc.thePlayer.getName();
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    Info i = lookup(me);
                    if (i.status.equals("OK")) selfInfo = i;
                } catch (Throwable ignored) {
                } finally {
                    selfBusy.set(false);
                }
            }
        }, "nickdebug-self");
        t.setDaemon(true);
        t.start();
    }

    /** Baixa as paginas mais recentes da lista de bans e guarda os feitos por hack. */
    static void refreshBans() {
        bansTry = System.currentTimeMillis();
        if (!bansBusy.compareAndSet(false, true)) return;
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    String base = "https://mush.com.br/api/punishments?timerange=month&punishtype=ban";
                    Map<String, Ban> map = new HashMap<String, Ban>();
                    int count = 0;
                    long since = Long.MAX_VALUE, total = 0;
                    String cursor = null, lastFirst = null;
                    for (int page = 0; page < BANS_PAGES; page++) {
                        String url = cursor == null ? base : base + "&cursor=" + URLEncoder.encode(cursor, "UTF-8");
                        JsonObject o = getJson(url);
                        if (o == null || !o.has("entries") || !o.get("entries").isJsonArray()) break;
                        JsonArray arr = o.getAsJsonArray("entries");
                        if (arr.size() == 0) break;

                        // pagina repetida = o parametro do cursor nao funcionou: para
                        JsonElement f = arr.get(0);
                        String key = f.isJsonObject()
                                ? str(obj(f.getAsJsonObject(), "account"), "username") + num(f.getAsJsonObject(), "time")
                                : "";
                        if (key.equals(lastFirst)) break;
                        lastFirst = key;

                        total = num(o, "total");
                        for (JsonElement el : arr) {
                            if (!el.isJsonObject()) continue;
                            JsonObject e = el.getAsJsonObject();
                            count++;
                            long time = num(e, "time");
                            if (time > 0 && time < since) since = time;
                            String user = str(obj(e, "account"), "username");
                            String reason = str(e, "reason");
                            if (user.length() == 0 || !isHack(reason)) continue;
                            Ban old = map.get(cacheKey(user));
                            if (old != null && old.time >= time) continue;
                            Ban b = new Ban();
                            b.reason = reason;
                            b.time = time;
                            b.active = e.has("active") && e.get("active").isJsonPrimitive()
                                    && e.get("active").getAsBoolean();
                            map.put(cacheKey(user), b);
                        }

                        String next = str(o, "cursor");
                        if (next.length() == 0 || next.equals(cursor)) break;
                        cursor = next;
                        Thread.sleep(400);
                    }
                    if (count > 0) {
                        bans = map;
                        bansCount = count;
                        bansTotal = total;
                        bansSince = since == Long.MAX_VALUE ? 0 : since;
                        bansTime = System.currentTimeMillis();
                    }
                } catch (Throwable ignored) {
                } finally {
                    bansBusy.set(false);
                }
            }
        }, "nickdebug-bans");
        t.setDaemon(true);
        t.start();
    }

    private static boolean isHack(String reason) {
        String r = reason.toLowerCase();
        for (String w : HACK_WORDS) if (r.contains(w)) return true;
        return false;
    }

    private static JsonObject getJson(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", "Mozilla/5.0 NickDebug");
        c.setRequestProperty("Accept", "application/json");
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        if (c.getResponseCode() >= 400) return null;
        InputStreamReader rd = new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8);
        JsonObject o = new JsonParser().parse(rd).getAsJsonObject();
        rd.close();
        return o;
    }

    private static Info lookup(String name) throws Exception {
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpURLConnection c = (HttpURLConnection)
                    new URL("https://mush.com.br/api/player/" + name).openConnection();
            c.setRequestProperty("User-Agent", "Mozilla/5.0 NickDebug");
            c.setRequestProperty("Accept", "application/json");
            c.setConnectTimeout(4000);
            c.setReadTimeout(4000);
            int code = c.getResponseCode();
            if (code == 429) { c.disconnect(); Thread.sleep(600); continue; }
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            Info info = new Info();
            if (code == 404) { if (in != null) in.close(); info.status = "NICK"; return info; }
            if (in == null) return info;
            InputStreamReader rd = new InputStreamReader(in, StandardCharsets.UTF_8);
            JsonObject o = new JsonParser().parse(rd).getAsJsonObject();
            rd.close();
            if (o.has("success") && o.get("success").getAsBoolean()) return parse(o);
            if (o.has("error_code") && o.get("error_code").getAsInt() == 404) { info.status = "NICK"; return info; }
            return info;
        }
        return new Info();
    }

    private static Info parse(JsonObject o) {
        Info i = new Info();
        i.status = "OK";
        JsonObject r = obj(o, "response");
        i.cracked = "cracked".equals(str(obj(r, "account"), "type"));
        i.firstLogin = num(r, "first_login");
        JsonObject bw = obj(obj(r, "stats"), "bedwars");
        i.level = num(bw, "level");
        i.fkdr = num(bw, "fkdr");
        i.wins = num(bw, "wins");
        i.winstreak = num(bw, "winstreak");
        i.maxWs = num(bw, "max_winstreak");
        i.games = num(bw, "games_played");
        i.winsDaily = num(bw, "wins_daily");
        i.xpDaily = num(bw, "xp_daily");
        i.levelDaily = num(bw, "level_daily");
        return i;
    }

    private static JsonObject obj(JsonObject o, String k) {
        return o != null && o.has(k) && o.get(k).isJsonObject() ? o.getAsJsonObject(k) : new JsonObject();
    }
    private static long num(JsonObject o, String k) {
        try { return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsLong() : 0; }
        catch (Exception e) { return 0; }
    }
    private static String str(JsonObject o, String k) {
        try { return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : ""; }
        catch (Exception e) { return ""; }
    }

    private static synchronized void log(String n, String st, long ms) {
        try {
            FileWriter w = new FileWriter(new File(Minecraft.getMinecraft().mcDataDir, "nickdebug.log"), true);
            w.write(new SimpleDateFormat("HH:mm:ss").format(new Date()) + " " + n + " " + st + " " + ms + "ms\n");
            w.close();
        } catch (Exception ignored) { }
    }
}
