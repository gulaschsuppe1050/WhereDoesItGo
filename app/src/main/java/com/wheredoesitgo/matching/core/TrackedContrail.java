package com.wheredoesitgo.matching.core;

import com.wheredoesitgo.flights.core.FlightState;
import com.wheredoesitgo.orientation.core.SkyDirection;

import java.util.ArrayList;
import java.util.List;

/** A contrail followed over several frames, with the best flight of each frame as a vote. */
public class TrackedContrail{
    private final int max_votes;
    private final List<FlightState> votes = new ArrayList<>();//best flight per frame, null = no flight, newest last
    private SkyDirection direction;//middle of the contrail in the sky, last frame
    private int missing_frames = 0;//frames since it was last seen

    public TrackedContrail(int max_votes){
        this.max_votes = max_votes;
    }

    /** The contrail was seen again in this frame. */
    public void update(SkyDirection direction, FlightState vote){
        this.direction = direction;
        missing_frames = 0;
        votes.add(vote);
        if(votes.size() > max_votes){
            votes.remove(0); //forget the oldest vote
        }
    }

    /** The contrail was not seen in this frame. */
    public void missed(){
        missing_frames++;
    }

    /** Flight with the most votes, or null if "no flight" has the most. On a tie the more recent vote wins. */
    public FlightState winner(){
        FlightState best = null;
        int best_count = -1;
        for(int i = votes.size() - 1; i >= 0; i--){ //newest first, so on a tie the more recent vote wins
            FlightState candidate = votes.get(i);
            int count = votesFor(candidate);
            if(count > best_count){
                best_count = count;
                best = candidate;
            }
        }
        return best;
    }

    public int votesFor(FlightState flight){
        int count = 0;
        for(FlightState vote : votes){
            if(sameFlight(vote, flight)){
                count++;
            }
        }
        return count;
    }

    public int voteCount(){
        return votes.size();
    }

    public SkyDirection getDirection(){
        return direction;
    }

    public int getMissingFrames(){
        return missing_frames;
    }

    private static boolean sameFlight(FlightState a, FlightState b){
        if(a == null || b == null){
            return a == b; //both null = both "no flight"
        }
        return a.icao24.equals(b.icao24);
    }
}