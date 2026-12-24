package de.perfectsandharvester;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class PshProfiles {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private static final String DIRECTORY="perfectsandharvester-profiles";
    private PshProfiles(){}
    public static boolean saveSlot(PshConfig config,int slot){
        if(slot<1||slot>3||config==null)return false;
        try{
            Path path=profilePath(slot);Files.createDirectories(path.getParent());
            Path temp=path.resolveSibling(path.getFileName()+".tmp");Files.writeString(temp,GSON.toJson(config));
            try{Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(Exception unsupported){Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}
            return true;
        }catch(Exception ignored){return false;}
    }
    public static boolean loadSlot(PshConfig target,int slot){
        if(slot<1||slot>3||target==null)return false;
        try{
            Path path=profilePath(slot);if(!Files.isRegularFile(path))return false;
            PshConfig loaded=GSON.fromJson(Files.readString(path),PshConfig.class);
            if(loaded==null)return false;target.copyFrom(loaded);return true;
        }catch(Exception ignored){return false;}
    }
    public static void applyPreset(PshConfig c,String preset){
        if(c==null)return;
        switch(preset){
            case "quick"->{c.scanIntervalTicks=6;c.sandScanBlocksPerTick=2200;c.routeCandidateLimit=10;c.sandClusterRadius=5;c.pathCacheTicks=8;c.pathfindingMaxNodes=2200;c.maxSafeDrop=2;}
            case "careful"->{c.scanIntervalTicks=12;c.sandScanBlocksPerTick=900;c.routeCandidateLimit=5;c.maxSafeDrop=1;c.playerSafetyEnabled=true;c.playerAutoRtp=false;c.dangerMobRadius=8.0;c.pathfindingMaxNodes=2400;c.pauseOnMissingShovel=true;}
            case "hugosmp"->{c.hugoSmpEnabled=true;c.autoOrderOnFullInventory=true;c.orderCommand="order sand";c.orderMenuTimeoutTicks=200;c.orderClickDelayTicks=10;c.inventoryFullThresholdPercent=100;}
            default->{c.scanIntervalTicks=10;c.sandScanBlocksPerTick=1200;c.routeCandidateLimit=6;c.sandClusterRadius=4;c.pathCacheTicks=12;c.pathfindingMaxNodes=1800;c.maxSafeDrop=2;c.playerSafetyEnabled=true;c.pauseOnMissingShovel=true;}
        }
        c.sanitize();
    }
    private static Path profilePath(int slot){
        return FabricLoader.getInstance().getConfigDir().resolve(DIRECTORY).resolve("profile-"+slot+".json");
    }
}
