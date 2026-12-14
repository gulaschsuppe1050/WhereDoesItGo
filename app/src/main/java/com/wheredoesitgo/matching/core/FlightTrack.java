package com.wheredoesitgo.matching.core;

import com.wheredoesitgo.flights.core.FlightState;

import java.util.Collections;
import java.util.List;

/** An aircraft with its latest state and the positions of the last minutes. */
public final class FlightTrack{
    public final FlightState state;       //latest known state
    public final List<TrackPoint> points; //oldest first, the last one is the latest position

    public FlightTrack(FlightState state, List<TrackPoint> points){
        this.state = state;
        this.points = Collections.unmodifiableList(points);
    }
}