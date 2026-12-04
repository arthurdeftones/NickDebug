package br.nickdebug;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Janela do mod. Fechar (X, ESC ou o atalho) desliga a checagem. */
public class NickGui extends GuiScreen {

    private static final int W = 360;
    private static final int ROW_H = 11;
    private static final int ROWS_Y = 68;   // inicio das linhas, relativo ao topo do painel

    private float scale = 1f;
    private int ox, oy;
    private boolean openingTools;

    @Override public boolean doesGuiPauseGame() { return false; }

    @Override
    public void onGuiClosed() {
        if (openingTools) return;
        Checker.active = false;
        Checker.lastClose = System.currentTimeMillis();
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        // o mesmo atalho que abre tambem fecha
        if (Checker.openKey != null && key == Checker.openKey.getKeyCode()) {
            mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(c, key);
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        Checker.View v = Checker.view();
        int rows = Math.max(v.rows.size(), 1);
        int h = 20 + 40 + 14 + rows * ROW_H + 8 + 42 + 6;

        scale = Math.min(1f, Math.min((height - 8f) / h, (width - 8f) / W));
        ox = Math.round((width / scale - W) / 2f);
        oy = Math.round((height / scale - h) / 2f);

        GlStateManager.pushMatrix();
        GlStateManager.scale(scale, scale, 1f);

        // fundo e barra de titulo
        Gui.drawRect(ox - 1, oy - 1, ox + W + 1, oy + h + 1, 0xFF000000);
        Gui.drawRect(ox, oy, ox + W, oy + h, 0xF0101018);
        Gui.drawRect(ox, oy, ox + W, oy + 20, 0xFF1E1E2C);
        drawString(fontRendererObj, "\u00a7lNickDebug \u00a7r\u00a77Bed Wars", ox + 8, oy + 6, 0xFFFFFF);

        // botoes
        Gui.drawRect(ox + W - 166, oy + 4, ox + W - 94, oy + 16, 0xFF334455);
        drawCenteredString(fontRendererObj, "Ferramentas", ox + W - 130, oy + 6, 0xFFFFFF);
        Gui.drawRect(ox + W - 22, oy + 4, ox + W - 6, oy + 16, 0xFFAA2222);
        drawCenteredString(fontRendererObj, "X", ox + W - 14, oy + 6, 0xFFFFFF);
        Gui.drawRect(ox + W - 88, oy + 4, ox + W - 28, oy + 16, 0xFF334455);
        drawCenteredString(fontRendererObj, "Rechecar", ox + W - 58, oy + 6, 0xFFFFFF);

        // veredito
        GlStateManager.pushMatrix();
        GlStateManager.translate(ox + 8, oy + 28, 0);
        float verdictScale = Math.min(1.6f, 115f / Math.max(1, fontRendererObj.getStringWidth("\u00a7l" + v.verdict)));
        GlStateManager.scale(verdictScale, verdictScale, 1f);
        drawString(fontRendererObj, "\u00a7l" + v.verdict, 0, 0, v.color);
        GlStateManager.popMatrix();

        drawString(fontRendererObj, "sala \u00a7f" + v.total + " \u00a77| \u00a7c" + v.nicks + " /nick"
                + " \u00a77| \u00a7e" + v.strong + " fortes \u00a77| \u00a7f" + v.fresh + " novas",
                ox + 130, oy + 30, 0xAAAAAA);
        if (v.checking > 0) {
            drawString(fontRendererObj, "checando " + v.checking + "...", ox + 130, oy + 41, 0x888888);
        }

        int hits = Checker.blacklistHits().size();
        if (hits > 0) drawString(fontRendererObj, "BLACKLIST: " + hits, ox + 8, oy + 44, 0xFF77DD);
        if (v.errors > 0) drawString(fontRendererObj, "erros: " + v.errors, ox + W - 55, oy + 41, 0xFFAA00);

        // cabecalho da tabela
        int ty = oy + 54;
        Gui.drawRect(ox + 2, ty + 10, ox + W - 2, ty + 11, 0xFF444455);
        drawString(fontRendererObj, "Jogador", ox + 16, ty, 0x888888);
        drawString(fontRendererObj, "Status", ox + 116, ty, 0x888888);
        drawString(fontRendererObj, "Nv", ox + 170, ty, 0x888888);
        drawString(fontRendererObj, "FKDR", ox + 205, ty, 0x888888);
        drawString(fontRendererObj, "WS", ox + 248, ty, 0x888888);
        drawString(fontRendererObj, "Jogos", ox + 278, ty, 0x888888);
        drawString(fontRendererObj, "Conta", ox + 314, ty, 0x888888);

        // linhas
        int y = ty + 14;
        if (v.rows.isEmpty()) {
            drawString(fontRendererObj, "Nenhum jogador na sala.", ox + 8, y, 0x777777);
            y += ROW_H;
        }
        for (Checker.RowView r : v.rows) {
            if (r.state.equals("NICK")) Gui.drawRect(ox + 2, y - 1, ox + W - 2, y + 10, 0x50FF0000);
            else if (r.state.equals("FORTE")) Gui.drawRect(ox + 2, y - 1, ox + W - 2, y + 10, 0x30FFFF00);

            boolean blocked = Blacklist.contains(r.name);
            if (blocked) Gui.drawRect(ox + 2, y - 1, ox + 5, y + 10, 0xFFFF77DD);
            if (r.ban != null) drawString(fontRendererObj, "\u00a7l!", ox + 8, y, 0xFFAA00);
            drawString(fontRendererObj, r.name, ox + 16, y, blocked ? 0xFF77DD : (r.state.equals("NICK") ? 0xFF5555 : 0xFFFFFF));
            drawString(fontRendererObj, label(r.state), ox + 116, y, stateColor(r.state));
            if (r.info != null && r.info.status.equals("OK")) {
                drawString(fontRendererObj, "" + r.info.level, ox + 170, y, 0xDDDDDD);
                drawString(fontRendererObj, Checker.fkdr(r.info.fkdr), ox + 205, y, 0xDDDDDD);
                drawString(fontRendererObj, "" + r.info.winstreak, ox + 248, y, 0xDDDDDD);
                drawString(fontRendererObj, "" + r.info.games, ox + 278, y, 0xDDDDDD);
                drawString(fontRendererObj, r.info.cracked ? "pirata" : "premium", ox + 314, y, 0x999999);
            }
            y += ROW_H;
        }

        // painel pessoal
        y += 4;
        Gui.drawRect(ox + 2, y, ox + W - 2, y + 1, 0xFF444455);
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
        // cobertura da lista de bans
        String bl;
        if (Checker.bansTime == 0) {
            bl = "\u00a78Bans: carregando...";
        } else {
            bl = "\u00a78Bans lidos: " + Checker.bansCount + " de " + Checker.bansTotal + " (desde "
                    + new SimpleDateFormat("dd/MM HH:mm").format(new Date(Checker.bansSince)) + ")";
        }
        drawString(fontRendererObj, bl, ox + 8, y + 30, 0x777777);

        GlStateManager.popMatrix();

        // dica ao passar o mouse numa linha com "!"
        float lx = mx / scale - ox;
        float ly = my / scale - oy;
        int idx = (int) Math.floor((ly - ROWS_Y) / ROW_H);
        if (lx >= 2 && lx <= W - 2 && ly >= ROWS_Y && idx >= 0 && idx < v.rows.size()) {
            Checker.RowView hr = v.rows.get(idx);
            if (hr.ban != null) {
                List<String> tip = new ArrayList<String>();
                tip.add("\u00a7e! " + hr.name);
                tip.add("\u00a77" + hr.ban.reason);
                tip.add("\u00a78" + new SimpleDateFormat("dd/MM HH:mm").format(new Date(hr.ban.time))
                        + (hr.ban.active ? " (ativo)" : " (cumprido)"));
                drawHoveringText(tip, mx, my);
            }
        }
    }

    @Override
    protected void mouseClicked(int mx, int my, int btn) throws IOException {
        super.mouseClicked(mx, my, btn);
        if (btn != 0) return;
        float lx = mx / scale - ox;
        float ly = my / scale - oy;
        if (lx >= W - 22 && lx <= W - 6 && ly >= 4 && ly <= 16) {
            mc.displayGuiScreen(null);
        } else if (lx >= W - 88 && lx <= W - 28 && ly >= 4 && ly <= 16) {
            Checker.clearCache();
            Checker.rescan = true;
        } else if (lx >= W - 166 && lx <= W - 94 && ly >= 4 && ly <= 16) {
            openingTools = true;
            mc.displayGuiScreen(new NickToolsGui());
        }
    }

    private static String label(String s) {
        if (s.equals("NICK")) return "/NICK";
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
}
