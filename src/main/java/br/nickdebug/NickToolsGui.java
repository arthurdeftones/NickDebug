package br.nickdebug;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/** Search and local blacklist, without chat commands or gameplay automation. */
public final class NickToolsGui extends GuiScreen {
    private static final int PAGE_SIZE = 5;
    private int x, y, w, page;
    private boolean blacklistTab, returning;
    private GuiTextField input;
    private String typed = "", query = "", message = "";
    private GuiButton search, add, remove, prev, next;

    @Override public boolean doesGuiPauseGame() { return false; }

    @Override public void initGui() {
        w = Math.min(310, width - 10);
        x = (width - w) / 2;
        y = Math.max(2, (height - 222) / 2);
        buttonList.clear();
        buttonList.add(new GuiButton(0, x + 5, y + 5, 62, 20, "Sala"));
        buttonList.add(new GuiButton(1, x + 70, y + 5, 78, 20, "Pesquisa"));
        buttonList.add(new GuiButton(2, x + 151, y + 5, 78, 20, "Blacklist"));
        buttonList.add(new GuiButton(3, x + w - 25, y + 5, 20, 20, "X"));
        input = new GuiTextField(10, fontRendererObj, x + 8, y + 32, w - 16, 18);
        input.setMaxStringLength(16);
        input.setText(typed);
        input.setFocused(true);
        search = new GuiButton(4, x + 8, y + 55, w - 16, 20, "Pesquisar");
        add = new GuiButton(5, x + 8, y + 55, (w - 20) / 2, 20, "Adicionar");
        remove = new GuiButton(6, x + w / 2 + 2, y + 55, (w - 20) / 2, 20, "Remover");
        prev = new GuiButton(7, x + 8, y + 184, 75, 20, "Anterior");
        next = new GuiButton(8, x + w - 83, y + 184, 75, 20, "Proxima");
        buttonList.add(search); buttonList.add(add); buttonList.add(remove);
        buttonList.add(prev); buttonList.add(next);
        updateButtons();
    }

    private void updateButtons() {
        search.visible = !blacklistTab;
        add.visible = remove.visible = prev.visible = next.visible = blacklistTab;
        int count = Blacklist.list().size();
        page = Math.max(0, Math.min(page, Math.max(0, (count - 1) / PAGE_SIZE)));
        prev.enabled = page > 0;
        next.enabled = (page + 1) * PAGE_SIZE < count;
    }

    @Override public void updateScreen() {
        input.updateCursorCounter();
        updateButtons();
    }

    private void back() {
        returning = true;
        mc.displayGuiScreen(new NickGui());
    }

    @Override public void onGuiClosed() {
        if (!returning) {
            Checker.active = false;
            Checker.lastClose = System.currentTimeMillis();
        }
    }

    @Override protected void actionPerformed(GuiButton b) throws IOException {
        typed = input.getText();
        switch (b.id) {
            case 0: back(); return;
            case 1: blacklistTab = false; message = ""; break;
            case 2: blacklistTab = true; message = ""; break;
            case 3: mc.displayGuiScreen(null); return;
            case 4: doSearch(); break;
            case 5: message = Blacklist.change(typed, true); break;
            case 6: message = Blacklist.change(typed, false); break;
            case 7: page--; break;
            case 8: page++; break;
            default: break;
        }
        updateButtons();
        input.setFocused(true);
    }

    private void doSearch() {
        String n = input.getText().trim();
        if (!Checker.NAME.matcher(n).matches()) { message = "Nick invalido."; return; }
        query = n;
        message = "";
        Checker.requestLookup(n);
    }

