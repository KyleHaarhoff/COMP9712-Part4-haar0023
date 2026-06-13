package solution;

import sim.Message;
import util.ConfigurationInfo;

import java.io.File;
import java.io.FileWriter;
import java.util.*;
import java.util.concurrent.*;

/*
We will have this class function as our orchestrator
 */

public class MyDisasterResponder extends DisasterResponder {
    GraphManager gm;
    Drone [] drones;
    BlockingQueue<Drone> availableDrones = new LinkedBlockingQueue<>();
    BlockingQueue<Message> failoverRequest = new LinkedBlockingQueue<>();

    // Bounded executor for drones
    //ExecutorService droneQueueChecker;
    ExecutorService droneExecutor;

    //parameters to modify behaviour
    String solution = "D_star_single_landmark";
    boolean useDStar = true;
    boolean useDFS = false;
    int zLandmarks = 1;
    String csvIdentifier = "";

    //Tracking for statistics
    int totalAvailableRescues = 0;
    int totalCompletedRescues = 0;

    int totalDestroyedVehicles = 0;





    @Override
    protected void handle(Message s) {

        List<String> list = new ArrayList<>(Arrays.asList(s.toString().split("\\s*\\|\\s*")));

        switch (list.get(0)){
            case "RESCUE":
                //get the next drone
                try {
                    //Tracking
                    totalAvailableRescues+= Integer.parseInt(list.get(4));

                    Drone currDrone = availableDrones.poll();
                    //need to handle case of no drone availability
                    if (currDrone == null) {
                        failoverRequest.put(s);
                    }
                    else
                    {
                        //send it a message for the next rescue
                        String dstID = list.get(2);
                        currDrone.inMessageQueue.put(new Message("RESCUE|" + dstID));
                    }
                }catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                catch (Exception e){
                    System.out.println("handle rescue");
                    System.out.println(e.getMessage());
                }

                break;
            case "ROAD":
                //ROAD|FROM|location|TO|location|STATUS|status
                try {
                    if (list.get(6).equals("BLOCKED")) {
                        //update the graph
                        String message = "BADADJ|" + list.get(2) + "|" +list.get(4);
                        Message m = new Message(message);
                        gm.inMessageQueue.put(m);
                        /*
                        for (Drone drone: drones){
                            drone.inMessageQueue.put(m);
                        }

                         */
                    }
                }catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                catch (Exception e){
                    System.out.println("handle road");
                    System.out.println(e.getMessage());
                }
                break;
            case "LOCATION":
                //LOCATION|location|COLLAPSED
                try {
                    if (list.get(2).equals("COLLAPSED")) {
                        //update the graph
                        String message = "BADVERT|" + list.get(1);
                        Message m = new Message(message);
                        gm.inMessageQueue.put(m);

                        for (Drone drone: drones){
                            drone.inMessageQueue.put(m);
                        }

                    }
                }catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                catch (Exception e){
                    System.out.println("handle location");
                    System.out.println(e.getMessage());
                }

                break;
            case "VEHICLE":
                //VEHICLE|vehicleNo|RETURNED|RESCUED|noOfPeople

                //Check if it is because of a block
                if (list.get(2).equals("HALTED"))
                {
                    try {
                        drones[Integer.parseInt(list.get(1))].inMessageQueue.put(new Message("HALTED|"+list.get(4)));

                    }catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    catch (Exception e){
                        System.out.println("handle vehicle");
                        System.out.println(e.getMessage());
                    }
                }
                //Check if we have dropped off a rescue
                else if (list.get(2).equals("RETURNED")) {

                    //Tracking
                    totalCompletedRescues+= Integer.parseInt(list.get(4));

                    //re add drone to available
                    try {
                        //check for penging rescues
                        Message m = failoverRequest.poll();
                        if(m!=null) {
                            List<String> rescueList = new ArrayList<>(Arrays.asList(m.toString().split("\\s*\\|\\s*")));
                            String dstID = rescueList.get(2);
                            drones[Integer.parseInt(list.get(1))].inMessageQueue.put(new Message("RESCUE|" + dstID));
                        }
                        else
                            availableDrones.put(drones[Integer.parseInt(list.get(1))]);
                    }catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    catch (Exception e){
                        System.out.println("handle returned");
                        System.out.println(e.getMessage());
                    }
                }
                else if (list.get(2).equals("ARRIVED")){
                    //VEHICLE|1|ARRIVED|LOCATION|46
                    try {
                        break;
                        //drones[Integer.parseInt(list.get(1))].inMessageQueue.put(new Message("ARRIVED|" + list.get(4)));

                    }
                    catch (Exception e){
                        System.out.println("handle arrived");
                        System.out.println(e.getMessage());
                    }
            }
                else if(list.get(2).equals("DESTROYED"))
                    totalDestroyedVehicles+=1;
                break;
            case "WAYPOINT_INVALID":
                try {
                    //We won't get another update about this vert so we must first forward it to the GM

                    String message = "BADADJ|" + list.get(4) + "|" +list.get(6);
                    Message m = new Message(message);
                    gm.inMessageQueue.put(m);

                    drones[Integer.parseInt(list.get(2))].inMessageQueue.put(new Message("WAYPOINT_INVALID|"+list.get(4)));

                }catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                catch (Exception e){
                    System.out.println("handle vehicle");
                    System.out.println(e.getMessage());
                }
                break;
        }

    }

