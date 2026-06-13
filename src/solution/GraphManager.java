package solution;

import sim.Message;
import util.ConfigurationInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;

public class GraphManager {
    protected Graph g;
    protected final ExecutorService executor;
    protected BlockingQueue<Message> inMessageQueue; // incoming requests to Graph
    protected DisasterResponder orchestrator;
    protected BlockingQueue<ArrayList<String >>[] droneResponseQueues;
    int zLandmarks;
    boolean useDFS;
    public GraphManager(String configFile, DisasterResponder orchestrator, int numDrones,
                        int numberOfLandmarks) {
        this.zLandmarks = numberOfLandmarks;
        this.inMessageQueue = new LinkedBlockingQueue<>();
        this.executor = Executors.newFixedThreadPool(8);
        this.orchestrator = orchestrator;
        droneResponseQueues = new BlockingQueue[numDrones];
        for (int i =0; i< numDrones; i++)
            droneResponseQueues[i] = new LinkedBlockingQueue<>();

        try {
            g = GraphBuilder.buildFromGraphML(ConfigurationInfo.getMapFile(configFile));

            g.baseCamp = ConfigurationInfo.getOrigin(configFile);
            this.executor.submit(()->{g.dijkstra(ConfigurationInfo.getOrigin(configFile));});

            if (numberOfLandmarks >1){
                for (String landmarkId : g.getRandomVertices(numberOfLandmarks-1)){
                    if (landmarkId.equals(g.baseCamp))
                        continue;
                    this.executor.submit(()->{g.dijkstra(landmarkId);});
                }
            }
        }
        catch (Exception e){
            System.out.println("GraphManager init");
            System.out.println(e.getMessage());
        }
        for (int i =0; i<8;i++)
            this.executor.submit(this::handleMessage);
    }
    BlockingQueue<ArrayList<String >> getDroneQueue(int droneNum){
        return  droneResponseQueues[droneNum];
    }
    Runnable handleMessage(){
        /*
        We need to Support the following operations:
        - Point to point read
        - Update of a road being destroyed
        - Update of a waypoint being destroyed
         */
        boolean interrupted = false;
        while(!interrupted) {
            try {
                Message m = inMessageQueue.take();
                List<String> req = new ArrayList<>(Arrays.asList(m.toString().split("\\s*\\|\\s*")));

                switch (req.get(0)) {
                    //Need to Support Point to Point Read
                    case "PATH":
                        String srcID = req.get(1);
                        String dstID = req.get(2);
                        int droneNum = Integer.parseInt(req.get(3));
                        //if either are in landmarks we only need one route otherwise we need two
                        ArrayList<String> path;
                        //if we returned null for a path, we cannot complete it
                        //Create an empty
                        try {
                            if (srcID.equals(g.baseCamp)) {
                                path = g.A_Star(dstID, srcID);
                                if (path==null)
                                    path = new ArrayList<>();
                                Collections.reverse(path);
                            } else if (dstID.equals(g.baseCamp)) {
                                path = g.A_Star(srcID, dstID);
                                if (path==null)
                                    path = new ArrayList<>();
                            } else {
                                /*
                                If we have landmarks, we should choose the closest
                                 */
                                String intermediate = g.baseCamp;
                                if (zLandmarks>1){
                                    intermediate = g.getClosestLandmark(srcID);
                                }


                                path = g.A_Star(srcID, intermediate);
                                if (path==null)
                                    path = new ArrayList<>();

                                ArrayList<String> secondSegment = g.A_Star(dstID, intermediate);
                                if (secondSegment==null)
                                    secondSegment = new ArrayList<>();
                                Collections.reverse(secondSegment);
                                secondSegment.remove(0); //Don't duplicate the base camp
                                path.addAll(secondSegment);
                            }

                            //Return the path to the drone
                            droneResponseQueues[droneNum].put(path);
                        }
                        catch(InterruptedException e){
                            interrupted = true;
                        }
                        catch (Exception e){
                            System.out.println("Pathing couldn't complete");
                            path = new ArrayList<>();
                            droneResponseQueues[droneNum].put(path);
                      ;  }
                        break;
                    //Need to Support Removal of a Vert
                    case "BADVERT":
                        dstID = req.get(1);
                        g.deleteVertex(dstID);
                        break;
                    //Need to Support Removal of an Adj
                    case "BADADJ":
                        srcID = req.get(1);
                        dstID = req.get(2);
                        g.deleteAdjacency(srcID, dstID);
                        break;

                    case "REPAIR":
                        /*
                        Repair will follow the following format
                        REPAIR|src|accepted_repair1|accepted_repair2|accepted_repair3|drone_num
                         */
                        srcID = req.get(1);

                        ArrayList<String> acceptedRepairs = new ArrayList<>();
                        acceptedRepairs.add(req.get(2));
                        acceptedRepairs.add(req.get(3));
                        acceptedRepairs.add(req.get(4));

                        droneNum = Integer.parseInt(req.get(5));
                        ArrayList<String> repairPath =  g.dfsRepair(srcID, acceptedRepairs, 5, 0);
                        if (repairPath == null)
                            repairPath = new ArrayList<>();
                        droneResponseQueues[droneNum].put(repairPath);
                        break;
                }
            }
            catch (InterruptedException e){
                break;
            }
            catch (Exception e) {
                System.out.println(e);
                System.out.println("handleMessage");
                break;
            }
        }
        return null;
    }



    void deleteVertex(String vID){
        g.deleteVertex(vID);
    }

    void deleteAdjacency(String srcID, String dstID){
        g.deleteAdjacency(srcID, dstID);
    }
}
