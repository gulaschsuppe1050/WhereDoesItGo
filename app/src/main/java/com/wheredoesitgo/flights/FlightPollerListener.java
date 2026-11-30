package com.wheredoesitgo.flights;

import com.wheredoesitgo.flights.core.FlightSnapshot;

/** Receives the results of the FlightPoller. Always called on the UI thread. */
public interface FlightPollerListener{
    void onFlights(FlightSnapshot snapshot, String credits_remaining);

    void onFlightError(String message);
}