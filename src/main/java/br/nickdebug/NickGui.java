package br.nickdebug;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Janela do mod: abas Sala, Busca e Blacklist. Fechar desliga as consultas a API. */
public class NickGui extends GuiScreen {

    private static final int W = 432; // ND13 layout
    private static final int ROW_H = 11;
    private static final int ROWS_Y = 68;        // aba Sala: inicio das linhas
    private static final int[] TAB_X = { 78, 116, 160 };
    private static final int[] TAB_W = { 34, 40, 56 };
    private static final String[] TAB_NAME = { "Sala", "Busca", "Blacklist" };
    private static final int BL_MAX = 16;

    private int tab = 0;
    private final StringBuilder searchBuf = new StringBuilder();
    private final StringBuilder blBuf = new StringBuilder();
    private String blMsg = "";
    private long blMsgTime = 0;

    private float scale = 1f;
    private int ox, oy;
    private List<String> blList = new ArrayList<String>();

    @Override public boolean doesGuiPauseGame() { return false; }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        Checker.active = false;
        Checker.lastClose = System.currentTimeMillis();
    }

    // ---------------- teclado ----------------

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (key == 1) { mc.displayGuiScreen(null); return; }   // ESC
        if (Checker.openKey != null && key == Checker.openKey.getKeyCode()) {
            mc.displayGuiScreen(null);                          // o atalho tambem fecha
            return;
        }
        if (tab == 0) return;
        StringBuilder buf = tab == 1 ? searchBuf : blBuf;
        if (key == 28 || key == 156) { submit(); return; }      // Enter
        if (key == 14) {                                        // Backspace
            if (buf.length() > 0) buf.deleteCharAt(buf.length() - 1);
            return;
        }
        if (isKeyComboCtrlV(key)) {
            String clip = getClipboardString();
            if (clip != null) for (int i = 0; i < clip.length(); i++) addChar(buf, clip.charAt(i));
            return;
        }
        addChar(buf, c);
    }

    private static void addChar(StringBuilder buf, char c) {
        boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
        if (ok && buf.length() < 16) buf.append(c);
    }

    private void submit() {
        if (tab == 1) {
            Checker.search(searchBuf.toString());
        } else if (tab == 2) {
            String r = Blacklist.add(blBuf.toString());
            if (r.equals("OK")) { blBuf.setLength(0); blMsg = ""; }
            else if (r.equals("JA_EXISTE")) { blMsg = "Esse nick ja esta na lista."; blMsgTime = System.currentTimeMillis(); }
            else { blMsg = "Nick invalido (letras, numeros e _; ate 16)."; blMsgTime = System.currentTimeMillis(); }
        }
    }

    // ---------------- mouse ----------------

    private static boolean in(float x, float y, int x1, int y1, int x2, int y2) {
        return x >= x1 && x <= x2 && y >= y1 && y <= y2;
    }

    @Override
    protected void mouseClicked(int mx, int my, int btn) throws IOException {
        if (btn == 0 && in(mx / scale - ox, my / scale - oy, 220, 4, 264, 16)) {
            mc.displayGuiScreen(new ProfileGui(this));
            return;
        }

        super.mouseClicked(mx, my, btn);
        if (btn != 0) return;
        float lx = mx / scale - ox;
        float ly = my / scale - oy;

        if (in(lx, ly, W - 22, 4, W - 6, 16)) { mc.displayGuiScreen(null); return; }
        for (int i = 0; i < 3; i++) {
            if (in(lx, ly, TAB_X[i], 4, TAB_X[i] + TAB_W[i], 16)) { tab = i; return; }
        }
        if (tab == 0 && in(lx, ly, W - 88, 4, W - 28, 16)) {
            Checker.clearCache();
            Checker.rescan = true;
            return;
        }
        if (tab != 0 && in(lx, ly, W - 84, 28, W - 8, 42)) { submit(); return; }
        if (tab == 2) {
            for (int i = 0; i < blList.size() && i < BL_MAX; i++) {
                int ry = 54 + i * ROW_H;
                if (in(lx, ly, W - 22, ry - 1, W - 8, ry + 9)) {
                    Blacklist.remove(blList.get(i));
                    return;
                }
            }
        }
    }

    // ---------------- desenho ----------------

    @Override
    public void drawScreen(int mx, int my, float pt) {
        Theme.load(mc.mcDataDir);
        Checker.View v = Checker.view();
        blList = Blacklist.list();
        List<Checker.Sig> sigs = new ArrayList<Checker.Sig>();
        if (tab == 1 && Checker.searchState.equals("DONE") && Checker.searchInfo != null) {
            sigs = Checker.signalsFor(Checker.searchName, Checker.searchInfo);
        }

        int h;
        if (tab == 0) h = 20 + 40 + 14 + Math.max(v.rows.size(), 1) * ROW_H + 8 + 42 + 6;
        else if (tab == 1) h = 20 + 30 + searchResultHeight(sigs) + 10;
        else h = 20 + 34 + Math.max(Math.min(blList.size(), BL_MAX), 1) * ROW_H + 26;

        scale = Math.min(1f, Math.min((height - 8f) / h, (width - 8f) / W));
        ox = Math.round((width / scale - W) / 2f);
        oy = Math.round((height / scale - h) / 2f);

        GlStateManager.pushMatrix();
        GlStateManager.scale(scale, scale, 1f);

        // fundo e barra de titulo
        Gui.drawRect(ox - 1, oy - 1, ox + W + 1, oy + h + 1, 0xFF000000);
        Gui.drawRect(ox, oy, ox + W, oy + h, Theme.background());
        drawGradientRect(ox, oy, ox + W, oy + 20, Theme.header(), Theme.background());
        Gui.drawRect(ox, oy, ox + W, oy + 1, Theme.accent());
        drawString(fontRendererObj, "\u00a7lNickDebug", ox + 8, oy + 6, 0xFFFFFF);

        for (int i = 0; i < 3; i++) {
            Gui.drawRect(ox + TAB_X[i], oy + 4, ox + TAB_X[i] + TAB_W[i], oy + 16,
                    i == tab ? Theme.selected() : Theme.tile());
            drawCenteredString(fontRendererObj, TAB_NAME[i], ox + TAB_X[i] + TAB_W[i] / 2, oy + 6,
                    i == tab ? 0xFFFFFF : 0x999999);
        }
        // NickDebug 1.1 - Perfil
        Gui.drawRect(ox + 220, oy + 4, ox + 264, oy + 16, Theme.tile());
        drawCenteredString(fontRendererObj, "Perfil", ox + 242, oy + 6, 0xAAAAAA);
        Gui.drawRect(ox + W - 22, oy + 4, ox + W - 6, oy + 16, 0xFFAA2222);
        drawCenteredString(fontRendererObj, "X", ox + W - 14, oy + 6, 0xFFFFFF);
        if (tab == 0) {
            Gui.drawRect(ox + W - 88, oy + 4, ox + W - 28, oy + 16, Theme.hover());
            drawCenteredString(fontRendererObj, "Rechecar", ox + W - 58, oy + 6, 0xFFFFFF);
        }

        if (tab == 0) drawRoom(v);
        else if (tab == 1) drawSearch(sigs);
        else drawBlacklist();

        GlStateManager.popMatrix();

        if (tab == 0) drawRowTip(v, mx, my);
    }

    // ---- aba Sala ----

    private void drawRoom(Checker.View v) {
        // veredito
        GlStateManager.pushMatrix();
        GlStateManager.translate(ox + 8, oy + 28, 0);
        GlStateManager.scale(1.6f, 1.6f, 1f);
        drawString(fontRendererObj, "\u00a7l" + v.verdict, 0, 0, v.color);
        GlStateManager.popMatrix();

        drawString(fontRendererObj, "sala \u00a7f" + v.total + " \u00a77| \u00a7c" + v.nicks + " /nick"
                + " \u00a77| \u00a7e" + v.strong + " fortes \u00a77| \u00a7f" + v.fresh + " novas",
                ox + 130, oy + 30, 0xAAAAAA);
        String l2 = "";
        if (v.checking > 0) l2 += "\u00a78checando " + v.checking + "...  ";
        if (v.blacklisted > 0) l2 += "\u00a7dblacklist " + v.blacklisted + "  ";
        if (v.clanGroups > 0) l2 += "\u00a7bcla igual x" + v.clanGroups + "  ";
        if (v.myClanHere > 0) l2 += "\u00a7aseu cla " + v.myClanHere;
        if (l2.length() > 0) drawString(fontRendererObj, l2, ox + 130, oy + 41, 0x888888);

        // cabecalho da tabela
        int ty = oy + 54;
        Gui.drawRect(ox + 2, ty + 10, ox + W - 2, ty + 11, Theme.line());
        drawString(fontRendererObj, "Jogador", ox + 16, ty, 0x888888);
        drawString(fontRendererObj, "Status", ox + 116, ty, 0x888888);
        drawString(fontRendererObj, "Nv", ox + 170, ty, 0x888888);
        drawString(fontRendererObj, "FKDR", ox + 205, ty, 0x888888);
        drawString(fontRendererObj, "WS", ox + 248, ty, 0x888888);
        drawString(fontRendererObj, "Jogos", ox + 278, ty, 0x888888);
        drawString(fontRendererObj, "Cla", ox + 314, ty, 0x888888);
        drawString(fontRendererObj, "Conta", ox + 378, ty, 0xAAAAAA);

        int y = ty + 14;
        if (v.rows.isEmpty()) {
            drawString(fontRendererObj, "Nenhum jogador na sala.", ox + 8, y, 0x777777);
            y += ROW_H;
        }
        for (Checker.RowView r : v.rows) {
            if (r.blacklisted) Gui.drawRect(ox + 2, y - 1, ox + W - 2, y + 10, 0x70AA00AA);
            else if (r.state.equals("NICK")) Gui.drawRect(ox + 2, y - 1, ox + W - 2, y + 10, 0x50FF0000);
            else if (r.state.equals("FORTE")) Gui.drawRect(ox + 2, y - 1, ox + W - 2, y + 10, 0x30FFFF00);
            else if (r.clanCount >= 2 || r.myClan) Gui.drawRect(ox + 2, y - 1, ox + W - 2, y + 10, 0x2055FFFF);

            if (r.ban != null) drawString(fontRendererObj, "\u00a7l!", ox + 8, y, 0xFFAA00);
            int nameColor = r.blacklisted ? 0xFF55FF : (r.state.equals("NICK") ? 0xFF5555 : 0xFFFFFF);
            drawString(fontRendererObj, r.name, ox + 16, y, nameColor);
            String ndAccount = r.info == null || !"OK".equals(r.info.status) ? "--" : Theme.account(r.info.accountType);
            drawString(fontRendererObj, ndAccount, ox + 378, y, "--".equals(ndAccount) ? 0x888888 : 0xDDDDDD);
            if (r.blacklisted) drawString(fontRendererObj, "BLACKLIST", ox + 116, y, 0xFF55FF);
            else drawString(fontRendererObj, label(r.state), ox + 116, y, stateColor(r.state));
            if (r.info != null && r.info.status.equals("OK")) {
                drawString(fontRendererObj, "" + r.info.level, ox + 170, y, 0xDDDDDD);
                drawString(fontRendererObj, Checker.fkdr(r.info.fkdr), ox + 205, y, 0xDDDDDD);
                drawString(fontRendererObj, "" + r.info.winstreak, ox + 248, y, 0xDDDDDD);
                drawString(fontRendererObj, "" + r.info.games, ox + 278, y, 0xDDDDDD);
            }
            if (r.clan.length() > 0) {
                String tg = "[" + (r.clanTag.length() > 0 ? r.clanTag : r.clan) + "]";
                int tc = r.myClan ? 0x55FF55 : (r.clanCount >= 2 ? 0x55FFFF : 0x777777);
                drawString(fontRendererObj, fontRendererObj.trimStringToWidth(tg, 60), ox + 314, y, tc);
            }
            y += ROW_H;
        }

        // painel pessoal
        y += 4;
        Gui.drawRect(ox + 2, y, ox + W - 2, y + 1, Theme.line());
        Checker.Info me = Checker.selfInfo;
        if (me == null) {
            drawString(fontRendererObj, "Seu perfil: carregando...", ox + 8, y + 6, 0x888888);
        } else {
            drawString(fontRendererObj, "\u00a7bVoce \u00a77nivel \u00a7f" + me.level
                    + " \u00a77| WS \u00a7f" + me.winstreak + " \u00a77(max " + me.maxWs + ")"
                    + " \u00a77| FKDR \u00a7f" + Checker.fkdr(me.fkdr), ox + 8, y + 6, 0xAAAAAA);
            drawString(fontRendererObj, "\u00a7bHoje \u00a77vitorias \u00a7f" + me.winsDaily
                    + " \u00a77| XP \u00a7f" + me.xpDaily
                    + " \u00a77| niveis \u00a7f" + me.levelDaily, ox + 8, y + 18, 0xAAAAAA);
        }
        String bl;
        if (Checker.bansTime == 0) {
            bl = "\u00a78Verificando punicoes...";
        } else {
            bl = "\u00a78Punicoes verificadas: " + Checker.bansCount + " de " + Checker.bansTotal + " (desde "
                    + new SimpleDateFormat("dd/MM HH:mm").format(new Date(Checker.bansSince)) + ")";
        }
        drawString(fontRendererObj, bl, ox + 8, y + 30, 0x777777);
    }

    private void drawRowTip(Checker.View v, int mx, int my) {
        float lx = mx / scale - ox;
        float ly = my / scale - oy;
        int idx = (int) Math.floor((ly - ROWS_Y) / ROW_H);
        if (lx < 2 || lx > W - 2 || ly < ROWS_Y || idx < 0 || idx >= v.rows.size()) return;
        Checker.RowView hr = v.rows.get(idx);
        List<String> tip = new ArrayList<String>();
        if (hr.ban != null) {
            tip.add("\u00a7e! " + hr.name);
            tip.add("\u00a77" + hr.ban.reason);
            tip.add("\u00a78" + new SimpleDateFormat("dd/MM HH:mm").format(new Date(hr.ban.time))
                    + (hr.ban.active ? " (ativo)" : " (cumprido)"));
        }
        if (hr.clan.length() > 0 && (hr.clanCount >= 2 || hr.myClan)) {
            if (!tip.isEmpty()) tip.add(" ");
            tip.add("\u00a7bCla " + hr.clan + (hr.myClan ? " \u00a7a(o seu)" : ""));
            List<String> mem = v.clans.get(hr.clan.toLowerCase());
            if (mem != null) {
                StringBuilder sb = new StringBuilder();
                for (String m : mem) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(m);
                }
                tip.add("\u00a77Na sala: \u00a7f" + sb);
            }
        }
        if (!tip.isEmpty()) drawHoveringText(tip, mx, my);
    }

    // ---- caixa de texto ----

    private void drawInput(StringBuilder buf, String button, String placeholder) {
        Gui.drawRect(ox + 8, oy + 28, ox + W - 88, oy + 42, Theme.line());
        Gui.drawRect(ox + 9, oy + 29, ox + W - 89, oy + 41, 0xFF000000);
        String t = buf.toString();
        boolean cursor = (System.currentTimeMillis() / 500) % 2 == 0;
        if (t.length() == 0) {
            drawString(fontRendererObj, (cursor ? "_ " : "  ") + placeholder, ox + 12, oy + 31, 0x666666);
        } else {
            drawString(fontRendererObj, t + (cursor ? "_" : ""), ox + 12, oy + 31, 0xFFFFFF);
        }
        Gui.drawRect(ox + W - 84, oy + 28, ox + W - 8, oy + 42, 0xFF336644);
        drawCenteredString(fontRendererObj, button, ox + W - 46, oy + 31, 0xFFFFFF);
    }

    // ---- aba Busca ----

    private int searchResultHeight(List<Checker.Sig> sigs) {
        if (!Checker.searchState.equals("DONE") || Checker.searchInfo == null) return 14;
        boolean ok = Checker.searchInfo.status.equals("OK");
        return 18 + (ok ? 61 : 0) + 5 + sigs.size() * ROW_H;
    }

    private static String fmtDate(long ms) {
        return ms <= 0 ? "-" : new SimpleDateFormat("dd/MM/yyyy").format(new Date(ms));
    }

    private void drawSearch(List<Checker.Sig> sigs) {
        drawInput(searchBuf, "Buscar", "nick para pesquisar");
        int y = oy + 50;
        String st = Checker.searchState;
        String nm = Checker.searchName;
        Checker.Info i = Checker.searchInfo;

        if (st.equals("IDLE")) {
            drawString(fontRendererObj, "Digite um nick e aperte Enter.", ox + 8, y, 0x777777);
            return;
        }
        if (st.equals("BUSY")) {
            drawString(fontRendererObj, "Buscando " + nm + "...", ox + 8, y, 0x999999);
            return;
        }
        if (st.equals("INVALID")) {
            drawString(fontRendererObj, "Nick invalido. Use letras, numeros e _ (ate 16).", ox + 8, y, 0xFF5555);
            return;
        }
        if (st.equals("ERR") || i == null) {
            drawString(fontRendererObj, "Erro na consulta. Tente de novo.", ox + 8, y, 0xFFAA00);
            return;
        }

        String tag;
        int tagColor;
        if (i.status.equals("NICK")) { tag = "PERFIL NAO ENCONTRADO"; tagColor = 0xFF5555; }
        else if (i.strong()) { tag = "FORTE"; tagColor = 0xFFFF55; }
        else if (i.fresh()) { tag = "NOVA"; tagColor = 0xAAAAAA; }
        else { tag = "OK"; tagColor = 0x55FF55; }

        GlStateManager.pushMatrix();
        GlStateManager.translate(ox + 8, y, 0);
        GlStateManager.scale(1.4f, 1.4f, 1f);
        drawString(fontRendererObj, "\u00a7l" + nm, 0, 0, 0xFFFFFF);
        GlStateManager.popMatrix();
        drawString(fontRendererObj, "\u00a7l" + tag, ox + W - 8 - fontRendererObj.getStringWidth(tag) - 4, y + 3, tagColor);
        y += 18;

        if (i.status.equals("OK")) {
            String[] left = {
                "\u00a77Conta: \u00a7f" + (Theme.account(i.accountType)),
                "\u00a77Rank: \u00a7f" + (i.rank.length() == 0 ? "-" : i.rank),
                "\u00a77Cla: \u00a7f" + (i.clan.length() == 0 ? "-" : i.clan),
                "\u00a77Criada: \u00a7f" + fmtDate(i.firstLogin),
                "\u00a77Ultimo login: \u00a7f" + fmtDate(i.lastLogin)
            };
            String[] right = {
                "\u00a77Nivel: \u00a7f" + i.level,
                "\u00a77FKDR: \u00a7f" + Checker.fkdr(i.fkdr),
                "\u00a77Winstreak: \u00a7f" + i.winstreak + " \u00a77(max " + i.maxWs + ")",
                "\u00a77Vitorias: \u00a7f" + i.wins + " \u00a77de \u00a7f" + i.games + " \u00a77jogos",
                "\u00a77Finals: \u00a7f" + i.finalKills + " \u00a77| Camas: \u00a7f" + i.bedsBroken
            };
            for (int k = 0; k < 5; k++) {
                drawString(fontRendererObj, left[k], ox + 8, y + k * ROW_H, 0xFFFFFF);
                drawString(fontRendererObj, right[k], ox + 190, y + k * ROW_H, 0xFFFFFF);
            }
            y += 61;
        }
        Gui.drawRect(ox + 2, y, ox + W - 2, y + 1, Theme.line());
        y += 5;
        for (Checker.Sig s : sigs) {
            drawString(fontRendererObj, s.text, ox + 8, y, s.color);
            y += ROW_H;
        }
    }

    // ---- aba Blacklist ----

    private void drawBlacklist() {
        drawInput(blBuf, "Adicionar", "nick para a blacklist");
        if (blMsg.length() > 0 && System.currentTimeMillis() - blMsgTime < 4000) {
            drawString(fontRendererObj, blMsg, ox + 8, oy + 44, 0xFF5555);
        }
        int y = oy + 54;
        if (blList.isEmpty()) {
            drawString(fontRendererObj, "Lista vazia.", ox + 8, y, 0x777777);
            y += ROW_H;
        }
        for (int i = 0; i < blList.size() && i < BL_MAX; i++) {
            String n = blList.get(i);
            boolean here = Checker.inRoom(n);
            drawString(fontRendererObj, n, ox + 8, y, here ? 0xFF55FF : 0xFFFFFF);
            if (here) drawString(fontRendererObj, "\u00a7dna sala agora", ox + 120, y, 0xFF55FF);
            Gui.drawRect(ox + W - 22, y - 1, ox + W - 8, y + 9, 0xFFAA2222);
            drawCenteredString(fontRendererObj, "x", ox + W - 15, y, 0xFFFFFF);
            y += ROW_H;
        }
        if (blList.size() > BL_MAX) {
            drawString(fontRendererObj, "+" + (blList.size() - BL_MAX) + " nicks ocultos", ox + 8, y, 0x777777);
        }
        drawString(fontRendererObj, "O aviso funciona mesmo com a janela fechada.", ox + 8,
                oy + 54 + Math.max(Math.min(blList.size(), BL_MAX), 1) * ROW_H + 8, 0x666666);
    }

    private static String label(String s) {
        if (s.equals("NICK")) return "/NICK?";
        if (s.equals("FORTE")) return "FORTE";
        if (s.equals("NOVA")) return "nova";
        if (s.equals("OK")) return "ok";
        if (s.equals("ERRO")) return "erro";
        return "...";
    }

    private static int stateColor(String s) {
        if (s.equals("NICK")) return 0xFF5555;
        if (s.equals("FORTE")) return 0xFFFF55;
        if (s.equals("OK")) return 0x55FF55;
        if (s.equals("ERRO")) return 0xFFAA00;
        return 0x999999;
    }
    // Used only when returning from the Profile tab.
    void nd11Tab(int value) { tab = value; }
}