    @Override
    protected void setup() {
        try {
            //Create the Graph Manager
            gm = new GraphManager(this.configFile, this, ConfigurationInfo.NUMBER_OF_VEHICLES, zLandmarks);
            //Create the drones
            drones = new Drone[ConfigurationInfo.NUMBER_OF_VEHICLES];
            //executor
            droneExecutor = Executors.newFixedThreadPool(ConfigurationInfo.NUMBER_OF_VEHICLES);
            for (int i =0; i <ConfigurationInfo.NUMBER_OF_VEHICLES; i++) {
                drones[i] = new Drone(i, this.gm, this);
                availableDrones.put(drones[i]);
                droneExecutor.submit(drones[i]::operate);
                //ensure that each from will be checked by allocated threads
            }

        }catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        catch (Exception e){
            System.out.println("responder setup");
            System.out.println(e.getMessage());
        }
    }

    public void shutdown() {
        super.shutdown();
        //stop drones
        droneExecutor.shutdownNow();
        //droneQueueChecker.shutdownNow();
        //stop graph manager
        gm.executor.shutdownNow();
        gm.g.executor.shutdownNow();


        //Save Responder Metrics
        File file = new File("ResponderMetrics.csv");
        boolean exists = file.exists();

        try (FileWriter writer = new FileWriter(file, true)) {
            if (!exists) {
                writer.write("identifier,rescued,available,destroyed,total\n");
            }

            writer.write(csvIdentifier+ ","+totalCompletedRescues+","+totalAvailableRescues+","+
                    totalDestroyedVehicles+","+ConfigurationInfo.NUMBER_OF_VEHICLES+"\n");
        }
        catch (Exception ignore){

        }
        //Save Drone Metrics
        file = new File("DroneMetrics.csv");
        exists = file.exists();
        try (FileWriter writer = new FileWriter(file, true)) {
            if (!exists) {
                writer.write("identifier,turnaroundTime,verticesInPath,totalRequests\n");
            }

            double averagePathingTime = 0;
            double averageVerticesInPaths = 0;
            int totalRequests = 0;
            for (Drone d: drones){
                if (d.total_path_requests == 0)
                    continue;
                averagePathingTime+= (double) d.totalPathingTimeNanos /d.total_path_requests;
                averageVerticesInPaths= (double) d.totalVerticesInPaths /d.total_path_requests;
                totalRequests+=d.total_path_requests;
            }


            writer.write(csvIdentifier+ ","+averagePathingTime+","+averageVerticesInPaths+","+totalRequests+"\n");
        }
        catch (Exception ignore){

        }

        if (useDStar){
            //Save metrics for repairs
            file = new File("repairMetrics.csv");
            exists = file.exists();
            try (FileWriter writer = new FileWriter(file, true)) {
                if (!exists) {
                    writer.write("identifier,numAffectedNodes\n");
                }

                int affectedNodes = gm.g.repairCounter.get();
                writer.write(csvIdentifier+ ","+affectedNodes+"\n");
            }
            catch (Exception ignore){

            }
        }
    }
}
