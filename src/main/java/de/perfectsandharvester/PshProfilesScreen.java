package de.perfectsandharvester;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class PshProfilesScreen extends Screen {
    private final Screen parent;private final PshConfig config;private final Runnable saveCallback;
    public PshProfilesScreen(Screen parent,PshConfig config,Runnable saveCallback){
        super(Text.translatable("screen.perfectsandharvester.profile_manager"));
        this.parent=parent;this.config=config;this.saveCallback=saveCallback;
    }
    @Override protected void init(){
        int w=Math.min(340,width-24),left=(width-w)/2,top=Math.max(72,height/2-128);
        addPreset(left,top,w,"balanced","screen.perfectsandharvester.profile_balanced");
        addPreset(left,top+27,w,"quick","screen.perfectsandharvester.profile_quick");
        addPreset(left,top+54,w,"careful","screen.perfectsandharvester.profile_careful");
        addPreset(left,top+81,w,"hugosmp","screen.perfectsandharvester.profile_hugosmp");
        int half=(w-8)/2;
        for(int slot=1;slot<=3;slot++){
            final int selected=slot;int y=top+119+(slot-1)*28;
            addDrawableChild(ButtonWidget.builder(Text.translatable("screen.perfectsandharvester.profile_load",selected),b->{
                if(PshProfiles.loadSlot(config,selected)){saveCallback.run();if(client!=null)client.setScreen(parent);}
                else if(client!=null&&client.player!=null)client.player.sendMessage(Text.translatable("screen.perfectsandharvester.profile_missing",selected),false);
            }).dimensions(left,y,half,22).build());
            addDrawableChild(ButtonWidget.builder(Text.translatable("screen.perfectsandharvester.profile_save",selected),b->{
                boolean ok=PshProfiles.saveSlot(config,selected);if(ok)saveCallback.run();
                if(client!=null&&client.player!=null)client.player.sendMessage(Text.translatable(ok?"screen.perfectsandharvester.profile_saved":"screen.perfectsandharvester.profile_error",selected),false);
            }).dimensions(left+half+8,y,half,22).build());
        }
        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.perfectsandharvester.done"),b->close())
                .dimensions(width/2-50,height-34,100,20).build());
    }
    private void addPreset(int x,int y,int w,String id,String label){
        addDrawableChild(ButtonWidget.builder(Text.translatable(label),b->{
            PshProfiles.applyPreset(config,id);saveCallback.run();if(client!=null)client.setScreen(parent);
        }).dimensions(x,y,w,22).build());
    }
    @Override public void render(DrawContext c,int mx,int my,float dt){
        super.render(c,mx,my,dt);
        c.drawCenteredTextWithShadow(textRenderer,title,width/2,22,0xFFE9C46A);
        c.drawCenteredTextWithShadow(textRenderer,Text.translatable("screen.perfectsandharvester.profile_hint"),width/2,43,0xFFD0D5DF);
    }
    @Override public void close(){saveCallback.run();if(client!=null)client.setScreen(parent);}
    @Override public boolean shouldPause(){return false;}
}