    @Override protected void keyTyped(char c, int key) throws IOException {
        if (Checker.openKey != null && key == Checker.openKey.getKeyCode()) {
            mc.displayGuiScreen(null); return;
        }
        if (key == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(null); return; }
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
            if (blacklistTab) message = Blacklist.change(input.getText(), true);
            else doSearch();
            updateButtons(); return;
        }
        if (input.textboxKeyTyped(c, key)) { typed = input.getText(); return; }
        super.keyTyped(c, key);
    }

    @Override protected void mouseClicked(int mx, int my, int button) throws IOException {
        input.mouseClicked(mx, my, button);
        super.mouseClicked(mx, my, button);
        if (blacklistTab && button == 0 && mx >= x + 8 && mx < x + w - 8) {
            int index = (my - y - 112) / 13;
            List<String> list = Blacklist.list();
            int pos = page * PAGE_SIZE + index;
            if (my >= y + 112 && index < PAGE_SIZE && pos < list.size()) {
                input.setText(list.get(pos)); typed = input.getText(); input.setFocused(true);
            }
        }
    }

    @Override public void drawScreen(int mx, int my, float partialTicks) {
        Gui.drawRect(x - 1, y - 1, x + w + 1, y + 223, 0xFF000000);
        Gui.drawRect(x, y, x + w, y + 222, 0xF0101018);
        input.drawTextBox();
        int hits = Checker.blacklistHits().size();
        drawString(fontRendererObj, hits > 0 ? "BLACKLIST NA SALA: " + hits : "Blacklist: nenhum nick na sala",
                x + 8, y + 80, hits > 0 ? 0xFF77DD : 0x999999);
        if (blacklistTab) drawBlacklist(); else drawSearch();
        if (!message.isEmpty()) drawString(fontRendererObj, message, x + 8, y + 210, 0xFFCC77);
        super.drawScreen(mx, my, partialTicks);
    }

    private void drawBlacklist() {
        List<String> list = Blacklist.list();
        drawString(fontRendererObj, "Nicks cadastrados: " + list.size(), x + 8, y + 96, 0xDDDDDD);
        if (!Blacklist.error().isEmpty()) {
            drawString(fontRendererObj, Blacklist.error(), x + 8, y + 112, 0xFF5555);
        } else if (list.isEmpty()) {
            drawString(fontRendererObj, "Digite um nick e clique em Adicionar.", x + 8, y + 112, 0x999999);
        }
        List<String> hits = Checker.blacklistHits();
        for (int i = 0; i < PAGE_SIZE && page * PAGE_SIZE + i < list.size(); i++) {
            String n = list.get(page * PAGE_SIZE + i);
            int row = y + 112 + i * 13;
            boolean present = false;
            for (String h : hits) if (h.equalsIgnoreCase(n)) present = true;
            Gui.drawRect(x + 8, row - 1, x + w - 8, row + 10, 0xFF222230);
            drawString(fontRendererObj, n + (present ? "  [NA SALA]" : ""), x + 12, row, present ? 0xFF77DD : 0xDDDDDD);
        }
        drawCenteredString(fontRendererObj, (page + 1) + "/" + Math.max(1, (list.size() + PAGE_SIZE - 1) / PAGE_SIZE), x + w / 2, y + 190, 0xAAAAAA);
    }

    private void drawSearch() {
        if (query.isEmpty()) {
            drawString(fontRendererObj, "Digite qualquer nick do Mush.", x + 8, y + 100, 0x999999);
            return;
        }
        Checker.RowView r = Checker.inspect(query);
        drawString(fontRendererObj, query, x + 8, y + 96, 0xFFFFFF);
        if ("CHECANDO".equals(r.state)) line("Consultando API...", 110, 0xAAAAAA);
        else if ("ERRO".equals(r.state)) line("Falha na consulta. Tente novamente.", 110, 0xFFAA00);
        else if ("NICK".equals(r.state)) line("Perfil nao encontrado (404).", 110, 0xFF5555);
        else if (r.info != null) {
            Checker.Info i = r.info;
            line("Status: " + r.state + " | " + (i.cracked ? "pirata" : "premium"), 110, "FORTE".equals(r.state) ? 0xFFFF55 : 0xDDDDDD);
            line("Nivel: " + i.level + " | FKDR: " + Checker.fkdr(i.fkdr), 123, 0xDDDDDD);
            line("WS: " + i.winstreak + " | Max. WS: " + i.maxWs, 136, 0xDDDDDD);
            line("Jogos: " + i.games + " | Vitorias: " + i.wins, 149, 0xDDDDDD);
            line("Hoje: " + i.winsDaily + " vitorias | XP: " + i.xpDaily, 162, 0xDDDDDD);
        }
        if (Blacklist.contains(query)) line("[BLACKLIST]", 175, 0xFF77DD);
        if (r.ban != null) {
            String date = new SimpleDateFormat("dd/MM HH:mm").format(new Date(r.ban.time));
            line("! Ban recente: " + r.ban.reason, 188, 0xFFAA00);
            line(date + (r.ban.active ? " (ativo)" : " (cumprido)"), 199, 0xFFAA00);
        } else line(Checker.bansTime == 0 ? "Lista de bans indisponivel." : "Sem ban na lista consultada.", 188, 0x999999);
    }

    private void line(String s, int offset, int color) {
        drawString(fontRendererObj, fontRendererObj.trimStringToWidth(s, w - 16), x + 8, y + offset, color);
    }
}
