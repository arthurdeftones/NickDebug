package br.nickdebug;

import net.minecraft.client.Minecraft;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Local, persistent list of exact visible nicknames. */
final class Blacklist {
    private static final SortedSet<String> names = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
    private static boolean loaded;
    private static String error = "";

    private static Path path() {
        return Minecraft.getMinecraft().mcDataDir.toPath().resolve("config").resolve("nickdebug-blacklist.txt");
    }

    private static void load() {
        if (loaded) return;
        try {
            Path p = path();
            if (Files.exists(p)) {
                for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
                    String n = line.trim();
                    if (Checker.NAME.matcher(n).matches()) names.add(n);
                }
            }
            loaded = true;
            error = "";
        } catch (IOException | SecurityException e) {
            error = "Nao foi possivel ler a blacklist.";
            loaded = true;
        }
    }

    static boolean contains(String n) { load(); return names.contains(n); }
    static List<String> list() { load(); return new ArrayList<String>(names); }
    static String error() { load(); return error; }

    static String change(String input, boolean add) {
        load();
        if (!error.isEmpty()) return error + " Reinicie o jogo.";
        String n = input.trim();
        if (!Checker.NAME.matcher(n).matches()) return "Nick invalido.";
        SortedSet<String> next = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        next.addAll(names);
        if (add ? !next.add(n) : !next.remove(n)) {
            return add ? "Nick ja cadastrado." : "Nick nao cadastrado.";
        }
        Path tmp = null;
        try {
            Path p = path();
            Files.createDirectories(p.getParent());
            tmp = Files.createTempFile(p.getParent(), "nickdebug-blacklist-", ".tmp");
            Files.write(tmp, next, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
            }
            names.clear();
            names.addAll(next);
            return add ? "Nick adicionado." : "Nick removido.";
        } catch (IOException | SecurityException e) {
            return "Erro ao salvar a blacklist.";
        } finally {
            if (tmp != null) try { Files.deleteIfExists(tmp); } catch (IOException | SecurityException ignored) { }
        }
    }
}
