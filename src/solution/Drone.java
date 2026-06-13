package solution;

import sim.Message;
import util.ConfigurationInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

public class Drone {
    ArrayList<String> currPath = new ArrayList<>();
    protected BlockingQueue<Message> inMessageQueue;
    protected BlockingQueue<ArrayList<String>> pathReturnQueue;
    AtomicBoolean running = new AtomicBoolean(false);
    int droneNum = -1;
    String currVert;
    String baseVert;
    String currDest;

    //Tracking Statistics
    int total_path_requests = 0;

    long totalPathingTimeNanos = 0;
    int totalVerticesInPaths = 0;



    MyDisasterResponder orchestrator;
    GraphManager gm;
    Drone(int droneNum, GraphManager gm, MyDisasterResponder orchestrator){
        this.droneNum = droneNum;
        this.inMessageQueue = new LinkedBlockingQueue<Message>();
        pathReturnQueue = gm.getDroneQueue(droneNum);
        this.orchestrator = orchestrator;
        this.gm = gm;

        baseVert = ConfigurationInfo.getOrigin(orchestrator.configFile);
        currVert = baseVert;
        currDest = baseVert;
    }
    Runnable operate() {
        if (running.get())
            return null;
        running.set(true);
        while (true) {
            try {

                Message m = inMessageQueue.take();
                if (m == Message.SHUTDOWN) {
                    shutdown();
                    break;
                }
                List<String> list = new ArrayList<>(Arrays.asList(m.toString().split("\\s*\\|\\s*")));

                /*
                Orchestrator will format as;
                 RESCUE|LOC
                 BADVERT|LOC
                 BADADJ|src|dst
                 HALTED|dst
                 */
                String pathReq = "";
                StringBuilder msg;
                long startTime;
                long endTime;

                switch (list.get(0)) {
                    case "RESCUE":
                        currVert = baseVert;
                        currDest = list.get(1);
                        //request a path from the gm
                        pathReq = "PATH|"+currVert+"|"+currDest+"|"+Integer.toString(droneNum);
                        startTime = System.nanoTime();

                        gm.inMessageQueue.put(new Message(pathReq));
                        //issue the path request
                        currPath = pathReturnQueue.take();
                        //Need to handle possibility of a path being impossible
                        if (currPath.isEmpty()) {
                            orchestrator.availableDrones.put(this);
                            break;
                        }

                        //Tracking
                        endTime = System.nanoTime();
                        total_path_requests+=1;
                        totalPathingTimeNanos+= (endTime-startTime);
                        totalVerticesInPaths+=currPath.size();

                        //issue a path command
                        msg = new StringBuilder();
                        msg.append("PATH|VEHICLE|").append(droneNum).append("|WAYPOINTS|");
                        for (String s : currPath) {
                            msg.append(s).append(",");
                        }
                        msg.deleteCharAt(msg.length()-1);
                        orchestrator.outMessageQueue.put(new Message(msg.toString()));
                        break;
                    case "BADVERT":
                        String affected = list.get(1);
                        for (String v: currPath)
                        {
                            if (v.equals(affected)){
                                //Send halt
                                String message = "HALT|VEHICLE|"+Integer.toString(droneNum);
                                orchestrator.outMessageQueue.put(new Message(message));
                                pathReq = "PATH|"+currVert+"|"+currDest+"|"+Integer.toString(droneNum);
                                startTime = System.nanoTime();
                                gm.inMessageQueue.put(new Message(pathReq));
                                //issue the path request
                                currPath = pathReturnQueue.take();
                                //Need to handle possibility of a path being impossible
                                if (currPath.isEmpty()) {
                                    orchestrator.availableDrones.put(this);
                                    break;
                                }
                                //Tracking
                                endTime = System.nanoTime();
                                total_path_requests+=1;
                                totalPathingTimeNanos+= (endTime-startTime);
                                totalVerticesInPaths+=currPath.size();
                                //issue a path command
                                msg = new StringBuilder();
                                msg.append("PATH|VEHICLE|").append(droneNum).append("|WAYPOINTS|");
                                for (String s : currPath) {
                                    msg.append(s).append(",");
                                }
                                msg.deleteCharAt(msg.length()-1);
                                System.out.println("here");
                                System.out.println(msg);
                                orchestrator.outMessageQueue.put(new Message(msg.toString()));
                                break;
                            }
                            //repath

                        }
                        break;
                    case "BADADJ":
                        String src = list.get(1);
                        String dst = list.get(2);
                        for (int i = 0; i<currPath.size()-1;i++)
                        {
                            if (currPath.get(i).equals(src)){
                                if(currPath.get(i+1).equals(dst)) {
                                    //Send halt
                                    String message = "HALT|VEHICLE|" + Integer.toString(droneNum);
                                    orchestrator.outMessageQueue.put(new Message(message));
                                    break;
                                }
                            }
                            //wait for halt to refind current location
                        }
                        break;
                    case "HALTED":
                        //If we halted on our rescue location
                        dst = list.get(1);
                        if (dst.equals(currDest) && !currDest.equals("1")) {
                            //Get the path back to base
                            currVert = currDest;
                            currDest = "1";
                            //Send path command
                            pathReq = "PATH|" + currVert + "|" + currDest + "|" + Integer.toString(droneNum);
                            startTime = System.nanoTime();
                            //System.out.println(pathReq);
                            gm.inMessageQueue.put(new Message(pathReq));
                            msg = new StringBuilder();
                            msg.append("PATH|VEHICLE|").append(droneNum).append("|WAYPOINTS|");
                            currPath = pathReturnQueue.take();
                            //Need to handle possibility of a path being impossible
                            if (currPath.isEmpty()){
                                orchestrator.availableDrones.put(this);
                                break;
                            }
                            //Tracking
                            endTime = System.nanoTime();
                            total_path_requests+=1;
                            totalPathingTimeNanos+= (endTime-startTime);
                            totalVerticesInPaths+=currPath.size();
                            for (int i = 0; i < currPath.size(); i++) {
                                msg.append(currPath.get(i)).append(",");
                            }
                            msg.deleteCharAt(msg.length() - 1);
                            orchestrator.outMessageQueue.put(new Message(msg.toString()));
                            break;
                        }
                        else if (!dst.equals(currDest)){
                            // We need to re path to the destination
                            currVert = dst;
                            //Send path command
                            pathReq = "PATH|" + currVert + "|" + currDest + "|" + Integer.toString(droneNum);
                            startTime = System.nanoTime();
                            gm.inMessageQueue.put(new Message(pathReq));
                            msg = new StringBuilder();
                            msg.append("PATH|VEHICLE|").append(droneNum).append("|WAYPOINTS|");
                            currPath = pathReturnQueue.take();
                            //Need to handle possibility of a path being impossible
                            if (currPath.isEmpty()){
                                orchestrator.availableDrones.put(this);
                                break;
                            }
                            //Tracking
                            endTime = System.nanoTime();
                            total_path_requests+=1;
                            totalPathingTimeNanos+= (endTime-startTime);
                            totalVerticesInPaths+=currPath.size();

                            for (int i = 0; i < currPath.size(); i++) {
                                msg.append(currPath.get(i)).append(",");
                            }
                            msg.deleteCharAt(msg.length() - 1);
                            orchestrator.outMessageQueue.put(new Message(msg.toString()));
                            break;

                        }
                        else{
                            //We halted at the base and it was our destination
                            currPath.clear();
                        }
                    case "ARRIVED":
                        dst = list.get(1);
                        currVert = dst;
                        break;
                    case "WAYPOINT_INVALID":
                        //System.out.println("STOPPED AT: "+currVert);
                        //Need to try repath to dest
                        currVert = list.get(1);

                        if(orchestrator.useDFS){
                            /*
                            Remove up until where we are
                             */
                            int index = currPath.indexOf(currVert);
                            if(index != -1)
                                currPath.subList(0, index+1).clear();


                            String par1 = currPath.get(1);
                            String par2 = par1;
                            if (currPath.size()>2)
                                par2 = currPath.get(2);
                            String par3 = par1;
                            if (currPath.size()>3)
                                par3 = currPath.get(3);

                            String repairReq = "REPAIR|" +
                                    currVert + "|" +
                                    par1 +"|" +
                                    par2 +"|" +
                                    par3+ "|" + Integer.toString(droneNum);

                            gm.inMessageQueue.put(new Message(repairReq));
                            ArrayList<String> repairPath = pathReturnQueue.take();
                            if (!repairPath.isEmpty()){
                                //remove the previous block
                                index = currPath.indexOf(repairPath.get(repairPath.size()-1));
                                if(index != -1)
                                    currPath.subList(0, index+1).clear();
                                //prepend the repair
                                currPath.addAll(0, repairPath);

                                msg = new StringBuilder();
                                msg.append("PATH|VEHICLE|").append(droneNum).append("|WAYPOINTS|");
                                for (String s : currPath) {
                                    msg.append(s).append(",");
                                }
                                msg.deleteCharAt(msg.length() - 1);
                                orchestrator.outMessageQueue.put(new Message(msg.toString()));
                                break;
                            }
                            //otherwise fall back to a landmark
                        }

                        pathReq = "PATH|" + currVert + "|" + currDest + "|" + Integer.toString(droneNum);
                        startTime = System.nanoTime();
                        gm.inMessageQueue.put(new Message(pathReq));
                        msg = new StringBuilder();
                        msg.append("PATH|VEHICLE|").append(droneNum).append("|WAYPOINTS|");
                        currPath = pathReturnQueue.take();
                        //Need to handle possibility of a path being impossible
                        if (currPath.isEmpty()){
                            orchestrator.availableDrones.put(this);
                            break;
                        }
                        //Tracking
                        endTime = System.nanoTime();
                        total_path_requests+=1;
                        totalPathingTimeNanos+= (endTime-startTime);
                        totalVerticesInPaths+=currPath.size();

                        for (int i = 0; i < currPath.size(); i++) {
                            msg.append(currPath.get(i)).append(",");
                        }
                        msg.deleteCharAt(msg.length() - 1);
                        orchestrator.outMessageQueue.put(new Message(msg.toString()));
                        break;

                }


            }catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                System.out.println("drone operate");
                System.out.println(e.getMessage());
                break;
            }

        }

        running.set(false);
        return null;
    }
    void shutdown(){

    }
}
