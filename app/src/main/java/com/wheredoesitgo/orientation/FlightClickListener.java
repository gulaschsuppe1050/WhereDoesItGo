package com.wheredoesitgo.orientation;

import com.wheredoesitgo.flights.core.FlightState;

/** Gets called when an aircraft on the debug map is tapped. */
public interface FlightClickListener{
    void onFlightClicked(FlightState state);
}