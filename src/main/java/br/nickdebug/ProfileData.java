package br.nickdebug;

import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.text.*;
import java.util.concurrent.*;

/** Profile requests are isolated from the room checker. All game/UI state stays on the client thread. */
final class ProfileData {
    static final long UNKNOWN = -1;
    static final String[] RATIOS = {"FKDR", "WLR", "KDR", "BBLR"};
    static final String[] GOALS = {"Vitorias hoje", "XP hoje", "Vitorias totais", "Nivel", "Finals totais", "Camas totais"};
    static final int[] DEFAULTS = {25,10000,500,50,2000,1000};
    static final String API = "https://mush.com.br/api/";
    static volatile long retryUntil;
    static final ExecutorService WORK = Executors.newSingleThreadExecutor(new ThreadFactory() {
        public Thread newThread(Runnable r) { Thread t = new Thread(r,"nickdebug-profile"); t.setDaemon(true); return t; }
    });
    static class Stats {
        String name="",rank="",clan="",type="",texture="",model="default";
        long first=-1, level=-1, wins=-1, losses=-1, games=-1, kills=-1, deaths=-1, finals=-1, finalDeaths=-1, beds=-1, bedsLost=-1, ws=-1, maxWs=-1, dailyWins=-1, dailyXp=-1, dailyLevel=-1, weeklyWins=-1, weeklyXp=-1, xp=-1, rawXp=-1, nextXp=-1;
        double[] apiRatio = {-1,-1,-1,-1};
        long[] pair(int i) { switch(i) {case 0:return new long[]{finals,finalDeaths};case 1:return new long[]{wins,losses};case 2:return new long[]{kills,deaths};default:return new long[]{beds,bedsLost};} }
        double ratio(int i) { long[] p=pair(i); return p[0]>=0&&p[1]>0?(double)p[0]/p[1]:apiRatio[i]; }
        long goal(int i) { return new long[]{dailyWins,dailyXp,wins,level,finals,beds}[i]; }
        double value(int i) { switch(i){case 0:return level;case 1:return wins;case 2:return finals;case 3:return ratio(1);case 4:return ratio(0);case 5:return beds;case 6:return ratio(2);case 7:return ratio(3);default:return maxWs;} }
    }
    static JsonElement get(JsonObject o,String k) { return o==null?null:o.get(k); }
    static JsonObject obj(JsonElement e) { return e!=null&&e.isJsonObject()?e.getAsJsonObject():null; }
    static JsonObject child(JsonObject o,String k) { return obj(get(o,k)); }
    static String str(JsonObject o,String... keys) { for(String k:keys) try { JsonElement e=get(o,k); if(e!=null&&e.isJsonPrimitive())return e.getAsString(); }catch(Exception ignored){} return ""; }
    static long num(JsonObject o,String... keys) { for(String k:keys) try { JsonElement e=get(o,k); if(e!=null&&e.isJsonPrimitive()){long n=e.getAsLong();if(n>=0)return n;} }catch(Exception ignored){} return -1; }
    static JsonElement request(String path) throws Exception {
        if(System.currentTimeMillis()<retryUntil)throw new IOException("Limite de consultas; tente mais tarde");
        HttpURLConnection c=(HttpURLConnection)new URL(API+path).openConnection();
        c.setConnectTimeout(5000);c.setReadTimeout(7000);c.setRequestProperty("User-Agent","NickDebug/1.3");c.setRequestProperty("Accept","application/json");
        try { int status=c.getResponseCode();if(status==429){long wait=60;try{wait=Math.max(60,Math.min(600,Long.parseLong(c.getHeaderField("Retry-After"))));}catch(Exception ignored){}retryUntil=System.currentTimeMillis()+wait*1000L;}if(status!=200)throw new IOException("HTTP "+status);
            Reader r=new InputStreamReader(c.getInputStream(),"UTF-8");try { JsonElement e=new JsonParser().parse(r);JsonObject o=obj(e);if(o!=null&&o.has("success")&&!o.get("success").getAsBoolean())throw new IOException("Consulta indisponivel");return o!=null&&o.has("response")?o.get("response"):e; }finally{r.close();}
        }finally{c.disconnect();}
    }
    static Stats fetch(String nick) throws Exception { return parse(obj(request("player/"+URLEncoder.encode(nick,"UTF-8"))),nick); }
    static Stats parse(JsonObject o,String nick) throws IOException {
        if(o==null)throw new IOException("Perfil invalido"); JsonObject b=child(child(o,"stats"),"bedwars");
        if(b==null)throw new IOException("Bed Wars indisponivel");
        Stats s=new Stats();s.name=str(child(o,"account"),"username");if(s.name.length()==0)s.name=nick;
        s.rank=str(child(o,"rank_tag"),"name");s.clan=str(child(o,"clan"),"tag","name");s.type=str(child(o,"account"),"type");s.first=num(o,"first_login");
        s.level=num(b,"level");s.wins=num(b,"wins");s.losses=num(b,"losses","defeats");s.games=num(b,"games_played");
        s.kills=num(b,"kills");s.deaths=num(b,"deaths");s.finals=num(b,"final_kills");s.finalDeaths=num(b,"final_deaths","final_kills_deaths");s.beds=num(b,"beds_broken");s.bedsLost=num(b,"beds_lost","beds_destroyed");
        s.ws=num(b,"winstreak");s.maxWs=num(b,"max_winstreak");s.dailyWins=num(b,"wins_daily");s.dailyXp=num(b,"xp_daily");s.dailyLevel=num(b,"level_daily");s.weeklyWins=num(b,"wins_weekly");s.weeklyXp=num(b,"xp_weekly");s.xp=num(b,"total_xp","xp_total","experience_total");s.rawXp=num(b,"xp","experience");s.nextXp=num(b,"xp_to_next_level","xp_remaining","xp_until_next_level");
        String[] keys={"fkdr","wlr","kdr","bblr"};for(int i=0;i<4;i++){long n=num(b,keys[i]);if(n>=0)s.apiRatio[i]=n/100.0;}
        // Do not infer missing denominators from a rounded ratio or unfinished games.
        JsonElement skin=get(o,"skin");if(skin==null)skin=get(child(o,"account"),"skin");parseSkin(s,skin);return s;
    }
    static void parseSkin(Stats s,JsonElement e) {
        if(e==null||e.isJsonNull())return;
        try { if(e.isJsonObject()){JsonObject o=e.getAsJsonObject();String m=str(o,"model");if("slim".equals(m))s.model=m;
                JsonElement slim=get(o,"slim");if(slim!=null&&slim.isJsonPrimitive()&&slim.getAsJsonPrimitive().isBoolean())s.model=slim.getAsBoolean()?"slim":"default";
                String hash=str(o,"hash");if(hash.matches("[a-fA-F0-9]{32,64}"))parseSkinString(s,hash);
                JsonObject t=child(child(o,"textures"),"SKIN");if(t!=null){parseSkin(s,t);return;}
                String url=str(o,"url","texture_url","value","texture","data");if(url.length()>0)parseSkinString(s,url);
                if("slim".equals(str(child(o,"metadata"),"model")))s.model="slim";
            }else if(e.isJsonPrimitive())parseSkinString(s,e.getAsString());
        }catch(Exception ignored){}
    }
    static void parseSkinString(Stats s,String value) throws Exception {
        if(value.matches("[a-fA-F0-9]{32,64}"))value="https://textures.minecraft.net/texture/"+value;
        if(value.matches("https?://textures\\.minecraft\\.net/texture/[a-fA-F0-9]{32,64}")){s.texture=value.replace("http://","https://");return;}
        if(value.length()>20&&value.length()<16384){String decoded=new String(java.util.Base64.getDecoder().decode(value),"UTF-8");JsonObject o=obj(new JsonParser().parse(decoded));JsonObject t=child(child(o,"textures"),"SKIN");if(t!=null)parseSkin(s,t);}
    }
    // Mush xptable returns cumulative thresholds keyed by level.
    static SortedMap<Long,Long> fetchXpTable() throws Exception {return parseXpTable(request("games/bedwars/xptable"));}
    static SortedMap<Long,Long> parseXpTable(JsonElement data) throws IOException {
        SortedMap<Long,Long> table=new TreeMap<Long,Long>();JsonObject o=obj(data);JsonElement rows=data;
        if(o!=null){
            // Actual Mush response: {"0":0,"1":5000,...}
            if(o.has("0")&&o.has("1")){
                for(Map.Entry<String,JsonElement> e:o.entrySet())try{
                    long level=Long.parseLong(e.getKey()),xp=e.getValue().getAsLong();
                    if(level>=0&&xp>=0)table.put(level,xp);
                }catch(Exception ignored){}
                if(!Long.valueOf(0).equals(table.get(0L)))throw new IOException("Tabela de XP sem origem zero");
                for(long i=0;i<table.size();i++)if(!table.containsKey(i))throw new IOException("Tabela de XP incompleta");
            }
            for(String k:new String[]{"levels","xptable","xp_table","entries","data"}){JsonElement e=get(o,k);if(e!=null&&e.isJsonArray()){rows=e;break;}}
            for(String k:new String[]{"cumulative","total_xp","cumulative_xp","xp_total"}){JsonObject map=child(o,k);if(map!=null)for(Map.Entry<String,JsonElement> e:map.entrySet())try{long level=Long.parseLong(e.getKey()),xp=e.getValue().getAsLong();if(level>=0&&xp>=0)table.put(level,xp);}catch(Exception ignored){}}
        }
        if(rows!=null&&rows.isJsonArray())for(JsonElement e:rows.getAsJsonArray()){JsonObject row=obj(e);long level=num(row,"level"),xp=num(row,"total_xp","xp_total","cumulative_xp","experience_total");if(level>=0&&xp>=0)table.put(level,xp);}
        long previous=-1;for(long xp:table.values()){if(xp<=previous)throw new IOException("Tabela de XP nao cumulativa");previous=xp;}
        if(table.size()<2)throw new IOException("Tabela de XP sem limites cumulativos explicitos");return table;
    }
    static long totalXp(long explicit,long candidate,long level,SortedMap<Long,Long> table){if(explicit>=0)return explicit;if(candidate<0||level<0||table==null)return -1;Long lo=table.get(level),hi=table.get(level+1);return lo!=null&&hi!=null&&candidate>=lo&&candidate<hi?candidate:-1;}
    static long nextLevelXp(Stats s,SortedMap<Long,Long> table){if(s.nextXp>=0)return s.nextXp;long xp=totalXp(s.xp,s.rawXp,s.level,table);if(xp<0||table==null)return -1;Long next=table.get(s.level+1);return next==null||next<xp?-1:next-xp;}
    static long required(long a,long b,double target,long extra) { if(a<0||b<0||extra<0||target<=0||Double.isNaN(target)||Double.isInfinite(target))return -1;return Math.max(0,(long)Math.ceil(target*((double)b+extra)-a-1e-9)); }
    static String day(long time) { return new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date(time)); }
    static final class Sample {
        long time,wins,xp,finals,games,losses,ws;double[] ratios=new double[4];
        Sample(Stats s){time=System.currentTimeMillis();wins=s.dailyWins;xp=s.dailyXp;finals=s.finals;games=s.games;losses=s.losses;ws=s.maxWs;for(int i=0;i<4;i++)ratios[i]=s.ratio(i);}
        Sample(String line){String[] p=line.split(",");if(p.length!=11)throw new IllegalArgumentException();time=Long.parseLong(p[0]);wins=Long.parseLong(p[1]);xp=Long.parseLong(p[2]);finals=Long.parseLong(p[3]);games=Long.parseLong(p[4]);losses=Long.parseLong(p[5]);ws=Long.parseLong(p[6]);for(int i=0;i<4;i++)ratios[i]=Double.parseDouble(p[7+i]);}
        public String toString(){String s=time+","+wins+","+xp+","+finals+","+games+","+losses+","+ws;for(double r:ratios)s+=","+r;return s;}
    }
    static final class History {
        final File file;final List<Sample> samples=new ArrayList<Sample>();final long[] goals=new long[GOALS.length];final double[] peakRatios={-1,-1,-1,-1};final long[] peakTotals={-1,-1,-1,-1};double peakWinRate=-1;String error="";
        History(File dir,String name){file=new File(new File(dir,"config/nickdebug-profile"),name.toLowerCase(Locale.ROOT)+".properties");Arrays.fill(goals,-1);for(int i=0;i<goals.length;i++)goals[i]=DEFAULTS[i];load();}
        void load(){if(!file.isFile())return;Properties p=new Properties();try{InputStream in=new FileInputStream(file);try{p.load(in);}finally{in.close();}for(int i=0;i<goals.length;i++)try{goals[i]=Math.max(0,Long.parseLong(p.getProperty("goal."+i)));}catch(Exception ignored){}for(int i=0;i<4;i++){try{peakRatios[i]=Double.parseDouble(p.getProperty("record.ratio."+i));}catch(Exception ignored){}try{peakTotals[i]=Long.parseLong(p.getProperty("record.total."+i));}catch(Exception ignored){}}try{peakWinRate=Double.parseDouble(p.getProperty("record.winrate"));}catch(Exception ignored){}for(int i=0;i<1000;i++){String v=p.getProperty("sample."+i);if(v==null)break;try{samples.add(new Sample(v));}catch(Exception ignored){}}}catch(Exception e){error="Falha ao ler historico";}}
        void save(){try{if(!file.getParentFile().isDirectory()&&!file.getParentFile().mkdirs())throw new IOException();Properties p=new Properties();for(int i=0;i<goals.length;i++)p.setProperty("goal."+i,""+goals[i]);for(int i=0;i<4;i++){p.setProperty("record.ratio."+i,""+peakRatios[i]);p.setProperty("record.total."+i,""+peakTotals[i]);}p.setProperty("record.winrate",""+peakWinRate);for(int i=0;i<samples.size();i++)p.setProperty("sample."+i,samples.get(i).toString());File tmp=new File(file.getPath()+".tmp");OutputStream out=new FileOutputStream(tmp);try{p.store(out,"NickDebug profile");}finally{out.close();}java.nio.file.Files.move(tmp.toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);error="";}catch(Exception e){error="Falha ao salvar historico";}}
        void record(Stats s){Sample n=new Sample(s);int size=samples.size();if(size>0&&day(samples.get(size-1).time).equals(day(n.time))){if(size>1&&day(samples.get(size-2).time).equals(day(n.time)))samples.set(size-1,n);else samples.add(n);}else samples.add(n);for(int i=0;i<4;i++)peakRatios[i]=Math.max(peakRatios[i],n.ratios[i]);peakTotals[0]=Math.max(peakTotals[0],n.wins);peakTotals[1]=Math.max(peakTotals[1],n.xp);peakTotals[2]=Math.max(peakTotals[2],n.ws);peakTotals[3]=Math.max(peakTotals[3],bestFinals());peakWinRate=Math.max(peakWinRate,bestWinRate());while(samples.size()>732)samples.remove(0);save();}
        List<Sample> daily(){List<Sample> r=new ArrayList<Sample>();for(Sample s:samples){int n=r.size();if(n>0&&day(r.get(n-1).time).equals(day(s.time)))r.set(n-1,s);else r.add(s);}return r;}
        double recordRatio(int metric){double best=peakRatios[metric];for(Sample s:samples)best=Math.max(best,s.ratios[metric]);return best;}
        long best(int metric){long best=peakTotals[metric];for(Sample s:samples)best=Math.max(best,metric==0?s.wins:metric==1?s.xp:s.ws);return best;}
        long bestFinals(){long best=peakTotals[3];Sample first=null;for(Sample s:samples){if(first==null||!day(first.time).equals(day(s.time)))first=s;else if(first.finals>=0&&s.finals>=first.finals)best=Math.max(best,s.finals-first.finals);}return best;}
        double bestWinRate(){double best=peakWinRate;Sample first=null;for(Sample s:samples){if(first==null||!day(first.time).equals(day(s.time)))first=s;else if(first.games>=0&&first.losses>=0&&s.games-first.games>=10&&s.losses>=first.losses&&s.losses-first.losses<=s.games-first.games)best=Math.max(best,100.0*(1.0-(double)(s.losses-first.losses)/(s.games-first.games)));}return best;}
    }
}
