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
import net.minecraftforge.client.event.RenderGameOverlayEvent;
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
 * Somente leitura. Com a janela aberta, consulta a API do Mush para cada jogador da tab list.
 * 404 = sem perfil = provavel /nick. A blacklist funciona sempre, sem rede.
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
    static final int BANS_PAGES = 6;                                   // paginas lidas (50 bans cada)
    // -----------------

    static final Pattern NAME = Pattern.compile("^[A-Za-z0-9_]{1,16}$");
    static final Pattern HEX8 = Pattern.compile("^[0-9a-f]{8}$");

    static volatile boolean active = false;        // consultas a API: ligadas enquanto a janela esta aberta
    static volatile boolean rescan = false;
    static volatile boolean openRequested = false;
    static KeyBinding openKey;                     // atalho de teclado (padrao: [)
    static volatile long lastClose = 0;

    static class Info {
        String status = "ERR";   // OK | NICK | ERR
        String rank = "", clan = "", clanTag = "";
        boolean cracked;
        String accountType = "";
        long level, fkdr, wins, winstreak, maxWs, games, firstLogin, lastLogin;
        long finalKills, bedsBroken;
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

    static class Sig {
        final String text; final int color;
        Sig(String t, int c) { text = t; color = c; }
    }

    static class RowView {
        String name, state, clan = "", clanTag = "";
        Info info;
        Ban ban;
        boolean blacklisted, myClan;
        int clanCount;
    }

    static class View {
        final List<RowView> rows = new ArrayList<RowView>();
        final Map<String, List<String>> clans = new LinkedHashMap<String, List<String>>();
        int total, nicks, strong, fresh, checking, blacklisted, clanGroups, myClanHere;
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
    private static volatile Set<String> blacklistHits = new LinkedHashSet<String>();

    static volatile Map<String, Ban> bans = new HashMap<String, Ban>();   // nome (minusculo) -> ban por hack
    static volatile long bansTime = 0, bansTry = 0, bansSince = 0;
    static volatile int bansCount = 0;
    static volatile long bansTotal = 0;
    private static final AtomicBoolean bansBusy = new AtomicBoolean();

    static volatile Info selfInfo;
    private static volatile long selfTry = 0;
    private static final AtomicBoolean selfBusy = new AtomicBoolean();

    // pesquisa
    static volatile String searchName = "";
    static volatile Info searchInfo;
    static volatile String searchState = "IDLE";    // IDLE | BUSY | DONE | ERR | INVALID
    private static volatile int searchSeq = 0;

    private final Set<String> present = new HashSet<String>();
    private final Set<String> prevHits = new HashSet<String>();
    private final LinkedBlockingQueue<String> queue = new LinkedBlockingQueue<String>();
    private int tickCount;

    public Checker() {
        for (int i = 0; i < THREADS; i++) {
            Thread t = new Thread(new Runnable() { public void run() { work(); } }, "nickdebug-worker-" + i);
            t.setDaemon(true);
            t.start();
        }
    }

    static void clearCache() { cache.clear(); failed.clear(); bansTry = 0; }

    static boolean inRoom(String name) {
        for (String n : roomNames) if (n.equalsIgnoreCase(name)) return true;
        return false;
    }

    /** Nomes dos jogadores reais da sala, ou null se parecer um lobby grande. */
    private Set<String> collectRoom(Minecraft mc) {
        Collection<NetworkPlayerInfo> infos = mc.getNetHandler().getPlayerInfoMap();
        String self = mc.thePlayer.getName();
        Set<String> now = new LinkedHashSet<String>();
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
        return now.size() > MAX_ROOM ? null : now;
    }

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
            openRequested = true;
        }

        // abre a janela (tambem usado pelo /nd, que precisa esperar o chat fechar)
        if (openRequested && mc.thePlayer != null && mc.currentScreen == null) {
            openRequested = false;
            mc.displayGuiScreen(new NickGui());
        }

        if (++tickCount % 5 != 0) return;

        if (mc.thePlayer == null || mc.getNetHandler() == null) {
            present.clear();
            prevHits.clear();
            roomNames = new HashSet<String>();
            blacklistHits = new LinkedHashSet<String>();
            return;
        }

        Set<String> now = collectRoom(mc);
        if (now == null) {
            present.clear();
            prevHits.clear();
            roomNames = new HashSet<String>();
            blacklistHits = new LinkedHashSet<String>();
            return;
        }
        roomNames = new HashSet<String>(now);

        // blacklist: sempre ligada, sem rede
        Set<String> hits = new LinkedHashSet<String>();
        for (String n : now) if (Blacklist.contains(n)) hits.add(n);
        for (String n : hits) {
            if (!prevHits.contains(n)) { mc.thePlayer.playSound("note.pling", 1.0F, 1.0F); break; }
        }
        prevHits.clear();
        prevHits.addAll(hits);
        blacklistHits = hits;

        if (!active) { present.clear(); return; }

        long nowMs = System.currentTimeMillis();
        if (nowMs - selfTry > 30000) refreshSelf();
        if (nowMs - bansTry > BANS_EVERY) refreshBans();
        if (rescan) { present.clear(); rescan = false; }

        for (String n : now) {
            if (present.contains(n)) continue;
            Entry c = cache.get(n);
            if (c != null && nowMs - c.time < TTL) continue;
            if (inFlight.add(n)) queue.add(n);
        }
        present.clear();
        present.addAll(now);
    }

    /** Aviso na tela quando alguem da blacklist esta na sala (janela fechada). */
    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Text e) {
        Set<String> hits = blacklistHits;
        if (hits.isEmpty()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen instanceof NickGui) return;
        StringBuilder sb = new StringBuilder();
        for (String n : hits) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(n);
        }
        String msg = "\u00a7d\u00a7l! BLACKLIST: \u00a7f" + sb;
        int w = mc.fontRendererObj.getStringWidth(msg);
        mc.fontRendererObj.drawStringWithShadow(msg, (e.resolution.getScaledWidth() - w) / 2f, 12f, 0xFFFFFF);
    }

    private void work() {
        while (true) {
            String n;
            try { n = queue.take(); } catch (InterruptedException ie) { return; }
            long t0 = System.currentTimeMillis();
            Info info;
            try { info = lookup(n); } catch (Throwable t) { info = new Info(); }
            log(n, info.status, System.currentTimeMillis() - t0);
            if (info.status.equals("ERR")) {
                failed.add(n);
            } else {
                failed.remove(n);
                cache.put(n, new Entry(info));
            }
            inFlight.remove(n);
        }
    }

    /** Monta o que a aba Sala mostra. */
    static View view() {
        View v = new View();
        for (String n : roomNames) {
            RowView r = new RowView();
            r.name = n;
            r.ban = bans.get(n.toLowerCase());
            r.blacklisted = Blacklist.contains(n);
            if (r.blacklisted) v.blacklisted++;
            Entry c = cache.get(n);
            if (c == null) {
                r.state = failed.contains(n) ? "ERRO" : "CHECANDO";
                if (r.state.equals("CHECANDO")) v.checking++;
            } else {
                r.info = c.info;
                r.clan = c.info.clan;
                r.clanTag = c.info.clanTag;
                if (c.info.status.equals("NICK")) { r.state = "NICK"; v.nicks++; }
                else if (c.info.strong()) { r.state = "FORTE"; v.strong++; }
                else if (c.info.fresh()) { r.state = "NOVA"; v.fresh++; }
                else r.state = "OK";
            }
            v.rows.add(r);
        }
        v.total = v.rows.size();

        // cla: agrupa quem esta no mesmo cla na sala
        for (RowView r : v.rows) {
            if (r.clan.length() == 0) continue;
            String k = r.clan.toLowerCase();
            List<String> l = v.clans.get(k);
            if (l == null) { l = new ArrayList<String>(); v.clans.put(k, l); }
            l.add(r.name);
        }
        Info meInfo = selfInfo;
        String myClan = meInfo == null ? "" : meInfo.clan.toLowerCase();
        for (RowView r : v.rows) {
            if (r.clan.length() == 0) continue;
            String k = r.clan.toLowerCase();
            r.clanCount = v.clans.get(k).size();
            r.myClan = myClan.length() > 0 && myClan.equals(k);
            if (r.myClan) v.myClanHere++;
        }
        for (List<String> l : v.clans.values()) if (l.size() >= 2) v.clanGroups++;

        Collections.sort(v.rows, new Comparator<RowView>() {
            public int compare(RowView a, RowView b) {
                int oa = order(a), ob = order(b);
                if (oa != ob) return oa < ob ? -1 : 1;
                long la = a.info == null ? 0 : a.info.level, lb = b.info == null ? 0 : b.info.level;
                if (la != lb) return la > lb ? -1 : 1;
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        if (v.total == 0) { v.verdict = "AGUARDANDO"; v.color = 0xAAAAAA; }
        else if (v.blacklisted > 0) { v.verdict = "BLACKLIST"; v.color = 0xFF55FF; }
        else if (v.nicks >= NICK_SKIP) { v.verdict = "PULAR"; v.color = 0xFF5555; }
        else if (v.checking > 0) { v.verdict = "CHECANDO"; v.color = 0xAAAAAA; }
        else if (v.strong >= STRONG_ATTN) { v.verdict = "ATENCAO"; v.color = 0xFFFF55; }
        else { v.verdict = "JOGAR"; v.color = 0x55FF55; }
        return v;
    }

    private static int order(RowView r) {
        if (r.blacklisted) return -1;
        String s = r.state;
        if (s.equals("NICK")) return 0;
        if (s.equals("FORTE")) return 1;
        if (s.equals("NOVA")) return 2;
        if (s.equals("OK")) return 3;
        if (s.equals("ERRO")) return 4;
        return 5;
    }

    static String fkdr(long v) { return String.format(Locale.US, "%.2f", v / 100.0); }

    // ---------- pesquisa ----------

    static void search(String raw) {
        final String n = raw.trim();
        final int seq = ++searchSeq;
        searchName = n;
        searchInfo = null;
        if (!NAME.matcher(n).matches()) { searchState = "INVALID"; return; }
        searchState = "BUSY";
        Thread t = new Thread(new Runnable() {
            public void run() {
                Info i;
                try {
                    Entry c = cache.get(n);
                    if (c != null && System.currentTimeMillis() - c.time < TTL) {
                        i = c.info;
                    } else {
                        i = lookup(n);
                        if (!i.status.equals("ERR")) cache.put(n, new Entry(i));
                    }
                } catch (Throwable x) {
                    i = new Info();
                }
                if (seq != searchSeq) return;   // veio uma pesquisa mais nova
                searchInfo = i;
                searchState = i.status.equals("ERR") ? "ERR" : "DONE";
            }
        }, "nickdebug-search");
        t.setDaemon(true);
        t.start();
        if (bansTime == 0) refreshBans();
    }

    /** Sinais mostrados no resultado da pesquisa. */
    static List<Sig> signalsFor(String name, Info i) {
        List<Sig> out = new ArrayList<Sig>();
        boolean alert = false;
        if (Blacklist.contains(name)) { out.add(new Sig("Esta na sua blacklist", 0xFF55FF)); alert = true; }
        if (inRoom(name)) out.add(new Sig("Esta na sala agora", 0xAAAAAA));
        if (i.status.equals("NICK")) {
            out.add(new Sig("Sem perfil: provavel /nick", 0xFF5555));
            out.add(new Sig("(ou um nome que nunca entrou no Mush)", 0x777777));
            alert = true;
        } else if (i.status.equals("OK")) {
            if (i.level >= STRONG_LEVEL) { out.add(new Sig("Nivel alto: " + i.level, 0xFFFF55)); alert = true; }
            if (i.games >= 100 && i.fkdr >= STRONG_FKDR) {
                out.add(new Sig("FKDR alto: " + fkdr(i.fkdr), 0xFFFF55)); alert = true;
            }
            if (i.winstreak >= STRONG_WS) { out.add(new Sig("Winstreak alta: " + i.winstreak, 0xFFFF55)); alert = true; }
            if (i.fresh()) {
                long days = (System.currentTimeMillis() - i.firstLogin) / (24L * 3600 * 1000);
                out.add(new Sig("Conta nova: " + days + " dia(s), sem partidas", 0xAAAAAA));
            } else if (i.games == 0) {
                out.add(new Sig("Sem partidas de Bed Wars", 0xAAAAAA));
            }
        }
        if (i.status.equals("OK") && i.clan.length() > 0) {
            Info me = selfInfo;
            if (me != null && me.clan.equalsIgnoreCase(i.clan)) {
                out.add(new Sig("Mesmo cla que voce: " + i.clan, 0x55FF55));
            }
            StringBuilder mates = new StringBuilder();
            for (String n : roomNames) {
                if (n.equalsIgnoreCase(name)) continue;
                Entry ce = cache.get(n);
                if (ce != null && ce.info.status.equals("OK") && ce.info.clan.equalsIgnoreCase(i.clan)) {
                    if (mates.length() > 0) mates.append(", ");
                    mates.append(n);
                }
            }
            if (mates.length() > 0) {
                out.add(new Sig("Cla " + i.clan + " na sala: " + mates, 0x55FFFF));
                alert = true;
            }
        }
        Ban b = bans.get(name.toLowerCase());
        if (b != null) {
            out.add(new Sig("Ban por trapaca: " + b.reason + " ("
                    + new SimpleDateFormat("dd/MM HH:mm").format(new Date(b.time))
                    + (b.active ? ", ativo)" : ", cumprido)"), 0xFFAA00));
            alert = true;
        } else if (bansTime > 0) {
            out.add(new Sig("Sem ban recente nas paginas lidas", 0x777777));
        }
        if (!alert && i.status.equals("OK")) out.add(new Sig("Nenhum sinal de alerta", 0x55FF55));
        return out;
    }

    // ---------- rede ----------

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
                            Ban old = map.get(user.toLowerCase());
                            if (old != null && old.time >= time) continue;
                            Ban b = new Ban();
                            b.reason = reason;
                            b.time = time;
                            b.active = e.has("active") && e.get("active").isJsonPrimitive()
                                    && e.get("active").getAsBoolean();
                            map.put(user.toLowerCase(), b);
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
        i.accountType = str(obj(r, "account"), "type");
        i.rank = str(obj(r, "rank_tag"), "name");
        i.clan = str(obj(r, "clan"), "name");
        i.clanTag = str(obj(r, "clan"), "tag");
        i.firstLogin = num(r, "first_login");
        i.lastLogin = num(r, "last_login");
        JsonObject bw = obj(obj(r, "stats"), "bedwars");
        i.level = num(bw, "level");
        i.fkdr = num(bw, "fkdr");
        i.wins = num(bw, "wins");
        i.winstreak = num(bw, "winstreak");
        i.maxWs = num(bw, "max_winstreak");
        i.games = num(bw, "games_played");
        i.finalKills = num(bw, "final_kills");
        i.bedsBroken = num(bw, "beds_broken");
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
