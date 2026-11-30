package com.wheredoesitgo.flights.core;

import java.util.Collections;
import java.util.List;

/** Result of one OpenSky query: the aircraft in the area at one point in time. */
public final class FlightSnapshot{
    public final long time_s;//time of the data (unix seconds)
    public final List<FlightState> flights;

    public FlightSnapshot(long time_s, List<FlightState> flights){
        this.time_s = time_s;
        this.flights = Collections.unmodifiableList(flights);
    }
}