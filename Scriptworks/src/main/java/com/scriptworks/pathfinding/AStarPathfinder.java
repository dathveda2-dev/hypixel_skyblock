package com.scriptworks.pathfinding;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public class AStarPathfinder {
    private static final int MAX_NODES_EXPLORED = 6000;

    public static class Node implements Comparable<Node> {
        public final BlockPos pos;
        public final Node parent;
        public final double gCost;
        public final double hCost;
        public final double fCost;

        public Node(BlockPos pos, Node parent, double gCost, double hCost) {
            this.pos = pos;
            this.parent = parent;
            this.gCost = gCost;
            this.hCost = hCost;
            this.fCost = gCost + hCost;
        }

        @Override
        public int compareTo(Node o) {
            return Double.compare(this.fCost, o.fCost);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            Node node = (Node) o;
            return pos.equals(node.pos);
        }

        @Override
        public int hashCode() {
            return pos.hashCode();
        }
    }

    public static boolean isPassable(Level level, BlockPos pos) {
        if (pos == null || level == null) return false;
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return true;
        return state.getCollisionShape(level, pos).isEmpty();
    }

    public static boolean isSolid(Level level, BlockPos pos) {
        if (pos == null || level == null) return false;
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return false;
        return !state.getCollisionShape(level, pos).isEmpty();
    }

    public static boolean isWalkable(Level level, BlockPos pos) {
        // Player stands at pos: pos is passable, pos.above() is passable, pos.below() is solid floor
        return isPassable(level, pos) && isPassable(level, pos.above()) && isSolid(level, pos.below());
    }

    public static List<Vec3> findPath(Level level, BlockPos start, BlockPos goal) {
        if (level == null || start == null || goal == null) return Collections.emptyList();

        // Snap start and goal to nearest walkable positions if slightly off
        BlockPos actualStart = findWalkableAnchor(level, start);
        BlockPos actualGoal = findWalkableAnchor(level, goal);
        if (actualStart == null || actualGoal == null) return Collections.emptyList();

        PriorityQueue<Node> openSet = new PriorityQueue<>();
        Map<BlockPos, Node> openMap = new HashMap<>();
        Set<BlockPos> closedSet = new HashSet<>();

        Node startNode = new Node(actualStart, null, 0.0, heuristic(actualStart, actualGoal));
        openSet.add(startNode);
        openMap.put(actualStart, startNode);

        Node closestNode = startNode;
        double closestDist = startNode.hCost;
        int explored = 0;

        int[][] horizontalOffsets = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {-1, 1}, {1, -1}, {-1, -1}
        };

        while (!openSet.isEmpty() && explored < MAX_NODES_EXPLORED) {
            Node current = openSet.poll();
            openMap.remove(current.pos);
            closedSet.add(current.pos);
            explored++;

            if (current.hCost < closestDist) {
                closestDist = current.hCost;
                closestNode = current;
            }

            // Target reached within 1 block
            if (current.pos.equals(actualGoal) || current.pos.closerThan(actualGoal, 1.5)) {
                return reconstructPath(current);
            }

            for (int[] offset : horizontalOffsets) {
                int dx = offset[0];
                int dz = offset[1];
                boolean isDiagonal = (dx != 0 && dz != 0);

                // Diagonal clearance check
                if (isDiagonal) {
                    BlockPos ortho1 = current.pos.offset(dx, 0, 0);
                    BlockPos ortho2 = current.pos.offset(0, 0, dz);
                    if (!isPassable(level, ortho1) || !isPassable(level, ortho2)) {
                        continue;
                    }
                }

                // Check 1: Flat step
                BlockPos flatCandidate = current.pos.offset(dx, 0, dz);
                if (isWalkable(level, flatCandidate)) {
                    evaluateNeighbor(level, current, flatCandidate, isDiagonal ? 1.414 : 1.0, actualGoal, openSet, openMap, closedSet);
                    continue;
                }

                // Check 2: Step up 1 block (jump)
                BlockPos jumpCandidate = current.pos.offset(dx, 1, dz);
                if (isPassable(level, current.pos.above(2)) && isWalkable(level, jumpCandidate)) {
                    evaluateNeighbor(level, current, jumpCandidate, (isDiagonal ? 1.414 : 1.0) + 0.35, actualGoal, openSet, openMap, closedSet);
                    continue;
                }

                // Check 3: Step down 1 to 3 blocks (drop down)
                for (int drop = 1; drop <= 3; drop++) {
                    BlockPos dropCandidate = current.pos.offset(dx, -drop, dz);
                    if (isPassable(level, current.pos.offset(dx, 0, dz)) && isWalkable(level, dropCandidate)) {
                        evaluateNeighbor(level, current, dropCandidate, (isDiagonal ? 1.414 : 1.0) + drop * 0.2, actualGoal, openSet, openMap, closedSet);
                        break;
                    }
                }
            }
        }

        // Return best partial path if exact goal unreachable
        return reconstructPath(closestNode);
    }

    private static void evaluateNeighbor(Level level, Node current, BlockPos neighborPos, double moveCost,
                                         BlockPos goal, PriorityQueue<Node> openSet, Map<BlockPos, Node> openMap,
                                         Set<BlockPos> closedSet) {
        if (closedSet.contains(neighborPos)) return;

        double tentativeG = current.gCost + moveCost;
        Node existing = openMap.get(neighborPos);

        if (existing == null || tentativeG < existing.gCost) {
            double h = heuristic(neighborPos, goal);
            Node neighborNode = new Node(neighborPos, current, tentativeG, h);
            if (existing != null) {
                openSet.remove(existing);
            }
            openSet.add(neighborNode);
            openMap.put(neighborPos, neighborNode);
        }
    }

    private static BlockPos findWalkableAnchor(Level level, BlockPos pos) {
        if (isWalkable(level, pos)) return pos;
        for (int y = 0; y <= 3; y++) {
            BlockPos up = pos.above(y);
            if (isWalkable(level, up)) return up;
            BlockPos down = pos.below(y);
            if (isWalkable(level, down)) return down;
        }
        return pos;
    }

    private static double heuristic(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dy = a.getY() - b.getY();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dy * dy * 1.5 + dz * dz);
    }

    private static List<Vec3> reconstructPath(Node endNode) {
        List<Vec3> path = new ArrayList<>();
        Node cur = endNode;
        while (cur != null) {
            path.add(new Vec3(cur.pos.getX() + 0.5, cur.pos.getY(), cur.pos.getZ() + 0.5));
            cur = cur.parent;
        }
        Collections.reverse(path);
        return path;
    }
}
