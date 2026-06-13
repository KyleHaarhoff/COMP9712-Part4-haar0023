package solution;

import util.ConfigurationInfo;

import java.util.Properties;

public class DStarLandmarks_DFS_Repair_Responder extends MyDisasterResponder{
    public DStarLandmarks_DFS_Repair_Responder(){}
    protected void setup(){
        //Modify Disaster Responder Behaviour
        Properties cfg = ConfigurationInfo.loadConfig(this.configFile);
        solution = "DStarLandmarks_DFS_Repair_Responder";
        useDStar = true;
        zLandmarks = 5;


        //Setup Write to CSVs for tracking
        csvIdentifier = "DStarLandmarks_DFS_Repair_Responder_Map-"+ ConfigurationInfo.getMapFile(this.configFile)
                +"-ROAD_DAMAGE-"+cfg.getProperty("ROAD_DAMAGE", "0")
                + "-LOCATION_DAMAGE-"+cfg.getProperty("LOCATION_DAMAGE", "0")+
                "-RESCUE_DURATION-"+cfg.getProperty("RESCUE_DURATION", "0");
        super.setup();
    }

}