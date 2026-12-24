package de.perfectsandharvester;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import java.util.Locale;

public final class PshStatsScreen extends Screen {
    private final Screen parent;
    private final long totalSand,totalRtp,totalItems,sessionSand,sessionRtp,sessionItems,elapsedSeconds;
    private final long averageScanNanos,scanCount,averageBreakIntervalMillis;
    private final long[] rateHistory;
    private final int achievementTier;
    private final boolean performanceEnabled;

    public PshStatsScreen(Screen parent,long totalSand,long totalRtp,long totalItems,
            long sessionSand,long sessionRtp,long sessionItems,long elapsedSeconds,
            long averageScanNanos,long scanCount,long averageBreakIntervalMillis,long[] rateHistory,
            int achievementTier,boolean performanceEnabled) {
        super(Text.translatable("screen.perfectsandharvester.dashboard"));
        this.parent=parent;this.totalSand=totalSand;this.totalRtp=totalRtp;this.totalItems=totalItems;
        this.sessionSand=sessionSand;this.sessionRtp=sessionRtp;this.sessionItems=sessionItems;
        this.elapsedSeconds=elapsedSeconds;this.averageScanNanos=averageScanNanos;this.scanCount=scanCount;
        this.averageBreakIntervalMillis=averageBreakIntervalMillis;
        this.rateHistory=rateHistory==null?new long[0]:rateHistory.clone();
        this.achievementTier=achievementTier;this.performanceEnabled=performanceEnabled;
    }
    @Override protected void init(){
        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.perfectsandharvester.done"),b->close())
                .dimensions(width/2-50,height-34,100,20).build());
    }
    @Override public void render(DrawContext c,int mx,int my,float dt){
        super.render(c,mx,my,dt);
        int panelWidth=Math.min(360,width-24),panelHeight=Math.min(360,height-110);
        int left=(width-panelWidth)/2,top=Math.max(48,(height-panelHeight)/2-8);
        c.fill(left,top,left+panelWidth,top+panelHeight,0xE6161C28);
        c.fill(left,top,left+panelWidth,top+2,0xFFE9C46A);
        c.drawCenteredTextWithShadow(textRenderer,title,width/2,20,0xFFE9C46A);
        c.drawCenteredTextWithShadow(textRenderer,Text.translatable("screen.perfectsandharvester.dashboard_subtitle"),width/2,38,0xFFD0D5DF);
        int x=left+18,y=top+14;
        section(c,x,y,"SESSION");
        line(c,x,y+19,"Sand abgebaut",grouped(sessionSand),0xFFE9C46A);
        line(c,x,y+36,"Items gesammelt",grouped(sessionItems),0xFF4FD6C4);
        line(c,x,y+53,"RTPs",grouped(sessionRtp),0xFFA99BFF);
        line(c,x,y+70,"Laufzeit",duration(elapsedSeconds),0xFFF4F1E8);
        section(c,x,y+94,"GESAMT");
        line(c,x,y+113,"Sand insgesamt",grouped(totalSand),0xFFE9C46A);
        line(c,x,y+130,"Items insgesamt",grouped(totalItems),0xFF4FD6C4);
        line(c,x,y+147,"RTPs insgesamt",grouped(totalRtp),0xFFA99BFF);
        section(c,x,y+174,"SYSTEM");
        String scan=performanceEnabled?String.format(Locale.ROOT,"%.2f ms (%d Scans)",averageScanNanos/1_000_000.0,scanCount):"Aus";
        line(c,x,y+193,"Ø Sand-Scan",scan,0xFF85C8FF);
        line(c,x,y+210,"Ø Abbauintervall",averageBreakIntervalMillis+" ms",0xFF4FD6C4);
        line(c,x,y+227,"Achievements",achievementTier+" / 6",0xFFE9C46A);
        int barX=x,barY=y+247,barW=panelWidth-36;
        c.fill(barX,barY,barX+barW,barY+6,0x553F4654);
        c.fill(barX,barY,barX+Math.round(barW*(achievementTier/6.0f)),barY+6,0xFFE9C46A);
        section(c,x,y+264,"SAND PRO MINUTE · LETZTE 12 MINUTEN");
        drawRateHistory(c,x,y+285,barW,42);
    }
    private void drawRateHistory(DrawContext c,int x,int top,int width,int height){
        c.fill(x,top,x+width,top+height,0x222F3442);
        c.fill(x,top+height-1,x+width,top+height,0x558F98A8);
        long max=1;for(long v:rateHistory)max=Math.max(max,v);
        int count=Math.max(1,rateHistory.length),gap=3,barWidth=Math.max(2,(width-gap*(count-1))/count);
        for(int i=0;i<rateHistory.length;i++){
            int h=Math.max(1,(int)Math.round(rateHistory[i]/(double)max*(height-5))),bx=x+i*(barWidth+gap);
            c.fill(bx,top+height-1-h,bx+barWidth,top+height-1,0xFFE9C46A);
        }
    }
    private void section(DrawContext c,int x,int y,String label){c.drawTextWithShadow(textRenderer,label,x,y,0xFF8F98A8);}
    private void line(DrawContext c,int x,int y,String label,String value,int color){
        c.drawText(textRenderer,label,x,y,0xFFF4F1E8,false);
        c.drawText(textRenderer,value,x+Math.min(190,width/2-20),y,color,true);
    }
    private static String grouped(long v){return String.format(Locale.GERMANY,"%,d",v);}
    private static String duration(long s){return String.format(Locale.ROOT,"%02d:%02d:%02d",s/3600,s/60%60,s%60);}
    @Override public void close(){if(client!=null)client.setScreen(parent);}
    @Override public boolean shouldPause(){return false;}
}
