package br.nickdebug;

import java.io.*;
import java.util.Properties;

/** Shared interface preferences. No network or game state changes. */
final class Theme {
    private static final String[] NAMES={"Obsidiana","Aurora","Bronze"};
    private static final int[][] COLORS={
        {0xF012171E,0xFF252E3C,0xFF202A36,0xFF374657,0xFF344D61,0xFF2C3C4C,0xFF79BCE1},
        {0xF0111D1B,0xFF243D36,0xFF20332F,0xFF3B5148,0xFF35584B,0xFF2E463E,0xFF8BD9B5},
        {0xF0201917,0xFF40312B,0xFF342823,0xFF59463A,0xFF634833,0xFF49392F,0xFFE7B77B}
    };
    private static int choice;
    private static boolean cape=true;
    private static File file;
    private Theme(){}
    static void load(File dir){
        File next=new File(dir,"config/nickdebug-appearance.properties");
        if(next.equals(file))return;file=next;choice=0;cape=true;
        if(!file.isFile())return;
        Properties p=new Properties();
        try{InputStream in=new FileInputStream(file);try{p.load(in);}finally{in.close();}
            int n=Integer.parseInt(p.getProperty("theme","0"));if(n>=0&&n<NAMES.length)choice=n;
            cape=Boolean.parseBoolean(p.getProperty("cape","true"));
        }catch(Exception ignored){}
    }
    static void next(File dir){load(dir);choice=(choice+1)%NAMES.length;save();}
    static void toggleCape(File dir){load(dir);cape=!cape;save();}
    private static void save(){if(file==null)return;try{
        File parent=file.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())return;
        Properties p=new Properties();p.setProperty("theme",Integer.toString(choice));p.setProperty("cape",Boolean.toString(cape));
        File tmp=new File(parent,file.getName()+".tmp");OutputStream out=new FileOutputStream(tmp);try{p.store(out,"NickDebug");}finally{out.close();}
        java.nio.file.Files.move(tmp.toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }catch(IOException ignored){}}
    static String name(){return NAMES[choice];}
    static boolean showCape(){return cape;}
    static int background(){return COLORS[choice][0];}
    static int header(){return COLORS[choice][1];}
    static int tile(){return COLORS[choice][2];}
    static int line(){return COLORS[choice][3];}
    static int selected(){return COLORS[choice][4];}
    static int hover(){return COLORS[choice][5];}
    static int accent(){return COLORS[choice][6];}
    static String account(String type){return "premium".equalsIgnoreCase(type)?"Original":"cracked".equalsIgnoreCase(type)?"Pirata":"--";}
}
