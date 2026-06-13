package solution;

import com.sun.jdi.InternalException;
import util.ConfigurationInfo;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;


public class Graph {
    String baseCamp = "1";
    private static class Adjacency{
        String dstId;
        double cost;


        public Adjacency(String dstId, double cost) {
            this.dstId = dstId;
            this.cost = cost;
        }
    }
    private static class Vertex{
        // Control usage of a vertex
        private final ReentrantReadWriteLock vertexRWLock = new ReentrantReadWriteLock();
        // individual locks
        private final Lock readLock = vertexRWLock.readLock();
        private final Lock writeLock = vertexRWLock.writeLock();

        String id;
        //All adjacent ids
        ArrayList<Adjacency> AdjacencyList = new ArrayList<>();

        //Distance from this node to landmark
        Map<String, Double> dijkstraDistances = new HashMap<>();
        //D* members
        //Map<String, Double> rhsDistances = new HashMap<>();
        Map<String,Vertex> predecessors = new HashMap<>();

        public Vertex(String id) {
            this.id = id;
        }
    }

    private final ReadWriteLock stateMapRWLock = new ReentrantReadWriteLock();
    //individual locks
    private final Lock stateMapReadLock = stateMapRWLock.readLock();
    private final Lock stateMapWriteLock = stateMapRWLock.writeLock();
    Map<String,Vertex> stateMap = new HashMap<>();
    protected final ExecutorService executor = Executors.newFixedThreadPool(4);


    //Tracking
    AtomicInteger repairCounter = new AtomicInteger(0);

    public Graph(String configFile) {

    }
    //Assume initial graph is created without concurrency
    void addVertex(String id){
        if (!stateMap.containsKey(id)) {
            Vertex v = new Vertex(id);
            stateMap.put(id, v);
        }
    }

    //Assume initial graph is created without concurrency
    void addAdjacency(String srcId, String dstId, double cost){
        //Assumes all vertices exist
        Vertex src = stateMap.get(srcId);
        Vertex dst = stateMap.get(dstId);


        //directed graph
        Adjacency edge = new Adjacency(dstId, cost);
        src.AdjacencyList.add(edge);
        dst.predecessors.put(srcId, src);

    }

    public ArrayList<String> getRandomVertices(int numVerts){
        ArrayList<String> ids = new ArrayList<>(stateMap.keySet());
        Collections.shuffle(ids);
        return new ArrayList<>(ids.subList(0, Math.min(numVerts, ids.size())));
    }

