package br.nickdebug;

import net.minecraft.client.gui.*;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.ImageBufferDownload;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.ResourceLocation;
import com.mojang.authlib.GameProfile;
import org.lwjgl.input.Keyboard;
import java.io.IOException;
import java.util.*;
import java.text.*;

/** All positions are logical GUI pixels; scale and mouse input share the same transform. */
public final class ProfileGui extends GuiScreen {
    private static final int W=432,H=252, WHITE=0xEEEEEE, GRAY=0xB4BDC8, GREEN=0x68E0AD, RED=0xFF777C, GOLD=0xE9BD76;
    private int LINE;
    private static final String[] PAGES={"Resumo","Objetivos","Evolu\u00e7\u00e3o","Metas","Comparar","Recordes"};
    private final NickGui parent;
    private ProfileData.Stats self,other;
    private ProfileData.History history;
    private static SortedMap<Long,Long> xpTable;
    private static long xpTry;
    private static boolean xpBusy;
    private String nick="", selfMsg="", compareMsg="";
    private long selfAt=0,otherAt=0,selfTry=0,compareTry=0;
    private boolean selfBusy,compareBusy;
    private int page=0,metric=0,goalIndex=0,graphMetric=0,graphDays=30;
    private float scale=1;private int ox,oy;
    private GuiTextField first,second;
    private String target="5.00",extra="0",compareNick="",goalText="";
    private Preview myPreview,otherPreview;
    private String previewKey="",otherKey="";
    private static String cachedNick="";private static ProfileData.Stats cachedSelf;private static long cachedAt,cachedTry;
    public ProfileGui(NickGui parent){this.parent=parent;}
    @Override public boolean doesGuiPauseGame(){return false;}
    @Override public void initGui(){Keyboard.enableRepeatEvents(true);Checker.active=false;
        String current=mc.thePlayer==null?"":mc.thePlayer.getName();
        if(!current.equalsIgnoreCase(nick)){nick=current;self=null;other=null;myPreview=null;otherPreview=null;previewKey="";otherKey="";history=Checker.NAME.matcher(nick).matches()?new ProfileData.History(mc.mcDataDir,nick):null;goalText=history==null?"":Long.toString(history.goals[goalIndex]);
            if(nick.equalsIgnoreCase(cachedNick)){self=cachedSelf;selfAt=cachedAt;selfTry=cachedTry;}}
        Theme.load(mc.mcDataDir);fields();refreshSelf(false);refreshXp();
    }
    @Override public void onGuiClosed(){Keyboard.enableRepeatEvents(false);Checker.active=false;Checker.lastClose=System.currentTimeMillis();}
    @Override public void updateScreen(){if(first!=null)first.updateCursorCounter();if(second!=null)second.updateCursorCounter();refreshSelf(false);refreshXp();}
    private void refreshSelf(boolean force){long now=System.currentTimeMillis();if(selfBusy||!Checker.NAME.matcher(nick).matches()||now-selfTry<(force?15000:120000))return;selfBusy=true;selfTry=now;if(!nick.equalsIgnoreCase(cachedNick)){cachedSelf=null;cachedAt=0;}cachedTry=now;cachedNick=nick;selfMsg="Atualizando perfil...";final String name=nick;
        ProfileData.WORK.execute(new Runnable(){public void run(){try{final ProfileData.Stats s=ProfileData.fetch(name);mc.addScheduledTask(new Runnable(){public void run(){selfBusy=false;if(!name.equalsIgnoreCase(nick))return;self=s;selfAt=System.currentTimeMillis();cachedNick=name;cachedSelf=s;cachedAt=selfAt;selfMsg="";if(history!=null)history.record(s);}});}catch(final Exception e){mc.addScheduledTask(new Runnable(){public void run(){selfBusy=false;selfMsg="N\u00e3o foi poss\u00edvel atualizar o perfil.";}});}}});}
    private void refreshXp(){long now=System.currentTimeMillis();if(xpBusy||now-xpTry<(xpTable==null?60000L:1800000L))return;xpTry=now;xpBusy=true;ProfileData.WORK.execute(new Runnable(){public void run(){try{final SortedMap<Long,Long> t=ProfileData.fetchXpTable();mc.addScheduledTask(new Runnable(){public void run(){xpTable=t;xpBusy=false;}});}catch(Exception e){mc.addScheduledTask(new Runnable(){public void run(){xpBusy=false;}});}}});}
    private void compare(){String n=compareNick.trim();if(!Checker.NAME.matcher(n).matches()){compareMsg="Nome de jogador inv\u00e1lido.";return;}if(compareBusy||System.currentTimeMillis()-compareTry<5000)return;if(other!=null&&n.equalsIgnoreCase(other.name)&&System.currentTimeMillis()-otherAt<120000)return;compareTry=System.currentTimeMillis();compareBusy=true;other=null;otherPreview=null;otherKey="";compareMsg="Buscando "+n+"...";final String name=n;
        ProfileData.WORK.execute(new Runnable(){public void run(){try{final ProfileData.Stats s=ProfileData.fetch(name);mc.addScheduledTask(new Runnable(){public void run(){other=s;otherAt=System.currentTimeMillis();compareBusy=false;compareMsg="";}});}catch(final Exception e){mc.addScheduledTask(new Runnable(){public void run(){compareBusy=false;compareMsg="Jogador n\u00e3o encontrado ou indispon\u00edvel.";}});}}});}
    private void fields(){first=null;second=null;switch(page){case 1:first=field(10,103,105,target,10);second=field(145,103,105,extra,8);break;case 3:first=field(10,76,100,goalText,10);break;case 4:first=field(10,49,132,compareNick,16);break;default:break;}}
    private GuiTextField field(int x,int y,int w,String value,int max){GuiTextField f=new GuiTextField(0,fontRendererObj,x,y,w,16);f.setMaxStringLength(max);f.setText(value);return f;}
    private void sync(){if(first==null)return;switch(page){case 1:target=first.getText();extra=second.getText();break;case 3:goalText=first.getText();break;case 4:compareNick=first.getText();break;default:break;}}
    private void switchPage(int p){sync();page=p;fields();}
    @Override protected void keyTyped(char c,int key)throws IOException{if(key==Keyboard.KEY_ESCAPE||(Checker.openKey!=null&&key==Checker.openKey.getKeyCode())){mc.displayGuiScreen(null);return;}if(key==Keyboard.KEY_RETURN||key==Keyboard.KEY_NUMPADENTER){sync();if(page==4)compare();else if(page==3)saveGoal();return;}if(first!=null&&first.textboxKeyTyped(c,key)){sync();return;}if(second!=null&&second.textboxKeyTyped(c,key)){sync();return;}}
    private boolean hit(int x,int y,int a,int b,int w,int h){return x>=a&&x<a+w&&y>=b&&y<b+h;}
    @Override protected void mouseClicked(int mx,int my,int button)throws IOException{if(button!=0)return;int x=(int)Math.floor(mx/scale-ox),y=(int)Math.floor(my/scale-oy);if(hit(x,y,W-22,4,16,12)){mc.displayGuiScreen(null);return;}int[] tx={78,116,160},tw={34,40,56};for(int i=0;i<3;i++)if(hit(x,y,tx[i],4,tw[i],12)){parent.nd11Tab(i);mc.displayGuiScreen(parent);Checker.active=true;return;}
        if(hit(x,y, W-92,4,64,12)){refreshSelf(true);return;}
        if(hit(x,y,270,4,65,12)){Theme.next(mc.mcDataDir);return;}
        if(page==0&&hit(x,y,309,207,108,15)){Theme.toggleCape(mc.mcDataDir);return;}
        for(int i=0;i<PAGES.length;i++)if(hit(x,y,8+i*69,25,67,17)){switchPage(i);return;}
        if(first!=null)first.mouseClicked(x,y,button);if(second!=null)second.mouseClicked(x,y,button);sync();
        if(page==1){for(int i=0;i<4;i++)if(hit(x,y,10+i*63,52,59,18))metric=i;}
        if(page==2){for(int i=0;i<4;i++)if(hit(x,y,10+i*63,52,59,18))graphMetric=i;if(hit(x,y,270,52,48,18))graphDays=7;if(hit(x,y,320,52,48,18))graphDays=30;if(hit(x,y,370,52,48,18))graphDays=90;}
        if(page==3){if(hit(x,y,10,51,20,18)){goalIndex=(goalIndex+5)%6;loadGoal();}if(hit(x,y,235,51,20,18)){goalIndex=(goalIndex+1)%6;loadGoal();}if(hit(x,y,116,76,60,16))saveGoal();}
        if(page==4&&hit(x,y,147,49,65,16))compare();
    }
    private void loadGoal(){goalText=history==null?"":Long.toString(history.goals[goalIndex]);fields();}
    private void saveGoal(){if(history==null)return;long n=parseLong(goalText);if(n>=0&&n<=1000000000L){history.goals[goalIndex]=n;history.save();}}
    private long parseLong(String s){try{return Long.parseLong(s.trim());}catch(Exception e){return -1;}}
    private double parseDouble(String s){try{return Double.parseDouble(s.trim().replace(',','.'));}catch(Exception e){return -1;}}
    private String n(long l){return l<0?"--":String.format(Locale.US,"%,d",l).replace(',','.');}
    private String r(double d){return d<0||Double.isNaN(d)||Double.isInfinite(d)?"--":String.format(Locale.US,"%.2f",d).replace('.',',');}
    private String fmtMetric(int i,double v){return i==3||i==4?r(v):n((long)v);}
    private void text(String s,int x,int y,int color){drawString(fontRendererObj,s,x,y,color);}
    private void center(String s,int x,int y,int color){drawCenteredString(fontRendererObj,s,x,y,color);}
    private void clipped(String s,int x,int y,int w,int color){text(fontRendererObj.trimStringToWidth(s,w),x,y,color);}
    private int pointerX,pointerY;
    private void btn(String s,int x,int y,int w,int h,boolean active){
        boolean hover=hit(pointerX,pointerY,x,y,w,h);
        drawRect(x,y,x+w,y+h,active?Theme.selected():hover?Theme.hover():Theme.tile());
        if(active)drawRect(x,y+h-2,x+w,y+h,Theme.accent());
        else if(hover)drawRect(x,y+h-1,x+w,y+h,Theme.accent());
        center(fontRendererObj.trimStringToWidth(s,w-4),x+w/2,y+(h-8)/2,active||hover?WHITE:GRAY);
    }
    private void tile(int x,int y,int w,int h){drawRect(x,y,x+w,y+h,Theme.tile());drawRect(x,y,x+w,y+1,Theme.line());}
    private void value(String label,String val,int x,int y,int w){tile(x,y,w,29);drawRect(x,y+3,x+2,y+26,Theme.accent());clipped(label,x+6,y+4,w-11,GRAY);clipped(val,x+6,y+16,w-11,WHITE);}
    private void progress(int x,int y,int w,double f){drawRect(x,y,x+w,y+5,LINE);if(f>=0)drawRect(x,y,x+(int)(w*Math.max(0,Math.min(1,f))),y+5,Theme.accent());}
    @Override public void drawScreen(int mx,int my,float partialTicks){scale=Math.max(.1f,Math.min(1f,Math.min((width-8f)/W,(height-8f)/H)));ox=Math.round((width/scale-W)/2f);oy=Math.round((height/scale-H)/2f);int x=(int)(mx/scale-ox),y=(int)(my/scale-oy);
        pointerX=x;pointerY=y;LINE=Theme.line();
        GlStateManager.pushMatrix();GlStateManager.scale(scale,scale,1);GlStateManager.translate(ox,oy,0);
        try{drawRect(-3,-3,W+3,H+3,0x66000000);drawRect(-1,-1,W+1,H+1,Theme.line());drawRect(0,0,W,H,Theme.background());drawGradientRect(0,0,W,20,Theme.header(),Theme.background());drawRect(0,0,W,1,Theme.accent());text("NickDebug",8,6,WHITE);btn("Sala",78,4,34,12,false);btn("Busca",116,4,40,12,false);btn("Blacklist",160,4,56,12,false);btn("Perfil",220,4,44,12,true);btn(Theme.name(),270,4,65,12,false);btn("Atualizar",W-92,4,64,12,false);drawRect(W-22,4,W-6,16,0xFF713A40);center("X",W-14,6,WHITE);
            for(int i=0;i<PAGES.length;i++)btn(PAGES[i],8+i*69,25,67,17,page==i);
            switch(page){case 0:summary(x,y);break;case 1:calculator();break;case 2:graph();break;case 3:goals();break;case 4:comparison(x,y);break;case 5:records();break;}
            if(first!=null)first.drawTextBox();if(second!=null)second.drawTextBox();
            drawRect(8,235,W-8,236,LINE);String status=selfMsg.length()>0?selfMsg:selfAt==0?"Perfil ainda n\u00e3o carregado":"Atualizado "+new SimpleDateFormat("HH:mm:ss").format(new Date(selfAt));if(history!=null&&history.error.length()>0)status=history.error;clipped(status,10,241,W-20,selfMsg.length()>0?GOLD:GRAY);
        }finally{GlStateManager.popMatrix();}
    }
    private void summary(int mx,int my){text(nick,12,51,Theme.accent());if(self==null){text("Carregando dados do perfil...",12,69,GRAY);if(mc.thePlayer!=null){tile(304,49,118,177);render(localPreview(),363,191,55,mx,my);btn(Theme.showCape()?"Capa: fixa":"Capa: oculta",309,207,108,15,false); }return;}
        clipped(self.rank+"  "+(self.clan.length()>0?"["+self.clan+"]":"")+"  "+Theme.account(self.type),12,63,284,GRAY);if(self.first>0)text("Desde "+new SimpleDateFormat("dd/MM/yyyy").format(new Date(self.first)),12,75,GRAY);clipped("Prox. nivel: "+n(ProfileData.nextLevelXp(self,xpTable))+" XP",147,75,149,GOLD);
        String[] labels={"Nivel","Vitorias","Partidas","FKDR","WLR","KDR","BBLR","Winstreak","Recorde WS","Finals","Camas","Derrotas"};String[] vals={n(self.level),n(self.wins),n(self.games),r(self.ratio(0)),r(self.ratio(1)),r(self.ratio(2)),r(self.ratio(3)),n(self.ws),n(self.maxWs),n(self.finals),n(self.beds),n(self.losses)};
        for(int i=0;i<labels.length;i++)value(labels[i],vals[i],10+(i%3)*96,89+(i/3)*31,92);
        clipped("Hoje: +"+n(self.dailyWins)+" vit.  |  +"+n(self.dailyXp)+" XP  |  +"+n(self.dailyLevel)+" nv",10,217,291,GREEN);
        long total=ProfileData.totalXp(self.xp,self.rawXp,self.level,xpTable);
        Long lo=xpTable==null?null:xpTable.get(self.level),hi=xpTable==null?null:xpTable.get(self.level+1);
        if(total>=0&&lo!=null&&hi!=null&&hi>lo)progress(10,228,284,(double)(total-lo)/(hi-lo));
        tile(304,49,118,178);center("Skin atual",363,55,GRAY);if(mc.thePlayer!=null)render(localPreview(),363,195,58,mx,my);btn(Theme.showCape()?"Capa: fixa":"Capa: oculta",309,207,108,15,false);
    }
    private void calculator(){for(int i=0;i<4;i++)btn(ProfileData.RATIOS[i],10+i*63,52,59,18,i==metric);if(self==null){text("Aguardando perfil...",10,82,GRAY);return;}long[] p=self.pair(metric);String[] a={"Final kills","Vitorias","Kills","Camas quebradas"},b={"Mortes finais","Derrotas","Mortes","Camas perdidas"};text(a[metric]+": "+n(p[0])+"   "+b[metric]+": "+n(p[1]),10,78,WHITE);text("Meta de "+ProfileData.RATIOS[metric],10,92,GRAY);text(b[metric]+" futuras",145,92,GRAY);double t=parseDouble(target);long e=parseLong(extra),need=ProfileData.required(p[0],p[1],t,e);if(t>100000||e>100000000L)need=-1;
        value("Atual",r(self.ratio(metric)),10,130,125);value(a[metric]+" necessarias",n(need),141,130,133);value("Projecao",need>=0&&p[1]+e>0?r((double)(p[0]+need)/(p[1]+e)):"--",280,130,142);
        if(need<0)text("Confira a meta e se h\u00e1 estat\u00edsticas suficientes.",10,173,GOLD);else if(p[1]+e==0)text("Informe ao menos uma perda para calcular a propor\u00e7\u00e3o.",10,173,GOLD);else text("A proje\u00e7\u00e3o considera apenas os resultados informados.",10,173,GRAY);
    }
    private void graph(){for(int i=0;i<4;i++)btn(ProfileData.RATIOS[i],10+i*63,52,59,18,i==graphMetric);btn("7d",270,52,48,18,graphDays==7);btn("30d",320,52,48,18,graphDays==30);btn("90d",370,52,48,18,graphDays==90);if(history==null)return;List<ProfileData.Sample> pts=new ArrayList<ProfileData.Sample>();long cutoff=System.currentTimeMillis()-graphDays*86400000L;double lo=Double.MAX_VALUE,hi=-1;for(ProfileData.Sample s:history.daily())if(s.time>=cutoff&&s.ratios[graphMetric]>=0){pts.add(s);lo=Math.min(lo,s.ratios[graphMetric]);hi=Math.max(hi,s.ratios[graphMetric]);}if(pts.isEmpty()){text("Ainda nao ha registros para esta metrica.",10,88,GRAY);return;}text("Atual: "+r(pts.get(pts.size()-1).ratios[graphMetric])+"  |  "+pts.size()+" dias observados",10,79,WHITE);if(hi-lo<.01){lo=Math.max(0,lo-.5);hi+=.5;}int left=50,top=99,right=412,bottom=205;for(int i=0;i<=4;i++){int yy=top+i*(bottom-top)/4;drawRect(left,yy,right,yy+1,LINE);text(r(hi-i*(hi-lo)/4),10,yy-3,GRAY);}int px=0,py=0;long firstTime=pts.get(0).time,lastTime=pts.get(pts.size()-1).time;for(int i=0;i<pts.size();i++){ProfileData.Sample s=pts.get(i);int xx=lastTime==firstTime?(left+right)/2:left+(int)((right-left)*(double)(s.time-firstTime)/(lastTime-firstTime));int yy=bottom-(int)((bottom-top)*(s.ratios[graphMetric]-lo)/(hi-lo));if(i>0)line(px,py,xx,yy);drawRect(xx-1,yy-1,xx+2,yy+2,Theme.accent());px=xx;py=yy;}text(ProfileData.day(firstTime),left,211,GRAY);String last=ProfileData.day(lastTime);text(last,right-fontRendererObj.getStringWidth(last),211,GRAY);if(pts.size()==1)text("Mais registros criarao a linha de evolucao.",10,223,GRAY);}
    private void line(int a,int b,int c,int d){int dx=Math.abs(c-a),sx=a<c?1:-1,dy=-Math.abs(d-b),sy=b<d?1:-1,err=dx+dy;while(true){drawRect(a,b,a+1,b+1,Theme.accent());if(a==c&&b==d)break;int e=2*err;if(e>=dy){err+=dy;a+=sx;}if(e<=dx){err+=dx;b+=sy;}}}
    private void goals(){if(history==null)return;btn("<",10,51,20,18,false);center(ProfileData.GOALS[goalIndex],132,56,WHITE);btn(">",235,51,20,18,false);btn("Salvar",116,76,60,16,false);text("0 desativa a meta.",188,80,GRAY);for(int i=0;i<6;i++){int x=10+(i%2)*207,y=100+(i/2)*43;tile(x,y,201,39);long g=history.goals[i],v=self==null?-1:self.goal(i);text(ProfileData.GOALS[i],x+5,y+4,WHITE);text(g==0?"Desativada":n(v)+" / "+n(g),x+5,y+15,GRAY);progress(x+5,y+29,191,g>0&&v>=0?(double)v/g:-1);if(g>0&&v>=g)text("OK",x+177,y+4,GREEN);}}
    private void records(){if(history==null)return;long ws=history.best(2);if(self!=null)ws=Math.max(ws,self.maxWs);value("Maior winstreak",n(ws),10,51,201);value("Recorde de vit\u00f3rias no dia",n(history.best(0)),217,51,205);value("Recorde de XP no dia",n(history.best(1)),10,84,201);value("Recorde de abates finais no dia",n(history.bestFinals()),217,84,205);value("Maior FKDR registrado",r(history.recordRatio(0)),10,117,201);value("Melhor taxa de vit\u00f3rias (10+ jogos)",r(history.bestWinRate())+(history.bestWinRate()>=0?"%":""),217,117,205);for(int i=1;i<4;i++)value("Maior "+ProfileData.RATIOS[i]+" observado",r(history.recordRatio(i)),10+(i-1)*138,150,134);text("Historico: "+history.daily().size()+" dias registrados.",10,190,GRAY);text("Os recordes locais come\u00e7am quando voc\u00ea usa o mod.",10,204,GRAY);text("Abates e taxa consideram as partidas registradas no dia.",10,217,GRAY);}
    private void comparison(int mx,int my){btn("Comparar",147,49,65,16,false);clipped(compareMsg.length()>0?compareMsg:"Digite o nick do outro jogador",219,53,201,GRAY);if(self==null||other==null){text("A comparacao aparece aqui apos carregar os dois perfis.",10,83,GRAY);return;}
        tile(8,71,416,14);center("\u00a7c\u00a7lBED \u00a7f\u00a7lWARS",216,74,WHITE);tile(8,88,105,16);tile(319,88,105,16);center(fontRendererObj.trimStringToWidth(self.name+(self.clan.length()>0?" ["+self.clan+"]":""),101),60,92,Theme.accent());center(fontRendererObj.trimStringToWidth(other.name+(other.clan.length()>0?" ["+other.clan+"]":""),101),371,92,Theme.accent());
        tile(8,106,105,102);tile(319,106,105,102);if(mc.thePlayer!=null)render(localPreview(),60,195,39,mx,my);center("Skin atual",60,199,GRAY);Preview p=preview(other);if(p!=null)render(p,371,195,39,mx,my);center(p==null?"Skin indispon\u00edvel":p.status,371,199,GRAY);
        String[] labels={"Nivel","Vitorias","Abates finais","WLR","FKDR","Camas"};int left=0,right=0,valid=0;
        for(int i=0;i<6;i++){double a=self.value(i),b=other.value(i);boolean known=a>=0&&b>=0;int cmp=known?Double.compare(i==3||i==4?Math.round(a*100):a,i==3||i==4?Math.round(b*100):b):0;if(known)valid++;if(cmp>0)left++;if(cmp<0)right++;int y=88+i*20;tile(117,y,80,18);tile(235,y,80,18);int ca=cmp>0?GREEN:cmp<0?RED:GRAY,cb=cmp<0?GREEN:cmp>0?RED:GRAY;center(labels[i],157,y+1,ca);center(fmtMetric(i,a),157,y+9,ca);center(labels[i],275,y+1,cb);center(fmtMetric(i,b),275,y+9,cb);}
        GlStateManager.pushMatrix();GlStateManager.translate(216,143,0);GlStateManager.scale(1.6f,1.6f,1);center("VS",0,0,RED);GlStateManager.popMatrix();tile(8,210,105,21);tile(319,210,105,21);center("Pontos: "+left,60,216,left>right?GREEN:left<right?RED:WHITE);center("Pontos: "+right,371,216,right>left?GREEN:right<left?RED:WHITE);center(valid+"/6 estat\u00edsticas comparadas",216,216,GRAY);
    }
    // GUI previews never inherit world lighting, potion effects, equipment or pose.
    private void render(net.minecraft.entity.EntityLivingBase entity,int x,int y,int size,int mx,int my){
        if(entity==null)return;
        if(entity instanceof Preview)((Preview)entity).settleCape();
        GlStateManager.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.defaultTexUnit);
        GlStateManager.enableTexture2D();GlStateManager.color(1,1,1,1);GlStateManager.enableDepth();
        try{GuiInventory.drawEntityOnScreen(x,y,size,Math.max(-40,Math.min(40,x-mx)),Math.max(-40,Math.min(40,y-55-my)),entity);}
        finally{GlStateManager.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit);GlStateManager.disableTexture2D();GlStateManager.setActiveTexture(net.minecraft.client.renderer.OpenGlHelper.defaultTexUnit);GlStateManager.enableTexture2D();GlStateManager.disableDepth();GlStateManager.color(1,1,1,1);}
    }
    private Preview localPreview(){
        if(mc.theWorld==null||mc.thePlayer==null)return null;
        ResourceLocation loc=mc.thePlayer.getLocationSkin();String model=mc.thePlayer.getSkinType();
        UUID id=mc.thePlayer.getGameProfile().getId();String key=id+"|"+loc+"|"+model;
        if(myPreview==null||myPreview.worldObj!=mc.theWorld||!key.equals(previewKey)){
            previewKey=key;myPreview=new Preview(new GameProfile(id,nick),loc,model,"Skin atual",true);
        }return myPreview;
    }
    // Texture downloads are isolated from the API/room worker, and uploaded on the client thread.
    private static final java.util.concurrent.ExecutorService SKIN_WORK=java.util.concurrent.Executors.newFixedThreadPool(2,new java.util.concurrent.ThreadFactory(){public Thread newThread(Runnable r){Thread t=new Thread(r,"nickdebug-skin");t.setDaemon(true);return t;}});
    private static final Map<String,SkinLoad> SKIN_CACHE=new HashMap<String,SkinLoad>();
    private static final class SkinLoad { ResourceLocation location; boolean busy; long retryAt; }
    private SkinLoad skinLoad(final String url){
        SkinLoad existing=SKIN_CACHE.get(url);if(existing==null){existing=new SkinLoad();SKIN_CACHE.put(url,existing);}final SkinLoad load=existing;
        if(load.location!=null&&mc.getTextureManager().getTexture(load.location)!=null)return load;
        load.location=null;if(load.busy||System.currentTimeMillis()<load.retryAt)return load;
        load.busy=true;
        SKIN_WORK.execute(new Runnable(){public void run(){
            try{
                final java.awt.image.BufferedImage image=downloadSkin(url);
                mc.addScheduledTask(new Runnable(){public void run(){
                    try{ResourceLocation location=new ResourceLocation("nickdebug","skins/"+url.substring(url.lastIndexOf('/')+1));
                        if(mc.getTextureManager().loadTexture(location,new net.minecraft.client.renderer.texture.DynamicTexture(image)))load.location=location;
                        else load.retryAt=System.currentTimeMillis()+60000L;
                    }catch(RuntimeException e){load.retryAt=System.currentTimeMillis()+60000L;}finally{load.busy=false;}
                }});
            }catch(Exception e){mc.addScheduledTask(new Runnable(){public void run(){load.retryAt=System.currentTimeMillis()+60000L;load.busy=false;}});}
        }});return load;
    }
    private static java.awt.image.BufferedImage downloadSkin(String url)throws IOException{
        if(!url.matches("https://textures\\.minecraft\\.net/texture/[a-fA-F0-9]{32,64}"))throw new IOException("URL de skin invalida");
        java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
        c.setConnectTimeout(5000);c.setReadTimeout(7000);c.setInstanceFollowRedirects(false);c.setRequestProperty("User-Agent","NickDebug/1.3");
        try{if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
            java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();java.io.InputStream in=c.getInputStream();
            try{byte[] buffer=new byte[4096];int count;while((count=in.read(buffer))!=-1){if(bytes.size()+count>262144)throw new IOException("Skin muito grande");bytes.write(buffer,0,count);}}finally{in.close();}
            java.awt.image.BufferedImage raw=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes.toByteArray()));
            if(raw==null||raw.getWidth()!=64||(raw.getHeight()!=32&&raw.getHeight()!=64))throw new IOException("Formato de skin invalido");
            java.awt.image.BufferedImage parsed=new ImageBufferDownload().parseUserSkin(raw);if(parsed==null)throw new IOException("Skin invalida");return parsed;
        }finally{c.disconnect();}
    }
    private Preview preview(ProfileData.Stats s){
        if(mc.theWorld==null)return null;
        String key=s.name+"|"+s.texture;ResourceLocation loc=null;String model=s.model;String status="Skin padrao";
        UUID id=UUID.nameUUIDFromBytes(("OfflinePlayer:"+s.name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if(mc.getNetHandler()!=null){NetworkPlayerInfo info=mc.getNetHandler().getPlayerInfo(s.name);if(info!=null){ResourceLocation tabSkin=info.getLocationSkin();if(tabSkin!=null&&!tabSkin.equals(DefaultPlayerSkin.getDefaultSkin(info.getGameProfile().getId()))){loc=tabSkin;model=info.getSkinType();status="Skin atual";}}}
        if(loc==null&&s.texture.length()>0){SkinLoad load=skinLoad(s.texture);if(load.location!=null){loc=load.location;status="Skin atual";}else status=load.busy?"Carregando...":"Skin indispon\u00edvel";}
        if(loc==null){loc=DefaultPlayerSkin.getDefaultSkin(id);model=DefaultPlayerSkin.getSkinType(id);}
        key+="|"+loc+"|"+model+"|"+status;
        if(key.equals(otherKey)&&otherPreview!=null&&otherPreview.worldObj==mc.theWorld)return otherPreview;
        otherKey=key;otherPreview=new Preview(new GameProfile(id,s.name),loc,model,status,false);return otherPreview;
    }
    private final class Preview extends EntityOtherPlayerMP {
        final ResourceLocation skin;final String model,status;final boolean local;
        Preview(GameProfile p,ResourceLocation skin,String model,String status,boolean local){super(mc.theWorld,p);this.skin=skin;this.model=model;this.status=status;this.local=local;}
        @Override public ResourceLocation getLocationSkin(){return skin;}
        @Override public String getSkinType(){return model;}
        @Override public int getBrightnessForRender(float partialTicks){return 0x00F000F0;}
        @Override public float getBrightness(float partialTicks){return 1.0F;}
        void settleCape(){
            prevChasingPosX=chasingPosX=prevPosX=lastTickPosX=posX;
            prevChasingPosY=chasingPosY=prevPosY=lastTickPosY=posY;
            prevChasingPosZ=chasingPosZ=prevPosZ=lastTickPosZ=posZ;
            prevCameraYaw=cameraYaw=0;prevCameraPitch=cameraPitch=0;
            prevDistanceWalkedModified=distanceWalkedModified=0;
            prevLimbSwingAmount=limbSwingAmount=limbSwing=0;
            motionX=motionY=motionZ=0;
        }
        @Override public boolean isWearing(net.minecraft.entity.player.EnumPlayerModelParts part){
            if(part==net.minecraft.entity.player.EnumPlayerModelParts.CAPE&&!Theme.showCape())return false;
            return !local||mc.thePlayer==null||mc.thePlayer.isWearing(part);
        }
        @Override public ResourceLocation getLocationCape(){return Theme.showCape()?super.getLocationCape():null;}
    }
}
