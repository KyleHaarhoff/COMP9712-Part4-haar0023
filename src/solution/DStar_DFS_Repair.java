package solution;

import util.ConfigurationInfo;

import java.util.Properties;

public class DStar_DFS_Repair extends MyDisasterResponder{
    public DStar_DFS_Repair(){}
    protected void setup(){
        //Modify Disaster Responder Behaviour
        Properties cfg = ConfigurationInfo.loadConfig(this.configFile);
        solution = "D_star_single_landmark";
        useDStar = true;
        useDFS = true;
        zLandmarks = 1;


        //Setup Write to CSVs for tracking
        csvIdentifier = "DStar_DFS_Repair_Map-"+ ConfigurationInfo.getMapFile(this.configFile)
                +"-ROAD_DAMAGE-"+cfg.getProperty("ROAD_DAMAGE", "0")
                + "-LOCATION_DAMAGE-"+cfg.getProperty("LOCATION_DAMAGE", "0")+
                "-RESCUE_DURATION-"+cfg.getProperty("RESCUE_DURATION", "0");
        super.setup();
    }

}