    //Assume concurrent creation of landmark info
    Runnable dijkstra(String src){
        //distances
        stateMapReadLock.lock();
        try {
            for (Vertex v : stateMap.values()) {
                v.writeLock.lock();
                try {
                    v.dijkstraDistances.put(src, Double.MAX_VALUE);
                    //v.rhsDistances.put(src, Double.MAX_VALUE);
                }
                finally {
                    v.writeLock.unlock();
                }
            }

            Vertex srcVertex = stateMap.get(src);
            srcVertex.writeLock.lock();
            try {
                srcVertex.dijkstraDistances.put(src, 0.0);
                //srcVertex.rhsDistances.put(src, 0.0);
            }
            finally {
                srcVertex.writeLock.unlock();
            }
            //Queue
            PriorityQueue<Vertex> queue = new PriorityQueue<>(Comparator.comparingDouble(s -> s.dijkstraDistances.get(src)));
            HashMap<String, Boolean> visited = new HashMap<>();
            queue.add(srcVertex);
            for (int i = 0; i<stateMap.size(); i++){
                //visit the next vertex
                Vertex curr = queue.remove();
                curr.writeLock.lock();
                try {
                    while (visited.containsKey(curr.id)) {
                        curr.writeLock.unlock();
                        curr = queue.remove();
                        curr.writeLock.lock();
                    }
                    double cost = curr.dijkstraDistances.get(src);
                    visited.put(curr.id, Boolean.TRUE);

                    //Check adjacencies
                    for (Adjacency a : curr.AdjacencyList) {
                        Vertex dstVertex = stateMap.get(a.dstId);
                        double nextCost = cost + a.cost;
                        if (dstVertex.dijkstraDistances.get(src) > nextCost) {
                            dstVertex.dijkstraDistances.put(src, nextCost);
                            //dstVertex.rhsDistances.put(src, nextCost);
                        }

                        queue.add(dstVertex);
                    }
                }
                finally {
                    curr.writeLock.unlock();
                }
            }
        }
        finally {
            stateMapReadLock.unlock();
        }

        return null;
    }
    ArrayList<String> A_Star(String src, String landmark) throws InterruptedException{
        //Check Reachability
        Vertex currVertex = safeStateMapReturn(src);
        if (currVertex == null) {
            //Propably a collapsed location
            return null;
        }
        currVertex.readLock.lock();
        try {
            if (currVertex.dijkstraDistances.get(landmark) == Double.MAX_VALUE) {
                System.out.println("Unreachable");
                return null;
            }
        }
        finally {
            currVertex.readLock.unlock();
        }
        ArrayList<String> path = new ArrayList<>();


        currVertex.readLock.lock();
        try {
            //Need a way to determine whether the current implementation is causing us to loop
            int maxSteps = stateMap.size(); // can keep a max steps count
            int currStep = 0;
            while (!currVertex.id.equals(landmark)) {
                if (currStep > maxSteps)
                    return null;
                currStep++;
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException();
                }
                path.add(currVertex.id);
                Adjacency min = currVertex.AdjacencyList.get(0);
                Vertex minNext;
                for (Adjacency a : currVertex.AdjacencyList) {
                    minNext = safeStateMapReturn(min.dstId);
                    Vertex dstVertex = safeStateMapReturn(a.dstId);
                    if (minNext == null) {
                        min = a;
                        continue;
                    }
                    if (dstVertex == null)
                        continue;
                    dstVertex.readLock.lock();
                    try {
                        if (minNext.dijkstraDistances.get(landmark) > dstVertex.dijkstraDistances.get(landmark))
                            min = a;
                    }
                    finally {
                        dstVertex.readLock.unlock();
                    }

                }
                minNext = safeStateMapReturn(min.dstId);
                currVertex.readLock.unlock();
                currVertex = minNext;
                if (currVertex == null) {
                    // We did not have a valid next Vertex
                    return null;
                }
                currVertex.readLock.lock();

            }
        }
        finally {
            currVertex.readLock.unlock();
        }
        path.add(landmark);
        return path;
    }


    ArrayList<String> dfsRepair(String src, ArrayList<String> acceptableNodes, int maxDepth, int currDepth){

        Vertex v = safeStateMapReturn(src);
        if (currDepth >= maxDepth || v == null)
            return null;

        if (acceptableNodes.contains(v.id)) {
            ArrayList<String> next = new ArrayList<>();
            next.add(v.id);
            return next;
        }

        v.readLock.lock();
        try {
            for (Adjacency a : v.AdjacencyList) {
                v.readLock.unlock();
                ArrayList<String> next = dfsRepair(a.dstId, acceptableNodes, maxDepth, currDepth+1);
                v.readLock.lock();
                if (next!=null){
                    next.add(0, v.id);
                    return next;
                }
            }
        }
        finally {
            v.readLock.unlock();

        }
        return null;
    }



    public String getClosestLandmark(String id){
        String closest = baseCamp;

        Vertex currVert = safeStateMapReturn(id);
        currVert.readLock.lock();
        try {
            if (currVert != null) {
                for (String landmarkId : currVert.dijkstraDistances.keySet()) {
                    double min = currVert.dijkstraDistances.get(closest);
                    if (min> currVert.dijkstraDistances.get(landmarkId))
                        closest = landmarkId;
                }
            }
        }
        finally {
            currVert.readLock.unlock();
        }
        return closest;
    };

    private Vertex safeStateMapReturn(String id){

        stateMapReadLock.lock();
        try{
            return stateMap.get(id);
        }
        finally {

            stateMapReadLock.unlock();
        }
    }

    public void deleteVertex(String id){
        Vertex v = safeStateMapReturn(id);
        stateMapWriteLock.lock();
        try{
            stateMap.remove(id);
        }
        finally {
            stateMapWriteLock.unlock();
        }
        //remove all predecessor adjacencies

        for (Vertex prev: v.predecessors.values()){
            deleteAdjacency(prev.id, v.id, false);
        }
        // D star repair - ensure we only hold one write lock at a time
        // Address each landmark separately
        for (String landmarkId : v.dijkstraDistances.keySet()) {
            HashMap<String, Double> rhs = new HashMap<>();
            Comparator<Vertex> vertexComparator = (v1, v2) ->{
                double v1_i1 = Double.min(v1.dijkstraDistances.get(landmarkId),
                        rhs.get(v1.id));
                double v2_i1 = Double.min(v2.dijkstraDistances.get(landmarkId),
                        rhs.get(v2.id));

                return Double.compare(v1_i1,  v2_i1);
            };

            PriorityQueue<Vertex> inconsistentQueue = new PriorityQueue<>(vertexComparator);
            try {
                this.executor.submit(() -> {
                    Queue<Vertex> predecessors = new LinkedList<>(v.predecessors.values());
                    d_star_repair(predecessors, inconsistentQueue, landmarkId, rhs);
                });
            } catch (Exception ignore){};
        }
    }

    //Budget default parameter
    public void deleteAdjacency(String srcID, String dstID){
        deleteAdjacency(srcID, dstID, true);
    }

    public void deleteAdjacency(String srcID, String dstID, boolean repair){
        Vertex v = safeStateMapReturn(srcID);
        if (v == null)
            return;
        v.writeLock.lock();
        try{
            for (Adjacency otherAdj: v.AdjacencyList){
                if(otherAdj.dstId.equals(dstID)){
                    v.AdjacencyList.remove(otherAdj);

                    //remove the predecessor node
                    Vertex destVert = safeStateMapReturn(dstID);
                    if (destVert == null){
                        //then we came here from delete Vert
                        break;
                    }

                    v.writeLock.unlock();
                    destVert.writeLock.lock();
                    try{
                        destVert.predecessors.remove(v);
                    }
                    finally {
                        destVert.writeLock.unlock();
                    }

                    v.writeLock.lock();
                    break;
                }
            }
        }
        finally {
            v.writeLock.unlock();
        }

        //Need to repair based on d star for the source, then pass the predecessors
        if (repair){
            for (String landmarkId : v.dijkstraDistances.keySet()) {
                HashMap<String, Double> rhs = new HashMap<>();
                PriorityQueue<Vertex> inconsistentQueue = getVertices(landmarkId, rhs);
                //we can simply process v itself as the only affected predecessor at first
                this.executor.submit(() -> {
                    Queue<Vertex> predecessors = new LinkedList<>();
                    predecessors.add(v);
                    d_star_repair(predecessors, inconsistentQueue, landmarkId, rhs);
                });
            }
        }

    }

    private static PriorityQueue<Vertex> getVertices(String landmarkId, HashMap<String, Double> rhs) {
        Comparator<Vertex> vertexComparator = (v1, v2) ->{
                double v1_i1 = Double.min(v1.dijkstraDistances.get(landmarkId),
                        rhs.get(v1.id));
                double v2_i1 = Double.min(v2.dijkstraDistances.get(landmarkId),
                        rhs.get(v1.id));

                return Double.compare(v1_i1,  v2_i1);
            };

        return new PriorityQueue<>(vertexComparator);
    }

    Runnable d_star_repair(Queue<Vertex> predecessors, PriorityQueue<Vertex> inconsistentQueue,
                           String landmarkId, HashMap<String, Double> rhs){
        //System.out.println("we repairing");
        while (!predecessors. isEmpty()) {
            while (!predecessors.isEmpty()) {
                //Tracking
                repairCounter.incrementAndGet();

                Vertex v = predecessors.remove();
                inconsistentQueue.remove(v);
                v.readLock.lock();
                try {
                    //recalculate rhs for each landmark
                    if (v.id.equals(landmarkId))
                        continue;
                    rhs.put(v.id, Double.MAX_VALUE);

                    for (Adjacency a : v.AdjacencyList) {
                        Vertex dstVertex = safeStateMapReturn(a.dstId);
                        if (dstVertex == null) {
                            //we haven't deleted this adjacency yet
                            continue;
                        }
                        //Need to ensure correctness and consistency concurrently
                        // we might deadlock if a thread holds onto more than one lock
                        double currCost = 0;
                        v.readLock.unlock();
                        dstVertex.readLock.lock();
                        try {
                            currCost = a.cost + dstVertex.dijkstraDistances.get(landmarkId);
                        } finally {
                            dstVertex.readLock.unlock();
                        }
                        v.readLock.lock();
                        if (rhs.get(v.id) > currCost)
                            rhs.put(v.id, currCost);

                    }

                    if (!rhs.get(v.id).equals(v.dijkstraDistances.get(landmarkId)))
                        inconsistentQueue.add(v);


                } finally {
                    v.readLock.unlock();
                }
            }
            //Now recalculate the shortest path
            RecalculateShortestPath(predecessors, inconsistentQueue, landmarkId, rhs);
        }
        return null;
    }


    void RecalculateShortestPath(Queue<Vertex> predecessors, PriorityQueue<Vertex> inconsistentQueue, String landmarkId, HashMap<String, Double> rhs){
        //System.out.println("we calcing");
        while (!inconsistentQueue.isEmpty()) {
            Vertex curr = inconsistentQueue.remove();
            if (curr.id.equals(landmarkId))
                continue;
            curr.writeLock.lock();
            try {
                if (curr.dijkstraDistances.get(landmarkId) > rhs.get(curr.id)) {
                    curr.dijkstraDistances.put(landmarkId, rhs.get(curr.id));
                } else {
                    curr.dijkstraDistances.put(landmarkId, Double.MAX_VALUE);
                }
                predecessors.addAll(curr.predecessors.values());
                return;
            }
            finally {
                curr.writeLock.unlock();
            }
        }
        //System.out.println("we stopped");
    }
}
