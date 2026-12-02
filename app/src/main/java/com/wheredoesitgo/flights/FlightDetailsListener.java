package com.wheredoesitgo.flights;

import com.wheredoesitgo.flights.core.FlightDetails;
import com.wheredoesitgo.flights.core.FlightState;

/** Receives the results of the FlightDetailsClient. Always called on the UI thread. */
public interface FlightDetailsListener{
    void onFlightDetails(FlightDetails details);
    void onFlightDetailsError(FlightState state, String message);
}