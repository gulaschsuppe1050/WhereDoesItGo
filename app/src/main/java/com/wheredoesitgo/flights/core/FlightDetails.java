package com.wheredoesitgo.flights.core;

/** Everything known about one flight: live state from OpenSky plus static data from adsbdb. */
public final class FlightDetails{
    public final FlightState state;//live data
    public final AircraftInfo aircraft;//null if unknown
    public final FlightRoute route;//null if unknown

    public FlightDetails(FlightState state, AircraftInfo aircraft, FlightRoute route){
        this.state = state;
        this.aircraft = aircraft;
        this.route = route;
    }
}