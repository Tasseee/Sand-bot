package de.perfectsandharvester;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class PshSettingsScreen extends Screen {
    private final Screen parent;
    private final PshConfig config;
    private final Runnable saveCallback;
    private final int page;

    public PshSettingsScreen(Screen parent,PshConfig config,Runnable saveCallback){this(parent,config,saveCallback,0);}
    private PshSettingsScreen(Screen parent,PshConfig config,Runnable saveCallback,int page){
        super(Text.translatable("screen.perfectsandharvester.title"));
        this.parent=parent;this.config=config;this.saveCallback=saveCallback;this.page=page;
    }
    @Override protected void init(){
        int center=width/2,top=Math.max(84,height/2-145),col=Math.min(210,(width-44)/2);
        int left=center-col-8,right=center+8,gap=28;
        if(page==0){
            addToggle("screen.perfectsandharvester.hugosmp",left,top,()->config.hugoSmpEnabled,v->config.hugoSmpEnabled=v);
            addToggle("screen.perfectsandharvester.auto_order",left,top+gap,()->config.autoOrderOnFullInventory,v->config.autoOrderOnFullInventory=v);
            addToggle("screen.perfectsandharvester.auto_rtp",left,top+gap*2,()->config.autoRtpEnabled,v->config.autoRtpEnabled=v);
            addToggle("screen.perfectsandharvester.auto_eat",left,top+gap*3,()->config.autoEat,v->config.autoEat=v);
            addToggle("screen.perfectsandharvester.smart_inventory",left,top+gap*4,()->config.smartInventoryEnabled,v->config.smartInventoryEnabled=v);
            addToggle("screen.perfectsandharvester.player_safety",left,top+gap*5,()->config.playerSafetyEnabled,v->config.playerSafetyEnabled=v);
            addToggle("screen.perfectsandharvester.player_auto_rtp",left,top+gap*6,()->config.playerAutoRtp,v->config.playerAutoRtp=v);
            addToggle("screen.perfectsandharvester.auto_pause_disconnect",left,top+gap*7,()->config.autoPauseOnDisconnect,v->config.autoPauseOnDisconnect=v);
            addToggle("screen.perfectsandharvester.pause_no_shovel",left,top+gap*8,()->config.pauseOnMissingShovel,v->config.pauseOnMissingShovel=v);
            addToggle("screen.perfectsandharvester.pathfinding",right,top,()->config.smartPathfindingEnabled,v->config.smartPathfindingEnabled=v);
            addToggle("screen.perfectsandharvester.anti_stuck",right,top+gap,()->config.antiStuckEnabled,v->config.antiStuckEnabled=v);
            addToggle("screen.perfectsandharvester.stats_hud",right,top+gap*2,()->config.statsHudEnabled,v->config.statsHudEnabled=v);
            addToggle("screen.perfectsandharvester.tool_manager",right,top+gap*3,()->config.autoToolManagement,v->config.autoToolManagement=v);
            addToggle("screen.perfectsandharvester.smart_notifications",right,top+gap*4,()->config.smartNotificationsEnabled,v->config.smartNotificationsEnabled=v);
            addToggle("screen.perfectsandharvester.performance_monitor",right,top+gap*5,()->config.performanceMonitorEnabled,v->config.performanceMonitorEnabled=v);
            addToggle("screen.perfectsandharvester.achievements",right,top+gap*6,()->config.achievementsEnabled,v->config.achievementsEnabled=v);
            addToggle("screen.perfectsandharvester.sand_brain",right,top+gap*7,()->config.sandBrainEnabled,v->config.sandBrainEnabled=v);
            addToggle("screen.perfectsandharvester.hud_inventory",right,top+gap*8,()->config.showInventoryHud,v->config.showInventoryHud=v);
        }else if(page==1){
            addSlider("screen.perfectsandharvester.sand_radius",left,top,col,4,64,config.sandSearchRadius,v->config.sandSearchRadius=v);
            addSlider("screen.perfectsandharvester.scan_interval",left,top+gap,col,1,200,config.scanIntervalTicks,v->config.scanIntervalTicks=v);
            addSlider("screen.perfectsandharvester.mining_range",left,top+gap*2,col,1,6,(int)Math.round(config.miningRange),v->config.miningRange=v);
            addSlider("screen.perfectsandharvester.safe_drop",left,top+gap*3,col,0,8,config.maxSafeDrop,v->config.maxSafeDrop=v);
            addSlider("screen.perfectsandharvester.player_radius",left,top+gap*4,col,4,48,config.playerDetectionRadius,v->config.playerDetectionRadius=v);
            addSlider("screen.perfectsandharvester.hud_x",left,top+gap*5,col,0,Math.max(0,width-155),config.hudX,v->config.hudX=v);
            addSlider("screen.perfectsandharvester.hud_y",left,top+gap*6,col,0,Math.max(0,height-165),config.hudY,v->config.hudY=v);
            addSlider("screen.perfectsandharvester.scan_budget",left,top+gap*7,col,100,5000,config.sandScanBlocksPerTick,v->config.sandScanBlocksPerTick=v);
            addSlider("screen.perfectsandharvester.item_candidates",left,top+gap*8,col,1,10,config.itemCandidateLimit,v->config.itemCandidateLimit=v);
            addSlider("screen.perfectsandharvester.item_radius",right,top,col,1,32,(int)Math.round(config.itemSearchRadius),v->config.itemSearchRadius=v);
            addSlider("screen.perfectsandharvester.food_level",right,top+gap,col,1,20,config.eatAtFoodLevel,v->config.eatAtFoodLevel=v);
            addSlider("screen.perfectsandharvester.hud_scale",right,top+gap*2,col,70,150,config.hudScalePercent,v->config.hudScalePercent=v);
            addSlider("screen.perfectsandharvester.route_candidates",right,top+gap*3,col,2,12,config.routeCandidateLimit,v->config.routeCandidateLimit=v);
            addSlider("screen.perfectsandharvester.cluster_radius",right,top+gap*4,col,1,10,config.sandClusterRadius,v->config.sandClusterRadius=v);
            addSlider("screen.perfectsandharvester.path_cache",right,top+gap*5,col,4,40,config.pathCacheTicks,v->config.pathCacheTicks=v);
            addSlider("screen.perfectsandharvester.sand_depth_below",right,top+gap*6,col,0,32,config.sandDepthBelow,v->config.sandDepthBelow=v);
            addSlider("screen.perfectsandharvester.sand_depth_above",right,top+gap*7,col,0,32,config.sandDepthAbove,v->config.sandDepthAbove=v);
            addSlider("screen.perfectsandharvester.path_nodes",right,top+gap*8,col,100,5000,config.pathfindingMaxNodes,v->config.pathfindingMaxNodes=v);
        }else if(page==2){
            addSlider("screen.perfectsandharvester.inventory_threshold",left,top,col,50,100,config.inventoryFullThresholdPercent,v->config.inventoryFullThresholdPercent=v);
            addSlider("screen.perfectsandharvester.shovel_reserve",left,top+gap,col,0,250,config.shovelDurabilityReserve,v->config.shovelDurabilityReserve=v);
            addSlider("screen.perfectsandharvester.shovel_threshold",left,top+gap*2,col,0,100,config.shovelDurabilityThreshold,v->config.shovelDurabilityThreshold=v);
            addSlider("screen.perfectsandharvester.order_timeout",left,top+gap*3,col,20,1200,config.orderMenuTimeoutTicks,v->config.orderMenuTimeoutTicks=v);
            addSlider("screen.perfectsandharvester.order_pages",left,top+gap*4,col,1,30,config.orderMaxPages,v->config.orderMaxPages=v);
            addSlider("screen.perfectsandharvester.order_delay",right,top,col,1,100,config.orderClickDelayTicks,v->config.orderClickDelayTicks=v);
            addSlider("screen.perfectsandharvester.order_menu_slots",right,top+gap,col,1,54,config.orderMenuSlots,v->config.orderMenuSlots=v);
            addSlider("screen.perfectsandharvester.order_next_slot",right,top+gap*2,col,0,53,config.orderNextPageSlot,v->config.orderNextPageSlot=v);
            addSlider("screen.perfectsandharvester.order_deliver_slot",right,top+gap*3,col,0,53,config.orderDeliverButtonSlot,v->config.orderDeliverButtonSlot=v);
            addSlider("screen.perfectsandharvester.order_confirm_slot",right,top+gap*4,col,0,53,config.orderConfirmButtonSlot,v->config.orderConfirmButtonSlot=v);
            TextFieldWidget command=new TextFieldWidget(textRenderer,left,top+gap*6,width-44,22,Text.translatable("screen.perfectsandharvester.order_command"));
            command.setMaxLength(64);command.setText(config.orderCommand==null?"order sand":config.orderCommand);
            command.setChangedListener(v->config.orderCommand=v);addDrawableChild(command);
        }else{
            addToggle("screen.perfectsandharvester.sprint",left,top,()->config.sprintEnabled,v->config.sprintEnabled=v);
            addToggle("screen.perfectsandharvester.water_mlg",left,top+gap,()->config.autoWaterMlg,v->config.autoWaterMlg=v);
            addToggle("screen.perfectsandharvester.dimension_check",left,top+gap*2,()->config.dimensionCheck,v->config.dimensionCheck=v);
            addToggle("screen.perfectsandharvester.falling_check",left,top+gap*3,()->config.fallingBlockCheck,v->config.fallingBlockCheck=v);
            addToggle("screen.perfectsandharvester.chat_pause",left,top+gap*4,()->config.chatPause,v->config.chatPause=v);
            addToggle("screen.perfectsandharvester.clear_foliage",left,top+gap*5,()->config.clearFoliageEnabled,v->config.clearFoliageEnabled=v);
            addToggle("screen.perfectsandharvester.sound_feedback",left,top+gap*6,()->config.soundFeedback,v->config.soundFeedback=v);
            addSlider("screen.perfectsandharvester.mob_radius",right,top,col,1,20,(int)Math.round(config.dangerMobRadius),v->config.dangerMobRadius=v);
            addSlider("screen.perfectsandharvester.creeper_range",right,top+gap,col,1,20,(int)Math.round(config.creeperRange),v->config.creeperRange=v);
            addSlider("screen.perfectsandharvester.tnt_range",right,top+gap*2,col,1,24,(int)Math.round(config.tntDangerRange),v->config.tntDangerRange=v);
            addSlider("screen.perfectsandharvester.sprint_food",right,top+gap*3,col,0,20,config.sprintFoodThreshold,v->config.sprintFoodThreshold=v);
            addSlider("screen.perfectsandharvester.pause_input",right,top+gap*4,col,0,1200,config.pauseOnInputTicks,v->config.pauseOnInputTicks=v);
            addSlider("screen.perfectsandharvester.mlg_distance",right,top+gap*5,col,1,20,(int)Math.round(config.mlgMinFallDistance),v->config.mlgMinFallDistance=v);
        }

        int bw=Math.max(58,Math.min(100,(width-48)/4)),total=bw*4+24,start=center-total/2;
        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.perfectsandharvester.back"),b->changePage(page==0?3:page-1))
                .dimensions(start,height-34,bw,20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.perfectsandharvester.next"),b->changePage((page+1)%4))
                .dimensions(start+bw+8,height-34,bw,20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.perfectsandharvester.profiles"),
                b->{if(client!=null)client.setScreen(new PshProfilesScreen(this,config,saveCallback));})
                .dimensions(start+(bw+8)*2,height-34,bw,20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.perfectsandharvester.done"),b->close())
                .dimensions(start+(bw+8)*3,height-34,bw,20).build());
    }
    private void changePage(int next){saveCallback.run();if(client!=null)client.setScreen(new PshSettingsScreen(parent,config,saveCallback,next));}
    private void addToggle(String key,int x,int y,BooleanSupplier getter,Consumer<Boolean> setter){
        ButtonWidget w=ButtonWidget.builder(toggleLabel(key,getter.getAsBoolean()),b->{
            boolean n=!getter.getAsBoolean();setter.accept(n);b.setMessage(toggleLabel(key,n));saveCallback.run();
        }).dimensions(x,y,Math.min(210,(width-44)/2),22).build();addDrawableChild(w);
    }
    private Text toggleLabel(String key,boolean enabled){return Text.translatable(key).append(Text.literal(enabled?": ON":": OFF"));}
    private void addSlider(String key,int x,int y,int w,int min,int max,int value,IntConsumer changed){
        addDrawableChild(new ConfigSlider(x,y,w,20,Text.translatable(key).getString(),min,max,value,changed));
    }
    @Override public void render(DrawContext c,int mx,int my,float dt){
        super.render(c,mx,my,dt);c.drawCenteredTextWithShadow(textRenderer,title,width/2,22,0xFFFFFF);
        String key=switch(page){case 0->"screen.perfectsandharvester.features";case 1->"screen.perfectsandharvester.tuning";
            case 2->"screen.perfectsandharvester.inventory_order";default->"screen.perfectsandharvester.safety";};
        c.drawCenteredTextWithShadow(textRenderer,Text.translatable(key),width/2,43,0xA0A0A0);
        c.drawCenteredTextWithShadow(textRenderer,Text.translatable("screen.perfectsandharvester.shortcuts"),width/2,61,0xFFE9C46A);
        if(page==2)c.drawCenteredTextWithShadow(textRenderer,Text.translatable("screen.perfectsandharvester.order_command_hint"),
                width/2,Math.max(84,height/2-145)+28*6-13,0xFFB8BEC9);
    }
    @Override public void close(){saveCallback.run();if(client!=null)client.setScreen(parent);}
    @Override public boolean shouldPause(){return false;}
    private static final class ConfigSlider extends SliderWidget{
        private final String label;private final int min,max;private final IntConsumer changed;
        private ConfigSlider(int x,int y,int w,int h,String label,int min,int max,int initial,IntConsumer changed){
            super(x,y,w,h,Text.empty(),max==min?0.0:(double)(initial-min)/(max-min));
            this.label=label;this.min=min;this.max=max;this.changed=changed;updateMessage();
        }
        private int current(){return(int)Math.round(min+value*(max-min));}
        @Override protected void updateMessage(){setMessage(Text.literal(label+": "+current()));}
        @Override protected void applyValue(){changed.accept(current());}
    }
}
