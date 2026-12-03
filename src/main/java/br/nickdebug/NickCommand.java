package br.nickdebug;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;

/** /nd = abre a janela e liga o mod. /nd clear = limpa o cache. */
public class NickCommand extends CommandBase {
    @Override public String getCommandName() { return "nd"; }
    @Override public String getCommandUsage(ICommandSender s) { return "/nd [clear]"; }
    @Override public int getRequiredPermissionLevel() { return 0; }
    @Override public boolean canCommandSenderUseCommand(ICommandSender s) { return true; }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("clear")) {
            Checker.clearCache();
            return;
        }
        Checker.active = true;
        Checker.rescan = true;
        Checker.openRequested = true;   // a janela abre no proximo tick (o chat fecha logo apos o comando)
    }
}
