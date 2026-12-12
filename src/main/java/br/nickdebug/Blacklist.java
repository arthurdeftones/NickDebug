package br.nickdebug;

import net.minecraft.client.Minecraft;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Lista de nicks avisados. Fica salva em .minecraft/config/nickdebug-blacklist.txt */
public class Blacklist {

    private static final Map<String, String> names = new LinkedHashMap<String, String>(); // minusculo -> original
    private static File file;

    static synchronized void load() {
        names.clear();
        file = new File(new File(Minecraft.getMinecraft().mcDataDir, "config"), "nickdebug-blacklist.txt");
        if (!file.exists()) return;
        try {
            BufferedReader r = new BufferedReader(
                    new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (Checker.NAME.matcher(line).matches()) names.put(line.toLowerCase(), line);
            }
            r.close();
        } catch (Exception ignored) { }
    }

    private static void save() {
        if (file == null) return;
        try {
            file.getParentFile().mkdirs();
            BufferedWriter w = new BufferedWriter(
                    new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8));
            for (String n : names.values()) { w.write(n); w.newLine(); }
            w.close();
        } catch (Exception ignored) { }
    }

    /** @return "OK", "INVALIDO" ou "JA_EXISTE" */
    static synchronized String add(String raw) {
        String n = raw.trim();
        if (!Checker.NAME.matcher(n).matches()) return "INVALIDO";
        if (names.containsKey(n.toLowerCase())) return "JA_EXISTE";
        names.put(n.toLowerCase(), n);
        save();
        return "OK";
    }

    static synchronized void remove(String n) {
        if (names.remove(n.toLowerCase()) != null) save();
    }

    static synchronized boolean contains(String n) {
        return names.containsKey(n.toLowerCase());
    }

    static synchronized List<String> list() {
        return new ArrayList<String>(names.values());
    }
}
