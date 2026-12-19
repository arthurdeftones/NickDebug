package br.nickdebug;

import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import org.lwjgl.input.Keyboard;

@Mod(modid = "nickdebug", name = "NickDebug", version = "1.3",
        clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public class NickDebug {
    @EventHandler
    public void init(FMLInitializationEvent e) {
        Blacklist.load();
        Checker.openKey = new KeyBinding("Abrir NickDebug", Keyboard.KEY_LBRACKET, "NickDebug");
        ClientRegistry.registerKeyBinding(Checker.openKey);
        MinecraftForge.EVENT_BUS.register(new Checker());
        ClientCommandHandler.instance.registerCommand(new NickCommand());
    }
}
