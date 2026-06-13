package solution;

import util.ConfigurationInfo;

import java.util.Properties;

public class DStarLandmarksResponder extends MyDisasterResponder{
    public DStarLandmarksResponder(){}
    protected void setup(){
        //Modify Disaster Responder Behaviour
        Properties cfg = ConfigurationInfo.loadConfig(this.configFile);
        solution = "D_star_multiple_landmark";
        useDStar = true;
        zLandmarks = 5;


        //Setup Write to CSVs for tracking
        csvIdentifier = "D_star_multiple_landmark_Map-"+ ConfigurationInfo.getMapFile(this.configFile)
                +"-ROAD_DAMAGE-"+cfg.getProperty("ROAD_DAMAGE", "0")
                + "-LOCATION_DAMAGE-"+cfg.getProperty("LOCATION_DAMAGE", "0")+
                "-RESCUE_DURATION-"+cfg.getProperty("RESCUE_DURATION", "0");
        super.setup();
    }

}