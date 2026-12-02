package com.wheredoesitgo.flights.core;

/** Planned route of a flight, looked up by its callsign (from adsbdb). Not measured live. */
public final class FlightRoute{
    public final String callsign;
    public final String airline;
    public final AirportInfo origin;
    public final AirportInfo destination;

    public FlightRoute(String callsign, String airline, AirportInfo origin, AirportInfo destination){
        this.callsign = callsign;
        this.airline = airline;
        this.origin = origin;
        this.destination = destination;
    }

    @Override
    public String toString(){
        return origin.shortName() + " -> " + destination.shortName();
    }
}