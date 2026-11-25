package com.wheredoesitgo.contrails.core;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Follows the found lines over several frames, so the result does not flicker.
 *
 * A line is shown if it was found in at least CONFIRM_HITS of the last CONFIRM_WINDOW frames.
 * It stays until it was not found for more than HOLD_FRAMES frames in a row.
 *
 * The matching between frames is loose enough for a handheld camera.
 * All coordinates are in working resolution.
 */
class StreakTracker{

    /** How often a line has to be found in the last CONFIRM_WINDOW frames. */
    static final int CONFIRM_HITS = 25;
    static final int CONFIRM_WINDOW = 30;
    /** How many frames a confirmed line is still shown without being found. */
    static final int HOLD_FRAMES = 8;
    /** Maximum angle change between two frames in degrees. */
    static final double MATCH_ANGLE_DEG = 5;
    /** Smoothing of the line position (1 = no smoothing). */
    static final double SMOOTHING = 0.5;
    /** How long old front votes count (closer to 1 = longer). */
    static final double FRONT_DECAY = 0.95;
    /** How clear the direction has to be before we know the front. */
    static final double FRONT_MIN = 3.0;

    static final class Track{
        LineSegment line;
        int history;   //bit i = found i frames ago
        int missed;
        boolean confirmed;
        //sum of the front votes as a vector, so the order of the end points does not matter
        double frontX, frontY;

        Track(LineSegment line, double[] vote){
            this.line = line;
            this.history = 1;
            addVote(vote);
        }

        void addVote(double[] v){
            frontX = frontX * FRONT_DECAY + v[0] * v[2];
            frontY = frontY * FRONT_DECAY + v[1] * v[2];
        }

        boolean visible(){ return confirmed && missed <= HOLD_FRAMES; }

        /** Front end {x, y} or null as long as the direction is not clear. */
        double[] front(){
            if(Math.hypot(frontX, frontY) < FRONT_MIN) return null;
            boolean end2 = (line.x2 - line.x1) * frontX + (line.y2 - line.y1) * frontY > 0;
            return end2 ? new double[]{line.x2, line.y2} : new double[]{line.x1, line.y1};
        }
    }

    private final List<Track> tracks = new ArrayList<>();

    void reset(){ tracks.clear(); }

    /**
     * @param detections lines of this frame
     * @param frontVotes direction to the front {ux, uy, weight} for each line
     * @param maxDist    maximum distance between a line and its track in pixels
     * @param maxGap     maximum gap along the line between a line and its track
     */
    void update(List<LineSegment> detections, List<double[]> frontVotes, double maxDist, double maxGap){
        boolean[] used = new boolean[detections.size()];

        //confirmed tracks first, so they get their own line
        List<Track> order = new ArrayList<>(tracks);
        order.sort((a, b) -> Boolean.compare(b.confirmed, a.confirmed));

        for(Track t : order){
            int best = -1;
            double bestScore = Double.MAX_VALUE;
            for(int i=0;i<detections.size();i++){
                if(used[i]) continue;
                LineSegment d = detections.get(i);
                double ang = LineSegment.angleDiff(t.line, d);
                double dist = t.line.perpendicularDistance(d.midX(), d.midY());
                if(ang > MATCH_ANGLE_DEG || dist > maxDist || LineSegment.gapAlong(t.line, d) > maxGap) continue;
                double score = ang / MATCH_ANGLE_DEG + dist / maxDist;
                if(score < bestScore){ bestScore = score; best = i; }
            }
            int windowMask = (1 << CONFIRM_WINDOW) - 1;
            if(best >= 0){
                used[best] = true;
                t.line = smooth(t.line, detections.get(best));
                t.addVote(frontVotes.get(best));
                t.history = ((t.history << 1) | 1) & windowMask;
                t.missed = 0;
            } else{
                t.history = (t.history << 1) & windowMask;
                t.missed++;
            }
            if(Integer.bitCount(t.history) >= CONFIRM_HITS) t.confirmed = true;
        }

        for(Iterator<Track> it=tracks.iterator();it.hasNext();){
            Track t = it.next();
            boolean dead = t.confirmed ? t.missed > HOLD_FRAMES : t.history == 0;
            if(dead) it.remove();
        }

        for(int i=0;i<detections.size();i++){
            if(!used[i]) tracks.add(new Track(detections.get(i), frontVotes.get(i)));
        }
    }

    /**
     * Smooths the position. The end points of almost vertical lines can switch their order
     * between two frames, in that case we match them the other way round.
     */
    private static LineSegment smooth(LineSegment t, LineSegment d){
        double same = sq(t.x1 - d.x1, t.y1 - d.y1) + sq(t.x2 - d.x2, t.y2 - d.y2);
        double crossed = sq(t.x1 - d.x2, t.y1 - d.y2) + sq(t.x2 - d.x1, t.y2 - d.y1);
        boolean flip = crossed < same;
        double dx1 = flip ? d.x2 : d.x1, dy1 = flip ? d.y2 : d.y1;
        double dx2 = flip ? d.x1 : d.x2, dy2 = flip ? d.y1 : d.y2;
        double s = SMOOTHING;
        return new LineSegment(t.x1 + (dx1 - t.x1) * s, t.y1 + (dy1 - t.y1) * s,
                t.x2 + (dx2 - t.x2) * s, t.y2 + (dy2 - t.y2) * s);
    }

    private static double sq(double a, double b){ return a * a + b * b; }

    /** Tracks that should be shown. */
    List<Track> visible(){
        List<Track> out = new ArrayList<>();
        for(Track t : tracks) if(t.visible()) out.add(t);
        return out;
    }
}
