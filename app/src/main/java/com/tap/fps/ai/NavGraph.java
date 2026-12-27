package com.tap.fps.ai;

import com.tap.fps.maps.MapData;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

public final class NavGraph {
    private NavGraph() {}

    public static int findNearestNode(MapData map, float x, float z) {
        int best = -1;
        float bestD2 = Float.MAX_VALUE;
        for (int i = 0; i < map.navNodes.size(); i++) {
            MapData.NavNode n = map.navNodes.get(i);
            float dx = n.x - x;
            float dz = n.z - z;
            float d2 = dx * dx + dz * dz;
            if (d2 < bestD2) {
                bestD2 = d2;
                best = i;
            }
        }
        return best;
    }

    public static List<float[]> findPath(MapData map, float sx, float sz, float gx, float gz) {
        List<float[]> out = new ArrayList<>();
        if (map.navNodes.isEmpty()) {
            out.add(new float[]{gx, gz});
            return out;
        }
        int start = findNearestNode(map, sx, sz);
        int goal = findNearestNode(map, gx, gz);
        if (start < 0 || goal < 0 || start == goal) {
            out.add(new float[]{gx, gz});
            return out;
        }
        int n = map.navNodes.size();
        float[] gScore = new float[n];
        int[] cameFrom = new int[n];
        boolean[] closed = new boolean[n];
        Arrays.fill(gScore, Float.MAX_VALUE);
        Arrays.fill(cameFrom, -1);
        gScore[start] = 0f;

        MapData.NavNode gn = map.navNodes.get(goal);
        PriorityQueue<int[]> open = new PriorityQueue<>((a, b) -> Integer.compare(a[1], b[1]));
        open.add(new int[]{start, (int) (dist(map.navNodes.get(start), gn) * 100f)});

        int visited = 0;
        while (!open.isEmpty() && visited < 80) {
            int cur = open.poll()[0];
            if (closed[cur]) continue;
            closed[cur] = true;
            visited++;
            if (cur == goal) break;

            MapData.NavNode cn = map.navNodes.get(cur);
            for (int nbIdx : cn.neighbors) {
                if (closed[nbIdx]) continue;
                MapData.NavNode nn = map.navNodes.get(nbIdx);
                float tentative = gScore[cur] + dist(cn, nn);
                if (tentative < gScore[nbIdx]) {
                    cameFrom[nbIdx] = cur;
                    gScore[nbIdx] = tentative;
                    float f = tentative + dist(nn, gn);
                    open.add(new int[]{nbIdx, (int) (f * 100f)});
                }
            }
        }

        if (cameFrom[goal] == -1) {
            out.add(new float[]{gx, gz});
            return out;
        }
        int cur = goal;
        while (cur != -1 && cur != start) {
            MapData.NavNode node = map.navNodes.get(cur);
            out.add(new float[]{node.x, node.z});
            cur = cameFrom[cur];
        }
        Collections.reverse(out);
        out.add(new float[]{gx, gz});
        return out;
    }

    private static float dist(MapData.NavNode a, MapData.NavNode b) {
        float dx = a.x - b.x;
        float dz = a.z - b.z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }
}
